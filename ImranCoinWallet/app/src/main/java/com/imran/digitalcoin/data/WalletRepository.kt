package com.imran.digitalcoin.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await

/**
 * Connects directly to Firebase project (cardpay-50c00):
 * - users/{uid}: { name, email, balance, mobile, username, isBlocked, createdAt }
 * - directory/by_username/{key} & directory/by_mobile/{mobile}: safe lookup without exposing users root
 * - transactions/{pushId}: indexed by senderId & receiverId for secure per-user reads
 * - buy_requests/{reqId}: pending UPI buy requests paid to PaymentConfig.MERCHANT_UPI_ID (ia8859323@okaxis)
 * - sell_requests/{reqId}: pending UPI withdrawal/sell requests paid out by admin
 */
class WalletRepository {

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val rtdb: DatabaseReference get() = FirebaseDatabase.getInstance().reference

    fun currentFirebaseUid(): String? = runCatching { auth.currentUser?.uid }.getOrNull()

    suspend fun registerWithFirebase(
        name: String,
        email: String,
        mobile: String,
        username: String,
        password: String
    ): Result<UserProfile> {
        return runCatching {
            val cleanName = name.trim()
            val cleanEmail = email.trim().lowercase()
            val cleanMobile = mobile.trim()
            val cleanUsername = username.trim().lowercase()
            val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: error("User creation returned null")
            runCatching {
                user.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                ).await()
            }
            val profile = UserProfile(
                uid = user.uid,
                name = cleanName,
                email = cleanEmail,
                mobile = cleanMobile,
                username = cleanUsername,
                balance = PaymentConfig.INITIAL_SIGNUP_BALANCE,
                isBlocked = false,
                createdAt = System.currentTimeMillis()
            )
            val data = mapOf(
                "name" to profile.name,
                "email" to profile.email,
                "mobile" to profile.mobile,
                "username" to profile.username,
                "balance" to profile.balance,
                "createdAt" to ServerValue.TIMESTAMP
            )
            rtdb.child("users").child(user.uid).setValue(data).await()
            runCatching { syncDirectoryEntry(profile) }
            profile
        }
    }

    suspend fun signInWithFirebase(email: String, password: String): Result<UserProfile> {
        return runCatching {
            val cleanEmail = email.trim().lowercase()
            val result = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: error("Sign in failed")
            val snap = rtdb.child("users").child(user.uid).get().await()
            if (snap.exists()) {
                val existing = parseUserSnapshot(user.uid, snap)
                runCatching { syncDirectoryEntry(existing) }
                existing
            } else {
                val created = UserProfile(
                    uid = user.uid,
                    name = (user.displayName ?: cleanEmail.substringBefore("@")).ifBlank { "Wallet User" },
                    email = (user.email ?: cleanEmail).lowercase(),
                    username = "${cleanEmail.substringBefore("@")}@digicoin",
                    balance = PaymentConfig.INITIAL_SIGNUP_BALANCE,
                    isBlocked = false,
                    createdAt = System.currentTimeMillis()
                )
                rtdb.child("users").child(user.uid).setValue(
                    mapOf(
                        "name" to created.name,
                        "email" to created.email,
                        "username" to created.username,
                        "balance" to created.balance,
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                ).await()
                runCatching { syncDirectoryEntry(created) }
                created
            }
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return runCatching {
            val clean = email.trim().lowercase()
            if (!FormatUtils.isValidEmail(clean)) error("INVALID_EMAIL")
            auth.sendPasswordResetEmail(clean).await()
        }
    }

    private suspend fun syncDirectoryEntry(profile: UserProfile) {
        val entry = mapOf(
            "uid" to profile.uid,
            "name" to profile.name.ifBlank { "Wallet User" },
            "username" to profile.username.trim().lowercase()
        )
        if (profile.username.isNotBlank()) {
            val key = FormatUtils.sanitizeDirectoryKey(profile.username)
            if (key.isNotBlank()) {
                rtdb.child(NODE_DIRECTORY).child("by_username").child(key).setValue(entry).await()
            }
        }
        if (FormatUtils.isValidMobile(profile.mobile)) {
            rtdb.child(NODE_DIRECTORY).child("by_mobile").child(profile.mobile.trim()).setValue(entry).await()
        }
    }

    fun signOut() {
        runCatching { auth.signOut() }
    }

    fun observeFirebaseUser(uid: String, onError: (String) -> Unit = {}): Flow<UserProfile?> = callbackFlow {
        val ref = rtdb.child("users").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    trySend(parseUserSnapshot(uid, snapshot))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Uses two indexed, rule-compliant queries (senderId & receiverId) instead of reading /transactions root.
     */
    fun observeFirebaseTransactions(uid: String, onError: (String) -> Unit = {}): Flow<List<WalletTransaction>> = callbackFlow {
        val sentMap = mutableMapOf<String, WalletTransaction>()
        val recvMap = mutableMapOf<String, WalletTransaction>()

        fun emitMerged() {
            val merged = (sentMap + recvMap).values.sortedByDescending { it.timestamp }
            trySend(merged)
        }

        val sentQuery = rtdb.child("transactions").orderByChild("senderId").equalTo(uid)
        val recvQuery = rtdb.child("transactions").orderByChild("receiverId").equalTo(uid)

        val sentListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                sentMap.clear()
                for (child in snapshot.children) {
                    val tx = parseTransaction(child, uid) ?: continue
                    sentMap[tx.id] = tx
                }
                emitMerged()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        val recvListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                recvMap.clear()
                for (child in snapshot.children) {
                    val tx = parseTransaction(child, uid) ?: continue
                    recvMap[tx.id] = tx
                }
                emitMerged()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }

        sentQuery.addValueEventListener(sentListener)
        recvQuery.addValueEventListener(recvListener)
        awaitClose {
            sentQuery.removeEventListener(sentListener)
            recvQuery.removeEventListener(recvListener)
        }
    }

    fun observeUserTradeRequests(uid: String, onError: (String) -> Unit = {}): Flow<List<TradeRequest>> = callbackFlow {
        var buyList: List<TradeRequest> = emptyList()
        var sellList: List<TradeRequest> = emptyList()

        fun emitMerged() {
            trySend((buyList + sellList).sortedByDescending { it.createdAt })
        }

        val buyRef = rtdb.child(NODE_BUY_REQUESTS).orderByChild("userId").equalTo(uid)
        val sellRef = rtdb.child(NODE_SELL_REQUESTS).orderByChild("userId").equalTo(uid)

        val buyListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                buyList = snapshot.children.mapNotNull { parseTradeRequest(it, TradeRequestType.BUY) }
                emitMerged()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        val sellListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                sellList = snapshot.children.mapNotNull { parseTradeRequest(it, TradeRequestType.SELL) }
                emitMerged()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }

        buyRef.addValueEventListener(buyListener)
        sellRef.addValueEventListener(sellListener)
        awaitClose {
            buyRef.removeEventListener(buyListener)
            sellRef.removeEventListener(sellListener)
        }
    }

    fun observeAllTradeRequests(onError: (String) -> Unit = {}): Flow<List<TradeRequest>> = callbackFlow {
        var buyList: List<TradeRequest> = emptyList()
        var sellList: List<TradeRequest> = emptyList()

        fun emitMerged() {
            trySend(
                (buyList + sellList).sortedWith(
                    compareBy<TradeRequest> { if (it.status == TradeRequestStatus.PENDING) 0 else 1 }
                        .thenByDescending { it.createdAt }
                )
            )
        }

        val buyRef = rtdb.child(NODE_BUY_REQUESTS)
        val sellRef = rtdb.child(NODE_SELL_REQUESTS)

        val buyListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                buyList = snapshot.children.mapNotNull { parseTradeRequest(it, TradeRequestType.BUY) }
                emitMerged()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        val sellListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                sellList = snapshot.children.mapNotNull { parseTradeRequest(it, TradeRequestType.SELL) }
                emitMerged()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }

        buyRef.addValueEventListener(buyListener)
        sellRef.addValueEventListener(sellListener)
        awaitClose {
            buyRef.removeEventListener(buyListener)
            sellRef.removeEventListener(sellListener)
        }
    }

    suspend fun submitBuyRequest(
        profile: UserProfile,
        coins: Double,
        rateInr: Double,
        utrNumber: String,
        referenceId: String
    ): Result<TradeRequest> {
        return runCatching {
            if (profile.isBlocked) error("USER_BLOCKED")
            val cleanUtr = utrNumber.trim().uppercase()
            if (!FormatUtils.isValidUtr(cleanUtr)) error("INVALID_UTR")
            if (coins <= 0.0) error("INVALID_AMOUNT")

            val reqId = rtdb.child(NODE_BUY_REQUESTS).push().key ?: referenceId
            val inrAmount = coins * rateInr
            val payload = mapOf(
                "referenceId" to referenceId,
                "userId" to profile.uid,
                "userName" to profile.name.ifBlank { "Wallet User" },
                "userEmail" to profile.email,
                "type" to TradeRequestType.BUY.raw,
                "coins" to coins,
                "rateInr" to rateInr,
                "inrAmount" to inrAmount,
                "utrNumber" to cleanUtr,
                "merchantUpiId" to PaymentConfig.MERCHANT_UPI_ID,
                "status" to TradeRequestStatus.PENDING.raw,
                "createdAt" to ServerValue.TIMESTAMP
            )
            rtdb.child(NODE_BUY_REQUESTS).child(reqId).setValue(payload).await()
            TradeRequest(
                id = reqId,
                referenceId = referenceId,
                userId = profile.uid,
                userName = profile.name.ifBlank { "Wallet User" },
                userEmail = profile.email,
                type = TradeRequestType.BUY,
                coins = coins,
                rateInr = rateInr,
                inrAmount = inrAmount,
                utrNumber = cleanUtr,
                merchantUpiId = PaymentConfig.MERCHANT_UPI_ID,
                status = TradeRequestStatus.PENDING,
                createdAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun submitSellRequest(
        profile: UserProfile,
        coins: Double,
        rateInr: Double,
        userUpiId: String
    ): Result<TradeRequest> {
        return runCatching {
            if (profile.isBlocked) error("USER_BLOCKED")
            val cleanUpi = userUpiId.trim()
            if (!FormatUtils.isValidUpiId(cleanUpi)) error("INVALID_UPI")
            if (coins <= 0.0) error("INVALID_AMOUNT")

            val balanceSnap = rtdb.child("users").child(profile.uid).child("balance").get().await()
            val liveBalance = readDouble(balanceSnap)
            if (liveBalance < coins) error("INSUFFICIENT_BALANCE")

            val referenceId = FormatUtils.generateReferenceId()
            val reqId = rtdb.child(NODE_SELL_REQUESTS).push().key ?: referenceId
            val inrAmount = coins * rateInr
            val payload = mapOf(
                "referenceId" to referenceId,
                "userId" to profile.uid,
                "userName" to profile.name.ifBlank { "Wallet User" },
                "userEmail" to profile.email,
                "type" to TradeRequestType.SELL.raw,
                "coins" to coins,
                "rateInr" to rateInr,
                "inrAmount" to inrAmount,
                "userUpiId" to cleanUpi,
                "status" to TradeRequestStatus.PENDING.raw,
                "createdAt" to ServerValue.TIMESTAMP
            )
            rtdb.child(NODE_SELL_REQUESTS).child(reqId).setValue(payload).await()
            TradeRequest(
                id = reqId,
                referenceId = referenceId,
                userId = profile.uid,
                userName = profile.name.ifBlank { "Wallet User" },
                userEmail = profile.email,
                type = TradeRequestType.SELL,
                coins = coins,
                rateInr = rateInr,
                inrAmount = inrAmount,
                userUpiId = cleanUpi,
                status = TradeRequestStatus.PENDING,
                createdAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun approveTradeRequest(
        request: TradeRequest,
        adminNote: String = ""
    ): Result<Unit> {
        return runCatching {
            val node = if (request.type == TradeRequestType.BUY) NODE_BUY_REQUESTS else NODE_SELL_REQUESTS
            val reqRef = rtdb.child(node).child(request.id)

            val currentSnap = reqRef.get().await()
            val status = currentSnap.child("status").getValue(String::class.java).orEmpty()
            if (status != TradeRequestStatus.PENDING.raw) {
                error("ALREADY_PROCESSED")
            }

            val balRef = rtdb.child("users").child(request.userId).child("balance")
            val updated = if (request.type == TradeRequestType.BUY) {
                runBalanceTransaction(balRef) { current -> current + request.coins }
            } else {
                runBalanceTransaction(balRef) { current ->
                    if (current >= request.coins) current - request.coins else null
                }
            }
            if (!updated) {
                error(if (request.type == TradeRequestType.SELL) "INSUFFICIENT_BALANCE" else "BALANCE_UPDATE_FAILED")
            }

            val txId = rtdb.child("transactions").push().key ?: request.referenceId
            val isBuy = request.type == TradeRequestType.BUY
            val note = if (isBuy) {
                "UPI Buy • UTR: ${request.utrNumber}"
            } else {
                "UPI Sell • To: ${request.userUpiId}"
            }
            val txPayload = mapOf(
                "referenceId" to request.referenceId,
                "senderId" to if (isBuy) "SYSTEM_UPI" else request.userId,
                "senderName" to if (isBuy) "${PaymentConfig.MERCHANT_NAME} (${PaymentConfig.MERCHANT_UPI_ID})" else request.userName,
                "receiverId" to if (isBuy) request.userId else "SYSTEM_UPI",
                "receiverName" to if (isBuy) request.userName else "${PaymentConfig.MERCHANT_NAME} (${request.userUpiId})",
                "amount" to request.coins,
                "rateInr" to request.rateInr,
                "inrAmount" to request.inrAmount,
                "type" to if (isBuy) TxType.BUY.raw else TxType.SELL.raw,
                "note" to note.take(200),
                "timestamp" to ServerValue.TIMESTAMP
            )
            rtdb.child("transactions").child(txId).setValue(txPayload).await()

            reqRef.updateChildren(
                mapOf(
                    "status" to TradeRequestStatus.APPROVED.raw,
                    "adminNote" to adminNote.trim().take(200),
                    "processedAt" to ServerValue.TIMESTAMP
                )
            ).await()
        }
    }

    suspend fun rejectTradeRequest(
        request: TradeRequest,
        adminNote: String = ""
    ): Result<Unit> {
        return runCatching {
            val node = if (request.type == TradeRequestType.BUY) NODE_BUY_REQUESTS else NODE_SELL_REQUESTS
            val reqRef = rtdb.child(node).child(request.id)
            val currentSnap = reqRef.get().await()
            val status = currentSnap.child("status").getValue(String::class.java).orEmpty()
            if (status != TradeRequestStatus.PENDING.raw) {
                error("ALREADY_PROCESSED")
            }
            reqRef.updateChildren(
                mapOf(
                    "status" to TradeRequestStatus.REJECTED.raw,
                    "adminNote" to adminNote.trim().take(200),
                    "processedAt" to ServerValue.TIMESTAMP
                )
            ).await()
        }
    }

    /**
     * Looks up a recipient safely via the public directory index (no full /users scrape).
     */
    suspend fun findFirebaseRecipient(query: String): UserProfile? {
        val clean = query.trim()
        if (clean.isEmpty()) return null
        return runCatching {
            // 1. Mobile lookup
            if (FormatUtils.isValidMobile(clean)) {
                val snap = rtdb.child(NODE_DIRECTORY).child("by_mobile").child(clean).get().await()
                if (snap.exists()) return@runCatching parseDirectorySnapshot(snap)
            }
            // 2. Username lookup (@digicoin or handle)
            val dirKey = FormatUtils.sanitizeDirectoryKey(clean)
            if (dirKey.isNotBlank()) {
                val snap = rtdb.child(NODE_DIRECTORY).child("by_username").child(dirKey).get().await()
                if (snap.exists()) return@runCatching parseDirectorySnapshot(snap)
            }
            // 3. Direct UID lookup (if self or admin)
            if (clean.length > 15 && !clean.contains("@")) {
                val direct = rtdb.child("users").child(clean).get().await()
                if (direct.exists()) return@runCatching parseUserSnapshot(clean, direct)
            }
            null
        }.getOrNull()
    }

    suspend fun executeFirebaseTransfer(
        sender: UserProfile,
        recipient: UserProfile,
        coins: Double,
        rateInr: Double,
        note: String
    ): Result<WalletTransaction> {
        return runCatching {
            if (sender.isBlocked) error("USER_BLOCKED")
            if (sender.uid == recipient.uid) error("SELF_TRANSFER")
            val senderBalRef = rtdb.child("users").child(sender.uid).child("balance")
            val deducted = runBalanceTransaction(senderBalRef) { current ->
                if (current >= coins) current - coins else null
            }
            if (!deducted) error("INSUFFICIENT_BALANCE")

            val receiverBalRef = rtdb.child("users").child(recipient.uid).child("balance")
            val credited = runBalanceTransaction(receiverBalRef) { current -> current + coins }
            if (!credited) {
                runBalanceTransaction(senderBalRef) { current -> current + coins }
                error("TRANSFER_CREDIT_FAILED")
            }

            val refId = FormatUtils.generateReferenceId()
            val txId = rtdb.child("transactions").push().key ?: refId
            val inr = coins * rateInr
            val payload = mapOf(
                "referenceId" to refId,
                "senderId" to sender.uid,
                "senderName" to sender.name,
                "receiverId" to recipient.uid,
                "receiverName" to recipient.name,
                "amount" to coins,
                "rateInr" to rateInr,
                "inrAmount" to inr,
                "type" to TxType.SENT.raw,
                "note" to note.trim().take(200),
                "timestamp" to ServerValue.TIMESTAMP
            )
            rtdb.child("transactions").child(txId).setValue(payload).await()
            WalletTransaction(
                id = txId,
                referenceId = refId,
                senderId = sender.uid,
                senderName = sender.name,
                receiverId = recipient.uid,
                receiverName = recipient.name,
                amount = coins,
                rateInr = rateInr,
                inrAmount = inr,
                type = TxType.SENT,
                note = note.trim(),
                timestamp = System.currentTimeMillis()
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun runBalanceTransaction(
        ref: DatabaseReference,
        transform: (Double) -> Double?
    ): Boolean = suspendCancellableCoroutine { cont ->
        ref.runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                val curr = when (val v = currentData.value) {
                    is Double -> v
                    is Long -> v.toDouble()
                    is Int -> v.toDouble()
                    is String -> v.toDoubleOrNull() ?: 0.0
                    else -> 0.0
                }
                val next = transform(curr) ?: return Transaction.abort()
                currentData.value = next
                return Transaction.success(currentData)
            }

            override fun onComplete(
                error: DatabaseError?,
                committed: Boolean,
                currentData: DataSnapshot?
            ) {
                if (cont.isActive) {
                    cont.resume(error == null && committed) {}
                }
            }
        })
    }

    private fun readDouble(snap: DataSnapshot): Double {
        return when (val v = snap.value) {
            is Double -> v
            is Long -> v.toDouble()
            is Int -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun parseDirectorySnapshot(snap: DataSnapshot): UserProfile? {
        val uid = snap.child("uid").getValue(String::class.java)?.takeIf { it.isNotBlank() } ?: return null
        return UserProfile(
            uid = uid,
            name = snap.child("name").getValue(String::class.java) ?: "Wallet User",
            username = snap.child("username").getValue(String::class.java).orEmpty()
        )
    }

    private fun parseUserSnapshot(uid: String, snap: DataSnapshot): UserProfile {
        return UserProfile(
            uid = uid,
            name = snap.child("name").getValue(String::class.java) ?: "Wallet User",
            email = snap.child("email").getValue(String::class.java).orEmpty(),
            mobile = snap.child("mobile").getValue(String::class.java).orEmpty(),
            username = snap.child("username").getValue(String::class.java).orEmpty(),
            balance = readDouble(snap.child("balance")),
            isBlocked = snap.child("isBlocked").getValue(Boolean::class.java) ?: false,
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L
        )
    }

    private fun parseTransaction(child: DataSnapshot, currentUid: String): WalletTransaction? {
        val id = child.key ?: return null
        val senderId = child.child("senderId").getValue(String::class.java).orEmpty()
        val receiverId = child.child("receiverId").getValue(String::class.java).orEmpty()
        val isSent = senderId == currentUid
        val amount = readDouble(child.child("amount"))
        val rate = readDouble(child.child("rateInr")).takeIf { it > 0.0 } ?: FormatUtils.DEFAULT_RATE_INR
        val inr = readDouble(child.child("inrAmount")).takeIf { it > 0.0 } ?: (amount * rate)
        val typeRaw = child.child("type").getValue(String::class.java)?.lowercase()
        val resolvedType = when (typeRaw) {
            "buy" -> TxType.BUY
            "sell" -> TxType.SELL
            else -> if (isSent) TxType.SENT else TxType.RECEIVED
        }
        return WalletTransaction(
            id = id,
            referenceId = child.child("referenceId").getValue(String::class.java)
                ?: id.takeLast(8).uppercase(),
            senderId = senderId,
            senderName = child.child("senderName").getValue(String::class.java) ?: "User",
            receiverId = receiverId,
            receiverName = child.child("receiverName").getValue(String::class.java) ?: "User",
            amount = amount,
            rateInr = rate,
            inrAmount = inr,
            type = resolvedType,
            note = child.child("note").getValue(String::class.java).orEmpty(),
            timestamp = child.child("timestamp").getValue(Long::class.java) ?: 0L
        )
    }

    private fun parseTradeRequest(snap: DataSnapshot, fallbackType: TradeRequestType): TradeRequest? {
        val id = snap.key ?: return null
        val type = TradeRequestType.fromRaw(snap.child("type").getValue(String::class.java) ?: fallbackType.raw)
        val coins = readDouble(snap.child("coins"))
        val rate = readDouble(snap.child("rateInr")).takeIf { it > 0.0 } ?: FormatUtils.DEFAULT_RATE_INR
        val inr = readDouble(snap.child("inrAmount")).takeIf { it > 0.0 } ?: (coins * rate)
        return TradeRequest(
            id = id,
            referenceId = snap.child("referenceId").getValue(String::class.java) ?: id.takeLast(8).uppercase(),
            userId = snap.child("userId").getValue(String::class.java).orEmpty(),
            userName = snap.child("userName").getValue(String::class.java) ?: "User",
            userEmail = snap.child("userEmail").getValue(String::class.java).orEmpty(),
            type = type,
            coins = coins,
            rateInr = rate,
            inrAmount = inr,
            utrNumber = snap.child("utrNumber").getValue(String::class.java).orEmpty(),
            userUpiId = snap.child("userUpiId").getValue(String::class.java).orEmpty(),
            merchantUpiId = snap.child("merchantUpiId").getValue(String::class.java) ?: PaymentConfig.MERCHANT_UPI_ID,
            status = TradeRequestStatus.fromRaw(snap.child("status").getValue(String::class.java)),
            adminNote = snap.child("adminNote").getValue(String::class.java).orEmpty(),
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L,
            processedAt = snap.child("processedAt").getValue(Long::class.java) ?: 0L
        )
    }

    companion object {
        const val NODE_BUY_REQUESTS = "buy_requests"
        const val NODE_SELL_REQUESTS = "sell_requests"
        const val NODE_DIRECTORY = "directory"
    }
}

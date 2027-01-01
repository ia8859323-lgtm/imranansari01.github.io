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

    fun currentAuthEmail(): String? = runCatching { auth.currentUser?.email }.getOrNull()

    /**
     * Reloads the active Firebase Auth user so Admin changes to email or disabled/deleted status
     * in Firebase Console are detected immediately.
     */
    suspend fun reloadCurrentAuthUser(): Result<String?> {
        return runCatching {
            val user = auth.currentUser ?: return@runCatching null
            user.reload().await()
            auth.currentUser?.email?.let { FormatUtils.cleanEmail(it) }
        }
    }

    suspend fun registerWithFirebase(
        name: String,
        email: String,
        mobile: String,
        username: String,
        password: String
    ): Result<Pair<UserProfile, String?>> {
        return runCatching {
            val cleanName = name.trim()
            val cleanEmail = FormatUtils.cleanEmail(email)
            val cleanMobile = mobile.trim()
            val cleanUsername = username.trim().lowercase()
            if (!FormatUtils.isValidEmail(cleanEmail)) error("INVALID_EMAIL")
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
            // Omit "isBlocked" on initial write so creation succeeds on BOTH old and new database.rules.json
            val data = mapOf(
                "name" to profile.name,
                "email" to profile.email,
                "mobile" to profile.mobile,
                "username" to profile.username,
                "balance" to profile.balance,
                "createdAt" to ServerValue.TIMESTAMP
            )
            var dbWarning: String? = null
            val writeRes = runCatching {
                rtdb.child("users").child(user.uid).setValue(data).await()
            }
            if (writeRes.isFailure) {
                dbWarning = writeRes.exceptionOrNull()?.message ?: "Could not save user profile to Realtime Database"
            } else {
                runCatching { syncDirectoryEntry(profile) }
            }
            profile to dbWarning
        }
    }

    suspend fun signInWithFirebase(
        email: String,
        password: String
    ): Result<Pair<UserProfile, String?>> {
        return runCatching {
            val cleanEmail = FormatUtils.cleanEmail(email)
            if (!FormatUtils.isValidEmail(cleanEmail)) error("INVALID_EMAIL")
            val result = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = result.user ?: error("Sign in failed")
            runCatching { user.reload().await() }
            val freshAuthEmail = FormatUtils.cleanEmail(user.email ?: cleanEmail)
            val fallbackName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: freshAuthEmail.substringBefore("@")).ifBlank { "Wallet User" }
            val fallbackUsername = "${freshAuthEmail.substringBefore("@")}@digicoin"

            var dbWarning: String? = null
            val profile = try {
                val userRef = rtdb.child("users").child(user.uid)
                val snap = userRef.get().await()
                if (snap.exists()) {
                    val existing = parseUserSnapshot(user.uid, snap)
                    // If Admin changed the user's Auth email in Firebase Console, sync RTDB email automatically.
                    val synced = if (freshAuthEmail.isNotBlank() &&
                        !existing.email.equals(freshAuthEmail, ignoreCase = true)
                    ) {
                        runCatching { userRef.child("email").setValue(freshAuthEmail).await() }
                        existing.copy(email = freshAuthEmail)
                    } else {
                        existing
                    }
                    runCatching { syncDirectoryEntry(synced) }
                    synced
                } else {
                    // User was added directly in Firebase Console Authentication OR /users was deleted from RTDB.
                    val created = UserProfile(
                        uid = user.uid,
                        name = fallbackName,
                        email = freshAuthEmail,
                        username = fallbackUsername,
                        balance = PaymentConfig.INITIAL_SIGNUP_BALANCE,
                        isBlocked = false,
                        createdAt = System.currentTimeMillis()
                    )
                    val writeRes = runCatching {
                        userRef.setValue(
                            mapOf(
                                "name" to created.name,
                                "email" to created.email,
                                "mobile" to "",
                                "username" to created.username,
                                "balance" to created.balance,
                                "createdAt" to ServerValue.TIMESTAMP
                            )
                        ).await()
                    }
                    if (writeRes.isFailure) {
                        dbWarning = writeRes.exceptionOrNull()?.message
                    } else {
                        runCatching { syncDirectoryEntry(created) }
                    }
                    created
                }
            } catch (e: Exception) {
                // Never block a valid Firebase Auth login due to transient RTDB/rule error.
                dbWarning = e.message
                UserProfile(
                    uid = user.uid,
                    name = fallbackName,
                    email = freshAuthEmail,
                    username = fallbackUsername,
                    balance = PaymentConfig.INITIAL_SIGNUP_BALANCE,
                    isBlocked = false,
                    createdAt = System.currentTimeMillis()
                )
            }
            profile to dbWarning
        }
    }

    suspend fun refreshUserProfile(uid: String): Result<UserProfile> {
        return runCatching {
            val freshAuthEmail = reloadCurrentAuthUser().getOrNull()
                ?: currentAuthEmail()?.let { FormatUtils.cleanEmail(it) }
                ?: ""
            val userRef = rtdb.child("users").child(uid)
            val snap = userRef.get().await()
            if (snap.exists()) {
                val parsed = parseUserSnapshot(uid, snap)
                val synced = if (freshAuthEmail.isNotBlank() &&
                    !parsed.email.equals(freshAuthEmail, ignoreCase = true)
                ) {
                    runCatching { userRef.child("email").setValue(freshAuthEmail).await() }
                    parsed.copy(email = freshAuthEmail)
                } else {
                    parsed
                }
                runCatching { syncDirectoryEntry(synced) }
                synced
            } else {
                val user = auth.currentUser
                val name = (user?.displayName?.takeIf { it.isNotBlank() }
                    ?: freshAuthEmail.substringBefore("@")).ifBlank { "Wallet User" }
                val created = UserProfile(
                    uid = uid,
                    name = name,
                    email = freshAuthEmail,
                    username = if (freshAuthEmail.isNotBlank()) "${freshAuthEmail.substringBefore("@")}@digicoin" else "",
                    balance = PaymentConfig.INITIAL_SIGNUP_BALANCE,
                    isBlocked = false,
                    createdAt = System.currentTimeMillis()
                )
                userRef.setValue(
                    mapOf(
                        "name" to created.name,
                        "email" to created.email,
                        "mobile" to "",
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

    /**
     * Auto-creates /users/{uid} in Realtime Database if missing (e.g., deleted in Firebase Console
     * or failed earlier during signup). Omits isBlocked for compatibility with old and new rules.
     */
    suspend fun ensureUserProfileInRtdb(uid: String, hintProfile: UserProfile?): Result<UserProfile> {
        return runCatching {
            val user = auth.currentUser
            val freshEmail = FormatUtils.cleanEmail(
                user?.email?.takeIf { it.isNotBlank() } ?: hintProfile?.email.orEmpty()
            )
            if (freshEmail.isBlank()) error("MISSING_EMAIL")
            val name = (hintProfile?.name?.takeIf { it.isNotBlank() }
                ?: user?.displayName?.takeIf { it.isNotBlank() }
                ?: freshEmail.substringBefore("@")).ifBlank { "Wallet User" }
            val username = hintProfile?.username?.takeIf { it.isNotBlank() }
                ?: "${freshEmail.substringBefore("@")}@digicoin"
            val mobile = hintProfile?.mobile.orEmpty()

            val userRef = rtdb.child("users").child(uid)
            val created = UserProfile(
                uid = uid,
                name = name,
                email = freshEmail,
                mobile = mobile,
                username = username,
                balance = PaymentConfig.INITIAL_SIGNUP_BALANCE,
                isBlocked = false,
                createdAt = System.currentTimeMillis()
            )
            userRef.setValue(
                mapOf(
                    "name" to created.name,
                    "email" to created.email,
                    "mobile" to created.mobile,
                    "username" to created.username,
                    "balance" to created.balance,
                    "createdAt" to ServerValue.TIMESTAMP
                )
            ).await()
            runCatching { syncDirectoryEntry(created) }
            created
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return runCatching {
            val clean = FormatUtils.cleanEmail(email)
            if (!FormatUtils.isValidEmail(clean)) error("INVALID_EMAIL")
            auth.sendPasswordResetEmail(clean).await()
        }
    }

    suspend fun syncDirectoryEntry(profile: UserProfile) {
        val cleanUid = profile.uid.trim()
        if (cleanUid.isBlank()) return
        val cleanName = profile.name.trim().ifBlank { "Wallet User" }.take(100)
        val cleanUsername = profile.username.trim().lowercase()
        val entry = mapOf(
            "uid" to cleanUid,
            "name" to cleanName,
            "username" to cleanUsername
        )
        // Wrap each index write independently so a rule error on one node never blocks the others
        if (FormatUtils.isSafeRtdbKey(cleanUid)) {
            runCatching {
                rtdb.child(NODE_DIRECTORY).child("by_uid").child(cleanUid).setValue(entry).await()
            }
        }
        if (cleanUsername.isNotBlank()) {
            val key = FormatUtils.sanitizeDirectoryKey(cleanUsername)
            if (key.isNotBlank()) {
                runCatching {
                    rtdb.child(NODE_DIRECTORY).child("by_username").child(key).setValue(entry).await()
                }
            }
        }
        val normalizedMobile = FormatUtils.normalizeMobile(profile.mobile)
        if (normalizedMobile.isNotEmpty()) {
            runCatching {
                rtdb.child(NODE_DIRECTORY).child("by_mobile").child(normalizedMobile).setValue(entry).await()
            }
        }
    }

    fun signOut() {
        runCatching { auth.signOut() }
    }

    fun observeFirebaseUser(uid: String, onError: (String) -> Unit = {}): Flow<UserProfile?> = callbackFlow {
        val ref = rtdb.child("users").child(uid)
        runCatching { ref.keepSynced(true) }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val parsed = parseUserSnapshot(uid, snapshot)
                    val authEmail = currentAuthEmail()?.let { FormatUtils.cleanEmail(it) }
                    val merged = if (!authEmail.isNullOrBlank() &&
                        !parsed.email.equals(authEmail, ignoreCase = true)
                    ) {
                        parsed.copy(email = authEmail)
                    } else {
                        parsed
                    }
                    trySend(merged)
                } else {
                    // Emit null so ViewModel immediately recreates /users/{uid} if deleted in Console
                    trySend(null)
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

    sealed class RecipientLookupOutcome {
        data class Found(val profile: UserProfile) : RecipientLookupOutcome()
        data object NotFound : RecipientLookupOutcome()
        data class UidMismatch(val expectedUid: String) : RecipientLookupOutcome()
        data class LookupError(val message: String) : RecipientLookupOutcome()
    }

    private suspend fun readDirectoryNode(path: DatabaseReference): Result<UserProfile?> {
        return runCatching {
            val snap = path.get().await()
            if (snap.exists()) parseDirectorySnapshot(snap) else null
        }
    }

    private suspend fun lookupByUsernameVariants(rawUsername: String): Pair<UserProfile?, Throwable?> {
        val clean = rawUsername.trim()
        if (clean.isEmpty()) return null to null
        val candidates = mutableListOf(clean)
        if (!clean.contains("@") && clean.length <= 40) {
            candidates.add("$clean@digicoin")
        }
        var lastError: Throwable? = null
        for (candidate in candidates) {
            val dirKey = FormatUtils.sanitizeDirectoryKey(candidate)
            if (dirKey.isBlank() || !FormatUtils.isSafeRtdbKey(dirKey)) continue
            val res = readDirectoryNode(rtdb.child(NODE_DIRECTORY).child("by_username").child(dirKey))
            if (res.isSuccess) {
                val found = res.getOrNull()
                if (found != null) return found to null
            } else {
                lastError = res.exceptionOrNull()
            }
        }
        return null to lastError
    }

    /**
     * Looks up a scanned DigiCoin QR using UID, mobile, and username fallbacks.
     * When the QR carries a UID, any mobile/username hit MUST match that exact UID to avoid paying the wrong user.
     */
    suspend fun findFirebaseRecipientByQr(qr: ParsedQrResult.DigiCoin): RecipientLookupOutcome {
        val expectedUid = qr.uid.trim()
        var sawMismatch = false
        var directoryRuleError: String? = null
        var networkError: String? = null

        fun recordError(err: Throwable?, isByUidRuleCheck: Boolean) {
            val msg = err?.message.orEmpty()
            if (msg.contains("permission denied", ignoreCase = true)) {
                if (isByUidRuleCheck) directoryRuleError = msg
            } else if (msg.isNotBlank()) {
                networkError = msg
            }
        }

        // 1. Exact UID lookup via directory/by_uid (case-sensitive!)
        if (expectedUid.isNotBlank() && FormatUtils.isSafeRtdbKey(expectedUid)) {
            val res = readDirectoryNode(rtdb.child(NODE_DIRECTORY).child("by_uid").child(expectedUid))
            if (res.isSuccess) {
                val found = res.getOrNull()
                if (found != null && found.uid == expectedUid) {
                    return RecipientLookupOutcome.Found(found)
                }
            } else {
                recordError(res.exceptionOrNull(), isByUidRuleCheck = true)
            }
        }

        // 2. Normalized mobile lookup (works on both old and new RTDB rules)
        val normMobile = FormatUtils.normalizeMobile(qr.mobile)
        if (normMobile.isNotEmpty()) {
            val res = readDirectoryNode(rtdb.child(NODE_DIRECTORY).child("by_mobile").child(normMobile))
            if (res.isSuccess) {
                val found = res.getOrNull()
                if (found != null) {
                    if (expectedUid.isBlank() || found.uid == expectedUid) {
                        return RecipientLookupOutcome.Found(found)
                    } else {
                        sawMismatch = true
                    }
                }
            } else {
                recordError(res.exceptionOrNull(), isByUidRuleCheck = false)
            }
        }

        // 3. Username lookup (works on both old and new RTDB rules)
        if (qr.username.isNotBlank()) {
            val (found, err) = lookupByUsernameVariants(qr.username)
            if (found != null) {
                if (expectedUid.isBlank() || found.uid == expectedUid) {
                    return RecipientLookupOutcome.Found(found)
                } else {
                    sawMismatch = true
                }
            } else if (err != null) {
                recordError(err, isByUidRuleCheck = false)
            }
        }

        // 4. Direct /users/{uid} lookup (works for self or admin)
        if (expectedUid.isNotBlank() && FormatUtils.isSafeRtdbKey(expectedUid)) {
            val directRes = runCatching {
                val direct = rtdb.child("users").child(expectedUid).get().await()
                if (direct.exists()) parseUserSnapshot(expectedUid, direct) else null
            }
            if (directRes.isSuccess) {
                val found = directRes.getOrNull()
                if (found != null) return RecipientLookupOutcome.Found(found)
            }
        }

        if (sawMismatch) return RecipientLookupOutcome.UidMismatch(expectedUid)
        if (directoryRuleError != null) return RecipientLookupOutcome.LookupError(directoryRuleError!!)
        if (networkError != null) return RecipientLookupOutcome.LookupError(networkError!!)
        return RecipientLookupOutcome.NotFound
    }

    /**
     * Looks up a recipient safely via directory indexes (by_mobile, by_username, by_uid) without exposing /users root.
     */
    suspend fun findFirebaseRecipientDetailed(query: String): RecipientLookupOutcome {
        val clean = query.trim()
        if (clean.isEmpty()) return RecipientLookupOutcome.NotFound
        var directoryRuleError: String? = null
        var networkError: String? = null

        fun recordError(err: Throwable?, isByUidRuleCheck: Boolean) {
            val msg = err?.message.orEmpty()
            if (msg.contains("permission denied", ignoreCase = true)) {
                if (isByUidRuleCheck) directoryRuleError = msg
            } else if (msg.isNotBlank()) {
                networkError = msg
            }
        }

        // 1. Mobile lookup (normalized to 10 digits)
        val normMobile = FormatUtils.normalizeMobile(clean)
        if (normMobile.isNotEmpty()) {
            val res = readDirectoryNode(rtdb.child(NODE_DIRECTORY).child("by_mobile").child(normMobile))
            if (res.isSuccess) {
                res.getOrNull()?.let { return RecipientLookupOutcome.Found(it) }
            } else {
                recordError(res.exceptionOrNull(), isByUidRuleCheck = false)
            }
        }

        // 2. Username lookup (@digicoin or bare handle)
        val (byUser, userErr) = lookupByUsernameVariants(clean)
        if (byUser != null) return RecipientLookupOutcome.Found(byUser)
        if (userErr != null) recordError(userErr, isByUidRuleCheck = false)

        // 3. Exact case-sensitive UID lookup via directory/by_uid
        if (clean.length >= 10 && !clean.contains("@") && FormatUtils.isSafeRtdbKey(clean)) {
            val res = readDirectoryNode(rtdb.child(NODE_DIRECTORY).child("by_uid").child(clean))
            if (res.isSuccess) {
                res.getOrNull()?.let { return RecipientLookupOutcome.Found(it) }
            } else {
                recordError(res.exceptionOrNull(), isByUidRuleCheck = true)
            }

            // 4. Direct /users/{uid} fallback (works for self or admin)
            val directRes = runCatching {
                val direct = rtdb.child("users").child(clean).get().await()
                if (direct.exists()) parseUserSnapshot(clean, direct) else null
            }
            if (directRes.isSuccess) {
                directRes.getOrNull()?.let { return RecipientLookupOutcome.Found(it) }
            }
        }

        if (directoryRuleError != null) return RecipientLookupOutcome.LookupError(directoryRuleError!!)
        if (networkError != null) return RecipientLookupOutcome.LookupError(networkError!!)
        return RecipientLookupOutcome.NotFound
    }

    suspend fun findFirebaseRecipient(query: String): UserProfile? {
        return (findFirebaseRecipientDetailed(query) as? RecipientLookupOutcome.Found)?.profile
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
            if (!FormatUtils.isSafeRtdbKey(sender.uid) || !FormatUtils.isSafeRtdbKey(recipient.uid)) {
                error("INVALID_RECIPIENT")
            }
            val cleanCoins = FormatUtils.roundCoins(coins)
            if (cleanCoins <= 0.0) error("INVALID_AMOUNT")

            val senderBalSnap = rtdb.child("users").child(sender.uid).child("balance").get().await()
            val liveBalance = readDouble(senderBalSnap)
            if (liveBalance + 1e-9 < cleanCoins) error("INSUFFICIENT_BALANCE")

            val refId = FormatUtils.generateReferenceId()
            val txId = rtdb.child("transactions").push().key ?: error("TX_ID_FAILED")
            val inr = FormatUtils.roundCoins(cleanCoins * rateInr)
            val safeSenderName = sender.name.trim().ifBlank { "Wallet User" }.take(150)
            val safeRecipientName = recipient.name.trim().ifBlank { "Wallet User" }.take(150)
            val safeNote = note.trim().take(200)
            val payload = mapOf(
                "referenceId" to refId,
                "senderId" to sender.uid,
                "senderName" to safeSenderName,
                "receiverId" to recipient.uid,
                "receiverName" to safeRecipientName,
                "amount" to cleanCoins,
                "rateInr" to rateInr,
                "inrAmount" to inr,
                "type" to TxType.SENT.raw,
                "note" to safeNote,
                "timestamp" to ServerValue.TIMESTAMP
            )

            // Single atomic multi-path write validated by database.rules.json (no split-brain or read of receiver balance)
            val updates = hashMapOf<String, Any>(
                "users/${sender.uid}/balance" to ServerValue.increment(-cleanCoins),
                "users/${sender.uid}/lastTxId" to txId,
                "users/${recipient.uid}/balance" to ServerValue.increment(cleanCoins),
                "users/${recipient.uid}/lastTxId" to txId,
                "transactions/$txId" to payload
            )
            rtdb.updateChildren(updates).await()

            WalletTransaction(
                id = txId,
                referenceId = refId,
                senderId = sender.uid,
                senderName = safeSenderName,
                receiverId = recipient.uid,
                receiverName = safeRecipientName,
                amount = cleanCoins,
                rateInr = rateInr,
                inrAmount = inr,
                type = TxType.SENT,
                note = safeNote,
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

    private fun readLong(snap: DataSnapshot): Long {
        return when (val v = snap.value) {
            is Long -> v
            is Int -> v.toLong()
            is Double -> v.toLong()
            is String -> v.toLongOrNull() ?: 0L
            else -> 0L
        }
    }

    private fun readBoolean(snap: DataSnapshot): Boolean {
        return when (val v = snap.value) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true) || v == "1"
            is Long -> v != 0L
            is Int -> v != 0
            else -> false
        }
    }

    private fun readString(snap: DataSnapshot): String {
        return when (val v = snap.value) {
            is String -> v
            null -> ""
            else -> v.toString()
        }
    }

    private fun parseDirectorySnapshot(snap: DataSnapshot): UserProfile? {
        val uid = readString(snap.child("uid")).takeIf { it.isNotBlank() } ?: return null
        return UserProfile(
            uid = uid,
            name = readString(snap.child("name")).ifBlank { "Wallet User" },
            username = readString(snap.child("username"))
        )
    }

    private fun parseUserSnapshot(uid: String, snap: DataSnapshot): UserProfile {
        return UserProfile(
            uid = uid,
            name = readString(snap.child("name")).ifBlank { "Wallet User" },
            email = readString(snap.child("email")),
            mobile = readString(snap.child("mobile")),
            username = readString(snap.child("username")),
            balance = readDouble(snap.child("balance")),
            isBlocked = readBoolean(snap.child("isBlocked")),
            createdAt = readLong(snap.child("createdAt"))
        )
    }

    private fun parseTransaction(child: DataSnapshot, currentUid: String): WalletTransaction? {
        val id = child.key ?: return null
        val senderId = readString(child.child("senderId"))
        val receiverId = readString(child.child("receiverId"))
        val isSent = senderId == currentUid
        val amount = readDouble(child.child("amount"))
        val rate = readDouble(child.child("rateInr")).takeIf { it > 0.0 } ?: FormatUtils.DEFAULT_RATE_INR
        val inr = readDouble(child.child("inrAmount")).takeIf { it > 0.0 } ?: (amount * rate)
        val typeRaw = readString(child.child("type")).lowercase()
        val resolvedType = when (typeRaw) {
            "buy" -> TxType.BUY
            "sell" -> TxType.SELL
            else -> if (isSent) TxType.SENT else TxType.RECEIVED
        }
        return WalletTransaction(
            id = id,
            referenceId = readString(child.child("referenceId")).ifBlank { id.takeLast(8).uppercase() },
            senderId = senderId,
            senderName = readString(child.child("senderName")).ifBlank { "User" },
            receiverId = receiverId,
            receiverName = readString(child.child("receiverName")).ifBlank { "User" },
            amount = amount,
            rateInr = rate,
            inrAmount = inr,
            type = resolvedType,
            note = readString(child.child("note")),
            timestamp = readLong(child.child("timestamp"))
        )
    }

    private fun parseTradeRequest(snap: DataSnapshot, fallbackType: TradeRequestType): TradeRequest? {
        val id = snap.key ?: return null
        val type = TradeRequestType.fromRaw(readString(snap.child("type")).ifBlank { fallbackType.raw })
        val coins = readDouble(snap.child("coins"))
        val rate = readDouble(snap.child("rateInr")).takeIf { it > 0.0 } ?: FormatUtils.DEFAULT_RATE_INR
        val inr = readDouble(snap.child("inrAmount")).takeIf { it > 0.0 } ?: (coins * rate)
        return TradeRequest(
            id = id,
            referenceId = readString(snap.child("referenceId")).ifBlank { id.takeLast(8).uppercase() },
            userId = readString(snap.child("userId")),
            userName = readString(snap.child("userName")).ifBlank { "User" },
            userEmail = readString(snap.child("userEmail")),
            type = type,
            coins = coins,
            rateInr = rate,
            inrAmount = inr,
            utrNumber = readString(snap.child("utrNumber")),
            userUpiId = readString(snap.child("userUpiId")),
            merchantUpiId = readString(snap.child("merchantUpiId")).ifBlank { PaymentConfig.MERCHANT_UPI_ID },
            status = TradeRequestStatus.fromRaw(readString(snap.child("status"))),
            adminNote = readString(snap.child("adminNote")),
            createdAt = readLong(snap.child("createdAt")),
            processedAt = readLong(snap.child("processedAt"))
        )
    }

    companion object {
        const val NODE_BUY_REQUESTS = "buy_requests"
        const val NODE_SELL_REQUESTS = "sell_requests"
        const val NODE_DIRECTORY = "directory"
    }
}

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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Connects directly to the existing Firebase project (cardpay-50c00)
 * using a schema compatible with index with comments.html:
 * - users/{uid}: { name, email, balance, mobile, username, createdAt }
 * - transactions/{pushId}: { senderId, senderName, receiverId, receiverName, amount, timestamp, ... }
 *
 * Also supports an offline Local Demo Mode fallback backed by PreferencesManager.
 */
class WalletRepository(
    private val prefs: PreferencesManager
) {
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
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("User creation returned null")
            runCatching {
                user.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()
                ).await()
            }
            val profile = UserProfile(
                uid = user.uid,
                name = name.trim(),
                email = email.trim(),
                mobile = mobile.trim(),
                username = username.trim().lowercase(),
                balance = 100.0,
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
            prefs.setBackendMode(BackendMode.FIREBASE)
            profile
        }
    }

    suspend fun signInWithFirebase(email: String, password: String): Result<UserProfile> {
        return runCatching {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Sign in failed")
            val snap = rtdb.child("users").child(user.uid).get().await()
            val profile = if (snap.exists()) {
                parseUserSnapshot(user.uid, snap)
            } else {
                val created = UserProfile(
                    uid = user.uid,
                    name = user.displayName ?: email.substringBefore("@"),
                    email = user.email ?: email,
                    username = "${email.substringBefore("@")}@digicoin",
                    balance = 100.0,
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
                created
            }
            prefs.setBackendMode(BackendMode.FIREBASE)
            profile
        }
    }

    fun startDemoSession(
        name: String,
        email: String,
        mobile: String,
        username: String
    ): Pair<UserProfile, List<WalletTransaction>> {
        val cleanName = name.ifBlank { "Imran Ansari" }
        val cleanMobile = mobile.ifBlank { "9876543210" }
        val cleanEmail = email.ifBlank { "imran@digicoin.app" }
        val cleanUser = username.ifBlank { "imran@digicoin" }
        val existing = prefs.loadDemoUser()
        val profile = existing?.copy(
            name = cleanName,
            email = cleanEmail,
            mobile = cleanMobile,
            username = cleanUser
        ) ?: UserProfile(
            uid = "demo_${cleanMobile}",
            name = cleanName,
            email = cleanEmail,
            mobile = cleanMobile,
            username = cleanUser,
            balance = 100.0,
            createdAt = System.currentTimeMillis()
        )
        prefs.setBackendMode(BackendMode.DEMO)
        prefs.setDemoLoggedIn(true)
        prefs.saveDemoUser(profile)

        var txList = prefs.loadDemoTransactions()
        if (txList.isEmpty()) {
            val now = System.currentTimeMillis()
            txList = listOf(
                WalletTransaction(
                    id = "seed_1",
                    referenceId = "DCW-WELCOME1",
                    senderId = "SYSTEM",
                    senderName = "Imran Coin Mint",
                    receiverId = profile.uid,
                    receiverName = profile.name,
                    amount = 100.0,
                    rateInr = FormatUtils.DEFAULT_RATE_INR,
                    inrAmount = 1000.0,
                    type = TxType.BUY,
                    note = "Welcome bonus coins",
                    timestamp = now - 86_400_000L * 2
                ),
                WalletTransaction(
                    id = "seed_2",
                    referenceId = "DCW-DEMO002",
                    senderId = "demo_9111222333",
                    senderName = "Rahul (friend@digicoin)",
                    receiverId = profile.uid,
                    receiverName = profile.name,
                    amount = 25.0,
                    rateInr = FormatUtils.DEFAULT_RATE_INR,
                    inrAmount = 250.0,
                    type = TxType.RECEIVED,
                    note = "Demo referral reward",
                    timestamp = now - 43_200_000L
                )
            )
            prefs.saveDemoUser(profile.copy(balance = 125.0))
            prefs.saveDemoTransactions(txList)
            return profile.copy(balance = 125.0) to txList
        }
        return profile to txList
    }

    fun signOut() {
        runCatching { auth.signOut() }
        prefs.clearDemoSession()
    }

    fun observeFirebaseUser(uid: String): Flow<UserProfile?> = callbackFlow {
        val ref = rtdb.child("users").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    trySend(parseUserSnapshot(uid, snapshot))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                // Keep last state
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeFirebaseTransactions(uid: String): Flow<List<WalletTransaction>> = callbackFlow {
        val ref = rtdb.child("transactions")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val items = mutableListOf<WalletTransaction>()
                for (child in snapshot.children) {
                    val senderId = child.child("senderId").getValue(String::class.java).orEmpty()
                    val receiverId = child.child("receiverId").getValue(String::class.java).orEmpty()
                    if (senderId == uid || receiverId == uid) {
                        val isSent = senderId == uid
                        val amount = child.child("amount").getValue(Double::class.java)
                            ?: child.child("amount").getValue(Long::class.java)?.toDouble()
                            ?: 0.0
                        val rate = child.child("rateInr").getValue(Double::class.java)
                            ?: FormatUtils.DEFAULT_RATE_INR
                        val inr = child.child("inrAmount").getValue(Double::class.java)
                            ?: (amount * rate)
                        val typeRaw = child.child("type").getValue(String::class.java)?.lowercase()
                        val resolvedType = when (typeRaw) {
                            "buy" -> TxType.BUY
                            "sell" -> TxType.SELL
                            else -> if (isSent) TxType.SENT else TxType.RECEIVED
                        }
                        val tx = WalletTransaction(
                            id = child.key.orEmpty(),
                            referenceId = child.child("referenceId").getValue(String::class.java)
                                ?: child.key.orEmpty().takeLast(8).uppercase(),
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
                        items.add(tx)
                    }
                }
                trySend(items.sortedByDescending { it.timestamp })
            }

            override fun onCancelled(error: DatabaseError) {
                // Keep last state
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun findFirebaseRecipient(query: String): UserProfile? {
        val clean = query.trim()
        if (clean.isEmpty()) return null
        return runCatching {
            // Direct UID match first
            if (clean.length > 15 && !clean.contains("@")) {
                val direct = rtdb.child("users").child(clean).get().await()
                if (direct.exists()) return@runCatching parseUserSnapshot(clean, direct)
            }
            // Otherwise search users node by mobile, username, or email
            val allUsers = rtdb.child("users").get().await()
            val lower = clean.lowercase()
            for (child in allUsers.children) {
                val uid = child.key ?: continue
                val mobile = child.child("mobile").getValue(String::class.java).orEmpty()
                val username = child.child("username").getValue(String::class.java).orEmpty().lowercase()
                val email = child.child("email").getValue(String::class.java).orEmpty().lowercase()
                if (uid == clean || mobile == clean || username == lower || email == lower) {
                    return@runCatching parseUserSnapshot(uid, child)
                }
            }
            null
        }.getOrNull()
    }

    suspend fun executeFirebaseTrade(
        profile: UserProfile,
        isBuy: Boolean,
        coins: Double,
        rateInr: Double
    ): Result<WalletTransaction> {
        return runCatching {
            val balanceRef = rtdb.child("users").child(profile.uid).child("balance")
            val success = runBalanceTransaction(balanceRef) { current ->
                if (isBuy) {
                    current + coins
                } else {
                    if (current >= coins) current - coins else null
                }
            }
            if (!success) {
                error("INSUFFICIENT_BALANCE")
            }
            val refId = FormatUtils.generateReferenceId()
            val txId = rtdb.child("transactions").push().key ?: refId
            val inr = coins * rateInr
            val payload = mapOf(
                "referenceId" to refId,
                "senderId" to if (isBuy) "SYSTEM_MARKET" else profile.uid,
                "senderName" to if (isBuy) "Digital Coin Market" else profile.name,
                "receiverId" to if (isBuy) profile.uid else "SYSTEM_MARKET",
                "receiverName" to if (isBuy) profile.name else "Digital Coin Market",
                "amount" to coins,
                "rateInr" to rateInr,
                "inrAmount" to inr,
                "type" to if (isBuy) TxType.BUY.raw else TxType.SELL.raw,
                "note" to if (isBuy) "Simulated Buy Trade" else "Simulated Sell Trade",
                "timestamp" to ServerValue.TIMESTAMP
            )
            rtdb.child("transactions").child(txId).setValue(payload).await()
            WalletTransaction(
                id = txId,
                referenceId = refId,
                senderId = payload["senderId"] as String,
                senderName = payload["senderName"] as String,
                receiverId = payload["receiverId"] as String,
                receiverName = payload["receiverName"] as String,
                amount = coins,
                rateInr = rateInr,
                inrAmount = inr,
                type = if (isBuy) TxType.BUY else TxType.SELL,
                note = payload["note"] as String,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    suspend fun executeFirebaseTransfer(
        sender: UserProfile,
        recipient: UserProfile,
        coins: Double,
        rateInr: Double,
        note: String
    ): Result<WalletTransaction> {
        return runCatching {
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
                "note" to note.trim(),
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

    private suspend fun runBalanceTransaction(
        ref: DatabaseReference,
        transform: (Double) -> Double?
    ): Boolean = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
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

    private fun parseUserSnapshot(uid: String, snap: DataSnapshot): UserProfile {
        val balance = when (val v = snap.child("balance").value) {
            is Double -> v
            is Long -> v.toDouble()
            is Int -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
        return UserProfile(
            uid = uid,
            name = snap.child("name").getValue(String::class.java) ?: "Wallet User",
            email = snap.child("email").getValue(String::class.java).orEmpty(),
            mobile = snap.child("mobile").getValue(String::class.java).orEmpty(),
            username = snap.child("username").getValue(String::class.java).orEmpty(),
            balance = balance,
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L
        )
    }

    fun demoContacts(): List<UserProfile> = listOf(
        UserProfile(
            uid = "demo_9876500001",
            name = "Aarav Sharma",
            email = "aarav@digicoin.app",
            mobile = "9876500001",
            username = "aarav@digicoin"
        ),
        UserProfile(
            uid = "demo_9111222333",
            name = "Rahul Verma",
            email = "rahul@digicoin.app",
            mobile = "9111222333",
            username = "friend@digicoin"
        )
    )
}

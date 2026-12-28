package com.imran.digitalcoin.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

class PreferencesManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLanguage(): AppLanguage {
        val code = prefs.getString(KEY_LANGUAGE, AppLanguage.HINDI.code)
        return if (code == AppLanguage.ENGLISH.code) AppLanguage.ENGLISH else AppLanguage.HINDI
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun isPinEnabled(): Boolean {
        return prefs.getString(KEY_PIN_HASH, null) != null
    }

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, hash)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val savedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        return hashPin(pin, salt) == savedHash
    }

    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
    }

    fun getBackendMode(): BackendMode {
        val mode = prefs.getString(KEY_MODE, BackendMode.FIREBASE.name)
        return runCatching { BackendMode.valueOf(mode ?: BackendMode.FIREBASE.name) }
            .getOrDefault(BackendMode.FIREBASE)
    }

    fun setBackendMode(mode: BackendMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun isDemoLoggedIn(): Boolean = prefs.getBoolean(KEY_DEMO_LOGGED_IN, false)

    fun setDemoLoggedIn(loggedIn: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_LOGGED_IN, loggedIn).apply()
    }

    fun saveDemoUser(user: UserProfile) {
        val json = JSONObject().apply {
            put("uid", user.uid)
            put("name", user.name)
            put("email", user.email)
            put("mobile", user.mobile)
            put("username", user.username)
            put("balance", user.balance)
            put("createdAt", user.createdAt)
        }
        prefs.edit().putString(KEY_DEMO_USER, json.toString()).apply()
    }

    fun loadDemoUser(): UserProfile? {
        val raw = prefs.getString(KEY_DEMO_USER, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            UserProfile(
                uid = obj.optString("uid"),
                name = obj.optString("name"),
                email = obj.optString("email"),
                mobile = obj.optString("mobile"),
                username = obj.optString("username"),
                balance = obj.optDouble("balance", 100.0),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    fun saveDemoTransactions(list: List<WalletTransaction>) {
        val arr = JSONArray()
        list.forEach { tx ->
            arr.put(JSONObject().apply {
                put("id", tx.id)
                put("referenceId", tx.referenceId)
                put("senderId", tx.senderId)
                put("senderName", tx.senderName)
                put("receiverId", tx.receiverId)
                put("receiverName", tx.receiverName)
                put("amount", tx.amount)
                put("rateInr", tx.rateInr)
                put("inrAmount", tx.inrAmount)
                put("type", tx.type.raw)
                put("note", tx.note)
                put("timestamp", tx.timestamp)
            })
        }
        prefs.edit().putString(KEY_DEMO_TX, arr.toString()).apply()
    }

    fun loadDemoTransactions(): List<WalletTransaction> {
        val raw = prefs.getString(KEY_DEMO_TX, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                val typeRaw = o.optString("type")
                WalletTransaction(
                    id = o.optString("id"),
                    referenceId = o.optString("referenceId"),
                    senderId = o.optString("senderId"),
                    senderName = o.optString("senderName"),
                    receiverId = o.optString("receiverId"),
                    receiverName = o.optString("receiverName"),
                    amount = o.optDouble("amount", 0.0),
                    rateInr = o.optDouble("rateInr", FormatUtils.DEFAULT_RATE_INR),
                    inrAmount = o.optDouble("inrAmount", 0.0),
                    type = TxType.fromRaw(typeRaw, true),
                    note = o.optString("note"),
                    timestamp = o.optLong("timestamp", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun clearDemoSession() {
        prefs.edit()
            .putBoolean(KEY_DEMO_LOGGED_IN, false)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "imran_coin_wallet_prefs"
        private const val KEY_LANGUAGE = "lang"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_MODE = "backend_mode"
        private const val KEY_DEMO_LOGGED_IN = "demo_logged_in"
        private const val KEY_DEMO_USER = "demo_user"
        private const val KEY_DEMO_TX = "demo_transactions"
    }
}

package com.imran.jarvis.core

import android.content.Context

class JarvisPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("imran_jarvis_prefs", Context.MODE_PRIVATE)

    fun getGeminiApiKey(): String = prefs.getString(KEY_GEMINI, "").orEmpty()
    fun setGeminiApiKey(key: String) = prefs.edit().putString(KEY_GEMINI, key.trim()).apply()

    fun isHindiVoice(): Boolean = prefs.getBoolean(KEY_HINDI, true)
    fun setHindiVoice(enabled: Boolean) = prefs.edit().putBoolean(KEY_HINDI, enabled).apply()

    fun isTtsEnabled(): Boolean = prefs.getBoolean(KEY_TTS, true)
    fun setTtsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_TTS, enabled).apply()

    companion object {
        private const val KEY_GEMINI = "gemini_api_key_private"
        private const val KEY_HINDI = "voice_hindi"
        private const val KEY_TTS = "tts_enabled"
    }
}

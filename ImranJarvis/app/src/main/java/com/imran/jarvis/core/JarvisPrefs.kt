package com.imran.jarvis.core

import android.content.Context

class JarvisPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("imran_jarvis_prefs", Context.MODE_PRIVATE)

    fun getGeminiApiKey(): String = prefs.getString(KEY_GEMINI, "").orEmpty()
    fun setGeminiApiKey(key: String) = prefs.edit().putString(KEY_GEMINI, key.trim()).apply()

    fun getSelectedModel(): GeminiModel = GeminiModel.fromModelId(prefs.getString(KEY_MODEL, GeminiModel.HELIUM.modelId))
    fun setSelectedModel(model: GeminiModel) = prefs.edit().putString(KEY_MODEL, model.modelId).apply()

    fun isHindiVoice(): Boolean = prefs.getBoolean(KEY_HINDI, true)
    fun setHindiVoice(enabled: Boolean) = prefs.edit().putBoolean(KEY_HINDI, enabled).apply()

    fun isTtsEnabled(): Boolean = prefs.getBoolean(KEY_TTS, true)
    fun setTtsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_TTS, enabled).apply()

    fun isVisionEnabled(): Boolean = prefs.getBoolean(KEY_VISION, true)
    fun setVisionEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_VISION, enabled).apply()

    fun isPointerArrowEnabled(): Boolean = prefs.getBoolean(KEY_POINTER, true)
    fun setPointerArrowEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_POINTER, enabled).apply()

    fun isConfirmBeforePost(): Boolean = prefs.getBoolean(KEY_CONFIRM_POST, true)
    fun setConfirmBeforePost(enabled: Boolean) = prefs.edit().putBoolean(KEY_CONFIRM_POST, enabled).apply()

    fun isHandsFreeEnabled(): Boolean = prefs.getBoolean(KEY_HANDS_FREE, false)
    fun setHandsFreeEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_HANDS_FREE, enabled).apply()

    fun isWakeWordRequired(): Boolean = prefs.getBoolean(KEY_WAKE_WORD, true)
    fun setWakeWordRequired(enabled: Boolean) = prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()

    fun isAutoVerifyEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_VERIFY, true)
    fun setAutoVerifyEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_AUTO_VERIFY, enabled).apply()

    companion object {
        private const val KEY_GEMINI = "gemini_api_key_private"
        private const val KEY_MODEL = "gemini_model_id_v2"
        private const val KEY_HINDI = "voice_hindi"
        private const val KEY_TTS = "tts_enabled"
        private const val KEY_VISION = "screen_vision_enabled"
        private const val KEY_POINTER = "pointer_arrow_enabled"
        private const val KEY_CONFIRM_POST = "confirm_before_post"
        private const val KEY_HANDS_FREE = "hands_free_continuous_listen"
        private const val KEY_WAKE_WORD = "wake_word_required"
        private const val KEY_AUTO_VERIFY = "auto_verify_screen_change"
    }
}

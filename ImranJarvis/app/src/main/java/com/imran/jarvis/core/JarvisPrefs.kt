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

    fun getLiveVoice(): LiveVoice = LiveVoice.fromName(prefs.getString(KEY_LIVE_VOICE, LiveVoice.FOLA.voiceName))
    fun setLiveVoice(voice: LiveVoice) = prefs.edit().putString(KEY_LIVE_VOICE, voice.voiceName).apply()

    fun getLiveThinkingMode(): LiveThinkingMode =
        LiveThinkingMode.fromName(prefs.getString(KEY_LIVE_THINKING, LiveThinkingMode.LOW.apiLevel))
    fun setLiveThinkingMode(mode: LiveThinkingMode) = prefs.edit().putString(KEY_LIVE_THINKING, mode.apiLevel).apply()

    fun isLiveContinuousVision(): Boolean = prefs.getBoolean(KEY_LIVE_CONTINUOUS_VISION, false)
    fun setLiveContinuousVision(enabled: Boolean) = prefs.edit().putBoolean(KEY_LIVE_CONTINUOUS_VISION, enabled).apply()

    fun getBridgeUrl(): String = prefs.getString(KEY_BRIDGE_URL, "").orEmpty()
    fun setBridgeUrl(url: String) = prefs.edit().putString(KEY_BRIDGE_URL, url.trim()).apply()

    fun getBridgeRoom(): String = prefs.getString(KEY_BRIDGE_ROOM, "").orEmpty()
    fun setBridgeRoom(room: String) = prefs.edit().putString(KEY_BRIDGE_ROOM, room.trim().uppercase()).apply()

    fun getBridgeToken(): String = prefs.getString(KEY_BRIDGE_TOKEN, "").orEmpty()
    fun setBridgeToken(token: String) = prefs.edit().putString(KEY_BRIDGE_TOKEN, token.trim()).apply()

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
        private const val KEY_LIVE_VOICE = "gemini_live_voice"
        private const val KEY_LIVE_THINKING = "gemini_live_thinking_mode"
        private const val KEY_LIVE_CONTINUOUS_VISION = "gemini_live_continuous_vision"
        private const val KEY_BRIDGE_URL = "remote_hand_bridge_url"
        private const val KEY_BRIDGE_ROOM = "remote_hand_bridge_room"
        private const val KEY_BRIDGE_TOKEN = "remote_hand_bridge_token"
    }
}

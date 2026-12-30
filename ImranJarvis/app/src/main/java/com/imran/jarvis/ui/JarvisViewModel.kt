package com.imran.jarvis.ui

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imran.jarvis.ai.GeminiBrainClient
import com.imran.jarvis.core.ActionLogEntry
import com.imran.jarvis.core.ChatMessage
import com.imran.jarvis.core.GeminiModel
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.LiveThinkingMode
import com.imran.jarvis.core.LiveVoice
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.core.PendingConfirmation
import com.imran.jarvis.link.RemoteHandLinkManager
import com.imran.jarvis.service.GeminiLiveSessionManager
import com.imran.jarvis.service.JarvisAgentExecutor
import com.imran.jarvis.service.JarvisPointerOverlay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class JarvisTab { ASSISTANT, LINK, CONTROL, BRAIN, SAFETY }

data class JarvisUiState(
    val activeTab: JarvisTab = JarvisTab.ASSISTANT,
    val orbState: OrbState = OrbState.IDLE,
    val isAgentRunning: Boolean = false,
    val isHandsFreeEnabled: Boolean = false,
    val isWakeWordRequired: Boolean = true,
    val isAutoVerifyEnabled: Boolean = true,
    val activePlan: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = JarvisAgentExecutor.MAX_STEPS,
    val statusText: String = "बोलने के लिए ऑर्ब दबाएँ",
    val partialTranscript: String = "",
    val pendingConfirm: PendingConfirmation? = null,
    val messages: List<ChatMessage> = emptyList(),
    val actionLogs: List<ActionLogEntry> = emptyList(),
    val geminiApiKey: String = "",
    val selectedModel: GeminiModel = GeminiModel.HELIUM,
    val liveVoice: LiveVoice = LiveVoice.FOLA,
    val liveThinkingMode: LiveThinkingMode = LiveThinkingMode.LOW,
    val isLiveContinuousVision: Boolean = false,
    val bridgeUrl: String = "",
    val bridgeRoom: String = "",
    val bridgeToken: String = "",
    val isTestingApi: Boolean = false,
    val apiTestResult: String? = null,
    val isHindiVoice: Boolean = true,
    val isTtsEnabled: Boolean = true,
    val isVisionEnabled: Boolean = true,
    val isPointerArrowEnabled: Boolean = true,
    val isConfirmBeforePost: Boolean = true,
    val toastMessage: String? = null,
    val isToastError: Boolean = false
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = JarvisPrefs(application)
    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        JarvisUiState(
            geminiApiKey = prefs.getGeminiApiKey(),
            selectedModel = prefs.getSelectedModel(),
            liveVoice = prefs.getLiveVoice(),
            liveThinkingMode = prefs.getLiveThinkingMode(),
            isLiveContinuousVision = prefs.isLiveContinuousVision(),
            bridgeUrl = prefs.getBridgeUrl(),
            bridgeRoom = prefs.getBridgeRoom(),
            bridgeToken = prefs.getBridgeToken(),
            isHindiVoice = prefs.isHindiVoice(),
            isTtsEnabled = prefs.isTtsEnabled(),
            isVisionEnabled = prefs.isVisionEnabled(),
            isPointerArrowEnabled = prefs.isPointerArrowEnabled(),
            isConfirmBeforePost = prefs.isConfirmBeforePost(),
            isHandsFreeEnabled = prefs.isHandsFreeEnabled(),
            isWakeWordRequired = prefs.isWakeWordRequired(),
            isAutoVerifyEnabled = prefs.isAutoVerifyEnabled()
        )
    )
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    init {
        JarvisAgentExecutor.init(application)
        viewModelScope.launch {
            JarvisAgentExecutor.state.collect { live ->
                _state.update {
                    it.copy(
                        orbState = if (it.orbState == OrbState.LISTENING) OrbState.LISTENING else live.orbState,
                        isAgentRunning = live.isRunning,
                        activePlan = live.activePlan,
                        currentStep = live.currentStep,
                        maxSteps = live.maxSteps,
                        statusText = live.statusText,
                        pendingConfirm = live.pendingConfirm,
                        messages = live.messages,
                        actionLogs = live.actionLogs
                    )
                }
            }
        }
    }

    fun selectTab(tab: JarvisTab) {
        _state.update { it.copy(activeTab = tab) }
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null, isToastError = false) }
    }

    fun showToast(msg: String, isError: Boolean = false) {
        _state.update { it.copy(toastMessage = msg, isToastError = isError) }
    }

    fun saveGeminiKey(key: String) {
        prefs.setGeminiApiKey(key)
        _state.update { it.copy(geminiApiKey = key.trim(), apiTestResult = null) }
        showToast(
            if (key.isBlank()) "Gemini Key हटा दी गई — Offline मोड चालू।"
            else "✓ ${_state.value.selectedModel.displayName} (v1/interactions) सेव!"
        )
    }

    fun testGeminiConnection() {
        val key = _state.value.geminiApiKey
        val model = _state.value.selectedModel
        if (key.isBlank()) {
            showToast("पहले अपनी Gemini API Key पेस्ट करके सेव करें।", true)
            return
        }
        _state.update { it.copy(isTestingApi = true, apiTestResult = "जाँच हो रही है...") }
        viewModelScope.launch {
            GeminiBrainClient.testConnection(key, model)
                .onSuccess { msg ->
                    _state.update { it.copy(isTestingApi = false, apiTestResult = msg) }
                    showToast(msg)
                }
                .onFailure { err ->
                    val msg = "✕ ${err.message ?: "कनेक्शन विफल"}"
                    _state.update { it.copy(isTestingApi = false, apiTestResult = msg) }
                    showToast(msg, true)
                }
        }
    }

    fun setSelectedModel(model: GeminiModel) {
        prefs.setSelectedModel(model)
        _state.update { it.copy(selectedModel = model, apiTestResult = null) }
        showToast("✓ मॉडल बदला गया: ${model.displayName}")
    }

    fun setLiveVoice(voice: LiveVoice) {
        prefs.setLiveVoice(voice)
        _state.update { it.copy(liveVoice = voice) }
        showToast("✓ Live आवाज़: ${voice.label}")
    }

    fun setLiveThinkingMode(mode: LiveThinkingMode) {
        prefs.setLiveThinkingMode(mode)
        _state.update { it.copy(liveThinkingMode = mode) }
        showToast("✓ Live मोड: ${mode.title}")
    }

    fun setLiveContinuousVision(enabled: Boolean) {
        prefs.setLiveContinuousVision(enabled)
        _state.update { it.copy(isLiveContinuousVision = enabled) }
        showToast(if (enabled) "✓ Continuous स्क्रीन स्ट्रीम ON (1 FPS)" else "सिर्फ़ एक्शन/माँग पर स्क्रीन भेजी जाएगी")
    }

    fun startGeminiLiveCall() {
        stopListening()
        GeminiLiveSessionManager.startSession(getApplication())
            .onFailure { err -> showToast(err.message ?: "Live कॉल शुरू नहीं हुई", true) }
    }

    fun stopGeminiLiveCall() {
        GeminiLiveSessionManager.stopSession()
    }

    fun toggleLiveMute() {
        GeminiLiveSessionManager.toggleMute()
    }

    fun pushLiveScreenNow() {
        GeminiLiveSessionManager.pushScreenNow()
        showToast("📸 स्क्रीन Gemini Live को भेजी गई")
    }

    fun connectRemoteBridge(url: String, room: String, token: String) {
        _state.update { it.copy(bridgeUrl = url.trim(), bridgeRoom = room.trim().uppercase(), bridgeToken = token.trim()) }
        RemoteHandLinkManager.connect(getApplication(), url, room, token)
            .onFailure { err -> showToast(err.message ?: "Bridge कनेक्ट विफल", true) }
            .onSuccess { showToast("Bridge से जुड़ रहा है...") }
    }

    fun disconnectRemoteBridge() {
        RemoteHandLinkManager.disconnect()
        showToast("रिमोट लिंक बंद कर दिया गया।")
    }

    fun setHindiVoice(enabled: Boolean) {
        prefs.setHindiVoice(enabled)
        _state.update { it.copy(isHindiVoice = enabled) }
        JarvisAgentExecutor.applyTtsLocale(getApplication())
    }

    fun setTtsEnabled(enabled: Boolean) {
        prefs.setTtsEnabled(enabled)
        _state.update { it.copy(isTtsEnabled = enabled) }
    }

    fun setVisionEnabled(enabled: Boolean) {
        prefs.setVisionEnabled(enabled)
        _state.update { it.copy(isVisionEnabled = enabled) }
        showToast(
            if (enabled) "✓ लाइव स्क्रीन-विज़न चालू (Banking ऐप्स हमेशा ब्लॉक)।"
            else "स्क्रीन-विज़न बंद (सिर्फ़ UI टेक्स्ट ट्री)।"
        )
    }

    fun setPointerArrowEnabled(enabled: Boolean) {
        prefs.setPointerArrowEnabled(enabled)
        _state.update { it.copy(isPointerArrowEnabled = enabled) }
        if (enabled) {
            JarvisPointerOverlay.ensureAttached(getApplication())
            showToast("✓ 120Hz पॉइंटर ऐरो चालू!")
        } else {
            JarvisPointerOverlay.detach()
            showToast("पॉइंटर ऐरो बंद।")
        }
    }

    fun setConfirmBeforePost(enabled: Boolean) {
        prefs.setConfirmBeforePost(enabled)
        _state.update { it.copy(isConfirmBeforePost = enabled) }
    }

    fun setWakeWordRequired(enabled: Boolean) {
        prefs.setWakeWordRequired(enabled)
        _state.update { it.copy(isWakeWordRequired = enabled) }
        showToast(
            if (enabled) "✓ अब सिर्फ़ 'जार्विस' बोलने पर जवाब देगा।"
            else "⚠️ Wake-Word बंद — हर आवाज़ पर एक्शन लेगा।"
        )
    }

    fun setAutoVerifyEnabled(enabled: Boolean) {
        prefs.setAutoVerifyEnabled(enabled)
        _state.update { it.copy(isAutoVerifyEnabled = enabled) }
    }

    fun syncHandsFreePref(enabled: Boolean) {
        prefs.setHandsFreeEnabled(enabled)
        _state.update { it.copy(isHandsFreeEnabled = enabled) }
    }

    fun respondConfirmation(approved: Boolean) {
        JarvisAgentExecutor.respondConfirmation(approved)
    }

    fun cancelActiveTask() {
        JarvisAgentExecutor.cancelActiveTask()
    }

    fun clearHistory() {
        JarvisAgentExecutor.clearHistory()
    }

    fun startListening() {
        val app = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            showToast("इस डिवाइस में Voice Recognition उपलब्ध नहीं है। नीचे टाइप करके आदेश दें।", true)
            return
        }
        stopListening()
        _state.update { it.copy(orbState = OrbState.LISTENING, partialTranscript = "") }
        JarvisAgentExecutor.updateOrbState(OrbState.LISTENING, "सुन रहा हूँ...")

        val recognizer = SpeechRecognizer.createSpeechRecognizer(app)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                _state.update { if (it.orbState == OrbState.LISTENING) it.copy(orbState = OrbState.THINKING) else it }
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "आवाज़ साफ़ समझ नहीं आई, दोबारा बोलें।"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "कोई आवाज़ नहीं सुनी।"
                    SpeechRecognizer.ERROR_AUDIO -> "माइक समस्या।"
                    else -> "Voice एरर ($error)"
                }
                _state.update { it.copy(orbState = OrbState.IDLE, partialTranscript = "") }
                JarvisAgentExecutor.updateOrbState(OrbState.IDLE, msg)
                showToast(msg, true)
            }

            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _state.update { it.copy(partialTranscript = "", orbState = OrbState.IDLE) }
                if (spoken.isNotBlank()) {
                    submitCommand(spoken)
                } else {
                    JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "आवाज़ सुनाई नहीं दी।")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _state.update { it.copy(partialTranscript = text) }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (_state.value.isHindiVoice) "hi-IN" else "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _state.update { if (it.orbState == OrbState.LISTENING) it.copy(orbState = OrbState.IDLE) else it }
    }

    fun submitCommand(rawText: String) {
        if (GeminiLiveSessionManager.isConnectedOrConnecting()) {
            GeminiLiveSessionManager.sendLiveText(rawText)
        } else {
            JarvisAgentExecutor.submitCommand(getApplication(), rawText)
        }
    }

    fun executeDirectAction(action: JarvisAction, label: String) {
        JarvisAgentExecutor.runDirectAction(getApplication(), action, label)
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}

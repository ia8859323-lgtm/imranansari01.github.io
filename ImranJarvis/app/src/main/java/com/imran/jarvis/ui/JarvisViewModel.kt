package com.imran.jarvis.ui

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imran.jarvis.ai.GeminiBrainClient
import com.imran.jarvis.core.ActionLogEntry
import com.imran.jarvis.core.ChatMessage
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisCommandRouter
import com.imran.jarvis.core.JarvisDeviceController
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.service.JarvisAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class JarvisTab { ASSISTANT, CONTROL, BRAIN, SAFETY }

data class JarvisUiState(
    val activeTab: JarvisTab = JarvisTab.ASSISTANT,
    val orbState: OrbState = OrbState.IDLE,
    val partialTranscript: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val actionLogs: List<ActionLogEntry> = emptyList(),
    val geminiApiKey: String = "",
    val isHindiVoice: Boolean = true,
    val isTtsEnabled: Boolean = true,
    val toastMessage: String? = null,
    val isToastError: Boolean = false
)

class JarvisViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val prefs = JarvisPrefs(application)
    val controller = JarvisDeviceController(application)

    private val _state = MutableStateFlow(
        JarvisUiState(
            geminiApiKey = prefs.getGeminiApiKey(),
            isHindiVoice = prefs.isHindiVoice(),
            isTtsEnabled = prefs.isTtsEnabled(),
            messages = listOf(
                ChatMessage(
                    fromUser = false,
                    text = "नमस्ते इमरान! मैं Imran Jarvis हूँ। बोलकर या लिखकर आदेश दें — जैसे 'YouTube खोलो', 'टॉर्च चालू करो', 'बैटरी बताओ', 'नीचे स्क्रॉल करो', या 'सुबह 7 बजे अलार्म लगाओ'।"
                )
            )
        )
    )
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    init {
        runCatching { tts = TextToSpeech(application, this) }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            applyTtsLocale()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _state.update { it.copy(orbState = OrbState.SPEAKING) }
                }

                override fun onDone(utteranceId: String?) {
                    _state.update { if (it.orbState == OrbState.SPEAKING) it.copy(orbState = OrbState.IDLE) else it }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.update { it.copy(orbState = OrbState.IDLE) }
                }
            })
        }
    }

    private fun applyTtsLocale() {
        val locale = if (_state.value.isHindiVoice) Locale("hi", "IN") else Locale("en", "IN")
        tts?.language = locale
        tts?.setSpeechRate(1.03f)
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
        _state.update { it.copy(geminiApiKey = key.trim()) }
        showToast(
            if (key.isBlank()) "Gemini Key हटा दी गई — Offline मोड चालू।"
            else "✓ Gemini AI दिमाग सक्रिय हो गया!"
        )
    }

    fun setHindiVoice(enabled: Boolean) {
        prefs.setHindiVoice(enabled)
        _state.update { it.copy(isHindiVoice = enabled) }
        if (ttsReady) applyTtsLocale()
    }

    fun setTtsEnabled(enabled: Boolean) {
        prefs.setTtsEnabled(enabled)
        _state.update { it.copy(isTtsEnabled = enabled) }
        if (!enabled) tts?.stop()
    }

    fun clearHistory() {
        _state.update {
            it.copy(
                messages = listOf(
                    ChatMessage(fromUser = false, text = "मेमोरी साफ़ कर दी गई। नया आदेश दें!")
                ),
                actionLogs = emptyList()
            )
        }
    }

    fun startListening() {
        val app = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            showToast("इस डिवाइस में Voice Recognition उपलब्ध नहीं है। नीचे टाइप करके आदेश दें।", true)
            return
        }
        stopListening()
        _state.update { it.copy(orbState = OrbState.LISTENING, partialTranscript = "") }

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
                showToast(msg, true)
            }

            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _state.update { it.copy(partialTranscript = "") }
                if (spoken.isNotBlank()) {
                    submitCommand(spoken)
                } else {
                    _state.update { it.copy(orbState = OrbState.IDLE) }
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
        val text = rawText.trim()
        if (text.isEmpty()) return

        _state.update {
            it.copy(
                orbState = OrbState.THINKING,
                messages = it.messages + ChatMessage(fromUser = true, text = text)
            )
        }

        viewModelScope.launch {
            val offline = JarvisCommandRouter.parse(text)
            val apiKey = _state.value.geminiApiKey

            val brainResult = when {
                offline != null -> offline
                apiKey.isNotBlank() -> {
                    val screenText = JarvisAccessibilityService.instance?.readVisibleScreenText(600).orEmpty()
                    GeminiBrainClient.askGemini(apiKey, text, screenText).getOrElse { err ->
                        _state.update {
                            it.copy(
                                orbState = OrbState.IDLE,
                                messages = it.messages + ChatMessage(
                                    fromUser = false,
                                    text = "Gemini एरर: ${err.message ?: "कनेक्शन विफल"}",
                                    tag = "ERROR"
                                )
                            )
                        }
                        return@launch
                    }
                }
                else -> {
                    val fallback = "यह कमांड Offline मोड में नहीं मिला। सीधे 'YouTube खोलो', 'टॉर्च चालू करो', 'नीचे स्क्रॉल करो', 'बैटरी बताओ' बोलें, या 'दिमाग' टैब में अपनी Gemini API Key जोड़कर किसी भी सवाल/टास्क का जवाब पाएँ।"
                    appendReplyAndSpeak(fallback, "OFFLINE")
                    return@launch
                }
            }

            val spokenParts = mutableListOf<String>()
            var anyReport = false
            for (action in brainResult.actions) {
                val report = controller.execute(action)
                anyReport = true
                logAction(action, report.success, report.detail)
                if (report.speakOverride != null) {
                    spokenParts.add(report.speakOverride)
                } else if (!report.success) {
                    spokenParts.add(report.detail)
                }
                if (brainResult.actions.size > 1) delay(450)
            }

            val finalReply = when {
                spokenParts.isNotEmpty() -> spokenParts.joinToString(" ")
                else -> brainResult.reply
            }
            val tag = if (brainResult.fromGemini) "GEMINI AI" else if (anyReport) "LOCAL ACTION" else "OFFLINE"
            appendReplyAndSpeak(finalReply, tag)
        }
    }

    fun executeDirectAction(action: JarvisAction, label: String) {
        val report = controller.execute(action)
        logAction(action, report.success, report.detail)
        showToast(report.detail, !report.success)
        if (report.speakOverride != null) {
            appendReplyAndSpeak(report.speakOverride, label)
        }
    }

    private fun logAction(action: JarvisAction, ok: Boolean, detail: String) {
        val entry = ActionLogEntry(
            actionLabel = action::class.simpleName ?: "Action",
            success = ok,
            detail = detail
        )
        _state.update {
            it.copy(actionLogs = (listOf(entry) + it.actionLogs).take(60))
        }
    }

    private fun appendReplyAndSpeak(reply: String, tag: String) {
        _state.update {
            it.copy(
                messages = it.messages + ChatMessage(fromUser = false, text = reply, tag = tag),
                orbState = if (it.isTtsEnabled && ttsReady) OrbState.SPEAKING else OrbState.IDLE
            )
        }
        if (_state.value.isTtsEnabled && ttsReady) {
            tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "jarvis_${System.currentTimeMillis()}")
        } else {
            _state.update { it.copy(orbState = OrbState.IDLE) }
        }
    }

    override fun onCleared() {
        stopListening()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        super.onCleared()
    }
}

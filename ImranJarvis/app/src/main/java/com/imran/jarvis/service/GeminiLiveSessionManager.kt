package com.imran.jarvis.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.imran.jarvis.ai.GeminiLiveProtocol
import com.imran.jarvis.ai.LiveAudioEngine
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.LiveThinkingMode
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.net.SimpleWebSocketClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Base64
import java.util.Collections

enum class LiveConnectionState { DISCONNECTED, CONNECTING, READY, ACTIVE_TOOL, ERROR }

data class LiveCallState(
    val connection: LiveConnectionState = LiveConnectionState.DISCONNECTED,
    val isMuted: Boolean = false,
    val isSpeaking: Boolean = false,
    val statusLabel: String = "रियल-टाइम Gemini Live कॉल बंद है",
    val liveUserText: String = "",
    val liveModelText: String = "",
    val lastToolLabel: String = "",
    val voiceName: String = "Fola",
    val thinkingLevel: String = "LOW",
    val errorText: String? = null
)

/**
 * Manages a real-time bidirectional voice + screen vision + Android "Hand" tool-calling session
 * directly against `gemini-live-1` (`BidiGenerateContent` `v1beta` WebSocket).
 *
 * Works 100% online over 4G/5G/Wi-Fi with ZERO external relay server — only the user's Gemini API key.
 */
object GeminiLiveSessionManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cancelledIds = Collections.synchronizedSet(mutableSetOf<String>())

    private var wsClient: SimpleWebSocketClient? = null
    private var audioEngine: LiveAudioEngine? = null
    private var visionLoopJob: Job? = null
    private var activeAppContext: Context? = null
    private var activeThinkingMode: LiveThinkingMode = LiveThinkingMode.LOW
    private var isSetupComplete = false

    private val userTranscriptBuf = StringBuilder()
    private val modelTranscriptBuf = StringBuilder()

    @Volatile
    private var lastScreenshotMs = 0L

    private val _state = MutableStateFlow(LiveCallState())
    val state: StateFlow<LiveCallState> = _state.asStateFlow()

    fun isConnectedOrConnecting(): Boolean {
        val c = _state.value.connection
        return c == LiveConnectionState.CONNECTING || c == LiveConnectionState.READY || c == LiveConnectionState.ACTIVE_TOOL
    }

    fun startSession(context: Context): Result<Unit> {
        val ctx = context.applicationContext
        val prefs = JarvisPrefs(ctx)
        val apiKey = prefs.getGeminiApiKey().trim()
        if (apiKey.isBlank()) {
            val msg = "पहले 'दिमाग' टैब में अपनी निजी Gemini API Key सेव करें।"
            _state.update { it.copy(connection = LiveConnectionState.ERROR, statusLabel = msg, errorText = msg) }
            return Result.failure(IllegalStateException(msg))
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val msg = "Gemini Live कॉल के लिए माइक अनुमति ज़रूरी है।"
            _state.update { it.copy(connection = LiveConnectionState.ERROR, statusLabel = msg, errorText = msg) }
            return Result.failure(SecurityException(msg))
        }

        // Stop any existing session or conflicting TTS/agent task
        stopSession(silent = true)
        JarvisAgentExecutor.cancelActiveTask("Gemini Live कॉल चालू हो रही है...")

        activeAppContext = ctx
        val voice = prefs.getLiveVoice()
        val thinking = prefs.getLiveThinkingMode()
        val hindi = prefs.isHindiVoice()
        activeThinkingMode = thinking
        isSetupComplete = false
        cancelledIds.clear()
        userTranscriptBuf.clear()
        modelTranscriptBuf.clear()

        _state.value = LiveCallState(
            connection = LiveConnectionState.CONNECTING,
            isMuted = false,
            isSpeaking = false,
            statusLabel = "Gemini Live (${GeminiLiveProtocol.LIVE_MODEL}) से जुड़ रहा है...",
            voiceName = voice.voiceName,
            thinkingLevel = thinking.apiLevel
        )
        JarvisAgentExecutor.updateOrbState(OrbState.THINKING, "Gemini Live से कनेक्ट हो रहा है...")

        val engine = LiveAudioEngine(
            context = ctx,
            onMicChunk = { pcm16k ->
                if (isSetupComplete) {
                    val b64 = Base64.getEncoder().encodeToString(pcm16k)
                    wsClient?.sendText(GeminiLiveProtocol.buildAudioChunkMessage(b64).toString())
                }
            },
            onSpeakingChanged = { speaking ->
                _state.update { it.copy(isSpeaking = speaking) }
                if (isConnectedOrConnecting()) {
                    JarvisAgentExecutor.updateOrbState(
                        if (speaking) OrbState.SPEAKING else OrbState.LISTENING,
                        if (speaking) "Gemini बोल रहा है (बीच में बोलकर रोकें)..." else "लाइव सुन रहा हूँ..."
                    )
                }
            }
        )
        audioEngine = engine

        val client = SimpleWebSocketClient(
            url = GeminiLiveProtocol.buildWsUrl(apiKey),
            listener = object : SimpleWebSocketClient.Listener {
                override fun onOpen() {
                    val setupJson = GeminiLiveProtocol.buildSetupMessage(
                        voice = voice,
                        thinkingMode = thinking,
                        hindiPreferred = hindi
                    )
                    wsClient?.sendText(setupJson.toString())
                }

                override fun onText(text: String) {
                    handleIncomingText(ctx, text)
                }

                override fun onClosed(code: Int, reason: String) {
                    scope.launch(Dispatchers.Main.immediate) {
                        val wasActive = isConnectedOrConnecting()
                        cleanupInternal()
                        if (wasActive) {
                            val label = if (reason.isBlank()) "Gemini Live कॉल समाप्त (code $code)" else "कॉल समाप्त: $reason"
                            _state.update { it.copy(connection = LiveConnectionState.DISCONNECTED, statusLabel = label, isSpeaking = false) }
                            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, label)
                        }
                    }
                }

                override fun onFailure(error: Throwable) {
                    scope.launch(Dispatchers.Main.immediate) {
                        cleanupInternal()
                        val msg = error.message ?: "WebSocket कनेक्शन विफल"
                        _state.update {
                            it.copy(
                                connection = LiveConnectionState.ERROR,
                                statusLabel = "Live एरर: $msg",
                                errorText = msg,
                                isSpeaking = false
                            )
                        }
                        JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "Live एरर: $msg")
                    }
                }
            }
        )
        wsClient = client
        client.connect()
        return Result.success(Unit)
    }

    fun toggleMute() {
        val next = !_state.value.isMuted
        audioEngine?.setMuted(next)
        _state.update {
            it.copy(
                isMuted = next,
                statusLabel = if (next) "माइक म्यूट है" else "लाइव सुन रहा हूँ — बोलिए!"
            )
        }
    }

    fun sendLiveText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || !isSetupComplete) return
        JarvisAgentExecutor.appendExternalMessage(fromUser = true, text = clean, tag = "LIVE TEXT")
        scope.launch {
            wsClient?.sendText(GeminiLiveProtocol.buildTextTurnMessage(clean).toString())
        }
    }

    fun pushScreenNow() {
        val ctx = activeAppContext ?: return
        if (!isSetupComplete) return
        scope.launch { sendScreenshotFrameIfAllowed(ctx, force = true) }
    }

    fun stopSession(silent: Boolean = false) {
        val client = wsClient
        wsClient = null
        cleanupInternal()
        runCatching { client?.close(1000, "User stopped live call") }
        if (!silent) {
            _state.update {
                it.copy(
                    connection = LiveConnectionState.DISCONNECTED,
                    isMuted = false,
                    isSpeaking = false,
                    liveUserText = "",
                    liveModelText = "",
                    statusLabel = "रियल-टाइम Gemini Live कॉल बंद है"
                )
            }
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "Gemini Live कॉल बंद कर दी गई।")
        }
    }

    private fun handleIncomingText(ctx: Context, rawJson: String) {
        val events = GeminiLiveProtocol.parseServerEvent(rawJson)
        for (ev in events) {
            when (ev) {
                GeminiLiveProtocol.LiveServerEvent.SetupComplete -> {
                    isSetupComplete = true
                    val audioOk = audioEngine?.start() ?: false
                    if (!audioOk) {
                        scope.launch(Dispatchers.Main.immediate) {
                            stopSession(silent = true)
                            val err = "माइक / ऑडियो इंजन चालू नहीं हो सका।"
                            _state.update { it.copy(connection = LiveConnectionState.ERROR, statusLabel = err, errorText = err) }
                        }
                        return
                    }
                    _state.update {
                        it.copy(
                            connection = LiveConnectionState.READY,
                            statusLabel = "● LIVE कनेक्टेड! बोलिए — मैं सुन और स्क्रीन देख सकता हूँ",
                            errorText = null
                        )
                    }
                    JarvisAgentExecutor.updateOrbState(OrbState.LISTENING, "● Gemini Live चालू — सीधे बात करें!")
                    JarvisAgentExecutor.appendExternalMessage(
                        fromUser = false,
                        text = "रियल-टाइम Gemini Live (${GeminiLiveProtocol.LIVE_MODEL}) से हाथ जुड़ गए हैं! अब सीधे हिंदी या अंग्रेज़ी में बोलें।",
                        tag = "LIVE HAND"
                    )
                    startVisionLoopIfEnabled(ctx)
                }

                is GeminiLiveProtocol.LiveServerEvent.AudioChunk -> {
                    audioEngine?.enqueuePlayback(ev.pcm24kBytes)
                }

                is GeminiLiveProtocol.LiveServerEvent.InputTranscript -> {
                    userTranscriptBuf.append(ev.text)
                    _state.update { it.copy(liveUserText = userTranscriptBuf.toString().trim()) }
                }

                is GeminiLiveProtocol.LiveServerEvent.OutputTranscript -> {
                    modelTranscriptBuf.append(ev.text)
                    _state.update { it.copy(liveModelText = modelTranscriptBuf.toString().trim()) }
                }

                GeminiLiveProtocol.LiveServerEvent.Interrupted -> {
                    audioEngine?.flushPlayback()
                    flushTranscriptsToChat()
                    _state.update { it.copy(statusLabel = "आपकी आवाज़ पर रुका — सुन रहा हूँ...") }
                }

                is GeminiLiveProtocol.LiveServerEvent.TurnComplete -> {
                    val isIdle = if (activeThinkingMode == LiveThinkingMode.LOW) {
                        ev.interactionStatus == null || ev.interactionStatus == "IDLE"
                    } else {
                        true
                    }
                    if (isIdle) {
                        flushTranscriptsToChat()
                        _state.update {
                            it.copy(
                                connection = LiveConnectionState.READY,
                                statusLabel = "● LIVE सुन रहा हूँ — आगे बोलें"
                            )
                        }
                    }
                }

                is GeminiLiveProtocol.LiveServerEvent.StatusUpdate -> {
                    if (ev.interactionStatus == "IDLE") {
                        flushTranscriptsToChat()
                        _state.update { it.copy(connection = LiveConnectionState.READY) }
                    }
                }

                is GeminiLiveProtocol.LiveServerEvent.ToolCall -> {
                    scope.launch {
                        handleToolCalls(ctx, ev.calls)
                    }
                }

                is GeminiLiveProtocol.LiveServerEvent.ToolCallCancellation -> {
                    cancelledIds.addAll(ev.ids)
                }

                is GeminiLiveProtocol.LiveServerEvent.GoAway -> {
                    _state.update {
                        it.copy(statusLabel = "सत्र रीफ़्रेश जल्द (${ev.timeLeft}) — दोबारा कनेक्ट कर सकते हैं")
                    }
                }

                is GeminiLiveProtocol.LiveServerEvent.Error -> {
                    _state.update {
                        it.copy(
                            connection = LiveConnectionState.ERROR,
                            statusLabel = "Gemini Live त्रुटि: ${ev.message}",
                            errorText = ev.message
                        )
                    }
                    JarvisAgentExecutor.appendExternalMessage(false, "Live एरर: ${ev.message}", "ERROR")
                }

                GeminiLiveProtocol.LiveServerEvent.Unknown -> Unit
            }
        }
    }

    private suspend fun handleToolCalls(ctx: Context, calls: List<GeminiLiveProtocol.LiveToolCall>) {
        _state.update {
            it.copy(
                connection = LiveConnectionState.ACTIVE_TOOL,
                lastToolLabel = calls.joinToString(", ") { c -> c.name },
                statusLabel = "हाथ काम कर रहे हैं: ${calls.first().name}..."
            )
        }
        JarvisAgentExecutor.updateOrbState(OrbState.THINKING, "एक्शन: ${calls.first().name}...")

        for (call in calls) {
            if (cancelledIds.remove(call.id)) {
                continue
            }
            val result = GeminiHandToolExecutor.executeTool(
                context = ctx,
                toolName = call.name,
                args = call.args,
                sourceTag = "LIVE",
                includeScreenshot = true
            )
            if (isSetupComplete) {
                val responseMsg = GeminiLiveProtocol.buildToolResponseMessage(
                    callId = call.id,
                    name = call.name,
                    resultObj = result.toJsonObject()
                )
                wsClient?.sendText(responseMsg.toString())

                // Immediately push fresh screenshot so Gemini visually verifies its own hand action
                val shot = result.freshScreenshotBase64
                if (!shot.isNullOrBlank() && !result.isProtected) {
                    lastScreenshotMs = System.currentTimeMillis()
                    wsClient?.sendText(GeminiLiveProtocol.buildVideoFrameMessage(shot).toString())
                }
            }
        }

        if (isSetupComplete) {
            _state.update {
                it.copy(
                    connection = LiveConnectionState.READY,
                    statusLabel = "● LIVE सुन रहा हूँ — एक्शन पूरा"
                )
            }
        }
    }

    private fun startVisionLoopIfEnabled(ctx: Context) {
        visionLoopJob?.cancel()
        visionLoopJob = scope.launch {
            // Send one initial snapshot once session opens so Gemini immediately sees the phone
            delay(450L)
            sendScreenshotFrameIfAllowed(ctx, force = true)
            while (isSetupComplete && wsClient?.isOpen() == true) {
                delay(1500L)
                if (JarvisPrefs(ctx).isLiveContinuousVision() && JarvisPrefs(ctx).isVisionEnabled()) {
                    sendScreenshotFrameIfAllowed(ctx, force = false)
                }
            }
        }
    }

    private suspend fun sendScreenshotFrameIfAllowed(ctx: Context, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastScreenshotMs < 1300L) return
        val prefs = JarvisPrefs(ctx)
        if (!prefs.isVisionEnabled()) return
        val svc = JarvisAccessibilityService.instance ?: return
        val pkg = JarvisAccessibilityService.currentForegroundPackage
        if (JarvisSafetyGuard.isProtectedPackage(pkg)) return

        lastScreenshotMs = now
        val shot = svc.captureScreenJpegBase64(maxWidthPx = 480, jpegQuality = 58) ?: return
        if (isSetupComplete) {
            wsClient?.sendText(GeminiLiveProtocol.buildVideoFrameMessage(shot).toString())
        }
    }

    private fun flushTranscriptsToChat() {
        val u = userTranscriptBuf.toString().trim()
        val m = modelTranscriptBuf.toString().trim()
        userTranscriptBuf.clear()
        modelTranscriptBuf.clear()
        if (u.isNotBlank()) {
            JarvisAgentExecutor.appendExternalMessage(fromUser = true, text = u, tag = "LIVE MIC")
        }
        if (m.isNotBlank()) {
            JarvisAgentExecutor.appendExternalMessage(fromUser = false, text = m, tag = "GEMINI LIVE")
        }
        _state.update { it.copy(liveUserText = "", liveModelText = "") }
    }

    private fun cleanupInternal() {
        isSetupComplete = false
        visionLoopJob?.cancel()
        visionLoopJob = null
        audioEngine?.stop()
        audioEngine = null
    }
}

package com.imran.jarvis.service

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.imran.jarvis.ai.GeminiBrainClient
import com.imran.jarvis.core.ActionLogEntry
import com.imran.jarvis.core.BrainResult
import com.imran.jarvis.core.ChatMessage
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisCommandRouter
import com.imran.jarvis.core.JarvisDeviceController
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.core.PendingConfirmation
import kotlinx.coroutines.CompletableDeferred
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
import java.util.Locale

data class AgentLiveState(
    val isRunning: Boolean = false,
    val isHandsFreeActive: Boolean = false,
    val orbState: OrbState = OrbState.IDLE,
    val statusText: String = "तैयार हूँ — 'जार्विस' बोलें या आदेश दें",
    val activePlan: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = 8,
    val lastReply: String = "",
    val lastTag: String = "",
    val pendingConfirm: PendingConfirmation? = null,
    val messages: List<ChatMessage> = listOf(
        ChatMessage(
            fromUser = false,
            text = "नमस्ते इमरान! मैं Imran Jarvis v3.0 हूँ — 1 बार 'लाइव सुनना' चालू करें, फिर जब भी 'जार्विस' बोलेंगे मैं तुरंत स्क्रीन देखकर काम करूँगा। स्क्रॉल, टैप, डबल-टैप, टाइप और 120Hz ऐरो अब पूरी तरह सुधार दिए गए हैं!"
        )
    ),
    val actionLogs: List<ActionLogEntry> = emptyList()
)

/**
 * Shared autonomous Skydive-inspired real-time AI Agent executor callable from BOTH MainActivity
 * and the floating JarvisOverlayService Mini-HUD:
 * - Awaited gesture execution (`controller.executeAsync`) — no dropped/false-OK clicks or scrolls!
 * - Auto-Verify screen change after tap/scroll so Gemini self-corrects when needed
 * - TTS mic-mute hook so hands-free mic never hears its own voice
 * - 15-second natural conversation follow-up window after Jarvis replies
 * - Mid-task voice interrupt/redirect support
 */
object JarvisAgentExecutor {

    const val MAX_STEPS = 8
    private const val FOLLOW_UP_WINDOW_MS = 15_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null
    private var confirmDeferred: CompletableDeferred<Boolean>? = null
    private var overlayVisibilityHook: ((Boolean) -> Unit)? = null
    private var ttsStateHook: ((Boolean) -> Unit)? = null
    private var ttsSafetyJob: Job? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var appContext: Context? = null
    @Volatile
    private var lastFollowUpUntilMs: Long = 0L

    private val _state = MutableStateFlow(AgentLiveState())
    val state: StateFlow<AgentLiveState> = _state.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) {
            appContext = ctx
            runCatching {
                tts = TextToSpeech(ctx) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true
                        applyTtsLocale(ctx)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                ttsStateHook?.invoke(true)
                                _state.update { it.copy(orbState = OrbState.SPEAKING) }
                            }

                            override fun onDone(utteranceId: String?) {
                                notifyTtsFinished()
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                notifyTtsFinished()
                            }
                        })
                    }
                }
            }
        }
    }

    private fun notifyTtsFinished() {
        ttsSafetyJob?.cancel()
        openFollowUpWindow()
        _state.update { if (it.orbState == OrbState.SPEAKING) it.copy(orbState = OrbState.IDLE) else it }
        ttsStateHook?.invoke(false)
    }

    fun registerOverlayVisibilityHook(hook: ((Boolean) -> Unit)?) {
        overlayVisibilityHook = hook
    }

    fun registerTtsStateHook(hook: ((Boolean) -> Unit)?) {
        ttsStateHook = hook
    }

    fun setHandsFreeActive(active: Boolean) {
        _state.update {
            it.copy(
                isHandsFreeActive = active,
                statusText = if (active && !it.isRunning) "लाइव सुन रहा हूँ — 'जार्विस' बोलकर आदेश दें" else it.statusText
            )
        }
    }

    fun setOverlayHiddenForScreenshot(hide: Boolean) {
        overlayVisibilityHook?.invoke(hide)
    }

    fun logExternalAction(label: String, ok: Boolean, detail: String) {
        val entry = ActionLogEntry(
            actionLabel = label,
            success = ok,
            detail = detail
        )
        _state.update {
            it.copy(
                actionLogs = (listOf(entry) + it.actionLogs).take(60),
                statusText = detail
            )
        }
    }

    suspend fun awaitExternalConfirmation(prompt: String, summary: String): Boolean {
        return awaitUserConfirmation(prompt, summary)
    }

    fun appendExternalMessage(fromUser: Boolean, text: String, tag: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _state.update {
            it.copy(messages = (it.messages + ChatMessage(fromUser = fromUser, text = clean, tag = tag)).takeLast(80))
        }
    }

    fun openFollowUpWindow() {
        lastFollowUpUntilMs = System.currentTimeMillis() + FOLLOW_UP_WINDOW_MS
    }

    fun isFollowUpWindowActive(): Boolean = System.currentTimeMillis() < lastFollowUpUntilMs

    fun applyTtsLocale(context: Context) {
        val hindi = JarvisPrefs(context).isHindiVoice()
        tts?.language = if (hindi) Locale("hi", "IN") else Locale("en", "IN")
        tts?.setSpeechRate(1.04f)
    }

    fun updateOrbState(orbState: OrbState, status: String? = null) {
        _state.update {
            it.copy(
                orbState = orbState,
                statusText = status ?: it.statusText
            )
        }
    }

    fun speakQuick(context: Context, text: String) {
        val ctx = context.applicationContext
        init(ctx)
        openFollowUpWindow()
        _state.update { it.copy(statusText = text) }
        val prefs = JarvisPrefs(ctx)
        if (prefs.isTtsEnabled() && ttsReady) {
            ttsStateHook?.invoke(true)
            applyTtsLocale(ctx)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_wake_${System.currentTimeMillis()}")
            scheduleTtsSafetyResume(text)
        }
    }

    fun clearHistory() {
        _state.update {
            it.copy(
                messages = listOf(
                    ChatMessage(fromUser = false, text = "मेमोरी साफ़ कर दी गई। नया आदेश दें!")
                ),
                actionLogs = emptyList(),
                lastReply = "",
                activePlan = "",
                statusText = "तैयार हूँ — आदेश दें"
            )
        }
    }

    fun respondConfirmation(approved: Boolean) {
        _state.update { it.copy(pendingConfirm = null) }
        confirmDeferred?.complete(approved)
        confirmDeferred = null
    }

    fun cancelActiveTask(reason: String = "टास्क रोका गया।") {
        confirmDeferred?.complete(false)
        confirmDeferred = null
        activeJob?.cancel()
        activeJob = null
        runCatching { tts?.stop() }
        ttsStateHook?.invoke(false)
        _state.update {
            it.copy(
                isRunning = false,
                orbState = OrbState.IDLE,
                currentStep = 0,
                activePlan = "",
                pendingConfirm = null,
                statusText = reason
            )
        }
    }

    fun runDirectAction(context: Context, action: JarvisAction, label: String) {
        val ctx = context.applicationContext
        init(ctx)
        scope.launch {
            val controller = JarvisDeviceController(ctx)
            _state.update { it.copy(orbState = OrbState.THINKING, statusText = describeAction(action)) }
            val report = controller.executeAsync(action)
            logAction(action, report.success, report.detail)
            _state.update { it.copy(orbState = OrbState.IDLE, statusText = report.detail) }
            if (report.speakOverride != null) {
                appendReplyAndSpeak(ctx, report.speakOverride, label)
            }
        }
    }

    fun submitCommand(context: Context, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val ctx = context.applicationContext
        init(ctx)

        // Skydive-style interrupt: immediately redirect if another task was running
        activeJob?.cancel()
        confirmDeferred?.complete(false)
        confirmDeferred = null
        runCatching { tts?.stop() }

        _state.update {
            it.copy(
                isRunning = true,
                orbState = OrbState.THINKING,
                currentStep = 0,
                activePlan = "",
                pendingConfirm = null,
                statusText = "समझ रहा हूँ: $text",
                messages = it.messages + ChatMessage(fromUser = true, text = text)
            )
        }

        activeJob = scope.launch {
            val prefs = JarvisPrefs(ctx)
            val controller = JarvisDeviceController(ctx)

            // 1. Instant offline shortcut for simple single commands
            val offline = JarvisCommandRouter.parse(text)
            if (offline != null) {
                executeOfflineResult(ctx, controller, offline)
                return@launch
            }

            // 2. Complex / Screen-Aware Multi-Step Gemini Helium Interactions Loop
            val apiKey = prefs.getGeminiApiKey()
            if (apiKey.isBlank()) {
                val fallback = "यह कमांड Offline मोड में नहीं है। 'दिमाग' टैब में अपनी निजी Gemini API Key डालें ताकि Gemini Helium स्क्रीन देखकर काम कर सके।"
                finishWithReply(ctx, fallback, "OFFLINE")
                return@launch
            }

            val model = prefs.getSelectedModel()
            val visionOn = prefs.isVisionEnabled()
            val confirmPost = prefs.isConfirmBeforePost()
            val autoVerify = prefs.isAutoVerifyEnabled()
            val history = mutableListOf<String>()
            var lastReply = ""

            for (step in 1..MAX_STEPS) {
                _state.update {
                    it.copy(
                        currentStep = step,
                        maxSteps = MAX_STEPS,
                        orbState = OrbState.THINKING,
                        statusText = "Step $step/$MAX_STEPS • स्क्रीन देख रहा हूँ (${model.shortBadge})..."
                    )
                }

                val svc = JarvisAccessibilityService.instance
                val snapshot = svc?.dumpInteractiveScreen()
                val screenText = snapshot?.toCompactPrompt() ?: ""
                val beforeSig = snapshot?.signature().orEmpty()

                val screenshotB64 = if (visionOn && svc != null && snapshot?.isProtected == false) {
                    overlayVisibilityHook?.invoke(true)
                    JarvisPointerOverlay.setTemporarilyHidden(true)
                    delay(150) // Ensure OxygenOS compositor hides HUD before capture
                    val shot = svc.captureScreenJpegBase64()
                    overlayVisibilityHook?.invoke(false)
                    JarvisPointerOverlay.setTemporarilyHidden(false)
                    shot
                } else null

                val result = GeminiBrainClient.askGemini(
                    apiKey = apiKey,
                    model = model,
                    userGoal = text,
                    screenTreeText = screenText,
                    screenshotJpegBase64 = screenshotB64,
                    stepHistory = history,
                    stepNumber = step,
                    maxSteps = MAX_STEPS
                ).getOrElse { err ->
                    val errMsg = "Gemini (${model.shortBadge}) एरर: ${err.message ?: "कनेक्शन विफल"}"
                    finishWithReply(ctx, errMsg, "ERROR")
                    return@launch
                }

                lastReply = result.reply
                if (result.plan.isNotBlank()) {
                    _state.update { it.copy(activePlan = result.plan) }
                }

                val riskyLabel = findRiskyActionLabel(result.actions)
                if (confirmPost && (result.needsConfirmation || riskyLabel != null)) {
                    val prompt = result.confirmPrompt.ifBlank {
                        "क्या मैं '${riskyLabel ?: "Post/Send"}' एक्शन पूरा कर दूँ?"
                    }
                    val approved = awaitUserConfirmation(prompt, result.reply)
                    if (!approved) {
                        finishWithReply(ctx, "ठीक है, मैंने यह एक्शन रोक दिया।", "CANCELLED")
                        return@launch
                    }
                }

                if (result.actions.isEmpty()) {
                    finishWithReply(ctx, lastReply, "${model.shortBadge} AI")
                    return@launch
                }

                var sawDoneAction = false
                for (action in result.actions) {
                    when (action) {
                        is JarvisAction.WaitMs -> {
                            _state.update { it.copy(statusText = "इंतज़ार कर रहा हूँ...") }
                            delay(action.durationMs)
                        }
                        is JarvisAction.Done -> {
                            lastReply = action.reply
                            sawDoneAction = true
                        }
                        else -> {
                            val label = describeAction(action)
                            _state.update { it.copy(statusText = "Step $step/$MAX_STEPS • $label") }
                            val report = controller.executeAsync(action)
                            logAction(action, report.success, report.detail)

                            var verifyNote = ""
                            if (autoVerify && svc != null && isScreenMutatingAction(action)) {
                                delay(260)
                                val afterSig = svc.dumpInteractiveScreen(maxNodes = 40).signature()
                                verifyNote = if (afterSig != beforeSig) " [screen changed]" else " [screen unchanged — try different target or scroll]"
                            }

                            history.add("Step $step: $label -> ${if (report.success) "OK" else "FAIL"} (${report.detail})$verifyNote")
                            if (report.speakOverride != null && result.done) {
                                lastReply = report.speakOverride
                            }
                            if (!report.success && snapshot?.isProtected == true) {
                                finishWithReply(ctx, report.detail, "SAFETY LOCK")
                                return@launch
                            }
                            delay(350)
                        }
                    }
                }

                if (result.done || sawDoneAction) {
                    finishWithReply(ctx, lastReply.ifBlank { "आदेश पूरा हो गया।" }, "${model.shortBadge} AI")
                    return@launch
                }
                delay(320)
            }

            finishWithReply(
                ctx,
                lastReply.ifBlank { "अधिकतम $MAX_STEPS स्टेप्स पूरे हो गए। बताएं आगे क्या करना है।" },
                "${model.shortBadge} LIMIT"
            )
        }
    }

    private suspend fun executeOfflineResult(
        ctx: Context,
        controller: JarvisDeviceController,
        result: BrainResult
    ) {
        val spokenParts = mutableListOf<String>()
        var anyAction = false
        for (action in result.actions) {
            val report = controller.executeAsync(action)
            anyAction = true
            logAction(action, report.success, report.detail)
            if (report.speakOverride != null) {
                spokenParts.add(report.speakOverride)
            } else if (!report.success) {
                spokenParts.add(report.detail)
            }
            if (result.actions.size > 1) delay(320)
        }
        val finalReply = if (spokenParts.isNotEmpty()) spokenParts.joinToString(" ") else result.reply
        val tag = if (anyAction) "LOCAL ACTION" else "OFFLINE"
        finishWithReply(ctx, finalReply, tag)
    }

    private suspend fun awaitUserConfirmation(prompt: String, summary: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        confirmDeferred = deferred
        _state.update {
            it.copy(
                orbState = OrbState.IDLE,
                statusText = "कन्फ़र्म करें: $prompt",
                pendingConfirm = PendingConfirmation(prompt = prompt, actionSummary = summary)
            )
        }
        return deferred.await()
    }

    private fun finishWithReply(ctx: Context, reply: String, tag: String) {
        openFollowUpWindow()
        _state.update {
            it.copy(
                isRunning = false,
                currentStep = 0,
                activePlan = "",
                pendingConfirm = null,
                lastReply = reply,
                lastTag = tag,
                statusText = reply
            )
        }
        appendReplyAndSpeak(ctx, reply, tag)
        activeJob = null
    }

    private fun appendReplyAndSpeak(ctx: Context, reply: String, tag: String) {
        val prefs = JarvisPrefs(ctx)
        val shouldSpeak = prefs.isTtsEnabled() && ttsReady
        _state.update {
            it.copy(
                messages = it.messages + ChatMessage(fromUser = false, text = reply, tag = tag),
                orbState = if (shouldSpeak) OrbState.SPEAKING else OrbState.IDLE
            )
        }
        if (shouldSpeak) {
            ttsStateHook?.invoke(true)
            applyTtsLocale(ctx)
            tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "jarvis_${System.currentTimeMillis()}")
            scheduleTtsSafetyResume(reply)
        } else {
            ttsStateHook?.invoke(false)
        }
    }

    private fun scheduleTtsSafetyResume(reply: String) {
        ttsSafetyJob?.cancel()
        val estMs = (reply.length * 68L).coerceIn(1800L, 9000L)
        ttsSafetyJob = scope.launch {
            delay(estMs)
            if (_state.value.orbState == OrbState.SPEAKING) {
                notifyTtsFinished()
            }
        }
    }

    private fun isScreenMutatingAction(action: JarvisAction): Boolean = when (action) {
        is JarvisAction.TapElement,
        is JarvisAction.TapAt,
        is JarvisAction.TapText,
        is JarvisAction.DoubleTapAt,
        is JarvisAction.LongPressAt,
        is JarvisAction.Scroll,
        is JarvisAction.SwipeCoords,
        JarvisAction.PressEnter -> true
        else -> false
    }

    private fun findRiskyActionLabel(actions: List<JarvisAction>): String? {
        for (a in actions) {
            val label = when (a) {
                is JarvisAction.TapElement -> a.label
                is JarvisAction.TapAt -> a.label
                is JarvisAction.TapText -> a.targetText
                else -> null
            }
            if (JarvisSafetyGuard.isPublicPostOrSubmitLabel(label)) return label
        }
        return null
    }

    private fun describeAction(action: JarvisAction): String = when (action) {
        is JarvisAction.TapElement -> "टैप ${action.label.ifBlank { "#${action.elementId}" }}"
        is JarvisAction.TapAt -> "टैप ${action.label.ifBlank { "(${action.x.toInt()},${action.y.toInt()})" }}"
        is JarvisAction.DoubleTapAt -> "डबल-टैप ${action.label}"
        is JarvisAction.LongPressAt -> "लॉन्ग-प्रेस ${action.label}"
        is JarvisAction.SwipeCoords -> "स्वाइप ${action.label}"
        is JarvisAction.TapText -> "टैप '${action.targetText}'"
        is JarvisAction.TypeText -> "टाइप '${action.text.take(20)}'"
        is JarvisAction.Scroll -> "स्क्रॉल ${action.direction}"
        JarvisAction.PressEnter -> "Enter दबाना"
        is JarvisAction.OpenApp -> "${action.appQuery} खोलना"
        else -> action::class.simpleName ?: "Action"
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
}

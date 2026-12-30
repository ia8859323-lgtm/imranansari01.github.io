package com.imran.jarvis.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.imran.jarvis.MainActivity
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.JarvisWakeFilter
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.link.RemoteHandLinkManager
import com.imran.jarvis.link.RemoteLinkStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating draggable Arc-Reactor Jarvis Bubble + Expandable Mini-HUD + CONTINUOUS HANDS-FREE LISTENER.
 * - Toggle `LIVE सुनो` ON once -> keeps listening in real time across apps with NO repeated taps!
 * - Smart Wake-Word Filter (`JarvisWakeFilter`) ignores background chatter/TV and triggers ONLY on
 *   "Jarvis" / "जार्विस" (+ 15s natural follow-up window + instant "रुको"/"stop" interrupt!)
 * - Automatically pauses mic while TTS speaks so Jarvis never triggers on its own voice.
 * - Supports seamless Voice + Text switching directly on top of YouTube/Instagram/Chrome.
 */
class JarvisOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var bubbleView: FrameLayout? = null
    private var bubbleLabelView: TextView? = null
    private var hudView: LinearLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var restartListenJob: Job? = null

    private var statusTextView: TextView? = null
    private var planTextView: TextView? = null
    private var modelBadgeView: TextView? = null
    private var liveCallBtnView: TextView? = null
    private var handsFreeBtnView: TextView? = null
    private var micButtonView: TextView? = null
    private var stopButtonView: TextView? = null
    private var confirmCardView: LinearLayout? = null
    private var confirmPromptView: TextView? = null
    private var commandInputView: EditText? = null

    private var isHudExpanded = false
    private var hudTemporarilyHidden = false
    private var isHandsFreeActive = false
    private var isOneShotListening = false
    private var isTtsSpeaking = false
    private var isRecognizerBusy = false
    private var consecutiveErrors = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HANDS_FREE_ON -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                bootstrapOverlay()
                enableHandsFree(true)
                return START_STICKY
            }
            ACTION_HANDS_FREE_OFF -> {
                enableHandsFree(false)
                return START_STICKY
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        bootstrapOverlay()
        if (JarvisPrefs(this).isHandsFreeEnabled()) {
            enableHandsFree(true)
        }
        return START_STICKY
    }

    private fun bootstrapOverlay() {
        JarvisAgentExecutor.init(this)
        JarvisAgentExecutor.registerOverlayVisibilityHook { hide ->
            setTemporarilyHiddenForScreenshot(hide)
        }
        JarvisAgentExecutor.registerTtsStateHook { speaking ->
            isTtsSpeaking = speaking
            if (speaking) {
                pauseRecognizerSilently()
            } else if (isHandsFreeActive) {
                scheduleRestartListening(420L)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            ) {
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            runCatching { startForeground(NOTIF_ID, buildNotification(), fgsType) }
                .onFailure { startForeground(NOTIF_ID, buildNotification()) }
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        JarvisPointerOverlay.ensureAttached(this)
        showBubble()
        if (!_isRunning.value) {
            observeAgentState()
        }
        _isRunning.value = true
    }

    private fun enableHandsFree(enable: Boolean) {
        if (enable && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "लाइव सुनने के लिए माइक अनुमति दें।")
            return
        }
        JarvisPrefs(this).setHandsFreeEnabled(enable)
        isHandsFreeActive = enable
        _isHandsFree.value = enable
        JarvisAgentExecutor.setHandsFreeActive(enable)
        updateBubbleAppearance(JarvisAgentExecutor.state.value.orbState)
        updateHandsFreeButton()
        updateNotification()

        if (enable) {
            consecutiveErrors = 0
            if (!isTtsSpeaking) {
                scheduleRestartListening(200L)
            }
        } else {
            restartListenJob?.cancel()
            stopRecognizerCompletely()
        }
    }

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun dp(value: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics
    ).toInt()

    private fun roundedBg(fillHex: String, strokeHex: String, radiusDp: Float, strokeDp: Float = 1.2f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(strokeDp).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun showBubble() {
        if (bubbleView != null) return
        val wm = windowManager ?: return
        val sizePx = dp(58f)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(14f)
            y = (resources.displayMetrics.heightPixels * 0.40f).toInt()
        }

        val container = FrameLayout(this).apply {
            elevation = 18f
        }
        val label = TextView(this).apply {
            text = "J"
            textSize = 21f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        bubbleLabelView = label
        container.addView(
            label,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = (startX - dx).coerceAtLeast(0)
                    params.y = (startY + dy).coerceAtLeast(0)
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleHudExpanded()
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            bubbleView = container
            updateBubbleAppearance(OrbState.IDLE)
        }
    }

    private fun updateBubbleAppearance(orbState: OrbState) {
        val isGeminiLive = GeminiLiveSessionManager.isConnectedOrConnecting()
        val isRemoteLinked = RemoteHandLinkManager.state.value.status == RemoteLinkStatus.CONNECTED
        val strokeColor = when {
            isGeminiLive -> "#A855F7"
            isRemoteLinked -> "#38BDF8"
            orbState == OrbState.THINKING -> "#F59E0B"
            orbState == OrbState.SPEAKING -> "#3B82F6"
            isHandsFreeActive || isOneShotListening -> "#10B981"
            else -> "#00E5FF"
        }
        bubbleView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EB061224"))
            setStroke(dp(if (isGeminiLive || isHandsFreeActive || isRemoteLinked) 3.2f else 2.4f), Color.parseColor(strokeColor))
        }
        bubbleLabelView?.setTextColor(Color.parseColor(strokeColor))
        bubbleLabelView?.text = when {
            isGeminiLive -> "◉J"
            isRemoteLinked -> "⇄J"
            isHandsFreeActive -> "●J"
            else -> "J"
        }
    }

    private fun toggleHudExpanded() {
        if (isHudExpanded) collapseHud() else expandHud()
    }

    private fun expandHud() {
        val wm = windowManager ?: return
        isHudExpanded = true
        bubbleView?.visibility = View.GONE

        if (hudView != null) {
            hudView?.visibility = View.VISIBLE
            refreshModelBadge()
            updateHandsFreeButton()
            return
        }

        val widthPx = (resources.displayMetrics.widthPixels - dp(22f)).coerceAtMost(dp(390f))
        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(22f)
        }
        hudParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#F2061224", "#00E5FF", 18f, 1.5f)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            elevation = 24f
        }

        // Header Row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "JARVIS v4"
            textSize = 11f
            setTextColor(Color.parseColor("#00E5FF"))
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val liveBtn = TextView(this).apply {
            text = "📞 CALL"
            textSize = 9.2f
            setTextColor(Color.parseColor("#E9D5FF"))
            paint.isFakeBoldText = true
            background = roundedBg("#2E1065", "#A855F7", 6f, 1f)
            setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
            setOnClickListener { toggleGeminiLiveCallFromHud() }
        }
        liveCallBtnView = liveBtn
        val hfBtn = TextView(this).apply {
            textSize = 9.2f
            paint.isFakeBoldText = true
            setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
            setOnClickListener { enableHandsFree(!isHandsFreeActive) }
        }
        handsFreeBtnView = hfBtn
        val badge = TextView(this).apply {
            text = "HELIUM"
            textSize = 8.8f
            setTextColor(Color.parseColor("#04101E"))
            paint.isFakeBoldText = true
            background = roundedBg("#10B981", "#10B981", 6f, 0f)
            setPadding(dp(5f), dp(2f), dp(5f), dp(2f))
        }
        modelBadgeView = badge
        val openAppBtn = headerIconBtn("↗") {
            collapseHud()
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }
        val collapseBtn = headerIconBtn("—") { collapseHud() }

        header.addView(title)
        header.addView(liveBtn)
        header.addView(spacerW(4f))
        header.addView(hfBtn)
        header.addView(spacerW(4f))
        header.addView(badge)
        header.addView(spacerW(4f))
        header.addView(openAppBtn)
        header.addView(spacerW(4f))
        header.addView(collapseBtn)
        root.addView(header)

        // Active Plan Line (Skydive-style transparency!)
        val plan = TextView(this).apply {
            textSize = 10f
            setTextColor(Color.parseColor("#38BDF8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
            setPadding(0, dp(4f), 0, 0)
        }
        planTextView = plan
        root.addView(plan)

        // Status Line
        val status = TextView(this).apply {
            text = JarvisAgentExecutor.state.value.statusText
            textSize = 11.5f
            setTextColor(Color.parseColor("#E6F7FF"))
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(5f), 0, dp(6f))
        }
        statusTextView = status
        root.addView(status)

        // Dynamic Confirm / Cancel Card for public Post/Send/Delete
        val confirmCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#1F2A1208", "#F59E0B", 10f, 1.2f)
            setPadding(dp(9f), dp(7f), dp(9f), dp(7f))
            visibility = View.GONE
        }
        val confirmPrompt = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#FDE68A"))
            paint.isFakeBoldText = true
        }
        confirmPromptView = confirmPrompt
        val confirmBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6f), 0, 0)
        }
        val approveBtn = pillButton("✓ हाँ, पूरा करें", "#10B981", "#04101E") {
            JarvisAgentExecutor.respondConfirmation(true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val denyBtn = pillButton("✕ रोकें", "#F43F5E", "#FFFFFF") {
            JarvisAgentExecutor.respondConfirmation(false)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        confirmBtns.addView(approveBtn)
        confirmBtns.addView(spacerW(8f))
        confirmBtns.addView(denyBtn)
        confirmCard.addView(confirmPrompt)
        confirmCard.addView(confirmBtns)
        confirmCardView = confirmCard
        root.addView(confirmCard)
        root.addView(spacerH(6f))

        // Input + Send + Mic + Stop Row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            hint = "आदेश लिखें या 'जार्विस...' बोलें"
            setHintTextColor(Color.parseColor("#7CA3C2"))
            setTextColor(Color.parseColor("#E6F7FF"))
            textSize = 12f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = roundedBg("#0B1B33", "#1E4B6E", 10f, 1f)
            setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnTouchListener { v, _ ->
                setHudFocusable(true)
                v.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
                false
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    sendTypedCommand()
                    true
                } else false
            }
        }
        commandInputView = input

        val sendBtn = pillButton("भेजें", "#00E5FF", "#04101E") { sendTypedCommand() }
        val micBtn = pillButton("🎤", "#10B981", "#04101E") { triggerOneShotVoice() }
        micButtonView = micBtn
        val stopBtn = pillButton("■", "#F43F5E", "#FFFFFF") {
            JarvisAgentExecutor.cancelActiveTask()
        }.apply { visibility = View.GONE }
        stopButtonView = stopBtn

        inputRow.addView(input)
        inputRow.addView(spacerW(6f))
        inputRow.addView(sendBtn)
        inputRow.addView(spacerW(6f))
        inputRow.addView(micBtn)
        inputRow.addView(spacerW(4f))
        inputRow.addView(stopBtn)
        root.addView(inputRow)
        root.addView(spacerH(8f))

        // Quick Actions Strip (verified 120Hz gestures)
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val pills = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "↓ नीचे" to { runQuick(JarvisAction.Scroll("down"), "SCROLL") },
            "↑ ऊपर" to { runQuick(JarvisAction.Scroll("up"), "SCROLL") },
            "👍 लाइक" to { runQuick(JarvisAction.TapText("Like"), "LIKE") },
            "❤ 2x" to { runQuick(JarvisAction.DoubleTapAt(500f, 500f, true, "Like"), "DOUBLE TAP") },
            "💬 कमेंट" to { runQuick(JarvisAction.TapText("Comment"), "COMMENT") },
            "← बैक" to { runQuick(JarvisAction.GlobalNav(GlobalNavAction.BACK), "NAV") },
            "⌂ होम" to { runQuick(JarvisAction.GlobalNav(GlobalNavAction.HOME), "NAV") }
        ).forEachIndexed { idx, (label, action) ->
            if (idx > 0) pills.addView(spacerW(6f))
            pills.addView(pillButton(label, "#0F2442", "#00E5FF", "#1E4B6E") { action() })
        }
        scroll.addView(pills)
        root.addView(scroll)

        runCatching {
            wm.addView(root, params)
            hudView = root
            refreshModelBadge()
            updateHandsFreeButton()
        }
    }

    private fun updateHandsFreeButton() {
        handsFreeBtnView?.apply {
            text = if (isHandsFreeActive) "🎙 LIVE" else "🎙 OFF"
            setTextColor(Color.parseColor(if (isHandsFreeActive) "#04101E" else "#94A3B8"))
            background = if (isHandsFreeActive) {
                roundedBg("#10B981", "#10B981", 6f, 0f)
            } else {
                roundedBg("#0F2442", "#1E4B6E", 6f, 1f)
            }
        }
    }

    private fun toggleGeminiLiveCallFromHud() {
        if (GeminiLiveSessionManager.isConnectedOrConnecting()) {
            GeminiLiveSessionManager.stopSession()
            updateLiveCallButton()
            updateNotification()
            return
        }
        // Release SpeechRecognizer mic cleanly before AudioRecord starts
        if (isHandsFreeActive) {
            enableHandsFree(false)
        } else {
            stopRecognizerCompletely()
        }
        val res = GeminiLiveSessionManager.startSession(this)
        res.onFailure { err ->
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, err.message ?: "Live कॉल शुरू नहीं हो सकी")
        }
        updateLiveCallButton()
        updateNotification()
    }

    private fun updateLiveCallButton() {
        val active = GeminiLiveSessionManager.isConnectedOrConnecting()
        liveCallBtnView?.apply {
            text = if (active) "■ END" else "📞 CALL"
            setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#E9D5FF"))
            background = if (active) {
                roundedBg("#E11D48", "#FB7185", 6f, 1f)
            } else {
                roundedBg("#2E1065", "#A855F7", 6f, 1f)
            }
        }
    }

    private fun refreshModelBadge() {
        val prefs = JarvisPrefs(this)
        val hasKey = prefs.getGeminiApiKey().isNotBlank()
        modelBadgeView?.text = if (hasKey) prefs.getSelectedModel().shortBadge else "OFFLINE"
        modelBadgeView?.background = if (hasKey) {
            roundedBg("#10B981", "#10B981", 6f, 0f)
        } else {
            roundedBg("#00E5FF", "#00E5FF", 6f, 0f)
        }
    }

    private fun runQuick(action: JarvisAction, tag: String) {
        setHudFocusable(false)
        JarvisAgentExecutor.runDirectAction(this, action, tag)
    }

    private fun sendTypedCommand() {
        val txt = commandInputView?.text?.toString()?.trim().orEmpty()
        commandInputView?.setText("")
        hideKeyboardAndReleaseFocus()
        if (txt.isNotEmpty()) {
            if (GeminiLiveSessionManager.isConnectedOrConnecting()) {
                GeminiLiveSessionManager.sendLiveText(txt)
            } else {
                JarvisAgentExecutor.submitCommand(this, txt)
            }
        }
    }

    private fun setHudFocusable(focusable: Boolean) {
        val wm = windowManager ?: return
        val v = hudView ?: return
        val p = hudParams ?: return
        p.flags = if (focusable) {
            p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            p.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun hideKeyboardAndReleaseFocus() {
        commandInputView?.let { ed ->
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(ed.windowToken, 0)
            ed.clearFocus()
        }
        setHudFocusable(false)
    }

    private fun collapseHud() {
        hideKeyboardAndReleaseFocus()
        isHudExpanded = false
        hudView?.visibility = View.GONE
        if (!hudTemporarilyHidden) {
            bubbleView?.visibility = View.VISIBLE
        }
    }

    private fun setTemporarilyHiddenForScreenshot(hide: Boolean) {
        hudTemporarilyHidden = hide
        if (hide) {
            bubbleView?.visibility = View.INVISIBLE
            hudView?.visibility = View.INVISIBLE
        } else {
            bubbleView?.visibility = if (isHudExpanded) View.GONE else View.VISIBLE
            hudView?.visibility = if (isHudExpanded) View.VISIBLE else View.GONE
        }
    }

    private fun triggerOneShotVoice() {
        if (isOneShotListening) {
            isOneShotListening = false
            stopRecognizerCompletely()
            if (isHandsFreeActive) scheduleRestartListening(400L)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "माइक अनुमति के लिए Imran Jarvis ऐप खोलें।")
            return
        }
        hideKeyboardAndReleaseFocus()
        isOneShotListening = true
        micButtonView?.text = "●"
        micButtonView?.background = roundedBg("#F43F5E", "#F43F5E", 10f, 0f)
        JarvisAgentExecutor.updateOrbState(OrbState.LISTENING, "सुन रहा हूँ... बोलिए")
        startRecognizerInternal()
    }

    private fun scheduleRestartListening(delayMs: Long) {
        restartListenJob?.cancel()
        if (!isHandsFreeActive || isTtsSpeaking) return
        restartListenJob = serviceScope.launch {
            delay(delayMs)
            if (isHandsFreeActive && !isTtsSpeaking && !isRecognizerBusy) {
                startRecognizerInternal()
            }
        }
    }

    private fun pauseRecognizerSilently() {
        restartListenJob?.cancel()
        stopRecognizerCompletely()
    }

    private fun stopRecognizerCompletely() {
        isRecognizerBusy = false
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        resetMicButton()
    }

    private fun startRecognizerInternal() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "Voice उपलब्ध नहीं है — लिखकर आदेश दें।")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            enableHandsFree(false)
            return
        }
        stopRecognizerCompletely()
        isRecognizerBusy = true

        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(this) }.getOrNull() ?: run {
            isRecognizerBusy = false
            if (isHandsFreeActive) scheduleRestartListening(1500L)
            return
        }
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (isOneShotListening) {
                    JarvisAgentExecutor.updateOrbState(OrbState.LISTENING, "सुन रहा हूँ... बोलिए")
                }
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (isOneShotListening) {
                    JarvisAgentExecutor.updateOrbState(OrbState.THINKING, "समझ रहा हूँ...")
                }
            }

            override fun onError(error: Int) {
                isRecognizerBusy = false
                val wasOneShot = isOneShotListening
                isOneShotListening = false
                resetMicButton()

                if (wasOneShot && !isHandsFreeActive) {
                    JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "दोबारा बोलें (Voice error $error)")
                    return
                }
                if (isHandsFreeActive && !isTtsSpeaking) {
                    val backoff = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            consecutiveErrors = 0
                            350L
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> {
                            consecutiveErrors++
                            (700L + consecutiveErrors * 300L).coerceAtMost(2200L)
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            enableHandsFree(false)
                            return
                        }
                        else -> {
                            consecutiveErrors++
                            (900L + consecutiveErrors * 350L).coerceAtMost(2600L)
                        }
                    }
                    scheduleRestartListening(backoff)
                }
            }

            override fun onResults(results: Bundle?) {
                isRecognizerBusy = false
                consecutiveErrors = 0
                val wasOneShot = isOneShotListening
                isOneShotListening = false
                resetMicButton()

                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    handleTranscript(spoken, forceExecute = wasOneShot)
                }
                if (isHandsFreeActive && !isTtsSpeaking) {
                    scheduleRestartListening(450L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank() && isOneShotListening) {
                    statusTextView?.text = "\"$partial\""
                } else if (partial.isNotBlank() && isHandsFreeActive && JarvisAgentExecutor.state.value.isRunning) {
                    // Instant partial interrupt when user says "stop" / "रुको"
                    if (JarvisWakeFilter.isInterruptPhrase(partial)) {
                        JarvisAgentExecutor.cancelActiveTask("वॉइस इंटरप्ट: टास्क रोक दिया गया।")
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val hindi = JarvisPrefs(this).isHindiVoice()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hindi) "hi-IN" else "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            isRecognizerBusy = false
            if (isHandsFreeActive) scheduleRestartListening(1200L)
        }
    }

    private fun handleTranscript(spoken: String, forceExecute: Boolean) {
        if (forceExecute) {
            if (JarvisWakeFilter.isInterruptPhrase(spoken) && JarvisAgentExecutor.state.value.isRunning) {
                JarvisAgentExecutor.cancelActiveTask("टास्क रोक दिया गया।")
            } else {
                JarvisAgentExecutor.submitCommand(this, spoken)
            }
            return
        }

        val prefs = JarvisPrefs(this)
        val decision = JarvisWakeFilter.evaluate(
            rawTranscript = spoken,
            wakeWordRequired = prefs.isWakeWordRequired(),
            inFollowUpWindow = JarvisAgentExecutor.isFollowUpWindowActive(),
            isAgentRunning = JarvisAgentExecutor.state.value.isRunning
        )
        when (decision) {
            is JarvisWakeFilter.Decision.Execute -> {
                JarvisAgentExecutor.submitCommand(this, decision.command)
            }
            JarvisWakeFilter.Decision.WakeOnly -> {
                JarvisAgentExecutor.speakQuick(this, "जी इमरान, बोलिए!")
            }
            JarvisWakeFilter.Decision.Interrupt -> {
                JarvisAgentExecutor.cancelActiveTask("ठीक है इमरान, रुक गया!")
                JarvisAgentExecutor.speakQuick(this, "ठीक है, रुक गया।")
            }
            JarvisWakeFilter.Decision.Ignore -> Unit
        }
    }

    private fun resetMicButton() {
        micButtonView?.text = "🎤"
        micButtonView?.background = roundedBg("#10B981", "#10B981", 10f, 0f)
    }

    private fun observeAgentState() {
        serviceScope.launch {
            JarvisAgentExecutor.state.collect { st ->
                statusTextView?.text = st.statusText
                if (st.activePlan.isNotBlank()) {
                    planTextView?.visibility = View.VISIBLE
                    planTextView?.text = "🧭 ${st.activePlan}"
                } else {
                    planTextView?.visibility = View.GONE
                }
                stopButtonView?.visibility = if (st.isRunning) View.VISIBLE else View.GONE
                val confirm = st.pendingConfirm
                if (confirm != null) {
                    confirmCardView?.visibility = View.VISIBLE
                    confirmPromptView?.text = "⚠️ ${confirm.prompt}"
                } else {
                    confirmCardView?.visibility = View.GONE
                }
                updateBubbleAppearance(st.orbState)
                updateLiveCallButton()
                refreshModelBadge()
            }
        }
        serviceScope.launch {
            GeminiLiveSessionManager.state.collect { live ->
                if (live.connection != LiveConnectionState.DISCONNECTED) {
                    statusTextView?.text = live.statusLabel
                }
                updateLiveCallButton()
                updateBubbleAppearance(JarvisAgentExecutor.state.value.orbState)
                updateNotification()
            }
        }
        serviceScope.launch {
            RemoteHandLinkManager.state.collect {
                updateBubbleAppearance(JarvisAgentExecutor.state.value.orbState)
                updateNotification()
            }
        }
    }

    private fun headerIconBtn(symbol: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = 13f
            setTextColor(Color.parseColor("#E6F7FF"))
            gravity = Gravity.CENTER
            background = roundedBg("#0F2442", "#1E4B6E", 8f, 1f)
            setPadding(dp(9f), dp(2f), dp(9f), dp(2f))
            setOnClickListener { onClick() }
        }
    }

    private fun pillButton(
        text: String,
        bgHex: String,
        fgHex: String,
        strokeHex: String = bgHex,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 11f
            setTextColor(Color.parseColor(fgHex))
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            background = roundedBg(bgHex, strokeHex, 9f, 1f)
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            setOnClickListener { onClick() }
        }
    }

    private fun spacerW(dpVal: Float): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(dpVal), 1)
    }

    private fun spacerH(dpVal: Float): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(dpVal))
    }

    override fun onDestroy() {
        isHandsFreeActive = false
        _isHandsFree.value = false
        restartListenJob?.cancel()
        stopRecognizerCompletely()
        JarvisAgentExecutor.registerOverlayVisibilityHook(null)
        JarvisAgentExecutor.registerTtsStateHook(null)
        JarvisAgentExecutor.setHandsFreeActive(false)
        serviceScope.cancel()
        bubbleView?.let { runCatching { windowManager?.removeView(it) } }
        hudView?.let { runCatching { windowManager?.removeView(it) } }
        bubbleView = null
        hudView = null
        JarvisPointerOverlay.detach()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Jarvis Live Agent", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isLiveCall = GeminiLiveSessionManager.isConnectedOrConnecting()
        val isRemote = RemoteHandLinkManager.state.value.status == RemoteLinkStatus.CONNECTED
        val title = when {
            isLiveCall -> "Imran Jarvis v4.0 • GEMINI LIVE CALL"
            isRemote -> "Imran Jarvis v4.0 • REMOTE HAND LINK"
            isHandsFreeActive -> "Imran Jarvis v4.0 • LIVE MIC"
            else -> "Imran Jarvis v4.0 Active"
        }
        val text = when {
            isLiveCall -> "रियल-टाइम Gemini Live कॉल चालू है — सीधे बात करें!"
            isRemote -> "ऑनलाइन Bridge से जुड़ा हुआ है (Room: ${RemoteHandLinkManager.state.value.roomCode})"
            isHandsFreeActive -> "LIVE सुन रहा है — 'जार्विस' बोलकर कोई भी आदेश दें"
            else -> "बबल दबाकर लाइव कॉल या किसी भी ऐप पर सीधे बोलें"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "बंद करें", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.imran.jarvis.OVERLAY_START"
        const val ACTION_STOP = "com.imran.jarvis.OVERLAY_STOP"
        const val ACTION_HANDS_FREE_ON = "com.imran.jarvis.HANDS_FREE_ON"
        const val ACTION_HANDS_FREE_OFF = "com.imran.jarvis.HANDS_FREE_OFF"
        const val EXTRA_AUTO_LISTEN = "auto_listen"
        private const val CHANNEL_ID = "jarvis_overlay"
        private const val NOTIF_ID = 5501

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isHandsFree = MutableStateFlow(false)
        val isHandsFree: StateFlow<Boolean> = _isHandsFree.asStateFlow()
    }
}

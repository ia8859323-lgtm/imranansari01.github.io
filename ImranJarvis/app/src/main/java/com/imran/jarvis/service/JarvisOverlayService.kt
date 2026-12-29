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
import com.imran.jarvis.core.OrbState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating draggable Arc-Reactor Jarvis Bubble + Expandable Mini-HUD Agent.
 * Works directly on top of YouTube, Instagram, Chrome, or any app WITHOUT leaving the screen:
 * - Voice Mic command directly inside overlay
 * - Text command input (smart focus toggle)
 * - Live step progress & Gemini Helium reply status
 * - Confirm/Cancel gate for public Post/Send/Delete actions
 * - Quick pills (Scroll ↓/↑, Like, Comment, Back, Home)
 * - Manages the animated cyan JarvisPointerOverlay lifecycle
 */
class JarvisOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var bubbleView: FrameLayout? = null
    private var hudView: LinearLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private var statusTextView: TextView? = null
    private var modelBadgeView: TextView? = null
    private var micButtonView: TextView? = null
    private var stopButtonView: TextView? = null
    private var confirmCardView: LinearLayout? = null
    private var confirmPromptView: TextView? = null
    private var commandInputView: EditText? = null

    private var isHudExpanded = false
    private var hudTemporarilyHidden = false
    private var isListeningOverlay = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        JarvisAgentExecutor.init(this)
        JarvisAgentExecutor.registerOverlayVisibilityHook { hide ->
            setTemporarilyHiddenForScreenshot(hide)
        }
        startForeground(NOTIF_ID, buildNotification())
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        JarvisPointerOverlay.ensureAttached(this)
        showBubble()
        observeAgentState()
        _isRunning.value = true
        return START_STICKY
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
        val sizePx = dp(56f)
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
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6061224"))
                setStroke(dp(2.4f), Color.parseColor("#00E5FF"))
            }
            elevation = 18f
        }
        val label = TextView(this).apply {
            text = "J"
            textSize = 21f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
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
                    if (!moved) {
                        toggleHudExpanded()
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            bubbleView = container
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
            return
        }

        val widthPx = (resources.displayMetrics.widthPixels - dp(24f)).coerceAtMost(dp(380f))
        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(24f)
        }
        hudParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#F0061224", "#00E5FF", 18f, 1.5f)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            elevation = 24f
        }

        // Header Row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "IMRAN JARVIS"
            textSize = 12f
            setTextColor(Color.parseColor("#00E5FF"))
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val badge = TextView(this).apply {
            text = "HELIUM"
            textSize = 9.5f
            setTextColor(Color.parseColor("#04101E"))
            paint.isFakeBoldText = true
            background = roundedBg("#10B981", "#10B981", 6f, 0f)
            setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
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
        header.addView(badge)
        header.addView(spacerW(6f))
        header.addView(openAppBtn)
        header.addView(spacerW(6f))
        header.addView(collapseBtn)
        root.addView(header)

        // Status Line
        val status = TextView(this).apply {
            text = JarvisAgentExecutor.state.value.statusText
            textSize = 11.5f
            setTextColor(Color.parseColor("#E6F7FF"))
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6f), 0, dp(6f))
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

        // Input + Mic + Send + Stop Row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            hint = "उदा: लाइक करो और अच्छा कमेंट लिखो..."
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

        val sendBtn = pillButton("भेजें", "#00E5FF", "#04101E") {
            sendTypedCommand()
        }
        val micBtn = pillButton("🎤", "#10B981", "#04101E") {
            toggleOverlayVoice()
        }
        micButtonView = micBtn

        val stopBtn = pillButton("■", "#F43F5E", "#FFFFFF") {
            JarvisAgentExecutor.cancelActiveTask()
        }.apply {
            visibility = View.GONE
        }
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

        // Quick Actions Strip (usable directly over YouTube / Shorts / Reels)
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val pills = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        listOf(
            "↓ नीचे" to { runQuick(JarvisAction.Scroll("down"), "SCROLL") },
            "↑ ऊपर" to { runQuick(JarvisAction.Scroll("up"), "SCROLL") },
            "👍 लाइक" to { runQuick(JarvisAction.TapText("Like"), "LIKE") },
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
            JarvisAgentExecutor.submitCommand(this, txt)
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
        stopOverlayVoice()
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

    private fun toggleOverlayVoice() {
        if (isListeningOverlay) {
            stopOverlayVoice()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "माइक अनुमति के लिए पहले Imran Jarvis ऐप खोलें।")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "Voice उपलब्ध नहीं है — लिखकर आदेश दें।")
            return
        }
        hideKeyboardAndReleaseFocus()
        stopOverlayVoice()
        isListeningOverlay = true
        micButtonView?.text = "●"
        micButtonView?.background = roundedBg("#F43F5E", "#F43F5E", 10f, 0f)
        JarvisAgentExecutor.updateOrbState(OrbState.LISTENING, "सुन रहा हूँ... बोलिए")

        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListeningOverlay = false
                resetMicButton()
                JarvisAgentExecutor.updateOrbState(OrbState.THINKING, "समझ रहा हूँ...")
            }

            override fun onError(error: Int) {
                isListeningOverlay = false
                resetMicButton()
                JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "दोबारा बोलें (Voice error $error)")
            }

            override fun onResults(results: Bundle?) {
                isListeningOverlay = false
                resetMicButton()
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    JarvisAgentExecutor.submitCommand(this@JarvisOverlayService, spoken)
                } else {
                    JarvisAgentExecutor.updateOrbState(OrbState.IDLE, "आवाज़ सुनाई नहीं दी।")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) statusTextView?.text = "\"$partial\""
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val hindi = JarvisPrefs(this).isHindiVoice()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hindi) "hi-IN" else "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    private fun stopOverlayVoice() {
        isListeningOverlay = false
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        resetMicButton()
    }

    private fun resetMicButton() {
        micButtonView?.text = "🎤"
        micButtonView?.background = roundedBg("#10B981", "#10B981", 10f, 0f)
    }

    private fun observeAgentState() {
        serviceScope.launch {
            JarvisAgentExecutor.state.collect { st ->
                statusTextView?.text = st.statusText
                stopButtonView?.visibility = if (st.isRunning) View.VISIBLE else View.GONE
                val confirm = st.pendingConfirm
                if (confirm != null) {
                    confirmCardView?.visibility = View.VISIBLE
                    confirmPromptView?.text = "⚠️ ${confirm.prompt}"
                } else {
                    confirmCardView?.visibility = View.GONE
                }
                refreshModelBadge()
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
        stopOverlayVoice()
        JarvisAgentExecutor.registerOverlayVisibilityHook(null)
        serviceScope.cancel()
        bubbleView?.let { runCatching { windowManager?.removeView(it) } }
        hudView?.let { runCatching { windowManager?.removeView(it) } }
        bubbleView = null
        hudView = null
        JarvisPointerOverlay.detach()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Jarvis Floating HUD Agent", NotificationManager.IMPORTANCE_LOW)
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
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Imran Jarvis v2.0 Active")
            .setContentText("बबल दबाकर YouTube या किसी भी ऐप पर सीधे बोलें")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "बंद करें", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.imran.jarvis.OVERLAY_START"
        const val ACTION_STOP = "com.imran.jarvis.OVERLAY_STOP"
        const val EXTRA_AUTO_LISTEN = "auto_listen"
        private const val CHANNEL_ID = "jarvis_overlay"
        private const val NOTIF_ID = 5501

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}

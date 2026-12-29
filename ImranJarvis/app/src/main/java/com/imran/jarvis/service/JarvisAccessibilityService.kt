package com.imran.jarvis.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.ScreenNode
import com.imran.jarvis.core.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Hardened Android AccessibilityService powering Imran Jarvis v3.0:
 * - Multi-window UI tree dump (reads YouTube comment sheets, dialogs, popups — skips own overlay!)
 * - Awaited `GestureResultCallback` so taps & scrolls NEVER silently drop or falsely report OK
 * - Hybrid Smart Scroll (human curved Bezier swipe inside scrollable bounds + ACTION_SCROLL fallback)
 * - Scored Smart Click with social synonyms & negative penalty ("dislike" never matches "like"!)
 * - Dual-strategy Tap (`ACTION_CLICK` -> physical `dispatchGesture` fallback)
 * - Smart Type (`ACTION_SET_TEXT` -> focus/tap -> Clipboard `ACTION_PASTE` fallback)
 * - Double-Tap, Long-Press, Coordinate Swipe, IME Enter
 * - Safe Android 11+ `takeScreenshot()` Vision (strictly blocked on banking/UPI/wallet apps)
 */
class JarvisAccessibilityService : AccessibilityService() {

    private val screenshotExecutor = Executors.newSingleThreadExecutor()
    private val lastNodeBounds = HashMap<Int, Rect>()
    private val lastNodeLabels = HashMap<Int, String>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { pkg ->
            if (pkg.isNotBlank() && pkg != packageName) {
                currentForegroundPackage = pkg
            }
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        _isConnected.value = false
        screenshotExecutor.shutdownNow()
        super.onDestroy()
    }

    /** Collects non-Jarvis active application roots (main window + popups/bottom sheets). */
    private fun activeRoots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        runCatching {
            val winList = windows
            if (!winList.isNullOrEmpty()) {
                // Prioritize focused/active application windows first, skip our own overlay
                winList.sortedByDescending {
                    (if (it.isActive) 4 else 0) +
                        (if (it.isFocused) 2 else 0) +
                        (if (it.type == AccessibilityWindowInfo.TYPE_APPLICATION) 1 else 0)
                }.forEach { w ->
                    val r = w.root ?: return@forEach
                    val pkg = r.packageName?.toString().orEmpty()
                    if (pkg != packageName && w.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) {
                        list.add(r)
                    }
                }
            }
        }
        if (list.isEmpty()) {
            rootInActiveWindow?.let { r ->
                if (r.packageName?.toString() != packageName) list.add(r)
            }
        }
        // Fallback if user is literally testing inside Imran Jarvis app itself
        if (list.isEmpty()) {
            rootInActiveWindow?.let { list.add(it) }
        }
        return list
    }

    private fun currentAppPackage(): String {
        val r = activeRoots().firstOrNull()
        return r?.packageName?.toString()?.takeIf { it.isNotBlank() } ?: currentForegroundPackage
    }

    fun performNav(nav: GlobalNavAction): Pair<Boolean, String> {
        val actionId = when (nav) {
            GlobalNavAction.HOME -> GLOBAL_ACTION_HOME
            GlobalNavAction.BACK -> GLOBAL_ACTION_BACK
            GlobalNavAction.RECENTS -> GLOBAL_ACTION_RECENTS
            GlobalNavAction.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
            GlobalNavAction.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
            GlobalNavAction.SCREENSHOT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                GLOBAL_ACTION_TAKE_SCREENSHOT
            } else {
                return false to "Android 9+ ज़रूरी है"
            }
            GlobalNavAction.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                GLOBAL_ACTION_LOCK_SCREEN
            } else {
                return false to "Android 9+ ज़रूरी है"
            }
        }
        val ok = performGlobalAction(actionId)
        return ok to if (ok) "पूरा हुआ" else "सिस्टम ने अनुमति नहीं दी"
    }

    /** Awaits actual OS completion of a touch gesture instead of returning optimistically. */
    private suspend fun dispatchGestureAndAwait(gesture: GestureDescription, timeoutMs: Long = 1600L): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }

    /**
     * Hybrid Smart Scroll:
     * 1. Finds the largest visible scrollable container on screen (works inside YouTube comments, Settings, Chrome, Reels).
     * 2. Executes a smooth curved Bezier human-like swipe inside SAFE inner bounds (avoiding status bar / bottom bar!).
     * 3. Awaits GestureResultCallback; if cancelled OR screen didn't move, retries with Accessibility `ACTION_SCROLL_FORWARD/BACKWARD`!
     */
    suspend fun performScrollSmart(direction: String): Pair<Boolean, String> {
        val pkg = currentAppPackage()
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, "scroll")
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val dir = direction.lowercase(Locale.US)

        val beforeSig = dumpInteractiveScreen(maxNodes = 40).signature()
        val scrollableNode = findLargestScrollableNode(dir == "left" || dir == "right")
        val bounds = Rect()
        if (scrollableNode != null) {
            scrollableNode.getBoundsInScreen(bounds)
        }
        // Safe rectangle avoiding punch-hole status bar & bottom navigation bar
        val useBox = !bounds.isEmpty && bounds.height() > h * 0.25f && bounds.width() > w * 0.35f
        val left = if (useBox) bounds.left.toFloat() else 0f
        val right = if (useBox) bounds.right.toFloat() else w
        val top = (if (useBox) bounds.top.toFloat() else 0f).coerceAtLeast(h * 0.14f)
        val bottom = (if (useBox) bounds.bottom.toFloat() else h).coerceAtMost(h * 0.86f)
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        val usableH = (bottom - top).coerceAtLeast(h * 0.28f)
        val usableW = (right - left).coerceAtLeast(w * 0.35f)

        val startX: Float
        val startY: Float
        val endX: Float
        val endY: Float
        val label: String

        when (dir) {
            "up" -> {
                startX = cx; startY = top + usableH * 0.22f
                endX = cx; endY = top + usableH * 0.82f
                label = "Scroll ↑"
            }
            "left" -> {
                // Move viewport left -> drag finger from left to right
                startX = left + usableW * 0.18f; startY = cy
                endX = left + usableW * 0.84f; endY = cy
                label = "Scroll ←"
            }
            "right" -> {
                // Move viewport right -> drag finger from right to left
                startX = left + usableW * 0.84f; startY = cy
                endX = left + usableW * 0.18f; endY = cy
                label = "Scroll →"
            }
            else -> {
                startX = cx; startY = top + usableH * 0.80f
                endX = cx; endY = top + usableH * 0.20f
                label = "Scroll ↓"
            }
        }

        // Curved human-like Bezier path (prevents apps from rejecting synthetic straight lines)
        val path = Path().apply {
            moveTo(startX, startY)
            val ctrlX = (startX + endX) * 0.5f + (if (dir == "up" || dir == "down") 16f else 0f)
            val ctrlY = (startY + endY) * 0.5f
            quadTo(ctrlX, ctrlY, endX, endY)
        }
        JarvisPointerOverlay.showSwipe(this, startX, startY, endX, endY, label, durationMs = 420L)
        delay(80L)
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 420L))
            .build()
        val gestureOk = dispatchGestureAndAwait(gesture, timeoutMs = 1500L)
        delay(180L)
        val afterSig = dumpInteractiveScreen(maxNodes = 40).signature()
        if (gestureOk && afterSig != beforeSig) {
            return true to "$label पूरा हुआ"
        }

        // Fallback: native Accessibility ACTION_SCROLL_FORWARD / BACKWARD on the scrollable container
        if (scrollableNode != null) {
            val scrollAction = if (dir == "up" || dir == "left") {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            }
            val nodeScrolled = scrollableNode.performAction(scrollAction)
            if (nodeScrolled) {
                return true to "$label (smart fallback) पूरा हुआ"
            }
        }
        return gestureOk to if (gestureOk) "$label भेजा गया (स्क्रीन अंत पर हो सकती है)" else "$label विफल — दोबारा कोशिश करें"
    }

    suspend fun swipeCoords(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        normalized: Boolean = true,
        label: String = "Swipe"
    ): Pair<Boolean, String> {
        val pkg = currentAppPackage()
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, label)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val dm = resources.displayMetrics
        val sx = toPx(x1, dm.widthPixels, normalized)
        val sy = toPx(y1, dm.heightPixels, normalized)
        val ex = toPx(x2, dm.widthPixels, normalized)
        val ey = toPx(y2, dm.heightPixels, normalized)

        JarvisPointerOverlay.showSwipe(this, sx, sy, ex, ey, label, durationMs = 380L)
        delay(80L)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 380L))
            .build()
        val ok = dispatchGestureAndAwait(gesture, timeoutMs = 1500L)
        return ok to if (ok) "'$label' स्वाइप पूरा हुआ" else "स्वाइप विफल"
    }

    fun dumpInteractiveScreen(maxNodes: Int = 90): ScreenSnapshot {
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val roots = activeRoots()
        if (roots.isEmpty()) {
            return ScreenSnapshot(
                currentForegroundPackage,
                w,
                h,
                JarvisSafetyGuard.isProtectedPackage(currentForegroundPackage),
                emptyList()
            )
        }

        val pkg = roots.first().packageName?.toString() ?: currentForegroundPackage
        if (JarvisSafetyGuard.isProtectedPackage(pkg)) {
            lastNodeBounds.clear()
            lastNodeLabels.clear()
            return ScreenSnapshot(pkg, w, h, isProtected = true, nodes = emptyList())
        }

        val nodes = mutableListOf<ScreenNode>()
        lastNodeBounds.clear()
        lastNodeLabels.clear()
        for (root in roots) {
            if (nodes.size >= maxNodes) break
            collectInteractiveNodes(root, w, h, nodes, maxNodes)
        }
        return ScreenSnapshot(pkg, w, h, isProtected = false, nodes = nodes)
    }

    suspend fun tapElementSmart(elementId: Int, labelHint: String = ""): Pair<Boolean, String> {
        val pkg = currentAppPackage()
        val storedLabel = lastNodeLabels[elementId] ?: labelHint
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, storedLabel)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val rect = lastNodeBounds[elementId]
        if (rect != null && !rect.isEmpty) {
            val boxF = RectF(rect)
            JarvisPointerOverlay.showTap(this, rect.exactCenterX(), rect.exactCenterY(), storedLabel.ifBlank { "#$elementId" }, boxF)
            delay(170L)

            // Try matching live node at rect for ACTION_CLICK first, fallback to physical gesture tap
            val liveNode = findClickableNodeNear(rect.centerX(), rect.centerY())
            val actionOk = liveNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
            if (actionOk) {
                return true to "'${storedLabel.ifBlank { "#$elementId" }}' पर क्लिक हुआ"
            }
            return tapAtPhysical(rect.exactCenterX(), rect.exactCenterY(), storedLabel.ifBlank { "#$elementId" })
        }
        if (labelHint.isNotBlank()) {
            return tapByTextSmart(labelHint)
        }
        return false to "एलिमेंट [$elementId] अब स्क्रीन पर नहीं है"
    }

    suspend fun tapAtSmart(x: Float, y: Float, normalized: Boolean = false, label: String = ""): Pair<Boolean, String> {
        val pkg = currentAppPackage()
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, label)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val dm = resources.displayMetrics
        val px = toPx(x, dm.widthPixels, normalized)
        val py = toPx(y, dm.heightPixels, normalized)
        JarvisPointerOverlay.showTap(this, px, py, label.ifBlank { "Tap" })
        delay(170L)
        return tapAtPhysical(px, py, label)
    }

    private suspend fun tapAtPhysical(px: Float, py: Float, label: String): Pair<Boolean, String> {
        val path = Path().apply {
            moveTo(px, py)
            lineTo(px + 1f, py + 1f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 95L))
            .build()
        val ok = dispatchGestureAndAwait(gesture, timeoutMs = 1400L)
        val shown = if (label.isNotBlank()) "'$label'" else "(${px.roundToInt()}, ${py.roundToInt()})"
        return ok to if (ok) "$shown पर टैप हो गया" else "$shown पर टैप विफल"
    }

    suspend fun doubleTapAtSmart(x: Float, y: Float, normalized: Boolean = true, label: String = "Double Tap"): Pair<Boolean, String> {
        val pkg = currentAppPackage()
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, label)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val dm = resources.displayMetrics
        val px = toPx(x, dm.widthPixels, normalized)
        val py = toPx(y, dm.heightPixels, normalized)
        JarvisPointerOverlay.showTap(this, px, py, label, doubleTap = true)
        delay(150L)

        val p1 = Path().apply { moveTo(px, py); lineTo(px + 1f, py + 1f) }
        val p2 = Path().apply { moveTo(px, py); lineTo(px + 1f, py + 1f) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p1, 0L, 65L))
            .addStroke(GestureDescription.StrokeDescription(p2, 130L, 65L))
            .build()
        val ok = dispatchGestureAndAwait(gesture, timeoutMs = 1600L)
        return ok to if (ok) "'$label' डबल-टैप हो गया" else "डबल-टैप विफल"
    }

    suspend fun longPressAtSmart(
        x: Float,
        y: Float,
        normalized: Boolean = true,
        durationMs: Long = 650L,
        label: String = "Hold"
    ): Pair<Boolean, String> {
        val pkg = currentAppPackage()
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, label)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val dm = resources.displayMetrics
        val px = toPx(x, dm.widthPixels, normalized)
        val py = toPx(y, dm.heightPixels, normalized)
        val hold = durationMs.coerceIn(450L, 2000L)
        JarvisPointerOverlay.showLongPress(this, px, py, hold, label)
        delay(80L)

        val path = Path().apply { moveTo(px, py); lineTo(px + 1f, py + 1f) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, hold))
            .build()
        val ok = dispatchGestureAndAwait(gesture, timeoutMs = hold + 1200L)
        return ok to if (ok) "'$label' लॉन्ग-प्रेस हो गया" else "लॉन्ग-प्रेस विफल"
    }

    /**
     * Weighted Smart Click with Hindi/English social synonym matching & negative disambiguation
     * (e.g., "Like" NEVER clicks "Dislike", and "Subscribe" NEVER clicks "Unsubscribe"!).
     */
    suspend fun tapByTextSmart(targetText: String): Pair<Boolean, String> {
        val roots = activeRoots()
        if (roots.isEmpty()) return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = roots.first().packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, targetText)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val synonyms = expandSynonyms(targetText)
        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = Int.MIN_VALUE
        var bestRect = Rect()

        for (root in roots) {
            val candidate = findBestMatchingNode(root, targetText, synonyms)
            if (candidate != null && candidate.score > bestScore) {
                bestScore = candidate.score
                bestNode = candidate.node
                bestRect = candidate.rect
            }
        }

        val node = bestNode ?: return false to "'$targetText' स्क्रीन पर नहीं मिला"
        if (bestScore < 15) return false to "'$targetText' का सटीक बटन नहीं मिला"

        val (_, nodeReason) = JarvisSafetyGuard.canAutomateNode(pkg, node.isPassword, node.text?.toString())
        if (nodeReason != null) return false to nodeReason

        if (!bestRect.isEmpty) {
            JarvisPointerOverlay.showTap(this, bestRect.exactCenterX(), bestRect.exactCenterY(), targetText.take(22), RectF(bestRect))
            delay(170L)
        }

        var clickable: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickable != null && !clickable.isClickable && hops < 5) {
            clickable = clickable.parent
            hops++
        }
        val actionOk = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        if (actionOk) {
            return true to "'$targetText' पर टैप हो गया"
        }
        if (!bestRect.isEmpty) {
            return tapAtPhysical(bestRect.exactCenterX(), bestRect.exactCenterY(), targetText)
        }
        return false to "'$targetText' क्लिक योग्य नहीं है"
    }

    /**
     * Smart Type: focuses editable node -> tries ACTION_SET_TEXT -> falls back to Clipboard ACTION_PASTE
     * (fixes typing failures inside YouTube comments, Instagram, WhatsApp & Compose fields).
     */
    suspend fun typeTextSmart(text: String): Pair<Boolean, String> {
        val roots = activeRoots()
        if (roots.isEmpty()) return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = roots.first().packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, text)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        var focused: AccessibilityNodeInfo? = null
        for (root in roots) {
            focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
            if (focused != null) break
        }
        val target = focused ?: return false to "कोई टेक्स्ट बॉक्स खुला नहीं है"

        val (nodeAllowed, nodeReason) = JarvisSafetyGuard.canAutomateNode(pkg, target.isPassword, target.hintText?.toString())
        if (!nodeAllowed) return false to (nodeReason ?: "Blocked by safety guard")

        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            JarvisPointerOverlay.showTap(this, rect.exactCenterX(), rect.exactCenterY(), "Type", RectF(rect))
            if (!target.isFocused) {
                target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                tapAtPhysical(rect.exactCenterX(), rect.exactCenterY(), "Focus")
                delay(180L)
            }
        }

        // Strategy 1: direct ACTION_SET_TEXT
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true to "टेक्स्ट लिख दिया गया"
        }

        // Strategy 2: Clipboard paste fallback (works on stubborn apps like YouTube / Instagram / Chrome)
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("jarvis_input", text))
        delay(80L)
        val pasted = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        return pasted to if (pasted) "टेक्स्ट पेस्ट करके लिख दिया गया" else "टेक्स्ट टाइप नहीं हो सका"
    }

    fun pressEnterOnFocused(): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return false to "Enter एक्शन के लिए Android 11+ ज़रूरी है"
        }
        val roots = activeRoots()
        if (roots.isEmpty()) return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = roots.first().packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, "enter")
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        var focused: AccessibilityNodeInfo? = null
        for (root in roots) {
            focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
            if (focused != null) break
        }
        val target = focused ?: return false to "कोई टेक्स्ट बॉक्स फ़ोकस में नहीं है"
        if (target.isPassword) return false to "सुरक्षा लॉक: पासवर्ड फ़ील्ड पर Enter ब्लॉक है।"

        val ok = target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        return ok to if (ok) "Enter दबाया गया" else "Enter एक्शन समर्थित नहीं है"
    }

    fun readVisibleScreenText(maxChars: Int = 500): String {
        val roots = activeRoots()
        if (roots.isEmpty()) return ""
        val pkg = roots.first().packageName?.toString() ?: currentForegroundPackage
        if (JarvisSafetyGuard.isProtectedPackage(pkg)) {
            return "[Protected Banking/Payment Screen]"
        }
        val sb = StringBuilder()
        roots.forEach { collectVisibleStrings(it, sb, maxChars) }
        return sb.toString().trim()
    }

    suspend fun captureScreenJpegBase64(maxWidthPx: Int = 540, jpegQuality: Int = 68): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val pkg = currentAppPackage()
        if (!JarvisSafetyGuard.canCaptureScreenshot(pkg)) return null

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(3000L) {
                suspendCancellableCoroutine<String?> { cont ->
                    runCatching {
                        takeScreenshot(
                            Display.DEFAULT_DISPLAY,
                            screenshotExecutor,
                            object : TakeScreenshotCallback {
                                override fun onSuccess(screenshot: ScreenshotResult) {
                                    val encoded = runCatching {
                                        val hb = screenshot.hardwareBuffer
                                        val cs = screenshot.colorSpace
                                        val hwBmp = Bitmap.wrapHardwareBuffer(hb, cs)
                                        val softBmp = hwBmp?.copy(Bitmap.Config.ARGB_8888, false)
                                        hwBmp?.recycle()
                                        hb.close()
                                        if (softBmp == null) return@runCatching null

                                        val scaled = if (softBmp.width > maxWidthPx) {
                                            val targetH = ((softBmp.height.toFloat() / softBmp.width) * maxWidthPx).roundToInt().coerceAtLeast(1)
                                            Bitmap.createScaledBitmap(softBmp, maxWidthPx, targetH, true).also {
                                                if (it !== softBmp) softBmp.recycle()
                                            }
                                        } else softBmp

                                        val out = ByteArrayOutputStream()
                                        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
                                        scaled.recycle()
                                        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                                    }.getOrNull()
                                    if (cont.isActive) cont.resume(encoded)
                                }

                                override fun onFailure(errorCode: Int) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    private fun toPx(value: Float, screenDim: Int, normalized: Boolean): Float {
        val raw = if (normalized) (value.coerceIn(0f, 1000f) / 1000f) * screenDim else value
        return raw.coerceIn(2f, screenDim - 2f)
    }

    private fun findLargestScrollableNode(preferHorizontal: Boolean): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        fun walk(node: AccessibilityNodeInfo) {
            if (!node.isVisibleToUser) return
            if (node.isScrollable) {
                val r = Rect()
                node.getBoundsInScreen(r)
                val area = r.width().toLong() * r.height().toLong()
                val orientBonus = if (preferHorizontal && r.width() > r.height()) 1.5 else if (!preferHorizontal && r.height() >= r.width()) 1.5 else 1.0
                val weighted = (area * orientBonus).toLong()
                if (weighted > bestArea) {
                    bestArea = weighted
                    best = node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { walk(it) }
            }
        }
        activeRoots().forEach { walk(it) }
        return best
    }

    private fun findClickableNodeNear(px: Int, py: Int): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = Long.MAX_VALUE
        fun walk(node: AccessibilityNodeInfo) {
            if (!node.isVisibleToUser) return
            val r = Rect()
            node.getBoundsInScreen(r)
            if (r.contains(px, py) && node.isClickable) {
                val area = r.width().toLong() * r.height().toLong()
                if (area in 1 until bestArea) {
                    bestArea = area
                    best = node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { walk(it) }
            }
        }
        activeRoots().forEach { walk(it) }
        return best
    }

    private data class ScoredNode(val node: AccessibilityNodeInfo, val rect: Rect, val score: Int)

    private fun expandSynonyms(target: String): List<String> {
        val low = target.trim().lowercase(Locale.US)
        return when (low) {
            "like", "लाइक" -> listOf("like this video", "like", "thumbs up", "love", "heart", "लाइक")
            "dislike", "डिसलाइक" -> listOf("dislike this video", "dislike", "डिसलाइक")
            "comment", "comments", "कमेंट" -> listOf("comments", "show comments", "add a comment", "comment", "reply", "कमेंट")
            "subscribe", "सब्सक्राइब" -> listOf("subscribe", "सब्सक्राइब")
            "share", "शेयर" -> listOf("share", "शेयर")
            "pause", "पॉज" -> listOf("pause video", "pause", "पॉज")
            "play", "प्ले" -> listOf("play video", "play", "resume", "प्ले")
            "search", "सर्च" -> listOf("search youtube", "search", "सर्च")
            else -> listOf(low)
        }
    }

    private fun findBestMatchingNode(
        root: AccessibilityNodeInfo,
        primaryTarget: String,
        synonyms: List<String>
    ): ScoredNode? {
        val primaryLow = primaryTarget.trim().lowercase(Locale.US)
        var best: ScoredNode? = null

        fun scoreText(candidate: String, syn: String): Int {
            if (candidate.isBlank()) return 0
            // Disambiguation: never let "like" click "dislike" or "subscribe" click "unsubscribe"
            if (primaryLow == "like" && candidate.contains("dislike")) return -250
            if (primaryLow == "subscribe" && candidate.contains("unsubscribe")) return -250
            if (primaryLow == "comment" && candidate.contains("comment count") && candidate.length > 50) return 15

            return when {
                candidate == syn -> 110
                candidate.startsWith("$syn ") -> 85
                Regex("\\b${Regex.escape(syn)}\\b").containsMatchIn(candidate) -> 70
                candidate.contains(syn) -> 45
                else -> 0
            }
        }

        fun walk(node: AccessibilityNodeInfo) {
            if (node.isVisibleToUser && !node.isPassword) {
                val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
                val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
                var maxScore = 0
                for (syn in synonyms) {
                    val s1 = scoreText(txt, syn)
                    val s2 = scoreText(desc, syn)
                    val s = maxOf(s1, s2)
                    if (s > maxScore) maxScore = s
                }
                if (maxScore > 0) {
                    val r = Rect()
                    node.getBoundsInScreen(r)
                    if (!r.isEmpty && r.width() >= 8 && r.height() >= 8) {
                        var total = maxScore
                        if (node.isClickable) total += 22
                        if (desc.isNotBlank()) total += 6
                        if (best == null || total > best!!.score) {
                            best = ScoredNode(node, Rect(r), total)
                        }
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { walk(it) }
            }
        }
        walk(root)
        return best
    }

    private fun collectInteractiveNodes(
        node: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        out: MutableList<ScreenNode>,
        maxNodes: Int
    ) {
        if (out.size >= maxNodes) return
        if (node.isVisibleToUser && !node.isPassword) {
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val rawId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
            val interesting = txt.isNotBlank() || desc.isNotBlank() || node.isClickable || node.isEditable || node.isScrollable

            if (interesting) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val inBounds = !rect.isEmpty && rect.centerX() in 0..screenW && rect.centerY() in 0..screenH &&
                    rect.width() >= 10 && rect.height() >= 10
                if (inBounds) {
                    val id = out.size
                    val cls = node.className?.toString()?.substringAfterLast(".") ?: "View"
                    val sn = ScreenNode(
                        id = id,
                        text = txt,
                        contentDesc = desc,
                        viewId = rawId,
                        className = cls,
                        cx = rect.centerX(),
                        cy = rect.centerY(),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        checked = node.isChecked,
                        focused = node.isFocused,
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom
                    )
                    out.add(sn)
                    lastNodeBounds[id] = Rect(rect)
                    lastNodeLabels[id] = sn.bestLabel()
                }
            }
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) return
            node.getChild(i)?.let { collectInteractiveNodes(it, screenW, screenH, out, maxNodes) }
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && node.isEditable && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstEditable(child)
            if (found != null) return found
        }
        return null
    }

    private fun collectVisibleStrings(node: AccessibilityNodeInfo, sb: StringBuilder, maxChars: Int) {
        if (sb.length >= maxChars) return
        if (node.isVisibleToUser && !node.isPassword) {
            val t = node.text?.toString()?.trim()
            if (!t.isNullOrBlank()) {
                if (sb.isNotEmpty()) sb.append(" • ")
                sb.append(t)
            }
        }
        for (i in 0 until node.childCount) {
            if (sb.length >= maxChars) return
            node.getChild(i)?.let { collectVisibleStrings(it, sb, maxChars) }
        }
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String = ""
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}

package com.imran.jarvis.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.ScreenNode
import com.imran.jarvis.core.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Real Android AccessibilityService powering Imran Jarvis v2.0 Screen Operator:
 * - Rich structured UI tree dump (`dumpInteractiveScreen`) with `[id]` and exact `(cx, cy)` bounds
 * - Safe Android 11+ `AccessibilityService.takeScreenshot()` live vision (NO MediaProjection popup needed!)
 * - Animated cyan pointer arrow (`JarvisPointerOverlay`) synced with every tap & swipe
 * - Tap by element `[id]`, tap by coordinates `(x, y)`, tap by text, type text, IME enter, 4-way scroll
 * - STRICTLY blocks auto-click, auto-type, and screenshot capture inside banking/UPI/wallet/password screens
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

    fun performScroll(direction: String): Pair<Boolean, String> {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val startX: Float
        val startY: Float
        val endX: Float
        val endY: Float
        val label: String

        when (direction.lowercase()) {
            "up" -> {
                startX = w * 0.5f; startY = h * 0.30f
                endX = w * 0.5f; endY = h * 0.78f
                label = "Scroll ↑"
            }
            "left" -> {
                startX = w * 0.22f; startY = h * 0.52f
                endX = w * 0.80f; endY = h * 0.52f
                label = "Swipe ←"
            }
            "right" -> {
                startX = w * 0.80f; startY = h * 0.52f
                endX = w * 0.22f; endY = h * 0.52f
                label = "Swipe →"
            }
            else -> {
                startX = w * 0.5f; startY = h * 0.78f
                endX = w * 0.5f; endY = h * 0.28f
                label = "Scroll ↓"
            }
        }

        JarvisPointerOverlay.showSwipe(this, startX, startY, endX, endY, label)
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        val ok = dispatchGesture(gesture, null, null)
        return ok to if (ok) "$label पूरा हुआ" else "स्क्रॉल विफल"
    }

    fun dumpInteractiveScreen(maxNodes: Int = 80): ScreenSnapshot {
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val root = rootInActiveWindow
            ?: return ScreenSnapshot(currentForegroundPackage, w, h, JarvisSafetyGuard.isProtectedPackage(currentForegroundPackage), emptyList())

        val pkg = root.packageName?.toString() ?: currentForegroundPackage
        if (JarvisSafetyGuard.isProtectedPackage(pkg)) {
            lastNodeBounds.clear()
            lastNodeLabels.clear()
            return ScreenSnapshot(pkg, w, h, isProtected = true, nodes = emptyList())
        }

        val nodes = mutableListOf<ScreenNode>()
        lastNodeBounds.clear()
        lastNodeLabels.clear()
        collectInteractiveNodes(root, w, h, nodes, maxNodes)
        nodes.forEach { n ->
            // Bounds already populated during collection via parallel map
            if (!lastNodeLabels.containsKey(n.id)) lastNodeLabels[n.id] = n.bestLabel()
        }
        return ScreenSnapshot(pkg, w, h, isProtected = false, nodes = nodes)
    }

    fun tapElement(elementId: Int, labelHint: String = ""): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = root.packageName?.toString() ?: currentForegroundPackage
        val storedLabel = lastNodeLabels[elementId] ?: labelHint
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, storedLabel)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val rect = lastNodeBounds[elementId]
        if (rect != null && !rect.isEmpty) {
            return tapAt(rect.exactCenterX(), rect.exactCenterY(), normalized = false, label = storedLabel.ifBlank { "#$elementId" })
        }
        if (labelHint.isNotBlank()) {
            return tapByText(labelHint)
        }
        return false to "एलिमेंट [$elementId] अब स्क्रीन पर नहीं है"
    }

    fun tapAt(x: Float, y: Float, normalized: Boolean = false, label: String = ""): Pair<Boolean, String> {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, label)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val dm = resources.displayMetrics
        val px = (if (normalized) (x.coerceIn(0f, 1000f) / 1000f) * dm.widthPixels else x)
            .coerceIn(2f, dm.widthPixels - 2f)
        val py = (if (normalized) (y.coerceIn(0f, 1000f) / 1000f) * dm.heightPixels else y)
            .coerceIn(2f, dm.heightPixels - 2f)

        JarvisPointerOverlay.showTap(this, px, py, label.ifBlank { "Tap" })

        val path = Path().apply {
            moveTo(px, py)
            lineTo(px + 0.5f, py + 0.5f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 65L))
            .build()
        val ok = dispatchGesture(gesture, null, null)
        val shown = if (label.isNotBlank()) "'$label'" else "(${px.roundToInt()}, ${py.roundToInt()})"
        return ok to if (ok) "$shown पर टैप हो गया" else "$shown पर टैप विफल"
    }

    fun tapByText(targetText: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = root.packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, targetText)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val matches = mutableListOf<AccessibilityNodeInfo>()
        collectTextMatches(root, targetText.trim().lowercase(), matches)
        val node = matches.firstOrNull() ?: return false to "'$targetText' स्क्रीन पर नहीं मिला"

        val (_, nodeReason) = JarvisSafetyGuard.canAutomateNode(pkg, node.isPassword, node.text?.toString())
        if (nodeReason != null) return false to nodeReason

        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            JarvisPointerOverlay.showTap(this, rect.exactCenterX(), rect.exactCenterY(), targetText.take(20))
        }

        var clickable: AccessibilityNodeInfo? = node
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        val ok = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ?: if (!rect.isEmpty) tapAt(rect.exactCenterX(), rect.exactCenterY(), false, targetText).first else false
        return ok to if (ok) "'$targetText' पर टैप हो गया" else "'$targetText' क्लिक योग्य नहीं है"
    }

    fun typeText(text: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = root.packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, text)
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)
            ?: return false to "कोई टेक्स्ट बॉक्स खुला नहीं है"

        val (nodeAllowed, nodeReason) = JarvisSafetyGuard.canAutomateNode(pkg, focused.isPassword, focused.hintText?.toString())
        if (!nodeAllowed) return false to (nodeReason ?: "Blocked by safety guard")

        val rect = Rect()
        focused.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            JarvisPointerOverlay.showTap(this, rect.exactCenterX(), rect.exactCenterY(), "Type")
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return ok to if (ok) "टेक्स्ट लिख दिया गया" else "टेक्स्ट टाइप नहीं हो सका"
    }

    fun pressEnterOnFocused(): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return false to "Enter एक्शन के लिए Android 11+ ज़रूरी है"
        }
        val root = rootInActiveWindow ?: return false to "स्क्रीन उपलब्ध नहीं है"
        val pkg = root.packageName?.toString() ?: currentForegroundPackage
        val (allowed, reason) = JarvisSafetyGuard.canAutomateNode(pkg, false, "enter")
        if (!allowed) return false to (reason ?: "Blocked by safety guard")

        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)
            ?: return false to "कोई टेक्स्ट बॉक्स फ़ोकस में नहीं है"
        if (focused.isPassword) return false to "सुरक्षा लॉक: पासवर्ड फ़ील्ड पर Enter ब्लॉक है।"

        val ok = focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        return ok to if (ok) "Enter दबाया गया" else "Enter एक्शन समर्थित नहीं है"
    }

    fun readVisibleScreenText(maxChars: Int = 500): String {
        val root = rootInActiveWindow ?: return ""
        val pkg = root.packageName?.toString() ?: currentForegroundPackage
        if (JarvisSafetyGuard.isProtectedPackage(pkg)) {
            return "[Protected Banking/Payment Screen]"
        }
        val sb = StringBuilder()
        collectVisibleStrings(root, sb, maxChars)
        return sb.toString().trim()
    }

    /**
     * Captures a compact JPEG base64 screenshot using Android 11+ AccessibilityService.takeScreenshot().
     * Requires NO extra MediaProjection popup. Strictly returns null on protected banking/UPI apps.
     */
    suspend fun captureScreenJpegBase64(maxWidthPx: Int = 540, jpegQuality: Int = 68): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val pkg = rootInActiveWindow?.packageName?.toString() ?: currentForegroundPackage
        if (!JarvisSafetyGuard.canCaptureScreenshot(pkg)) return null

        return withContext(Dispatchers.IO) {
            withTimeoutOrNull(2800L) {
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
                    rect.width() >= 12 && rect.height() >= 12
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
                        focused = node.isFocused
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

    private fun collectTextMatches(
        node: AccessibilityNodeInfo,
        needleLow: String,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        val txt = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (txt.contains(needleLow) || desc.contains(needleLow)) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectTextMatches(it, needleLow, out) }
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstEditable(child)
            if (found != null) return found
        }
        return null
    }

    private fun collectVisibleStrings(node: AccessibilityNodeInfo, sb: StringBuilder, maxChars: Int) {
        if (sb.length >= maxChars) return
        if (!node.isPassword) {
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

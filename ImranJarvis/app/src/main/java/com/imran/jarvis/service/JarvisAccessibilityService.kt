package com.imran.jarvis.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisSafetyGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android AccessibilityService powering Jarvis Screen Operator:
 * - Global actions (Home, Back, Recents, Notifications, Quick Settings, Screenshot, Lock)
 * - Gesture scrolling (Up / Down)
 * - Reading visible screen text
 * - Safe tap-by-text & type-into-field (STRICTLY blocked inside banking/UPI/password screens)
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { pkg ->
            if (pkg.isNotBlank()) currentForegroundPackage = pkg
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        _isConnected.value = false
        super.onDestroy()
    }

    fun performNav(nav: GlobalNavAction): Pair<Boolean, String> {
        val actionId = when (nav) {
            GlobalNavAction.HOME -> GLOBAL_ACTION_HOME
            GlobalNavAction.BACK -> GLOBAL_ACTION_BACK
            GlobalNavAction.RECENTS -> GLOBAL_ACTION_RECENTS
            GlobalNavAction.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
            GlobalNavAction.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
            GlobalNavAction.SCREENSHOT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else return false to "Android 9+ ज़रूरी है"
            GlobalNavAction.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_LOCK_SCREEN else return false to "Android 9+ ज़रूरी है"
        }
        val ok = performGlobalAction(actionId)
        return ok to if (ok) "पूरा हुआ" else "सिस्टम ने अनुमति नहीं दी"
    }

    fun performScroll(direction: String): Pair<Boolean, String> {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY: Float
        val endY: Float
        if (direction.equals("up", ignoreCase = true)) {
            startY = dm.heightPixels * 0.30f
            endY = dm.heightPixels * 0.78f
        } else {
            startY = dm.heightPixels * 0.78f
            endY = dm.heightPixels * 0.28f
        }
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        val ok = dispatchGesture(gesture, null, null)
        return ok to if (ok) "स्क्रॉल पूरा हुआ" else "स्क्रॉल विफल"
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

        var clickable: AccessibilityNodeInfo? = node
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        val ok = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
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

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return ok to if (ok) "टेक्स्ट लिख दिया गया" else "टेक्स्ट टाइप नहीं हो सका"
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

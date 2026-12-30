package com.imran.jarvis.service

import android.content.Context
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisDeviceController
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.SettingTarget
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Shared real-time Android "Hand" tool executor used by BOTH:
 * 1. On-phone Gemini Live (`gemini-live-1`) sessions (`GeminiLiveSessionManager`)
 * 2. Online remote WebSocket bridge sessions (`RemoteHandLinkManager`)
 *
 * Every action enforces `JarvisSafetyGuard`, optional Post/Send/Delete confirmation,
 * awaited gestures, 120Hz pointer arrow feedback, and screen-change verification.
 */
object GeminiHandToolExecutor {

    data class HandToolResult(
        val ok: Boolean,
        val detail: String,
        val screenChanged: Boolean,
        val packageName: String,
        val screenTree: String,
        val isProtected: Boolean,
        val freshScreenshotBase64: String? = null
    ) {
        fun toJsonObject(): JSONObject = JSONObject().apply {
            put("ok", ok)
            put("detail", detail)
            put("screen_changed", screenChanged)
            put("app", packageName)
            put("protected", isProtected)
            if (isProtected) {
                put("screen_tree", "[PROTECTED_BANKING_OR_PAYMENT_SCREEN: DO NOT INTERACT]")
            } else if (screenTree.isNotBlank()) {
                put("screen_tree", screenTree.take(4200))
            }
        }
    }

    suspend fun executeTool(
        context: Context,
        toolName: String,
        args: JSONObject,
        sourceTag: String,
        includeScreenshot: Boolean
    ): HandToolResult {
        val ctx = context.applicationContext
        val prefs = JarvisPrefs(ctx)
        val controller = JarvisDeviceController(ctx)
        val svc = JarvisAccessibilityService.instance

        val beforeSnap = svc?.dumpInteractiveScreen()
        val beforeSig = beforeSnap?.signature().orEmpty()
        val beforePkg = beforeSnap?.packageName ?: JarvisAccessibilityService.currentForegroundPackage

        if (toolName == "get_screen") {
            val isProt = beforeSnap?.isProtected == true || JarvisSafetyGuard.isProtectedPackage(beforePkg)
            val shot = if (includeScreenshot && prefs.isVisionEnabled() && svc != null && !isProt) {
                captureCleanScreenshot(svc)
            } else null
            return HandToolResult(
                ok = svc != null,
                detail = if (svc == null) "Accessibility सर्विस बंद है। पहले 'ऑटोमेशन' टैब में इसे चालू करें।" else if (isProt) "सुरक्षा लॉक: प्रोटेक्टेड बैंकिंग/पेमेंट स्क्रीन।" else "स्क्रीन पढ़ ली गई।",
                screenChanged = false,
                packageName = beforePkg,
                screenTree = beforeSnap?.toCompactPrompt().orEmpty(),
                isProtected = isProt,
                freshScreenshotBase64 = shot
            )
        }

        val mapped = mapToolToAction(toolName, args)
        if (mapped == null) {
            return HandToolResult(
                ok = false,
                detail = "अनजान टूल: $toolName",
                screenChanged = false,
                packageName = beforePkg,
                screenTree = beforeSnap?.toCompactPrompt().orEmpty(),
                isProtected = beforeSnap?.isProtected == true
            )
        }

        val (primaryAction, alsoPressEnter, riskyLabel) = mapped

        // Safety lock: banking/UPI/wallet screens block automation immediately
        if (beforeSnap?.isProtected == true && isScreenAction(primaryAction)) {
            val blockedMsg = "सुरक्षा लॉक: बैंकिंग / UPI / वॉलेट ऐप में ऑटो-एक्शन बंद है।"
            JarvisAgentExecutor.logExternalAction("$sourceTag:$toolName", false, blockedMsg)
            return HandToolResult(
                ok = false,
                detail = blockedMsg,
                screenChanged = false,
                packageName = beforePkg,
                screenTree = "",
                isProtected = true
            )
        }

        // Confirmation gate for public Post / Send / Delete actions
        if (prefs.isConfirmBeforePost() && riskyLabel != null && JarvisSafetyGuard.isPublicPostOrSubmitLabel(riskyLabel)) {
            val approved = JarvisAgentExecutor.awaitExternalConfirmation(
                prompt = "[$sourceTag] क्या मैं '$riskyLabel' पूरा कर दूँ?",
                summary = "$toolName ($riskyLabel)"
            )
            if (!approved) {
                val cancelled = "यूज़र ने '$riskyLabel' रद्द कर दिया।"
                JarvisAgentExecutor.logExternalAction("$sourceTag:$toolName", false, cancelled)
                return HandToolResult(
                    ok = false,
                    detail = cancelled,
                    screenChanged = false,
                    packageName = beforePkg,
                    screenTree = beforeSnap?.toCompactPrompt().orEmpty(),
                    isProtected = false
                )
            }
        }

        val report = controller.executeAsync(primaryAction)
        var ok = report.success
        var detail = report.detail

        if (ok && alsoPressEnter) {
            delay(180L)
            val enterRep = controller.executeAsync(JarvisAction.PressEnter)
            detail = "$detail • Enter: ${enterRep.detail}"
            if (!enterRep.success) ok = false
        }

        JarvisAgentExecutor.logExternalAction("$sourceTag:$toolName", ok, detail)

        // Allow UI transition before verifying and snapping updated screen
        val mutating = isScreenAction(primaryAction) || primaryAction is JarvisAction.OpenApp
        if (mutating) {
            delay(320L)
        }
        val afterSnap = svc?.dumpInteractiveScreen()
        val afterPkg = afterSnap?.packageName ?: JarvisAccessibilityService.currentForegroundPackage
        val afterProtected = afterSnap?.isProtected == true || JarvisSafetyGuard.isProtectedPackage(afterPkg)
        val changed = mutating && afterSnap?.signature().orEmpty() != beforeSig

        val freshShot = if (includeScreenshot && prefs.isVisionEnabled() && svc != null && !afterProtected && mutating) {
            captureCleanScreenshot(svc)
        } else null

        return HandToolResult(
            ok = ok,
            detail = detail,
            screenChanged = changed,
            packageName = afterPkg,
            screenTree = afterSnap?.toCompactPrompt().orEmpty(),
            isProtected = afterProtected,
            freshScreenshotBase64 = freshShot
        )
    }

    private suspend fun captureCleanScreenshot(svc: JarvisAccessibilityService): String? {
        JarvisAgentExecutor.setOverlayHiddenForScreenshot(true)
        JarvisPointerOverlay.setTemporarilyHidden(true)
        delay(120L)
        return try {
            svc.captureScreenJpegBase64(maxWidthPx = 480, jpegQuality = 62)
        } finally {
            JarvisAgentExecutor.setOverlayHiddenForScreenshot(false)
            JarvisPointerOverlay.setTemporarilyHidden(false)
        }
    }

    private data class MappedTool(
        val action: JarvisAction,
        val pressEnterAfter: Boolean = false,
        val riskyLabel: String? = null
    )

    private fun mapToolToAction(name: String, args: JSONObject): MappedTool? {
        return when (name.lowercase()) {
            "tap_element" -> {
                if (!args.has("id")) return null
                val lbl = args.optString("label")
                MappedTool(JarvisAction.TapElement(args.optInt("id"), lbl), riskyLabel = lbl)
            }
            "tap_at" -> {
                val lbl = args.optString("label")
                MappedTool(
                    JarvisAction.TapAt(
                        x = args.optDouble("x", 500.0).toFloat(),
                        y = args.optDouble("y", 500.0).toFloat(),
                        normalized = args.optBoolean("normalized", true),
                        label = lbl
                    ),
                    riskyLabel = lbl
                )
            }
            "double_tap" -> {
                val lbl = args.optString("label", "Double Tap")
                MappedTool(
                    JarvisAction.DoubleTapAt(
                        x = args.optDouble("x", 500.0).toFloat(),
                        y = args.optDouble("y", 500.0).toFloat(),
                        normalized = args.optBoolean("normalized", true),
                        label = lbl
                    )
                )
            }
            "long_press" -> {
                val lbl = args.optString("label", "Hold")
                MappedTool(
                    JarvisAction.LongPressAt(
                        x = args.optDouble("x", 500.0).toFloat(),
                        y = args.optDouble("y", 500.0).toFloat(),
                        normalized = args.optBoolean("normalized", true),
                        durationMs = args.optLong("ms", 650L).coerceIn(450L, 2000L),
                        label = lbl
                    )
                )
            }
            "tap_text" -> {
                val target = args.optString("text").ifBlank { args.optString("value") }
                if (target.isBlank()) return null
                MappedTool(JarvisAction.TapText(target), riskyLabel = target)
            }
            "scroll" -> {
                MappedTool(JarvisAction.Scroll(args.optString("direction", "down")))
            }
            "swipe" -> {
                MappedTool(
                    JarvisAction.SwipeCoords(
                        x1 = args.optDouble("x1", 500.0).toFloat(),
                        y1 = args.optDouble("y1", 780.0).toFloat(),
                        x2 = args.optDouble("x2", 500.0).toFloat(),
                        y2 = args.optDouble("y2", 220.0).toFloat(),
                        normalized = args.optBoolean("normalized", true),
                        label = args.optString("label", "Swipe")
                    )
                )
            }
            "type_text" -> {
                val txt = args.optString("text").ifBlank { args.optString("value") }
                if (txt.isBlank()) return null
                MappedTool(
                    JarvisAction.TypeText(txt),
                    pressEnterAfter = args.optBoolean("press_enter", false)
                )
            }
            "press_enter" -> MappedTool(JarvisAction.PressEnter)
            "open_app" -> {
                val app = args.optString("app_name").ifBlank { args.optString("value") }
                if (app.isBlank()) return null
                MappedTool(JarvisAction.OpenApp(app))
            }
            "navigate" -> {
                val raw = args.optString("action").ifBlank { args.optString("nav") }.uppercase()
                val nav = runCatching { GlobalNavAction.valueOf(raw) }.getOrNull() ?: return null
                MappedTool(JarvisAction.GlobalNav(nav))
            }
            "device_control" -> mapDeviceControl(args)
            else -> null
        }
    }

    private fun mapDeviceControl(args: JSONObject): MappedTool? {
        val kind = args.optString("kind").lowercase()
        val value = args.optString("value").trim()
        return when (kind) {
            "torch" -> {
                val on = value.equals("on", true) || value.equals("true", true) || value.equals("1", true) || value.contains("चालू")
                MappedTool(JarvisAction.SetTorch(on))
            }
            "volume" -> {
                val pct = value.replace("%", "").toIntOrNull()
                if (pct != null) MappedTool(JarvisAction.VolumeAdjust("set", pct.coerceIn(0, 100)))
                else MappedTool(JarvisAction.VolumeAdjust(value.ifBlank { "up" }))
            }
            "brightness" -> {
                val pct = value.replace("%", "").toIntOrNull()
                if (pct != null) MappedTool(JarvisAction.BrightnessAdjust("set", pct.coerceIn(0, 100)))
                else MappedTool(JarvisAction.BrightnessAdjust(value.ifBlank { "up" }))
            }
            "youtube_search" -> if (value.isBlank()) null else MappedTool(JarvisAction.YouTubeSearch(value))
            "web_search" -> if (value.isBlank()) null else MappedTool(JarvisAction.WebSearch(value))
            "setting" -> {
                val t = runCatching { SettingTarget.valueOf(value.uppercase()) }.getOrDefault(SettingTarget.MAIN)
                MappedTool(JarvisAction.OpenSetting(t))
            }
            "alarm" -> {
                val parts = value.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                MappedTool(JarvisAction.SetAlarm(h, m))
            }
            "timer" -> {
                val secs = value.toIntOrNull()?.coerceAtLeast(1) ?: 60
                MappedTool(JarvisAction.SetTimer(secs))
            }
            "status" -> MappedTool(JarvisAction.DeviceStatus)
            "time_date" -> MappedTool(JarvisAction.TimeAndDate)
            else -> null
        }
    }

    private fun isScreenAction(action: JarvisAction): Boolean = when (action) {
        is JarvisAction.TapElement,
        is JarvisAction.TapAt,
        is JarvisAction.DoubleTapAt,
        is JarvisAction.LongPressAt,
        is JarvisAction.TapText,
        is JarvisAction.Scroll,
        is JarvisAction.SwipeCoords,
        is JarvisAction.TypeText,
        JarvisAction.PressEnter -> true
        else -> false
    }
}

package com.imran.jarvis.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import com.imran.jarvis.service.JarvisAccessibilityService
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Executes real Android device, hardware, app, clock, search, and Accessibility actions.
 */
class JarvisDeviceController(private val context: Context) {

    data class ExecutionReport(
        val success: Boolean,
        val detail: String,
        val speakOverride: String? = null
    )

    private var torchEnabledState = false

    suspend fun executeAsync(action: JarvisAction): ExecutionReport {
        return try {
            when (action) {
                is JarvisAction.OpenApp -> openApp(action.appQuery)
                is JarvisAction.SetTorch -> setTorch(action.enabled)
                is JarvisAction.VolumeAdjust -> adjustVolume(action.direction, action.percent)
                is JarvisAction.BrightnessAdjust -> adjustBrightness(action.direction, action.percent)
                is JarvisAction.OpenSetting -> openSetting(action.target)
                is JarvisAction.DialNumber -> dialNumber(action.number)
                is JarvisAction.SmsDraft -> openSmsDraft(action.number, action.message)
                is JarvisAction.WhatsAppDraft -> openWhatsAppDraft(action.number, action.message)
                is JarvisAction.WebSearch -> webSearch(action.query)
                is JarvisAction.YouTubeSearch -> youtubeSearch(action.query)
                is JarvisAction.SetAlarm -> setAlarm(action.hour, action.minute, action.label)
                is JarvisAction.SetTimer -> setTimer(action.seconds, action.label)
                JarvisAction.DeviceStatus -> readDeviceStatus()
                JarvisAction.TimeAndDate -> readTimeDate()
                is JarvisAction.GlobalNav -> execAccessibility { it.performNav(action.nav) }
                is JarvisAction.Scroll -> execAccessibilitySuspend { it.performScrollSmart(action.direction) }
                is JarvisAction.SwipeCoords -> execAccessibilitySuspend {
                    it.swipeCoords(action.x1, action.y1, action.x2, action.y2, action.normalized, action.label.ifBlank { "Swipe" })
                }
                is JarvisAction.TapText -> execAccessibilitySuspend { it.tapByTextSmart(action.targetText) }
                is JarvisAction.TapElement -> execAccessibilitySuspend { it.tapElementSmart(action.elementId, action.label) }
                is JarvisAction.TapAt -> execAccessibilitySuspend { it.tapAtSmart(action.x, action.y, action.normalized, action.label) }
                is JarvisAction.DoubleTapAt -> execAccessibilitySuspend {
                    it.doubleTapAtSmart(action.x, action.y, action.normalized, action.label.ifBlank { "Double Tap" })
                }
                is JarvisAction.LongPressAt -> execAccessibilitySuspend {
                    it.longPressAtSmart(action.x, action.y, action.normalized, action.durationMs, action.label.ifBlank { "Hold" })
                }
                is JarvisAction.TypeText -> execAccessibilitySuspend { it.typeTextSmart(action.text) }
                JarvisAction.PressEnter -> execAccessibility { it.pressEnterOnFocused() }
                is JarvisAction.WaitMs -> ExecutionReport(true, "${action.durationMs}ms इंतज़ार किया")
                JarvisAction.ReadScreen -> readScreenAloud()
                is JarvisAction.SpeakOnly -> ExecutionReport(true, action.reply, action.reply)
                is JarvisAction.Done -> ExecutionReport(true, action.reply, action.reply)
            }
        } catch (e: Exception) {
            ExecutionReport(false, e.message ?: "Action failed")
        }
    }

    private fun openApp(query: String): ExecutionReport {
        val pm = context.packageManager
        val q = query.trim().lowercase(Locale.US)
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launchIntent, 0)

        // Friendly aliases for popular apps
        val alias = when {
            q.contains("bgmi") || q.contains("battleground") -> listOf("bgmi", "battlegrounds", "pubgmobile.imobile")
            q.contains("pubg") -> listOf("pubg", "ig")
            q.contains("youtube") || q.contains("यूट्यूब") -> listOf("youtube")
            q.contains("whatsapp") || q.contains("व्हाट्सएप") -> listOf("whatsapp")
            q.contains("camera") || q.contains("कैमरा") -> listOf("camera")
            q.contains("chrome") || q.contains("क्रोम") -> listOf("chrome")
            q.contains("insta") || q.contains("इंस्टा") -> listOf("instagram")
            q.contains("settings") || q.contains("सेटिंग") -> listOf("settings")
            q.contains("play store") || q.contains("प्ले स्टोर") -> listOf("play store", "vending")
            else -> listOf(q)
        }

        val matched = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase(Locale.US)
            val pkg = info.activityInfo.packageName.lowercase(Locale.US)
            alias.any { a -> label == a || label.contains(a) || pkg.contains(a) }
        } ?: return ExecutionReport(false, "'$query' ऐप फ़ोन में नहीं मिला।")

        val pkg = matched.activityInfo.packageName
        val label = matched.loadLabel(pm).toString()
        val intent = pm.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ExecutionReport(false, "$label लॉन्च नहीं हो सका।")
        context.startActivity(intent)
        return ExecutionReport(true, "$label खोला गया।")
    }

    private fun setTorch(enabled: Boolean): ExecutionReport {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return ExecutionReport(false, "इस फ़ोन में टॉर्च उपलब्ध नहीं है।")
        cm.setTorchMode(camId, enabled)
        torchEnabledState = enabled
        return ExecutionReport(true, if (enabled) "टॉर्च चालू।" else "टॉर्च बंद।")
    }

    fun isTorchOn(): Boolean = torchEnabledState

    private fun adjustVolume(direction: String, percent: Int?): ExecutionReport {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val curr = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = when (direction.lowercase()) {
            "mute" -> 0
            "max" -> max
            "set" -> if (percent != null) ((percent / 100f) * max).roundToInt() else curr
            "down" -> (curr - max / 5).coerceAtLeast(0)
            else -> (curr + max / 5).coerceAtMost(max)
        }.coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
        val pct = if (max > 0) (next * 100 / max) else 0
        return ExecutionReport(true, "वॉल्यूम $pct% सेट किया गया।")
    }

    private fun adjustBrightness(direction: String, percent: Int?): ExecutionReport {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return ExecutionReport(false, "ब्राइटनेस बदलने के लिए 'Modify system settings' अनुमति चालू करें।")
        }
        val curr = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
        val next = when (direction.lowercase()) {
            "set" -> if (percent != null) ((percent / 100f) * 255).roundToInt() else curr
            "down" -> (curr - 50).coerceAtLeast(15)
            else -> (curr + 50).coerceAtMost(255)
        }.coerceIn(10, 255)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
        return ExecutionReport(true, "ब्राइटनेस ${(next * 100 / 255)}% सेट हुई।")
    }

    private fun openSetting(target: SettingTarget): ExecutionReport {
        val action = when (target) {
            SettingTarget.WIFI -> Settings.ACTION_WIFI_SETTINGS
            SettingTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingTarget.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingTarget.SOUND -> Settings.ACTION_SOUND_SETTINGS
            SettingTarget.BATTERY -> Intent.ACTION_POWER_USAGE_SUMMARY
            SettingTarget.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            SettingTarget.OVERLAY -> Settings.ACTION_MANAGE_OVERLAY_PERMISSION
            SettingTarget.HOTSPOT -> Settings.ACTION_WIRELESS_SETTINGS
            SettingTarget.MAIN -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            if (target == SettingTarget.OVERLAY) data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ExecutionReport(true, "${target.name} सेटिंग खोली गई।")
    }

    private fun dialNumber(number: String): ExecutionReport {
        val clean = number.replace(Regex("[^0-9+]"), "")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ExecutionReport(true, "$clean के लिए डायलर खोला गया (कॉल बटन दबाएँ)।")
    }

    private fun openSmsDraft(number: String, message: String): ExecutionReport {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ExecutionReport(true, "SMS ड्राफ़्ट खोला गया।")
    }

    private fun openWhatsAppDraft(number: String, message: String): ExecutionReport {
        val clean = number.replace(Regex("[^0-9]"), "")
        val full = if (clean.length == 10) "91$clean" else clean
        val url = "https://wa.me/$full?text=${URLEncoder.encode(message, "UTF-8")}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ExecutionReport(true, "WhatsApp चैट ड्राफ़्ट खोला गया।")
    }

    private fun webSearch(query: String): ExecutionReport {
        val url = "https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ExecutionReport(true, "Google सर्च खोला गया।")
    }

    private fun youtubeSearch(query: String): ExecutionReport {
        val url = "https://www.youtube.com/results?search_query=${URLEncoder.encode(query, "UTF-8")}"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ExecutionReport(true, "YouTube सर्च खोला गया।")
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ExecutionReport {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ExecutionReport(true, String.format(Locale.US, "%02d:%02d का अलार्म तैयार।", hour, minute))
    }

    private fun setTimer(seconds: Int, label: String): ExecutionReport {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ExecutionReport(true, "${seconds}s टाइमर तैयार।")
    }

    private fun readDeviceStatus(): ExecutionReport {
        val batt = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batt?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batt?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val tempC = (batt?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)

        val msg = String.format(
            Locale.US,
            "बैटरी %d%% है, तापमान %.1f°C है, और खाली RAM %.1f GB (कुल %.1f GB) है।",
            pct, tempC, availGb, totalGb
        )
        return ExecutionReport(true, msg, msg)
    }

    private fun readTimeDate(): ExecutionReport {
        val now = Date()
        val timeStr = SimpleDateFormat("hh:mm a", Locale("en", "IN")).format(now)
        val dateStr = SimpleDateFormat("dd MMMM yyyy", Locale("en", "IN")).format(now)
        val msg = "अभी समय $timeStr है और तारीख $dateStr है।"
        return ExecutionReport(true, msg, msg)
    }

    private fun execAccessibility(block: (JarvisAccessibilityService) -> Pair<Boolean, String>): ExecutionReport {
        val svc = JarvisAccessibilityService.instance
            ?: return ExecutionReport(
                false,
                "पहले 'ऑटोमेशन' टैब में Imran Jarvis Screen Operator (Accessibility) चालू करें।",
                "कृपया पहले एक्सेसिबिलिटी सर्विस चालू करें।"
            )
        val (ok, detail) = block(svc)
        return ExecutionReport(ok, detail)
    }

    private suspend fun execAccessibilitySuspend(block: suspend (JarvisAccessibilityService) -> Pair<Boolean, String>): ExecutionReport {
        val svc = JarvisAccessibilityService.instance
            ?: return ExecutionReport(
                false,
                "पहले 'ऑटोमेशन' टैब में Imran Jarvis Screen Operator (Accessibility) चालू करें।",
                "कृपया पहले एक्सेसिबिलिटी सर्विस चालू करें।"
            )
        val (ok, detail) = block(svc)
        return ExecutionReport(ok, detail)
    }

    private fun readScreenAloud(): ExecutionReport {
        val svc = JarvisAccessibilityService.instance
            ?: return ExecutionReport(false, "कृपया पहले Accessibility सर्विस चालू करें।")
        val text = svc.readVisibleScreenText(350)
        val msg = if (text.isBlank()) "स्क्रीन पर पढ़ने लायक टेक्स्ट नहीं मिला।" else "स्क्रीन पर दिख रहा है: $text"
        return ExecutionReport(true, msg, msg)
    }
}

package com.imran.jarvis.core

enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING }

enum class GlobalNavAction { HOME, BACK, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, LOCK_SCREEN }

enum class SettingTarget { WIFI, BLUETOOTH, DISPLAY, SOUND, BATTERY, ACCESSIBILITY, OVERLAY, HOTSPOT, MAIN }

enum class GeminiModel(
    val modelId: String,
    val shortBadge: String,
    val displayName: String,
    val subtitle: String,
    val thinkingLevel: String
) {
    HELIUM(
        modelId = "gemini-helium",
        shortBadge = "HELIUM",
        displayName = "Gemini Helium",
        subtitle = "डिफ़ॉल्ट • तेज़, स्मार्ट और एजेंटिक कंट्रोल",
        thinkingLevel = "low"
    ),
    NEON(
        modelId = "gemini-4-neon",
        shortBadge = "NEON",
        displayName = "Gemini 4 Neon",
        subtitle = "फ़्रंटियर इंटेलिजेंस • जटिल मल्टी-स्टेप टास्क",
        thinkingLevel = "low"
    ),
    FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        shortBadge = "LITE",
        displayName = "Gemini 3.5 Flash-Lite",
        subtitle = "सबसे तेज़ • कम टोकन / हल्के कमांड",
        thinkingLevel = "minimal"
    ),
    CARBON(
        modelId = "gemini-4-carbon",
        shortBadge = "CARBON",
        displayName = "Gemini 4 Carbon",
        subtitle = "सबसे शक्तिशाली रीजनिंग • कठिन स्क्रीन टास्क",
        thinkingLevel = "low"
    );

    companion object {
        fun fromModelId(id: String?): GeminiModel {
            return entries.firstOrNull { it.modelId.equals(id?.trim(), ignoreCase = true) } ?: HELIUM
        }
    }
}

enum class LiveVoice(val voiceName: String, val label: String) {
    FOLA("Fola", "Fola (Default)"),
    PUCK("Puck", "Puck (Energetic)"),
    CHARON("Charon", "Charon (Calm)"),
    KORE("Kore", "Kore (Clear)");

    companion object {
        fun fromName(raw: String?): LiveVoice {
            return entries.firstOrNull { it.voiceName.equals(raw?.trim(), ignoreCase = true) } ?: FOLA
        }
    }
}

enum class LiveThinkingMode(val apiLevel: String, val title: String, val subtitle: String) {
    LOW(
        apiLevel = "LOW",
        title = "Smart Hand (LOW)",
        subtitle = "बोलते-बोलते मल्टी-स्टेप प्लानिंग + Non-Blocking टूल कॉल"
    ),
    MINIMAL(
        apiLevel = "MINIMAL",
        title = "Turbo (MINIMAL)",
        subtitle = "सबसे कम लेटेंसी • तुरंत बोलकर जवाब व सिंगल एक्शन"
    );

    companion object {
        fun fromName(raw: String?): LiveThinkingMode {
            return entries.firstOrNull { it.apiLevel.equals(raw?.trim(), ignoreCase = true) } ?: LOW
        }
    }
}

sealed interface JarvisAction {
    data class OpenApp(val appQuery: String) : JarvisAction
    data class SetTorch(val enabled: Boolean) : JarvisAction
    data class VolumeAdjust(val direction: String, val percent: Int? = null) : JarvisAction // "up", "down", "mute", "max", "set"
    data class BrightnessAdjust(val direction: String, val percent: Int? = null) : JarvisAction
    data class OpenSetting(val target: SettingTarget) : JarvisAction
    data class DialNumber(val number: String) : JarvisAction
    data class SmsDraft(val number: String, val message: String) : JarvisAction
    data class WhatsAppDraft(val number: String, val message: String) : JarvisAction
    data class WebSearch(val query: String) : JarvisAction
    data class YouTubeSearch(val query: String) : JarvisAction
    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "Jarvis Alarm") : JarvisAction
    data class SetTimer(val seconds: Int, val label: String = "Jarvis Timer") : JarvisAction
    data object DeviceStatus : JarvisAction
    data object TimeAndDate : JarvisAction
    data class GlobalNav(val nav: GlobalNavAction) : JarvisAction
    data class Scroll(val direction: String) : JarvisAction // "up", "down", "left", "right"
    data class SwipeCoords(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val normalized: Boolean = true,
        val label: String = ""
    ) : JarvisAction
    data class TapText(val targetText: String) : JarvisAction
    data class TapElement(val elementId: Int, val label: String = "") : JarvisAction
    data class TapAt(val x: Float, val y: Float, val normalized: Boolean = false, val label: String = "") : JarvisAction
    data class DoubleTapAt(val x: Float, val y: Float, val normalized: Boolean = true, val label: String = "") : JarvisAction
    data class LongPressAt(
        val x: Float,
        val y: Float,
        val normalized: Boolean = true,
        val durationMs: Long = 650L,
        val label: String = ""
    ) : JarvisAction
    data class TypeText(val text: String) : JarvisAction
    data object PressEnter : JarvisAction
    data class WaitMs(val durationMs: Long) : JarvisAction
    data object ReadScreen : JarvisAction
    data class SpeakOnly(val reply: String) : JarvisAction
    data class Done(val reply: String) : JarvisAction
}

data class ScreenNode(
    val id: Int,
    val text: String,
    val contentDesc: String,
    val viewId: String,
    val className: String,
    val cx: Int,
    val cy: Int,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean = false,
    val focused: Boolean = false,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0
) {
    fun bestLabel(): String = when {
        text.isNotBlank() -> text
        contentDesc.isNotBlank() -> contentDesc
        viewId.isNotBlank() -> viewId
        else -> className
    }.take(48)
}

data class ScreenSnapshot(
    val packageName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val isProtected: Boolean,
    val nodes: List<ScreenNode>
) {
    /** Compact fingerprint used to auto-verify whether a tap/scroll actually changed the screen. */
    fun signature(): String {
        val sample = nodes.take(18).joinToString("|") { "${it.text.take(10)}:${it.contentDesc.take(10)}@${it.cy / 40}" }
        return "$packageName#${nodes.size}#$sample"
    }

    fun toCompactPrompt(maxNodes: Int = 90): String {
        if (isProtected) return "[PROTECTED_BANKING_OR_PAYMENT_SCREEN: DO NOT INTERACT]"
        if (nodes.isEmpty()) return "App: $packageName (${screenWidth}x${screenHeight})\nNo readable UI nodes (rely on screenshot if available)."
        val sb = StringBuilder()
        sb.append("App: $packageName | Screen: ${screenWidth}x${screenHeight} px\n")
        nodes.take(maxNodes).forEach { n ->
            val flags = buildList {
                if (n.clickable) add("click")
                if (n.editable) add("edit")
                if (n.scrollable) add("scroll")
                if (n.checked) add("checked")
                if (n.focused) add("focus")
            }.joinToString(",")
            val labelPart = buildList {
                if (n.text.isNotBlank()) add("\"${n.text.replace('\n', ' ').take(60)}\"")
                if (n.contentDesc.isNotBlank() && !n.contentDesc.equals(n.text, ignoreCase = true)) {
                    add("desc=\"${n.contentDesc.replace('\n', ' ').take(60)}\"")
                }
                if (n.viewId.isNotBlank()) add("id=${n.viewId.take(28)}")
            }.joinToString(" ")
            sb.append("[${n.id}] ${n.className} ($flags) @(${n.cx},${n.cy}) $labelPart\n")
        }
        return sb.toString().trim()
    }
}

data class PendingConfirmation(
    val prompt: String,
    val actionSummary: String,
    val id: String = java.util.UUID.randomUUID().toString()
)

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val fromUser: Boolean,
    val text: String,
    val tag: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ActionLogEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val actionLabel: String,
    val success: Boolean,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class BrainResult(
    val reply: String,
    val actions: List<JarvisAction> = emptyList(),
    val fromGemini: Boolean = false,
    val done: Boolean = true,
    val needsConfirmation: Boolean = false,
    val confirmPrompt: String = "",
    val modelUsed: String = "",
    val plan: String = ""
)

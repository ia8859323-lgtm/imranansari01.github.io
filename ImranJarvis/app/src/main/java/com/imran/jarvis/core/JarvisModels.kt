package com.imran.jarvis.core

enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING }

enum class GlobalNavAction { HOME, BACK, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, LOCK_SCREEN }

enum class SettingTarget { WIFI, BLUETOOTH, DISPLAY, SOUND, BATTERY, ACCESSIBILITY, OVERLAY, HOTSPOT, MAIN }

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
    data class Scroll(val direction: String) : JarvisAction // "up", "down"
    data class TapText(val targetText: String) : JarvisAction
    data class TypeText(val text: String) : JarvisAction
    data object ReadScreen : JarvisAction
    data class SpeakOnly(val reply: String) : JarvisAction
}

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
    val fromGemini: Boolean = false
)

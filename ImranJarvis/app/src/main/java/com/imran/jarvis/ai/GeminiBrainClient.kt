package com.imran.jarvis.ai

import com.imran.jarvis.core.BrainResult
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.SettingTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Optional Gemini 2.5 Flash brain using the user's OWN private API key (never hardcoded).
 * Converts natural complex Hindi/Hinglish/English commands into safe structured JarvisActions.
 */
object GeminiBrainClient {

    private const val MODEL = "gemini-2.5-flash"

    private const val SYSTEM_PROMPT = """
You are Imran Jarvis, a helpful, concise Hindi/Hinglish/English Android phone assistant.
ALWAYS reply with ONLY valid JSON (no markdown fences) using this exact schema:
{
  "reply": "Short helpful reply in the user's language (Hindi/Hinglish/English).",
  "actions": [
    {"type": "open_app", "value": "YouTube"},
    {"type": "torch", "enabled": true},
    {"type": "volume", "direction": "up|down|mute|max|set", "percent": 50},
    {"type": "brightness", "direction": "up|down|set", "percent": 70},
    {"type": "setting", "target": "WIFI|BLUETOOTH|DISPLAY|SOUND|BATTERY|ACCESSIBILITY|HOTSPOT|MAIN"},
    {"type": "dial", "number": "9876543210"},
    {"type": "sms", "number": "9876543210", "message": "hi"},
    {"type": "whatsapp", "number": "9876543210", "message": "hi"},
    {"type": "web_search", "query": "weather today"},
    {"type": "youtube_search", "query": "lofi music"},
    {"type": "alarm", "hour": 7, "minute": 30, "label": "Wake up"},
    {"type": "timer", "seconds": 300, "label": "Tea"},
    {"type": "device_status"},
    {"type": "time_date"},
    {"type": "nav", "nav": "HOME|BACK|RECENTS|NOTIFICATIONS|QUICK_SETTINGS|SCREENSHOT|LOCK_SCREEN"},
    {"type": "scroll", "direction": "up|down"},
    {"type": "tap_text", "value": "Search"},
    {"type": "type_text", "value": "hello"},
    {"type": "read_screen"}
  ]
}
If it is just a question/chat, return empty actions []. NEVER execute payments, bank transfers, OTP, or password typing.
"""

    suspend fun askGemini(
        apiKey: String,
        userPrompt: String,
        screenSnippet: String = ""
    ): Result<BrainResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) error("MISSING_API_KEY")
            val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent?key=$cleanKey")
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val fullUserText = if (screenSnippet.isNotBlank()) {
                "User command: $userPrompt\nVisible screen text (trimmed): ${screenSnippet.take(800)}"
            } else {
                userPrompt
            }
            val body = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
                })
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", fullUserText)))
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.3)
                    put("responseMimeType", "application/json")
                })
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                error("Gemini HTTP $code: ${respText.take(180)}")
            }
            val root = JSONObject(respText)
            val modelText = root.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
            parseBrainJson(modelText)
        }
    }

    fun parseBrainJson(rawText: String): BrainResult {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val reply = obj.optString("reply", "जी, आदेश पूरा हो गया।")
        val actions = mutableListOf<JarvisAction>()
        val arr = obj.optJSONArray("actions") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            when (item.optString("type").lowercase()) {
                "open_app" -> item.optString("value").takeIf { it.isNotBlank() }?.let { actions.add(JarvisAction.OpenApp(it)) }
                "torch" -> actions.add(JarvisAction.SetTorch(item.optBoolean("enabled", true)))
                "volume" -> actions.add(
                    JarvisAction.VolumeAdjust(
                        item.optString("direction", "up"),
                        if (item.has("percent")) item.optInt("percent").coerceIn(0, 100) else null
                    )
                )
                "brightness" -> actions.add(
                    JarvisAction.BrightnessAdjust(
                        item.optString("direction", "up"),
                        if (item.has("percent")) item.optInt("percent").coerceIn(0, 100) else null
                    )
                )
                "setting" -> {
                    val t = runCatching { SettingTarget.valueOf(item.optString("target").uppercase()) }
                        .getOrDefault(SettingTarget.MAIN)
                    actions.add(JarvisAction.OpenSetting(t))
                }
                "dial" -> item.optString("number").takeIf { it.isNotBlank() }?.let { actions.add(JarvisAction.DialNumber(it)) }
                "sms" -> actions.add(JarvisAction.SmsDraft(item.optString("number"), item.optString("message")))
                "whatsapp" -> actions.add(JarvisAction.WhatsAppDraft(item.optString("number"), item.optString("message")))
                "web_search" -> item.optString("query").takeIf { it.isNotBlank() }?.let { actions.add(JarvisAction.WebSearch(it)) }
                "youtube_search" -> item.optString("query").takeIf { it.isNotBlank() }?.let { actions.add(JarvisAction.YouTubeSearch(it)) }
                "alarm" -> actions.add(
                    JarvisAction.SetAlarm(
                        item.optInt("hour", 7).coerceIn(0, 23),
                        item.optInt("minute", 0).coerceIn(0, 59),
                        item.optString("label", "Jarvis Alarm")
                    )
                )
                "timer" -> {
                    val s = item.optInt("seconds", 60).coerceAtLeast(1)
                    actions.add(JarvisAction.SetTimer(s, item.optString("label", "Jarvis Timer")))
                }
                "device_status" -> actions.add(JarvisAction.DeviceStatus)
                "time_date" -> actions.add(JarvisAction.TimeAndDate)
                "nav" -> {
                    val n = runCatching { GlobalNavAction.valueOf(item.optString("nav").uppercase()) }.getOrNull()
                    if (n != null) actions.add(JarvisAction.GlobalNav(n))
                }
                "scroll" -> actions.add(JarvisAction.Scroll(item.optString("direction", "down")))
                "tap_text" -> item.optString("value").takeIf { it.isNotBlank() }?.let { actions.add(JarvisAction.TapText(it)) }
                "type_text" -> item.optString("value").takeIf { it.isNotBlank() }?.let { actions.add(JarvisAction.TypeText(it)) }
                "read_screen" -> actions.add(JarvisAction.ReadScreen)
            }
        }
        return BrainResult(reply = reply, actions = actions, fromGemini = true)
    }
}

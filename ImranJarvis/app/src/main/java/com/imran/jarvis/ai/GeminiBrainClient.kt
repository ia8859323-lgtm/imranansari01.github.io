package com.imran.jarvis.ai

import com.imran.jarvis.core.BrainResult
import com.imran.jarvis.core.GeminiModel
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
 * Latest Gemini Interactions API (`POST /v1/interactions`) client using the user's OWN private API key.
 * Default model: `gemini-helium` (selectable: `gemini-4-neon`, `gemini-3.5-flash-lite`, `gemini-4-carbon`).
 * Never hardcodes any API key.
 *
 * Skydive-inspired real-time visual screen agent:
 * - Emits concise `plan` + `reply` + 1–2 precise actions per turn
 * - Supports `tap_element`, `tap_at`, `double_tap`, `long_press`, `swipe`, `scroll`, `type_text`, `press_enter`
 * - Friendly Hindi diagnostics for HTTP errors + 1-tap `testConnection()`
 */
object GeminiBrainClient {

    private const val INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1/interactions"

    private const val SYSTEM_PROMPT = """
You are Imran Jarvis v3.0, a real-time, voice-first Hindi/Hinglish/English autonomous Android phone operator running on a OnePlus 11.
You see the user's current screen via the structured multi-window UI tree ([id] class (flags) @(cx,cy) "text" desc="...") and optionally a live screenshot image.
Operate the phone step-by-step just like a skilled human user (and self-correct if the previous step said "screen unchanged"):
- On YouTube / Shorts / Reels: look for Like/Thumbs Up, Dislike, Subscribe, Comments/Comment box, Share, Play/Pause, search bar, or scroll down for the next video/reel. Double-tap center works well to like Shorts/Reels!
- To comment or post: first tap Comments (or "Add a comment"), re-observe next step, type the comment text into the focused box, and ONLY set needs_confirmation=true before pressing the FINAL Post/Send/Submit/Delete button!
- Always prefer `tap_element` with the exact `[id]` from the UI tree when available.
- If a previous tap failed or screen stayed unchanged, try `tap_at` using visual screenshot coordinates (`"normalized": true` 0..1000) or `scroll` to bring the button into view!
- Emit 1 to 2 small actions per step when the screen needs to change, set `"done": false` so you can re-observe next step. Set `"done": true` once the user's goal is completely achieved (or it's a pure question/chat).
- NEVER interact with banking, UPI, wallet, payment, password, PIN, OTP, or CVV screens.

ALWAYS reply with ONLY valid JSON (no markdown fences) matching this exact schema:
{
  "plan": "Short 1-line next-step plan",
  "reply": "Short friendly spoken reply in the user's language (Hindi/Hinglish/English).",
  "done": true,
  "needs_confirmation": false,
  "confirm_prompt": "",
  "actions": [
    {"type": "tap_element", "id": 12, "label": "Like"},
    {"type": "tap_at", "x": 910, "y": 540, "normalized": true, "label": "Heart"},
    {"type": "double_tap", "x": 500, "y": 500, "normalized": true, "label": "Like Reel"},
    {"type": "long_press", "x": 500, "y": 500, "normalized": true, "ms": 700, "label": "Options"},
    {"type": "swipe", "x1": 500, "y1": 780, "x2": 500, "y2": 220, "normalized": true, "label": "Scroll"},
    {"type": "tap_text", "value": "Search"},
    {"type": "type_text", "value": "बहुत बढ़िया वीडियो है!"},
    {"type": "press_enter"},
    {"type": "scroll", "direction": "down|up|left|right"},
    {"type": "wait_ms", "ms": 700},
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
    {"type": "read_screen"}
  ]
}
"""

    suspend fun testConnection(apiKey: String, model: GeminiModel): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) error("पहले अपनी Gemini API Key पेस्ट करें।")
            val req = JSONObject().apply {
                put("model", model.modelId)
                put("store", false)
                put("input", "Reply with OK only.")
                put("generation_config", JSONObject().apply {
                    put("temperature", 0.0)
                    put("thinking_level", model.thinkingLevel)
                    put("max_output_tokens", 16)
                })
            }
            val resp = postInteractions(cleanKey, model, req)
            val txt = extractInteractionsOutputText(resp)?.trim().orEmpty()
            if (txt.isBlank()) error("कनेक्शन हुआ लेकिन खाली जवाब मिला।")
            "✓ ${model.displayName} कनेक्टेड! (${txt.take(20)})"
        }
    }

    suspend fun askGemini(
        apiKey: String,
        model: GeminiModel,
        userGoal: String,
        screenTreeText: String = "",
        screenshotJpegBase64: String? = null,
        stepHistory: List<String> = emptyList(),
        stepNumber: Int = 1,
        maxSteps: Int = 8
    ): Result<BrainResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) error("MISSING_API_KEY")

            val promptText = buildString {
                append("User goal: ").append(userGoal).append('\n')
                append("Step: ").append(stepNumber).append('/').append(maxSteps).append('\n')
                if (stepHistory.isNotEmpty()) {
                    append("Previous steps & verification:\n")
                    stepHistory.takeLast(7).forEach { append("- ").append(it).append('\n') }
                }
                if (screenTreeText.isNotBlank()) {
                    append("\nCurrent screen UI tree:\n").append(screenTreeText.take(4800))
                }
                if (!screenshotJpegBase64.isNullOrBlank()) {
                    append("\n(Live screenshot image attached. Use visual understanding + UI tree together.)")
                }
            }

            val requestBody = buildInteractionsRequestBody(
                model = model,
                promptText = promptText,
                screenshotJpegBase64 = screenshotJpegBase64
            )
            val respText = postInteractions(cleanKey, model, requestBody)
            val modelText = extractInteractionsOutputText(respText)
                ?: error("Gemini से खाली जवाब मिला।")
            parseBrainJson(modelText, model.modelId)
        }
    }

    private fun postInteractions(cleanKey: String, model: GeminiModel, body: JSONObject): String {
        val conn = (URL(INTERACTIONS_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", cleanKey)
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
            it.write(body.toString())
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val respText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()

        if (code !in 200..299) {
            error(formatHttpError(code, model, respText))
        }
        return respText
    }

    fun formatHttpError(code: Int, model: GeminiModel, rawBody: String): String = when (code) {
        401, 403 -> "API Key अमान्य है या अनुमति नहीं है (HTTP $code)। Google AI Studio से सही Key डालें।"
        404 -> "मॉडल '${model.modelId}' नहीं मिला (HTTP 404)। दिमाग टैब से दूसरा मॉडल चुनें।"
        429 -> "रेट लिमिट / कोटा पूरा (HTTP 429)। 10 सेकंड बाद फिर प्रयास करें।"
        400 -> "रिक्वेस्ट त्रुटि (HTTP 400): ${rawBody.take(140)}"
        else -> "Gemini (${model.modelId}) HTTP $code: ${rawBody.take(140)}"
    }

    fun buildInteractionsRequestBody(
        model: GeminiModel,
        promptText: String,
        screenshotJpegBase64: String? = null
    ): JSONObject {
        val inputBlocks = JSONArray()
        if (!screenshotJpegBase64.isNullOrBlank()) {
            inputBlocks.put(JSONObject().apply {
                put("type", "image")
                put("mime_type", "image/jpeg")
                put("data", screenshotJpegBase64)
            })
        }
        inputBlocks.put(JSONObject().apply {
            put("type", "text")
            put("text", promptText)
        })

        return JSONObject().apply {
            put("model", model.modelId)
            put("store", false)
            put("system_instruction", SYSTEM_PROMPT.trim())
            put("input", inputBlocks)
            put("generation_config", JSONObject().apply {
                put("temperature", 0.2)
                put("thinking_level", model.thinkingLevel)
                put("max_output_tokens", 1536)
            })
            put("response_format", JSONObject().apply {
                put("type", "text")
                put("mime_type", "application/json")
            })
        }
    }

    fun extractInteractionsOutputText(responseJson: String): String? {
        val root = JSONObject(responseJson)
        val steps = root.optJSONArray("steps")
        if (steps != null) {
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") == "model_output") {
                    val content = step.optJSONArray("content") ?: continue
                    val stepTexts = mutableListOf<String>()
                    for (j in 0 until content.length()) {
                        val block = content.optJSONObject(j) ?: continue
                        if (block.optString("type") == "text") {
                            val t = block.optString("text")
                            if (t.isNotBlank()) stepTexts.add(t)
                        }
                    }
                    if (stepTexts.isNotEmpty()) {
                        return stepTexts.joinToString("\n")
                    }
                }
            }
        }
        val fallback = root.optString("output_text")
        return fallback.takeIf { it.isNotBlank() }
    }

    fun parseBrainJson(rawText: String, modelUsed: String = GeminiModel.HELIUM.modelId): BrainResult {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val jsonSlice = extractOuterJsonObject(cleaned)
        val obj = JSONObject(jsonSlice)
        val plan = obj.optString("plan", "")
        val reply = obj.optString("reply", "जी, आदेश पूरा हो गया।")
        val done = obj.optBoolean("done", true)
        val needsConfirmation = obj.optBoolean("needs_confirmation", false)
        val confirmPrompt = obj.optString("confirm_prompt", "")
        val actions = mutableListOf<JarvisAction>()
        val arr = obj.optJSONArray("actions") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            when (item.optString("type").lowercase()) {
                "open_app" -> item.optString("value").takeIf { it.isNotBlank() }?.let {
                    actions.add(JarvisAction.OpenApp(it))
                }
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
                "dial" -> item.optString("number").takeIf { it.isNotBlank() }?.let {
                    actions.add(JarvisAction.DialNumber(it))
                }
                "sms" -> actions.add(JarvisAction.SmsDraft(item.optString("number"), item.optString("message")))
                "whatsapp" -> actions.add(JarvisAction.WhatsAppDraft(item.optString("number"), item.optString("message")))
                "web_search" -> item.optString("query").takeIf { it.isNotBlank() }?.let {
                    actions.add(JarvisAction.WebSearch(it))
                }
                "youtube_search" -> item.optString("query").takeIf { it.isNotBlank() }?.let {
                    actions.add(JarvisAction.YouTubeSearch(it))
                }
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
                "swipe" -> if (item.has("x1") && item.has("y1") && item.has("x2") && item.has("y2")) {
                    actions.add(
                        JarvisAction.SwipeCoords(
                            x1 = item.optDouble("x1", 500.0).toFloat(),
                            y1 = item.optDouble("y1", 750.0).toFloat(),
                            x2 = item.optDouble("x2", 500.0).toFloat(),
                            y2 = item.optDouble("y2", 250.0).toFloat(),
                            normalized = item.optBoolean("normalized", true),
                            label = item.optString("label", "Swipe")
                        )
                    )
                }
                "tap_element" -> if (item.has("id")) {
                    actions.add(JarvisAction.TapElement(item.optInt("id"), item.optString("label", "")))
                }
                "tap_at" -> if (item.has("x") && item.has("y")) {
                    actions.add(
                        JarvisAction.TapAt(
                            x = item.optDouble("x", 500.0).toFloat(),
                            y = item.optDouble("y", 500.0).toFloat(),
                            normalized = item.optBoolean("normalized", true),
                            label = item.optString("label", "")
                        )
                    )
                }
                "double_tap" -> if (item.has("x") && item.has("y")) {
                    actions.add(
                        JarvisAction.DoubleTapAt(
                            x = item.optDouble("x", 500.0).toFloat(),
                            y = item.optDouble("y", 500.0).toFloat(),
                            normalized = item.optBoolean("normalized", true),
                            label = item.optString("label", "Double Tap")
                        )
                    )
                }
                "long_press" -> if (item.has("x") && item.has("y")) {
                    actions.add(
                        JarvisAction.LongPressAt(
                            x = item.optDouble("x", 500.0).toFloat(),
                            y = item.optDouble("y", 500.0).toFloat(),
                            normalized = item.optBoolean("normalized", true),
                            durationMs = item.optLong("ms", 650L).coerceIn(450L, 2000L),
                            label = item.optString("label", "Hold")
                        )
                    )
                }
                "tap_text" -> item.optString("value").takeIf { it.isNotBlank() }?.let {
                    actions.add(JarvisAction.TapText(it))
                }
                "type_text" -> item.optString("value").takeIf { it.isNotBlank() }?.let {
                    actions.add(JarvisAction.TypeText(it))
                }
                "press_enter" -> actions.add(JarvisAction.PressEnter)
                "wait_ms" -> actions.add(
                    JarvisAction.WaitMs(item.optLong("ms", 600L).coerceIn(100L, 4000L))
                )
                "read_screen" -> actions.add(JarvisAction.ReadScreen)
                "done" -> actions.add(JarvisAction.Done(item.optString("reply", reply)))
            }
        }
        return BrainResult(
            reply = reply,
            actions = actions,
            fromGemini = true,
            done = done,
            needsConfirmation = needsConfirmation,
            confirmPrompt = confirmPrompt,
            modelUsed = modelUsed,
            plan = plan
        )
    }

    private fun extractOuterJsonObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}

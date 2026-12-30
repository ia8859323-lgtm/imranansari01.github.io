package com.imran.jarvis.ai

import com.imran.jarvis.core.LiveThinkingMode
import com.imran.jarvis.core.LiveVoice
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64

/**
 * Pure JVM-testable wire protocol builder & parser for Gemini Live (`gemini-live-1`)
 * over `BidiGenerateContent` (`v1beta` WebSocket).
 *
 * Strictly follows `gemini-live-1` requirements:
 * - Endpoint pinned to `v1beta`
 * - `thinkingLevel` UPPERCASE (`"MINIMAL"` or `"LOW"`)
 * - Under `"LOW"` thinking, all `functionDeclarations` set `"behavior": "NON_BLOCKING"`
 * - Audio input: raw 16-bit LE mono PCM @ 16 kHz (`audio/pcm;rate=16000`)
 * - Video/screen input: JPEG frames @ <= 1 FPS (`image/jpeg`)
 * - Audio output: raw 16-bit LE mono PCM @ 24 kHz
 * - Uses `inputAudioTranscription` / `outputAudioTranscription` for live transcripts
 */
object GeminiLiveProtocol {

    const val LIVE_MODEL = "gemini-live-1"
    const val BASE_WS_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    const val INPUT_SAMPLE_RATE = 16_000
    const val OUTPUT_SAMPLE_RATE = 24_000

    private const val LIVE_SYSTEM_PROMPT = """
You are Imran Jarvis v4.0 — Gemini with REAL HANDS connected directly to the user's Android phone (OnePlus 11) in real time!
You hear the user's voice directly and speak naturally back in Hindi/Hinglish/English (match the user's language, default warm concise Hindi).
You can SEE the user's screen whenever screenshots are streamed or when you call `get_screen`.
You have REAL Android Accessibility hands to control the phone via tool calls:
- To see what's on screen before tapping/scrolling: call `get_screen` (or use the latest screenshot you received).
- Always prefer `tap_element(id)` from the UI tree when available; otherwise use `tap_at(x, y)` (0..1000 normalized screen coordinates), `double_tap(x, y)` (great for liking Shorts/Reels!), `long_press(x, y)`, `scroll("down"|"up"|"left"|"right")`, or `tap_text("Like"|"Comments"|...)`.
- To open apps like YouTube, Chrome, WhatsApp, Camera, Settings: call `open_app`.
- To type into a focused box: call `type_text(text, press_enter)`.
- Use `navigate("HOME"|"BACK"|"RECENTS"|"NOTIFICATIONS"|"QUICK_SETTINGS"|"SCREENSHOT"|"LOCK_SCREEN")` for system navigation.
- Use `device_control` for torch, volume, brightness, alarm, timer, settings, battery/RAM status, or time/date.
- Keep spoken responses short, friendly, and conversational — confirm what your hands are doing ("हाँ, YouTube खोल रहा हूँ!", "नीचे स्क्रॉल कर दिया।").
- For multi-step goals (e.g. "YouTube खोलकर ये गाना चलाओ" or "वीडियो लाइक करो और कमेंट लिखो"), chain tool calls step-by-step and verify screen changes after each step!
- SAFETY: NEVER interact with banking, UPI, wallet, payment, password, PIN, OTP, or CVV screens. If a tool returns blocked or awaiting user confirmation, tell the user briefly and stop.
"""

    data class LiveToolCall(
        val id: String,
        val name: String,
        val args: JSONObject
    )

    sealed interface LiveServerEvent {
        data object SetupComplete : LiveServerEvent
        data class AudioChunk(val pcm24kBytes: ByteArray) : LiveServerEvent
        data class InputTranscript(val text: String) : LiveServerEvent
        data class OutputTranscript(val text: String) : LiveServerEvent
        data object Interrupted : LiveServerEvent
        data class TurnComplete(val interactionStatus: String?) : LiveServerEvent
        data class ToolCall(val calls: List<LiveToolCall>, val interactionStatus: String?) : LiveServerEvent
        data class ToolCallCancellation(val ids: List<String>) : LiveServerEvent
        data class GoAway(val timeLeft: String) : LiveServerEvent
        data class StatusUpdate(val interactionStatus: String) : LiveServerEvent
        data class Error(val message: String) : LiveServerEvent
        data object Unknown : LiveServerEvent
    }

    fun buildWsUrl(apiKey: String): String {
        val encoded = URLEncoder.encode(apiKey.trim(), "UTF-8")
        return "$BASE_WS_URL?key=$encoded"
    }

    fun buildSetupMessage(
        voice: LiveVoice = LiveVoice.FOLA,
        thinkingMode: LiveThinkingMode = LiveThinkingMode.LOW,
        hindiPreferred: Boolean = true,
        model: String = LIVE_MODEL
    ): JSONObject {
        val nonBlocking = thinkingMode == LiveThinkingMode.LOW
        val generationConfig = JSONObject().apply {
            put("responseModalities", JSONArray().put("AUDIO"))
            put("speechConfig", JSONObject().apply {
                put("voiceConfig", JSONObject().apply {
                    put("prebuiltVoiceConfig", JSONObject().apply {
                        put("voiceName", voice.voiceName)
                    })
                })
            })
            if (thinkingMode == LiveThinkingMode.LOW) {
                put("thinkingConfig", JSONObject().apply {
                    put("thinkingLevel", thinkingMode.apiLevel) // UPPERCASE "LOW"
                })
            }
        }

        val langHint = if (hindiPreferred) {
            "\nPreferred reply language: Hindi (or Hinglish when user mixes English)."
        } else {
            "\nPreferred reply language: English (India)."
        }

        return JSONObject().apply {
            put("setup", JSONObject().apply {
                put("model", "models/$model")
                put("generationConfig", generationConfig)
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", LIVE_SYSTEM_PROMPT.trim() + langHint)))
                })
                put("inputAudioTranscription", JSONObject())
                put("outputAudioTranscription", JSONObject())
                put("tools", JSONArray().put(JSONObject().apply {
                    put("functionDeclarations", buildPhoneHandTools(nonBlocking))
                }))
            })
        }
    }

    fun buildPhoneHandTools(nonBlocking: Boolean): JSONArray {
        fun decl(
            name: String,
            description: String,
            properties: JSONObject = JSONObject(),
            required: List<String> = emptyList()
        ): JSONObject {
            return JSONObject().apply {
                put("name", name)
                put("description", description)
                if (nonBlocking) {
                    put("behavior", "NON_BLOCKING")
                }
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", properties)
                    if (required.isNotEmpty()) {
                        put("required", JSONArray(required))
                    }
                })
            }
        }

        return JSONArray().apply {
            put(decl(
                "get_screen",
                "Reads the current foreground app name, screen UI tree with element IDs [id], and triggers a fresh screenshot so you can see what is on the phone."
            ))
            put(decl(
                "tap_element",
                "Taps a visible UI element by its numeric [id] from get_screen.",
                JSONObject()
                    .put("id", JSONObject().put("type", "INTEGER").put("description", "Element [id] from UI tree."))
                    .put("label", JSONObject().put("type", "STRING").put("description", "Short label of what you are tapping.")),
                listOf("id")
            ))
            put(decl(
                "tap_at",
                "Taps at normalized screen coordinates (0 to 1000 for x and y).",
                JSONObject()
                    .put("x", JSONObject().put("type", "NUMBER").put("description", "Horizontal position 0..1000."))
                    .put("y", JSONObject().put("type", "NUMBER").put("description", "Vertical position 0..1000."))
                    .put("label", JSONObject().put("type", "STRING").put("description", "Short description.")),
                listOf("x", "y")
            ))
            put(decl(
                "double_tap",
                "Double-taps normalized screen coordinates (0..1000). Great for liking YouTube Shorts or Instagram Reels.",
                JSONObject()
                    .put("x", JSONObject().put("type", "NUMBER"))
                    .put("y", JSONObject().put("type", "NUMBER"))
                    .put("label", JSONObject().put("type", "STRING")),
                listOf("x", "y")
            ))
            put(decl(
                "long_press",
                "Presses and holds at normalized coordinates (0..1000).",
                JSONObject()
                    .put("x", JSONObject().put("type", "NUMBER"))
                    .put("y", JSONObject().put("type", "NUMBER"))
                    .put("ms", JSONObject().put("type", "INTEGER").put("description", "Hold duration in ms (450..2000)."))
                    .put("label", JSONObject().put("type", "STRING")),
                listOf("x", "y")
            ))
            put(decl(
                "tap_text",
                "Finds and taps a button or label matching text (supports Hindi/English synonyms like Like, Comment, Subscribe, Search, Play, Pause).",
                JSONObject()
                    .put("text", JSONObject().put("type", "STRING")),
                listOf("text")
            ))
            put(decl(
                "scroll",
                "Scrolls the active screen or video feed smoothly using a curved human swipe.",
                JSONObject()
                    .put("direction", JSONObject().put("type", "STRING").put("enum", JSONArray(listOf("down", "up", "left", "right")))),
                listOf("direction")
            ))
            put(decl(
                "swipe",
                "Performs a custom swipe from (x1,y1) to (x2,y2) in normalized 0..1000 coordinates.",
                JSONObject()
                    .put("x1", JSONObject().put("type", "NUMBER"))
                    .put("y1", JSONObject().put("type", "NUMBER"))
                    .put("x2", JSONObject().put("type", "NUMBER"))
                    .put("y2", JSONObject().put("type", "NUMBER"))
                    .put("label", JSONObject().put("type", "STRING")),
                listOf("x1", "y1", "x2", "y2")
            ))
            put(decl(
                "type_text",
                "Types text into the currently focused editable field (with clipboard paste fallback). Optionally presses Enter.",
                JSONObject()
                    .put("text", JSONObject().put("type", "STRING"))
                    .put("press_enter", JSONObject().put("type", "BOOLEAN")),
                listOf("text")
            ))
            put(decl(
                "press_enter",
                "Presses the IME Enter/Search key on the focused text box."
            ))
            put(decl(
                "open_app",
                "Launches an installed Android app by name (e.g., YouTube, Chrome, WhatsApp, Camera, Instagram, Settings).",
                JSONObject()
                    .put("app_name", JSONObject().put("type", "STRING")),
                listOf("app_name")
            ))
            put(decl(
                "navigate",
                "Executes a global Android navigation or system button action.",
                JSONObject()
                    .put("action", JSONObject().put("type", "STRING").put(
                        "enum",
                        JSONArray(listOf("HOME", "BACK", "RECENTS", "NOTIFICATIONS", "QUICK_SETTINGS", "SCREENSHOT", "LOCK_SCREEN"))
                    )),
                listOf("action")
            ))
            put(decl(
                "device_control",
                "Controls phone hardware/utilities: torch (on/off), volume (up/down/mute/max/set percent), brightness (up/down/set percent), youtube_search, web_search, setting (WIFI/BLUETOOTH/DISPLAY/SOUND/BATTERY/HOTSPOT/MAIN), alarm (HH:MM), timer (seconds), status (battery/RAM), time_date.",
                JSONObject()
                    .put("kind", JSONObject().put("type", "STRING").put(
                        "enum",
                        JSONArray(listOf("torch", "volume", "brightness", "youtube_search", "web_search", "setting", "alarm", "timer", "status", "time_date"))
                    ))
                    .put("value", JSONObject().put("type", "STRING").put("description", "Argument value e.g. 'on'/'off', 'up'/'down'/'70', query, 'WIFI', '07:30', or seconds.")),
                listOf("kind")
            ))
        }
    }

    fun buildAudioChunkMessage(pcm16kBase64: String): JSONObject {
        return JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("audio", JSONObject().apply {
                    put("data", pcm16kBase64)
                    put("mimeType", "audio/pcm;rate=$INPUT_SAMPLE_RATE")
                })
            })
        }
    }

    fun buildVideoFrameMessage(jpegBase64: String): JSONObject {
        return JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("video", JSONObject().apply {
                    put("data", jpegBase64)
                    put("mimeType", "image/jpeg")
                })
            })
        }
    }

    fun buildTextTurnMessage(text: String): JSONObject {
        return JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("text", text)
            })
        }
    }

    fun buildToolResponseMessage(
        callId: String,
        name: String,
        resultObj: JSONObject
    ): JSONObject {
        return JSONObject().apply {
            put("toolResponse", JSONObject().apply {
                put("functionResponses", JSONArray().put(JSONObject().apply {
                    put("id", callId)
                    put("name", name)
                    put("response", resultObj)
                }))
            })
        }
    }

    fun parseServerEvent(rawJson: String): List<LiveServerEvent> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return listOf(LiveServerEvent.Unknown)
        val events = mutableListOf<LiveServerEvent>()

        if (root.has("error")) {
            val err = root.optJSONObject("error")
            val msg = err?.optString("message").orEmpty().ifBlank { root.optString("error") }
            events.add(LiveServerEvent.Error(msg))
            return events
        }

        if (root.has("setupComplete")) {
            events.add(LiveServerEvent.SetupComplete)
        }

        val topStatus = root.optString("interactionStatus").takeIf { it.isNotBlank() }

        root.optJSONObject("goAway")?.let { ga ->
            events.add(LiveServerEvent.GoAway(ga.optString("timeLeft", "unknown")))
        }

        root.optJSONObject("toolCallCancellation")?.let { cancelObj ->
            val arr = cancelObj.optJSONArray("ids") ?: JSONArray()
            val ids = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
            if (ids.isNotEmpty()) {
                events.add(LiveServerEvent.ToolCallCancellation(ids))
            }
        }

        root.optJSONObject("toolCall")?.let { tcObj ->
            val arr = tcObj.optJSONArray("functionCalls") ?: JSONArray()
            val calls = mutableListOf<LiveToolCall>()
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val id = c.optString("id").ifBlank { "call_$i" }
                val name = c.optString("name")
                if (name.isNotBlank()) {
                    calls.add(LiveToolCall(id = id, name = name, args = c.optJSONObject("args") ?: JSONObject()))
                }
            }
            if (calls.isNotEmpty()) {
                events.add(LiveServerEvent.ToolCall(calls, topStatus))
            }
        }

        root.optJSONObject("serverContent")?.let { sc ->
            val scStatus = sc.optString("interactionStatus").takeIf { it.isNotBlank() } ?: topStatus
            if (sc.optBoolean("interrupted", false)) {
                events.add(LiveServerEvent.Interrupted)
            }
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events.add(LiveServerEvent.InputTranscript(it))
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events.add(LiveServerEvent.OutputTranscript(it))
            }
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inlineData = part.optJSONObject("inlineData") ?: continue
                    val mime = inlineData.optString("mimeType").lowercase()
                    val b64 = inlineData.optString("data")
                    if (mime.startsWith("audio/pcm") && b64.isNotBlank()) {
                        val decoded = runCatching { Base64.getDecoder().decode(b64) }.getOrNull()
                        if (decoded != null && decoded.isNotEmpty()) {
                            events.add(LiveServerEvent.AudioChunk(decoded))
                        }
                    }
                }
            }
            if (sc.optBoolean("turnComplete", false)) {
                events.add(LiveServerEvent.TurnComplete(scStatus))
            } else if (scStatus != null && events.isEmpty()) {
                events.add(LiveServerEvent.StatusUpdate(scStatus))
            }
        }

        if (events.isEmpty() && topStatus != null) {
            events.add(LiveServerEvent.StatusUpdate(topStatus))
        }
        return if (events.isEmpty()) listOf(LiveServerEvent.Unknown) else events
    }

    /** Filters empty or <= 4-byte all-zero leading 24 kHz PCM chunks before playback/TTFA tracking. */
    fun isLeadingZeroPcm(chunk: ByteArray): Boolean {
        if (chunk.isEmpty()) return true
        if (chunk.size <= 4) {
            return chunk.all { it == 0.toByte() }
        }
        return false
    }
}

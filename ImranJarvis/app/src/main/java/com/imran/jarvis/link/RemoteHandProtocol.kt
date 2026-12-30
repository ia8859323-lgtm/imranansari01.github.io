package com.imran.jarvis.link

import org.json.JSONObject
import java.net.URLEncoder

/**
 * Pure JVM-testable wire protocol for linking the Android phone ("hand") online
 * with the `GeminiHandBridge` relay server and Web Live Console.
 */
object RemoteHandProtocol {

    data class RemoteToolCommand(
        val callId: String,
        val toolName: String,
        val args: JSONObject
    )

    sealed interface BridgeMessage {
        data class Paired(val room: String, val controllerCount: Int) : BridgeMessage
        data class ExecuteTool(val command: RemoteToolCommand) : BridgeMessage
        data class RequestScreen(val includeTree: Boolean) : BridgeMessage
        data class StreamControl(val enabled: Boolean) : BridgeMessage
        data class Ping(val ts: Long) : BridgeMessage
        data class Error(val message: String) : BridgeMessage
        data object Unknown : BridgeMessage
    }

    fun normalizeRoomCode(raw: String): String {
        return raw.trim().uppercase().replace(Regex("[^A-Z0-9-]"), "").take(16)
    }

    fun buildPhoneWsUrl(baseUrl: String, room: String, token: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val wsBase = when {
            cleanBase.startsWith("wss://", ignoreCase = true) || cleanBase.startsWith("ws://", ignoreCase = true) -> cleanBase
            cleanBase.startsWith("https://", ignoreCase = true) -> "wss://" + cleanBase.removePrefix("https://").removePrefix("HTTPS://")
            cleanBase.startsWith("http://", ignoreCase = true) -> "ws://" + cleanBase.removePrefix("http://").removePrefix("HTTP://")
            else -> "wss://$cleanBase"
        }
        val endpoint = if (wsBase.endsWith("/ws")) wsBase else "$wsBase/ws"
        val r = URLEncoder.encode(normalizeRoomCode(room), "UTF-8")
        val t = URLEncoder.encode(token.trim(), "UTF-8")
        return buildString {
            append(endpoint).append("?role=phone&room=").append(r)
            if (token.isNotBlank()) {
                append("&token=").append(t)
            }
        }
    }

    fun buildPhoneHello(
        deviceName: String,
        screenWidth: Int,
        screenHeight: Int,
        a11yConnected: Boolean,
        isProtected: Boolean
    ): JSONObject = JSONObject().apply {
        put("type", "phone_hello")
        put("deviceName", deviceName)
        put("screenWidth", screenWidth)
        put("screenHeight", screenHeight)
        put("a11yConnected", a11yConnected)
        put("protected", isProtected)
        put("ts", System.currentTimeMillis())
    }

    fun buildScreenFrame(
        jpegBase64: String?,
        packageName: String,
        screenTree: String,
        isProtected: Boolean,
        screenWidth: Int,
        screenHeight: Int
    ): JSONObject = JSONObject().apply {
        put("type", "screen_frame")
        put("packageName", packageName)
        put("screenWidth", screenWidth)
        put("screenHeight", screenHeight)
        put("protected", isProtected)
        if (!isProtected && !jpegBase64.isNullOrBlank()) {
            put("jpegBase64", jpegBase64)
        }
        if (!isProtected && screenTree.isNotBlank()) {
            put("screenTree", screenTree.take(4500))
        }
        put("ts", System.currentTimeMillis())
    }

    fun buildToolResult(
        callId: String,
        toolName: String,
        ok: Boolean,
        detail: String,
        screenChanged: Boolean,
        screenTree: String,
        isProtected: Boolean
    ): JSONObject = JSONObject().apply {
        put("type", "tool_result")
        put("callId", callId)
        put("name", toolName)
        put("ok", ok)
        put("detail", detail)
        put("screenChanged", screenChanged)
        put("protected", isProtected)
        if (!isProtected && screenTree.isNotBlank()) {
            put("screenTree", screenTree.take(4500))
        }
        put("ts", System.currentTimeMillis())
    }

    fun buildPong(ts: Long): JSONObject = JSONObject().apply {
        put("type", "pong")
        put("ts", ts)
    }

    fun parseBridgeMessage(rawJson: String): BridgeMessage {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return BridgeMessage.Unknown
        return when (obj.optString("type").lowercase()) {
            "room_state", "paired" -> BridgeMessage.Paired(
                room = obj.optString("room"),
                controllerCount = obj.optInt("controllerCount", obj.optInt("controllers", 0))
            )
            "exec_tool" -> {
                val callId = obj.optString("callId").ifBlank { "remote_${System.currentTimeMillis()}" }
                val name = obj.optString("name")
                if (name.isBlank()) BridgeMessage.Unknown
                else BridgeMessage.ExecuteTool(
                    RemoteToolCommand(
                        callId = callId,
                        toolName = name,
                        args = obj.optJSONObject("args") ?: JSONObject()
                    )
                )
            }
            "request_screen" -> BridgeMessage.RequestScreen(obj.optBoolean("includeTree", true))
            "stream_control" -> BridgeMessage.StreamControl(obj.optBoolean("enabled", false))
            "ping" -> BridgeMessage.Ping(obj.optLong("ts", System.currentTimeMillis()))
            "error" -> BridgeMessage.Error(obj.optString("message", "Bridge error"))
            else -> BridgeMessage.Unknown
        }
    }
}

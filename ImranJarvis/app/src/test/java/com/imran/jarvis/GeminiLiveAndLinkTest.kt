package com.imran.jarvis

import com.imran.jarvis.ai.GeminiLiveProtocol
import com.imran.jarvis.core.LiveThinkingMode
import com.imran.jarvis.core.LiveVoice
import com.imran.jarvis.link.RemoteHandProtocol
import com.imran.jarvis.net.SimpleWebSocketClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class GeminiLiveAndLinkTest {

    @Test
    fun buildsValidGeminiLive1SetupForLowAndMinimalModes() {
        val lowSetup = GeminiLiveProtocol.buildSetupMessage(
            voice = LiveVoice.FOLA,
            thinkingMode = LiveThinkingMode.LOW,
            hindiPreferred = true
        ).getJSONObject("setup")

        assertEquals("models/gemini-live-1", lowSetup.getString("model"))
        val genCfg = lowSetup.getJSONObject("generationConfig")
        assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
        assertEquals(
            "Fola",
            genCfg.getJSONObject("speechConfig")
                .getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig")
                .getString("voiceName")
        )
        // UPPERCASE thinkingLevel required on BidiGenerateContent
        assertEquals("LOW", genCfg.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertTrue(lowSetup.has("inputAudioTranscription"))
        assertTrue(lowSetup.has("outputAudioTranscription"))

        // Under LOW thinking, EVERY function declaration must declare behavior = NON_BLOCKING
        val declsLow = lowSetup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        assertTrue(declsLow.length() >= 10)
        for (i in 0 until declsLow.length()) {
            assertEquals("NON_BLOCKING", declsLow.getJSONObject(i).getString("behavior"))
        }

        // Minimal / Turbo mode omits thinkingConfig and NON_BLOCKING behavior
        val minSetup = GeminiLiveProtocol.buildSetupMessage(
            voice = LiveVoice.PUCK,
            thinkingMode = LiveThinkingMode.MINIMAL,
            hindiPreferred = false
        ).getJSONObject("setup")
        assertFalse(minSetup.getJSONObject("generationConfig").has("thinkingConfig"))
        val declsMin = minSetup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        assertFalse(declsMin.getJSONObject(0).has("behavior"))
    }

    @Test
    fun parsesGeminiLiveServerEventsAndFiltersLeadingZeroPcm() {
        val pcmSample = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4, 5, 6))
        val raw = """
            {
              "setupComplete": {},
              "toolCall": {
                "functionCalls": [
                  {"id": "c_1", "name": "scroll", "args": {"direction": "down"}}
                ]
              },
              "serverContent": {
                "interrupted": true,
                "interactionStatus": "IN_PROGRESS",
                "inputTranscription": {"text": "नीचे करो"},
                "outputTranscription": {"text": "जी, कर रहा हूँ।"},
                "modelTurn": {
                  "parts": [
                    {"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": "$pcmSample"}}
                  ]
                },
                "turnComplete": true
              }
            }
        """.trimIndent()

        val events = GeminiLiveProtocol.parseServerEvent(raw)
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.SetupComplete })
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.Interrupted })
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.InputTranscript && it.text == "नीचे करो" })
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.OutputTranscript && it.text == "जी, कर रहा हूँ।" })
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.AudioChunk && it.pcm24kBytes.size == 6 })
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.ToolCall && it.calls.first().name == "scroll" })
        assertTrue(events.any { it is GeminiLiveProtocol.LiveServerEvent.TurnComplete && it.interactionStatus == "IN_PROGRESS" })

        assertTrue(GeminiLiveProtocol.isLeadingZeroPcm(byteArrayOf()))
        assertTrue(GeminiLiveProtocol.isLeadingZeroPcm(byteArrayOf(0, 0, 0, 0)))
        assertFalse(GeminiLiveProtocol.isLeadingZeroPcm(byteArrayOf(0, 1, 0, 0)))
        assertFalse(GeminiLiveProtocol.isLeadingZeroPcm(byteArrayOf(0, 0, 0, 0, 0, 0)))
    }

    @Test
    fun formatsRemoteHandBridgeUrlsAndParsesToolCommands() {
        assertEquals("IMRAN1", RemoteHandProtocol.normalizeRoomCode("imran 1!"))
        assertEquals(
            "wss://bridge.example.com/ws?role=phone&room=IMRAN1&token=sec",
            RemoteHandProtocol.buildPhoneWsUrl("https://bridge.example.com", "imran1", "sec")
        )
        assertEquals(
            "ws://192.168.1.5:8787/ws?role=phone&room=ROOM9",
            RemoteHandProtocol.buildPhoneWsUrl("ws://192.168.1.5:8787/", "room9", "")
        )

        val cmdMsg = RemoteHandProtocol.parseBridgeMessage(
            """{"type":"exec_tool","callId":"t1","name":"tap_at","args":{"x":500,"y":600}}"""
        )
        assertTrue(cmdMsg is RemoteHandProtocol.BridgeMessage.ExecuteTool)
        val exec = cmdMsg as RemoteHandProtocol.BridgeMessage.ExecuteTool
        assertEquals("t1", exec.command.callId)
        assertEquals("tap_at", exec.command.toolName)
        assertEquals(500, exec.command.args.getInt("x"))
    }

    @Test
    fun performsRealRfc6455HandshakeAndMaskedRoundTrip() {
        val server = ServerSocket(0)
        val port = server.localPort
        val receivedFromClient = AtomicReference<String>()
        val serverThread = Thread {
            server.use { ss ->
                ss.accept().use { sock ->
                    val input = sock.getInputStream()
                    val out = sock.getOutputStream()
                    val hdrBuf = ByteArrayOutputStream()
                    while (true) {
                        val b = input.read()
                        if (b == -1) return@use
                        hdrBuf.write(b)
                        val s = hdrBuf.toString(StandardCharsets.ISO_8859_1.name())
                        if (s.endsWith("\r\n\r\n")) break
                    }
                    val headers = hdrBuf.toString(StandardCharsets.ISO_8859_1.name())
                    val key = headers.lineSequence()
                        .first { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }
                        .substringAfter(':').trim()
                    val accept = SimpleWebSocketClient.computeAcceptKey(key)
                    val upgradeResp = "HTTP/1.1 101 Switching Protocols\r\n" +
                        "Upgrade: websocket\r\n" +
                        "Connection: Upgrade\r\n" +
                        "Sec-WebSocket-Accept: $accept\r\n\r\n"
                    out.write(upgradeResp.toByteArray(StandardCharsets.ISO_8859_1))
                    out.flush()

                    // Read single masked text frame from client
                    val b0 = input.read()
                    val b1 = input.read()
                    assertEquals(0x81, b0)
                    assertTrue((b1 and 0x80) != 0) // client frame MUST be masked
                    val len = b1 and 0x7F
                    val mask = ByteArray(4) { input.read().toByte() }
                    val payload = ByteArray(len) { i -> (input.read() xor mask[i and 3].toInt()).toByte() }
                    receivedFromClient.set(String(payload, StandardCharsets.UTF_8))

                    // Echo unmasked text frame back to client
                    val reply = "ACK:$len".toByteArray(StandardCharsets.UTF_8)
                    out.write(byteArrayOf(0x81.toByte(), reply.size.toByte()))
                    out.write(reply)
                    out.flush()
                    Thread.sleep(150)
                }
            }
        }
        serverThread.start()

        val gotReply = AtomicReference<String>()
        val latch = CountDownLatch(1)
        val openLatch = CountDownLatch(1)
        val client = SimpleWebSocketClient(
            url = "ws://127.0.0.1:$port/ws",
            listener = object : SimpleWebSocketClient.Listener {
                override fun onOpen() {
                    openLatch.countDown()
                }

                override fun onText(text: String) {
                    gotReply.set(text)
                    latch.countDown()
                }

                override fun onFailure(error: Throwable) {
                    latch.countDown()
                }
            }
        )
        client.connect()
        assertTrue(openLatch.await(3, TimeUnit.SECONDS))
        assertTrue(client.sendText("ping-hand"))
        assertTrue(latch.await(3, TimeUnit.SECONDS))
        client.close()
        serverThread.join(2000)

        assertEquals("ping-hand", receivedFromClient.get())
        assertNotNull(gotReply.get())
        assertEquals("ACK:9", gotReply.get())
    }
}

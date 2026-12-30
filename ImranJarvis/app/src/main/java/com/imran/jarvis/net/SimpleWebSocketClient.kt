package com.imran.jarvis.net

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Lightweight zero-dependency RFC 6455 WebSocket client (`ws://` and `wss://`) built on
 * standard JDK/Android sockets and `java.util.Base64` (minSdk 26+).
 *
 * - Proper TLS SNI & hostname verification (`HTTPS` endpoint identification algorithm)
 * - Exact byte-level HTTP upgrade parsing so buffered readers never swallow early WS frames
 * - Mandatory RFC 6455 client masking, fragmented frame reassembly, ping/pong, close handshake
 * - Synchronized writes for concurrent audio/video/tool-response streaming
 */
class SimpleWebSocketClient(
    private val url: String,
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val connectTimeoutMs: Int = 12_000,
    private val listener: Listener
) {
    interface Listener {
        fun onOpen()
        fun onText(text: String)
        fun onBinary(bytes: ByteArray) {}
        fun onClosing(code: Int, reason: String) {}
        fun onClosed(code: Int, reason: String) {}
        fun onFailure(error: Throwable)
    }

    private val random = SecureRandom()
    private val writeLock = Any()
    private val closed = AtomicBoolean(false)
    private val opened = AtomicBoolean(false)

    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var output: OutputStream? = null
    @Volatile
    private var readerThread: Thread? = null

    fun isOpen(): Boolean = opened.get() && !closed.get()

    fun connect() {
        val thread = Thread({ runConnectionLoop() }, "jarvis-ws-reader").apply {
            isDaemon = true
        }
        readerThread = thread
        thread.start()
    }

    fun sendText(text: String): Boolean {
        val payload = text.toByteArray(StandardCharsets.UTF_8)
        return sendFrame(OPCODE_TEXT, payload)
    }

    fun sendBinary(bytes: ByteArray): Boolean {
        return sendFrame(OPCODE_BINARY, bytes)
    }

    fun close(code: Int = 1000, reason: String = "bye") {
        if (!closed.compareAndSet(false, true)) return
        if (opened.get()) {
            val reasonBytes = reason.toByteArray(StandardCharsets.UTF_8)
            val payload = ByteArray(2 + reasonBytes.size)
            payload[0] = ((code ushr 8) and 0xFF).toByte()
            payload[1] = (code and 0xFF).toByte()
            System.arraycopy(reasonBytes, 0, payload, 2, reasonBytes.size)
            runCatching { writeMaskedFrame(OPCODE_CLOSE, payload) }
        }
        runCatching { socket?.close() }
        listener.onClosed(code, reason)
    }

    private fun runConnectionLoop() {
        var input: InputStream? = null
        try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase() ?: error("Invalid WebSocket URL scheme")
            val secure = when (scheme) {
                "wss" -> true
                "ws" -> false
                else -> error("Unsupported scheme: $scheme")
            }
            val host = uri.host ?: error("Missing WebSocket host")
            val port = if (uri.port > 0) uri.port else if (secure) 443 else 80
            val rawPath = uri.rawPath.orEmpty().ifEmpty { "/" }
            val pathWithQuery = if (!uri.rawQuery.isNullOrEmpty()) "$rawPath?${uri.rawQuery}" else rawPath
            val hostHeader = if ((secure && port == 443) || (!secure && port == 80)) host else "$host:$port"

            val plainSocket = Socket()
            plainSocket.tcpNoDelay = true
            plainSocket.connect(InetSocketAddress(host, port), connectTimeoutMs)

            val activeSocket: Socket = if (secure) {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val sslSocket = factory.createSocket(plainSocket, host, port, true) as SSLSocket
                val params: SSLParameters = sslSocket.sslParameters
                params.endpointIdentificationAlgorithm = "HTTPS"
                sslSocket.sslParameters = params
                sslSocket.startHandshake()
                sslSocket
            } else {
                plainSocket
            }

            if (closed.get()) {
                runCatching { activeSocket.close() }
                return
            }

            socket = activeSocket
            input = activeSocket.getInputStream()
            val out = activeSocket.getOutputStream()
            output = out

            val wsKeyBytes = ByteArray(16).also { random.nextBytes(it) }
            val wsKey = Base64.getEncoder().encodeToString(wsKeyBytes)
            val req = buildString {
                append("GET ").append(pathWithQuery).append(" HTTP/1.1\r\n")
                append("Host: ").append(hostHeader).append("\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
                extraHeaders.forEach { (k, v) ->
                    append(k).append(": ").append(v).append("\r\n")
                }
                append("\r\n")
            }
            out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()

            val headerText = readHttpResponseHeaders(input)
            val statusLine = headerText.lineSequence().firstOrNull().orEmpty()
            if (!statusLine.contains(" 101")) {
                error("WebSocket upgrade failed: $statusLine")
            }
            val expectedAccept = computeAcceptKey(wsKey)
            val acceptLine = headerText.lineSequence()
                .firstOrNull { it.startsWith("sec-websocket-accept:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
            if (acceptLine != expectedAccept) {
                error("Invalid Sec-WebSocket-Accept header")
            }

            opened.set(true)
            listener.onOpen()

            readFramesLoop(input)
        } catch (err: Throwable) {
            if (!closed.getAndSet(true)) {
                runCatching { socket?.close() }
                listener.onFailure(err)
            }
        } finally {
            runCatching { input?.close() }
            runCatching { socket?.close() }
        }
    }

    private fun readFramesLoop(input: InputStream) {
        var fragOpcode = 0
        val fragBuffer = ByteArrayOutputStream()

        while (!closed.get()) {
            val b0 = input.read()
            if (b0 == -1) {
                if (!closed.getAndSet(true)) {
                    listener.onClosed(1006, "Connection closed by server")
                }
                return
            }
            val b1 = input.read()
            if (b1 == -1) throw EOFException("Unexpected EOF reading frame header")

            val fin = (b0 and 0x80) != 0
            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            var length = (b1 and 0x7F).toLong()

            if (length == 126L) {
                val hi = readByteOrEof(input)
                val lo = readByteOrEof(input)
                length = ((hi shl 8) or lo).toLong()
            } else if (length == 127L) {
                var ext = 0L
                repeat(8) {
                    ext = (ext shl 8) or readByteOrEof(input).toLong()
                }
                length = ext
            }

            if (length < 0 || length > MAX_FRAME_BYTES) {
                error("WebSocket frame too large: $length bytes")
            }

            val maskKey = if (masked) readExact(input, 4) else null
            val payload = readExact(input, length.toInt())
            if (maskKey != null) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                }
            }

            when (opcode) {
                OPCODE_PING -> {
                    sendFrame(OPCODE_PONG, payload)
                }
                OPCODE_PONG -> {
                    // Heartbeat ack
                }
                OPCODE_CLOSE -> {
                    val code = if (payload.size >= 2) {
                        ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                    } else 1000
                    val reason = if (payload.size > 2) {
                        String(payload, 2, payload.size - 2, StandardCharsets.UTF_8)
                    } else ""
                    if (!closed.getAndSet(true)) {
                        listener.onClosing(code, reason)
                        runCatching { writeMaskedFrame(OPCODE_CLOSE, payload.copyOf(minOf(payload.size, 2))) }
                        runCatching { socket?.close() }
                        listener.onClosed(code, reason)
                    }
                    return
                }
                OPCODE_CONTINUATION -> {
                    fragBuffer.write(payload)
                    if (fin) {
                        val full = fragBuffer.toByteArray()
                        fragBuffer.reset()
                        dispatchMessage(fragOpcode, full)
                        fragOpcode = 0
                    }
                }
                OPCODE_TEXT, OPCODE_BINARY -> {
                    if (fin) {
                        dispatchMessage(opcode, payload)
                    } else {
                        fragOpcode = opcode
                        fragBuffer.reset()
                        fragBuffer.write(payload)
                    }
                }
                else -> {
                    // Ignore unrecognized non-critical opcodes
                }
            }
        }
    }

    private fun dispatchMessage(opcode: Int, payload: ByteArray) {
        when (opcode) {
            OPCODE_TEXT -> listener.onText(String(payload, StandardCharsets.UTF_8))
            OPCODE_BINARY -> listener.onBinary(payload)
        }
    }

    private fun sendFrame(opcode: Int, payload: ByteArray): Boolean {
        if (closed.get() || !opened.get()) return false
        return try {
            writeMaskedFrame(opcode, payload)
            true
        } catch (err: Throwable) {
            if (!closed.getAndSet(true)) {
                runCatching { socket?.close() }
                listener.onFailure(err)
            }
            false
        }
    }

    private fun writeMaskedFrame(opcode: Int, payload: ByteArray) {
        val out = output ?: return
        val mask = ByteArray(4).also { random.nextBytes(it) }
        val len = payload.size
        val headerSize = when {
            len <= 125 -> 2
            len <= 65_535 -> 4
            else -> 10
        }
        val frame = ByteArray(headerSize + 4 + len)
        frame[0] = (0x80 or (opcode and 0x0F)).toByte()
        var pos = 2
        when {
            len <= 125 -> {
                frame[1] = (0x80 or len).toByte()
            }
            len <= 65_535 -> {
                frame[1] = (0x80 or 126).toByte()
                frame[2] = ((len ushr 8) and 0xFF).toByte()
                frame[3] = (len and 0xFF).toByte()
                pos = 4
            }
            else -> {
                frame[1] = (0x80 or 127).toByte()
                val l = len.toLong()
                for (i in 0 until 8) {
                    frame[2 + i] = ((l ushr ((7 - i) * 8)) and 0xFF).toByte()
                }
                pos = 10
            }
        }
        System.arraycopy(mask, 0, frame, pos, 4)
        pos += 4
        for (i in 0 until len) {
            frame[pos + i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
        }
        synchronized(writeLock) {
            out.write(frame)
            out.flush()
        }
    }

    private fun readHttpResponseHeaders(input: InputStream): String {
        val buf = ByteArrayOutputStream()
        var matched = 0
        val term = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (buf.size() < 16_384) {
            val b = input.read()
            if (b == -1) throw EOFException("Server closed connection during WebSocket handshake")
            buf.write(b)
            if (b.toByte() == term[matched]) {
                matched++
                if (matched == term.size) {
                    return String(buf.toByteArray(), StandardCharsets.ISO_8859_1)
                }
            } else {
                matched = if (b.toByte() == term[0]) 1 else 0
            }
        }
        error("HTTP upgrade headers too large")
    }

    private fun readByteOrEof(input: InputStream): Int {
        val b = input.read()
        if (b == -1) throw EOFException("Unexpected EOF in WebSocket frame")
        return b
    }

    private fun readExact(input: InputStream, size: Int): ByteArray {
        val out = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val n = input.read(out, offset, size - offset)
            if (n == -1) throw EOFException("Unexpected EOF reading $size bytes (got $offset)")
            offset += n
        }
        return out
    }

    companion object {
        private const val OPCODE_CONTINUATION = 0x0
        private const val OPCODE_TEXT = 0x1
        private const val OPCODE_BINARY = 0x2
        private const val OPCODE_CLOSE = 0x8
        private const val OPCODE_PING = 0x9
        private const val OPCODE_PONG = 0xA
        private const val MAX_FRAME_BYTES = 8 * 1024 * 1024

        fun computeAcceptKey(clientKey: String): String {
            val sha1 = MessageDigest.getInstance("SHA-1")
            val digest = sha1.digest((clientKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B05").toByteArray(StandardCharsets.ISO_8859_1))
            return Base64.getEncoder().encodeToString(digest)
        }
    }
}

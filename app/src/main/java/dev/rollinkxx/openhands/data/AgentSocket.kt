package dev.rollinkxx.openhands.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Where the agent-server event socket lives, derived from the conversation_url the Cloud API returns. */
data class AgentSocketTarget(
    val host: String,
    val port: Int,
    val path: String,
    val secure: Boolean,
)

/**
 * Builds the agent-server event socket target: `<base>/sockets/events/{conversation_id}`.
 * The session key is NOT part of the URL; it is sent in the first frame (so it stays out of logs).
 */
fun agentSocketTarget(conversationUrl: String, conversationId: String): AgentSocketTarget {
    val uri = try {
        URI(conversationUrl.trim())
    } catch (e: Exception) {
        throw IllegalArgumentException("Alamat agent server tidak valid.")
    }
    val scheme = uri.scheme?.lowercase().orEmpty()
    val secure = scheme == "https" || scheme == "wss"
    require(secure || scheme == "http" || scheme == "ws") { "Alamat agent server harus http(s)." }
    val host = uri.host?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("Host agent server kosong.")
    val port = if (uri.port > 0) uri.port else if (secure) 443 else 80
    val rawPath = uri.rawPath.orEmpty()
    val marker = "/api/conversations/"
    val basePath = if (rawPath.contains(marker)) rawPath.substringBefore(marker).trimEnd('/') else ""
    val id = conversationId.ifBlank { rawPath.substringAfterLast('/') }
    val encoded = URLEncoder.encode(id, "UTF-8").replace("+", "%20")
    return AgentSocketTarget(host, port, "$basePath/sockets/events/$encoded", secure)
}

/** Minimal RFC 6455 client framing. Kept separate from the socket so it can be unit-tested on the JVM. */
object WebSocketCodec {
    private const val GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

    fun acceptKey(clientKey: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest((clientKey + GUID).toByteArray(Charsets.US_ASCII))
        return Base64.getEncoder().encodeToString(digest)
    }

    /** Encodes one frame. Client frames must be masked ([mask] = true); server frames are not. */
    fun encodeFrame(opcode: Int, payload: ByteArray, mask: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 14)
        out.write(0x80 or (opcode and 0x0F))
        val maskBit = if (mask) 0x80 else 0
        when {
            payload.size < 126 -> out.write(maskBit or payload.size)
            payload.size <= 0xFFFF -> {
                out.write(maskBit or 126)
                out.write((payload.size ushr 8) and 0xFF)
                out.write(payload.size and 0xFF)
            }
            else -> {
                out.write(maskBit or 127)
                var len = payload.size.toLong()
                val bytes = ByteArray(8)
                for (i in 7 downTo 0) {
                    bytes[i] = (len and 0xFF).toByte()
                    len = len ushr 8
                }
                out.write(bytes)
            }
        }
        if (mask) {
            val key = ByteArray(4)
            SecureRandom().nextBytes(key)
            out.write(key)
            for (i in payload.indices) out.write((payload[i].toInt() xor key[i % 4].toInt()) and 0xFF)
        } else {
            out.write(payload)
        }
        return out.toByteArray()
    }

    fun encodeText(text: String): ByteArray = encodeFrame(0x1, text.toByteArray(Charsets.UTF_8), mask = true)
    fun encodePing(payload: ByteArray = ByteArray(0)): ByteArray = encodeFrame(0x9, payload, mask = true)
    fun encodePong(payload: ByteArray = ByteArray(0)): ByteArray = encodeFrame(0xA, payload, mask = true)
    fun encodeClose(code: Int = 1000): ByteArray =
        encodeFrame(0x8, byteArrayOf(((code ushr 8) and 0xFF).toByte(), (code and 0xFF).toByte()), mask = true)

    data class Frame(val fin: Boolean, val opcode: Int, val payload: ByteArray)

    @Throws(java.io.IOException::class)
    fun readFrame(input: InputStream): Frame {
        val b0 = input.read()
        if (b0 < 0) throw java.io.EOFException("Koneksi ditutup server.")
        val b1 = input.read()
        if (b1 < 0) throw java.io.EOFException("Koneksi ditutup server.")
        val fin = (b0 and 0x80) != 0
        val opcode = b0 and 0x0F
        val masked = (b1 and 0x80) != 0
        var length = (b1 and 0x7F).toLong()
        if (length == 126L) {
            length = ((readByte(input) shl 8) or readByte(input)).toLong()
        } else if (length == 127L) {
            length = 0
            repeat(8) { length = (length shl 8) or readByte(input).toLong() }
        }
        if (length < 0 || length > 16L * 1024 * 1024) throw java.io.IOException("Bingkai WebSocket terlalu besar.")
        val maskKey = if (masked) ByteArray(4) { readByte(input).toByte() } else null
        val payload = ByteArray(length.toInt())
        var read = 0
        while (read < payload.size) {
            val n = input.read(payload, read, payload.size - read)
            if (n < 0) throw java.io.EOFException("Koneksi ditutup server.")
            read += n
        }
        if (maskKey != null) {
            for (i in payload.indices) payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
        }
        return Frame(fin, opcode, payload)
    }

    private fun readByte(input: InputStream): Int {
        val b = input.read()
        if (b < 0) throw java.io.EOFException("Koneksi ditutup server.")
        return b
    }
}

/** One open agent-server event socket. Use [open] to connect and authenticate the upgrade. */
class AgentSocket private constructor(
    private val socket: Socket,
    private val input: BufferedInputStream,
    private val output: OutputStream,
) {
    fun sendText(text: String) = send(WebSocketCodec.encodeText(text))
    fun sendPong(payload: ByteArray) = send(WebSocketCodec.encodePong(payload))
    fun sendPing() = send(WebSocketCodec.encodePing())

    private fun send(bytes: ByteArray) {
        synchronized(output) {
            output.write(bytes)
            output.flush()
        }
    }

    fun readFrame(): WebSocketCodec.Frame = WebSocketCodec.readFrame(input)

    fun close() {
        runCatching { send(WebSocketCodec.encodeClose()) }
        runCatching { socket.close() }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 25_000

        fun open(conversationUrl: String, conversationId: String): AgentSocket {
            val target = agentSocketTarget(conversationUrl, conversationId)
            val socket: Socket = if (target.secure) {
                val ssl = SSLSocketFactory.getDefault().createSocket() as SSLSocket
                ssl.connect(InetSocketAddress(target.host, target.port), CONNECT_TIMEOUT_MS)
                ssl.soTimeout = READ_TIMEOUT_MS
                ssl.startHandshake()
                ssl
            } else {
                Socket().apply {
                    connect(InetSocketAddress(target.host, target.port), CONNECT_TIMEOUT_MS)
                    soTimeout = READ_TIMEOUT_MS
                }
            }
            val output = socket.getOutputStream()
            val input = BufferedInputStream(socket.getInputStream())
            try {
                val keyBytes = ByteArray(16)
                SecureRandom().nextBytes(keyBytes)
                val key = Base64.getEncoder().encodeToString(keyBytes)
                val hostHeader = if ((target.secure && target.port == 443) || (!target.secure && target.port == 80)) {
                    target.host
                } else {
                    "${target.host}:${target.port}"
                }
                val request = "GET ${target.path} HTTP/1.1\r\n" +
                    "Host: $hostHeader\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $key\r\n" +
                    "Sec-WebSocket-Version: 13\r\n\r\n"
                output.write(request.toByteArray(Charsets.US_ASCII))
                output.flush()
                val headers = readHeaders(input)
                val status = headers.firstOrNull().orEmpty()
                if (!status.contains(" 101 ")) {
                    throw java.io.IOException("Server menolak koneksi langsung: ${status.take(80)}")
                }
                val accept = headers.drop(1)
                    .firstOrNull { it.substringBefore(':').trim().equals("sec-websocket-accept", ignoreCase = true) }
                    ?.substringAfter(':')?.trim().orEmpty()
                if (accept != WebSocketCodec.acceptKey(key)) {
                    throw java.io.IOException("Balasan WebSocket tidak valid.")
                }
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
            return AgentSocket(socket, input, output)
        }

        private fun readHeaders(input: InputStream): List<String> {
            val out = ArrayList<String>()
            val current = ByteArrayOutputStream()
            var matched = 0
            val end = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
            while (true) {
                val b = input.read()
                if (b < 0) throw java.io.IOException("Koneksi ditutup saat jabat tangan.")
                current.write(b)
                if (current.size() > 16 * 1024) throw java.io.IOException("Header WebSocket terlalu panjang.")
                if (b.toByte() == end[matched]) {
                    matched++
                    if (matched == 4) {
                        val lines = current.toString("ISO-8859-1").split("\r\n")
                        out.addAll(lines.filter { it.isNotBlank() })
                        return out
                    }
                } else {
                    matched = if (b.toByte() == end[0]) 1 else 0
                }
            }
        }
    }
}

sealed interface AgentStreamMessage {
    data object Connected : AgentStreamMessage
    data class Event(val event: JSONObject) : AgentStreamMessage
    data class Closed(val code: Int, val reason: String) : AgentStreamMessage
}

/** The socket refused the session key. Reconnecting with the same key will not help. */
class AgentStreamAuthException(message: String) : Exception(message)

/**
 * Streams events from the agent server while the chat is open.
 *
 * Auth is the first frame (`{"type":"auth","session_api_key":...}`), so the key never appears in a
 * URL or proxy log. Frames are the same event objects the Cloud events endpoint returns (they carry
 * `kind`, `timestamp`, `llm_message`, ...), so the chat can merge them by id without translation.
 */
fun agentEventStream(
    conversationUrl: String,
    conversationId: String,
    sessionApiKey: String,
): Flow<AgentStreamMessage> = flow {
    val socket = AgentSocket.open(conversationUrl, conversationId)
    // Closing the socket on cancellation has to happen immediately: a blocking read would otherwise
    // keep the coroutine alive until the next read timeout (or until the server closes).
    val closer = CoroutineScope(currentCoroutineContext()).launch {
        try {
            awaitCancellation()
        } finally {
            runCatching { socket.close() }
        }
    }
    try {
        socket.sendText(
            JSONObject().put("type", "auth").put("session_api_key", sessionApiKey).toString(),
        )
        emit(AgentStreamMessage.Connected)
        val fragments = ByteArrayOutputStream()
        var fragmentOpcode = 0
        while (currentCoroutineContext().isActive) {
            val frame = try {
                socket.readFrame()
            } catch (_: SocketTimeoutException) {
                socket.sendPing()
                continue
            } catch (e: java.io.IOException) {
                // Our own cancellation closes the socket under the blocking read. That is not an
                // error; a server-side EOF is a normal disconnect that the caller may reconnect.
                if (!currentCoroutineContext().isActive) throw CancellationException()
                emit(AgentStreamMessage.Closed(1006, e.message.orEmpty()))
                break
            }
            when (frame.opcode) {
                0x1, 0x2 -> {
                    fragments.reset()
                    fragments.write(frame.payload)
                    fragmentOpcode = frame.opcode
                    if (frame.fin) {
                        if (fragmentOpcode == 0x1) emitText(fragments.toString("UTF-8"))
                        fragments.reset()
                        fragmentOpcode = 0
                    }
                }
                0x0 -> {
                    fragments.write(frame.payload)
                    if (frame.fin) {
                        if (fragmentOpcode == 0x1) emitText(fragments.toString("UTF-8"))
                        fragments.reset()
                        fragmentOpcode = 0
                    }
                }
                0x8 -> {
                    val code = if (frame.payload.size >= 2) {
                        ((frame.payload[0].toInt() and 0xFF) shl 8) or (frame.payload[1].toInt() and 0xFF)
                    } else {
                        1000
                    }
                    val reason = if (frame.payload.size > 2) String(frame.payload, 2, frame.payload.size - 2, Charsets.UTF_8) else ""
                    emit(AgentStreamMessage.Closed(code, reason))
                    if (code == 4001 || code == 4004) {
                        throw AgentStreamAuthException("Sesi agen ditolak ($code).")
                    }
                    break
                }
                0x9 -> socket.sendPong(frame.payload)
                0xA -> Unit
            }
        }
    } finally {
        closer.cancel()
        socket.close()
    }
}.flowOn(Dispatchers.IO)

private suspend fun kotlinx.coroutines.flow.FlowCollector<AgentStreamMessage>.emitText(text: String) {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed[0] != '{') return
    val json = try {
        JSONObject(trimmed)
    } catch (_: Exception) {
        return
    }
    emit(AgentStreamMessage.Event(json))
}

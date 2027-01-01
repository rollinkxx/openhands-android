package dev.rollinkxx.openhands.data

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.util.Base64
import kotlin.concurrent.thread

class WebSocketCodecTest {
    @Test
    fun acceptKeyMatchesTheRfcExample() {
        assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", WebSocketCodec.acceptKey("dGhlIHNhbXBsZSBub25jZQ=="))
    }

    @Test
    fun clientTextFrameIsMaskedAndReadsBack() {
        val text = "halo agen \u2713"
        val bytes = WebSocketCodec.encodeText(text)
        assertTrue("frame klien wajib masked", (bytes[1].toInt() and 0x80) != 0)
        val frame = WebSocketCodec.readFrame(ByteArrayInputStream(bytes))
        assertTrue(frame.fin)
        assertEquals(0x1, frame.opcode)
        assertEquals(text, String(frame.payload, Charsets.UTF_8))
    }

    @Test
    fun extendedLengthsRoundTrip() {
        val medium = "a".repeat(300)
        val large = "b".repeat(70_000)
        for (text in listOf(medium, large)) {
            val frame = WebSocketCodec.readFrame(ByteArrayInputStream(WebSocketCodec.encodeText(text)))
            assertEquals(text, String(frame.payload, Charsets.UTF_8))
        }
    }

    @Test
    fun serverFrameIsAcceptedUnmaskedAndMasked() {
        val payload = """{"kind":"MessageEvent"}""".toByteArray()
        val unmasked = WebSocketCodec.encodeFrame(0x1, payload, mask = false)
        assertFalse((unmasked[1].toInt() and 0x80) != 0)
        val frame = WebSocketCodec.readFrame(ByteArrayInputStream(unmasked))
        assertEquals("""{"kind":"MessageEvent"}""", String(frame.payload, Charsets.UTF_8))
        val masked = WebSocketCodec.encodeFrame(0x1, payload, mask = true)
        assertEquals("""{"kind":"MessageEvent"}""", String(WebSocketCodec.readFrame(ByteArrayInputStream(masked)).payload, Charsets.UTF_8))
    }

    @Test
    fun targetIsBuiltFromConversationUrlWithoutTheKey() {
        val target = agentSocketTarget("https://agent.example.com/api/conversations/abc-123", "abc-123")
        assertEquals("agent.example.com", target.host)
        assertEquals(443, target.port)
        assertTrue(target.secure)
        assertEquals("/sockets/events/abc-123", target.path)
        assertFalse(target.path.contains("key"))

        val prefixed = agentSocketTarget("https://example.com/prefix/api/conversations/abc", "abc")
        assertEquals("/prefix/sockets/events/abc", prefixed.path)
        val local = agentSocketTarget("http://127.0.0.1:8080/api/conversations/abc", "abc")
        assertEquals(8080, local.port)
        assertFalse(local.secure)
    }

    @Test
    fun streamAuthenticatesInTheFirstFrameAndEmitsServerEvents() = runBlocking {
        val server = ServerSocket(0)
        val receivedAuth = java.util.concurrent.atomic.AtomicReference<String>()
        val serverThread = thread(isDaemon = true) {
            server.accept().use { socket ->
                val input = BufferedInputStream(socket.getInputStream())
                val out = socket.getOutputStream()
                val request = ByteArrayOutputStream()
                var matched = 0
                while (matched < 4) {
                    val b = input.read()
                    if (b < 0) return@use
                    request.write(b)
                    matched = when {
                        b.toByte() == '\r'.code.toByte() && (matched == 0 || matched == 2) -> matched + 1
                        b.toByte() == '\n'.code.toByte() && (matched == 1 || matched == 3) -> matched + 1
                        else -> if (b.toByte() == '\r'.code.toByte()) 1 else 0
                    }
                }
                val lines = request.toString("ISO-8859-1").split("\r\n")
                val key = lines.first { it.lowercase().startsWith("sec-websocket-key:") }
                    .substringAfter(':').trim()
                val response = "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: ${WebSocketCodec.acceptKey(key)}\r\n\r\n"
                out.write(response.toByteArray())
                out.flush()
                val authFrame = WebSocketCodec.readFrame(input)
                receivedAuth.set(String(authFrame.payload, Charsets.UTF_8))
                val event = JSONObject()
                    .put("id", "e1")
                    .put("kind", "MessageEvent")
                    .put("timestamp", "2027-01-01T00:00:00Z")
                    .put("llm_message", JSONObject().put("role", "assistant").put("content", org.json.JSONArray().put(JSONObject().put("type", "text").put("text", "hai"))))
                    .toString()
                out.write(WebSocketCodec.encodeFrame(0x1, event.toByteArray(), mask = false))
                out.flush()
                // Keep the socket open until the client cancels the flow.
                try { Thread.sleep(5_000) } catch (_: InterruptedException) { }
            }
        }
        try {
            val messages = withTimeout(10_000) {
                agentEventStream(
                    "http://127.0.0.1:${server.localPort}/api/conversations/conv1",
                    "conv1",
                    "rahasia-sesi",
                ).take(2).toList()
            }
            assertEquals(AgentStreamMessage.Connected, messages[0])
            val event = (messages[1] as AgentStreamMessage.Event).event
            assertEquals("MessageEvent", event.optString("kind"))
            assertEquals("hai", event.optJSONObject("llm_message").optJSONArray("content").optJSONObject(0).optString("text"))
            assertTrue(receivedAuth.get().contains("rahasia-sesi"))
            assertTrue(JSONObject(receivedAuth.get()).optString("type") == "auth")
        } finally {
            server.close()
            serverThread.interrupt()
        }
    }
}

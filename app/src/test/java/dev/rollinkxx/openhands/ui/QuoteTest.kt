package dev.rollinkxx.openhands.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteTest {
    @Test
    fun everyLineIsQuotedIncludingBlankOnes() {
        assertEquals("> satu\n>\n> dua\n\n", quoteForComposer("satu\n\ndua"))
    }

    @Test
    fun emptyTextQuotesNothing() {
        assertEquals("", quoteForComposer("  \n "))
        assertEquals("isi", appendQuote("isi", ""))
    }

    @Test
    fun longTextIsCutOnceWithEllipsis() {
        val quoted = quoteForComposer("x".repeat(QUOTE_MAX_CHARS + 100))
        assertEquals("> " + "x".repeat(QUOTE_MAX_CHARS) + "\u2026\n\n", quoted)
    }

    @Test
    fun quoteGoesInFrontOfExistingTyping() {
        assertEquals("> konteks\n\nlanjutkan", appendQuote("  lanjutkan", "> konteks\n\n"))
    }

    @Test
    fun onlyRenderableKindsComeFromTheStream() {
        assertTrue(isStreamRenderableEvent(JSONObject().put("kind", "MessageEvent")))
        assertTrue(isStreamRenderableEvent(JSONObject().put("kind", "ObservationEvent")))
        assertFalse(isStreamRenderableEvent(JSONObject().put("kind", "StreamingDeltaEvent")))
        assertFalse(isStreamRenderableEvent(JSONObject().put("kind", "ConversationStateUpdateEvent")))
        assertFalse(isStreamRenderableEvent(JSONObject()))
    }
}

package dev.rollinkxx.openhands.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the draft store's pure half: the JSON shape, the caps and the corrupt-value behaviour.
 * The `SharedPreferences` half is exercised on a device; this half is what can regress silently.
 */
class DraftsTest {
    @Test
    fun aSavedDraftComesBackVerbatim() {
        val raw = encodeDrafts(mapOf("conv1" to "setengah pesan"))
        assertEquals("setengah pesan", decodeDrafts(raw)["conv1"])
    }

    @Test
    fun twoConversationsDoNotOverwriteEachOther() {
        val decoded = decodeDrafts(encodeDrafts(mapOf("conv1" to "satu", "conv2" to "dua")))

        assertEquals("satu", decoded["conv1"])
        assertEquals("dua", decoded["conv2"])
    }

    @Test
    fun blankDraftsAreNotStored() {
        val decoded = decodeDrafts(encodeDrafts(mapOf("conv1" to "isi", "conv2" to "   ")))

        assertTrue(decoded.containsKey("conv1"))
        assertFalse(decoded.containsKey("conv2"))
    }

    @Test
    fun theDraftCountIsBounded() {
        val many = (1..MAX_DRAFTS + 5).associate { "conv$it" to "isi $it" }
        val decoded = decodeDrafts(encodeDrafts(many))

        assertEquals(MAX_DRAFTS, decoded.size)
        // The newest entries are the ones kept.
        assertTrue(decoded.containsKey("conv${MAX_DRAFTS + 5}"))
        assertFalse(decoded.containsKey("conv1"))
    }

    @Test
    fun aDraftIsCappedAtTheCharacterLimit() {
        val long = "x".repeat(MAX_DRAFT_CHARS + 500)
        val decoded = decodeDrafts(encodeDrafts(mapOf("conv1" to long)))

        assertEquals(MAX_DRAFT_CHARS, decoded.getValue("conv1").length)
    }

    @Test
    fun aCorruptValueYieldsNoDraftsInsteadOfThrowing() {
        // A broken preference must never stop the chat from opening.
        assertTrue(decodeDrafts("{bukan json").isEmpty())
        assertTrue(decodeDrafts("").isEmpty())
    }
}

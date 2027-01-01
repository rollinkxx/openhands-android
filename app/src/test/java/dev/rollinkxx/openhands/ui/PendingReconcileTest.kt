package dev.rollinkxx.openhands.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the rule that decides when a queued message stops being "queued".
 *
 * The user's report: leaving the chat and coming back made a queued message disappear. The queue is
 * now stored, so the opposite risk appears — a row that is never removed and leaves a stale
 * "Antre N/10" behind. These cases pin both directions.
 */
class PendingReconcileTest {
    private fun row(id: Long, text: String, baseline: Int = 0) = PendingItem(id, text, baseline)

    @Test
    fun aRowStaysWhileItsMessageHasNotArrived() {
        val done = deliveredPendingIds(listOf(row(1, "halo")), userTexts = emptyList())
        assertTrue(done.isEmpty())
    }

    @Test
    fun aRowIsDroppedOnceItsMessageArrives() {
        val done = deliveredPendingIds(listOf(row(1, "halo")), userTexts = listOf("halo"))
        assertEquals(listOf(1L), done)
    }

    @Test
    fun theSameTextSentTwiceKeepsOneRowQueued() {
        // Two rows for the same text, but only one delivery: exactly one row must go away.
        val queued = listOf(row(1, "halo", baseline = 0), row(2, "halo", baseline = 1))

        val done = deliveredPendingIds(queued, userTexts = listOf("halo"))

        assertEquals(listOf(1L), done)
    }

    @Test
    fun bothRowsGoWhenBothMessagesArrive() {
        val queued = listOf(row(1, "halo", baseline = 0), row(2, "halo", baseline = 1))

        val done = deliveredPendingIds(queued, userTexts = listOf("halo", "halo"))

        assertEquals(listOf(1L, 2L), done)
    }

    @Test
    fun olderMessagesWithTheSameTextDoNotCount() {
        // The baseline covers what was already there when the row was queued.
        val done = deliveredPendingIds(listOf(row(1, "ok", baseline = 3)), userTexts = List(3) { "ok" })
        assertTrue(done.isEmpty())
    }

    @Test
    fun otherMessagesDoNotAffectTheDecision() {
        val done = deliveredPendingIds(
            listOf(row(1, "halo")),
            userTexts = listOf("pesan lain", "halo juga"),
        )
        assertTrue(done.isEmpty())
    }

    @Test
    fun anEmptyQueueIsCheap() {
        assertTrue(deliveredPendingIds(emptyList(), listOf("apa saja")).isEmpty())
    }
}

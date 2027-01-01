package dev.rollinkxx.openhands.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules that decide when the chat follows the newest row and how often it re-reads events. */
class ChatLogicTest {

    private fun entry(id: String) = ChatEntry(id, EntryKind.AGENT, null, id)

    private fun atBottom(
        totalItems: Int,
        lastVisibleIndex: Int?,
        lastVisibleOffset: Int = 0,
        lastVisibleSize: Int = 0,
        viewportEndOffset: Int = 1000,
        endInsetPx: Int = 0,
        slack: Int = BOTTOM_SLACK_PX,
    ) = isAtBottom(
        totalItems = totalItems,
        lastVisibleIndex = lastVisibleIndex,
        lastVisibleOffset = lastVisibleOffset,
        lastVisibleSize = lastVisibleSize,
        viewportEndOffset = viewportEndOffset,
        endInsetPx = endInsetPx,
        slack = slack,
    )

    @Test
    fun cadenceIsOneSecondWhileTheAgentRuns() {
        assertEquals(1000L, refreshIntervalMs(running = true, newEvents = false, msSinceSend = 60_000, foreground = true))
    }

    @Test
    fun idleCadenceStaysUnderTwoSeconds() {
        // Five seconds left a new message off screen long after the server already had it.
        val idle = refreshIntervalMs(running = false, newEvents = false, msSinceSend = 60_000, foreground = true)
        assertTrue("jeda idle $idle ms", idle <= 2000L)
        assertTrue(idle > refreshIntervalMs(running = true, newEvents = false, msSinceSend = 60_000, foreground = true))
    }

    @Test
    fun cadenceTableIsExact() {
        // Every combination, so a change to the priority order cannot pass silently.
        fun ms(running: Boolean, newEvents: Boolean, sinceSend: Long, foreground: Boolean) =
            refreshIntervalMs(running, newEvents, sinceSend, foreground)

        assertEquals(REFRESH_STREAM_MS, ms(running = false, newEvents = true, sinceSend = 60_000, foreground = true))
        assertEquals(REFRESH_STREAM_MS, ms(running = true, newEvents = true, sinceSend = 60_000, foreground = true))
        assertEquals(REFRESH_STREAM_MS, ms(running = false, newEvents = false, sinceSend = 0, foreground = true))
        assertEquals(REFRESH_STREAM_MS, ms(running = true, newEvents = false, sinceSend = 1, foreground = true))
        assertEquals(REFRESH_RUNNING_MS, ms(running = true, newEvents = false, sinceSend = STREAM_WINDOW_MS, foreground = true))
        assertEquals(REFRESH_IDLE_MS, ms(running = false, newEvents = false, sinceSend = STREAM_WINDOW_MS, foreground = true))
        // Not in the foreground never polls fast: the loop stops instead.
        assertEquals(REFRESH_IDLE_MS, ms(running = true, newEvents = true, sinceSend = 0, foreground = false))
    }

    @Test
    fun fastCadenceIsFasterThanRunningCadence() {
        assertTrue(REFRESH_STREAM_MS < REFRESH_RUNNING_MS)
        assertTrue(REFRESH_RUNNING_MS < REFRESH_IDLE_MS)
    }

    @Test
    fun elapsedTimeCannotMakeTheDelayNegative() {
        // A cycle slower than the interval used to produce a negative delay; it is clamped instead.
        assertEquals(0L, nextDelayMs(REFRESH_STREAM_MS, 5_000))
        assertEquals(100L, nextDelayMs(REFRESH_STREAM_MS, 500))
    }

    @Test
    fun emptyListCountsAsAtTheBottom() {
        assertTrue(atBottom(totalItems = 0, lastVisibleIndex = null))
    }

    @Test
    fun newestRowFullyVisibleIsAtTheBottom() {
        assertTrue(
            atBottom(totalItems = 10, lastVisibleIndex = 9, lastVisibleOffset = 800, lastVisibleSize = 200),
        )
    }

    @Test
    fun newestRowBelowTheViewportIsNotAtTheBottom() {
        assertFalse(
            atBottom(totalItems = 11, lastVisibleIndex = 9, lastVisibleOffset = 800, lastVisibleSize = 200),
        )
    }

    @Test
    fun tallerNewestRowStillBelowTheViewportIsNotAtTheBottom() {
        // The list can still scroll here, so following has to continue.
        assertFalse(
            atBottom(totalItems = 10, lastVisibleIndex = 9, lastVisibleOffset = 900, lastVisibleSize = 400),
        )
    }

    @Test
    fun rowEndingInsideTheSlackIsAtTheBottom() {
        assertTrue(
            atBottom(totalItems = 10, lastVisibleIndex = 9, lastVisibleOffset = 840, lastVisibleSize = 200),
        )
    }

    @Test
    fun rowEndingPastTheSlackIsNotAtTheBottom() {
        assertFalse(
            atBottom(totalItems = 10, lastVisibleIndex = 9, lastVisibleOffset = 900, lastVisibleSize = 200),
        )
    }

    @Test
    fun noVisibleRowIsNotAtTheBottom() {
        assertFalse(atBottom(totalItems = 3, lastVisibleIndex = null))
    }

    @Test
    fun bottomContentPaddingCountsAsNotAtTheBottom() {
        // At the end of the scroll range the last row stops `endInsetPx` above the viewport edge, so
        // content that ends 150 px above that edge is still 150 px away from the end of the range.
        // Ignoring the inset (the old rule) called that "at the bottom" and let a new message pull
        // the list while the user was reading.
        val offset = 650
        val size = 250
        val end = 1000
        assertFalse(
            isAtBottom(10, 9, offset, size, end, endInsetPx = 250, slack = 48),
        )
        assertTrue(
            isAtBottom(10, 9, offset, size, end, endInsetPx = 0, slack = 48),
        )
    }

    @Test
    fun nextDelayNeverGoesNegative() {
        assertEquals(1000L, nextDelayMs(intervalMs = 1500, elapsedMs = 500))
        assertEquals(0L, nextDelayMs(intervalMs = 1500, elapsedMs = 1500))
        assertEquals(0L, nextDelayMs(intervalMs = 1500, elapsedMs = 4000))
    }

    @Test
    fun scrollEndDeltaIsZeroAtTheEndOfTheScrollRange() {
        // scrollToItem already stops at maxOffset = viewportEnd - bottomPadding.
        assertEquals(
            0,
            scrollEndDelta(
                lastRowOffset = 700,
                lastRowSize = 200,
                bottomPaddingPx = 100,
                viewportEndOffset = 1000,
            ),
        )
    }

    @Test
    fun scrollEndDeltaShowsTheEndOfARowTallerThanTheViewport() {
        assertEquals(
            500,
            scrollEndDelta(
                lastRowOffset = 0,
                lastRowSize = 1400,
                bottomPaddingPx = 100,
                viewportEndOffset = 1000,
            ),
        )
    }

    @Test
    fun fileChangesCardGrowthChangesTheNewestRowKey() {
        // The card keeps its id and has empty text; only `files` grows. Without the files part in
        // the key the list never followed the card that the agent was filling.
        val one = ChatEntry("files-a1", EntryKind.FILE_CHANGES, files = listOf(FileChange("satu.kt", 'M')))
        val two = one.copy(files = one.files + FileChange("dua.kt", 'M'))
        assertTrue(latestRowKey(listOf(one), null, false) != latestRowKey(listOf(two), null, false))
    }

    @Test
    fun newestRowKeyIgnoresOlderRowsAndFollowsTheNewestOne() {
        val older = ChatEntry("a", EntryKind.USER, null, "halo")
        val newest = ChatEntry("b", EntryKind.AGENT, null, "jawaban")
        val before = latestRowKey(listOf(older, newest), null, false)
        assertEquals(before, latestRowKey(listOf(older.copy(text = "halo!"), newest), null, false))
        assertTrue(before != latestRowKey(listOf(older, newest.copy(text = "jawaban panjang")), null, false))
        assertTrue(before != latestRowKey(listOf(older, newest), null, true))
        assertTrue(before != latestRowKey(listOf(older, newest), "local-1", false))
    }

    @Test
    fun rowsAppendedAfterThePreviousNewestAreCounted() {
        val entries = listOf(entry("a"), entry("b"), entry("c"), entry("d"))
        assertEquals(2, appendedSince(entries, "b"))
    }

    @Test
    fun loadingOlderRowsDoesNotCountAsNewMessages() {
        val entries = listOf(entry("x"), entry("a"), entry("b"))
        assertEquals(0, appendedSince(entries, "b"))
    }

    @Test
    fun aRebuiltPageReportsNothingNew() {
        val entries = listOf(entry("a"), entry("b"))
        assertEquals(0, appendedSince(entries, "hilang"))
        assertEquals(0, appendedSince(entries, null))
    }
}

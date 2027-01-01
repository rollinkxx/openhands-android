package dev.rollinkxx.openhands.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the merge rule of the polling loop.
 *
 * The chat used to replace its event list with whatever the last page returned. That is correct but
 * expensive (a busy conversation answers a 100-event page with 200-400 KB) and it cannot follow a
 * message that grows in place unless the whole page is re-read. The loop now polls a small page and
 * merges it by id, so these rules decide what the user sees:
 *
 *  - a later version of the same id replaces the earlier one (agent messages grow in place);
 *  - the result is ordered by timestamp, never by arrival, because the windows overlap;
 *  - the list is bounded, so an open chat does not accumulate events for hours.
 */
class MergeEventsTest {
    private fun event(id: String, at: String, text: String = ""): JSONObject =
        JSONObject().put("id", id).put("timestamp", at).put("kind", "MessageEvent").put("text", text)

    @Test
    fun aGrowingMessageReplacesItsEarlierVersion() {
        val first = listOf(event("m1", "2026-12-31T10:00:00Z", "baris 1"))
        val second = listOf(event("m1", "2026-12-31T10:00:00Z", "baris 1\nbaris 2"))

        val merged = mergeEvents(first, second)

        assertEquals(1, merged.size)
        assertEquals("baris 1\nbaris 2", merged.single().getString("text"))
    }

    @Test
    fun aGrowingMessageSurvivesNewerEventsArriving() {
        // The regression this exists for: with a timestamp window the growing message falls out of
        // the window as soon as a newer event exists, and the text freezes mid-answer.
        val onScreen = listOf(event("m1", "2026-12-31T10:00:00Z", "baris 1"))
        val pageWithNewer = listOf(
            event("m2", "2026-12-31T10:00:05Z", "aksi"),
            event("m1", "2026-12-31T10:00:00Z", "baris 1\nbaris 2\nbaris 3"),
        )

        val merged = mergeEvents(onScreen, pageWithNewer)

        assertEquals(listOf("m1", "m2"), merged.map { it.getString("id") })
        assertEquals("baris 1\nbaris 2\nbaris 3", merged.first().getString("text"))
    }

    @Test
    fun orderFollowsTheTimestampNotTheArrival() {
        val onScreen = listOf(event("b", "2026-12-31T10:00:02Z"))
        val page = listOf(event("a", "2026-12-31T10:00:01Z"), event("c", "2026-12-31T10:00:03Z"))

        val merged = mergeEvents(onScreen, page)

        assertEquals(listOf("a", "b", "c"), merged.map { it.getString("id") })
    }

    @Test
    fun eventsOutsideTheWindowAreKept() {
        val onScreen = (1..5).map { event("e$it", "2026-12-31T10:00:0${it}Z") }

        val merged = mergeEvents(onScreen, listOf(event("e6", "2026-12-31T10:00:06Z")))

        assertEquals(6, merged.size)
        assertTrue(merged.map { it.getString("id") }.contains("e1"))
    }

    @Test
    fun theListIsBoundedAndKeepsTheNewest() {
        val onScreen = (1..MERGE_CAP).map { event("e$it", "2026-12-31T10:00:00Z") }

        val merged = mergeEvents(onScreen, listOf(event("baru", "2026-12-31T11:00:00Z")))

        assertEquals(MERGE_CAP, merged.size)
        assertEquals("baru", merged.last().getString("id"))
        assertTrue(merged.none { it.getString("id") == "e1" })
    }

    @Test
    fun anEmptyPageLeavesTheScreenUntouched() {
        val onScreen = listOf(event("e1", "2026-12-31T10:00:00Z"))

        assertEquals(onScreen, mergeEvents(onScreen, emptyList()))
    }

    @Test
    fun eventsWithoutAnIdAreIgnored() {
        val onScreen = listOf(event("e1", "2026-12-31T10:00:00Z"))
        val page = listOf(JSONObject().put("timestamp", "2026-12-31T10:00:05Z"))

        assertEquals(1, mergeEvents(onScreen, page).size)
    }

    @Test
    fun aTimestampTheParserCannotReadDoesNotReorderTheList() {
        // Unparsable timestamps sort first and never throw: a broken event must not crash the chat.
        val merged = mergeEvents(
            listOf(event("baik", "2026-12-31T10:00:00Z")),
            listOf(event("rusak", "bukan-tanggal")),
        )

        assertEquals(listOf("rusak", "baik"), merged.map { it.getString("id") })
    }
}

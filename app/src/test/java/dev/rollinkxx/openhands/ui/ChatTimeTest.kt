package dev.rollinkxx.openhands.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * Locks the two time labels the app renders. The old implementation cut the first 16 characters of
 * the raw string, so a user in WIB read a clock 7 hours behind the wall clock and sometimes the wrong
 * date. These tests are pure: they take the zone and "now" as parameters.
 */
class ChatTimeTest {
    private val wib: ZoneId = ZoneId.of("Asia/Jakarta")
    private val now: Instant = Instant.parse("2026-12-31T12:00:00Z")

    @Test
    fun todayShowsTheLocalClock() {
        // 02:15 UTC is 09:15 in WIB.
        assertEquals("09:15", ChatTime.list("2026-12-31T02:15:00Z", now, wib))
        assertEquals("09:15", ChatTime.bubble("2026-12-31T02:15:00Z", now, wib))
    }

    @Test
    fun theSameInstantRendersDifferentlyInAnotherZone() {
        // Proves the conversion happens instead of a string cut: in New York the same instant is
        // still the previous day, so the label changes from a clock to "Kemarin".
        assertEquals("09:15", ChatTime.list("2026-12-31T02:15:00Z", now, wib))
        assertEquals("Kemarin", ChatTime.list("2026-12-31T02:15:00Z", now, ZoneId.of("America/New_York")))
        assertEquals(
            "Kemarin 21:15",
            ChatTime.bubble("2026-12-31T02:15:00Z", now, ZoneId.of("America/New_York")),
        )
    }

    @Test
    fun yesterdayUsesItsOwnLabel() {
        assertEquals("Kemarin", ChatTime.list("2026-12-30T10:00:00Z", now, wib))
        assertEquals("Kemarin 17:00", ChatTime.bubble("2026-12-30T10:00:00Z", now, wib))
    }

    @Test
    fun earlierThisYearDropsTheYear() {
        assertEquals("29 Des", ChatTime.list("2026-12-29T09:00:00Z", now, wib))
        assertEquals("29 Des 16:00", ChatTime.bubble("2026-12-29T09:00:00Z", now, wib))
    }

    @Test
    fun anotherYearKeepsTheYear() {
        assertEquals("31 Des 2025", ChatTime.list("2025-12-31T10:00:00Z", now, wib))
        assertEquals("31 Des 2025 17:00", ChatTime.bubble("2025-12-31T10:00:00Z", now, wib))
    }

    @Test
    fun fractionalSecondsAndOffsetParseLikeTheRealApi() {
        // Measured shape of a real event timestamp: six fractional digits and a +00:00 offset.
        // Instant.parse would throw on that shape, so this also guards the parser choice.
        assertEquals("1 Jan 2027 13:55", ChatTime.bubble("2027-01-01T06:55:26.776699+00:00", now, wib))
        assertEquals("1 Jan 2027", ChatTime.list("2027-01-01T06:55:26.776699+00:00", now, wib))
    }

    @Test
    fun theListKeepsTheRawStringWhenItCannotParse() {
        // A bad value must stay visible rather than vanish or crash the list.
        assertEquals("bukan-tanggal", ChatTime.list("bukan-tanggal", now, wib))
        assertEquals("2026", ChatTime.list("2026", now, wib))
    }

    @Test
    fun theBubbleHidesWhenItCannotParse() {
        // A bubble must never show a raw ISO string under the message.
        assertEquals("", ChatTime.bubble("bukan-tanggal", now, wib))
        assertEquals("", ChatTime.bubble("", now, wib))
    }

    @Test
    fun aTimestampInTheFutureIsStillRendered() {
        // Clock skew between device and server must not produce a negative or empty label.
        assertTrue(ChatTime.bubble("2026-12-31T12:30:00Z", now, wib).isNotBlank())
    }
}

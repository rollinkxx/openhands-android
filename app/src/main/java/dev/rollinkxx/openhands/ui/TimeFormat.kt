package dev.rollinkxx.openhands.ui

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Formats server timestamps for the two places the app shows them.
 *
 * The API sends offsets, not `Z` (measured: `2027-01-01T06:55:26.776699+00:00`), so parsing goes
 * through [OffsetDateTime]; `Instant.parse` would throw on that shape. Every label is rendered in the
 * device zone, never in UTC — the previous implementation cut the first 16 characters of the raw
 * string, so a user in WIB read a clock that was 7 hours behind and sometimes on the wrong date.
 *
 * Both formatters are pure functions of `(iso, now, zone)` so they can be tested on the JVM.
 */
object ChatTime {
    private val ID: Locale = Locale("id", "ID")
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", ID)
    private val DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", ID)
    private val DAY_MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", ID)

    /** Label for the conversation list. Falls back to the raw string so a bad value is never hidden. */
    fun list(iso: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val local = local(iso, zone) ?: return iso
        val today = now.atZone(zone).toLocalDate()
        return when {
            local.toLocalDate() == today -> local.format(TIME)
            local.toLocalDate() == today.minusDays(1) -> "Kemarin"
            local.year == today.year -> local.format(DAY_MONTH)
            else -> local.format(DAY_MONTH_YEAR)
        }
    }

    /**
     * Label under a chat bubble. Returns an empty string when the timestamp is missing or unparseable:
     * a bubble must never show a raw ISO string, and the caller hides the label when it is blank.
     */
    fun bubble(iso: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        val local = local(iso, zone) ?: return ""
        val today = now.atZone(zone).toLocalDate()
        return when {
            local.toLocalDate() == today -> local.format(TIME)
            local.toLocalDate() == today.minusDays(1) -> "Kemarin " + local.format(TIME)
            local.year == today.year -> local.format(DAY_MONTH) + " " + local.format(TIME)
            else -> local.format(DAY_MONTH_YEAR) + " " + local.format(TIME)
        }
    }

    /** Parses a server timestamp into the device zone, or null when it cannot be understood. */
    fun local(iso: String, zone: ZoneId = ZoneId.systemDefault()): java.time.ZonedDateTime? {
        val text = iso.trim()
        if (text.isEmpty()) return null
        return try {
            OffsetDateTime.parse(text).atZoneSameInstant(zone)
        } catch (_: Exception) {
            // Some fixtures (and older rows) carry a plain date without an offset.
            try {
                LocalDate.parse(text.take(10)).atStartOfDay(zone)
            } catch (_: Exception) {
                null
            }
        }
    }
}

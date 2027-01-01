package dev.rollinkxx.openhands.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prasyarat fixture instrumentasi, dihitung di JVM.
 *
 * Suite emulator berulang kali merah karena fixture tidak menjamin prasyaratnya: rentang gulir tidak
 * cukup untuk `swipeDown()`, tes menunggu node yang belum tentu dikomposisi LazyColumn (baris di luar
 * viewport tidak pernah dikomposisi), dan timeout ditebak (10-45 dtk) alih-alih diturunkan dari jumlah
 * poll. Fungsi di bawah ini menghitung prasyarat itu; instrumentasi cukup memanggilnya dan gagal cepat
 * dengan angka, bukan menunggu 45 detik.
 */
object ScrollFixture {
    /** Tinggi baris perkiraan untuk baris riwayat satu baris pada fontScale 1,0. */
    const val ROW_HEIGHT_DP = 46.0

    /** Tinggi viewport daftar perkiraan: layar 640 dp dikurangi app bar, komposer, dan padding. */
    const val VIEWPORT_DP = 508.0

    /** Rentang gulir minimum agar `swipeDown()` pasti menggeser daftar, dalam layar. */
    const val MIN_SCREENS = 2.0

    fun scrollRangeDp(rows: Int, rowDp: Double = ROW_HEIGHT_DP, viewportDp: Double = VIEWPORT_DP): Double =
        (rows * rowDp - viewportDp).coerceAtLeast(0.0)

    fun hasEnoughScrollRange(rows: Int, screens: Double = MIN_SCREENS): Boolean =
        scrollRangeDp(rows) >= screens * VIEWPORT_DP

    /** Baris minimum yang dibutuhkan agar rentang gulir mencapai [screens] layar. */
    fun requiredRows(screens: Double = MIN_SCREENS, rowDp: Double = ROW_HEIGHT_DP, viewportDp: Double = VIEWPORT_DP): Int =
        kotlin.math.ceil((screens * viewportDp + viewportDp) / rowDp).toInt()

    /**
     * LazyColumn hanya mengomposisi baris yang terlihat. Tes yang menunggu teks sebuah baris harus
     * memastikan baris itu ada di viewport, atau menunggu isyarat lain (indeks terakhir terlihat).
     */
    fun rowIsComposable(index: Int, firstVisible: Int, visibleCount: Int): Boolean =
        index >= firstVisible && index < firstVisible + visibleCount

    /** Isyarat "daftar siap dan sudah di baris terbaru", pengganti menunggu teks baris terbaru. */
    fun listSettledAtNewest(firstVisibleIndex: Int, visibleCount: Int, totalItems: Int, scrolling: Boolean): Boolean =
        !scrolling && totalItems > 0 && firstVisibleIndex + visibleCount >= totalItems

    /** Timeout diturunkan dari jumlah poll yang diperlukan, bukan ditebak. */
    fun timeoutForPolls(polls: Int, intervalMs: Long, requestMs: Long, slackMs: Long = 2_000): Long =
        polls * (intervalMs + requestMs) + slackMs
}

class FixturePrereqTest {

    @Test
    fun fortyHistoryRowsLeaveEnoughScrollRangeForASwipe() {
        // Angka yang dipakai ChatScrollTest hari ini: 40 baris.
        assertTrue(
            "rentang gulir ${ScrollFixture.scrollRangeDp(40)} dp untuk 40 baris",
            ScrollFixture.hasEnoughScrollRange(40),
        )
    }

    @Test
    fun theMinimumRowCountIsDerivedNotGuessed() {
        // Tiga layar rentang gulir: cukup untuk swipe + masih menyisakan baris di atas dan bawah.
        val rows = ScrollFixture.requiredRows(screens = 3.0)
        assertTrue("baris minimum $rows harus >= 40", rows >= 40)
        assertTrue(ScrollFixture.hasEnoughScrollRange(rows, screens = 3.0))
        assertFalse(ScrollFixture.hasEnoughScrollRange(rows - 5, screens = 3.0))
    }

    @Test
    fun aRowOutsideTheViewportIsNotComposed() {
        // Baris ke-40 dari 40 dengan 11 baris terlihat: tidak dikomposisi -> jangan ditunggu.
        assertFalse(ScrollFixture.rowIsComposable(index = 39, firstVisible = 0, visibleCount = 11))
        assertTrue(ScrollFixture.rowIsComposable(index = 39, firstVisible = 29, visibleCount = 11))
    }

    @Test
    fun theReadySignalIsTheSettledListNotAnOffscreenText() {
        assertTrue(ScrollFixture.listSettledAtNewest(firstVisibleIndex = 29, visibleCount = 11, totalItems = 40, scrolling = false))
        assertFalse(ScrollFixture.listSettledAtNewest(firstVisibleIndex = 0, visibleCount = 11, totalItems = 40, scrolling = false))
        assertFalse(ScrollFixture.listSettledAtNewest(firstVisibleIndex = 29, visibleCount = 11, totalItems = 40, scrolling = true))
        assertFalse(ScrollFixture.listSettledAtNewest(firstVisibleIndex = 0, visibleCount = 0, totalItems = 0, scrolling = false))
    }

    @Test
    fun pollTimeoutsAreDerivedFromTheNumberOfPolls() {
        // Dua poll pada cadence idle 1500 ms dengan request 400 ms -> 5,8 dtk, bukan 20 dtk.
        assertEquals(5_800L, ScrollFixture.timeoutForPolls(polls = 2, intervalMs = 1_500, requestMs = 400))
        assertTrue(
            "timeout 20 dtk yang dipakai sekarang 3,4x lebih besar dari kebutuhan",
            ScrollFixture.timeoutForPolls(2, 1_500, 400) * 3 < 20_000,
        )
    }
}

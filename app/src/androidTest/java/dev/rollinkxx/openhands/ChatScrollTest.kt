package dev.rollinkxx.openhands

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpRect
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import dev.rollinkxx.openhands.data.SettingsStore
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import kotlin.math.abs

private const val TAG = "ChatScrollQA"

/** More rows than one screen holds, so "opens on the newest row" is a real question. */
private const val HISTORY_ROWS = 40

/**
 * A page at least as large as the app's page size (`EVENT_PAGE_SIZE = 100`), so the list also renders
 * its "load older messages" row. That extra item on top is the branch of the newest-row target
 * (`expectedRows + hasOlderRow - 1`) the other tests never reach.
 */
private const val FULL_PAGE_ROWS = 120

private const val OLDER_ROW_LABEL = "Muat pesan lama"

private const val DOWN_ARROW = "\u2193"

/** Tolerance for "the row sits inside the list viewport", in dp. */
private const val EDGE_TOLERANCE_DP = 2f

/**
 * How close to the viewport bottom the newest row has to end, in dp. The list adds 12 dp of bottom
 * content padding while the agent is idle (76 dp while it runs), the bubble adds 11 dp plus a 3 dp
 * shadow, and since v1.10.7 every message bubble carries a 16 dp time label under it, so the row's
 * bottom edge sits ~42 dp above the viewport. The budget keeps ~22 dp of headroom for font metrics.
 * Every test here keeps the conversation finished.
 */
private const val BOTTOM_TOLERANCE_DP = 64f

/**
 * Delivery budget for one idle poll, in milliseconds. The old loop ran `delay(5000)` *after*
 * `getConversation` + `searchEvents`, so an idle chat needed more than five seconds; the fixed
 * cadence is 1.5 s counted from the start of the cycle. The budget keeps a 0.5 s margin under the
 * old 5.0 s so a single stalled frame on the CI emulator cannot turn the product into a failure,
 * while the old build still misses it by half a second.
 */
private const val IDLE_DELIVERY_BUDGET_MS = 2_500L

/**
 * Locks the reported chat-scroll behaviours with measurements taken from the semantics tree instead
 * of screenshots.
 *
 * Every assertion is read from what Compose actually laid out: a `LazyColumn` does not compose rows
 * outside the viewport, so `onAllNodesWithText(...)` empty means "not on screen", and
 * `getUnclippedBoundsInRoot()` gives the row's real position, which catches rows that are composed
 * but pushed below the viewport.
 *
 * Red/green per test against the pre-fix `ChatScreen.kt` (HEAD 3be8afa, without the working-tree
 * diff):
 *  - [membukaPercakapanPanjangLangsungMenampilkanPesanTerbaru] and
 *    [menggulirKeAtasTidakTerseretPesanBaru] are regression locks. The old code also jumped to the
 *    bottom once (`LaunchedEffect(entries.size, ...)` + `delay(60)` + `animateScrollToItem`), so
 *    they can pass on the old build and only catch the *next* regression.
 *  - [pesanBaruDariServerTampilSendiriDalamBatasWaktuIdle] is red on the old build by arithmetic:
 *    its budget is 4.5 s while the old idle delay alone was 5.0 s.
 *  - [pesanYangTumbuhDiTempatIkutMengikutiKeBawah] is red on the old build by construction: the
 *    row count and the newest row id both stay the same while the text grows, so the old
 *    `LaunchedEffect(entries.size, entries.lastOrNull()?.id)` never ran again and the new lines
 *    stayed below the viewport.
 *  - [menggulirDenganAksiSemantikTidakTerseretPesanBaru] is red on the round-1 build: follow mode
 *    was cleared only by `DragInteraction.Start`, so a semantic scroll left it on and the new row
 *    pulled the list to the end.
 *
 * Both "must not be dragged" tests end with a positive control (tap the chip and require the newest
 * row back). Without it a dead scroller — or the `isScrollInProgress` guard skipping every request —
 * would make them pass for the wrong reason.
 *
 * The list distinguishes its own scrolls from the user's (`OwnScroll`), and the scroller skips a
 * request while a scroll is in progress. Consequences for these tests:
 *  - the settle that re-decides follow mode ignores scrolls the screen started itself, so a
 *    `scrollToLatest` that lands on the newest row cannot switch following off;
 *  - a user scroll that is still running when a new row arrives is not fought over: the follow is
 *    skipped, and follow mode is decided when that scroll settles. Every "do not move" test here
 *    waits for the position to stop changing (`awaitSettledRow` / `awaitStableRow`) before it
 *    appends the row, so a skipped request cannot be mistaken for correct behaviour.
 *
 * The text of each row is matched as an exact whole string: the agent bubble renders markdown line
 * by line (`MarkdownText`), so a one-line message is one `Text` node. A multi-line assertion
 * ("baris 40 dari 40") depends on that rendering; if the bubble ever becomes a single `Text`, those
 * assertions have to change with it.
 */
@RunWith(AndroidJUnit4::class)
class ChatScrollTest {

    @get:Rule(order = 0)
    val notificationPermission: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            TestRule { base, _ -> base }
        }

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var backend: TestBackend
    private lateinit var context: Context
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SettingsStore.allowInsecureForTests = true
        backend = TestBackend()
        server = MockWebServer()
        server.dispatcher = backend
        server.start()
        val store = SettingsStore(context)
        store.clear()
        store.setSecureScreen(false)
        store.save(server.url("/").toString().trimEnd('/'), "test-key")
    }

    @After
    fun tearDown() {
        scenario?.close()
        context.stopService(Intent(context, AgentWatchService::class.java))
        AgentWatchService.pollIntervalMs = 30_000
        AgentMonitor.clear(context)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
        server.shutdown()
        SettingsStore(context).clear()
        SettingsStore.allowInsecureForTests = false
    }

    /** Symptom 3: opening a conversation showed the oldest rows. */
    @Test
    fun membukaPercakapanPanjangLangsungMenampilkanPesanTerbaru() {
        openLongChat()
        val newest = backend.historyText(HISTORY_ROWS)
        val oldest = backend.historyText(1)
        awaitOnScreen(newest, 30_000, "pesan terbaru setelah percakapan dibuka")
        val row = rowBounds(newest) ?: throw AssertionError("baris '$newest' hilang setelah tampil")
        val list = listBounds()
        Log.i(TAG, "buka: baris=$row viewport=$list terlama_terkomposisi=${rowBounds(oldest) != null}")
        assertTrue("baris terbaru harus tampil: baris=$row viewport=$list", onScreen(newest))
        assertEquals(
            "pesan terlama tidak boleh tampil saat percakapan dibuka",
            0,
            compose.onAllNodesWithText(oldest).fetchSemanticsNodes().size,
        )
        assertTrue(
            "ujung baris terbaru harus dekat ujung bawah viewport: baris=${row.bottom} viewport=${list.bottom}",
            row.bottom.value >= list.bottom.value - BOTTOM_TOLERANCE_DP,
        )
    }

    /** Symptoms 1 and 2: a new event has to arrive and be followed without any user action. */
    @Test
    fun pesanBaruDariServerTampilSendiriDalamBatasWaktuIdle() {
        openLongChat()
        awaitOnScreen(backend.historyText(HISTORY_ROWS), 30_000, "pesan terbaru saat dibuka")
        val fresh = "Pesan baru dari server untuk posisi di bawah."
        val pollsBefore = backend.eventsRequests()
        val started = SystemClock.elapsedRealtime()
        backend.upsertMessage("m-baru", "assistant", fresh, "2026-12-29T10:00:00Z")
        awaitOnScreen(fresh, 20_000, "pesan baru dari server")
        val elapsed = SystemClock.elapsedRealtime() - started
        Log.i(TAG, "pesan baru tampil dalam $elapsed ms (poll ${backend.eventsRequests() - pollsBefore} halaman)")
        assertTrue("pesan baru harus tampil tanpa interaksi, jeda $elapsed ms", onScreen(fresh))
        assertTrue(
            "jeda $elapsed ms melewati anggaran $IDLE_DELIVERY_BUDGET_MS ms; " +
                "kode lama menunggu 5 s saat idle setelah dua request berurutan",
            elapsed <= IDLE_DELIVERY_BUDGET_MS,
        )
    }

    /**
     * Symptom 2 in its deterministic form: a streaming answer grows in place, so neither the row
     * count nor the newest row id changes.
     */
    @Test
    fun pesanYangTumbuhDiTempatIkutMengikutiKeBawah() {
        val short = "Jawaban agen sedang mengalir."
        backend.upsertMessage("m-stream", "assistant", short, "2026-12-29T10:00:00Z")
        openLongChat()
        awaitOnScreen(short, 30_000, "pesan mengalir saat dibuka")
        val lines = (1..40).map { "baris $it dari 40" }
        val tail = lines.last()
        val pollsBefore = backend.eventsRequests()
        backend.upsertMessage("m-stream", "assistant", lines.joinToString("\n"), "2026-12-29T10:00:00Z")
        awaitOnScreen(tail, 20_000, "baris terakhir pesan yang tumbuh")
        Log.i(
            TAG,
            "tumbuh: baris_terakhir=${rowBounds(tail)} viewport=${listBounds().bottom} " +
                "(poll ${backend.eventsRequests() - pollsBefore} halaman)",
        )
        assertTrue("baris terakhir pesan yang tumbuh harus ikut terlihat", onScreen(tail))
    }

    /**
     * `OwnScroll` exists so that the settle of the screen's own follow animation cannot switch
     * following off. The failure only appears when the newest row is taller than the viewport: after
     * `scrollToItem(last)` the row starts at the top and its end is still below, so `atBottom` is
     * false at that intermediate settle. Without the marker, follow mode stayed off and the *next*
     * event was never followed. Two events in a row are the smallest proof.
     */
    @Test
    fun pesanBerikutnyaTetapDiikutiSetelahPesanPanjang() {
        val tall = (1..40).joinToString("\n") { "baris $it dari 40" }
        backend.upsertMessage("m-stream", "assistant", tall, "2026-12-29T10:00:00Z")
        openLongChat()
        awaitOnScreen("baris 40 dari 40", 30_000, "pesan panjang saat dibuka")

        val fresh = "Pesan berikutnya setelah pesan panjang."
        backend.upsertMessage("m-baru", "assistant", fresh, "2026-12-29T10:05:00Z")
        awaitOnScreen(fresh, 20_000, "pesan setelah pesan panjang")
        Log.i(TAG, "setelah pesan panjang: baris=${rowBounds(fresh)} viewport=${listBounds().bottom}")
        assertTrue("pesan baru harus tetap diikuti setelah pesan panjang", onScreen(fresh))
    }

    /** Symptoms 2 and 3 from the other side: reading older rows must not be interrupted. */
    @Test
    fun menggulirKeAtasTidakTerseretPesanBaru() {
        openLongChat()
        val newest = backend.historyText(HISTORY_ROWS)
        awaitOnScreen(newest, 30_000, "pesan terbaru saat dibuka")

        // One full-height swipe, the same gesture MascotPlacementTest uses: a real drag emits
        // DragInteraction.Start, so follow mode is cleared before the list moves.
        compose.onNodeWithTag("chat_list").performTouchInput { swipeDown() }
        awaitOffScreen(newest, 15_000, "drag: pesan terbaru harus keluar dari layar")

        val (anchorText, before) = awaitSettledRow()
        val fresh = "Pesan baru saat pengguna membaca pesan lama."
        val pollsBefore = backend.eventsRequests()
        backend.upsertMessage("m-baru", "assistant", fresh, "2026-12-29T10:00:00Z")
        awaitPoll(pollsBefore, 20_000)
        // The chip count is the app's own signal that it applied a page while not following, so
        // waiting for it replaces any fixed sleep.
        awaitChipCount(1, 15_000)

        val after = rowBounds(anchorText) ?: throw AssertionError("baris jangkar '$anchorText' hilang")
        Log.i(
            TAG,
            "gulir drag: jangkar=$anchorText sebelum=${before.top} sesudah=${after.top} " +
                "chip=${chipVisible()} pesan_baru_terkomposisi=${rowBounds(fresh) != null}",
        )
        assertEquals(
            "baris jangkar bergeser; tampilan terseret ke bawah",
            before.top.value.toDouble(),
            after.top.value.toDouble(),
            1.0,
        )
        assertEquals(
            "pesan baru tidak boleh dikomposisikan saat pengguna membaca pesan lama",
            0,
            compose.onAllNodesWithText(fresh).fetchSemanticsNodes().size,
        )
        assertTrue("chip $DOWN_ARROW harus muncul saat pengguna tidak di dasar", chipVisible())

        // Positive control: the list is not simply stuck. Tapping the chip must bring the newest row
        // back, so "no scroll above" is follow mode being off, not a dead scroller or a guard that
        // skips every request.
        compose.onAllNodesWithText(DOWN_ARROW).onFirst().performClick()
        awaitOnScreen(fresh, 20_000, "chip $DOWN_ARROW harus membawa kembali ke pesan terbaru")
    }

    /**
     * The accessibility hole from round 1, now closed.
     *
     * `performScrollToNode` never touches pointer input: it first jumps to the start of the list with
     * the `ScrollToIndex` action and then scrolls forward with `ScrollBy` if the match is not there
     * yet (`ui-test Actions.kt:251-273`). Both actions go through `LazyListState.scroll()`, so
     * `isScrollInProgress` flips true then false — the closest a test can get to "scroll with
     * TalkBack or a keyboard", which emits no `DragInteraction`. On the round-1 build follow mode was
     * only cleared by `DragInteraction.Start`, so the new row pulled the list back to the end.
     */
    @Test
    fun menggulirDenganAksiSemantikTidakTerseretPesanBaru() {
        openLongChat()
        val newest = backend.historyText(HISTORY_ROWS)
        val oldest = backend.historyText(1)
        awaitOnScreen(newest, 30_000, "pesan terbaru saat dibuka")

        compose.onNodeWithTag("chat_list").performScrollToNode(hasText(oldest))
        awaitOffScreen(newest, 15_000, "semantik: pesan terbaru harus keluar dari layar")
        val before = awaitStableRow(oldest, 15_000)
        Log.i(TAG, "gulir semantik: baris terlama=$before viewport=${listBounds()}")
        assertTrue("scroll semantik harus berhenti di baris terlama: $before", onScreen(oldest))

        val fresh = "Pesan baru saat pengguna menggulir dengan TalkBack."
        val pollsBefore = backend.eventsRequests()
        backend.upsertMessage("m-baru", "assistant", fresh, "2026-12-29T10:00:00Z")
        awaitPoll(pollsBefore, 20_000)
        awaitChipCount(1, 15_000)

        val after = rowBounds(oldest) ?: throw AssertionError("baris '$oldest' hilang")
        Log.i(
            TAG,
            "gulir semantik: jangkar=$oldest sebelum=${before.top} sesudah=${after.top} " +
                "chip=${chipVisible()} pesan_baru_terkomposisi=${rowBounds(fresh) != null}",
        )
        assertEquals(
            "baris jangkar bergeser; scroll semantik tidak mematikan follow",
            before.top.value.toDouble(),
            after.top.value.toDouble(),
            1.0,
        )
        assertEquals(
            "pesan baru tidak boleh dikomposisikan setelah scroll semantik",
            0,
            compose.onAllNodesWithText(fresh).fetchSemanticsNodes().size,
        )
        assertTrue("chip $DOWN_ARROW harus muncul setelah scroll semantik", chipVisible())

        // Positive control: the semantic scroll left the screen working, not frozen. If this fails,
        // the "not composed" assertions above prove nothing.
        compose.onAllNodesWithText(DOWN_ARROW).onFirst().performClick()
        awaitOnScreen(fresh, 20_000, "chip $DOWN_ARROW harus membawa kembali ke pesan terbaru")
    }

    /**
     * The page is full, so the list renders its "load older messages" row above the rows. The newest
     * row is then not the last row of the rows we know about but one index further, which is the
     * branch of the new target (`expectedRows + hasOlderRow - 1`) the other tests never take.
     */
    @Test
    fun membukaHalamanPenuhDenganBarisMuatPesanLamaTetapDiPesanTerbaru() {
        openLongChat(rows = FULL_PAGE_ROWS)
        val newest = backend.historyText(FULL_PAGE_ROWS)
        val oldest = backend.historyText(1)
        awaitOnScreen(newest, 30_000, "pesan terbaru pada halaman penuh")
        val row = rowBounds(newest) ?: throw AssertionError("baris '$newest' hilang setelah tampil")
        val list = listBounds()
        Log.i(TAG, "halaman penuh: baris=$row viewport=$list terlama_terkomposisi=${rowBounds(oldest) != null}")
        assertTrue("baris terbaru harus tampil pada halaman penuh: baris=$row viewport=$list", onScreen(newest))
        assertEquals(
            "pesan terlama tidak boleh tampil pada halaman penuh",
            0,
            compose.onAllNodesWithText(oldest).fetchSemanticsNodes().size,
        )

        // Proof that this run really took the `hasOlderRow = true` branch: that row only exists while
        // the page is full. Without it the test could be measuring the same branch as test 1.
        compose.onNodeWithTag("chat_list").performScrollToNode(hasText(OLDER_ROW_LABEL))
        waitText(OLDER_ROW_LABEL, 15_000)
    }

    /** Launches the app, opens conv1, and waits until its chat list exists. */
    private fun openLongChat(rows: Int = HISTORY_ROWS) {
        backend.historyRows = rows
        backend.setConversationFinished(true)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Perbaiki README", 45_000)
        compose.onNodeWithText("Perbaiki README").performClick()
        compose.waitUntil(45_000) {
            compose.onAllNodesWithTag("chat_list").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun listBounds(): DpRect = compose.onNodeWithTag("chat_list").getUnclippedBoundsInRoot()

    /** Bounds of the first node holding exactly [text], or null when it is not composed at all. */
    private fun rowBounds(text: String): DpRect? {
        if (compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()) return null
        return compose.onAllNodesWithText(text).onFirst().getUnclippedBoundsInRoot()
    }

    private fun onScreen(text: String, list: DpRect = listBounds()): Boolean {
        val row = rowBounds(text) ?: return false
        return row.top.value >= list.top.value - EDGE_TOLERANCE_DP &&
            row.bottom.value <= list.bottom.value + EDGE_TOLERANCE_DP
    }

    private fun chipVisible(): Boolean =
        compose.onAllNodesWithText(DOWN_ARROW).fetchSemanticsNodes().isNotEmpty()

    /**
     * Waits until [text] is fully inside the list viewport. Fails with the measured state instead of
     * a bare timeout, because the numbers are the evidence.
     */
    private fun awaitOnScreen(text: String, timeoutMs: Long, note: String) {
        // waitUntil, not Thread.sleep: the app's frame clock and coroutine delays only advance while
        // the test is inside a Compose wait. Sleeping starves the poll loop and the scroll animation,
        // so the screen would look frozen even though the product is fine.
        try {
            compose.waitUntil(timeoutMs) { onScreen(text) }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError(
                "$note: '$text' tidak pernah tampil penuh dalam $timeoutMs ms " +
                    "(posisi=${rowBounds(text)}, viewport=${listBounds()})",
                e,
            )
        }
    }

    /**
     * Returns a history row that is on screen and no longer moving, with its bounds. A touch swipe
     * ends in a fling, so the anchor is only usable once two readings 250 ms apart agree.
     */
    private fun awaitSettledRow(
        rows: Int = HISTORY_ROWS,
        timeoutMs: Long = 15_000,
    ): Pair<String, DpRect> {
        var previous: Pair<String, DpRect>? = null
        var settled: Pair<String, DpRect>? = null
        try {
            compose.waitUntil(timeoutMs) {
                val list = listBounds()
                val candidate = (rows downTo 1)
                    .asSequence()
                    .map { backend.historyText(it) }
                    .firstOrNull { onScreen(it, list) }
                    ?.let { text -> rowBounds(text)?.let { text to it } }
                val last = previous
                settled = if (candidate != null && last != null && last.first == candidate.first &&
                    abs(last.second.top.value - candidate.second.top.value) < 1f
                ) {
                    candidate
                } else {
                    null
                }
                previous = candidate
                settled != null
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("tidak ada baris riwayat yang diam di layar setelah menggulir ke atas", e)
        }
        return settled!!
    }

    /** Waits until [text] is on screen and its bounds stopped changing; returns those bounds. */
    private fun awaitStableRow(text: String, timeoutMs: Long = 15_000): DpRect {
        var previous: DpRect? = null
        var settled: DpRect? = null
        try {
            compose.waitUntil(timeoutMs) {
                val current = rowBounds(text)
                settled = if (current != null && previous != null &&
                    abs(previous!!.top.value - current.top.value) < 1f
                ) {
                    current
                } else {
                    null
                }
                previous = current
                settled != null
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError(
                "baris '$text' tidak pernah diam di layar dalam $timeoutMs ms (posisi=${rowBounds(text)})",
                e,
            )
        }
        return settled!!
    }

    /** Waits until [text] is no longer on screen, and fails with the measured position. */
    private fun awaitOffScreen(text: String, timeoutMs: Long, note: String) {
        try {
            compose.waitUntil(timeoutMs) { !onScreen(text) }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("$note: '$text' masih tampil penuh (posisi=${rowBounds(text)})", e)
        }
    }

    /** Waits until the app has fetched at least one more event page than [before]. */
    private fun awaitPoll(before: Int, timeoutMs: Long) {
        try {
            compose.waitUntil(timeoutMs) { backend.eventsRequests() > before }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError(
                "polling tidak mengambil halaman baru dalam $timeoutMs ms " +
                    "(permintaan tetap ${backend.eventsRequests()})",
                e,
            )
        }
    }

    /**
     * Waits until the jump chip shows [count]. The count only rises for a row the app received while
     * it was not following, so it is also the app's own proof that the page was applied.
     */
    private fun awaitChipCount(count: Int, timeoutMs: Long) {
        try {
            compose.waitUntil(timeoutMs) {
                compose.onAllNodesWithText(count.toString()).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError(
                "chip tidak pernah menampilkan angka $count dalam $timeoutMs ms " +
                    "(chip=${chipVisible()}, pesan_baru_terkomposisi=${rowBounds("Pesan baru") != null})",
                e,
            )
        }
    }

    private fun waitText(text: String, timeoutMs: Long = 20_000) {
        compose.waitUntil(timeoutMs) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}

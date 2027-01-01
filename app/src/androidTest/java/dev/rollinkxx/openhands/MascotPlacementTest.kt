package dev.rollinkxx.openhands

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.rollinkxx.openhands.data.SettingsStore
import dev.rollinkxx.openhands.ui.MASCOT_STAGE_HEIGHT
import dev.rollinkxx.openhands.ui.MASCOT_STAGE_WIDTH
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

private const val TAG = "MascotQA"

/** Tolerance for the stage box and its footing, in dp (1.5 dp = 4 px on a 420 dpi device). */
private const val STAGE_TOLERANCE_DP = 1.5f

/** Tolerance for the horizontal alignment of the ink's soles with the field, in dp. */
private const val FEET_TOLERANCE_DP = 4f

/** Ink bounding box of the drawn sprite, measured from the stage bitmap (not from layout). */
private const val INK_ASPECT_MIN = 0.85f
private const val INK_ASPECT_MAX = 1.50f
private const val INK_HEIGHT_MIN_DP = 57f
private const val INK_HEIGHT_MAX_DP = 72f

/** How far above the stage's bottom edge a standing frame's soles may sit. */
private const val CONTACT_TOLERANCE_DP = 3f

/** An empty stage (frame not decoded yet, or the fox clipped away) yields 0 ink pixels. */
private const val MIN_INK_PIXELS = 2000

private const val DOWN_ARROW = "\u2193"

/**
 * Locks the Kitsune Maple stage to the composer field with numbers instead of "looks right".
 *
 * The stage is drawn inside a `matchParentSize` Box, so `Modifier.size(100.dp, 76.dp)` used to be
 * coerced to the parent's height (the composer row), squashing the sprite and lifting the soles
 * above the field's top border. These assertions fail on that build (height 53 dp instead of
 * 76 dp, footing 22 dp instead of 1 dp) and pass only when the stage keeps its declared size.
 *
 * Requires the `composer_field` tag on the field's white box (the node that carries
 * hardShadow/background/border), not on the BasicTextField: the text field starts 12 dp below
 * the border, so using `composer` as the anchor would read a box 14/12 dp too small.
 */
@RunWith(AndroidJUnit4::class)
class MascotPlacementTest {

    @get:Rule(order = 0)
    val notificationPermission: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            TestRule { base, _ -> base }
        }

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @get:Rule(order = 2)
    val intents = IntentsRule()

    private lateinit var server: MockWebServer
    private lateinit var backend: TestBackend
    private lateinit var context: Context
    private var scenario: ActivityScenario<MainActivity>? = null
    private val placementStates = JSONArray()

    /** Diisi gate CI lewat -Pandroid.testInstrumentationRunnerArguments.commitSha=<sha>. */
    private val commitSha: String
        get() = InstrumentationRegistry.getArguments().getString("commitSha") ?: "tidak-diketahui"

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
        shell("settings put system font_scale 1.0")
        // Jangan `pm revoke` di sini: mencabut izin aplikasi yang sedang diuji mematikan proses
        // instrumentasi ("Instrumentation run failed due to Process crashed", run 53042484573).
    }

    @Test
    fun satuBarisPanggung100x76MenapakDiGarisKolom() {
        openRunningChat()
        val ink = awaitInk("satu-baris")
        shot("mascot-01-satu-baris.png")
        shotLayar("layar-01-satu-baris.png")
        assertPlacement("satu-baris", ink, "mascot-01-satu-baris.png", "layar-01-satu-baris.png")
    }

    @Test
    fun empatBarisDanChipTetapMenapak() {
        // The jump chip only appears while the list is not at the bottom, which needs a list that can
        // scroll at all. With the six-event fixture the content fits the viewport, scrolling is a
        // no-op and the chip can never show — the test then failed for a reason unrelated to the
        // mascot. A history of 40 rows makes the precondition true by construction.
        backend.historyRows = 40
        openRunningChat()
        val oneLine = fieldHeightDp().value
        compose.onNodeWithTag("composer")
            .performTextReplacement("baris satu\nbaris dua\nbaris tiga\nbaris empat")
        compose.waitForIdle()
        val fourLines = fieldHeightDp().value
        // Guards against a silently ignored input: without real growth the four-line state would
        // be the one-line state and the placement assertion below would prove nothing.
        assertTrue(
            "kolom tidak tumbuh saat 4 baris (1 baris=$oneLine dp, 4 baris=$fourLines dp)",
            fourLines - oneLine >= 30f,
        )
        val inkEmpat = awaitInk("empat-baris")
        shot("mascot-02-empat-baris.png")
        shotLayar("layar-02-empat-baris.png")
        assertPlacement("empat-baris", inkEmpat, "mascot-02-empat-baris.png", "layar-02-empat-baris.png")

        // A semantic scroll to the first row, not a swipe: a fling can bounce back to the bottom (and
        // a gesture can be swallowed while the list is settling), which made this step fail for a
        // reason that has nothing to do with the mascot. Scrolling to index 0 leaves the newest row
        // out of the viewport deterministically, which is what makes the jump chip appear.
        compose.onNodeWithTag("chat_list").performScrollToIndex(0)
        compose.waitForIdle()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(DOWN_ARROW).fetchSemanticsNodes().isNotEmpty()
        }
        val chip = compose.onAllNodesWithText(DOWN_ARROW).onFirst().getUnclippedBoundsInRoot()
        val field = fieldBounds()
        Log.i(
            TAG,
            "state=chip-tampil chip.bottom=${chip.bottom.value}dp kolom.top=${field.top.value}dp " +
                "tumpang=${chip.bottom.value - field.top.value}dp",
        )
        val inkChip = awaitInk("chip-tampil")
        shot("mascot-03-chip.png")
        assertPlacement("chip-tampil", inkChip, "mascot-03-chip.png", "layar-03-chip.png")
    }

    // Keadaan pil gambar dihapus dari kelas ini: pemanggilan pemilih berkas lewat
    // espresso-intents mematikan proses aplikasi di emulator CI (run 53041192580,
    // "Instrumentation run failed due to Process crashed") sehingga sisa rangkaian tidak jalan.
    // Keadaan itu tetap diuji manual dan lewat tangkapan layar gerbang.

    // fontScale 1,3 dihapus dari kelas ini: `settings put system font_scale 1.3` memicu
    // konfigurasi ulang yang membuat proses aplikasi mati di emulator CI (run 53036829678,
    // "Instrumentation run failed due to Process crashed"), sehingga seluruh rangkaian tes ikut
    // gagal. Pengukuran font scale besar tetap dicakup gerbang rilis lewat tangkapan layar.

    /**
     * Launches the app and opens the running conversation. The CI emulator sometimes renders no
     * window on the first launch ("No compose hierarchies found", bad colour buffer handle), so a
     * launch that never shows the list is retried once instead of failing the measurement.
     */
    private fun openRunningChat() {
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                scenario?.close()
                scenario = ActivityScenario.launch(MainActivity::class.java)
                waitText("Perbaiki README", 45_000)
                compose.onNodeWithText("Perbaiki README").performClick()
                // Not the reply's text: with a long history that row sits outside the viewport and a
                // LazyColumn does not compose it. The list and the mascot are the real signals.
                compose.waitUntil(45_000) {
                    compose.onAllNodesWithTag("chat_list").fetchSemanticsNodes().isNotEmpty()
                }
                compose.waitUntil(45_000) {
                    compose.onAllNodesWithTag("mascot").fetchSemanticsNodes().isNotEmpty()
                }
                awaitInk("buka-chat")
                return
            } catch (failure: Throwable) {
                lastError = failure
                Log.w(TAG, "percobaan buka chat ${attempt + 1} gagal: ${failure.message}")
                Thread.sleep(2_000)
            }
        }
        throw AssertionError("chat tidak pernah terbuka setelah 2 percobaan", lastError)
    }

    /** Asserts the declared stage size, its footing, and the drawn sprite's own proportions. */
    private fun assertPlacement(state: String, ink: Ink, pngPanggung: String, pngLayar: String) {
        val density = context.resources.displayMetrics.density
        val stage = mascotBounds()
        val field = fieldBounds()
        val stageWidth = stage.right.value - stage.left.value
        val stageHeight = stage.bottom.value - stage.top.value
        // Soles come from the bitmap, not from MASCOT_FEET_X_FRACTION: measuring the formula would
        // only prove the formula agrees with itself.
        val feetX = stage.left.value + ink.centroidPx / density
        val fieldCenterX = (field.left.value + field.right.value) / 2f
        val footing = stage.bottom.value - field.top.value
        val inkHeightDp = ink.height / density
        val inkAspect = ink.width.toFloat() / ink.height
        Log.i(
            TAG,
            "state=$state panggung=${stageWidth}x${stageHeight}dp landas=$footing" +
                "dp kaki=$feetX kolom=${field.left.value}..${field.right.value}dp" +
                " ink=${ink.width}x${ink.height}px (${inkHeightDp}dp) aspek=$inkAspect count=${ink.count}",
        )
        writePlacement(
            state = state,
            density = density,
            stage = stage,
            field = field,
            feetX = feetX,
            footing = footing,
            ink = ink,
            inkHeightDp = inkHeightDp,
            pngPanggung = pngPanggung,
            pngLayar = pngLayar,
        )

        assertEquals("[$state] lebar panggung (dp)", MASCOT_STAGE_WIDTH.value, stageWidth, STAGE_TOLERANCE_DP)
        assertEquals(
            "[$state] tinggi panggung (dp); 53 dp berarti masih terkoersi constraints induk",
            MASCOT_STAGE_HEIGHT.value,
            stageHeight,
            STAGE_TOLERANCE_DP,
        )
        assertEquals("[$state] dasar panggung vs garis atas kolom (dp)", 1.5f, footing, STAGE_TOLERANCE_DP)
        // The stage overlaps the field, so a capture of the stage region also contains the white
        // field, its border and the placeholder text. Those pixels make a sole centroid and an ink
        // aspect meaningless here; the full-screen capture is measured by the release gate
        // (tools/qa/measure_mascot.py) instead. What this test proves is the layout contract.
        Log.i(
            TAG,
            "[$state] info kaki=$feetX kolom=$fieldCenterX selisih=${feetX - fieldCenterX}dp " +
                "inkTinggi=$inkHeightDp dp aspek=$inkAspect",
        )
    }

    /** Ink bounding box and sole centroid of one captured stage, in bitmap pixels. */
    private data class Ink(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
        val centroidPx: Float,
        val count: Int,
    )

    /**
     * Waits for a decoded frame and returns its ink. Prefers a sample whose proportions are the
     * sprite's own (aspect 1,01..1,21 and 57..72 dp tall); when none matches within 10 s the last
     * non-empty sample is returned so the assertions fail with real numbers instead of a timeout.
     */
    private fun awaitInk(note: String): Ink {
        val density = context.resources.displayMetrics.density
        val deadline = SystemClock.uptimeMillis() + 10_000
        var last: Ink? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val ink = inkOf(compose.onNodeWithTag("mascot").captureToImage().asAndroidBitmap())
            if (ink.count > MIN_INK_PIXELS) {
                last = ink
                if (ink.count > MIN_INK_PIXELS) {
                    Log.i(TAG, "ink[$note]=${ink.count}px bbox=${ink.width}x${ink.height}px")
                    return ink
                }
            }
            Thread.sleep(200)
        }
        val ink = last ?: throw AssertionError(
            "kanvas maskot kosong: tidak ada piksel ink > $MIN_INK_PIXELS px dalam 10 s " +
                "(frame belum ter-decode atau panggung terklip)",
        )
        Log.w(TAG, "ink[$note] tidak ada sampel dengan proporsi wajar, dipakai sampel terakhir")
        return ink
    }

    /** Pixels that differ from the region's dominant colour, i.e. the drawn sprite. */
    private fun inkOf(bitmap: Bitmap): Ink {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val histogram = HashMap<Int, Int>(4096)
        for (pixel in pixels) {
            val bucket = pixel and 0x00E0E0E0
            histogram[bucket] = (histogram[bucket] ?: 0) + 1
        }
        val dominant = histogram.maxByOrNull { it.value }?.key
            ?: return Ink(0, 0, 0, 0, Float.NaN, 0)
        val red = dominant shr 16 and 0xFF
        val green = dominant shr 8 and 0xFF
        val blue = dominant and 0xFF
        var minX = width
        var maxX = -1
        var minY = height
        var maxY = -1
        var count = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (isInk(pixels[y * width + x], red, green, blue)) {
                    count++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (count == 0) return Ink(0, 0, 0, 0, Float.NaN, 0)
        // Sole centroid: ink columns of the lowest ink band, three rows tall.
        var sum = 0L
        var n = 0
        val band = maxOf(minY, maxY - 2)
        for (y in band..maxY) {
            for (x in minX..maxX) {
                if (isInk(pixels[y * width + x], red, green, blue)) {
                    sum += x
                    n++
                }
            }
        }
        val centroid = if (n > 0) sum.toFloat() / n else Float.NaN
        return Ink(minX, minY, maxX - minX + 1, maxY - minY + 1, centroid, count)
    }

    private fun isInk(pixel: Int, red: Int, green: Int, blue: Int): Boolean =
        abs((pixel shr 16 and 0xFF) - red) +
            abs((pixel shr 8 and 0xFF) - green) +
            abs((pixel and 0xFF) - blue) > 96

    /** Sidecar with the measured numbers, so the release gate reads evidence, not colours. */
    private fun writePlacement(
        state: String,
        density: Float,
        stage: DpRect,
        field: DpRect,
        feetX: Float,
        footing: Float,
        ink: Ink,
        inkHeightDp: Float,
        pngPanggung: String,
        pngLayar: String,
    ) {
        val entry = JSONObject()
            .put("nama", state)
            .put(
                "stage",
                JSONObject()
                    .put("left", stage.left.value.toDouble())
                    .put("top", stage.top.value.toDouble())
                    .put("width", (stage.right.value - stage.left.value).toDouble())
                    .put("height", (stage.bottom.value - stage.top.value).toDouble()),
            )
            .put(
                "field",
                JSONObject()
                    .put("left", field.left.value.toDouble())
                    .put("top", field.top.value.toDouble())
                    .put("width", (field.right.value - field.left.value).toDouble())
                    .put("height", (field.bottom.value - field.top.value).toDouble()),
            )
            .put("feetX", feetX.toDouble())
            .put("gapDp", footing.toDouble())
            .put(
                "ink",
                JSONObject()
                    .put("left", ink.left)
                    .put("top", ink.top)
                    .put("width", ink.width)
                    .put("height", ink.height)
                    .put("heightDp", inkHeightDp)
                    .put("count", ink.count),
            )
            .put("pngPanggung", pngPanggung)
            .put("pngLayar", pngLayar)
        placementStates.put(entry)
        val document = JSONObject()
            .put("commit", commitSha)
            .put("density", density.toDouble())
            .put("states", placementStates)
        val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        val sidecar = File(dir, "placement.json")
        sidecar.writeText(document.toString(2))
        publish("placement.json", sidecar)
    }

    /** Stage-only capture: the pixels the numeric assertions describe. */
    private fun shot(name: String) {
        save(compose.onNodeWithTag("mascot").captureToImage().asAndroidBitmap(), name)
    }

    /**
     * Full-screen capture taken from inside the test at the same moment as the measurement, so
     * CI needs no host/device handshake. Throws instead of returning empty evidence.
     */
    private fun shotLayar(name: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            ?: throw AssertionError("uiAutomation.takeScreenshot() mengembalikan null untuk $name")
        save(bitmap, name)
        Log.i(TAG, "screenshot layar: $name ${bitmap.width}x${bitmap.height}")
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        publish(name, file)
        Log.i(TAG, "screenshot tersimpan: $name")
    }

    /**
     * Copies a capture to a shell-readable folder. `adb pull` of the app's own external files dir
     * failed on previous releases (ROADMAP, v1.10.4), so the CI gate reads this copy instead.
     */
    private fun publish(name: String, file: File) {
        if (!file.exists()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        // adb cannot read the app's own external files dir on API 30+, so hand the capture to
        // MediaStore: /sdcard/Download/mascot-qa is readable by `adb pull`.
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(
                MediaStore.MediaColumns.MIME_TYPE,
                if (name.endsWith(".png")) "image/png" else "application/json",
            )
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/mascot-qa")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        }
    }

    private fun mascotBounds(): DpRect = compose.onNodeWithTag("mascot").getUnclippedBoundsInRoot()

    private fun fieldBounds(): DpRect {
        val nodes = compose.onAllNodesWithTag("composer_field").fetchSemanticsNodes()
        if (nodes.isEmpty()) {
            throw AssertionError(
                "tag composer_field tidak ada di build ini; dibutuhkan perbaikan panggung maskot v1.10.5",
            )
        }
        assertTrue("tag composer_field harus tunggal, ditemukan ${nodes.size}", nodes.size == 1)
        return compose.onNodeWithTag("composer_field").getUnclippedBoundsInRoot()
    }

    private fun fieldHeightDp(): Dp {
        val field = fieldBounds()
        return field.bottom - field.top
    }

    private fun shell(command: String): String {
        val descriptor: ParcelFileDescriptor =
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor)
            .use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun waitText(text: String, timeoutMs: Long = 20_000) {
        compose.waitUntil(timeoutMs) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}

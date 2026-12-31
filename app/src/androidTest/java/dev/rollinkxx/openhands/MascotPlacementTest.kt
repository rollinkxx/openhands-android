package dev.rollinkxx.openhands

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpRect
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.rule.IntentsRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.rollinkxx.openhands.data.SettingsStore
import dev.rollinkxx.openhands.ui.MASCOT_FEET_X_FRACTION
import dev.rollinkxx.openhands.ui.MASCOT_STAGE_HEIGHT
import dev.rollinkxx.openhands.ui.MASCOT_STAGE_WIDTH
import okhttp3.mockwebserver.MockWebServer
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

/** Tolerance for the horizontal alignment of the soles with the field, in dp. */
private const val FEET_TOLERANCE_DP = 2f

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
    }

    @Test
    fun satuBarisPanggung100x76MenapakDiGarisKolom() {
        openRunningChat()
        assertPlacement("satu-baris")
        shot("mascot-01-satu-baris.png")
        hostShot("01-satu-baris")
    }

    @Test
    fun empatBarisDanChipTetapMenapak() {
        openRunningChat()
        val oneLine = fieldHeightDp()
        compose.onNodeWithTag("composer")
            .performTextReplacement("baris satu\nbaris dua\nbaris tiga\nbaris empat")
        compose.waitForIdle()
        val fourLines = fieldHeightDp()
        // Guards against a silently ignored input: without real growth the four-line state would
        // be the one-line state and the placement assertion below would prove nothing.
        assertTrue(
            "kolom tidak tumbuh saat 4 baris (1 baris=$oneLine dp, 4 baris=$fourLines dp)",
            fourLines - oneLine >= 30f,
        )
        awaitInk("empat-baris")
        assertPlacement("empat-baris")
        shot("mascot-02-empat-baris.png")
        hostShot("02-empat-baris")

        compose.onNodeWithTag("chat_list").performTouchInput { swipeDown() }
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
        awaitInk("chip-tampil")
        assertPlacement("chip-tampil")
        shot("mascot-03-chip.png")
    }

    @Test
    fun pilGambarTetapMenapak() {
        openRunningChat()
        intending(hasAction(Intent.ACTION_GET_CONTENT)).respondWith(
            ActivityResult(
                Activity.RESULT_OK,
                Intent().setData(Uri.parse("content://dev.rollinkxx.openhands.uji/kucing-uji.png")),
            ),
        )
        compose.onNodeWithText("Foto").performClick()
        try {
            waitText("Gambar: kucing-uji.png", 10_000)
        } catch (failure: Throwable) {
            shell("input keyevent KEYCODE_BACK")
            throw AssertionError(
                "pil gambar tidak muncul; intersepsi ACTION_GET_CONTENT gagal (batas harness, " +
                    "bukan bukti produk)",
                failure,
            )
        }
        awaitInk("pil-gambar")
        assertPlacement("pil-gambar")
        shot("mascot-04-pil.png")
    }

    @Test
    fun fontScale13PanggungTetap() {
        shell("settings put system font_scale 1.3")
        val probe = shell("settings get system font_scale").trim()
        assertEquals("font_scale tidak bisa dipasang, batas harness", "1.3", probe)
        openRunningChat()
        compose.waitUntil(10_000) { context.resources.configuration.fontScale >= 1.25f }
        awaitInk("font-1.3")
        assertPlacement("fontScale-1.3")
        shot("mascot-05-font-1.3.png")
    }

    private fun openRunningChat() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performClick()
        waitText("Selesai membaca README. Saya buat catatan kecil.")
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("mascot").fetchSemanticsNodes().isNotEmpty()
        }
        awaitInk("buka-chat")
    }

    /** Asserts the stage keeps its declared size and that its soles rest on the field's top edge. */
    private fun assertPlacement(state: String) {
        val stage = mascotBounds()
        val field = fieldBounds()
        val stageWidth = stage.right.value - stage.left.value
        val stageHeight = stage.bottom.value - stage.top.value
        val feetX = stage.left.value + MASCOT_FEET_X_FRACTION * stageWidth
        val fieldCenterX = (field.left.value + field.right.value) / 2f
        val footing = stage.bottom.value - field.top.value
        Log.i(
            TAG,
            "state=$state panggung=${stageWidth}x${stageHeight}dp landas=$footing" +
                "dp kaki=$feetX kolom=${field.left.value}..${field.right.value}dp",
        )
        assertEquals("[$state] lebar panggung (dp)", MASCOT_STAGE_WIDTH.value, stageWidth, STAGE_TOLERANCE_DP)
        assertEquals(
            "[$state] tinggi panggung (dp); 53 dp berarti masih terkoersi constraints induk",
            MASCOT_STAGE_HEIGHT.value,
            stageHeight,
            STAGE_TOLERANCE_DP,
        )
        assertEquals("[$state] dasar panggung vs garis atas kolom (dp)", 1f, footing, STAGE_TOLERANCE_DP)
        assertEquals("[$state] pusat kaki vs pusat kolom (dp)", fieldCenterX, feetX, FEET_TOLERANCE_DP)
    }

    private fun mascotBounds(): DpRect = compose.onNodeWithTag("mascot").getUnclippedBoundsInRoot()

    private fun fieldBounds(): DpRect {
        val nodes = compose.onAllNodesWithTag("composer_field").fetchSemanticsNodes()
        if (nodes.isEmpty()) {
            throw AssertionError(
                "tag composer_field tidak ada di build ini; dibutuhkan PR " +
                    "fix/maskot-panggung-required-size (tag dipasang pada kotak putih kolom)",
            )
        }
        assertTrue("tag composer_field harus tunggal, ditemukan ${nodes.size}", nodes.size == 1)
        return compose.onNodeWithTag("composer_field").getUnclippedBoundsInRoot()
    }

    private fun fieldHeightDp(): Float {
        val field = fieldBounds()
        return field.bottom.value - field.top.value
    }

    /** Fails when the stage holds no ink: a canvas that has not decoded a frame proves nothing. */
    private fun awaitInk(note: String) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        var ink = -1
        while (SystemClock.uptimeMillis() < deadline) {
            ink = inkPixels(compose.onNodeWithTag("mascot").captureToImage().asAndroidBitmap())
            if (ink > MIN_INK_PIXELS) {
                Log.i(TAG, "ink[$note]=$ink px (ambang $MIN_INK_PIXELS)")
                return
            }
            Thread.sleep(250)
        }
        throw AssertionError(
            "kanvas maskot kosong: ink[$note]=$ink px, butuh > $MIN_INK_PIXELS px " +
                "(frame belum ter-decode atau panggung terklip)",
        )
    }

    /** Counts pixels that differ from the region's dominant colour, i.e. the drawn sprite. */
    private fun inkPixels(bitmap: Bitmap): Int {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val histogram = HashMap<Int, Int>(4096)
        for (pixel in pixels) {
            val bucket = (pixel and 0x00E0E0E0)
            histogram[bucket] = (histogram[bucket] ?: 0) + 1
        }
        val dominant = histogram.maxByOrNull { it.value }?.key ?: return 0
        var ink = 0
        for (pixel in pixels) {
            val delta = abs((pixel shr 16 and 0xFF) - (dominant shr 16 and 0xFF)) +
                abs((pixel shr 8 and 0xFF) - (dominant shr 8 and 0xFF)) +
                abs((pixel and 0xFF) - (dominant and 0xFF))
            if (delta > 96) ink++
        }
        return ink
    }

    private fun shot(name: String) {
        try {
            val bitmap = compose.onNodeWithTag("mascot").captureToImage().asAndroidBitmap()
            val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
            FileOutputStream(File(dir, name)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (e: Exception) {
            Log.w(TAG, "screenshot panggung gagal: $name", e)
        }
    }

    /**
     * Asks the CI host to grab a full-screen `adb exec-out screencap` of this state and waits for
     * the handshake file. A local run without a host just logs and continues.
     */
    private fun hostShot(state: String) {
        val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        File(dir, "$state.request").writeText(state)
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (File(dir, "$state.done").exists()) {
                Log.i(TAG, "screencap host siap: $state")
                return
            }
            Thread.sleep(250)
        }
        Log.w(TAG, "host tidak mengambil screencap $state (dijalankan tanpa host?)")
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

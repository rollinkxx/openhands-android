package dev.rollinkxx.openhands.ui

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** One crouch, spin-jump and landing cycle of Kitsune Maple, in milliseconds. */
const val MASCOT_LOOP_MS = 5200

/** Playback speed of the pre-rendered Kitsune Maple frames. */
const val MASCOT_FPS = 20

/** Number of frames in assets/kitsune/frames.pack (MASCOT_LOOP_MS * MASCOT_FPS / 1000). */
const val MASCOT_FRAME_COUNT = 104

/** Size of the mascot stage; the fox's soles touch the bottom edge of the stage. */
val MASCOT_STAGE_WIDTH: Dp = 100.dp
val MASCOT_STAGE_HEIGHT: Dp = 76.dp

/**
 * Horizontal centre of the fox's soles inside the 250 x 190 px source frame, as a fraction of
 * the frame width (the fox stands left of the frame's centre: soles span px 65..152).
 */
const val MASCOT_FEET_X_FRACTION = 0.434f

/**
 * Kitsune Maple: an original 3D fox that floats, blinks, wags its tail, waves,
 * then spins and jumps while the agent works. The scene is the approved Three.js
 * animation (tools/kitsune/kitsune.js), pre-rendered into 104 transparent WebP
 * frames and packed into assets/kitsune/frames.pack. Playback is plain Compose
 * drawing, so it works on every device without WebView or WebGL.
 *
 * The frames are decoded only while [active] is true, one at a time on an IO
 * thread. The stage is 100 x 76 dp with the feet on the bottom edge at
 * [MASCOT_FEET_X_FRACTION], so the caller can rest it directly on the composer.
 */
@Composable
fun WorkingMascot(active: Boolean, modifier: Modifier = Modifier) {
    if (!active) return
    val assets = LocalContext.current.assets
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(assets) {
        val pack = withContext(Dispatchers.IO) { MascotFrames.load(assets) } ?: return@LaunchedEffect
        val start = SystemClock.uptimeMillis()
        while (isActive) {
            val elapsed = (SystemClock.uptimeMillis() - start) % MASCOT_LOOP_MS
            val index = ((elapsed * MASCOT_FPS) / 1000L).toInt().coerceIn(0, MASCOT_FRAME_COUNT - 1)
            val bitmap = withContext(Dispatchers.IO) { pack.decode(index) }
            if (bitmap != null) frame = bitmap
            delay(1000L / MASCOT_FPS)
        }
    }

    Canvas(
        modifier = modifier
            .testTag("mascot")
            .semantics {
                contentDescription = "Maskot rubah 3D Kitsune Maple sedang bergerak di atas kolom pesan"
            },
    ) {
        val image = frame ?: return@Canvas
        drawImage(
            image = image,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.High,
        )
    }
}

/** Frame pack reader for assets/kitsune/frames.pack ("KFM1" header, see tools/kitsune/pack_frames.py). */
private class MascotFrames(
    private val bytes: ByteArray,
    private val offsets: IntArray,
    private val lengths: IntArray,
) {
    fun decode(index: Int): ImageBitmap? {
        val offset = offsets[index]
        val length = lengths[index]
        val bitmap = BitmapFactory.decodeByteArray(bytes, offset, length) ?: return null
        return bitmap.asImageBitmap()
    }

    companion object {
        private const val MAGIC = 0x314D464B // "KFM1"

        fun load(assets: AssetManager): MascotFrames? = try {
            val bytes = assets.open("kitsune/frames.pack").use { it.readBytes() }
            require(bytes.size >= 8)
            val header = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
            require(header.int == MAGIC)
            val count = header.int
            require(count == MASCOT_FRAME_COUNT)
            val table = ByteBuffer.wrap(bytes, 8, count * 4).order(ByteOrder.LITTLE_ENDIAN)
            val lengths = IntArray(count) { table.int }
            val offsets = IntArray(count)
            var cursor = 8 + count * 4
            for (i in 0 until count) {
                require(lengths[i] > 0)
                offsets[i] = cursor
                cursor += lengths[i]
            }
            require(cursor == bytes.size)
            MascotFrames(bytes, offsets, lengths)
        } catch (_: Exception) {
            null
        }
    }
}

/** Total animation loop length in milliseconds. */
fun mascotLoopMs(): Int = MASCOT_LOOP_MS

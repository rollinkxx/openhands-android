package dev.rollinkxx.openhands.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Green robot that rises from behind the message box, lifts a barbell, holds it
 * and lowers it again. Frames and timings mirror mockup/make.py (27 frames, 2680 ms).
 */
data class MascotPose(
    val y: Float,
    val bar: Float = -9f,
    val tilt: Float = 0f,
    val sq: Float = 1f,
    val eye: Pair<String, String> = "open" to "open",
    val look: Pair<Float, Float> = 0f to 0f,
    val mouth: String = "line",
    val sweat: Boolean = false,
)

data class MascotFrame(val pose: MascotPose, val durationMs: Int)

private fun frame(
    y: Int,
    durationMs: Int,
    bar: Int = -9,
    tilt: Float = 0f,
    sq: Float = 1f,
    eye: Pair<String, String> = "open" to "open",
    look: Pair<Float, Float> = 0f to 0f,
    mouth: String = "line",
    sweat: Boolean = false,
) = MascotFrame(MascotPose(y.toFloat(), bar.toFloat(), tilt, sq, eye, look, mouth, sweat), durationMs)

val MASCOT_FRAMES: List<MascotFrame> = listOf(
    frame(810, 80, look = 0f to 0.8f),
    frame(802, 80, look = 0f to 0.8f, mouth = "o"),
    frame(794, 80, sq = 0.98f, look = -0.7f to 0.6f, mouth = "o"),
    frame(786, 80, sq = 0.97f, look = 0.7f to 0.6f, mouth = "o"),
    frame(779, 90, sq = 0.94f, look = 0f to 0.4f, mouth = "smile"),
    frame(781, 130, bar = -6, sq = 1.06f, eye = "focus" to "focus", look = 0f to 0.2f),
    frame(781, 80, bar = -11, tilt = 2f, sq = 1.05f, eye = "focus" to "focus", look = 0f to 0.1f, mouth = "grin"),
    frame(782, 80, bar = -33, tilt = -2f, eye = "focus" to "focus", look = 0f to -0.2f, mouth = "open", sweat = true),
    frame(783, 90, bar = -39, tilt = 2f, sq = 0.96f, eye = "wide" to "wide", look = 0f to -0.4f, mouth = "open", sweat = true),
    frame(783, 90, bar = -44, tilt = -2f, sq = 0.94f, eye = "wide" to "wide", look = 0f to -0.5f, mouth = "o", sweat = true),
    frame(782, 110, bar = -48, tilt = 1f, sq = 0.92f, eye = "star" to "star", mouth = "grin"),
    frame(781, 130, bar = -47, tilt = 3f, sq = 0.95f, eye = "happy" to "happy", mouth = "smile"),
    frame(781, 110, bar = -48, tilt = -2f, sq = 0.96f, look = 0.8f to 0f, mouth = "smile"),
    frame(781, 60, bar = -47, sq = 0.95f, eye = "closed" to "closed", mouth = "smile"),
    frame(781, 120, bar = -48, tilt = 2f, sq = 0.95f, look = 0.8f to 0.2f, mouth = "smile"),
    frame(780, 170, bar = -47, tilt = -3f, sq = 0.97f, eye = "open" to "happy", mouth = "smile"),
    frame(781, 140, bar = -48, tilt = 2f, sq = 0.95f, eye = "happy" to "happy", mouth = "grin"),
    frame(782, 90, bar = -43, tilt = 2f, sq = 0.96f, eye = "wide" to "wide", look = 0f to 0.2f, mouth = "open", sweat = true),
    frame(782, 80, bar = -39, tilt = -2f, sq = 0.98f, eye = "focus" to "focus", look = 0f to 0.3f, mouth = "open", sweat = true),
    frame(781, 80, bar = -33, tilt = 2f, sq = 1.02f, look = 0f to 0.5f, mouth = "open", sweat = true),
    frame(780, 70, bar = -10, tilt = 1f, sq = 1.07f, eye = "closed" to "closed", sweat = true),
    frame(780, 110, bar = -9, sq = 0.98f, look = 0f to 0.5f, mouth = "smile"),
    frame(781, 130, bar = -9, sq = 1.00f, look = -0.6f to 0.5f, mouth = "smile"),
    frame(790, 90, bar = -9, sq = 0.99f, look = 0f to 0.7f, mouth = "smile"),
    frame(800, 80, bar = -9, sq = 0.98f, look = 0f to 0.8f, mouth = "o"),
    frame(809, 80, bar = -9, sq = 0.98f, look = 0f to 0.8f),
    frame(816, 150, eye = "closed" to "closed"),
)

/** Index of the "hold" pose, used when animations are turned off. */
const val MASCOT_HOLD_INDEX = 11
const val MASCOT_LOOP_MS = 2680

private val BODY = Color(0xFF86A84D)
private val BODY_HI = Color(0xFFA0BE64)
private val BODY_LO = Color(0xFF66853C)
private val ARM = Color(0xFF6F8D41)
private val FACE = Color(0xFF22301A)
private val IRON = Color(0xFF20251A)
private val FOOT = Color(0xFF252B1B)
private val SWEAT = Color(0xFF76B4E8)
private val EYE_WHITE = Color(0xFFFBF7EF)
private val SPARK = Color(0xFFFFE27A)
private val GROUND = Color(0x331C1915)

/**
 * Draws the mascot in dp coordinates. [anchorX] is the foot anchor x; the canvas is
 * 84 x 104 dp and the composer top sits 64 dp below the canvas top, so pose.y = 776
 * puts the feet on the composer edge and pose.y = 816 hides the robot behind it.
 */
fun DrawScope.drawMascot(pose: MascotPose, anchorX: Float = 36f) {
    val x = anchorX
    val y = pose.y - 712f
    fun X(v: Float) = x + v
    fun Y(v: Float) = y + v

    fun rr(px: Float, py: Float, w: Float, h: Float, radius: Float, fill: Color) =
        drawRoundRect(fill, Offset(X(px), Y(py)), Size(w, h), CornerRadius(radius, radius))

    fun ellipse(l: Float, t: Float, r: Float, b: Float, fill: Color) =
        drawOval(fill, Offset(X(l), Y(t)), Size(r - l, b - t))

    fun ellipseStroke(l: Float, t: Float, r: Float, b: Float, color: Color, width: Float) =
        drawOval(color, Offset(X(l), Y(t)), Size(r - l, b - t), style = Stroke(width))

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float) =
        drawLine(color, Offset(X(x1), Y(y1)), Offset(X(x2), Y(y2)), strokeWidth = width, cap = StrokeCap.Round)

    fun poly(points: List<Pair<Float, Float>>, fill: Color, outline: Color? = null, outlineWidth: Float = 0f) {
        if (points.isEmpty()) return
        val path = Path()
        path.moveTo(X(points[0].first), Y(points[0].second))
        for (i in 1 until points.size) path.lineTo(X(points[i].first), Y(points[i].second))
        path.close()
        drawPath(path, fill)
        if (outline != null) {
            drawPath(path, outline, style = Stroke(outlineWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    fun rrot(cx: Float, cy: Float, w: Float, h: Float, ang: Float, fill: Color) {
        rotate(degrees = ang, pivot = Offset(X(cx), Y(cy))) {
            drawRect(fill, Offset(X(cx - w / 2f), Y(cy - h / 2f)), Size(w, h))
        }
    }

    val sq = pose.sq.coerceIn(0.86f, 1.14f)
    val eyes = pose.eye
    val lx = pose.look.first
    val ly = pose.look.second
    val bar = pose.bar
    val tilt = pose.tilt
    val lift = ((-bar - 9f) / 39f).coerceIn(0f, 1f)

    // Shadow on the ground.
    val sh = 21f + 2f * lift
    ellipse(-sh, -2f, sh, 5f, GROUND)
    // Feet stay on the ground.
    rr(-12f, -7f, 8f, 7f, 2.5f, FOOT)
    rr(4f, -7f, 8f, 7f, 2.5f, FOOT)

    // Body: squashes and stretches with the lift.
    val bw = 34f / sqrt(sq)
    val bh = 33f * sq - 3f * lift
    val top = -6f - bh
    rr(-bw / 2f, top, bw, bh, 13f, BODY)
    ellipse(-bw / 2f + 5f, top + 3f, -bw / 2f + 18f, top + 13f, BODY_HI)
    rr(-10f, -11.5f, 20f, 5.5f, 2.75f, BODY_LO)

    // Face.
    val ey = top + bh * 0.42f
    val my = ey + bh * 0.22f
    val ex = 7.3f

    fun eyeOpen(cx: Float, cy: Float, r: Float, pr: Float) {
        ellipse(cx - r, cy - r, cx + r, cy + r, EYE_WHITE)
        ellipseStroke(cx - r, cy - r, cx + r, cy + r, FACE, 1.1f)
        val lim = r - pr - 0.6f
        val px = (cx + lx * 0.85f).coerceIn(cx - lim, cx + lim)
        val py = (cy + ly * 0.85f).coerceIn(cy - lim, cy + lim)
        ellipse(px - pr, py - pr, px + pr, py + pr, FACE)
        val hl = 0.7f
        ellipse(px - pr * 0.35f - hl, py - pr * 0.45f - hl, px - pr * 0.35f + hl, py - pr * 0.45f + hl, Color.White)
    }

    for ((sgn, kind) in listOf(-1 to eyes.first, 1 to eyes.second)) {
        val cx = sgn * ex
        when (kind) {
            "open" -> eyeOpen(cx, ey, 3.3f, 1.45f)
            "wide" -> eyeOpen(cx, ey, 4.0f, 1.25f)
            "focus" -> {
                eyeOpen(cx, ey, 3.0f, 1.45f)
                line(cx + sgn * 3.7f, ey - 6.1f, cx - sgn * 2.9f, ey - 4.5f, FACE, 2.0f)
            }
            "happy" -> {
                val path = Path().apply {
                    moveTo(X(cx - 3.3f), Y(ey + 2.0f))
                    lineTo(X(cx), Y(ey - 2.2f))
                    lineTo(X(cx + 3.3f), Y(ey + 2.0f))
                }
                drawPath(path, FACE, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            "closed" -> line(cx - 3.0f, ey + 0.6f, cx + 3.0f, ey + 0.6f, FACE, 2.0f)
            "star" -> {
                val pts = ArrayList<Pair<Float, Float>>(8)
                for (i in 0 until 8) {
                    val ang = Math.toRadians((-90 + i * 45).toDouble())
                    val rad = if (i % 2 == 0) 4.4f else 1.5f
                    pts.add((cx + cos(ang).toFloat() * rad) to (ey + sin(ang).toFloat() * rad))
                }
                poly(pts, SPARK, FACE, 0.9f)
            }
        }
    }

    when (pose.mouth) {
        "line" -> line(-2.3f, my, 2.3f, my, FACE, 1.9f)
        "open" -> ellipse(-2.8f, my - 1.6f, 2.8f, my + 3.4f, FACE)
        "o" -> ellipseStroke(-2.0f, my - 1.8f, 2.0f, my + 2.6f, FACE, 1.8f)
        "smile" -> drawArc(
            color = FACE,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(X(-4.0f), Y(my - 2.8f)),
            size = Size(8.0f, 6.2f),
            style = Stroke(2.0f, cap = StrokeCap.Round),
        )
        "grin" -> drawArc(
            color = FACE,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(X(-3.9f), Y(my - 2.8f)),
            size = Size(7.8f, 6.6f),
        )
    }

    if (pose.sweat) {
        val sx = bw / 2f + 1.5f
        val sy = top + 4.5f
        ellipse(sx - 1.9f, sy - 0.8f, sx + 1.9f, sy + 3.0f, SWEAT)
        poly(listOf((sx - 1.3f) to (sy - 0.4f), (sx + 1.3f) to (sy - 0.4f), sx to (sy - 3.8f)), SWEAT)
    }

    // Barbell and arms.
    val a = Math.toRadians(tilt.toDouble())
    val ca = cos(a).toFloat()
    val sa = sin(a).toFloat()
    val barCx = 0f
    fun barPt(dist: Float): Pair<Float, Float> = (barCx + dist * ca) to (bar + dist * sa)

    val shoulderY = top + bh * 0.42f
    for (sgn in listOf(-1, 1)) {
        val h = barPt(sgn * 17f)
        line(sgn * (bw / 2f - 2.5f), shoulderY, h.first, h.second + 1.0f, ARM, 4.2f)
    }
    val e1 = barPt(-31f)
    val e2 = barPt(31f)
    line(e1.first, e1.second, e2.first, e2.second, IRON, 3.6f)
    for (sgn in listOf(-1, 1)) {
        for ((dist, w, h) in listOf(Triple(23f, 5f, 13f), Triple(28.8f, 7f, 19f))) {
            val c = barPt(sgn * dist)
            rrot(c.first, c.second, w, h, tilt, IRON)
        }
    }
    for (sgn in listOf(-1, 1)) {
        val h = barPt(sgn * 17f)
        rrot(h.first, h.second, 6.4f, 6.4f, tilt, FOOT)
    }
}

/**
 * Shows the robot only while [active]. With system animations turned off it shows
 * the static hold pose instead of looping.
 */
@Composable
fun WorkingMascot(active: Boolean, modifier: Modifier = Modifier) {
    val frames = remember { MASCOT_FRAMES }
    var index by remember { mutableIntStateOf(0) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        index = 0
        if (!ValueAnimator.areAnimatorsEnabled()) {
            index = MASCOT_HOLD_INDEX
            return@LaunchedEffect
        }
        while (isActive) {
            delay(frames[index].durationMs.toLong())
            index = (index + 1) % frames.size
        }
    }

    if (!active) return
    val pose = frames.getOrElse(index) { frames[MASCOT_HOLD_INDEX] }.pose
    Canvas(
        modifier
            .testTag("mascot")
            .semantics { contentDescription = "Maskot agen bekerja" },
    ) {
        val d = density
        scale(d, d, pivot = Offset.Zero) {
            drawMascot(pose)
        }
    }
}

/** Total loop length in milliseconds. */
fun mascotLoopMs(): Int = MASCOT_FRAMES.sumOf { it.durationMs }

internal fun clampUnit(v: Float): Float = min(1f, v.coerceAtLeast(0f))

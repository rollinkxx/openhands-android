package dev.rollinkxx.openhands.ui

import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.R
import dev.rollinkxx.openhands.ui.theme.Ink
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hirara (Mobile Legends: Bang Bang) shows her skills while the agent works:
 * Twin Fans: Ukifune, Meisen-e, Kaerazu, Infernal Torrent and Falling Maple.
 * Artwork and skill icons belong to Moonton; use only with permission for
 * distribution.
 */
private data class HiraraSkill(
    @DrawableRes val icon: Int,
    val name: String,
    val accent: Color,
    val petals: Boolean,
)

private val HIRARA_RED = Color(0xFFD83A2E)
private val HIRARA_BLUE = Color(0xFF3E8FB0)
private val HIRARA_GOLD = Color(0xFFE0A34A)

private val HIRARA_SKILLS = listOf(
    HiraraSkill(R.drawable.hirara_skill_passive, "Twin Fans: Ukifune", HIRARA_RED, true),
    HiraraSkill(R.drawable.hirara_skill_s1, "Meisen-e", HIRARA_RED, true),
    HiraraSkill(R.drawable.hirara_skill_s2, "Kaerazu", HIRARA_BLUE, true),
    HiraraSkill(R.drawable.hirara_skill_combo1, "Infernal Torrent", HIRARA_GOLD, true),
    HiraraSkill(R.drawable.hirara_skill_combo2, "Falling Maple", HIRARA_RED, true),
)

private const val HIRARA_SKILL_MS = 1200
const val MASCOT_LOOP_MS = HIRARA_SKILL_MS * 5

/** Roughly the character footprint aspect ratio (573 x 560). */
private const val HIRARA_ASPECT = 573f / 560f

/**
 * Shows Hirara only while [active]. Each step highlights one skill with flying
 * petals and fan arcs. With system animations turned off it shows a static
 * first-skill pose instead of cycling.
 */
@Composable
fun WorkingMascot(active: Boolean, modifier: Modifier = Modifier) {
    var skillIndex by remember { mutableIntStateOf(0) }
    val animationsOn = ValueAnimator.areAnimatorsEnabled()
    val transition = rememberInfiniteTransition(label = "hirara")
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "hiraraBob",
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "hiraraSpin",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "hiraraPulse",
    )

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        skillIndex = 0
        if (!animationsOn) return@LaunchedEffect
        while (isActive) {
            delay(HIRARA_SKILL_MS.toLong())
            skillIndex = (skillIndex + 1) % HIRARA_SKILLS.size
        }
    }

    if (!active) return
    val skill = HIRARA_SKILLS.getOrElse(skillIndex) { HIRARA_SKILLS[0] }
    val motion = if (animationsOn) 1f else 0f

    Box(
        modifier
            .testTag("mascot")
            .semantics { contentDescription = "Maskot Hirara memakai skill ${skill.name}" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height
            val cx = h * 0.50f
            val cy = h * 0.50f + (bob - 0.5f) * h * 0.04f * motion
            val accent = skill.accent
            val baseR = h * 0.31f

            // Aura behind the character.
            drawCircle(
                color = accent.copy(alpha = 0.10f + 0.07f * pulse * motion),
                radius = baseR + h * 0.06f * pulse * motion,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = accent.copy(alpha = 0.20f),
                radius = baseR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // Fan arcs sweep around her for each skill.
            rotate(spin * motion + skillIndex * 36f, pivot = Offset(cx, cy)) {
                val r = baseR * 1.14f
                drawArc(
                    color = accent.copy(alpha = 0.85f),
                    startAngle = 0f,
                    sweepAngle = 105f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = HIRARA_BLUE.copy(alpha = 0.55f),
                    startAngle = 180f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Falling maple petals orbit the fan arcs.
            if (skill.petals) {
                val count = 9
                for (i in 0 until count) {
                    val angleDeg = spin * 1.5f * motion + i * (360f / count)
                    val angle = Math.toRadians(angleDeg.toDouble())
                    val radius = baseR * (0.86f + 0.20f * sin((i * 1.7f + pulse * 3f).toDouble()).toFloat())
                    val px = cx + cos(angle).toFloat() * radius
                    val py = cy + sin(angle).toFloat() * radius
                    rotate(angleDeg + 35f, pivot = Offset(px, py)) {
                        drawOval(
                            color = if (i % 2 == 0) accent else HIRARA_RED,
                            topLeft = Offset(px - 3.4.dp.toPx(), py - 1.6.dp.toPx()),
                            size = Size(6.8.dp.toPx(), 3.2.dp.toPx()),
                        )
                    }
                }
            }
        }

        // Official character render.
        Image(
            painter = painterResource(R.drawable.hirara_mascot),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(HIRARA_ASPECT)
                .padding(bottom = (bob * 2.5f * motion).dp),
        )

        // Active skill icon and name.
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(58.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(Color.White, CircleShape)
                    .border(1.5.dp, Ink, CircleShape)
                    .padding(3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(skill.icon),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = skill.name,
                color = Ink,
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Total skill loop length in milliseconds. */
fun mascotLoopMs(): Int = MASCOT_LOOP_MS

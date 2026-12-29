package dev.rollinkxx.openhands.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun PaperBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "blobs")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drift",
    )
    val drift2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drift2",
    )

    Canvas(modifier = modifier) {
        val topCenter = Offset(
            size.width * (0.95f - 0.14f * drift),
            size.height * (0.02f + 0.08f * drift),
        )
        val topRadius = size.width * 0.66f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Tangerine.copy(alpha = 0.55f), Color.Transparent),
                center = topCenter,
                radius = topRadius,
            ),
            radius = topRadius,
            center = topCenter,
        )

        val bottomCenter = Offset(
            size.width * (-0.12f + 0.16f * drift2),
            size.height * (0.82f - 0.08f * drift2),
        )
        val bottomRadius = size.width * 0.58f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Coral.copy(alpha = 0.35f), Color.Transparent),
                center = bottomCenter,
                radius = bottomRadius,
            ),
            radius = bottomRadius,
            center = bottomCenter,
        )
    }
}

@Composable
fun Modifier.hardShadow(
    radius: Dp,
    color: Color = Ink,
    shift: Dp = 3.dp,
): Modifier {
    val density = LocalDensity.current
    val shiftPx = with(density) { shift.toPx() }
    val radiusPx = with(density) { radius.toPx() }
    return drawBehind {
        drawRoundRect(
            color = color,
            topLeft = Offset(shiftPx, shiftPx),
            size = size,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        )
    }
}

@Composable
fun OhLogo(size: Dp = 40.dp) {
    Box(
        modifier = Modifier
            .padding(end = 4.dp, bottom = 4.dp)
            .size(size),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .background(Tangerine, RoundedCornerShape(12.dp)),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Ink, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "OH",
                color = AmberSoft,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
fun Pill(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .border(1.5.dp, Ink, RoundedCornerShape(50))
            .background(Color.White, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun BubbleSurface(
    isUser: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isUser) 18.dp else 6.dp,
        bottomEnd = if (isUser) 6.dp else 18.dp,
    )
    Box(Modifier.padding(end = 3.dp, bottom = 3.dp)) {
        Box(
            modifier = Modifier
                .hardShadow(radius = 18.dp)
                .background(if (isUser) Tangerine else Color.White, shape)
                .border(1.5.dp, Ink, shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            content = content,
        )
    }
}

@Composable
fun CodeBlock(code: String, label: String? = null) {
    Box(Modifier.padding(end = 3.dp, bottom = 3.dp)) {
        Box(
            modifier = Modifier
                .hardShadow(radius = 14.dp, color = Tangerine)
                .background(Ink, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            androidx.compose.foundation.layout.Column {
                if (label != null) {
                    Text(
                        text = label.uppercase(),
                        color = Tangerine,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = code,
                    color = AmberSoft,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}

@Composable
fun ErrorCard(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 14.dp, color = Coral, shift = 2.dp)
            .background(Color.White, shape)
            .border(1.5.dp, ErrorRed, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            color = ErrorRed,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
        )
    }
}

@Composable
fun TypingBubble() {
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = 6.dp,
        bottomEnd = 18.dp,
    )
    val transition = rememberInfiniteTransition(label = "typing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "typingPhase",
    )
    Box(Modifier.padding(end = 3.dp, bottom = 3.dp)) {
        Row(
            modifier = Modifier
                .hardShadow(radius = 18.dp)
                .background(Color.White, shape)
                .border(1.5.dp, Ink, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { index ->
                val local = (phase + index * 0.15f) % 1f
                val lift = -5f * maxOf(0f, sin((local * PI).toFloat()))
                val dotAlpha = 0.35f + 0.65f * abs(sin((local * PI).toFloat()))
                Box(
                    modifier = Modifier
                        .offset(y = lift.dp)
                        .size(6.dp)
                        .alpha(dotAlpha)
                        .background(Ink, CircleShape),
                )
            }
        }
    }
}

@Composable
fun PaperTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else 6,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(modifier = modifier.padding(end = 3.dp, bottom = 3.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .hardShadow(radius = 18.dp, shift = 2.dp)
                .background(Color.White, shape)
                .border(1.5.dp, Ink, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, color = Muted, fontSize = 13.5.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Ink, fontSize = 13.5.sp, lineHeight = 19.sp),
                cursorBrush = SolidColor(Ink),
                singleLine = singleLine,
                maxLines = maxLines,
                visualTransformation = visualTransformation,
            )
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = Tangerine,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 50.dp, shift = 3.dp)
            .background(if (enabled) background else Color(0xFFE7DFD3), shape)
            .border(1.5.dp, Ink, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun PaperIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = Color.White,
) {
    Box(
        modifier = modifier
            .padding(end = 3.dp, bottom = 3.dp)
            .size(42.dp)
            .hardShadow(radius = 21.dp, shift = 2.dp)
            .background(background, CircleShape)
            .border(1.5.dp, Ink, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

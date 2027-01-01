package dev.rollinkxx.openhands.ui

import dev.rollinkxx.openhands.data.DailyQuota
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.ui.theme.AmberInk
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.GreenInk
import dev.rollinkxx.openhands.ui.theme.GreenSoft
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.RedInk
import dev.rollinkxx.openhands.ui.theme.RedSoft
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
                fontSize = AppType.chip.fontSize,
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
            fontSize = AppType.tiny.fontSize,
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
fun CopyChip(text: String, label: String = "Salin") {
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .border(1.dp, Ink, shape)
            .background(Color.White, shape)
            .clickable { clipboard.setText(AnnotatedString(text)) }
            // 12 sp plus 5 dp of vertical padding keeps the touch target at 24 dp (WCAG 2.5.8).
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(text = label, color = Ink, style = AppType.chip.copy(fontSize = AppType.meta.fontSize))
    }
}

/** Simple token colorer for code blocks (keywords, strings, comments, numbers). */
private fun highlightCode(code: String): AnnotatedString = buildAnnotatedString {
    val keywords = setOf(
        "fun", "val", "var", "class", "object", "import", "package", "return", "if", "else", "when", "for",
        "while", "true", "false", "null", "public", "private", "override", "suspend", "data", "interface",
        "def", "from", "class", "function", "const", "let", "export", "async", "await", "new", "this", "void",
    )
    val regex = Regex("\"(?:[^\"\\\\]|\\\\.)*\"|'(?:[^'\\\\]|\\\\.)*'|#[^\\n]*|//[^\\n]*|/\\*[\\s\\S]*?\\*/|\\b[A-Za-z_][A-Za-z0-9_]*\\b|\\b\\d+(?:\\.\\d+)?\\b")
    var last = 0
    for (match in regex.findAll(code)) {
        if (match.range.first > last) append(code.substring(last, match.range.first))
        val token = match.value
        val style = when {
            token.startsWith("//") || token.startsWith("#") || token.startsWith("/*") -> SpanStyle(color = Color(0xFF9A8F7E))
            token.startsWith("\"") || token.startsWith("'") -> SpanStyle(color = Color(0xFFB7E2A0))
            token[0].isDigit() -> SpanStyle(color = Color(0xFFFFC978))
            token in keywords -> SpanStyle(color = Tangerine, fontWeight = FontWeight.Bold)
            else -> null
        }
        if (style != null) withStyle(style) { append(token) } else append(token)
        last = match.range.last + 1
    }
    if (last < code.length) append(code.substring(last))
}

@Composable
fun QuoteChip(onClick: () -> Unit, label: String = "Kutip") {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .border(1.dp, Ink, shape)
            .background(Color.White, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(text = label, color = Ink, style = AppType.chip.copy(fontSize = AppType.meta.fontSize))
    }
}

@Composable
fun CodeBlock(code: String, label: String? = null, onQuote: (() -> Unit)? = null) {
    var expanded by remember(code) { mutableStateOf(false) }
    val long = code.length > 1500
    val shown = if (long && !expanded) code.take(1500) + "\n…" else code
    Box(Modifier.padding(end = 3.dp, bottom = 3.dp)) {
        Box(
            modifier = Modifier
                .hardShadow(radius = 14.dp, color = Tangerine)
                .background(Ink, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            androidx.compose.foundation.layout.Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (label != null) {
                        Text(
                            text = label.uppercase(),
                            color = Tangerine,
                            fontSize = AppType.tiny.fontSize,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (onQuote != null) {
                        QuoteChip(onClick = onQuote)
                        Spacer(Modifier.width(6.dp))
                    }
                    CopyChip(code)
                    if (long) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .border(1.dp, AmberSoft, RoundedCornerShape(50))
                                .clickable { expanded = !expanded }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = if (expanded) "Tutup" else "Lihat semua",
                                color = AmberSoft,
                                fontSize = AppType.tiny.fontSize,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = highlightCode(shown),
                    color = AmberSoft,
                    fontFamily = FontFamily.Monospace,
                    fontSize = AppType.tiny.fontSize,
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
            fontSize = AppType.meta.fontSize,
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
    testTag: String? = null,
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
                Text(text = placeholder, color = Muted, fontSize = AppType.chip.fontSize)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (testTag != null) Modifier.testTagCompat(testTag) else Modifier),
                textStyle = TextStyle(color = Ink, fontSize = AppType.chip.fontSize, lineHeight = 19.sp),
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
            fontSize = AppType.message.fontSize,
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

fun Modifier.testTagCompat(tag: String): Modifier = this.then(Modifier.testTag(tag))

fun Modifier.statusBarsPaddingCompat(): Modifier = this.then(Modifier.statusBarsPadding())

fun Modifier.navigationBarsPaddingCompat(): Modifier = this.then(Modifier.navigationBarsPadding())

@Composable
fun StatusBadge(status: Char, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        'A' -> GreenSoft to GreenInk
        'D' -> RedSoft to RedInk
        else -> AmberSoft to AmberInk
    }
    Box(
        modifier = modifier
            .size(22.dp)
            .background(bg, RoundedCornerShape(7.dp))
            .border(1.dp, Ink, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = status.toString(), color = fg, fontSize = AppType.tiny.fontSize, fontWeight = FontWeight.ExtraBold)
    }
}

fun quotaBadge(quota: DailyQuota?): String = when {
    quota == null -> "Kuota ..."
    quota.dailyLimit == null -> "Kuota harian: tak terbatas"
    else -> {
        val remaining = quota.remaining ?: (quota.dailyLimit - quota.usedToday).coerceAtLeast(0)
        "Sisa kuota $remaining/${quota.dailyLimit}"
    }
}

@Composable
fun TagPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .border(1.dp, Ink, RoundedCornerShape(50))
            .background(Paper, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text = text, color = Muted, fontSize = AppType.tiny.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(1.5.dp, Ink, RoundedCornerShape(50))
            .background(if (selected) Tangerine else Color.White, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = AppType.tiny.fontSize,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Muted,
        fontSize = AppType.tiny.fontSize,
        fontWeight = FontWeight.Bold,
        modifier = modifier,
    )
}

@Composable
fun SheetItem(text: String, onClick: () -> Unit, danger: Boolean = false, hint: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = text,
                color = if (danger) ErrorRed else Ink,
                fontSize = AppType.message.fontSize,
                fontWeight = FontWeight.SemiBold,
            )
            if (hint != null) {
                Text(text = hint, color = Muted, fontSize = AppType.tiny.fontSize, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
fun PaperSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0x661C1915))
                    .clickable(
                        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            val shape = RoundedCornerShape(26.dp)
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 13.dp, bottom = 13.dp)
                    .hardShadow(radius = 26.dp, shift = 4.dp)
                    .background(Paper, shape)
                    .border(1.5.dp, Ink, shape)
                    .clickable(
                        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Text(text = title, color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                content()
            }
        }
    }
}

@Composable
fun PaperDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(22.dp)
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 4.dp, bottom = 4.dp)
                .hardShadow(radius = 22.dp, shift = 3.dp)
                .background(Paper, shape)
                .border(1.5.dp, Ink, shape)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(text = title, color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
            content()
        }
    }
}

@Composable
fun DiffText(diff: String, modifier: Modifier = Modifier) {
    if (diff.isBlank()) {
        Text(
            text = "Tidak ada diff.",
            color = Muted,
            fontSize = AppType.meta.fontSize,
            modifier = modifier,
        )
        return
    }
    androidx.compose.foundation.layout.Column(modifier = modifier) {
        for (line in diff.lines()) {
            val bg = when {
                line.startsWith("+") && !line.startsWith("+++") -> GreenSoft
                line.startsWith("-") && !line.startsWith("---") -> RedSoft
                line.startsWith("@@") -> AmberSoft.copy(alpha = 0.45f)
                else -> Color.Transparent
            }
            Text(
                text = line.ifEmpty { " " },
                color = Ink,
                fontFamily = FontFamily.Monospace,
                fontSize = AppType.tiny.fontSize,
                lineHeight = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

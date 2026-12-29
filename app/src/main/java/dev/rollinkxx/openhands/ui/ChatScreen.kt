package dev.rollinkxx.openhands.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.OnlineGreen
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

sealed interface ChatItem {
    val id: Long
    data class User(override val id: Long, val text: String) : ChatItem
    data class Agent(override val id: Long, val text: String, val live: Boolean = false) : ChatItem
    data class Code(override val id: Long, val code: String) : ChatItem
    data class Typing(override val id: Long) : ChatItem
}

@Composable
fun ChatScreen() {
    val messages = remember {
        mutableStateListOf<ChatItem>(
            ChatItem.User(1, "Perbaiki bug login yang gagal saat token kedaluwarsa."),
            ChatItem.Agent(2, "Saya cek dulu alur refresh token di auth/."),
            ChatItem.Typing(3),
            ChatItem.Code(
                4,
                "# auth/session.py\ndef refresh(token):\n    if expired(token):\n        return None\n    return rotate(token)",
            ),
            ChatItem.Agent(5, "Ketemu: token dicabut tapi sesi tetap dipakai. Saya tambal sekarang.", live = true),
        )
    }
    var input by remember { mutableStateOf("") }
    var nextId by remember { mutableStateOf(100L) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        val userId = nextId++
        val typingId = nextId++
        messages.add(ChatItem.User(userId, text))
        messages.add(ChatItem.Typing(typingId))
        scope.launch {
            delay(1400)
            messages.removeAll { it.id == typingId }
            val replyId = nextId++
            messages.add(
                ChatItem.Agent(
                    replyId,
                    "Siap. Saya kerjakan \"$text\" di repo rollinkxx/allhands. Saya kabari lagi setelah tes selesai.",
                ),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper),
    ) {
        PaperBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize()) {
            StatusBar()
            AppHeader()
            ToolbarPills()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { item ->
                    Box(Modifier.animateItem()) {
                        MessageRow(item)
                    }
                }
            }
            ChipsRow()
            Composer(input = input, onInput = { input = it }, onSend = ::send)
        }
    }
}

@Composable
private fun PaperBackground(modifier: Modifier = Modifier) {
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
private fun StatusBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "9:41",
            color = Ink.copy(alpha = 0.78f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "5G  \u25AE\u25AE\u25AE  82%",
            color = Ink.copy(alpha = 0.78f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AppHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp, bottom = 4.dp)
                .size(40.dp),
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
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = "OpenHands",
                color = Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingDot()
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Agent aktif \u00B7 workspace rollinkxx",
                    color = Muted,
                    fontSize = 11.5.sp,
                )
            }
        }
    }
}

@Composable
private fun PulsingDot() {
    val transition = rememberInfiniteTransition(label = "online")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    Box(
        modifier = Modifier
            .size(7.dp)
            .alpha(pulse)
            .background(OnlineGreen, CircleShape),
    )
}

@Composable
private fun ToolbarPills() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Pill("\u25CF sandbox siap")
        Pill("branch main")
    }
}

@Composable
private fun Pill(label: String) {
    Box(
        modifier = Modifier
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
private fun MessageRow(item: ChatItem) {
    when (item) {
        is ChatItem.User -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopEnd,
        ) {
            BubbleSurface(isUser = true) {
                Text(
                    text = item.text,
                    color = Ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        is ChatItem.Agent -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            BubbleSurface(isUser = false) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = item.text,
                        color = Ink,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                    if (item.live) {
                        BlinkingCaret()
                    }
                }
            }
        }

        is ChatItem.Code -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            CodeBlock(item.code)
        }

        is ChatItem.Typing -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            TypingBubble()
        }
    }
}

@Composable
private fun Modifier.hardShadow(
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
private fun BubbleSurface(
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
private fun CodeBlock(code: String) {
    Box(Modifier.padding(end = 3.dp, bottom = 3.dp)) {
        Box(
            modifier = Modifier
                .hardShadow(radius = 14.dp, color = Tangerine)
                .background(Ink, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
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

@Composable
private fun BlinkingCaret() {
    val transition = rememberInfiniteTransition(label = "caret")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 450, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "caretAlpha",
    )
    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .size(width = 2.dp, height = 14.dp)
            .alpha(alpha)
            .background(Ink),
    )
}

@Composable
private fun TypingBubble() {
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
private fun ChipsRow() {
    val chips = listOf("Jalankan tes", "Lihat diff", "Buat PR", "Stop")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { label ->
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val shift by animateFloatAsState(
                targetValue = if (pressed) 2f else 0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "chipShift",
            )
            Box(
                modifier = Modifier
                    .offset(x = shift.dp, y = shift.dp)
                    .padding(end = 2.dp, bottom = 2.dp)
                    .hardShadow(radius = 50.dp, shift = if (pressed) 0.dp else 2.dp)
                    .background(Color.White, RoundedCornerShape(50))
                    .border(1.5.dp, Ink, RoundedCornerShape(50))
                    .clickable(interactionSource = source, indication = null) { }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            ) {
                Text(
                    text = label,
                    color = Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val plusSource = remember { MutableInteractionSource() }
        val plusPressed by plusSource.collectIsPressedAsState()
        val plusScale by animateFloatAsState(
            targetValue = if (plusPressed) 0.88f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            label = "plusScale",
        )
        Box(
            modifier = Modifier
                .padding(end = 3.dp, bottom = 3.dp)
                .scale(plusScale)
                .size(42.dp)
                .background(Color.White, CircleShape)
                .border(1.5.dp, Ink, CircleShape)
                .clickable(interactionSource = plusSource, indication = null) { },
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "+", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Medium)
        }

        val fieldShape = RoundedCornerShape(22.dp)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 2.dp, bottom = 2.dp)
                .hardShadow(radius = 22.dp, shift = 2.dp)
                .background(Color.White, fieldShape)
                .border(1.5.dp, Ink, fieldShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (input.isEmpty()) {
                Text(text = "Tulis perintah...", color = Muted, fontSize = 13.5.sp)
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Ink, fontSize = 13.5.sp),
                cursorBrush = SolidColor(Ink),
                maxLines = 4,
            )
        }

        SendButton(onClick = onSend)
    }
}

@Composable
private fun SendButton(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "sendScale",
    )
    Box(
        modifier = Modifier
            .padding(end = 3.dp, bottom = 3.dp)
            .scale(scale)
            .size(42.dp)
            .background(Coral, CircleShape)
            .border(1.5.dp, Ink, CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "Kirim",
            tint = Ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

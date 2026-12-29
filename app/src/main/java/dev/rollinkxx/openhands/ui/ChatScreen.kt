package dev.rollinkxx.openhands.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.ApiException
import dev.rollinkxx.openhands.data.ConversationSummary
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.OnlineGreen
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private enum class EntryKind { USER, AGENT, TOOL, RESULT, ERROR }

private data class ChatEntry(
    val id: String,
    val kind: EntryKind,
    val title: String?,
    val text: String,
)

@Composable
fun ChatScreen(
    api: OpenHandsApi,
    conversationId: String,
    onBack: () -> Unit,
) {
    var conversation by remember { mutableStateOf<ConversationSummary?>(null) }
    var entries by remember { mutableStateOf<List<ChatEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    suspend fun loadOnce() {
        try {
            val conv = api.getConversation(conversationId)
            if (conv != null) conversation = conv
            val events = api.searchEvents(conversationId)
            entries = buildEntries(events)
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat percakapan."
        }
    }

    fun refresh() {
        scope.launch { loadOnce() }
    }

    LaunchedEffect(conversationId) {
        while (isActive) {
            loadOnce()
            val running = conversation?.executionStatus == "running"
            delay(if (running) 2500 else 5000)
        }
    }

    val running = conversation?.executionStatus == "running"
    val showTyping = sending || running

    LaunchedEffect(entries.size, showTyping) {
        val count = entries.size + if (showTyping) 1 else 0
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        input = ""
        sending = true
        error = null
        scope.launch {
            try {
                try {
                    api.sendMessage(conversationId, text)
                } catch (e: ApiException) {
                    if (e.statusCode == 409) {
                        val sandboxId = conversation?.sandboxId
                        if (sandboxId != null) {
                            info = "Melanjutkan sandbox..."
                            api.resumeSandbox(sandboxId)
                            var tries = 0
                            while (tries < 15) {
                                delay(2000)
                                val conv = api.getConversation(conversationId)
                                if (conv != null) conversation = conv
                                if (conv?.sandboxStatus == "RUNNING") break
                                tries++
                            }
                            api.sendMessage(conversationId, text)
                        } else {
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
                delay(800)
                loadOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Gagal mengirim pesan."
                input = text
            } finally {
                sending = false
                info = null
            }
        }
    }

    val sandboxStatus = conversation?.sandboxStatus.orEmpty()
    val readOnly = sandboxStatus == "ERROR" || sandboxStatus == "MISSING"

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaperIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = conversation?.title?.takeIf { it.isNotBlank() } ?: "Percakapan",
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(
                                color = when {
                                    running -> OnlineGreen
                                    readOnly -> ErrorRed
                                    else -> Tangerine
                                },
                                shape = CircleShape,
                            ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = headerStatus(sandboxStatus, conversation?.executionStatus),
                        color = Muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            PaperIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = "Muat ulang",
                onClick = ::refresh,
            )
        }

        if (error != null) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                ErrorCard(error!!)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entries.isEmpty() && !showTyping) {
                item(key = "__empty") {
                    Text(
                        text = if (conversation == null) "Memuat percakapan..." else "Belum ada pesan.",
                        color = Muted,
                        fontSize = 13.sp,
                    )
                }
            }
            items(entries, key = { it.id }) { entry ->
                Box(Modifier.animateItem()) {
                    EntryRow(entry)
                }
            }
            if (showTyping) {
                item(key = "__typing") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                        TypingBubble()
                    }
                }
            }
        }

        if (info != null) {
            Text(
                text = info!!,
                color = Muted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }

        if (readOnly) {
            Text(
                text = "Sandbox tidak tersedia. Percakapan ini hanya bisa dibaca.",
                color = ErrorRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            )
        } else {
            Composer(input = input, onInput = { input = it }, onSend = ::send, sending = sending)
        }
    }
}

private fun headerStatus(sandbox: String, execution: String?): String {
    val sb = sandbox.ifBlank { "memuat..." }
    return if (execution.isNullOrBlank()) sb else "$sb \u00B7 $execution"
}

@Composable
private fun EntryRow(entry: ChatEntry) {
    when (entry.kind) {
        EntryKind.USER -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopEnd,
        ) {
            BubbleSurface(isUser = true) {
                Text(
                    text = entry.text,
                    color = Ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        EntryKind.AGENT -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            BubbleSurface(isUser = false) {
                Text(
                    text = entry.text,
                    color = Ink,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }

        EntryKind.TOOL -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            CodeBlock(entry.text, label = entry.title ?: "aksi agen")
        }

        EntryKind.RESULT -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            val shape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .padding(end = 3.dp, bottom = 3.dp)
                    .hardShadow(radius = 14.dp, shift = 2.dp)
                    .background(Color.White, shape)
                    .border(1.5.dp, Ink, shape)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                if (entry.title != null) {
                    Text(
                        text = entry.title,
                        color = Muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = entry.text,
                    color = Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        EntryKind.ERROR -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            ErrorCard(entry.text)
        }
    }
}

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    sending: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
                Text(text = "Tulis pesan...", color = Muted, fontSize = 13.5.sp)
            }
            androidx.compose.foundation.text.BasicTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier.fillMaxWidth(),
                textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 13.5.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink),
                maxLines = 4,
            )
        }

        SendButton(onClick = onSend, enabled = !sending)
    }
}

@Composable
private fun SendButton(onClick: () -> Unit, enabled: Boolean) {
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
            .background(if (enabled) Coral else Color(0xFFE7DFD3), CircleShape)
            .border(1.5.dp, Ink, CircleShape)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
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

private fun buildEntries(events: List<JSONObject>): List<ChatEntry> {
    val out = ArrayList<ChatEntry>()
    for ((index, e) in events.withIndex()) {
        val kind = e.optString("kind")
        val id = e.optString("id").ifEmpty { "evt-$index" }
        when (kind) {
            "MessageEvent" -> {
                val message = e.optJSONObject("llm_message") ?: continue
                val role = message.optString("role")
                val text = collectText(message.optJSONArray("content")).trim()
                if (text.isEmpty()) continue
                when (role) {
                    "user" -> out.add(ChatEntry(id, EntryKind.USER, null, text.take(4000)))
                    "assistant" -> out.add(ChatEntry(id, EntryKind.AGENT, null, text.take(4000)))
                }
            }

            "ActionEvent" -> {
                val tool = e.optString("tool_name").ifEmpty { "tool" }
                val detail = actionDetail(e.optJSONObject("action"))
                val text = if (detail.isBlank()) tool else "$tool\n$detail"
                out.add(ChatEntry(id, EntryKind.TOOL, "Aksi agen", text.take(600)))
            }

            "ObservationEvent" -> {
                val tool = e.optString("tool_name").ifEmpty { "tool" }
                val observation = e.optJSONObject("observation")
                val content = collectText(observation?.optJSONArray("content")).trim()
                val text = content.ifBlank { observation?.optString("output").orEmpty() }.trim()
                if (text.isNotEmpty()) {
                    out.add(ChatEntry(id, EntryKind.RESULT, "Hasil: $tool", text.take(500)))
                }
            }

            "ConversationErrorEvent", "AgentErrorEvent", "ServerErrorEvent" -> {
                val text = e.optString("detail")
                    .ifBlank { e.optString("message") }
                    .ifBlank { e.optString("error") }
                    .ifBlank { "Terjadi kesalahan di agen." }
                out.add(ChatEntry(id, EntryKind.ERROR, "Error", text.take(1000)))
            }
        }
    }
    // Keep event keys unique even if the server repeats an id across kinds.
    val seen = HashMap<String, Int>()
    return out.map { entry ->
        val count = seen.getOrDefault(entry.id, 0)
        seen[entry.id] = count + 1
        if (count == 0) entry else entry.copy(id = "${entry.id}-$count")
    }
}

private fun collectText(content: JSONArray?): String {
    if (content == null) return ""
    val parts = ArrayList<String>()
    for (i in 0 until content.length()) {
        val block = content.optJSONObject(i) ?: continue
        val text = block.optString("text")
        if (text.isNotEmpty()) parts.add(text)
    }
    return parts.joinToString("\n")
}

private fun actionDetail(action: JSONObject?): String {
    if (action == null) return ""
    for (key in listOf("command", "path", "query", "url", "message", "code")) {
        val value = action.optString(key)
        if (value.isNotBlank()) return value.take(500)
    }
    return ""
}

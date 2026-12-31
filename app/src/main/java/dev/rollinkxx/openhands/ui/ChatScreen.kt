package dev.rollinkxx.openhands.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.AgentWatchService
import dev.rollinkxx.openhands.data.AcpModel
import dev.rollinkxx.openhands.data.ApiException
import dev.rollinkxx.openhands.data.ConversationSummary
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.ProfileInfo
import dev.rollinkxx.openhands.ui.theme.AmberSoft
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
import kotlin.math.roundToInt

private const val EVENT_PAGE_SIZE = 100
private const val MAX_PENDING = 10

@Composable
fun ChatScreen(
    api: OpenHandsApi,
    conversationId: String,
    onBack: () -> Unit,
) {
    var conversation by remember { mutableStateOf<ConversationSummary?>(null) }
    var latestEvents by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var olderEvents by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var hasMore by remember { mutableStateOf(true) }
    var loadingOlder by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<List<String>>(emptyList()) }
    var outgoing by remember { mutableStateOf<List<OutgoingMessage>>(emptyList()) }
    var localMessageSeq by remember { mutableStateOf(0L) }
    var panelTab by remember { mutableStateOf<WorkTab?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var pickModel by remember { mutableStateOf(false) }
    var pickProfile by remember { mutableStateOf(false) }
    var profiles by remember { mutableStateOf<List<ProfileInfo>>(emptyList()) }
    var confirmDeleteSandbox by remember { mutableStateOf(false) }
    var confirmDeleteConversation by remember { mutableStateOf(false) }
    var exportText by remember { mutableStateOf<String?>(null) }
    var pickEffort by remember { mutableStateOf(false) }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var badge by remember { mutableStateOf(0) }
    var lastNewestId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // The phone back button returns to the chat (or closes the work panel) instead of exiting the app.
    BackHandler(enabled = true) {
        if (panelTab != null) panelTab = null else onBack()
    }

    val entries = remember(olderEvents, latestEvents) { buildEntries(olderEvents + latestEvents) }

    // Remove optimistic bubbles once the matching server events arrive.
    LaunchedEffect(latestEvents, olderEvents) {
        if (outgoing.isNotEmpty()) {
            val remaining = reconcileOutgoing(outgoing, olderEvents + latestEvents)
            if (remaining.size != outgoing.size) outgoing = remaining
        }
    }
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            info.totalItemsCount == 0 || (last != null && last.index >= info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + 48)
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) imageUri = uri
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val data = exportText
        if (uri != null && data != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray(Charsets.UTF_8)) }
                info = "Percakapan diekspor."
            } catch (_: Exception) {
                error = "Gagal menyimpan file ekspor."
            }
        }
        exportText = null
    }

    suspend fun loadOnce() {
        try {
            val conv = api.getConversation(conversationId)
            if (conv != null) conversation = conv
            val page = api.searchEvents(conversationId, limit = EVENT_PAGE_SIZE)
            latestEvents = page.items
            if (olderEvents.isEmpty()) {
                hasMore = page.nextPageId != null || page.items.size >= EVENT_PAGE_SIZE
            }
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat percakapan."
        }
    }

    suspend fun loadOlder() {
        val all = olderEvents + latestEvents
        val before = all.firstOrNull()?.optString("timestamp").orEmpty()
        if (before.isBlank()) {
            hasMore = false
            return
        }
        try {
            val page = api.searchEvents(conversationId, limit = EVENT_PAGE_SIZE, beforeTimestamp = before)
            if (page.items.isEmpty()) {
                hasMore = false
            } else {
                olderEvents = page.items + olderEvents
                hasMore = page.nextPageId != null || page.items.size >= EVENT_PAGE_SIZE
            }
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat pesan lama."
        }
    }

    fun refresh() {
        scope.launch { loadOnce() }
    }

    LaunchedEffect(conversationId) {
        while (isActive) {
            loadOnce()
            val running = conversation?.executionStatus == "running"
            delay(if (running) 1000 else 5000)
        }
    }

    val running = conversation?.executionStatus == "running"
    val showTyping = sending || running

    // Fast background check while this conversation runs. The service stops itself when done.
    LaunchedEffect(running) {
        if (running) AgentWatchService.start(context, conversationId)
    }

    val readOnly = conversation?.sandboxStatus == "ERROR" || conversation?.sandboxStatus == "MISSING"

    LaunchedEffect(running) {
        if (!running) pending = emptyList()
    }

    // Follow new messages when the user is at the bottom; count them when scrolled up.
    LaunchedEffect(entries.size, entries.lastOrNull()?.id) {
        val newest = entries.lastOrNull()?.id
        val previous = lastNewestId
        lastNewestId = newest
        val added = if (newest != null && previous != null && newest != previous) {
            val idx = entries.indexOfFirst { it.id == previous }
            if (idx >= 0) entries.size - idx - 1 else 1
        } else {
            0
        }
        if (newest != null && newest != previous) {
            if (atBottom) {
                delay(60)
                val total = listState.layoutInfo.totalItemsCount
                if (total > 0) listState.animateScrollToItem(total - 1)
                badge = 0
            } else if (added > 0) {
                badge += added
            }
        }
    }

    LaunchedEffect(showTyping) {
        if (showTyping && atBottom) {
            delay(60)
            val total = listState.layoutInfo.totalItemsCount
            if (total > 0) listState.animateScrollToItem(total - 1)
        }
    }

    // Show the user's own message at once; follow it when already at the bottom.
    LaunchedEffect(outgoing.size) {
        if (outgoing.isNotEmpty() && atBottom) {
            delay(60)
            val total = listState.layoutInfo.totalItemsCount
            if (total > 0) listState.animateScrollToItem(total - 1)
        }
    }

    suspend fun waitForSandboxRunning() {
        var tries = 0
        while (tries < 15) {
            delay(2000)
            val conv = api.getConversation(conversationId)
            if (conv != null) conversation = conv
            if (conv?.sandboxStatus == "RUNNING") break
            tries++
        }
    }

    suspend fun resumeAndSend(text: String, images: List<String>, sandboxId: String) {
        info = "Melanjutkan sandbox..."
        api.resumeSandbox(sandboxId)
        waitForSandboxRunning()
        val retried = api.sendMessage(conversationId, text, imageUrls = images)
        if (!retried.success) {
            throw ApiException(400, retried.message?.takeIf { it.isNotBlank() } ?: "Pesan tidak terkirim ke agen. Coba lagi.")
        }
    }

    suspend fun sendDirect(text: String, images: List<String> = emptyList()) {
        var result = try {
            api.sendMessage(conversationId, text, imageUrls = images)
        } catch (e: ApiException) {
            if (e.statusCode == 409) {
                val sandboxId = conversation?.sandboxId ?: api.getConversation(conversationId)?.sandboxId
                if (sandboxId == null) throw e
                resumeAndSend(text, images, sandboxId)
                return
            } else {
                throw e
            }
        }
        if (!result.success) {
            // The API can answer 200 with success=false (for example when the sandbox
            // paused between polls). Never drop the message silently: resume and retry once,
            // otherwise throw so the text goes back to the composer.
            val hint = (result.message.orEmpty() + " " + result.sandboxStatus.orEmpty()).lowercase()
            if (hint.contains("pause") || hint.contains("not running") || hint.contains("stopped")) {
                val sandboxId = conversation?.sandboxId ?: api.getConversation(conversationId)?.sandboxId
                if (sandboxId != null) {
                    resumeAndSend(text, images, sandboxId)
                    return
                }
            }
            throw ApiException(400, result.message?.takeIf { it.isNotBlank() } ?: "Pesan tidak terkirim ke agen. Coba lagi.")
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        if (pending.size >= MAX_PENDING) {
            error = "Antrean penuh (maksimal $MAX_PENDING pesan)."
            return
        }
        val attached = imageUri
        if (attached != null && conversation?.executionStatus == "running") {
            error = "Gambar hanya bisa dikirim saat agen tidak berjalan."
            return
        }
        // Show the bubble right away and keep it until the server event matches it.
        val baseline = userMessageIds(olderEvents + latestEvents)
        val localId = "local-${localMessageSeq++}"
        outgoing = outgoing + OutgoingMessage(localId, text, baseline)
        input = ""
        sending = true
        error = null
        scope.launch {
            var confirmDirect = false
            try {
                val images = if (attached != null) listOfNotNull(uriToDataUrl(context, attached)) else emptyList()
                if (attached != null && images.isEmpty()) {
                    error = "Gagal membaca gambar."
                    input = text
                    outgoing = outgoing.filterNot { it.id == localId }
                    return@launch
                }
                imageUri = null
                // Refresh the status first: a stale "running" flag must not put the
                // message into the pending queue after the agent has already stopped.
                val fresh = try {
                    api.getConversation(conversationId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (fresh != null) conversation = fresh
                val isRunning = (fresh ?: conversation)?.executionStatus == "running"
                var useDirect = !isRunning
                if (isRunning) {
                    var queuedOk = false
                    try {
                        val queued = api.queuePendingMessage(conversationId, text)
                        if (queued.queued) {
                            pending = pending + text
                            imageUri = attached
                            info = "Pesan masuk antrean. Dikirim saat agen siap."
                            queuedOk = true
                        }
                    } catch (e: ApiException) {
                        when (e.statusCode) {
                            429 -> {
                                error = "Antrean penuh (maksimal $MAX_PENDING pesan)."
                                input = text
                                outgoing = outgoing.filterNot { it.id == localId }
                                return@launch
                            }
                            400, 422, 404 -> Unit // Older server without the queue: send directly.
                            else -> throw e
                        }
                    }
                    if (!queuedOk) useDirect = true
                }
                if (useDirect) {
                    sendDirect(text, images)
                    confirmDirect = true
                }
            } catch (e: CancellationException) {
                outgoing = outgoing.filterNot { it.id == localId }
                throw e
            } catch (e: Exception) {
                outgoing = outgoing.filterNot { it.id == localId }
                error = e.message ?: "Gagal mengirim pesan."
                input = text
            } finally {
                sending = false
                info = null
            }
            if (confirmDirect) {
                // Pull the real event and the new running status without waiting for the slow idle poll.
                repeat(3) { attempt ->
                    delay(if (attempt == 0) 500 else 900)
                    loadOnce()
                }
            }
        }
    }

    fun startExport() {
        scope.launch {
            try {
                exportText = api.exportConversation(conversationId)
                exportLauncher.launch("openhands-${conversationId.take(8)}.json")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Gagal mengekspor percakapan."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPaddingCompat(),
    ) {
        val tab = panelTab
        if (tab != null) {
            WorkPanel(
                api = api,
                conversationId = conversationId,
                conversation = conversation,
                tab = tab,
                onTabChange = { panelTab = it },
                onBack = { panelTab = null },
                onRefreshConversation = { refresh() },
            )
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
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
                        text = headerStatus(conversation?.sandboxStatus.orEmpty(), conversation?.executionStatus),
                        color = Muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            PaperIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = "Muat ulang",
                onClick = ::refresh,
            )
            Spacer(Modifier.width(6.dp))
            PaperIconButton(
                icon = Icons.Filled.MoreVert,
                contentDescription = "Menu percakapan",
                onClick = { menuOpen = true },
            )
        }

        val conv = conversation
        if (conv != null && (!conv.llmModel.isNullOrBlank() || conv.cost > 0.0 || conv.pullRequests.isNotEmpty())) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!conv.llmModel.isNullOrBlank()) TagPill(conv.llmModel!!)
                if (conv.cost > 0.0) TagPill("Biaya ${formatCost(conv.cost)}")
                if (conv.tokens > 0) TagPill("${formatTokens(conv.tokens)} token")
                for (pr in conv.pullRequests) TagPill("PR #${pr.number}")
            }
        }

        if (error != null) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                ErrorCard(error!!)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTagCompat("chat_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (running) 76.dp else 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hasMore && (olderEvents.isNotEmpty() || latestEvents.isNotEmpty())) {
                item(key = "__older") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SelectChip(
                            label = if (loadingOlder) "Memuat pesan lama..." else "Muat pesan lama",
                            selected = false,
                            onClick = {
                                if (!loadingOlder) {
                                    loadingOlder = true
                                    scope.launch {
                                        loadOlder()
                                        loadingOlder = false
                                    }
                                }
                            },
                        )
                    }
                }
            }
            if (entries.isEmpty() && outgoing.isEmpty() && !showTyping) {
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
                    EntryRow(entry, onOpenChanges = { panelTab = WorkTab.CHANGES })
                }
            }
            items(outgoing, key = { it.id }) { item ->
                Box(Modifier.fillMaxWidth().animateItem(), contentAlignment = Alignment.TopEnd) {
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
            }
            if (showTyping) {
                item(key = "__typing") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                        TypingBubble()
                    }
                }
            }
        }
            if (badge > 0 || !atBottom) {
                val shape = RoundedCornerShape(50)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 10.dp)
                        .hardShadow(radius = 50.dp, shift = 2.dp)
                        .background(Tangerine, shape)
                        .border(1.5.dp, Ink, shape)
                        .clickable {
                            badge = 0
                            scope.launch {
                                val total = listState.layoutInfo.totalItemsCount
                                if (total > 0) listState.animateScrollToItem(total - 1)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("\u2193", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    if (badge > 0) {
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .background(Coral, CircleShape)
                                .border(1.dp, Ink, CircleShape)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = if (badge > 99) "99+" else badge.toString(),
                                color = Ink,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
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
            if (pending.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (running) 76.dp else 18.dp, end = 18.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = "Antre ${pending.size}/$MAX_PENDING",
                        color = Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    for ((index, queued) in pending.withIndex()) {
                        Text(
                            text = "${index + 1}. ${queued.take(80)}",
                            color = Muted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            var composerFieldBounds by remember { mutableStateOf<Rect?>(null) }
            var anchorBounds by remember { mutableStateOf<Rect?>(null) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
            ) {
                Composer(
                    input = input,
                    onInput = { input = it },
                    onSend = ::send,
                    sending = sending,
                    imageName = imageUri?.lastPathSegment,
                    onPickImage = { pickImage.launch("image/*") },
                    onClearImage = { imageUri = null },
                    fieldModifier = Modifier.onGloballyPositioned { composerFieldBounds = it.boundsInRoot() },
                )
                // Kitsune Maple (3D fox, 100 x 76 dp) visibly stands on the composer field's top
                // border while the agent works. Its stage is placed from the field's measured
                // bounds, so the soles rest on the field itself (centred on the field, not on the
                // Foto-field-send row) even when the input grows or an image pill is attached.
                // Declared after the composer so the feet draw on the border instead of being
                // cut by it, and matchParentSize keeps the 76 dp height out of the layout, so
                // the composer row does not move up and the chat list keeps its height.
                if (running) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .onGloballyPositioned { anchorBounds = it.boundsInRoot() },
                    ) {
                        val anchor = anchorBounds
                        val field = composerFieldBounds
                        if (anchor != null && field != null) {
                            val density = LocalDensity.current
                            val stageWidth = with(density) { MASCOT_STAGE_WIDTH.toPx() }
                            val stageHeight = with(density) { MASCOT_STAGE_HEIGHT.toPx() }
                            val overlap = with(density) { 1.dp.toPx() }
                            val fieldCenterX = field.left - anchor.left + field.width / 2f
                            val stageX = fieldCenterX - stageWidth * MASCOT_FEET_X_FRACTION
                            val stageY = field.top - anchor.top - stageHeight + overlap
                            // requiredSize, not size: the matchParentSize Box around the mascot is
                            // only as tall as the composer row, and size() would clamp the stage to it.
                            WorkingMascot(
                                active = true,
                                modifier = Modifier
                                    .offset { IntOffset(stageX.roundToInt(), stageY.roundToInt()) }
                                    .requiredSize(width = MASCOT_STAGE_WIDTH, height = MASCOT_STAGE_HEIGHT),
                            )
                        }
                    }
                }
            }
        }
    }

    if (menuOpen) {
        PaperSheet(title = "Menu percakapan", onDismiss = { menuOpen = false }) {
            SheetItem("Panel kerja (File, Perubahan, Plan)", onClick = {
                menuOpen = false
                panelTab = WorkTab.FILES
            })
            val models = conversation?.acpModels.orEmpty()
            if (models.isNotEmpty()) {
                SheetItem("Ganti model", hint = conversation?.llmModel, onClick = {
                    menuOpen = false
                    pickModel = true
                })
            }
            SheetItem("Ganti profil", onClick = {
                menuOpen = false
                scope.launch {
                    try {
                        profiles = api.listProfiles()
                        pickProfile = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.message ?: "Gagal memuat profil."
                    }
                }
            })
            SheetItem("Ubah effort agen", hint = "Atur tingkat usaha reasoning agen", onClick = {
                menuOpen = false
                pickEffort = true
            })
            val uiUrl = conversation?.conversationUiUrl
            if (!uiUrl.isNullOrBlank()) {
                SheetItem("Buka di browser", hint = uiUrl, onClick = {
                    menuOpen = false
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uiUrl)))
                    } catch (_: Exception) {
                        error = "Tidak bisa membuka browser."
                    }
                })
            }
            if (running) {
                SheetItem("Hentikan agen", danger = true, hint = "Lewat organisasi aktif", onClick = {
                    menuOpen = false
                    scope.launch {
                        try {
                            val (orgs, _) = api.listOrganizations()
                            val org = orgs.firstOrNull()
                            if (org == null) {
                                error = "Tidak ada organisasi untuk menghentikan agen."
                            } else {
                                api.stopOrgConversation(org.id, conversationId)
                                info = "Permintaan berhenti dikirim."
                                loadOnce()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = friendlyError(e.message) ?: "Gagal menghentikan agen."
                        }
                    }
                })
            }
            SheetItem("Ekspor percakapan", onClick = {
                menuOpen = false
                startExport()
            })
            val sandboxId = conversation?.sandboxId
            if (!sandboxId.isNullOrBlank() && conversation?.sandboxStatus == "RUNNING") {
                SheetItem("Jeda sandbox", onClick = {
                    menuOpen = false
                    scope.launch {
                        try {
                            api.pauseSandbox(sandboxId)
                            info = "Sandbox dijeda."
                            loadOnce()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Gagal menjeda sandbox."
                        }
                    }
                })
            }
            if (!sandboxId.isNullOrBlank()) {
                SheetItem("Hapus sandbox", danger = true, onClick = {
                    menuOpen = false
                    confirmDeleteSandbox = true
                })
            }
            SheetItem("Hapus percakapan", danger = true, onClick = {
                menuOpen = false
                confirmDeleteConversation = true
            })
        }
    }

    if (pickEffort) {
        PaperDialog(title = "Ubah effort agen", onDismiss = { pickEffort = false }) {
            Text(
                text = "Pilih tingkat usaha reasoning untuk giliran berikutnya.",
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(8.dp))
            for (effort in listOf("low", "medium", "high")) {
                SheetItem(text = effort.replaceFirstChar { it.uppercase() }, onClick = {
                    pickEffort = false
                    scope.launch {
                        try {
                            api.switchEffort(conversationId, effort)
                            info = "Effort diganti ke $effort."
                            loadOnce()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = friendlyError(e.message) ?: "Gagal mengganti effort."
                        }
                    }
                })
            }
            DialogActions(confirmLabel = "Tutup", onDismiss = { pickEffort = false }, onConfirm = { pickEffort = false })
        }
    }

    if (pickModel) {
        val models = conversation?.acpModels.orEmpty()
        PaperDialog(title = "Ganti model", onDismiss = { pickModel = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (models.isEmpty()) {
                    Text("Model tidak tersedia untuk percakapan ini.", color = Muted, fontSize = 12.sp)
                }
                for (model in models) {
                    AcpRow(model = model, selected = model.id == conversation?.llmModel) {
                        pickModel = false
                        scope.launch {
                            try {
                                api.switchModel(conversationId, model.id)
                                info = "Model diganti ke ${model.name ?: model.id}."
                                loadOnce()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = e.message ?: "Gagal mengganti model."
                            }
                        }
                    }
                }
            }
            DialogActions(confirmLabel = "Tutup", onDismiss = { pickModel = false }, onConfirm = { pickModel = false })
        }
    }

    if (pickProfile) {
        PaperDialog(title = "Ganti profil", onDismiss = { pickProfile = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (profiles.isEmpty()) {
                    Text("Belum ada profil di akun ini.", color = Muted, fontSize = 12.sp)
                }
                for (profile in profiles) {
                    SheetItem(
                        text = profile.name,
                        hint = profile.model,
                        onClick = {
                            pickProfile = false
                            scope.launch {
                                try {
                                    api.switchProfile(conversationId, profile.name)
                                    info = "Profil diganti ke ${profile.name}."
                                    loadOnce()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    error = e.message ?: "Gagal mengganti profil."
                                }
                            }
                        },
                    )
                }
            }
            DialogActions(confirmLabel = "Tutup", onDismiss = { pickProfile = false }, onConfirm = { pickProfile = false })
        }
    }

    if (confirmDeleteSandbox) {
        PaperDialog(title = "Hapus sandbox?", onDismiss = { confirmDeleteSandbox = false }) {
            Text(
                text = "Sandbox akan dihapus. Data di dalam sandbox tidak bisa dipulihkan.",
                color = Muted,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Hapus",
                danger = true,
                onDismiss = { confirmDeleteSandbox = false },
                onConfirm = {
                    confirmDeleteSandbox = false
                    val sandboxId = conversation?.sandboxId
                    if (!sandboxId.isNullOrBlank()) {
                        scope.launch {
                            try {
                                api.deleteSandbox(sandboxId)
                                info = "Sandbox dihapus."
                                loadOnce()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = e.message ?: "Gagal menghapus sandbox."
                            }
                        }
                    }
                },
            )
        }
    }

    if (confirmDeleteConversation) {
        PaperDialog(title = "Hapus percakapan?", onDismiss = { confirmDeleteConversation = false }) {
            Text(
                text = "Percakapan \"${conversation?.title ?: conversationId}\" akan dihapus dari akun OpenHands Cloud.",
                color = Muted,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Hapus",
                danger = true,
                onDismiss = { confirmDeleteConversation = false },
                onConfirm = {
                    confirmDeleteConversation = false
                    scope.launch {
                        try {
                            api.deleteConversation(conversationId)
                            onBack()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Gagal menghapus percakapan."
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun AcpRow(model: AcpModel, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = model.name ?: model.id,
                color = Ink,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
            if (model.name != null && model.name != model.id) {
                Text(model.id, color = Muted, fontSize = 11.sp)
            }
        }
        if (selected) {
            Text("Aktif", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun headerStatus(sandbox: String, execution: String?): String {
    val sb = when (sandbox.lowercase()) {
        "" -> "memuat..."
        "running" -> "Sandbox berjalan"
        "paused" -> "Sandbox dijeda"
        "missing" -> "Sandbox tidak ada"
        "error" -> "Sandbox bermasalah"
        "starting" -> "Menyiapkan sandbox"
        else -> "Sandbox $sandbox"
    }
    val ex = when (execution?.lowercase()) {
        null, "" -> null
        "running" -> "tugas berjalan"
        "finished" -> "tugas selesai"
        "waiting_for_sandbox" -> "menunggu sandbox"
        "error" -> "tugas gagal"
        else -> "tugas $execution"
    }
    return if (ex == null) sb else "$sb \u00B7 $ex"
}

private fun uriToDataUrl(context: android.content.Context, uri: Uri): String? {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 4 * 1024 * 1024) return null
        "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun EntryRow(entry: ChatEntry, onOpenChanges: () -> Unit) {
    when (entry.kind) {
        EntryKind.USER -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopEnd,
        ) {
            BubbleSurface(isUser = true) {
                ExpandableMessageText(text = entry.text, markdown = false, bold = true)
            }
        }

        EntryKind.AGENT -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            BubbleSurface(isUser = false) {
                ExpandableMessageText(text = entry.text, markdown = true)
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
                ExpandableMessageText(text = entry.text, markdown = false, mono = true)
            }
        }

        EntryKind.FILE_CHANGES -> FileChangesCard(entry.files, onOpenChanges)

        EntryKind.MARKER -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "\u00B7 ${entry.text} \u00B7",
                color = Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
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
private fun ExpandableMessageText(
    text: String,
    markdown: Boolean,
    mono: Boolean = false,
    bold: Boolean = false,
) {
    var expanded by remember(text) { mutableStateOf(false) }
    val long = text.length > 1500
    val shown = if (long && !expanded) text.take(1500) + "…" else text
    Column {
        if (markdown) {
            MarkdownText(text = shown)
        } else {
            Text(
                text = shown,
                color = Ink,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                fontSize = if (mono) 11.sp else 14.sp,
                lineHeight = if (mono) 16.sp else 20.sp,
                fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
            )
        }
        if (long || text.length > 500) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (long) {
                    SelectChip(
                        label = if (expanded) "Tutup" else "Lihat semua (${text.length} karakter)",
                        selected = false,
                        onClick = { expanded = !expanded },
                    )
                }
                CopyChip(text)
            }
        }
    }
}

@Composable
private fun MarkdownText(text: String) {
    val lines = text.lines()
    val codeFence = "```"
    var inCode = false
    val codeLines = mutableListOf<String>()
    Column {
        for (line in lines) {
            if (line.trimStart().startsWith(codeFence)) {
                if (inCode) {
                    // render code block
                    val code = codeLines.joinToString("\n")
                    CodeBlock(code, label = "kode")
                    codeLines.clear()
                    inCode = false
                } else {
                    inCode = true
                }
                continue
            }
            if (inCode) {
                codeLines.add(line)
                continue
            }
            if (line.isBlank()) {
                Spacer(Modifier.height(4.dp))
                continue
            }
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("### ") -> Text(trimmed.removePrefix("### "), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
                trimmed.startsWith("## ") -> Text(trimmed.removePrefix("## "), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
                trimmed.startsWith("# ") -> Text(trimmed.removePrefix("# "), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Row {
                    Text("\u2022 ", color = Muted, fontSize = 14.sp)
                    InlineMarkdown(trimmed.substring(2), Modifier.weight(1f))
                }
                else -> InlineMarkdown(trimmed, Modifier.fillMaxWidth())
            }
        }
        if (inCode && codeLines.isNotEmpty()) {
            CodeBlock(codeLines.joinToString("\n"), label = "kode")
        }
    }
}

@Composable
private fun InlineMarkdown(text: String, modifier: Modifier = Modifier) {
    val annotated = buildAnnotatedString {
        var i = 0
        val n = text.length
        while (i < n) {
            when {
                i + 1 < n && text[i] == '*' && text[i + 1] == '*' -> {
                    val end = text.indexOf("**", i + 2)
                    if (end != -1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(i + 2, end)) }
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end != -1) {
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0xFFF0EAE0))) { append(text.substring(i + 1, end)) }
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                else -> {
                    append(text[i]); i++
                }
            }
        }
    }
    Text(
        text = annotated,
        color = Ink,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        modifier = modifier,
    )
}

@Composable
private fun FileChangesCard(files: List<FileChange>, onOpenChanges: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 16.dp, shift = 2.dp)
            .background(Color.White, shape)
            .border(1.5.dp, Ink, shape)
            .clickable(onClick = onOpenChanges)
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Text(
            text = "${files.size} file berubah",
            color = Ink,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val modified = countStatus(files, 'M')
            val added = countStatus(files, 'A')
            val deleted = countStatus(files, 'D')
            if (modified > 0) {
                StatusBadge('M')
                Spacer(Modifier.width(3.dp))
                Text("$modified", color = Ink, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            if (added > 0) {
                StatusBadge('A')
                Spacer(Modifier.width(3.dp))
                Text("$added", color = Ink, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            if (deleted > 0) {
                StatusBadge('D')
                Spacer(Modifier.width(3.dp))
                Text("$deleted", color = Ink, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "Lihat di Perubahan \u2192",
                color = Ink,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Composer(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    sending: Boolean,
    imageName: String?,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    fieldModifier: Modifier = Modifier,
) {
    Column(Modifier.fillMaxWidth()) {
    if (imageName != null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
            TagPill("Gambar: ${imageName.take(24)}")
            Spacer(Modifier.width(6.dp))
            SelectChip("Buang gambar", selected = false, onClick = onClearImage)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 0.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .border(1.5.dp, Ink, CircleShape)
                .background(Color.White, CircleShape)
                .clickable(onClick = onPickImage)
                .padding(horizontal = 8.dp, vertical = 7.dp),
        ) {
            Text("Foto", color = Ink, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
        val fieldShape = RoundedCornerShape(22.dp)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 2.dp, bottom = 2.dp)
                .then(fieldModifier)
                .testTagCompat("composer_field")
                .hardShadow(radius = 22.dp, shift = 2.dp)
                .background(Color.White, fieldShape)
                .border(1.5.dp, Ink, fieldShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (input.isEmpty()) {
                Text(text = "Tulis pesan...", color = Muted, fontSize = 13.5.sp)
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTagCompat("composer"),
                textStyle = TextStyle(color = Ink, fontSize = 13.5.sp),
                cursorBrush = SolidColor(Ink),
                maxLines = 4,
            )
        }

        SendButton(onClick = onSend, enabled = !sending)
    }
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

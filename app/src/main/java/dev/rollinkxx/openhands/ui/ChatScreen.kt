package dev.rollinkxx.openhands.ui

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import dev.rollinkxx.openhands.ui.theme.MetaInk
import dev.rollinkxx.openhands.ui.theme.AppType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import dev.rollinkxx.openhands.data.AgentStreamAuthException
import dev.rollinkxx.openhands.data.AgentStreamMessage
import dev.rollinkxx.openhands.data.agentEventStream
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

private const val EVENT_PAGE_SIZE = 100

/** Page size for a normal poll cycle: small enough to answer inside a sub-second cadence. */
private const val EVENT_PAGE_SIZE_SMALL = 30

/** Upper bound for one polling cycle, so a stuck request cannot freeze the chat for a minute. */
private const val REQUEST_TIMEOUT_MS = 15_000L

/** Gap after which returning to the chat reloads from a clean page instead of bridging a hole. */
private const val RESUME_RESET_MS = 60_000L


/** Composer geometry. The mascot stage offset is derived from these two, never from a third copy. */
private val COMPOSER_CONTENT_PADDING = 12.dp
private val COMPOSER_BORDER = 1.5.dp

/** Safety poll interval while the direct agent-server WebSocket is connected. */
private const val STREAM_FALLBACK_MS = 15_000L

/**
 * The field grows with the text up to this many lines and scrolls inside itself after that.
 * `maxLines` is the height cap: it scales with the user's font size, an outer `heightIn` would not.
 */
private const val COMPOSER_MAX_LINES = 6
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
    var sending by remember { mutableStateOf(false) }
    // Queue of messages the server accepted but has not delivered yet ("Antre N/10"). Kept in Room so
    // leaving the screen does not make the queue vanish from the UI.
    var pending by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingRows by remember { mutableStateOf<List<dev.rollinkxx.openhands.ui.PendingItem>>(emptyList()) }
    var outgoing by remember { mutableStateOf<List<OutgoingMessage>>(emptyList()) }
    var localMessageSeq by remember { mutableStateOf(0L) }
    // Poll bookkeeping. Not state that drives composition: these only steer the loop's cadence.
    var newEventsInCycle by remember { mutableStateOf(false) }
    var fullPageMode by remember { mutableStateOf(false) }
    var lastSentAt by remember { mutableStateOf(0L) }
    var lastEventAt by remember { mutableStateOf(0L) }
    var lastCycleAt by remember { mutableStateOf(0L) }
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
    var badge by remember(conversationId) { mutableStateOf(0) }
    var lastNewestId by remember(conversationId) { mutableStateOf<String?>(null) }
    // True while the newest row must stay in view. A drag clears it immediately, and every scroll
    // that settles re-decides it from where the list actually landed, so scrolling with TalkBack,
    // a keyboard or a wheel also takes the user out of follow mode. Content growth alone never
    // changes it.
    var followLatest by remember(conversationId) { mutableStateOf(true) }
    // Marks the scrolls this screen performs itself, so their settle does not switch following off.
    val ownScroll = remember(conversationId) { OwnScroll() }
    // The first batch of events opens on the newest row without an animation.
    var hasJumpedToLatest by remember(conversationId) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settings = remember { dev.rollinkxx.openhands.data.SettingsStore(context) }
    // Restore the draft of this conversation, and keep it while the user types.
    var input by remember(conversationId) { mutableStateOf(settings.draft(conversationId)) }
    // True while the direct agent-server WebSocket is connected. REST polling then becomes a slow
    // safety net instead of the main source of new events.
    var streamConnected by remember(conversationId) { mutableStateOf(false) }
    val dictation = rememberVoiceInput(
        onResult = { spoken ->
            input = if (input.isBlank()) spoken else input.trimEnd() + " " + spoken
        },
        onError = { error = it },
    )
    fun quoteToComposer(text: String) {
        val quoted = quoteForComposer(text)
        if (quoted.isEmpty()) return
        input = appendQuote(input, quoted)
        info = "Dikutip ke komposer."
    }

    // The phone back button returns to the chat (or closes the work panel) instead of exiting the app.
    BackHandler(enabled = true) {
        if (panelTab != null) panelTab = null else onBack()
    }

    val entries = remember(olderEvents, latestEvents) { buildEntries(olderEvents + latestEvents) }

    val running = conversation?.executionStatus == "running"
    val showTyping = sending || running
    // Bottom content padding of the list and the tolerance used to call it "at the bottom", both in
    // pixels because that is what LazyListLayoutInfo reports.
    val density = LocalDensity.current
    val listBottomPadding = with(density) { (if (running) 76.dp else 12.dp).roundToPx() }
    // "At the bottom" must mean the end of the content really sits at the end of the scroll range.
    // A wider tolerance counts a list that can only scroll a few dp as still being at the bottom,
    // which hides the jump chip after the user scrolled away.
    val bottomSlackPx = with(density) { 4.dp.roundToPx() }

    // Draft persistence: debounced while typing (a write per keystroke would jank the field) and
    // flushed when the screen leaves the composition, which is exactly what the back button does.
    LaunchedEffect(input, conversationId) {
        if (input.isEmpty()) return@LaunchedEffect
        delay(300)
        settings.saveDraft(conversationId, input)
    }
    DisposableEffect(conversationId) {
        onDispose { settings.saveDraft(conversationId, input) }
    }

    // Remove optimistic bubbles once the matching server events arrive.
    LaunchedEffect(latestEvents, olderEvents) {
        if (outgoing.isNotEmpty()) {
            val remaining = reconcileOutgoing(outgoing, olderEvents + latestEvents)
            if (remaining.size != outgoing.size) outgoing = remaining
        }
    }
    val atBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()
            // Read inside the derivation: the padding follows `running`, and a value captured when
            // the lambda was created would stay at the idle padding forever.
            val inset = with(density) { (if (running) 76.dp else 12.dp).roundToPx() }
            isAtBottom(
                totalItems = layout.totalItemsCount,
                lastVisibleIndex = last?.index,
                lastVisibleOffset = last?.offset ?: 0,
                lastVisibleSize = last?.size ?: 0,
                viewportEndOffset = layout.viewportEndOffset,
                endInsetPx = inset,
                slack = bottomSlackPx,
            )
        }
    }

    // A drag takes the user out of follow mode at once, before the list moves under their finger.
    // The settle below re-decides it, so a drag that ends on the newest row follows again.
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) followLatest = false
        }
    }

    // Every scroll that settles re-decides follow mode from the real position, whoever started it:
    // drag, fling, TalkBack scroll action, keyboard or wheel. Content growth does not move the list,
    // so it never reaches this branch. Settles of our own scrolls are skipped, otherwise a row that
    // arrives while the follow animation runs would switch following off for good.
    //
    // Following stops the moment a scroll that is not ours *starts*, not when it settles: with the
    // 600 ms stream cadence a new event can arrive before the settle is processed, and the list was
    // then pulled back to the bottom under the user's finger.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                if (ownScroll.inFlight == 0) followLatest = false
                return@collect
            }
            // Our own scroll is still running: keep the marker for the settle that follows it.
            if (ownScroll.inFlight > 0) return@collect
            val position = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            val wasOwnScroll = position == ownScroll.position
            // Consumed by one settle only: a stale marker would swallow the next real user scroll that
            // happens to end on the same (clamped) position.
            ownScroll.position = null
            if (wasOwnScroll) return@collect
            followLatest = atBottom
            if (followLatest) badge = 0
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

    // Events first: the chat updates as early as possible in every cycle. The two requests are
    // independent, so a failing event page still refreshes the conversation status and the other way
    // around; they run in parallel so a cycle costs max(R1, R2) instead of R1 + R2.
    //
    // The event page is deliberately small: a busy conversation answers a 100-event page with
    // 200-400 KB, which does not fit inside a sub-second cadence at all. A 30-event page is merged by
    // id into what is already on screen, and the full page is only fetched when the small one comes
    // back full (the window may have missed events) or when the merge found nothing to start from.
    suspend fun loadOnce() {
        var failure: String? = null
        // Every network failure has to end here. A thrown ApiException/IOException would escape the
        // coroutineScope below, leave this function and cancel the polling effect — on a device that
        // is a crash, not an error banner. Only cancellation keeps propagating.
        try {
        val incremental = if (fullPageMode) EVENT_PAGE_SIZE else EVENT_PAGE_SIZE_SMALL
        val fetched = coroutineScope {
            val events = async {
                // withTimeoutOrNull, not withTimeout: a timeout is a CancellationException, and
                // rethrowing it from inside loadOnce would cancel this effect and stop polling for
                // good. A null result is just a failed cycle.
                withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                    api.searchEvents(conversationId, limit = incremental)
                }
            }
            val status = async {
                withTimeoutOrNull(REQUEST_TIMEOUT_MS) { api.getConversation(conversationId) }
            }
            events.await() to status.await()
        }
        val page = fetched.first
        val conv = fetched.second
        if (page != null) {
            val previousNewest = latestEvents.lastOrNull()?.let { timestampMillis(it) } ?: Long.MIN_VALUE
            // In full mode the page replaces the list (it is the authoritative window); otherwise the
            // small page is merged into it, which is what keeps a growing message alive and the
            // payload small. Full mode is entered for the *next* cycle when a small page comes back
            // full, so a cycle never pays for two requests.
            val merged = if (fullPageMode) page.items else mergeEvents(latestEvents, page.items)
            val newest = merged.lastOrNull()?.let { timestampMillis(it) } ?: Long.MIN_VALUE
            // "New events" drives the fast cadence; a growing message keeps its timestamp, so compare
            // the newest instant and the length, not only the timestamp.
            newEventsInCycle = page.items.isNotEmpty() &&
                (newest > previousNewest || merged.size > latestEvents.size)
            latestEvents = merged
            if (newest > lastEventAt) lastEventAt = newest
            // A full page means the window may have cut events off: switch to full pages until one
            // comes back with room to spare.
            fullPageMode = page.items.size >= incremental
            if (olderEvents.isEmpty()) {
                hasMore = page.nextPageId != null || page.items.size >= incremental
            }
        } else {
            newEventsInCycle = false
            failure = "Gagal memuat percakapan."
        }
        if (conv != null) conversation = conv
        error = failure
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            newEventsInCycle = false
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

    // The chat only polls while it is in front of the user: a backgrounded chat used to keep asking
    // every 1.5 s (80 requests a minute) and then showed stale rows for a second after coming back.
    var foreground by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, conversationId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    foreground = true
                    // Coming back after a long gap: a single page cannot bridge the hole that grew
                    // while the loop was stopped, so start from a clean page instead of a silent gap.
                    val gap = SystemClock.elapsedRealtime() - lastCycleAt
                    if (lastCycleAt > 0L && gap > RESUME_RESET_MS) {
                        olderEvents = emptyList()
                        latestEvents = emptyList()
                        hasMore = true
                        fullPageMode = true
                    }
                    // No explicit loadOnce here: `foreground` is a key of the loop below, so the
                    // restart already performs one immediate cycle. Calling both ran two cycles
                    // that wrote latestEvents concurrently and lost one of the results.
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Cadence counts from the start of the cycle, so the two requests no longer add their own
    // latency on top of the interval. Status and page size are read inside the loop: this effect
    // never restarts, so anything captured at composition time would stay frozen forever.
    LaunchedEffect(conversationId, foreground) {
        while (isActive) {
            if (!foreground) {
                // Suspended: the effect is keyed on `foreground`, so ON_RESUME restarts it and the
                // first cycle runs immediately. Returning is what actually stops the work; a sleep
                // loop here would still wake the main thread four times a second.
                return@LaunchedEffect
            }
            val cycleStart = SystemClock.elapsedRealtime()
            loadOnce()
            val elapsed = SystemClock.elapsedRealtime() - cycleStart
            lastCycleAt = SystemClock.elapsedRealtime()
            val streaming = conversation?.executionStatus.equals("running", ignoreCase = true)
            val sinceSend = if (lastSentAt == 0L) Long.MAX_VALUE else SystemClock.elapsedRealtime() - lastSentAt
            val baseInterval = refreshIntervalMs(
                running = streaming,
                newEvents = newEventsInCycle,
                msSinceSend = sinceSend,
                foreground = true,
            )
            // With a live socket, REST only fills anything the stream missed.
            val interval = if (streamConnected) maxOf(baseInterval, STREAM_FALLBACK_MS) else baseInterval
            // Clamp the elapsed time: a slow cycle must not make the next delay negative.
            delay(nextDelayMs(interval, elapsed))
        }
    }

    // Fast background check while this conversation runs. The service stops itself when done.
    LaunchedEffect(running) {
        if (running) AgentWatchService.start(context, conversationId)
    }

    // Direct event stream from the agent server while this chat is on screen. Most of the polling
    // latency disappears; the REST cycle stays as a slow safety net and as the fallback when the
    // socket cannot connect. The session key goes in the first frame, never in the URL.
    val streamUrl = conversation?.conversationUrl
    val streamKey = conversation?.sessionApiKey
    LaunchedEffect(streamUrl, streamKey, foreground) {
        if (!foreground || streamUrl.isNullOrBlank() || streamKey.isNullOrBlank()) {
            streamConnected = false
            return@LaunchedEffect
        }
        var backoff = 2000L
        while (isActive) {
            var connected = false
            try {
                agentEventStream(streamUrl, conversationId, streamKey).collect { message ->
                    when (message) {
                        AgentStreamMessage.Connected -> {
                            connected = true
                            streamConnected = true
                            backoff = 2000L
                            // Pull one page on every connect: it closes the gap between the first
                            // REST load and the socket being ready, and after a reconnect.
                            loadOnce()
                        }
                        is AgentStreamMessage.Event -> {
                            val event = message.event
                            val kind = event.optString("kind")
                            if (kind == "ConversationStateUpdateEvent" && event.optString("key") == "execution_status") {
                                val status = event.optString("value")
                                if (status.isNotBlank()) {
                                    conversation = conversation?.copy(executionStatus = status)
                                }
                            } else if (isStreamRenderableEvent(event)) {
                                val merged = mergeEvents(latestEvents, listOf(event))
                                if (merged !== latestEvents) {
                                    latestEvents = merged
                                    newEventsInCycle = true
                                }
                            }
                        }
                        is AgentStreamMessage.Closed -> streamConnected = false
                    }
                }
                streamConnected = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: AgentStreamAuthException) {
                streamConnected = false
                return@LaunchedEffect
            } catch (_: Exception) {
                streamConnected = false
            }
            if (!isActive) break
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(30_000L)
        }
    }

    val readOnly = conversation?.sandboxStatus == "ERROR" || conversation?.sandboxStatus == "MISSING"

    // Restore the queue when the screen opens, and drop a row only when its message actually arrives as
    // a user event. Clearing the whole queue when the agent stopped left a stale "Antre N/10" on
    // screen, and losing it on navigation made a queued message look lost.
    LaunchedEffect(conversationId) {
        val dao = dev.rollinkxx.openhands.data.AppDatabase.get(context).pendingQueueRowDao()
        pendingRows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dao.getAll(conversationId) }
            .map { dev.rollinkxx.openhands.ui.PendingItem(it.id, it.text, it.baselineUserCount) }
        pending = pendingRows.map { it.text }
    }

    LaunchedEffect(latestEvents, conversationId) {
        if (pendingRows.isEmpty()) return@LaunchedEffect
        val userTexts = buildEntries(latestEvents).filter { it.kind == EntryKind.USER }.map { it.text }
        val done = deliveredPendingIds(pendingRows, userTexts)
        if (done.isEmpty()) return@LaunchedEffect
        val dao = dev.rollinkxx.openhands.data.AppDatabase.get(context).pendingQueueRowDao()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dao.deleteAll(done) }
        pendingRows = pendingRows.filterNot { it.id in done }
        pending = pendingRows.map { it.text }
    }

    // Rows the list can render, and the identity of the newest one. Loading older messages raises
    // the count but leaves the identity alone, so it must not pull the list away from where the
    // user is reading.
    val rowCount = entries.size + outgoing.size + (if (showTyping) 1 else 0)
    val newestRow = latestRowKey(entries, outgoing.lastOrNull()?.id, showTyping)
    val latestRow by rememberUpdatedState(newestRow)
    val latestRowCount by rememberUpdatedState(rowCount)
    val latestRunning by rememberUpdatedState(running)

    // One long-lived scroller: rows that arrive while a scroll is running are conflated by
    // snapshotFlow instead of cancelling the animation, so the list always ends on the newest row.
    LaunchedEffect(listState, panelTab) {
        if (panelTab != null) return@LaunchedEffect
        snapshotFlow { Triple(latestRow, latestRowCount, latestRunning) }
            .collect { (_, rows, isRunning) ->
                if (rows == 0 || !followLatest) return@collect
                // A scroll of the user's own is still running: scrolling now would cancel it
                // (equal priority in the scroll mutex) and yank the list from under them.
                if (listState.isScrollInProgress) return@collect
                val padding = with(density) { (if (isRunning) 76.dp else 12.dp).roundToPx() }
                var completed = false
                ownScroll.inFlight++
                try {
                    completed = listState.scrollToLatest(
                        animate = hasJumpedToLatest,
                        expectedRows = rows,
                        hasOlderRow = hasMore,
                        bottomPaddingPx = padding,
                    )
                    if (completed) hasJumpedToLatest = true
                    badge = 0
                } catch (e: CancellationException) {
                    // A drag outranks our animation and cancels it. Keep collecting: the drag
                    // itself decides follow mode when it settles.
                    if (!currentCoroutineContext().isActive) throw e
                } finally {
                    ownScroll.inFlight--
                    if (completed) {
                        ownScroll.position =
                            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                    }
                }
            }
    }

    // Count rows that arrive while the user reads older messages.
    LaunchedEffect(entries.size, entries.lastOrNull()?.id) {
        val newest = entries.lastOrNull()?.id
        val previous = lastNewestId
        lastNewestId = newest
        if (newest == null || newest == previous || followLatest) return@LaunchedEffect
        badge += appendedSince(entries, previous)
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
        settings.clearDraft(conversationId)
        // The agent answers within a second or two of a send: keep the fast cadence for a while so
        // the reply does not wait for an idle interval.
        lastSentAt = SystemClock.elapsedRealtime()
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
                            val baseline = buildEntries(latestEvents)
                                .count { it.kind == EntryKind.USER && it.text == text }
                            try {
                                val dao = dev.rollinkxx.openhands.data.AppDatabase.get(context).pendingQueueRowDao()
                                val rowId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    dao.insert(
                                        dev.rollinkxx.openhands.data.PendingQueueRow(
                                            conversationId = conversationId,
                                            text = text,
                                            baselineUserCount = baseline,
                                        ),
                                    )
                                }
                                pendingRows = pendingRows + dev.rollinkxx.openhands.ui.PendingItem(rowId, text, baseline)
                            } catch (_: Exception) {
                                // A failed write must not block sending; the live queue still shows it.
                            }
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
                    fontSize = AppType.message.fontSize,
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
                        fontSize = AppType.meta.fontSize,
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
                        fontSize = AppType.chip.fontSize,
                    )
                }
            }
            items(entries, key = { it.id }) { entry ->
                Box(Modifier.animateItem()) {
                    EntryRow(
                        entry = entry,
                        onOpenChanges = { panelTab = WorkTab.CHANGES },
                        onQuote = { text -> quoteToComposer(text) },
                    )
                }
            }
            items(outgoing, key = { it.id }) { item ->
                Box(Modifier.fillMaxWidth().animateItem(), contentAlignment = Alignment.TopEnd) {
                    BubbleSurface(isUser = true) {
                        Text(
                            text = item.text,
                            color = Ink,
                            fontSize = AppType.message.fontSize,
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
                        .clickable(onClickLabel = "Ke pesan terbaru") {
                            badge = 0
                            followLatest = true
                            scope.launch {
                                listState.scrollToLatest(
                                    animate = true,
                                    expectedRows = rowCount,
                                    hasOlderRow = hasMore,
                                    bottomPaddingPx = listBottomPadding,
                                )
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("\u2193", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.ExtraBold)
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
                                fontSize = AppType.meta.fontSize,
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
                fontSize = AppType.meta.fontSize,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }

        if (readOnly) {
            Text(
                text = "Sandbox tidak tersedia. Percakapan ini hanya bisa dibaca.",
                color = ErrorRed,
                fontSize = AppType.meta.fontSize,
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
                        fontSize = AppType.meta.fontSize,
                        fontWeight = FontWeight.Bold,
                    )
                    for ((index, queued) in pending.withIndex()) {
                        Text(
                            text = "${index + 1}. ${queued.take(80)}",
                            color = Muted,
                            fontSize = AppType.meta.fontSize,
                            maxLines = 1,
                        )
                    }
                }
            }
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
                    onVoice = { dictation() },
                    running = running,
                )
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
                fontSize = AppType.meta.fontSize,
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
                    Text("Model tidak tersedia untuk percakapan ini.", color = Muted, fontSize = AppType.meta.fontSize)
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
                    Text("Belum ada profil di akun ini.", color = Muted, fontSize = AppType.meta.fontSize)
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
                fontSize = AppType.meta.fontSize,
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
                fontSize = AppType.meta.fontSize,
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
                fontSize = AppType.chip.fontSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
            if (model.name != null && model.name != model.id) {
                Text(model.id, color = Muted, fontSize = AppType.meta.fontSize)
            }
        }
        if (selected) {
            Text("Aktif", color = Muted, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.Bold)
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
        "waiting_for_confirmation" -> "menunggu keputusan"
        "paused" -> "tugas dijeda"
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

/**
 * A message bubble with its send time underneath, outside the coloured surface.
 *
 * Outside, not inside: on the user bubble (`Tangerine`) the metadata colour only reaches 3,5:1, which
 * fails WCAG 1.4.3 for small text, while on the list background it clears 4,5:1. The label is hidden
 * when the event carried no usable timestamp, and it never feeds [latestRowKey], so a message that
 * grows in place keeps the same time.
 */
@Composable
private fun BubbleWithTime(
    entry: ChatEntry,
    isUser: Boolean,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val label = remember(entry.at) { ChatTime.bubble(entry.at.orEmpty()) }
    Column(
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(contentAlignment = if (isUser) Alignment.TopEnd else Alignment.TopStart) {
            BubbleSurface(isUser = isUser, content = content)
        }
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = AppType.meta,
                color = MetaInk,
                modifier = Modifier
                    .padding(start = 4.dp, end = 4.dp, top = 1.dp)
                    .testTagCompat("chat_time"),
            )
        }
    }
}

@Composable
private fun EntryRow(entry: ChatEntry, onOpenChanges: () -> Unit, onQuote: (String) -> Unit) {
    when (entry.kind) {
        EntryKind.USER -> Box(
            modifier = Modifier
                .fillMaxWidth()
                // pointerInput, not combinedClickable: clickable merges the bubble's semantics and
                // would hide the individual message lines from tests and accessibility tools.
                .pointerInput(entry.text) {
                    detectTapGestures(onLongPress = { onQuote(entry.text) })
                },
            contentAlignment = Alignment.TopEnd,
        ) {
            BubbleWithTime(entry = entry, isUser = true) {
                ExpandableMessageText(
                    text = entry.text,
                    markdown = false,
                    bold = true,
                    onQuote = { onQuote(entry.text) },
                )
            }
        }

        EntryKind.AGENT -> Box(
            modifier = Modifier
                .fillMaxWidth()
                // pointerInput, not combinedClickable: clickable merges the bubble's semantics and
                // would hide the individual message lines from tests and accessibility tools.
                .pointerInput(entry.text) {
                    detectTapGestures(onLongPress = { onQuote(entry.text) })
                },
            contentAlignment = Alignment.TopStart,
        ) {
            BubbleWithTime(entry = entry, isUser = false) {
                ExpandableMessageText(
                    text = entry.text,
                    markdown = true,
                    onQuote = { onQuote(entry.text) },
                )
            }
        }

        EntryKind.TOOL -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            CodeBlock(entry.text, label = entry.title ?: "aksi agen", onQuote = { onQuote(entry.text) })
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entry.title != null) {
                        Text(
                            text = entry.title,
                            color = Muted,
                            fontSize = AppType.meta.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    QuoteChip(onClick = { onQuote(entry.text) })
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
                fontSize = AppType.meta.fontSize,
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
    onQuote: (() -> Unit)? = null,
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
                style = if (mono) {
                    AppType.mono.copy(color = Ink)
                } else {
                    // The user's own words stay a step heavier than the agent's prose.
                    AppType.message.copy(
                        color = Ink,
                        fontWeight = if (bold) FontWeight.Bold else AppType.message.fontWeight,
                    )
                },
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
                if (onQuote != null) QuoteChip(onClick = onQuote)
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
                trimmed.startsWith("### ") -> Text(trimmed.removePrefix("### "), style = AppType.heading3.copy(color = Ink))
                trimmed.startsWith("## ") -> Text(trimmed.removePrefix("## "), style = AppType.heading2.copy(color = Ink))
                trimmed.startsWith("# ") -> Text(trimmed.removePrefix("# "), style = AppType.heading1.copy(color = Ink))
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Row {
                    Text("\u2022 ", color = Muted, fontSize = AppType.message.fontSize)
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
        style = AppType.message.copy(color = Ink),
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
            fontSize = AppType.chip.fontSize,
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
                Text("$modified", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            if (added > 0) {
                StatusBadge('A')
                Spacer(Modifier.width(3.dp))
                Text("$added", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            if (deleted > 0) {
                StatusBadge('D')
                Spacer(Modifier.width(3.dp))
                Text("$deleted", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "Lihat di Perubahan \u2192",
                color = Ink,
                fontSize = AppType.meta.fontSize,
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
    onVoice: () -> Unit,
    running: Boolean,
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
            Text("Foto", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .testTagCompat("voice_button")
                .border(1.5.dp, Ink, CircleShape)
                .background(Color.White, CircleShape)
                .clickable(onClick = onVoice)
                .padding(horizontal = 8.dp, vertical = 7.dp),
        ) {
            Text("Suara", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.Bold)
        }
        val fieldShape = RoundedCornerShape(22.dp)
        val fieldStyle = AppType.composer.copy(color = Ink)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 2.dp, bottom = 2.dp)
                .testTagCompat("composer_field")
                .hardShadow(radius = 22.dp, shift = 2.dp)
                .background(Color.White, fieldShape)
                .border(COMPOSER_BORDER, Ink, fieldShape)
                .padding(horizontal = 14.dp, vertical = COMPOSER_CONTENT_PADDING),
        ) {
            if (input.isEmpty()) {
                // Same style as the field: a placeholder with its own size sits on a different
                // baseline and jumps when the first character is typed.
                Text(text = "Tulis pesan...", style = fieldStyle.copy(color = Muted))
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTagCompat("composer"),
                textStyle = fieldStyle,
                cursorBrush = SolidColor(Ink),
                maxLines = COMPOSER_MAX_LINES,
            )
            // Kitsune Maple stands on the field's top border while the agent works. The stage
            // reports a zero-size footprint, so it never adds to the field's height, and it is
            // placed with a constant offset from the border instead of a measured one: the sole
            // centre sits on the field's horizontal centre, the soles sink 1.5 dp into the border.
            if (running) {
                val density = LocalDensity.current
                val stageWidth = with(density) { MASCOT_STAGE_WIDTH.toPx() }
                val stageHeight = with(density) { MASCOT_STAGE_HEIGHT.toPx() }
                val borderPx = with(density) { COMPOSER_BORDER.toPx() }
                val contentPaddingPx = with(density) { COMPOSER_CONTENT_PADDING.toPx() }
                WorkingMascot(
                    active = true,
                    modifier = Modifier.layout { measurable, constraints ->
                        val stage = measurable.measure(
                            Constraints.fixed(stageWidth.roundToInt(), stageHeight.roundToInt()),
                        )
                        layout(0, 0) {
                            val x = constraints.maxWidth / 2f - stageWidth * MASCOT_FEET_X_FRACTION
                            val y = borderPx - contentPaddingPx - stageHeight
                            stage.place(x.roundToInt(), y.roundToInt())
                        }
                    },
                )
            }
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

/**
 * Brings the newest row fully into view. Returns false when there was nothing to scroll to.
 *
 * No frame wait is needed: the target index comes from the composition, and `scrollToItem` forces a
 * remeasure (`forceRemeasure = true`), so `layoutInfo` read afterwards already contains the rows
 * composed for this change. Avoiding the frame wait also keeps the screen testable — a pending frame
 * callback keeps the composition non-idle, which makes every Compose wait slower.
 *
 * `scrollToItem(last)` already stops at the end of the scroll range: the measure pass scrolls back by
 * `maxOffset - currentMainAxisOffset` when the content does not fill the viewport
 * (`LazyListMeasure.kt`). [scrollEndDelta] is therefore normally 0; it is only positive when the
 * newest row is taller than the viewport, where its end still has to be brought into view.
 */
private suspend fun LazyListState.scrollToLatest(
    animate: Boolean,
    expectedRows: Int,
    hasOlderRow: Boolean,
    bottomPaddingPx: Int,
): Boolean {
    if (expectedRows <= 0) return false
    // The target comes from the composition, not from the last layout: the "load older messages"
    // row sits on top, so the newest row is the last of the rows we know about, shifted by one when
    // that row is rendered.
    val target = expectedRows + (if (hasOlderRow) 1 else 0) - 1
    if (animate) animateScrollToItem(target) else scrollToItem(target)
    val last = layoutInfo.visibleItemsInfo.lastOrNull()
    if (last == null || last.index != target) return true
    val delta = scrollEndDelta(
        lastRowOffset = last.offset,
        lastRowSize = last.size,
        bottomPaddingPx = bottomPaddingPx,
        viewportEndOffset = layoutInfo.viewportEndOffset,
    )
    if (delta != 0) {
        if (animate) animateScrollBy(delta.toFloat()) else scrollBy(delta.toFloat())
    }
    return true
}

/** Tracks the scrolls this screen performs itself, so their settle is not read as a user scroll. */
private class OwnScroll {
    var inFlight = 0
    var position: Pair<Int, Int>? = null
}

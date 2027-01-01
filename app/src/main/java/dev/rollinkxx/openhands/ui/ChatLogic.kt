package dev.rollinkxx.openhands.ui

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class EntryKind { USER, AGENT, TOOL, RESULT, ERROR, FILE_CHANGES, MARKER }

data class FileChange(val path: String, val status: Char)

data class ChatEntry(
    val id: String,
    val kind: EntryKind,
    val title: String? = null,
    val text: String = "",
    val files: List<FileChange> = emptyList(),
    /** Server timestamp of the event, formatted only at render time. Null when the event had none. */
    val at: String? = null,
)

/** Long-press actions that start a conversation inside another conversation's sandbox. */
enum class WorkspaceMode(val apiValue: String, val title: String, val hint: String) {
    NEW(
        apiValue = "new",
        title = "New workspace in this sandbox",
        hint = "Percakapan baru di sandbox yang sama, dengan folder kerja baru.",
    ),
    SAME(
        apiValue = "same",
        title = "Same workspace",
        hint = "Percakapan baru di folder kerja yang sama, termasuk perubahan yang belum di-commit.",
    ),
}

/** Source conversation and workspace choice for a linked new conversation. */
data class WorkspaceLaunch(
    val sourceConversationId: String,
    val sourceTitle: String?,
    val sourceRepository: String?,
    val sourceBranch: String?,
    val sandboxId: String?,
    val mode: WorkspaceMode,
)

/** A message shown immediately, before the server event for it arrives. */
data class OutgoingMessage(
    val id: String,
    val text: String,
    val baselineIds: Set<String>,
)

/** Refresh cadence of an open chat, in milliseconds. */
const val REFRESH_STREAM_MS = 600L
const val REFRESH_RUNNING_MS = 1000L
const val REFRESH_IDLE_MS = 1500L

/** How long after sending a message the chat keeps the fast cadence. */
const val STREAM_WINDOW_MS = 15_000L

/**
 * How often an open chat re-reads events.
 *
 * Four inputs, in priority order: a chat that is not in the foreground does not poll at all (the
 * caller stops the loop; this returns [REFRESH_IDLE_MS] as a harmless fallback); a chat that received
 * events in the previous cycle, or that just sent a message, polls fast so a streaming agent is
 * followed; a running agent polls at the normal running cadence; everything else is idle.
 */
fun refreshIntervalMs(
    running: Boolean,
    newEvents: Boolean,
    msSinceSend: Long,
    foreground: Boolean,
): Long = when {
    !foreground -> REFRESH_IDLE_MS
    newEvents || msSinceSend < STREAM_WINDOW_MS -> REFRESH_STREAM_MS
    running -> REFRESH_RUNNING_MS
    else -> REFRESH_IDLE_MS
}

/**
 * Merges a polled page into the events already on screen, keyed by event id.
 *
 * The list is ordered by timestamp (ascending) rather than by arrival, because the window overlaps
 * between cycles and an out-of-order insert would render a message above an older one. [cap] bounds
 * the result: an open chat must not accumulate events for the whole session, since the entry list is
 * rebuilt inside composition on every change.
 */
fun mergeEvents(
    old: List<JSONObject>,
    fresh: List<JSONObject>,
    cap: Int = MERGE_CAP,
): List<JSONObject> {
    if (fresh.isEmpty()) return old
    val byId = LinkedHashMap<String, JSONObject>(old.size + fresh.size)
    for (event in old) {
        val id = event.optString("id")
        if (id.isNotEmpty()) byId[id] = event
    }
    for (event in fresh) {
        val id = event.optString("id")
        if (id.isEmpty()) continue
        // A later version of the same event replaces the earlier one: agent messages grow in place.
        byId[id] = event
    }
    val merged = byId.values.sortedWith(compareBy { timestampMillis(it) })
    return if (merged.size <= cap) merged else merged.subList(merged.size - cap, merged.size)
}

/** Upper bound of events held in memory for one open chat. */
const val MERGE_CAP = 200

/** Sort key for events: the parsed timestamp, with unparsable values sorting first. */
fun timestampMillis(event: JSONObject): Long {
    val iso = event.optString("timestamp")
    if (iso.isBlank()) return Long.MIN_VALUE
    return try {
        java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    } catch (_: Exception) {
        Long.MIN_VALUE
    }
}

/** A queue row reduced to what the reconciliation rule needs, so it can be tested without Room. */
data class PendingItem(val id: Long, val text: String, val baselineUserCount: Int)

/**
 * Queue rows that have actually been delivered.
 *
 * The server accepts a message into its queue and only later turns it into a user event, which is why
 * the chat cannot simply clear the whole queue when the agent stops: a stale "Antre N/10" then stays
 * on screen. Each row records how many identical user messages existed when it was queued; when that
 * count grows, that row has been delivered. Counting instead of matching timestamps keeps a message
 * that was sent twice (same text, two rows) working.
 */
fun deliveredPendingIds(queued: List<PendingItem>, userTexts: List<String>): List<Long> {
    if (queued.isEmpty()) return emptyList()
    val counts = userTexts.groupingBy { it }.eachCount()
    return queued.filter { (counts[it.text] ?: 0) > it.baselineUserCount }.map { it.id }
}

/** Delay before the next poll: the interval counts from the start of the cycle. */
fun nextDelayMs(intervalMs: Long, elapsedMs: Long): Long = (intervalMs - elapsedMs).coerceAtLeast(0L)

/**
 * Reference slack for [isAtBottom], in pixels. Callers pass their own (ChatScreen uses 18 dp) so the
 * rule is never applied silently with a value that belongs to another screen.
 */
const val BOTTOM_SLACK_PX = 48

/**
 * True when the newest row sits on screen: the last visible row is the last row of the list and its
 * bottom edge is inside the viewport, up to [slack].
 *
 * [endInsetPx] is the list's bottom content padding. At the end of the scroll range the last row
 * stops [endInsetPx] above the viewport edge, so leaving it out would call a list "at the bottom"
 * while the user is still one or two bubbles above the newest row.
 */
fun isAtBottom(
    totalItems: Int,
    lastVisibleIndex: Int?,
    lastVisibleOffset: Int,
    lastVisibleSize: Int,
    viewportEndOffset: Int,
    endInsetPx: Int,
    slack: Int,
): Boolean {
    if (totalItems == 0) return true
    if (lastVisibleIndex == null) return false
    return lastVisibleIndex >= totalItems - 1 &&
        lastVisibleOffset + lastVisibleSize <= viewportEndOffset - endInsetPx + slack
}

/**
 * Distance left to scroll so that the end of the content sits on the end of the scroll range.
 *
 * `scrollToItem(last)` already stops at the end of the range (`LazyListMeasure` scrolls back by
 * `maxOffset - currentMainAxisOffset`), so this is normally 0. It is non-zero when the newest row is
 * taller than the viewport: then the row starts at the top and its end is below the viewport, and
 * the remaining distance has to be scrolled forward to show the end of the message.
 */
fun scrollEndDelta(
    lastRowOffset: Int,
    lastRowSize: Int,
    bottomPaddingPx: Int,
    viewportEndOffset: Int,
): Int = lastRowOffset + lastRowSize + bottomPaddingPx - viewportEndOffset

/**
 * Identity of the newest row. Any change here means the list has content the user has not seen:
 * a new row, a message that grew in place, or a file-changes card that collected another file.
 * Loading older rows does not change it, so it must not pull the list to the end.
 */
fun latestRowKey(
    entries: List<ChatEntry>,
    outgoingLastId: String?,
    showTyping: Boolean,
): String {
    val last = entries.lastOrNull()
    val files = last?.files?.joinToString(",") { "${it.status}${it.path}" }.orEmpty()
    return "${last?.id}|${last?.text?.length}|$files|$outgoingLastId|$showTyping"
}

/**
 * Rows appended after [previousId]. Zero when that row is gone, because a rebuilt page tells us
 * nothing about which rows are new.
 */
fun appendedSince(entries: List<ChatEntry>, previousId: String?): Int {
    if (previousId == null) return 0
    val index = entries.indexOfFirst { it.id == previousId }
    if (index < 0) return 0
    return entries.size - index - 1
}

/** IDs of user MessageEvents already in the loaded history. */
fun userMessageIds(events: List<JSONObject>): Set<String> {
    val ids = HashSet<String>()
    for (event in events) {
        if (event.optString("kind") != "MessageEvent") continue
        val message = event.optJSONObject("llm_message") ?: continue
        if (message.optString("role") != "user") continue
        val id = event.optString("id")
        if (id.isNotBlank()) ids.add(id)
    }
    return ids
}

/**
 * Drops optimistic messages once a matching user event that was not in the
 * history at send time shows up. Each new event confirms at most one message.
 */
fun reconcileOutgoing(outgoing: List<OutgoingMessage>, events: List<JSONObject>): List<OutgoingMessage> {
    if (outgoing.isEmpty()) return outgoing
    val claimed = HashSet<String>()
    val remaining = ArrayList<OutgoingMessage>(outgoing.size)
    for (item in outgoing) {
        var confirmed = false
        for (event in events) {
            if (event.optString("kind") != "MessageEvent") continue
            val message = event.optJSONObject("llm_message") ?: continue
            if (message.optString("role") != "user") continue
            val id = event.optString("id")
            if (id.isBlank() || id in claimed || id in item.baselineIds) continue
            if (collectText(message.optJSONArray("content")).trim() == item.text) {
                claimed.add(id)
                confirmed = true
                break
            }
        }
        if (!confirmed) remaining.add(item)
    }
    return remaining
}

private val FILE_TOOLS = setOf(
    "file_editor",
    "str_replace_editor",
    "str_replace_based_edit_tool",
    "create_file",
    "edit_file",
)
private val FILE_WRITE_COMMANDS = setOf("create", "str_replace", "insert", "undo_edit")
private val CREATE_FILE_TOOLS = setOf("create_file", "edit_file")

/** A file write done by the agent. Returns null for reads and non-file tools. */
fun fileOpOf(event: JSONObject): FileOp? {
    if (event.optString("kind") != "ActionEvent") return null
    val tool = event.optString("tool_name")
    val action = event.optJSONObject("action") ?: return null
    val path = action.optString("path").ifBlank { action.optString("file_path") }
    if (path.isBlank()) return null
    val command = action.optString("command").lowercase(Locale.ROOT)
    if (tool in FILE_TOOLS && command in FILE_WRITE_COMMANDS) {
        return FileOp(path, if (command == "create") 'A' else 'M')
    }
    if (tool in CREATE_FILE_TOOLS && command !in setOf("view", "read")) {
        return FileOp(path, if (tool == "create_file") 'A' else 'M')
    }
    return null
}

data class FileOp(val path: String, val status: Char)

/**
 * Turns raw events into chat rows.
 *
 * File writes are not shown per file. Every agent turn gets one FILE_CHANGES row with the
 * merged list of changed paths. A new user message starts a new turn.
 */
fun buildEntries(events: List<JSONObject>): List<ChatEntry> {
    val out = ArrayList<ChatEntry>()
    val filesByRow = HashMap<Int, LinkedHashMap<String, Char>>()
    val fileWriteActionIds = HashSet<String>()
    var groupIndex = -1

    fun addToGroup(eventId: String, op: FileOp) {
        var files = if (groupIndex >= 0) filesByRow[groupIndex] else null
        if (files == null) {
            groupIndex = out.size
            files = LinkedHashMap()
            filesByRow[groupIndex] = files
            out.add(ChatEntry("files-$eventId", EntryKind.FILE_CHANGES))
        }
        if (!files.containsKey(op.path)) files[op.path] = op.status
    }

    for ((index, e) in events.withIndex()) {
        val kind = e.optString("kind")
        val id = e.optString("id").ifEmpty { "evt-$index" }
        val at = e.optString("timestamp").ifBlank { null }
        when (kind) {
            "MessageEvent" -> {
                val message = e.optJSONObject("llm_message") ?: continue
                val role = message.optString("role")
                val text = collectText(message.optJSONArray("content")).trim()
                if (text.isEmpty()) continue
                when (role) {
                    "user" -> {
                        groupIndex = -1
                        out.add(ChatEntry(id, EntryKind.USER, null, text, at = at))
                    }
                    "assistant" -> out.add(ChatEntry(id, EntryKind.AGENT, null, text, at = at))
                }
            }

            "ActionEvent" -> {
                val op = fileOpOf(e)
                if (op != null) {
                    if (id.isNotBlank()) fileWriteActionIds.add(id)
                    addToGroup(id, op)
                    continue
                }
                val tool = e.optString("tool_name").ifEmpty { "tool" }
                val detail = actionDetail(e.optJSONObject("action"))
                val text = if (detail.isBlank()) tool else "$tool\n$detail"
                out.add(ChatEntry(id, EntryKind.TOOL, "Aksi agen", text, at = at))
            }

            "ObservationEvent" -> {
                val tool = e.optString("tool_name").ifEmpty { "tool" }
                val actionId = e.optString("action_id")
                if (actionId.isNotBlank() && actionId in fileWriteActionIds) continue
                val observation = e.optJSONObject("observation")
                val content = collectText(observation?.optJSONArray("content")).trim()
                val text = content.ifBlank { observation?.optString("output").orEmpty() }.trim()
                if (text.isNotEmpty()) {
                    out.add(ChatEntry(id, EntryKind.RESULT, "Hasil: $tool", text, at = at))
                }
            }

            "InterruptEvent" -> out.add(ChatEntry(id, EntryKind.MARKER, null, "Agen dihentikan.", at = at))
            "PauseEvent" -> out.add(ChatEntry(id, EntryKind.MARKER, null, "Percakapan dijeda.", at = at))

            "ConversationErrorEvent", "AgentErrorEvent", "ServerErrorEvent" -> {
                val text = e.optString("detail")
                    .ifBlank { e.optString("message") }
                    .ifBlank { e.optString("error") }
                    .ifBlank { "Terjadi kesalahan di agen." }
                out.add(ChatEntry(id, EntryKind.ERROR, "Error", text, at = at))
            }
        }
    }

    val filled = out.mapIndexed { i, entry ->
        if (entry.kind == EntryKind.FILE_CHANGES) {
            entry.copy(files = filesByRow[i]?.map { FileChange(it.key, it.value) } ?: emptyList())
        } else {
            entry
        }
    }
    // Keep event keys unique even if the server repeats an id across kinds.
    val seen = HashMap<String, Int>()
    return filled.map { entry ->
        val count = seen.getOrDefault(entry.id, 0)
        seen[entry.id] = count + 1
        if (count == 0) entry else entry.copy(id = "${entry.id}-$count")
    }
}

fun countStatus(files: List<FileChange>, status: Char): Int = files.count { it.status == status }

/** Maps single letters and words from git status to A, D or M. */
fun normalizeFileStatus(raw: String): Char {
    val value = raw.trim().uppercase(Locale.ROOT)
    return when {
        value.startsWith("A") || value.contains("NEW") || value.contains("UNTRACKED") || value == "?" || value == "??" -> 'A'
        value.startsWith("D") || value.contains("DELETED") -> 'D'
        else -> 'M'
    }
}

fun formatCost(cost: Double): String = String.format(Locale.US, "$%.2f", cost)

fun formatTokens(tokens: Int): String = when {
    tokens >= 1_000_000 -> String.format(Locale.US, "%.1fM", tokens / 1_000_000.0)
    tokens >= 1_000 -> String.format(Locale.US, "%.1fk", tokens / 1_000.0)
    else -> tokens.toString()
}

/** Parses "kunci=nilai" or a bare key into a tag pair. Keys must be lowercase alphanumeric. */
fun parseTagInput(input: String): Pair<String, String?>? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val key = trimmed.substringBefore('=').trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    if (key.isEmpty()) return null
    val value = if (trimmed.contains('=')) trimmed.substringAfter('=').trim() else null
    return key to value
}

fun planLines(content: String): List<PlanLine> = content.lines().mapNotNull { raw ->
    val line = raw.trimEnd()
    if (line.isBlank()) return@mapNotNull null
    val trimmed = line.trimStart()
    when {
        trimmed.startsWith("- [x]") || trimmed.startsWith("- [X]") || trimmed.startsWith("* [x]") ->
            PlanLine(trimmed.substring(5).trim(), true)
        trimmed.startsWith("- [ ]") || trimmed.startsWith("* [ ]") ->
            PlanLine(trimmed.substring(5).trim(), false)
        trimmed.startsWith("#") ->
            PlanLine(trimmed.trimStart('#').trim(), null, heading = true)
        else -> PlanLine(trimmed, null)
    }
}

data class PlanLine(val text: String, val done: Boolean?, val heading: Boolean = false)

/** Maps common English server errors to short Indonesian text. */
fun friendlyError(message: String?): String? {
    val raw = message?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val lower = raw.lowercase(Locale.ROOT)
    return when {
        lower.contains("not part of this conversation") -> "Folder repository tidak termasuk dalam percakapan ini."
        lower.contains("sandbox is paused") -> "Sandbox dijeda. Lanjutkan sandbox untuk memuat data."
        lower.contains("unauthorized") || lower.contains("invalid api key") -> "API key tidak valid atau sudah dicabut."
        lower.contains("not found") -> "Data tidak ditemukan di server."
        lower.contains("timeout") || lower.contains("timed out") -> "Server tidak menjawab tepat waktu. Coba lagi."
        lower.contains("failed to fetch") || lower.contains("unable to resolve host") || lower.contains("network") -> "Tidak bisa terhubung ke server. Periksa jaringan."
        lower.contains("rate limit") || lower.contains("too many requests") -> "Terlalu banyak permintaan. Tunggu sebentar lalu coba lagi."
        else -> raw
    }
}

fun collectText(content: JSONArray?): String {
    if (content == null) return ""
    val parts = ArrayList<String>()
    for (i in 0 until content.length()) {
        val block = content.optJSONObject(i) ?: continue
        val text = block.optString("text")
        if (text.isNotEmpty()) parts.add(text)
    }
    return parts.joinToString("\n")
}

fun actionDetail(action: JSONObject?): String {
    if (action == null) return ""
    for (key in listOf("command", "path", "query", "url", "message", "code", "question")) {
        val value = action.optString(key)
        if (value.isNotBlank()) return value
    }
    return ""
}


/** Maximum characters copied from one quoted message or tool result. */
const val QUOTE_MAX_CHARS = 600

/**
 * Turns a message or tool result into a Markdown quote for the composer. Blank lines stay quoted as
 * a bare ">", and an over-long text is cut once with an ellipsis so one huge log cannot fill the box.
 */
fun quoteForComposer(text: String): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    val body = if (trimmed.length > QUOTE_MAX_CHARS) trimmed.take(QUOTE_MAX_CHARS).trimEnd() + "\u2026" else trimmed
    return body.lines().joinToString("\n") { line -> if (line.isBlank()) ">" else "> $line" } + "\n\n"
}

/** Puts the quoted block in front of whatever the user already typed. */
fun appendQuote(current: String, quoted: String): String =
    if (quoted.isBlank()) current else quoted + current.trimStart()

/** Event kinds the chat can render directly from the agent-server WebSocket stream. */
private val STREAM_RENDER_KINDS = setOf(
    "MessageEvent",
    "ActionEvent",
    "ObservationEvent",
    "InterruptEvent",
    "PauseEvent",
    "ConversationErrorEvent",
    "AgentErrorEvent",
    "ServerErrorEvent",
)

fun isStreamRenderableEvent(event: JSONObject): Boolean = event.optString("kind") in STREAM_RENDER_KINDS

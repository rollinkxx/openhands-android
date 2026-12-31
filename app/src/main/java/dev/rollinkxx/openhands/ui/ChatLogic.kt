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
        when (kind) {
            "MessageEvent" -> {
                val message = e.optJSONObject("llm_message") ?: continue
                val role = message.optString("role")
                val text = collectText(message.optJSONArray("content")).trim()
                if (text.isEmpty()) continue
                when (role) {
                    "user" -> {
                        groupIndex = -1
                        out.add(ChatEntry(id, EntryKind.USER, null, text))
                    }
                    "assistant" -> out.add(ChatEntry(id, EntryKind.AGENT, null, text))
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
                out.add(ChatEntry(id, EntryKind.TOOL, "Aksi agen", text))
            }

            "ObservationEvent" -> {
                val tool = e.optString("tool_name").ifEmpty { "tool" }
                val actionId = e.optString("action_id")
                if (actionId.isNotBlank() && actionId in fileWriteActionIds) continue
                val observation = e.optJSONObject("observation")
                val content = collectText(observation?.optJSONArray("content")).trim()
                val text = content.ifBlank { observation?.optString("output").orEmpty() }.trim()
                if (text.isNotEmpty()) {
                    out.add(ChatEntry(id, EntryKind.RESULT, "Hasil: $tool", text))
                }
            }

            "InterruptEvent" -> out.add(ChatEntry(id, EntryKind.MARKER, null, "Agen dihentikan."))
            "PauseEvent" -> out.add(ChatEntry(id, EntryKind.MARKER, null, "Percakapan dijeda."))

            "ConversationErrorEvent", "AgentErrorEvent", "ServerErrorEvent" -> {
                val text = e.optString("detail")
                    .ifBlank { e.optString("message") }
                    .ifBlank { e.optString("error") }
                    .ifBlank { "Terjadi kesalahan di agen." }
                out.add(ChatEntry(id, EntryKind.ERROR, "Error", text))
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
    for (key in listOf("command", "path", "query", "url", "message", "code")) {
        val value = action.optString(key)
        if (value.isNotBlank()) return value
    }
    return ""
}

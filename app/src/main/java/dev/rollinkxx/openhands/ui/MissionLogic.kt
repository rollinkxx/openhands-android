package dev.rollinkxx.openhands.ui

import org.json.JSONObject
import java.util.Locale

/** Maximum number of worker conversations one mission may start. */
const val MAX_MISSION_WORKERS = 4

/** Maximum characters taken from one worker's final answer for the merge prompt. */
const val MERGE_SUMMARY_MAX_CHARS = 4_000

/** Maximum characters taken from one worker's git diff for the merge prompt. */
const val MERGE_DIFF_MAX_CHARS = 8_000

enum class WorkerStage { STARTING, RUNNING, WAITING, DONE, FAILED, MISSING }

enum class MissionStatus { RUNNING, READY_TO_MERGE, MERGING, DONE, FAILED }

data class PlannedWorker(val role: String, val title: String, val prompt: String)

data class MissionPlan(val workers: List<PlannedWorker>)

data class WorkerResult(val title: String, val summary: String?, val diff: String?)

/** Instruction sent to the source conversation so it plans the worker split. */
fun plannerPrompt(goal: String, maxWorkers: Int = MAX_MISSION_WORKERS): String = buildString {
    appendLine("Pecah tujuan berikut menjadi rencana kerja untuk beberapa agen pekerja yang berjalan bersamaan di sandbox ini.")
    appendLine()
    appendLine("Tujuan: $goal")
    appendLine()
    appendLine("Aturan:")
    appendLine("- Buat maksimal $maxWorkers pekerja.")
    appendLine("- Setiap pekerja bekerja di folder kerja sendiri, jadi tiap prompt harus mandiri dan menyebut file yang boleh diubah.")
    appendLine("- Batas file antarpekerja tidak boleh tumpang tindih.")
    appendLine("- Pisahkan pekerjaan tulis dan pekerjaan baca atau uji bila perlu.")
    appendLine("- Isi role singkat (contoh: kode, uji, dokumen, riset) dan title singkat.")
    appendLine()
    appendLine("Balas HANYA dengan satu blok kode JSON dengan bentuk:")
    appendLine("```json")
    appendLine("{\"workers\":[{\"role\":\"kode\",\"title\":\"Judul singkat\",\"prompt\":\"Instruksi lengkap\"}]}")
    appendLine("```")
}

private val FENCED_BLOCK = Regex("```[a-zA-Z]*\\s*\\n?([\\s\\S]*?)```")

/**
 * Reads the worker plan from a planner reply.
 *
 * Accepts a fenced block that contains the `workers` key (the last one wins), raw JSON, or the
 * first `{` to the last `}`. Items without a prompt are skipped, missing role and title get
 * defaults, and extra workers are cut to [maxWorkers]. Returns null when nothing valid is found.
 */
fun parseMissionPlan(text: String, maxWorkers: Int = MAX_MISSION_WORKERS): MissionPlan? {
    if (maxWorkers <= 0) return null
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val candidates = ArrayList<String>()
    FENCED_BLOCK.findAll(trimmed)
        .mapNotNull { match ->
            match.groupValues[1].trim().takeIf { block -> block.contains("\"workers\"") }
        }
        .lastOrNull()
        ?.let { candidates.add(it) }
    if (trimmed.startsWith("{")) candidates.add(trimmed)
    val first = trimmed.indexOf('{')
    val last = trimmed.lastIndexOf('}')
    if (first in 0 until last) candidates.add(trimmed.substring(first, last + 1))
    for (candidate in candidates) {
        val plan = parsePlanObject(candidate, maxWorkers)
        if (plan != null) return plan
    }
    return null
}

private fun parsePlanObject(candidate: String, maxWorkers: Int): MissionPlan? {
    val root = try {
        JSONObject(candidate)
    } catch (_: Exception) {
        return null
    }
    val array = root.optJSONArray("workers") ?: return null
    if (array.length() == 0) return null
    val workers = ArrayList<PlannedWorker>()
    for (i in 0 until array.length()) {
        if (workers.size >= maxWorkers) break
        val obj = array.optJSONObject(i) ?: continue
        val prompt = obj.optString("prompt").trim()
        if (prompt.isEmpty()) continue
        val role = obj.optString("role").trim().ifEmpty { "pekerja" }
        val title = obj.optString("title").trim().ifEmpty { "Pekerja ${workers.size + 1}" }
        workers.add(PlannedWorker(role, title, prompt))
    }
    return if (workers.isEmpty()) null else MissionPlan(workers)
}

/** Last assistant message in a page of events, or null when there is none. */
fun latestAssistantText(events: List<JSONObject>): String? =
    buildEntries(events).lastOrNull { it.kind == EntryKind.AGENT }?.text?.takeIf { it.isNotBlank() }

/** Mission worker stage from the server execution status of its conversation. */
fun workerStageFor(executionStatus: String?): WorkerStage = when (executionStatus?.trim()?.lowercase(Locale.ROOT)) {
    "running" -> WorkerStage.RUNNING
    "waiting_for_confirmation", "paused" -> WorkerStage.WAITING
    "error", "failed" -> WorkerStage.FAILED
    else -> WorkerStage.DONE
}

/**
 * Mission status from worker stages and, when a merge conversation exists, its stage.
 * The merge stage wins. Without a merge, any active worker keeps the mission running, and a
 * finished mission with at least one done worker is ready to merge.
 */
fun deriveMissionStatus(workerStages: List<WorkerStage>, mergeStage: WorkerStage?): MissionStatus {
    if (mergeStage != null) {
        return when (mergeStage) {
            WorkerStage.STARTING, WorkerStage.RUNNING, WorkerStage.WAITING -> MissionStatus.MERGING
            WorkerStage.DONE -> MissionStatus.DONE
            WorkerStage.FAILED, WorkerStage.MISSING -> MissionStatus.FAILED
        }
    }
    val active = setOf(WorkerStage.STARTING, WorkerStage.RUNNING, WorkerStage.WAITING)
    if (workerStages.any { it in active }) return MissionStatus.RUNNING
    if (workerStages.isEmpty()) return MissionStatus.RUNNING
    if (workerStages.any { it == WorkerStage.DONE }) return MissionStatus.READY_TO_MERGE
    return MissionStatus.FAILED
}

/** Prompt for the merge conversation: the goal, then each done worker's summary and diff. */
fun buildMergePrompt(goal: String, workers: List<WorkerResult>): String = buildString {
    appendLine("Gabungkan pekerjaan dari beberapa agen pekerja berikut menjadi satu hasil akhir di sandbox ini.")
    appendLine("Periksa ringkasan dan diff tiap pekerja, lalu terapkan perubahan yang benar dan selesaikan bagian yang belum selesai.")
    appendLine()
    appendLine("Tujuan: $goal")
    for (worker in workers) {
        appendLine()
        appendLine("## ${worker.title}")
        appendLine("Ringkasan:")
        appendLine(clipMissionText(worker.summary, MERGE_SUMMARY_MAX_CHARS) ?: "(tidak ada ringkasan)")
        appendLine("Diff:")
        appendLine(clipMissionText(worker.diff, MERGE_DIFF_MAX_CHARS) ?: "(tidak ada diff)")
    }
}

private fun clipMissionText(text: String?, max: Int): String? {
    val value = text?.trim().orEmpty()
    if (value.isEmpty()) return null
    return if (value.length <= max) value else value.take(max) + "\n…(dipotong)"
}

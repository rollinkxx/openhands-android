package dev.rollinkxx.openhands.ui

import org.json.JSONObject
import java.util.Locale

/** Maximum number of worker conversations one mission may start. */
const val MAX_MISSION_WORKERS = 4

/** Maximum characters taken from one worker's final answer for the merge prompt. */
const val MERGE_SUMMARY_MAX_CHARS = 8_000

/** Maximum characters taken from one worker's full git diff for the merge prompt. */
const val MERGE_DIFF_MAX_CHARS = 60_000

/** Maximum characters of a waiting worker's question kept for the mission screen. */
const val WORKER_QUESTION_MAX_CHARS = 400

enum class WorkerStage { STARTING, RUNNING, WAITING, DONE, FAILED, MISSING }

enum class MissionStatus {
    RUNNING,
    READY_TO_MERGE,
    MERGING,
    READY_TO_VERIFY,
    VERIFYING,
    DONE,
    VERIFY_FAILED,
    FAILED,
}

/** Final answer of the verification agent. */
enum class VerifyVerdict { PASSED, FAILED }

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

/** Gives a worker without role or title the same defaults as the planner parser. */
fun normalizedWorker(worker: PlannedWorker, index: Int): PlannedWorker = worker.copy(
    role = worker.role.trim().ifEmpty { "pekerja" },
    title = worker.title.trim().ifEmpty { "Pekerja ${index + 1}" },
    prompt = worker.prompt.trim(),
)

/** True when the plan can be started: 1..[MAX_MISSION_WORKERS] workers, all with a prompt. */
fun isValidPlan(workers: List<PlannedWorker>): Boolean =
    workers.isNotEmpty() && workers.size <= MAX_MISSION_WORKERS && workers.all { it.prompt.isNotBlank() }

/** Last assistant message in a page of events, or null when there is none. */
fun latestAssistantText(events: List<JSONObject>): String? =
    buildEntries(events).lastOrNull { it.kind == EntryKind.AGENT }?.text?.takeIf { it.isNotBlank() }

/** Short question text kept on a waiting worker row. */
fun workerQuestion(text: String?): String? {
    val value = text?.trim().orEmpty()
    if (value.isEmpty()) return null
    return if (value.length <= WORKER_QUESTION_MAX_CHARS) value else value.take(WORKER_QUESTION_MAX_CHARS) + "\n…"
}

/** Mission worker stage from the server execution status of its conversation. */
fun workerStageFor(executionStatus: String?): WorkerStage = when (executionStatus?.trim()?.lowercase(Locale.ROOT)) {
    "running" -> WorkerStage.RUNNING
    "waiting_for_confirmation", "paused" -> WorkerStage.WAITING
    "error", "failed" -> WorkerStage.FAILED
    else -> WorkerStage.DONE
}

private val VERDICT_LINE = Regex("(?im)^\\s*HASIL\\s*:\\s*(LULUS|GAGAL)\\b")

/** Reads the final `HASIL: LULUS` / `HASIL: GAGAL` line from the verification reply. */
fun parseVerifyVerdict(text: String?): VerifyVerdict? {
    val value = text ?: return null
    val match = VERDICT_LINE.findAll(value).lastOrNull() ?: return null
    return when (match.groupValues[1].uppercase(Locale.ROOT)) {
        "LULUS" -> VerifyVerdict.PASSED
        "GAGAL" -> VerifyVerdict.FAILED
        else -> null
    }
}

/**
 * Mission status from worker stages, the merge conversation stage, and the verification stage.
 * The verification stage wins, then the merge stage, then the workers.
 */
fun deriveMissionStatus(
    workerStages: List<WorkerStage>,
    mergeStage: WorkerStage?,
    verifyStage: WorkerStage? = null,
    verifyVerdict: String? = null,
): MissionStatus {
    if (verifyStage != null) {
        return when (verifyStage) {
            WorkerStage.STARTING, WorkerStage.RUNNING, WorkerStage.WAITING -> MissionStatus.VERIFYING
            WorkerStage.DONE -> if (verifyVerdict == VerifyVerdict.PASSED.name) MissionStatus.DONE else MissionStatus.VERIFY_FAILED
            WorkerStage.FAILED, WorkerStage.MISSING -> MissionStatus.VERIFY_FAILED
        }
    }
    if (mergeStage != null) {
        return when (mergeStage) {
            WorkerStage.STARTING, WorkerStage.RUNNING, WorkerStage.WAITING -> MissionStatus.MERGING
            WorkerStage.DONE -> MissionStatus.READY_TO_VERIFY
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
    appendLine("Diff berasal dari semua file yang diubah tiap pekerja. Bila sebuah bagian ditandai (dipotong), buka file pekerja di sandbox untuk sisa perubahannya.")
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

/** Prompt for the verification conversation that runs in the merge workspace. */
fun buildVerifyPrompt(goal: String): String = buildString {
    appendLine("Periksa hasil gabungan di workspace ini terhadap tujuan misi berikut.")
    appendLine()
    appendLine("Tujuan: $goal")
    appendLine()
    appendLine("Langkah:")
    appendLine("- Baca perubahan yang sudah ada di workspace ini.")
    appendLine("- Jalankan uji atau pemeriksaan yang relevan bila memungkinkan.")
    appendLine("- Jangan mengubah kode kecuali perlu perbaikan kecil yang jelas; sebutkan bila ada.")
    appendLine("- Nilai apakah hasil sudah memenuhi tujuan.")
    appendLine()
    appendLine("Akhiri jawaban dengan tepat satu baris:")
    appendLine("HASIL: LULUS")
    appendLine("bila tujuan sudah terpenuhi, atau:")
    appendLine("HASIL: GAGAL")
    appendLine("bila masih ada yang kurang, lalu sebutkan kekurangannya.")
}

private fun clipMissionText(text: String?, max: Int): String? {
    val value = text?.trim().orEmpty()
    if (value.isEmpty()) return null
    return if (value.length <= max) value else value.take(max) + "\n…(dipotong)"
}

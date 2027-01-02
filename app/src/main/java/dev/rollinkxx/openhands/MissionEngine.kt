package dev.rollinkxx.openhands

import dev.rollinkxx.openhands.data.MissionDao
import dev.rollinkxx.openhands.data.MissionWorker
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.StartOptions
import dev.rollinkxx.openhands.data.StartTask
import dev.rollinkxx.openhands.ui.MissionPlan
import dev.rollinkxx.openhands.ui.MissionStatus
import dev.rollinkxx.openhands.ui.WorkerResult
import dev.rollinkxx.openhands.ui.WorkerStage
import dev.rollinkxx.openhands.ui.buildMergePrompt
import dev.rollinkxx.openhands.ui.deriveMissionStatus
import dev.rollinkxx.openhands.ui.latestAssistantText
import dev.rollinkxx.openhands.ui.workerStageFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Runs the side effects of an agent-network mission: starts worker conversations in the source
 * sandbox, refreshes their stages from the server, and starts one merge conversation.
 */
class MissionEngine(
    private val api: OpenHandsApi,
    private val dao: MissionDao,
    private val accountId: String,
    private val track: (List<String>) -> Unit = {},
    private val startPollMs: Long = 2_000L,
    private val maxStartPolls: Int = 90,
) {
    private suspend fun awaitStart(task: StartTask, onStatus: (String) -> Unit = {}): StartTask {
        var current = task
        var attempts = 0
        while (current.status != "READY" && current.status != "ERROR" && attempts < maxStartPolls) {
            onStatus(current.status)
            delay(startPollMs)
            val next = api.getStartTask(current.id) ?: throw IllegalStateException("Status memulai tidak ditemukan.")
            current = next
            attempts++
        }
        return current
    }

    /** Starts one conversation per planned worker in the source sandbox with a fresh workspace. */
    suspend fun startWorkers(
        missionId: String,
        plan: MissionPlan,
        onProgress: (MissionWorker) -> Unit = {},
    ): List<MissionWorker> {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        val now = System.currentTimeMillis()
        val rows = plan.workers.mapIndexed { index, worker ->
            MissionWorker(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                missionId = missionId,
                position = index,
                role = worker.role,
                title = worker.title,
                prompt = worker.prompt,
                conversationId = null,
                stage = WorkerStage.STARTING.name,
                detail = null,
                updatedAt = now,
            )
        }
        dao.deleteWorkers(missionId, accountId)
        dao.upsertWorkers(rows)

        val sandboxId = mission.sandboxId
        if (!sandboxId.isNullOrBlank()) {
            val source = try {
                api.getConversation(mission.sourceConversationId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (source?.sandboxStatus.equals("PAUSED", ignoreCase = true)) {
                try {
                    api.resumeSandbox(sandboxId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Starting the worker below will report the sandbox error if it persists.
                }
            }
        }

        for (row in rows) {
            val updated = try {
                val task = api.startConversation(
                    prompt = row.prompt,
                    repository = null,
                    branch = null,
                    title = row.title,
                    options = StartOptions(
                        sourceConversationId = mission.sourceConversationId,
                        sandboxId = mission.sandboxId,
                        sandboxWorkspace = "new",
                    ),
                )
                val finished = awaitStart(task)
                val convId = finished.appConversationId
                if (finished.status == "READY" && !convId.isNullOrBlank()) {
                    row.copy(
                        conversationId = convId,
                        stage = WorkerStage.RUNNING.name,
                        detail = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                } else {
                    row.copy(
                        stage = WorkerStage.FAILED.name,
                        detail = finished.detail ?: "Gagal memulai pekerja.",
                        updatedAt = System.currentTimeMillis(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                row.copy(
                    stage = WorkerStage.FAILED.name,
                    detail = e.message ?: "Gagal memulai pekerja.",
                    updatedAt = System.currentTimeMillis(),
                )
            }
            dao.upsertWorkers(listOf(updated))
            onProgress(updated)
            updated.conversationId?.let { track(listOf(it)) }
        }

        refresh(missionId)
        return dao.workers(missionId, accountId)
    }

    /** Refreshes worker stages from the server and saves the derived mission status. */
    suspend fun refresh(missionId: String): dev.rollinkxx.openhands.data.Mission {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        val workers = dao.workers(missionId, accountId)
        val now = System.currentTimeMillis()
        val updatedWorkers = workers.map { worker ->
            val convId = worker.conversationId ?: return@map worker
            try {
                val conv = api.getConversation(convId)
                when {
                    conv == null -> worker.copy(
                        stage = WorkerStage.MISSING.name,
                        detail = null,
                        updatedAt = now,
                    )
                    conv.sandboxStatus.equals("ERROR", ignoreCase = true) ||
                        conv.sandboxStatus.equals("MISSING", ignoreCase = true) -> worker.copy(
                        stage = WorkerStage.FAILED.name,
                        detail = "Sandbox ${conv.sandboxStatus}",
                        updatedAt = now,
                    )
                    else -> worker.copy(
                        stage = workerStageFor(conv.executionStatus).name,
                        detail = null,
                        updatedAt = now,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Network hiccup: keep the last known stage for the next refresh.
                worker
            }
        }
        if (updatedWorkers != workers) dao.upsertWorkers(updatedWorkers)

        val mergeId = mission.mergeConversationId
        var mergeStage: WorkerStage? = null
        if (mergeId != null) {
            val conv = try {
                api.getConversation(mergeId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val touched = mission.copy(updatedAt = now)
                dao.upsertMission(touched)
                return touched
            }
            mergeStage = when {
                conv == null -> WorkerStage.MISSING
                conv.sandboxStatus.equals("ERROR", ignoreCase = true) ||
                    conv.sandboxStatus.equals("MISSING", ignoreCase = true) -> WorkerStage.FAILED
                else -> workerStageFor(conv.executionStatus)
            }
        }

        val stages = updatedWorkers.map { worker ->
            try {
                WorkerStage.valueOf(worker.stage)
            } catch (_: IllegalArgumentException) {
                WorkerStage.FAILED
            }
        }
        val status = deriveMissionStatus(stages, mergeStage)
        val saved = mission.copy(status = status.name, updatedAt = now)
        dao.upsertMission(saved)
        return saved
    }

    /** Collects each done worker's summary and diff, then starts one merge conversation. */
    suspend fun startMerge(missionId: String, onStatus: (String) -> Unit = {}): String {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        val workers = dao.workers(missionId, accountId)
            .filter { it.conversationId != null && it.stage == WorkerStage.DONE.name }
        if (workers.isEmpty()) throw IllegalStateException("Belum ada pekerjaan yang selesai.")

        val results = workers.map { worker ->
            val id = worker.conversationId!!
            val summary = try {
                latestAssistantText(api.searchEvents(id, limit = 30).items)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val changes = try {
                api.getGitChanges(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val diff = changes.take(10).mapNotNull { change ->
                try {
                    api.getGitDiff(id, change.path).diff.takeIf { it.isNotBlank() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }.joinToString("\n").ifBlank { null }
            WorkerResult(worker.title, summary, diff)
        }

        val title = "Gabung: " + (mission.sourceTitle?.take(40) ?: mission.goal.take(40))
        val task = api.startConversation(
            prompt = buildMergePrompt(mission.goal, results),
            repository = null,
            branch = null,
            title = title,
            options = StartOptions(
                sourceConversationId = mission.sourceConversationId,
                sandboxId = mission.sandboxId,
                sandboxWorkspace = "new",
            ),
        )
        val finished = awaitStart(task, onStatus)
        val id = finished.appConversationId
        if (finished.status != "READY" || id.isNullOrBlank()) {
            throw IllegalStateException(finished.detail ?: "Gagal memulai penggabung.")
        }
        dao.upsertMission(
            mission.copy(
                mergeConversationId = id,
                status = MissionStatus.MERGING.name,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        track(listOf(id))
        return id
    }
}

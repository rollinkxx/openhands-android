package dev.rollinkxx.openhands

import dev.rollinkxx.openhands.data.Mission
import dev.rollinkxx.openhands.data.MissionDao
import dev.rollinkxx.openhands.data.MissionWorker
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.StartOptions
import dev.rollinkxx.openhands.data.StartTask
import dev.rollinkxx.openhands.ui.MissionPlan
import dev.rollinkxx.openhands.ui.MissionStatus
import dev.rollinkxx.openhands.ui.PlannedWorker
import dev.rollinkxx.openhands.ui.WorkerResult
import dev.rollinkxx.openhands.ui.WorkerStage
import dev.rollinkxx.openhands.ui.buildMergePrompt
import dev.rollinkxx.openhands.ui.buildVerifyPrompt
import dev.rollinkxx.openhands.ui.deriveMissionStatus
import dev.rollinkxx.openhands.ui.WORKSPACE_SAME
import dev.rollinkxx.openhands.ui.latestAssistantText
import dev.rollinkxx.openhands.ui.mergeWorkspaceFor
import dev.rollinkxx.openhands.ui.normalizedWorker
import dev.rollinkxx.openhands.ui.parseVerifyVerdict
import dev.rollinkxx.openhands.ui.workerQuestion
import dev.rollinkxx.openhands.ui.workerStageFor
import dev.rollinkxx.openhands.ui.workspaceFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Runs the side effects of an agent-network mission: starts worker conversations in the source
 * sandbox, refreshes their stages from the server, starts one merge conversation, and starts one
 * verification conversation in the merge workspace.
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
            val clean = normalizedWorker(worker, index)
            MissionWorker(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                missionId = missionId,
                position = index,
                role = clean.role,
                title = clean.title,
                prompt = clean.prompt,
                workspace = clean.workspace,
                conversationId = null,
                stage = WorkerStage.STARTING.name,
                detail = null,
                updatedAt = now,
            )
        }
        dao.deleteWorkers(missionId, accountId)
        dao.upsertWorkers(rows)
        resumeSandboxIfPaused(mission)
        coroutineScope {
            rows.map { row -> async { startWorkerRow(mission, row, onProgress) } }.awaitAll()
        }
        refresh(missionId)
        return dao.workers(missionId, accountId)
    }

    /** Resumes the shared sandbox when the source conversation reports it paused. */
    private suspend fun resumeSandboxIfPaused(mission: Mission) {
        val sandboxId = mission.sandboxId
        if (sandboxId.isNullOrBlank()) return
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

    /** Starts one worker conversation and saves its result. Failures stay on this row only. */
    private suspend fun startWorkerRow(
        mission: Mission,
        row: MissionWorker,
        onProgress: (MissionWorker) -> Unit = {},
    ): MissionWorker {
        val updated = try {
            val task = api.startConversation(
                prompt = row.prompt,
                repository = null,
                branch = null,
                title = row.title,
                options = StartOptions(
                    sourceConversationId = mission.sourceConversationId,
                    sandboxId = mission.sandboxId,
                    sandboxWorkspace = workspaceFor(row.workspace),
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
        return updated
    }

    /** Starts a new conversation for a worker that failed or went missing. */
    suspend fun retryWorker(missionId: String, workerId: String): Mission {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        if (mission.mergeConversationId != null || mission.verifyConversationId != null) {
            error("Misi sudah masuk tahap gabung.")
        }
        val worker = dao.worker(workerId, accountId) ?: error("Pekerja tidak ditemukan.")
        val stage = try {
            WorkerStage.valueOf(worker.stage)
        } catch (_: IllegalArgumentException) {
            WorkerStage.FAILED
        }
        if (stage != WorkerStage.FAILED && stage != WorkerStage.MISSING) {
            error("Hanya pekerja gagal atau hilang yang bisa diulang.")
        }
        val reset = worker.copy(
            conversationId = null,
            stage = WorkerStage.STARTING.name,
            detail = null,
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertWorkers(listOf(reset))
        if (mission.status != MissionStatus.RUNNING.name) {
            dao.upsertMission(mission.copy(status = MissionStatus.RUNNING.name, updatedAt = System.currentTimeMillis()))
        }
        resumeSandboxIfPaused(mission)
        startWorkerRow(mission, reset)
        return refresh(missionId)
    }

    /** Adds one new worker to a mission that has not started merging yet. */
    suspend fun addWorker(missionId: String, planned: PlannedWorker): Mission {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        if (mission.mergeConversationId != null || mission.verifyConversationId != null) {
            error("Misi sudah masuk tahap gabung.")
        }
        val existing = dao.workers(missionId, accountId)
        val index = existing.size
        val clean = normalizedWorker(planned, index)
        if (clean.prompt.isEmpty()) error("Instruksi pekerja tidak boleh kosong.")
        val position = (existing.maxOfOrNull { it.position } ?: -1) + 1
        val now = System.currentTimeMillis()
        val row = MissionWorker(
            id = UUID.randomUUID().toString(),
            accountId = accountId,
            missionId = missionId,
            position = position,
            role = clean.role,
            title = clean.title,
            prompt = clean.prompt,
            workspace = clean.workspace,
            conversationId = null,
            stage = WorkerStage.STARTING.name,
            detail = null,
            updatedAt = now,
        )
        dao.upsertWorkers(listOf(row))
        if (mission.status != MissionStatus.RUNNING.name) {
            dao.upsertMission(mission.copy(status = MissionStatus.RUNNING.name, updatedAt = now))
        }
        resumeSandboxIfPaused(mission)
        startWorkerRow(mission, row)
        return refresh(missionId)
    }

    /** Sends the user's answer to a waiting worker and marks it running again. */
    suspend fun sendWorkerReply(workerId: String, text: String) {
        val worker = dao.worker(workerId, accountId) ?: error("Pekerja tidak ditemukan.")
        val convId = worker.conversationId ?: error("Percakapan pekerja belum ada.")
        val answer = text.trim()
        if (answer.isEmpty()) error("Balasan tidak boleh kosong.")
        val result = api.sendMessage(convId, answer)
        if (!result.success) {
            throw IllegalStateException(result.message?.takeIf { it.isNotBlank() } ?: "Gagal mengirim balasan.")
        }
        dao.upsertWorkers(
            listOf(
                worker.copy(
                    stage = WorkerStage.RUNNING.name,
                    detail = null,
                    updatedAt = System.currentTimeMillis(),
                ),
            ),
        )
    }

    /** Refreshes worker stages from the server and saves the derived mission status. */
    suspend fun refresh(missionId: String): Mission {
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
                    else -> {
                        val stage = workerStageFor(conv.executionStatus)
                        val question = if (stage == WorkerStage.WAITING) {
                            try {
                                workerQuestion(latestAssistantText(api.searchEvents(convId, limit = 10).items))
                                    ?: worker.detail
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                worker.detail
                            }
                        } else {
                            null
                        }
                        worker.copy(
                            stage = stage.name,
                            detail = question,
                            updatedAt = now,
                        )
                    }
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

        val verifyId = mission.verifyConversationId
        var verifyStage: WorkerStage? = null
        var verdict = mission.verifyVerdict
        if (verifyId != null) {
            val conv = try {
                api.getConversation(verifyId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val touched = mission.copy(updatedAt = now)
                dao.upsertMission(touched)
                return touched
            }
            verifyStage = when {
                conv == null -> WorkerStage.MISSING
                conv.sandboxStatus.equals("ERROR", ignoreCase = true) ||
                    conv.sandboxStatus.equals("MISSING", ignoreCase = true) -> WorkerStage.FAILED
                else -> workerStageFor(conv.executionStatus)
            }
            verdict = if (verifyStage == WorkerStage.DONE) {
                val text = try {
                    latestAssistantText(api.searchEvents(verifyId, limit = 10).items)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                parseVerifyVerdict(text)?.name
            } else {
                null
            }
        }

        val stages = updatedWorkers.map { worker ->
            try {
                WorkerStage.valueOf(worker.stage)
            } catch (_: IllegalArgumentException) {
                WorkerStage.FAILED
            }
        }
        val status = deriveMissionStatus(stages, mergeStage, verifyStage, verdict)
        val saved = mission.copy(status = status.name, verifyVerdict = verdict, updatedAt = now)
        dao.upsertMission(saved)
        return saved
    }

    /**
     * Collects each done worker's summary and all changed-file diffs, then starts one merge
     * conversation. Workers in the "same" workspace already share the source workspace, so the
     * merge runs there and skips their diff.
     */
    suspend fun startMerge(missionId: String, onStatus: (String) -> Unit = {}): String {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        if (mission.mergeConversationId != null || mission.verifyConversationId != null) {
            error("Misi sudah masuk tahap gabung.")
        }
        val workers = dao.workers(missionId, accountId)
            .filter { it.conversationId != null && it.stage == WorkerStage.DONE.name }
        if (workers.isEmpty()) throw IllegalStateException("Belum ada pekerjaan yang selesai.")

        val results = workers.map { worker ->
            val id = worker.conversationId!!
            val workspace = workspaceFor(worker.workspace)
            val summary = try {
                latestAssistantText(api.searchEvents(id, limit = 30).items)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val diff = if (workspace == WORKSPACE_SAME) {
                null
            } else {
                val changes = try {
                    api.getGitChanges(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                changes.mapNotNull { change ->
                    try {
                        val full = api.getGitDiff(id, change.path)
                        val text = full.diff.takeIf { it.isNotBlank() }
                            ?: full.modified.takeIf { it.isNotBlank() }?.let { "+++ ${change.path}\n$it" }
                        text
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }.joinToString("\n").ifBlank { null }
            }
            WorkerResult(worker.title, summary, diff, workspace)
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
                sandboxWorkspace = mergeWorkspaceFor(results),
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

    /** Starts the verification conversation in the merge conversation's workspace. */
    suspend fun startVerify(missionId: String, onStatus: (String) -> Unit = {}): String {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        if (mission.verifyConversationId != null) error("Verifikasi sudah dimulai.")
        val mergeId = mission.mergeConversationId ?: error("Penggabung belum ada.")
        if (mission.status != MissionStatus.READY_TO_VERIFY.name) {
            error("Penggabung belum selesai.")
        }
        val title = "Verifikasi: " + (mission.sourceTitle?.take(40) ?: mission.goal.take(40))
        val id = startVerifyConversation(
            mission = mission,
            mergeId = mergeId,
            prompt = buildVerifyPrompt(mission.goal),
            title = title,
            onStatus = onStatus,
        )
        dao.upsertMission(
            mission.copy(
                verifyConversationId = id,
                verifyVerdict = null,
                status = MissionStatus.VERIFYING.name,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return id
    }

    /**
     * Starts a new checker in the merge workspace after a failed verification. The previous
     * checker's answer is added to the prompt so the new checker knows what is still missing.
     */
    suspend fun reverify(missionId: String, onStatus: (String) -> Unit = {}): String {
        val mission = dao.mission(missionId, accountId) ?: error("Misi tidak ditemukan.")
        if (mission.status != MissionStatus.VERIFY_FAILED.name) error("Verifikasi belum gagal.")
        val mergeId = mission.mergeConversationId ?: error("Penggabung belum ada.")
        val previous = mission.verifyConversationId?.let { id ->
            try {
                latestAssistantText(api.searchEvents(id, limit = 30).items)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        val title = "Verifikasi ulang: " + (mission.sourceTitle?.take(40) ?: mission.goal.take(40))
        val id = startVerifyConversation(
            mission = mission,
            mergeId = mergeId,
            prompt = buildVerifyPrompt(mission.goal, previous),
            title = title,
            onStatus = onStatus,
        )
        dao.upsertMission(
            mission.copy(
                verifyConversationId = id,
                verifyVerdict = null,
                status = MissionStatus.VERIFYING.name,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        return id
    }

    /** Starts one checker conversation in the merge workspace and tracks it. */
    private suspend fun startVerifyConversation(
        mission: Mission,
        mergeId: String,
        prompt: String,
        title: String,
        onStatus: (String) -> Unit,
    ): String {
        val task = api.startConversation(
            prompt = prompt,
            repository = null,
            branch = null,
            title = title,
            options = StartOptions(
                sourceConversationId = mergeId,
                sandboxId = mission.sandboxId,
                sandboxWorkspace = WORKSPACE_SAME,
            ),
        )
        val finished = awaitStart(task, onStatus)
        val id = finished.appConversationId
        if (finished.status != "READY" || id.isNullOrBlank()) {
            throw IllegalStateException(finished.detail ?: "Gagal memulai pemeriksa.")
        }
        track(listOf(id))
        return id
    }
}

package dev.rollinkxx.openhands.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.AgentMonitor
import dev.rollinkxx.openhands.MissionEngine
import dev.rollinkxx.openhands.data.AppDatabase
import dev.rollinkxx.openhands.data.Mission
import dev.rollinkxx.openhands.data.MissionWorker
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val MISSION_POLL_MS = 3_000L
private const val PLANNER_POLL_MS = 2_000L
private const val PLANNER_MAX_POLLS = 150

/** Mission status line text shown above the worker cards. */
private fun missionStatusLabel(status: String): String = when (status) {
    MissionStatus.RUNNING.name -> "Misi berjalan"
    MissionStatus.READY_TO_MERGE.name -> "Semua pekerja selesai"
    MissionStatus.MERGING.name -> "Agen penggabung sedang bekerja..."
    MissionStatus.READY_TO_VERIFY.name -> "Siap diverifikasi"
    MissionStatus.VERIFYING.name -> "Agen pemeriksa sedang bekerja..."
    MissionStatus.DONE.name -> "Misi selesai"
    MissionStatus.VERIFY_FAILED.name -> "Verifikasi gagal"
    MissionStatus.FAILED.name -> "Misi gagal"
    else -> status
}

/** Worker stage text shown under the worker role. */
private fun workerStageLabel(stage: String): String = when (stage) {
    WorkerStage.STARTING.name -> "menyiapkan"
    WorkerStage.RUNNING.name -> "bekerja"
    WorkerStage.WAITING.name -> "menunggu keputusan"
    WorkerStage.DONE.name -> "selesai"
    WorkerStage.FAILED.name -> "gagal"
    WorkerStage.MISSING.name -> "hilang"
    else -> stage.lowercase()
}

private fun workspaceLabel(workspace: String): String =
    if (workspace == WORKSPACE_SAME) "workspace sama" else "workspace baru"

private fun isMissionActive(status: String?): Boolean =
    status == MissionStatus.RUNNING.name ||
        status == MissionStatus.MERGING.name ||
        status == MissionStatus.VERIFYING.name

@Composable
fun MissionScreen(
    api: OpenHandsApi,
    accountId: String,
    sourceConversationId: String,
    sourceTitle: String?,
    sandboxId: String?,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).missionDao() }
    val engine = remember(api, accountId) {
        MissionEngine(api, dao, accountId, track = { ids -> AgentMonitor.trackAll(context, ids) })
    }
    val scope = rememberCoroutineScope()
    var mission by remember { mutableStateOf<Mission?>(null) }
    var workers by remember { mutableStateOf<List<MissionWorker>>(emptyList()) }
    var goal by remember { mutableStateOf("") }
    var draftWorkers by remember { mutableStateOf<List<PlannedWorker>?>(null) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var addFormOpen by remember { mutableStateOf(false) }
    var addTitle by remember { mutableStateOf("") }
    var addRole by remember { mutableStateOf("") }
    var addWorkspace by remember { mutableStateOf(WORKSPACE_NEW) }
    var addPrompt by remember { mutableStateOf("") }
    var replies by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun loadMission(id: String) {
        mission = withContext(Dispatchers.IO) { dao.mission(id, accountId) } ?: mission
        workers = withContext(Dispatchers.IO) { dao.workers(id, accountId) }
    }

    LaunchedEffect(sourceConversationId, accountId) {
        val loaded = try {
            withContext(Dispatchers.IO) { dao.latestForSource(sourceConversationId, accountId) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (loaded != null) {
            mission = loaded
            goal = loaded.goal
            workers = try {
                withContext(Dispatchers.IO) { dao.workers(loaded.id, accountId) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    // Polling while a mission runs, merges, or verifies. Leaving the screen cancels the effect.
    LaunchedEffect(mission?.id, mission?.status) {
        val id = mission?.id ?: return@LaunchedEffect
        if (!isMissionActive(mission?.status)) return@LaunchedEffect
        while (true) {
            delay(MISSION_POLL_MS)
            val fresh = try {
                withContext(Dispatchers.IO) { engine.refresh(id) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            mission = fresh
            workers = try {
                withContext(Dispatchers.IO) { dao.workers(id, accountId) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                workers
            }
            if (!isMissionActive(fresh.status)) break
        }
    }

    fun requestPlan() {
        if (busy) return
        val text = goal.trim()
        if (text.isEmpty()) return
        busy = true
        error = null
        statusText = "Agen menyusun rencana..."
        scope.launch {
            try {
                val baseline = try {
                    latestAssistantText(api.searchEvents(sourceConversationId, limit = 10).items)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val sent = api.sendMessage(sourceConversationId, plannerPrompt(text))
                if (!sent.success) {
                    error = friendlyError(sent.message) ?: "Gagal mengirim permintaan rencana."
                    return@launch
                }
                var idleChecks = 0
                var parsed: MissionPlan? = null
                var readable = true
                for (i in 0 until PLANNER_MAX_POLLS) {
                    delay(PLANNER_POLL_MS)
                    val conv = try {
                        api.getConversation(sourceConversationId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    val status = conv?.executionStatus?.lowercase()
                    if (status == "running" || status == "paused" || status == "waiting_for_confirmation") {
                        idleChecks = 0
                        continue
                    }
                    val latest = try {
                        latestAssistantText(api.searchEvents(sourceConversationId, limit = 30).items)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (latest == null || latest == baseline) continue
                    val candidate = parseMissionPlan(latest)
                    if (candidate != null) {
                        parsed = candidate
                        break
                    }
                    idleChecks++
                    if (idleChecks >= 3) {
                        readable = false
                        break
                    }
                }
                if (parsed != null) {
                    draftWorkers = parsed.workers
                    editingIndex = null
                    error = null
                } else if (!readable) {
                    error = "Rencana tidak bisa dibaca. Coba lagi."
                } else {
                    error = "Agen belum selesai menyusun rencana. Buka percakapan sumber lalu coba lagi."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal menyusun rencana."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun startMission(workersToStart: List<PlannedWorker>) {
        if (busy) return
        if (!isValidPlan(workersToStart)) {
            error = "Setiap pekerja perlu instruksi dan workspace yang valid. Minimal 1 pekerja."
            return
        }
        busy = true
        error = null
        statusText = "Menyiapkan pekerja..."
        scope.launch {
            var inserted: Mission? = null
            try {
                val now = System.currentTimeMillis()
                val m = Mission(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    sourceConversationId = sourceConversationId,
                    sourceTitle = sourceTitle,
                    sandboxId = sandboxId,
                    goal = goal.trim(),
                    status = MissionStatus.RUNNING.name,
                    createdAt = now,
                    updatedAt = now,
                )
                withContext(Dispatchers.IO) { dao.upsertMission(m) }
                inserted = m
                val plan = MissionPlan(workersToStart.mapIndexed { index, worker -> normalizedWorker(worker, index) })
                withContext(Dispatchers.IO) { engine.startWorkers(m.id, plan) }
                loadMission(m.id)
                draftWorkers = null
                editingIndex = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal memulai pekerja."
                val saved = inserted
                if (saved != null) {
                    try {
                        loadMission(saved.id)
                        draftWorkers = null
                    } catch (e2: CancellationException) {
                        throw e2
                    } catch (_: Exception) {
                        // Keep the error on screen even if the reload fails.
                    }
                }
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun merge() {
        val m = mission ?: return
        if (busy) return
        busy = true
        error = null
        statusText = "Mengumpulkan hasil pekerja..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) { engine.startMerge(m.id) }
                loadMission(m.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal memulai penggabung."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun verify() {
        val m = mission ?: return
        if (busy) return
        busy = true
        error = null
        statusText = "Menyiapkan agen pemeriksa..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) { engine.startVerify(m.id) }
                loadMission(m.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal memulai pemeriksa."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun reverify() {
        val m = mission ?: return
        if (busy) return
        busy = true
        error = null
        statusText = "Menyiapkan pemeriksa ulang..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) { engine.reverify(m.id) }
                loadMission(m.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal memulai pemeriksa ulang."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun retry(workerId: String) {
        val m = mission ?: return
        if (busy) return
        busy = true
        error = null
        statusText = "Mengulang pekerja..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) { engine.retryWorker(m.id, workerId) }
                loadMission(m.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal mengulang pekerja."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun addWorker() {
        val m = mission ?: return
        if (busy) return
        val prompt = addPrompt.trim()
        if (prompt.isEmpty()) return
        busy = true
        error = null
        statusText = "Menambah pekerja..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    engine.addWorker(m.id, PlannedWorker(addRole.trim(), addTitle.trim(), prompt, addWorkspace))
                }
                addTitle = ""
                addRole = ""
                addWorkspace = WORKSPACE_NEW
                addPrompt = ""
                addFormOpen = false
                loadMission(m.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal menambah pekerja."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun reply(workerId: String) {
        val text = replies[workerId].orEmpty().trim()
        if (busy || text.isEmpty()) return
        busy = true
        error = null
        statusText = "Mengirim balasan..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) { engine.sendWorkerReply(workerId, text) }
                replies = replies - workerId
                val m = mission
                if (m != null) loadMission(m.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal mengirim balasan."
            } finally {
                busy = false
                statusText = ""
            }
        }
    }

    fun reload() {
        val m = mission ?: return
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) { engine.refresh(m.id) }
                mission = fresh
                workers = withContext(Dispatchers.IO) { dao.workers(m.id, accountId) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendlyError(e.message) ?: "Gagal memperbarui misi."
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaperIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Misi agen",
                    color = Ink,
                    fontSize = AppType.message.fontSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = sourceTitle?.takeIf { it.isNotBlank() } ?: sourceConversationId,
                    color = Muted,
                    fontSize = AppType.meta.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        val currentMission = mission
        val currentDraft = draftWorkers
        if (currentMission == null) {
            Text("Tujuan misi", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = goal,
                onValueChange = { goal = it },
                placeholder = "Tulis tujuan besar...",
                modifier = Modifier.fillMaxWidth(),
                maxLines = 6,
                testTag = "mission_goal",
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = "Buat rencana",
                onClick = ::requestPlan,
                enabled = !busy && goal.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )

            if (busy && currentDraft == null) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = Tangerine,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(statusText, color = Muted, fontSize = AppType.meta.fontSize)
                }
            }

            if (currentDraft != null) {
                Spacer(Modifier.height(18.dp))
                Text(
                    "Rencana (${currentDraft.size} pekerja)",
                    color = Ink,
                    fontSize = AppType.chip.fontSize,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    currentDraft.forEachIndexed { index, worker ->
                        val editing = editingIndex == index
                        MissionCard(
                            title = worker.title.ifBlank { "Pekerja ${index + 1}" },
                            meta = worker.role.ifBlank { "pekerja" } + " \u00B7 " + workspaceLabel(worker.workspace),
                            body = worker.prompt.ifBlank { "(instruksi belum diisi)" },
                            maxBodyLines = if (editing) 6 else 4,
                        ) {
                            if (editing) {
                                PaperTextField(
                                    value = worker.title,
                                    onValueChange = { value ->
                                        draftWorkers = currentDraft.toMutableList().also { it[index] = worker.copy(title = value) }
                                    },
                                    placeholder = "Judul singkat",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                PaperTextField(
                                    value = worker.role,
                                    onValueChange = { value ->
                                        draftWorkers = currentDraft.toMutableList().also { it[index] = worker.copy(role = value) }
                                    },
                                    placeholder = "Role (contoh: kode)",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Workspace: ${workspaceLabel(worker.workspace)}",
                                        color = Ink,
                                        fontSize = AppType.meta.fontSize,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    TextAction(
                                        text = if (worker.workspace == WORKSPACE_SAME) "Pakai workspace baru" else "Pakai workspace sama",
                                        enabled = !busy,
                                    ) {
                                        val next = if (worker.workspace == WORKSPACE_SAME) WORKSPACE_NEW else WORKSPACE_SAME
                                        draftWorkers = currentDraft.toMutableList().also { it[index] = worker.copy(workspace = next) }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                PaperTextField(
                                    value = worker.prompt,
                                    onValueChange = { value ->
                                        draftWorkers = currentDraft.toMutableList().also { it[index] = worker.copy(prompt = value) }
                                    },
                                    placeholder = "Instruksi lengkap untuk pekerja",
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextAction("Selesai", enabled = true) { editingIndex = null }
                                    Spacer(Modifier.width(12.dp))
                                    TextAction("Hapus", enabled = !busy) {
                                        val next = currentDraft.toMutableList().also { it.removeAt(index) }
                                        draftWorkers = next
                                        editingIndex = null
                                        if (next.isEmpty()) draftWorkers = null
                                    }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextAction("Ubah", enabled = !busy) { editingIndex = index }
                                    Spacer(Modifier.width(12.dp))
                                    TextAction("Hapus", enabled = !busy) {
                                        val next = currentDraft.toMutableList().also { it.removeAt(index) }
                                        draftWorkers = next
                                        editingIndex = null
                                        if (next.isEmpty()) draftWorkers = null
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextAction("+ Tambah pekerja", enabled = !busy) {
                    val next = currentDraft + PlannedWorker("", "", "")
                    draftWorkers = next
                    editingIndex = next.lastIndex
                }
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    text = "Mulai ${currentDraft.size} pekerja",
                    onClick = { startMission(currentDraft) },
                    enabled = !busy && isValidPlan(currentDraft),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Tangerine,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(statusText, color = Muted, fontSize = AppType.meta.fontSize)
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextAction("Susun ulang", enabled = !busy) {
                    draftWorkers = null
                    editingIndex = null
                    error = null
                }
            }
        } else {
            Text(
                text = missionStatusLabel(currentMission.status),
                color = Ink,
                fontSize = AppType.message.fontSize,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tujuan: ${currentMission.goal}",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (worker in workers) {
                    val convId = worker.conversationId
                    val waiting = worker.stage == WorkerStage.WAITING.name && convId != null
                    val canRetry = (worker.stage == WorkerStage.FAILED.name || worker.stage == WorkerStage.MISSING.name) &&
                        currentMission.mergeConversationId == null && currentMission.verifyConversationId == null
                    MissionCard(
                        title = worker.title,
                        meta = worker.role + " \u00B7 " + workspaceLabel(worker.workspace),
                        body = workerStageLabel(worker.stage) + (worker.detail?.takeIf { worker.stage != WorkerStage.WAITING.name }?.let { " \u00B7 $it" } ?: ""),
                        maxBodyLines = 3,
                    ) {
                        if (worker.stage == WorkerStage.WAITING.name && worker.detail != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = worker.detail,
                                color = Ink,
                                fontSize = AppType.meta.fontSize,
                                lineHeight = 18.sp,
                            )
                        }
                        if (waiting) {
                            Spacer(Modifier.height(8.dp))
                            PaperTextField(
                                value = replies[worker.id].orEmpty(),
                                onValueChange = { value -> replies = replies + (worker.id to value) },
                                placeholder = "Tulis balasan untuk pekerja ini...",
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "mission_reply_${worker.id}",
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextAction("Kirim balasan", enabled = !busy && !replies[worker.id].isNullOrBlank()) {
                                    reply(worker.id)
                                }
                            }
                        }
                        if (convId != null || canRetry) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (convId != null) {
                                    TextAction("Buka percakapan", enabled = true) { onOpenConversation(convId) }
                                    Spacer(Modifier.width(12.dp))
                                }
                                if (canRetry) {
                                    TextAction("Ulangi", enabled = !busy) { retry(worker.id) }
                                }
                            }
                        }
                    }
                }
            }
            if (currentMission.mergeConversationId == null &&
                currentMission.verifyConversationId == null
            ) {
                Spacer(Modifier.height(6.dp))
                TextAction(if (addFormOpen) "Tutup form pekerja" else "+ Tambah pekerja", enabled = !busy) {
                    addFormOpen = !addFormOpen
                }
                if (addFormOpen) {
                    Spacer(Modifier.height(8.dp))
                    PaperTextField(
                        value = addTitle,
                        onValueChange = { addTitle = it },
                        placeholder = "Judul singkat",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    PaperTextField(
                        value = addRole,
                        onValueChange = { addRole = it },
                        placeholder = "Role (contoh: kode)",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Workspace: ${workspaceLabel(addWorkspace)}",
                            color = Ink,
                            fontSize = AppType.meta.fontSize,
                        )
                        Spacer(Modifier.width(12.dp))
                        TextAction(
                            text = if (addWorkspace == WORKSPACE_SAME) "Pakai workspace baru" else "Pakai workspace sama",
                            enabled = !busy,
                        ) {
                            addWorkspace = if (addWorkspace == WORKSPACE_SAME) WORKSPACE_NEW else WORKSPACE_SAME
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PaperTextField(
                        value = addPrompt,
                        onValueChange = { addPrompt = it },
                        placeholder = "Instruksi lengkap untuk pekerja",
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(
                        text = "Tambah pekerja",
                        onClick = ::addWorker,
                        enabled = !busy && addPrompt.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = Tangerine,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(statusText, color = Muted, fontSize = AppType.meta.fontSize)
                }
                Spacer(Modifier.height(10.dp))
            }
            when {
                currentMission.status == MissionStatus.READY_TO_MERGE.name -> PrimaryButton(
                    text = "Gabung hasil",
                    onClick = ::merge,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                currentMission.status == MissionStatus.READY_TO_VERIFY.name -> PrimaryButton(
                    text = "Verifikasi hasil",
                    onClick = ::verify,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                currentMission.status == MissionStatus.VERIFY_FAILED.name -> PrimaryButton(
                    text = "Verifikasi ulang",
                    onClick = ::reverify,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val mergeId = currentMission.mergeConversationId
            if (mergeId != null && currentMission.status != MissionStatus.READY_TO_VERIFY.name) {
                Spacer(Modifier.height(8.dp))
                TextAction("Buka penggabung", enabled = true) { onOpenConversation(mergeId) }
            }
            val verifyId = currentMission.verifyConversationId
            if (verifyId != null) {
                Spacer(Modifier.height(8.dp))
                TextAction("Buka verifikasi", enabled = true) { onOpenConversation(verifyId) }
            }
            Spacer(Modifier.height(8.dp))
            TextAction("Muat ulang", enabled = !busy, onClick = ::reload)
        }

        val message = error
        if (message != null) {
            Spacer(Modifier.height(12.dp))
            Text(message, color = ErrorRed, fontSize = AppType.meta.fontSize, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun TextAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            color = if (enabled) Muted else Muted.copy(alpha = 0.5f),
            fontSize = AppType.chip.fontSize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MissionCard(
    title: String,
    meta: String,
    body: String,
    maxBodyLines: Int,
    footer: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 16.dp, shift = 3.dp)
            .background(Color.White, shape)
            .border(1.5.dp, Ink, shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Column {
            Text(
                text = title,
                color = Ink,
                fontSize = AppType.chip.fontSize,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = meta,
                color = Muted,
                fontSize = AppType.tiny.fontSize,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (body.isNotBlank()) {
                Text(
                    text = body,
                    color = Ink,
                    fontSize = AppType.meta.fontSize,
                    lineHeight = 18.sp,
                    maxLines = maxBodyLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (footer != null) {
                Spacer(Modifier.height(4.dp))
                footer()
            }
        }
    }
}

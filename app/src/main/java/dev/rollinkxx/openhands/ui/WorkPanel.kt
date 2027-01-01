package dev.rollinkxx.openhands.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.ApiException
import dev.rollinkxx.openhands.data.ConversationSummary
import dev.rollinkxx.openhands.data.GitChange
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.PlanArtifact
import dev.rollinkxx.openhands.data.repoFolder
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class WorkTab(val label: String) { FILES("File"), CHANGES("Perubahan"), PLAN("Plan") }

private data class OpenFile(val path: String, val content: String)

private data class OpenDiff(val path: String, val text: String)

@Composable
fun WorkPanel(
    api: OpenHandsApi,
    conversationId: String,
    conversation: ConversationSummary?,
    tab: WorkTab,
    onTabChange: (WorkTab) -> Unit,
    onBack: () -> Unit,
    onRefreshConversation: () -> Unit,
) {
    var loading by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var resuming by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var files by remember { mutableStateOf<List<String>>(emptyList()) }
    var changes by remember { mutableStateOf<List<GitChange>>(emptyList()) }
    var plan by remember { mutableStateOf<PlanArtifact?>(null) }
    var statusFilter by remember { mutableStateOf<Char?>(null) }
    var showAll by remember { mutableStateOf(false) }
    var openFile by remember { mutableStateOf<OpenFile?>(null) }
    var openDiff by remember { mutableStateOf<OpenDiff?>(null) }
    var opening by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun handleError(e: Exception, fallback: String) {
        if (e is ApiException && e.statusCode == 409) {
            paused = true
        } else {
            error = friendlyError(e.message) ?: fallback
        }
    }

    suspend fun load() {
        loading = true
        error = null
        paused = false
        try {
            val repository = conversation?.repoFolder
            when (tab) {
                WorkTab.FILES -> {
                    files = api.listFiles(conversationId, repository = repository)
                    openFile = null
                }
                WorkTab.CHANGES -> {
                    changes = api.getGitChanges(conversationId, repository = repository)
                    openDiff = null
                }
                WorkTab.PLAN -> {
                    plan = api.getPlan(conversationId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleError(e, "Gagal memuat data.")
        } finally {
            loading = false
        }
    }

    LaunchedEffect(tab, reloadKey) { load() }

    fun openFileAt(path: String) {
        if (opening) return
        opening = true
        scope.launch {
            try {
                openFile = OpenFile(path, api.getFile(conversationId, path, repository = conversation?.repoFolder))
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleError(e, "Gagal membaca file.")
            } finally {
                opening = false
            }
        }
    }

    fun openDiffAt(path: String) {
        if (opening) return
        opening = true
        scope.launch {
            try {
                val diff = api.getGitDiff(conversationId, path, repository = conversation?.repoFolder)
                openDiff = OpenDiff(path, diff.diff.ifBlank { diff.modified })
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleError(e, "Gagal memuat diff.")
            } finally {
                opening = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaperIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali ke chat",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Panel kerja", color = Ink, fontSize = AppType.message.fontSize, fontWeight = FontWeight.Bold)
                Text(
                    text = conversation?.repository?.let { repo ->
                        repo + (conversation.branch?.let { " \u00B7 $it" } ?: "")
                    } ?: (conversation?.title ?: "Percakapan"),
                    color = Muted,
                    fontSize = AppType.tiny.fontSize,
                    maxLines = 1,
                )
            }
            PaperIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = "Muat ulang panel",
                onClick = { reloadKey++ },
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (item in WorkTab.values()) {
                SelectChip(
                    label = item.label,
                    selected = tab == item,
                    onClick = {
                        openFile = null
                        openDiff = null
                        onTabChange(item)
                    },
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (paused) {
            val shape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .hardShadow(radius = 16.dp, shift = 2.dp)
                    .background(AmberSoft, shape)
                    .border(1.5.dp, Ink, shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "Sandbox dijeda. Lanjutkan sandbox untuk memuat data.",
                    color = Ink,
                    fontSize = AppType.meta.fontSize,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = if (resuming) "Melanjutkan..." else "Lanjutkan",
                    enabled = !resuming,
                    onClick = {
                        if (resuming) return@PrimaryButton
                        val sandboxId = conversation?.sandboxId
                        if (sandboxId.isNullOrBlank()) {
                            error = "Sandbox tidak ditemukan untuk percakapan ini."
                            return@PrimaryButton
                        }
                        resuming = true
                        scope.launch {
                            try {
                                api.resumeSandbox(sandboxId)
                                delay(1500)
                                onRefreshConversation()
                                reloadKey++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = e.message ?: "Gagal melanjutkan sandbox."
                            } finally {
                                resuming = false
                            }
                        }
                    },
                )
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
            when (tab) {
                WorkTab.FILES -> {
                    val file = openFile
                    if (file != null) {
                        FileContent(
                            path = file.path,
                            content = file.content,
                            onClose = { openFile = null },
                        )
                    } else if (loading && files.isEmpty()) {
                        CenterSpinner()
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTagCompat("files_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (files.isEmpty() && error == null && !loading) {
                                item("__empty") {
                                    Text("Tidak ada file.", color = Muted, fontSize = AppType.meta.fontSize)
                                }
                            }
                            items(files, key = { it }) { path ->
                                PanelRow(
                                    label = path,
                                    onClick = { openFileAt(path) },
                                )
                            }
                        }
                    }
                }

                WorkTab.CHANGES -> {
                    val diff = openDiff
                    if (diff != null) {
                        DiffContent(
                            path = diff.path,
                            text = diff.text,
                            onClose = { openDiff = null },
                        )
                    } else if (loading && changes.isEmpty()) {
                        CenterSpinner()
                    } else {
                        val normalized = changes.map { it to normalizeFileStatus(it.status) }
                        val filtered = normalized.filter { statusFilter == null || it.second == statusFilter }
                        val visible = if (showAll) filtered else filtered.take(5)
                        Column(Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SelectChip("Semua", statusFilter == null, onClick = {
                                    statusFilter = null
                                    showAll = false
                                }, modifier = Modifier.testTagCompat("filter_all"))
                                SelectChip("M", statusFilter == 'M', onClick = {
                                    statusFilter = 'M'
                                    showAll = false
                                }, modifier = Modifier.testTagCompat("filter_M"))
                                SelectChip("A", statusFilter == 'A', onClick = {
                                    statusFilter = 'A'
                                    showAll = false
                                }, modifier = Modifier.testTagCompat("filter_A"))
                                SelectChip("D", statusFilter == 'D', onClick = {
                                    statusFilter = 'D'
                                    showAll = false
                                }, modifier = Modifier.testTagCompat("filter_D"))
                            }
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .testTagCompat("changes_list"),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (visible.isEmpty() && error == null && !loading) {
                                    item("__empty") {
                                        Text("Tidak ada perubahan file.", color = Muted, fontSize = AppType.meta.fontSize)
                                    }
                                }
                                items(visible, key = { it.first.path }) { (change, status) ->
                                    PanelRow(
                                        label = change.path,
                                        badge = status,
                                        onClick = { openDiffAt(change.path) },
                                    )
                                }
                                if (!showAll && filtered.size > 5) {
                                    item("__all") {
                                        PrimaryButton(
                                            text = "Lihat semua ${filtered.size} file",
                                            onClick = { showAll = true },
                                            background = Color.White,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                WorkTab.PLAN -> {
                    val artifact = plan
                    when {
                        artifact == null && loading -> CenterSpinner()
                        artifact == null -> Text(
                            text = "Belum ada plan.",
                            color = Muted,
                            fontSize = AppType.meta.fontSize,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        !artifact.exists || artifact.content.isBlank() -> Text(
                            text = "Belum ada plan.",
                            color = Muted,
                            fontSize = AppType.meta.fontSize,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        else -> PlanView(artifact)
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterSpinner() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Tangerine, strokeWidth = 3.dp)
    }
}

@Composable
private fun PanelRow(label: String, badge: Char? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 14.dp, shift = 2.dp)
            .background(Color.White, shape)
            .border(1.5.dp, Ink, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (badge != null) {
            StatusBadge(badge)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            color = Ink,
            fontSize = AppType.meta.fontSize,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text("\u203A", color = Muted, fontSize = AppType.message.fontSize, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SubHeader(title: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Ink,
            fontSize = AppType.meta.fontSize,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        SelectChip(label = "Tutup", selected = false, onClick = onClose)
    }
}

@Composable
private fun FileContent(path: String, content: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SubHeader(path, onClose)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            val shape = RoundedCornerShape(14.dp)
            Text(
                text = content.ifEmpty { "(file kosong)" },
                color = Ink,
                fontFamily = FontFamily.Monospace,
                fontSize = AppType.tiny.fontSize,
                lineHeight = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, shape)
                    .border(1.5.dp, Ink, shape)
                    .padding(12.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DiffContent(path: String, text: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SubHeader(path, onClose)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, shape)
                    .border(1.5.dp, Ink, shape)
                    .padding(8.dp),
            ) {
                DiffText(text)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PlanView(plan: PlanArtifact) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, shape)
                .border(1.5.dp, Ink, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            for (line in planLines(plan.content)) {
                when {
                    line.heading -> {
                        Text(
                            text = line.text,
                            color = Ink,
                            fontSize = AppType.chip.fontSize,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 3.dp),
                        )
                    }
                    line.done != null -> {
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(15.dp)
                                    .background(if (line.done) Tangerine else Color.White, RoundedCornerShape(4.dp))
                                    .border(1.5.dp, Ink, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (line.done) Text("\u2713", color = Ink, fontSize = AppType.tiny.fontSize, fontWeight = FontWeight.Black)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = line.text,
                                color = if (line.done) Muted else Ink,
                                fontSize = AppType.meta.fontSize,
                                lineHeight = 18.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = line.text,
                            color = Ink,
                            fontSize = AppType.meta.fontSize,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

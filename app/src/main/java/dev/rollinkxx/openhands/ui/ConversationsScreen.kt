package dev.rollinkxx.openhands.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.AppDatabase
import dev.rollinkxx.openhands.data.CachedConversation
import dev.rollinkxx.openhands.data.ConversationSummary
import dev.rollinkxx.openhands.data.DailyQuota
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SettingsStore
import dev.rollinkxx.openhands.data.UserAccount
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.OnlineGreen
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

@Composable
fun ConversationsScreen(
    api: OpenHandsApi,
    accountId: String? = null,
    account: UserAccount?,
    onAccount: (UserAccount) -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onNewInWorkspace: (WorkspaceLaunch) -> Unit,
    onMission: (WorkspaceLaunch) -> Unit = {},
    onSettings: () -> Unit,
) {
    var conversations by remember { mutableStateOf<List<ConversationSummary>>(emptyList()) }
    var nextPageId by remember { mutableStateOf<String?>(null) }
    var count by remember { mutableStateOf(0) }
    var credits by remember { mutableStateOf<String?>(null) }
    var quota by remember { mutableStateOf<DailyQuota?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var searchInput by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<ConversationSummary?>(null) }
    var renameFor by remember { mutableStateOf<ConversationSummary?>(null) }
    var tagFor by remember { mutableStateOf<ConversationSummary?>(null) }
    var deleteFor by remember { mutableStateOf<ConversationSummary?>(null) }
    var exportText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Cache rows are scoped to the active account so a switch never shows another account's list.
    val cacheAccount = accountId?.takeIf { it.isNotBlank() } ?: SettingsStore.DEFAULT_ACCOUNT_ID

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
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

    suspend fun load(reset: Boolean) {
        try {
            val page = api.searchConversations(
                query = query,
                tag = tagFilter,
                pageId = if (reset) null else nextPageId,
                limit = 30,
            )
            if (reset) {
                conversations = page.items
                count = try {
                    api.countConversations(query, tagFilter)
                } catch (_: Exception) {
                    page.items.size
                }
                try {
                    credits = api.getCredits()
                } catch (_: Exception) {
                    // Credits are optional.
                }
                try {
                    quota = api.getQuotaStatus()
                } catch (_: Exception) {
                    // Daily quota is optional.
                }
                if (account == null) {
                    try {
                        onAccount(api.usersMe())
                    } catch (_: Exception) {
                        // Account info is optional for the list.
                    }
                }
            } else {
                val known = conversations.map { it.id }.toSet()
                conversations = conversations + page.items.filter { it.id !in known }
            }
            nextPageId = page.nextPageId
            error = null
            if (reset) {
                val cached = conversations.map { item ->
                    CachedConversation(
                        id = item.id,
                        accountId = cacheAccount,
                        title = item.title,
                        repository = item.repository,
                        branch = item.branch,
                        sandboxStatus = item.sandboxStatus,
                        executionStatus = item.executionStatus,
                        updatedAt = item.updatedAt,
                    )
                }
                withContext(Dispatchers.IO) {
                    AppDatabase.get(context).conversationDao().upsertAll(cached)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (reset && conversations.isEmpty()) {
                val cached = withContext(Dispatchers.IO) {
                    AppDatabase.get(context).conversationDao().getAll(cacheAccount)
                }
                if (cached.isNotEmpty()) {
                    conversations = cached.map { item ->
                        ConversationSummary(
                            id = item.id,
                            title = item.title,
                            repository = item.repository,
                            branch = item.branch,
                            sandboxId = null,
                            sandboxStatus = item.sandboxStatus,
                            executionStatus = item.executionStatus,
                            updatedAt = item.updatedAt,
                        )
                    }
                    nextPageId = null
                    error = null
                    info = "Mode offline: menampilkan cache lokal."
                    return
                }
            }
            error = e.message ?: "Gagal memuat percakapan."
        }
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            load(reset = true)
            loading = false
            refreshing = false
        }
    }

    fun loadMore() {
        if (loadingMore || nextPageId == null) return
        loadingMore = true
        scope.launch {
            load(reset = false)
            loadingMore = false
        }
    }

    LaunchedEffect(searchInput) {
        delay(350)
        query = searchInput.trim()
    }
    LaunchedEffect(query, tagFilter) {
        loading = true
        load(reset = true)
        loading = false
    }

    val allTags = conversations
        .flatMap { item -> item.tags.map { (k, v) -> "$k=$v" } }
        .distinct()
        .take(8)

    // Conversations with a running task stay at the top; the rest follow by newest update.
    val ordered = remember(conversations) {
        conversations.sortedWith(
            compareByDescending<ConversationSummary> { isTaskActive(it) }
                .thenByDescending { updatedAtMillis(it) }
                .thenByDescending { it.updatedAt },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPaddingCompat()
            .navigationBarsPaddingCompat()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OhLogo(size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("OpenHands", color = Ink, fontSize = AppType.title.fontSize, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(if (error == null) OnlineGreen else Coral, CircleShape),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = account?.let { it.gitName ?: it.email } ?: "OpenHands Cloud",
                        color = Muted,
                        fontSize = AppType.meta.fontSize,
                        maxLines = 1,
                    )
                }
            }
            PaperIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = "Muat ulang",
                onClick = ::refresh,
                background = Color.White,
            )
            Spacer(Modifier.width(6.dp))
            PaperIconButton(
                icon = Icons.Filled.Settings,
                contentDescription = "Pengaturan",
                onClick = onSettings,
                background = Color.White,
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TagPill("Kredit ${credits ?: "..."}")
            TagPill(quotaBadge(quota))
            Text(
                text = "$count percakapan",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (refreshing) {
                CircularProgressIndicator(color = Tangerine, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        PaperTextField(
            value = searchInput,
            onValueChange = { searchInput = it },
            placeholder = "Cari percakapan atau isi pesan...",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            testTag = "search_field",
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelectChip(label = "Semua", selected = tagFilter == null, onClick = { tagFilter = null })
            for (tag in allTags) {
                SelectChip(
                    label = "#$tag",
                    selected = tagFilter == tag,
                    onClick = { tagFilter = if (tagFilter == tag) null else tag },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (error != null) {
            ErrorCard(error!!)
            Spacer(Modifier.height(8.dp))
        }
        if (info != null) {
            Text(info!!, color = Muted, fontSize = AppType.meta.fontSize)
            Spacer(Modifier.height(4.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                loading && conversations.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Tangerine, strokeWidth = 3.dp)
                }

                conversations.isEmpty() && error == null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Belum ada percakapan.\nMulai percakapan baru di tombol bawah.",
                        color = Muted,
                        fontSize = AppType.chip.fontSize,
                        lineHeight = 19.sp,
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTagCompat("conversations_list"),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(ordered, key = { it.id }) { item ->
                        ConversationCard(
                            item = item,
                            onClick = { onOpen(item.id) },
                            onLongClick = { menuFor = item },
                        )
                    }
                    if (nextPageId != null) {
                        item(key = "__more") {
                            PrimaryButton(
                                text = if (loadingMore) "Memuat..." else "Muat lebih banyak",
                                onClick = ::loadMore,
                                enabled = !loadingMore,
                                background = Color.White,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = "Percakapan Baru",
            onClick = onNew,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    val currentMenu = menuFor
    if (currentMenu != null) {
        PaperSheet(
            title = currentMenu.title?.takeIf { it.isNotBlank() } ?: "Percakapan",
            onDismiss = { menuFor = null },
        ) {
            for (mode in WorkspaceMode.entries) {
                SheetItem(
                    text = mode.title,
                    hint = mode.hint,
                    onClick = {
                        menuFor = null
                        onNewInWorkspace(
                            WorkspaceLaunch(
                                sourceConversationId = currentMenu.id,
                                sourceTitle = currentMenu.title,
                                sourceRepository = currentMenu.repository,
                                sourceBranch = currentMenu.branch,
                                sandboxId = currentMenu.sandboxId,
                                mode = mode,
                            ),
                        )
                    },
                )
            }
            SheetItem(
                text = "Jaringan agen",
                hint = "Pecah tujuan jadi beberapa agen yang bekerja bersamaan di sandbox ini.",
                onClick = {
                    menuFor = null
                    onMission(
                        WorkspaceLaunch(
                            sourceConversationId = currentMenu.id,
                            sourceTitle = currentMenu.title,
                            sourceRepository = currentMenu.repository,
                            sourceBranch = currentMenu.branch,
                            sandboxId = currentMenu.sandboxId,
                            mode = WorkspaceMode.NEW,
                        ),
                    )
                },
            )
            SheetItem("Ganti nama", onClick = { menuFor = null; renameFor = currentMenu })
            SheetItem("Tambah tag", onClick = { menuFor = null; tagFor = currentMenu })
            SheetItem(
                "Ekspor percakapan",
                hint = "Simpan file JSON lewat penyimpanan perangkat.",
                onClick = {
                    menuFor = null
                    scope.launch {
                        try {
                            exportText = api.exportConversation(currentMenu.id)
                            exportLauncher.launch("openhands-${currentMenu.id.take(8)}.json")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Gagal mengekspor percakapan."
                        }
                    }
                },
            )
            SheetItem("Hapus percakapan", danger = true, onClick = { menuFor = null; deleteFor = currentMenu })
        }
    }

    val renaming = renameFor
    if (renaming != null) {
        var title by remember(renaming.id) { mutableStateOf(renaming.title.orEmpty()) }
        PaperDialog(title = "Ganti nama", onDismiss = { renameFor = null }) {
            PaperTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = "Judul percakapan",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(12.dp))
            DialogActions(
                confirmLabel = "Simpan",
                onDismiss = { renameFor = null },
                onConfirm = {
                    scope.launch {
                        try {
                            api.updateConversation(renaming.id, title = title.trim())
                            renameFor = null
                            load(reset = true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Gagal mengganti nama."
                            renameFor = null
                        }
                    }
                },
            )
        }
    }

    val tagging = tagFor
    if (tagging != null) {
        var tagKey by remember(tagging.id) { mutableStateOf("") }
        var tagValue by remember(tagging.id) { mutableStateOf("") }
        PaperDialog(title = "Tambah tag", onDismiss = { tagFor = null }) {
            PaperTextField(
                value = tagKey,
                onValueChange = { tagKey = it },
                placeholder = "Nama tag (huruf kecil, angka)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = tagValue,
                onValueChange = { tagValue = it },
                placeholder = "Nilai tag (opsional)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(12.dp))
            DialogActions(
                confirmLabel = "Simpan",
                onDismiss = { tagFor = null },
                onConfirm = {
                    val pair = parseTagInput(tagKey)
                    if (pair == null) {
                        error = "Nama tag tidak valid."
                        return@DialogActions
                    }
                    scope.launch {
                        try {
                            api.updateConversation(tagging.id, tags = mapOf(pair.first to tagValue.trim()))
                            tagFor = null
                            load(reset = true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Gagal menambah tag."
                            tagFor = null
                        }
                    }
                },
            )
        }
    }

    val deleting = deleteFor
    if (deleting != null) {
        PaperDialog(title = "Hapus percakapan?", onDismiss = { deleteFor = null }) {
            Text(
                text = "Percakapan \"${deleting.title ?: deleting.id}\" akan dihapus dari akun OpenHands Cloud.",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Hapus",
                danger = true,
                onDismiss = { deleteFor = null },
                onConfirm = {
                    scope.launch {
                        try {
                            api.deleteConversation(deleting.id)
                            deleteFor = null
                            info = "Percakapan dihapus."
                            load(reset = true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Gagal menghapus percakapan."
                            deleteFor = null
                        }
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ConversationCard(
    item: ConversationSummary,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 18.dp, shift = 3.dp)
            .background(Color.White, shape)
            .border(1.5.dp, Ink, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.title?.takeIf { it.isNotBlank() } ?: "Tanpa judul",
                    color = Ink,
                    fontSize = AppType.message.fontSize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                StatusDot(status = item.sandboxStatus, execution = item.executionStatus)
            }
            if (!item.repository.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = item.repository + (item.branch?.let { " \u00B7 $it" } ?: ""),
                    color = Muted,
                    fontSize = AppType.meta.fontSize,
                )
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = statusText(item) + " \u00B7 " + formatTime(item.updatedAt),
                    color = Muted,
                    fontSize = AppType.meta.fontSize,
                    modifier = Modifier.weight(1f),
                )
                if (!item.llmModel.isNullOrBlank()) {
                    TagPill(item.llmModel!!)
                }
            }
            if (item.cost > 0.0 || item.tokens > 0) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Biaya ${formatCost(item.cost)} \u00B7 ${formatTokens(item.tokens)} token" +
                        (item.maxBudget?.let { " \u00B7 batas ${formatCost(it)}" } ?: ""),
                    color = Muted,
                    fontSize = AppType.meta.fontSize,
                )
            }
            if (item.pullRequests.isNotEmpty() || item.tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (pr in item.pullRequests) {
                        TagPill("PR #${pr.number}" + (pr.repository?.let { " \u00B7 $it" } ?: ""))
                    }
                    for ((key, value) in item.tags) {
                        TagPill("#$key" + if (value.isNotBlank()) "=$value" else "")
                    }
                }
            }
        }
    }
}

@Composable
fun StatusDot(status: String, execution: String? = null) {
    val value = if (execution.equals("finished", ignoreCase = true)) "ready" else status.lowercase()
    val color = when {
        value.contains("running") || value.contains("ready") -> OnlineGreen
        value.contains("error") || value.contains("missing") || value.contains("stuck") -> ErrorRed
        else -> Tangerine
    }
    Box(
        modifier = Modifier
            .size(9.dp)
            .background(color, CircleShape)
            .border(1.dp, Ink, CircleShape),
    )
}

fun statusText(item: ConversationSummary): String {
    val sandbox = when (item.sandboxStatus.lowercase()) {
        "running" -> "Sandbox berjalan"
        "paused" -> "Sandbox dijeda"
        "missing" -> "Sandbox tidak ada"
        "error" -> "Sandbox bermasalah"
        "starting" -> "Menyiapkan sandbox"
        else -> "Sandbox ${item.sandboxStatus}"
    }
    val exec = when (item.executionStatus?.lowercase()) {
        null, "" -> null
        "running" -> "tugas berjalan"
        "finished" -> "tugas selesai"
        "error" -> "tugas gagal"
        "waiting_for_sandbox" -> "menunggu sandbox"
        "waiting_for_confirmation" -> "menunggu keputusan"
        "paused" -> "tugas dijeda"
        else -> "tugas ${item.executionStatus}"
    }
    return if (exec == null) sandbox else "$sandbox \u00B7 $exec"
}

/**
 * Time label of a conversation row. Delegates to [ChatTime.list] so the list and the chat bubbles
 * agree, and so the label is rendered in the device zone instead of the raw UTC string the server
 * sends (the old implementation cut the first 16 characters).
 */
fun formatTime(iso: String): String = ChatTime.list(iso)

/** True while the agent has a task that is running or waiting for the sandbox. */
private fun isTaskActive(item: ConversationSummary): Boolean {
    val exec = item.executionStatus?.lowercase()
    return exec == "running" || exec == "waiting_for_sandbox"
}

private fun updatedAtMillis(item: ConversationSummary): Long = try {
    OffsetDateTime.parse(item.updatedAt).toInstant().toEpochMilli()
} catch (_: Exception) {
    Long.MIN_VALUE
}

@Composable
fun DialogActions(
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    danger: Boolean = false,
    confirmTag: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clickable(onClick = onDismiss)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("Batal", color = Muted, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .background(if (danger) Coral else Tangerine, RoundedCornerShape(50))
                .border(1.5.dp, Ink, RoundedCornerShape(50))
                .then(if (confirmTag != null) Modifier.testTagCompat(confirmTag) else Modifier)
                .clickable(onClick = onConfirm)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text(confirmLabel, color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.Bold)
        }
    }
}

package dev.rollinkxx.openhands.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.ApiSettings
import dev.rollinkxx.openhands.data.ConversationSummary
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SettingsStore
import dev.rollinkxx.openhands.data.UserAccount
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.OnlineGreen
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OpenHandsApp() {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    var account by remember { mutableStateOf<UserAccount?>(null) }
    var editingSettings by remember { mutableStateOf(settings == null) }
    var openConversationId by remember { mutableStateOf<String?>(null) }
    var showNewConversation by remember { mutableStateOf(false) }

    val api = remember(settings) {
        settings?.let { OpenHandsApi(it.baseUrl, it.apiKey) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper),
    ) {
        PaperBackground(Modifier.fillMaxSize())
        val conversationId = openConversationId
        when {
            api == null || editingSettings -> SetupScreen(
                initial = settings,
                canCancel = settings != null,
                onCancel = { editingSettings = false },
                onDone = { newSettings, user ->
                    store.save(newSettings.baseUrl, newSettings.apiKey)
                    settings = newSettings
                    account = user
                    editingSettings = false
                },
            )

            conversationId != null -> ChatScreen(
                api = api,
                conversationId = conversationId,
                onBack = { openConversationId = null },
            )

            showNewConversation -> NewConversationScreen(
                api = api,
                onBack = { showNewConversation = false },
                onStarted = { id ->
                    showNewConversation = false
                    openConversationId = id
                },
            )

            else -> ConversationsScreen(
                api = api,
                account = account,
                onAccount = { account = it },
                onOpen = { openConversationId = it },
                onNew = { showNewConversation = true },
                onSettings = { editingSettings = true },
            )
        }
    }
}

@Composable
private fun SetupScreen(
    initial: ApiSettings?,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onDone: (ApiSettings, UserAccount) -> Unit,
) {
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: SettingsStore.DEFAULT_BASE_URL) }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var testing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
        val key = apiKey.trim()
        val base = baseUrl.trim().trimEnd('/')
        if (key.isEmpty()) {
            error = "API key belum diisi."
            return
        }
        if (base.isEmpty()) {
            error = "Alamat server belum diisi."
            return
        }
        testing = true
        error = null
        scope.launch {
            try {
                val api = OpenHandsApi(base, key)
                val user = api.usersMe()
                onDone(ApiSettings(base, key), user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Tidak bisa terhubung ke OpenHands Cloud."
            } finally {
                testing = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canCancel) {
                PaperIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    onClick = onCancel,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }
            OhLogo(size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("OpenHands Cloud", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Masuk dengan API key", color = Muted, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(26.dp))
        Text("Alamat server", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            placeholder = SettingsStore.DEFAULT_BASE_URL,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(Modifier.height(16.dp))
        Text("API key", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            placeholder = "Tempel API key OpenHands",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Buat API key di app.all-hands.dev, menu Settings > API Keys. API key disimpan hanya di perangkat ini.",
            color = Muted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )

        if (error != null) {
            Spacer(Modifier.height(14.dp))
            ErrorCard(error!!)
        }

        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = if (testing) "Menguji koneksi..." else "Simpan & Uji Koneksi",
            onClick = ::submit,
            enabled = !testing,
            modifier = Modifier.fillMaxWidth(),
        )
        if (testing) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Tangerine, strokeWidth = 3.dp)
            }
        }
    }
}

@Composable
private fun ConversationsScreen(
    api: OpenHandsApi,
    account: UserAccount?,
    onAccount: (UserAccount) -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
) {
    var conversations by remember { mutableStateOf<List<ConversationSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        try {
            val list = api.listConversations(50)
            conversations = list
            error = null
            if (account == null) {
                try {
                    onAccount(api.usersMe())
                } catch (_: Exception) {
                    // Account info is optional for the list.
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat percakapan."
        }
    }

    fun reload() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            load()
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(api) {
        load()
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OhLogo(size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("OpenHands", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(if (error == null) OnlineGreen else Coral, CircleShape),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = account?.email ?: "OpenHands Cloud",
                        color = Muted,
                        fontSize = 11.5.sp,
                    )
                }
            }
            PaperIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = "Muat ulang",
                onClick = ::reload,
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

        Spacer(Modifier.height(14.dp))

        if (error != null) {
            ErrorCard(error!!)
            Spacer(Modifier.height(10.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Tangerine, strokeWidth = 3.dp)
                }

                conversations.isEmpty() && error == null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Belum ada percakapan.\nMulai percakapan baru di tombol bawah.",
                        color = Muted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(conversations, key = { it.id }) { item ->
                        ConversationCard(item = item, onClick = { onOpen(item.id) })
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
}

@Composable
private fun ConversationCard(item: ConversationSummary, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 18.dp, shift = 3.dp)
            .background(Color.White, shape)
            .border(1.5.dp, Ink, shape)
            .clickable(onClick = onClick)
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
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                StatusDot(status = statusText(item))
            }
            if (!item.repository.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = item.repository + (item.branch?.let { " \u00B7 $it" } ?: ""),
                    color = Muted,
                    fontSize = 11.5.sp,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = statusText(item) + " \u00B7 " + formatTime(item.updatedAt),
                color = Muted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun StatusDot(status: String) {
    val value = status.lowercase()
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

private fun statusText(item: ConversationSummary): String {
    val exec = item.executionStatus
    return if (exec.isNullOrBlank()) item.sandboxStatus else "${item.sandboxStatus} \u00B7 $exec"
}

private fun formatTime(iso: String): String {
    if (iso.length < 16) return iso
    return iso.substring(0, 16).replace('T', ' ')
}

@Composable
private fun NewConversationScreen(
    api: OpenHandsApi,
    onBack: () -> Unit,
    onStarted: (String) -> Unit,
) {
    var prompt by remember { mutableStateOf("") }
    var repository by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun start() {
        val text = prompt.trim()
        if (text.isEmpty()) {
            error = "Tulis perintah dulu."
            return
        }
        if (starting) return
        starting = true
        error = null
        statusText = "Mengirim permintaan..."
        scope.launch {
            try {
                val task = api.startConversation(
                    prompt = text,
                    repository = repository.trim().ifEmpty { null },
                    branch = branch.trim().ifEmpty { null },
                    title = title.trim().ifEmpty { null },
                )
                var current = task
                var attempts = 0
                while (current.status != "READY" && current.status != "ERROR" && attempts < 90) {
                    statusText = startStatusLabel(current.status)
                    delay(2000)
                    val next = api.getStartTask(task.id)
                    if (next == null) {
                        error = "Status memulai percakapan tidak ditemukan."
                        return@launch
                    }
                    current = next
                    attempts++
                }
                val conversationId = current.appConversationId
                if (current.status == "READY" && !conversationId.isNullOrBlank()) {
                    onStarted(conversationId)
                } else {
                    error = current.detail?.takeIf { it.isNotBlank() }
                        ?: "Percakapan gagal dimulai (status: ${current.status})."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Gagal memulai percakapan."
            } finally {
                starting = false
                statusText = ""
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaperIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Text("Percakapan Baru", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(18.dp))
        Text("Perintah untuk agen", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = prompt,
            onValueChange = { prompt = it },
            placeholder = "Contoh: Perbaiki bug di README.md lalu buat PR.",
            modifier = Modifier.fillMaxWidth(),
            maxLines = 8,
        )

        Spacer(Modifier.height(14.dp))
        Text("Repository (opsional)", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = repository,
            onValueChange = { repository = it },
            placeholder = "owner/repo",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(Modifier.height(14.dp))
        Text("Branch (opsional)", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = branch,
            onValueChange = { branch = it },
            placeholder = "main",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(Modifier.height(14.dp))
        Text("Judul (opsional)", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = "Judul percakapan",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        if (starting && statusText.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    color = Tangerine,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(statusText, color = Muted, fontSize = 12.5.sp)
            }
        }

        if (error != null) {
            Spacer(Modifier.height(14.dp))
            ErrorCard(error!!)
        }

        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = if (starting) "Memulai..." else "Mulai",
            onClick = ::start,
            enabled = !starting,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Percakapan baru membuat sandbox di OpenHands Cloud dan bisa memakai kuota akun.",
            color = Muted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )
    }
}

private fun startStatusLabel(status: String): String = when (status) {
    "WORKING" -> "Memproses..."
    "WAITING_FOR_SANDBOX" -> "Menunggu sandbox..."
    "PREPARING_REPOSITORY" -> "Menyiapkan repository..."
    "RUNNING_SETUP_SCRIPT" -> "Menjalankan setup script..."
    "SETTING_UP_GIT_HOOKS" -> "Menyiapkan git hook..."
    "SETTING_UP_SKILLS" -> "Menyiapkan skills..."
    "STARTING_CONVERSATION" -> "Memulai percakapan..."
    else -> status
}

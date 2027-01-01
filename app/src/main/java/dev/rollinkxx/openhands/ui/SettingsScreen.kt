package dev.rollinkxx.openhands.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import dev.rollinkxx.openhands.CrashLog
import dev.rollinkxx.openhands.data.AccountInfo
import dev.rollinkxx.openhands.data.ApiKeyInfo
import dev.rollinkxx.openhands.data.ApiKeyItem
import dev.rollinkxx.openhands.data.ApiSettings
import dev.rollinkxx.openhands.data.AuditEvent
import dev.rollinkxx.openhands.data.BudgetInfo
import dev.rollinkxx.openhands.data.CreatedApiKey
import dev.rollinkxx.openhands.data.DailyQuota
import dev.rollinkxx.openhands.data.GitInfo
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.OrgInfo
import dev.rollinkxx.openhands.data.OrgUsage
import dev.rollinkxx.openhands.data.ProfileInfo
import dev.rollinkxx.openhands.data.ReleaseInfo
import dev.rollinkxx.openhands.data.SandboxItem
import dev.rollinkxx.openhands.data.SecretInfo
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.ErrorRed
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    api: OpenHandsApi,
    settings: ApiSettings,
    accounts: List<AccountInfo> = emptyList(),
    activeAccountId: String? = null,
    onSwitchAccount: (String) -> Unit = {},
    onAddAccount: () -> Unit = {},
    secureScreen: Boolean,
    onSecureChange: (Boolean) -> Unit,
    biometricLock: Boolean,
    onBiometricChange: (Boolean) -> Unit,
    onEditConnection: () -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
) {
    var credits by remember { mutableStateOf<String?>(null) }
    var quota by remember { mutableStateOf<DailyQuota?>(null) }
    var keyInfo by remember { mutableStateOf<ApiKeyInfo?>(null) }
    var gitInfo by remember { mutableStateOf<GitInfo?>(null) }
    var secrets by remember { mutableStateOf<List<SecretInfo>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var addingSecret by remember { mutableStateOf(false) }
    var editingSecret by remember { mutableStateOf<SecretInfo?>(null) }
    var deletingSecret by remember { mutableStateOf<SecretInfo?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    var orgs by remember { mutableStateOf<List<OrgInfo>>(emptyList()) }
    var currentOrgId by remember { mutableStateOf<String?>(null) }
    var usage by remember { mutableStateOf<OrgUsage?>(null) }
    var budget by remember { mutableStateOf<BudgetInfo?>(null) }
    var auditEvents by remember { mutableStateOf<List<AuditEvent>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<ProfileInfo>>(emptyList()) }
    var apiKeys by remember { mutableStateOf<List<ApiKeyItem>>(emptyList()) }
    var createdKey by remember { mutableStateOf<CreatedApiKey?>(null) }
    var addingApiKey by remember { mutableStateOf(false) }
    var deletingApiKey by remember { mutableStateOf<ApiKeyItem?>(null) }
    var addingProfile by remember { mutableStateOf(false) }
    var deletingProfile by remember { mutableStateOf<String?>(null) }
    var sandboxes by remember { mutableStateOf<List<SandboxItem>>(emptyList()) }
    var releaseInfo by remember { mutableStateOf<ReleaseInfo?>(null) }
    var crashText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    suspend fun loadOrgData(orgId: String?) {
        if (orgId == null) {
            usage = null
            budget = null
            auditEvents = emptyList()
            return
        }
        try {
            usage = api.getMyUsage(orgId)
        } catch (_: Exception) {
            usage = null
        }
        try {
            budget = api.getMyBudget(orgId)
        } catch (_: Exception) {
            budget = null
        }
        try {
            auditEvents = api.listAuditEvents(orgId, limit = 5)
        } catch (_: Exception) {
            auditEvents = emptyList()
        }
    }

    suspend fun load() {
        crashText = CrashLog.read(context)
        try {
            credits = api.getCredits()
        } catch (_: Exception) {
            // Optional data.
        }
        try {
            quota = api.getQuotaStatus()
        } catch (_: Exception) {
            // Optional data.
        }
        try {
            keyInfo = api.getCurrentKey()
        } catch (_: Exception) {
            // Optional data.
        }
        try {
            gitInfo = api.getGitInfo()
        } catch (_: Exception) {
            // Optional data.
        }
        try {
            secrets = api.searchSecrets()
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Gagal memuat secret: ${e.message ?: "kesalahan tidak dikenal"}"
        }
        try {
            val (list, active) = api.listOrganizations()
            orgs = list
            currentOrgId = active ?: list.firstOrNull()?.id
            if (currentOrgId == null && list.size == 1) currentOrgId = list.first().id
        } catch (_: Exception) {
            // Organizations are optional.
        }
        loadOrgData(currentOrgId)
        try {
            profiles = api.listProfiles()
        } catch (_: Exception) {
            // Optional.
        }
        try {
            apiKeys = api.listApiKeys()
        } catch (_: Exception) {
            // Optional.
        }
        try {
            sandboxes = api.listSandboxes()
        } catch (_: Exception) {
            // Optional.
        }
        try {
            releaseInfo = api.getReleaseInfo()
        } catch (_: Exception) {
            // Optional.
        }
    }

    LaunchedEffect(api) { load() }

    fun shareText(subject: String, text: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, subject))
        } catch (_: Exception) {
            error = "Tidak ada aplikasi untuk membagikan teks."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPaddingCompat()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaperIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Text("Pengaturan", color = Ink, fontSize = AppType.heading2.fontSize, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(16.dp))

        SettingsCard(title = "AKUN") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(Tangerine, CircleShape)
                        .border(1.5.dp, Ink, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = (gitInfo?.login ?: gitInfo?.name ?: "?").take(1).uppercase(),
                        color = Ink,
                        fontSize = AppType.chip.fontSize,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = gitInfo?.login?.let { "@$it" } ?: gitInfo?.name ?: "-",
                        color = Ink,
                        fontSize = AppType.message.fontSize,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = gitInfo?.email ?: "GitHub belum terhubung",
                        color = Muted,
                        fontSize = AppType.tiny.fontSize,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Kredit", color = Muted, fontSize = AppType.meta.fontSize, modifier = Modifier.weight(1f))
                Text(
                    text = credits?.let { "$it USD" } ?: "memuat...",
                    color = Ink,
                    fontSize = AppType.chip.fontSize,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(6.dp))
            SettingsRow("Kuota harian", quotaBadge(quota))
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "AKUN TERSIMPAN (${accounts.size})") {
            if (accounts.isEmpty()) {
                Text("Belum ada akun tersimpan.", color = Muted, fontSize = AppType.meta.fontSize)
            }
            for (acc in accounts) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = acc.label,
                            color = Ink,
                            fontSize = AppType.chip.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = acc.baseUrl,
                            color = Muted,
                            fontSize = AppType.tiny.fontSize,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val isActive = acc.id == activeAccountId
                    SelectChip(
                        label = if (isActive) "Aktif" else "Ganti",
                        selected = isActive,
                        onClick = { if (!isActive) onSwitchAccount(acc.id) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Tambah akun / server",
                onClick = onAddAccount,
                background = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "API KEY") {
            SettingsRow("Nama key", keyInfo?.name ?: "-")
            SettingsRow("Tipe", keyInfo?.authType ?: "-")
            SettingsRow("Server", settings.baseUrl)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Nilai API key dienkripsi dengan Android Keystore, disimpan di perangkat ini saja, dan tidak ikut Auto Backup. Nilainya tidak pernah ditampilkan lagi.",
                color = Muted,
                fontSize = AppType.tiny.fontSize,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Ganti API key / server",
                onClick = onEditConnection,
                background = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            SectionLabel("API KEY AKUN (${apiKeys.size})")
            Spacer(Modifier.height(4.dp))
            for (key in apiKeys) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(key.name ?: "Key #${key.id}", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.SemiBold)
                        Text("dibuat ${key.createdAt.take(10)}", color = Muted, fontSize = AppType.tiny.fontSize)
                    }
                    SelectChip(label = "Cabut", selected = false, onClick = { deletingApiKey = key })
                }
            }
            if (createdKey != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Key baru \"${createdKey!!.name ?: createdKey!!.id}\" hanya tampil sekali. Salin sekarang.",
                    color = ErrorRed,
                    fontSize = AppType.tiny.fontSize,
                    lineHeight = 15.sp,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = createdKey!!.key.take(12) + "…",
                        color = Ink,
                        fontSize = AppType.tiny.fontSize,
                        modifier = Modifier.weight(1f),
                    )
                    CopyChip(createdKey!!.key, label = "Salin key")
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Buat API key baru",
                onClick = { addingApiKey = true },
                background = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "KEAMANAN") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kunci layar (FLAG_SECURE)", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Screenshot dan pratinjau aplikasi diblokir di layar chat, pengaturan, dan percakapan baru.",
                        color = Muted,
                        fontSize = AppType.tiny.fontSize,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SelectChip(
                    label = if (secureScreen) "Aktif" else "Mati",
                    selected = secureScreen,
                    onClick = { onSecureChange(!secureScreen) },
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kunci biometrik saat membuka", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Lindungi kunci API dan riwayat dengan sidik jari / wajah / PIN perangkat.",
                        color = Muted,
                        fontSize = AppType.tiny.fontSize,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SelectChip(
                    label = if (biometricLock) "Aktif" else "Mati",
                    selected = biometricLock,
                    onClick = { onBiometricChange(!biometricLock) },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Alamat server wajib https://.",
                color = Muted,
                fontSize = AppType.tiny.fontSize,
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "LAPORAN CRASH") {
            if (crashText.isNullOrBlank()) {
                Text("Belum ada laporan crash di perangkat ini.", color = Muted, fontSize = AppType.meta.fontSize)
            } else {
                Text(
                    text = "Laporan crash tersimpan di Downloads/openhands-crash.txt.",
                    color = Muted,
                    fontSize = AppType.tiny.fontSize,
                    lineHeight = 15.sp,
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = "Bagikan laporan crash",
                    onClick = { shareText("Laporan crash OpenHands Android", crashText.orEmpty()) },
                    background = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "ORGANISASI, BIAYA, DAN AUDIT") {
            if (orgs.isEmpty()) {
                Text("Tidak ada data organisasi untuk akun ini.", color = Muted, fontSize = AppType.meta.fontSize)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (org in orgs.take(4)) {
                        SelectChip(
                            label = org.name,
                            selected = currentOrgId == org.id,
                            onClick = {
                                scope.launch {
                                    try {
                                        api.switchOrganization(org.id)
                                        currentOrgId = org.id
                                        info = "Organisasi aktif: ${org.name}."
                                        loadOrgData(org.id)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        error = "Gagal mengganti organisasi: ${e.message ?: "kesalahan tidak dikenal"}"
                                    }
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val u = usage
                if (u != null) {
                    SettingsRow("Total biaya periode ini", formatCost(u.totalSpend))
                    SettingsRow("Periode sebelumnya", formatCost(u.previousSpend))
                    if (u.dailySpend.isNotEmpty()) {
                        SettingsRow(
                            "Harian",
                            u.dailySpend.takeLast(5).joinToString(" · ") { "${it.first.takeLast(5)} ${formatCost(it.second)}" },
                        )
                    }
                } else {
                    Text("Data pemakaian belum tersedia.", color = Muted, fontSize = AppType.tiny.fontSize)
                }
                val b = budget
                if (b != null) {
                    Spacer(Modifier.height(4.dp))
                    if (b.monthlyLimit != null) {
                        SettingsRow(
                            "Anggaran bulanan",
                            "${formatCost(b.currentSpend ?: 0.0)} / ${formatCost(b.monthlyLimit)}",
                        )
                    } else {
                        SettingsRow("Anggaran bulanan", if (b.enabled) "aktif" else "tidak diatur")
                    }
                }
                if (auditEvents.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    SectionLabel("AUDIT TERBARU")
                    for (event in auditEvents) {
                        Text(
                            text = "${event.occurredAt.take(16).replace('T', ' ')} · ${event.action}" +
                                (event.actor?.let { " · $it" } ?: "") +
                                (event.outcome?.let { " · $it" } ?: ""),
                            color = Muted,
                            fontSize = AppType.tiny.fontSize,
                            lineHeight = 14.sp,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = "Bagikan CSV percakapan organisasi",
                    onClick = {
                        val orgId = currentOrgId ?: return@PrimaryButton
                        scope.launch {
                            try {
                                val csv = api.exportOrgConversationsCsv(orgId)
                                shareText("Percakapan organisasi", csv)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = "Gagal mengekspor CSV: ${e.message ?: "kesalahan tidak dikenal"}"
                            }
                        }
                    },
                    background = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "PROFIL LLM") {
            if (profiles.isEmpty()) {
                Text("Belum ada profil di akun ini.", color = Muted, fontSize = AppType.meta.fontSize)
            }
            for (profile in profiles) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.SemiBold)
                        if (!profile.model.isNullOrBlank()) Text(profile.model!!, color = Muted, fontSize = AppType.tiny.fontSize)
                    }
                    SelectChip(label = "Hapus", selected = false, onClick = { deletingProfile = profile.name })
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Tambah profil",
                onClick = { addingProfile = true },
                background = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "SECRET (HANYA NAMA)") {
            if (error != null) {
                ErrorCard(error!!)
                Spacer(Modifier.height(8.dp))
            }
            if (secrets.isEmpty()) {
                Text("Belum ada secret.", color = Muted, fontSize = AppType.meta.fontSize)
            }
            for (secret in secrets) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(secret.name, color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
                        if (!secret.description.isNullOrBlank()) {
                            Text(secret.description, color = Muted, fontSize = AppType.tiny.fontSize)
                        }
                    }
                    SelectChip(label = "Ubah", selected = false, onClick = { editingSecret = secret })
                    Spacer(Modifier.width(4.dp))
                    SelectChip(label = "Hapus", selected = false, onClick = { deletingSecret = secret })
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Tambah secret",
                onClick = { addingSecret = true },
                background = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "SANDBOX (${sandboxes.size})") {
            if (sandboxes.isEmpty()) {
                Text("Belum ada sandbox.", color = Muted, fontSize = AppType.meta.fontSize)
            }
            for (box in sandboxes) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(box.id.take(12) + "…", color = Ink, fontSize = AppType.meta.fontSize, fontWeight = FontWeight.SemiBold)
                        Text("${box.status} · ${box.createdAt.take(16).replace('T', ' ')}", color = Muted, fontSize = AppType.tiny.fontSize)
                    }
                    SelectChip(label = "Hapus", selected = false, onClick = {
                        scope.launch {
                            try {
                                api.deleteSandbox(box.id)
                                info = "Sandbox dihapus."
                                load()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = "Gagal menghapus sandbox: ${e.message ?: "kesalahan tidak dikenal"}"
                            }
                        }
                    })
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "SERVER") {
            SettingsRow("Alamat", settings.baseUrl)
            SettingsRow("Versi aplikasi server", releaseInfo?.appVersion ?: "-")
            SettingsRow("Versi SDK", releaseInfo?.sdkVersion ?: "-")
        }

        if (info != null) {
            Spacer(Modifier.height(10.dp))
            Text(info!!, color = Muted, fontSize = AppType.tiny.fontSize)
        }

        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = "Keluar",
            onClick = { confirmLogout = true },
            background = Coral,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Keluar menghapus API key dan alamat server dari perangkat ini.",
            color = Muted,
            fontSize = AppType.tiny.fontSize,
            lineHeight = 15.sp,
        )
        Spacer(Modifier.height(12.dp))
    }

    if (addingSecret) {
        var name by remember { mutableStateOf("") }
        var value by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }
        PaperDialog(title = "Tambah secret", onDismiss = { if (!saving) addingSecret = false }) {
            PaperTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Nama secret",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = "Nilai secret",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
            )
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = "Deskripsi (opsional)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Nilai secret dikirim ke server dan tidak ditampilkan lagi setelah disimpan.",
                color = Muted,
                fontSize = AppType.tiny.fontSize,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(10.dp))
            DialogActions(
                confirmLabel = if (saving) "Menyimpan..." else "Simpan",
                onDismiss = { if (!saving) addingSecret = false },
                onConfirm = {
                    if (saving) return@DialogActions
                    val secretName = name.trim()
                    if (secretName.isEmpty() || value.isEmpty()) {
                        error = "Nama dan nilai secret wajib diisi."
                        return@DialogActions
                    }
                    saving = true
                    scope.launch {
                        try {
                            api.createSecret(secretName, value, description.trim().ifEmpty { null })
                            value = ""
                            addingSecret = false
                            info = "Secret \"$secretName\" disimpan."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal menyimpan secret: ${e.message ?: "kesalahan tidak dikenal"}"
                            addingSecret = false
                        } finally {
                            saving = false
                        }
                    }
                },
            )
        }
    }

    val editing = editingSecret
    if (editing != null) {
        var name by remember(editing.id) { mutableStateOf(editing.name) }
        var description by remember(editing.id) { mutableStateOf(editing.description.orEmpty()) }
        var saving by remember { mutableStateOf(false) }
        PaperDialog(title = "Ubah secret", onDismiss = { if (!saving) editingSecret = null }) {
            PaperTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Nama secret",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = "Deskripsi (opsional)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(10.dp))
            DialogActions(
                confirmLabel = if (saving) "Menyimpan..." else "Simpan",
                onDismiss = { if (!saving) editingSecret = null },
                onConfirm = {
                    if (saving) return@DialogActions
                    if (name.trim().isEmpty()) {
                        error = "Nama secret wajib diisi."
                        return@DialogActions
                    }
                    saving = true
                    scope.launch {
                        try {
                            api.updateSecret(editing.id, name.trim(), description.trim().ifEmpty { null })
                            editingSecret = null
                            info = "Secret \"${name.trim()}\" diperbarui."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal mengubah secret: ${e.message ?: "kesalahan tidak dikenal"}"
                            editingSecret = null
                        } finally {
                            saving = false
                        }
                    }
                },
            )
        }
    }

    val removing = deletingSecret
    if (removing != null) {
        PaperDialog(title = "Hapus secret?", onDismiss = { deletingSecret = null }) {
            Text(
                text = "Secret \"${removing.name}\" akan dihapus dari akun OpenHands Cloud.",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Hapus",
                danger = true,
                onDismiss = { deletingSecret = null },
                onConfirm = {
                    scope.launch {
                        try {
                            api.deleteSecret(removing.id)
                            deletingSecret = null
                            info = "Secret \"${removing.name}\" dihapus."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal menghapus secret: ${e.message ?: "kesalahan tidak dikenal"}"
                            deletingSecret = null
                        }
                    }
                },
            )
        }
    }

    if (addingApiKey) {
        var name by remember { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }
        PaperDialog(title = "Buat API key baru", onDismiss = { if (!saving) addingApiKey = false }) {
            PaperTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Nama key (contoh: HP)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Nilai key hanya ditampilkan sekali setelah dibuat. Simpan di tempat aman.",
                color = Muted,
                fontSize = AppType.tiny.fontSize,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(10.dp))
            DialogActions(
                confirmLabel = if (saving) "Membuat..." else "Buat",
                onDismiss = { if (!saving) addingApiKey = false },
                onConfirm = {
                    if (saving) return@DialogActions
                    saving = true
                    scope.launch {
                        try {
                            createdKey = api.createApiKey(name)
                            addingApiKey = false
                            info = "API key baru dibuat."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal membuat API key: ${e.message ?: "kesalahan tidak dikenal"}"
                            addingApiKey = false
                        } finally {
                            saving = false
                        }
                    }
                },
            )
        }
    }

    val keyToDelete = deletingApiKey
    if (keyToDelete != null) {
        PaperDialog(title = "Cabut API key?", onDismiss = { deletingApiKey = null }) {
            Text(
                text = "Key \"${keyToDelete.name ?: "#${keyToDelete.id}"}\" tidak bisa dipakai lagi setelah dicabut.",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Cabut",
                danger = true,
                onDismiss = { deletingApiKey = null },
                onConfirm = {
                    scope.launch {
                        try {
                            api.deleteApiKey(keyToDelete.id)
                            deletingApiKey = null
                            info = "API key dicabut."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal mencabut API key: ${e.message ?: "kesalahan tidak dikenal"}"
                            deletingApiKey = null
                        }
                    }
                },
            )
        }
    }

    if (addingProfile) {
        var name by remember { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }
        PaperDialog(title = "Tambah profil LLM", onDismiss = { if (!saving) addingProfile = false }) {
            PaperTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Nama profil",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Profil baru memakai pengaturan default. Ubah detailnya lewat web bila perlu.",
                color = Muted,
                fontSize = AppType.tiny.fontSize,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(10.dp))
            DialogActions(
                confirmLabel = if (saving) "Menyimpan..." else "Simpan",
                onDismiss = { if (!saving) addingProfile = false },
                onConfirm = {
                    if (saving) return@DialogActions
                    val profileName = name.trim()
                    if (profileName.isEmpty()) {
                        error = "Nama profil wajib diisi."
                        return@DialogActions
                    }
                    saving = true
                    scope.launch {
                        try {
                            api.saveProfile(profileName)
                            addingProfile = false
                            info = "Profil \"$profileName\" disimpan."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal menyimpan profil: ${e.message ?: "kesalahan tidak dikenal"}"
                            addingProfile = false
                        } finally {
                            saving = false
                        }
                    }
                },
            )
        }
    }

    val profileToDelete = deletingProfile
    if (profileToDelete != null) {
        PaperDialog(title = "Hapus profil?", onDismiss = { deletingProfile = null }) {
            Text(
                text = "Profil \"$profileToDelete\" akan dihapus dari akun.",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Hapus",
                danger = true,
                onDismiss = { deletingProfile = null },
                onConfirm = {
                    scope.launch {
                        try {
                            api.deleteProfile(profileToDelete)
                            deletingProfile = null
                            info = "Profil \"$profileToDelete\" dihapus."
                            load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = "Gagal menghapus profil: ${e.message ?: "kesalahan tidak dikenal"}"
                            deletingProfile = null
                        }
                    }
                },
            )
        }
    }

    if (confirmLogout) {
        PaperDialog(title = "Keluar dari akun?", onDismiss = { confirmLogout = false }) {
            Text(
                text = "Akun aktif, API key, dan alamat servernya akan dihapus dari perangkat ini. Bila masih ada akun lain, akun itu langsung dipakai.",
                color = Muted,
                fontSize = AppType.meta.fontSize,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            DialogActions(
                confirmLabel = "Keluar",
                danger = true,
                confirmTag = "confirm_logout",
                onDismiss = { confirmLogout = false },
                onConfirm = {
                    confirmLogout = false
                    onLogout()
                },
            )
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .hardShadow(radius = 18.dp, shift = 3.dp)
            .background(Color.White, shape)
            .border(1.5.dp, Ink, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(text = title, color = Muted, fontSize = AppType.tiny.fontSize, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun SettingsRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = Muted, fontSize = AppType.meta.fontSize)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = Ink,
            fontSize = AppType.meta.fontSize,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
    }
}

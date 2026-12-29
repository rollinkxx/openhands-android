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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.PluginSpec
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun NewConversationScreen(
    api: OpenHandsApi,
    onBack: () -> Unit,
    onStarted: (String) -> Unit,
) {
    var initial by remember { mutableStateOf("") }
    var repository by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var model by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<String?>(null) }
    var selectedPlugins by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sandboxId by remember { mutableStateOf("") }

    var profiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var orgs by remember { mutableStateOf<List<String>>(emptyList()) }
    var plugins by remember { mutableStateOf<List<PluginSpec>>(emptyList()) }
    var existingSandbox by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var dependencyNote by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            profiles = api.getProfiles().profiles
        } catch (_: Exception) {}
        try {
            models = api.getProfiles().models
        } catch (_: Exception) {}
        try {
            orgs = api.getGitOrganizations()
        } catch (_: Exception) {}
        try {
            plugins = api.searchSkills(limit = 50)
        } catch (_: Exception) {}
        try {
            existingSandbox = api.getUserInfo()?.hasExistingSandbox == true
        } catch (_: Exception) {}
        try {
            val defaults = api.getUserDefaults()
            if (model == null) model = defaults.model?.takeIf { it.isNotBlank() }
            if (profile == null) profile = defaults.profile?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {}
    }

    fun start() {
        if (starting) return
        val message = initial.trim()
        if (message.isEmpty() && selectedPlugins.isEmpty()) {
            error = "Tulis pesan awal atau pilih minimal satu skill."
            return
        }
        starting = true
        error = null
        dependencyNote = null
        scope.launch {
            try {
                val response = api.createConversation(
                    initialMessage = message,
                    repository = repository.trim().ifBlank { null },
                    branch = branch.trim().ifBlank { null },
                    selectedRepository = repository.trim().ifBlank { null },
                    selectedBranch = branch.trim().ifBlank { null },
                    llmModel = model,
                    agentProfile = profile,
                    plugins = selectedPlugins.toList(),
                    sandboxId = sandboxId.trim().ifBlank { null },
                )
                val id = response.optStringOrNullUi("conversation_id")
                    ?: response.optStringOrNullUi("id")
                if (id.isNullOrBlank()) {
                    error = "Server tidak mengembalikan ID percakapan."
                } else {
                    val missing = response.objects("missing_dependencies")
                    if (missing.isNotEmpty()) {
                        val names = missing.mapNotNull { it.optStringOrNullUi("name") ?: it.optStringOrNullUi("repository") }
                        if (names.isNotEmpty()) {
                            dependencyNote = "Dependensi belum terpasang: ${names.joinToString(", ")}."
                        }
                    }
                    onStarted(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Gagal memulai percakapan."
            } finally {
                starting = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPaddingCompat()
            .navigationBarsPaddingCompat()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaperIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Percakapan Baru", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Tugas untuk agen OpenHands", color = Muted, fontSize = 11.5.sp)
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("PESAN AWAL")
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = initial,
            onValueChange = { initial = it },
            placeholder = "Contoh: Perbaiki bug login di repository ini",
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))
        SectionLabel("REPOSITORY")
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = repository,
            onValueChange = { repository = it },
            placeholder = "pemilik/nama-repo (opsional)",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        if (orgs.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (org in orgs.take(4)) {
                    SelectChip(
                        label = org,
                        selected = repository.startsWith(org + "/"),
                        onClick = { if (repository.isBlank()) repository = "$org/" },
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        PaperTextField(
            value = branch,
            onValueChange = { branch = it },
            placeholder = "Branch (opsional, default: main)",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Ink, RoundedCornerShape(16.dp))
                .background(Color.White, RoundedCornerShape(16.dp))
                .clickable { advanced = !advanced }
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Text(
                text = if (advanced) "Sembunyikan opsi lanjutan" else "Opsi lanjutan (model, skill, sandbox)",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (advanced) {
            Spacer(Modifier.height(14.dp))
            SectionLabel("PROFIL AGEN")
            Spacer(Modifier.height(8.dp))
            if (profiles.isEmpty()) {
                Text("Tidak ada profil dari server.", color = Muted, fontSize = 12.sp)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SelectChip(label = "Default", selected = profile == null, onClick = { profile = null })
                    for (p in profiles.take(4)) {
                        SelectChip(label = p, selected = profile == p, onClick = { profile = p })
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("MODEL")
            Spacer(Modifier.height(8.dp))
            if (models.isEmpty()) {
                Text("Tidak ada daftar model dari server.", color = Muted, fontSize = 12.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in models.take(6)) {
                        SelectChip(
                            label = m,
                            selected = model == m,
                            onClick = { model = if (model == m) null else m },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("SKILL")
            Spacer(Modifier.height(8.dp))
            if (plugins.isEmpty()) {
                Text("Tidak ada skill yang bisa dipilih.", color = Muted, fontSize = 12.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in plugins) {
                        val checked = p.name in selectedPlugins
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, if (checked) Ink else Muted.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .background(if (checked) AmberSoft else Color.White, RoundedCornerShape(14.dp))
                                .clickable {
                                    selectedPlugins = if (checked) selectedPlugins - p.name else selectedPlugins + p.name
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(if (checked) Tangerine else Color.White, CircleShape)
                                    .border(1.5.dp, Ink, CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, color = Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                if (p.description.isNotBlank()) {
                                    Text(
                                        text = p.description,
                                        color = Muted,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("SANDBOX")
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = sandboxId,
                onValueChange = { sandboxId = it },
                placeholder = "ID sandbox lama (opsional)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            if (existingSandbox) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Akun ini punya sandbox tersimpan. Isi ID-nya untuk melanjutkan sandbox tersebut, atau kosongkan untuk sandbox baru.",
                    color = Muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }

        if (error != null) {
            Spacer(Modifier.height(14.dp))
            ErrorCard(error!!)
        }
        if (dependencyNote != null) {
            Spacer(Modifier.height(14.dp))
            Text(dependencyNote!!, color = Muted, fontSize = 11.5.sp, lineHeight = 16.sp)
        }

        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = if (starting) "Memulai..." else "Mulai Percakapan",
            onClick = ::start,
            enabled = !starting,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Percakapan dibuat di akun OpenHands Cloud.",
            color = Muted,
            fontSize = 11.sp,
        )
    }
}

package dev.rollinkxx.openhands.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.AgentProfile
import dev.rollinkxx.openhands.data.LaunchOptions
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SkillInfo
import dev.rollinkxx.openhands.data.StartOptions
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NewConversationScreen(
    api: OpenHandsApi,
    onBack: () -> Unit,
    onStarted: (String) -> Unit,
) {
    var prompt by remember { mutableStateOf("") }
    var repository by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var tagInput by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showAdvanced by remember { mutableStateOf(false) }
    var orgs by remember { mutableStateOf<List<String>>(emptyList()) }
    var launchOptions by remember { mutableStateOf(LaunchOptions(emptyList(), emptyList())) }
    var agentProfiles by remember { mutableStateOf<List<AgentProfile>>(emptyList()) }
    var skills by remember { mutableStateOf<List<SkillInfo>>(emptyList()) }
    var secretNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var agentProfileId by remember { mutableStateOf<String?>(null) }
    var llmProfileId by remember { mutableStateOf<String?>(null) }
    var disabledSkills by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSecrets by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(api) {
        try {
            orgs = api.getGitOrganizations()
        } catch (_: Exception) {
            // Optional suggestions.
        }
        try {
            launchOptions = api.getLaunchOptions()
        } catch (_: Exception) {
            // Optional options.
        }
        try {
            agentProfiles = api.listAgentProfiles()
        } catch (_: Exception) {
            // Optional options.
        }
        try {
            skills = api.searchSkills()
        } catch (_: Exception) {
            // Optional options.
        }
        try {
            secretNames = (launchOptions.secretNames + api.searchSecrets().map { it.name }).distinct()
        } catch (_: Exception) {
            secretNames = launchOptions.secretNames
        }
    }

    fun start() {
        val text = prompt.trim()
        if (text.isEmpty()) {
            error = "Tulis perintah dulu."
            return
        }
        val budgetValue = if (budget.isBlank()) null else budget.trim().toDoubleOrNull()
        if (budget.isNotBlank() && (budgetValue == null || budgetValue <= 0.0)) {
            error = "Budget harus berupa angka lebih dari 0."
            return
        }
        var tags: Map<String, String> = emptyMap()
        if (tagInput.isNotBlank()) {
            val pair = parseTagInput(tagInput)
            if (pair == null) {
                error = "Tag harus berformat kunci=nilai. Kunci memakai huruf kecil dan angka."
                return
            }
            tags = mapOf(pair.first to (pair.second ?: ""))
        }
        if (starting) return
        starting = true
        error = null
        statusText = "Mengirim permintaan..."
        scope.launch {
            try {
                val options = StartOptions(
                    llmProfile = llmProfileId,
                    agentProfileId = agentProfileId,
                    maxBudget = budgetValue,
                    tags = tags,
                    disabledSkills = disabledSkills.toList(),
                    secretNames = selectedSecrets.toList(),
                )
                val task = api.startConversation(
                    prompt = text,
                    repository = repository.trim().ifEmpty { null },
                    branch = branch.trim().ifEmpty { null },
                    title = title.trim().ifEmpty { null },
                    options = options,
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
                    if (selectedSecrets.isNotEmpty()) {
                        try {
                            api.addConversationSecrets(conversationId, selectedSecrets.toList())
                        } catch (_: Exception) {
                            // The conversation is already running; secrets can be added later.
                        }
                    }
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
            .statusBarsPadding()
            .navigationBarsPadding()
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
            Text("Percakapan Baru", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))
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
        if (orgs.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (org in orgs.take(10)) {
                    SelectChip(
                        label = "@$org",
                        selected = repository.startsWith("$org/"),
                        onClick = {
                            repository = if (repository.contains('/')) repository else "$org/"
                        },
                    )
                }
            }
        }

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

        Spacer(Modifier.height(12.dp))
        SelectChip(
            label = if (showAdvanced) "Sembunyikan opsi lanjutan" else "Opsi lanjutan",
            selected = showAdvanced,
            onClick = { showAdvanced = !showAdvanced },
        )

        if (showAdvanced) {
            Spacer(Modifier.height(12.dp))
            if (launchOptions.llmProfiles.isNotEmpty()) {
                SectionLabel("PROFIL LLM")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SelectChip(
                        label = "Default",
                        selected = llmProfileId == null,
                        onClick = { llmProfileId = null },
                    )
                    for (profile in launchOptions.llmProfiles) {
                        SelectChip(
                            label = profile.name,
                            selected = llmProfileId == profile.id,
                            onClick = { llmProfileId = if (llmProfileId == profile.id) null else profile.id },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (agentProfiles.isNotEmpty()) {
                SectionLabel("PROFIL AGEN")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SelectChip(
                        label = "Default",
                        selected = agentProfileId == null,
                        onClick = { agentProfileId = null },
                    )
                    for (profile in agentProfiles) {
                        val value = profile.id ?: profile.name
                        SelectChip(
                            label = profile.name,
                            selected = agentProfileId == value,
                            onClick = { agentProfileId = if (agentProfileId == value) null else value },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            SectionLabel("BUDGET MAKSIMUM (USD)")
            Spacer(Modifier.height(6.dp))
            PaperTextField(
                value = budget,
                onValueChange = { budget = it },
                placeholder = "Contoh: 2.50 (kosong = default akun)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Spacer(Modifier.height(12.dp))
            SectionLabel("TAG")
            Spacer(Modifier.height(6.dp))
            PaperTextField(
                value = tagInput,
                onValueChange = { tagInput = it },
                placeholder = "kunci=nilai (contoh: prioritas=tinggi)",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            if (skills.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SectionLabel("SKILL DINONAKTIFKAN")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (skill in skills.take(30)) {
                        SelectChip(
                            label = skill.name,
                            selected = skill.name in disabledSkills,
                            onClick = {
                                disabledSkills = if (skill.name in disabledSkills) {
                                    disabledSkills - skill.name
                                } else {
                                    disabledSkills + skill.name
                                }
                            },
                        )
                    }
                }
            }

            if (secretNames.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SectionLabel("SECRET (HANYA NAMA)")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (name in secretNames.take(30)) {
                        SelectChip(
                            label = name,
                            selected = name in selectedSecrets,
                            onClick = {
                                selectedSecrets = if (name in selectedSecrets) {
                                    selectedSecrets - name
                                } else {
                                    selectedSecrets + name
                                }
                            },
                        )
                    }
                }
            }
        }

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

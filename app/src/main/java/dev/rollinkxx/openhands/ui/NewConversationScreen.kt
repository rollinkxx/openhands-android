package dev.rollinkxx.openhands.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.AgentProfile
import dev.rollinkxx.openhands.data.BranchItem
import dev.rollinkxx.openhands.data.LaunchOptions
import dev.rollinkxx.openhands.data.ModelInfo
import dev.rollinkxx.openhands.data.NewConversationDefaults
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.RepositoryItem
import dev.rollinkxx.openhands.data.SandboxSpec
import dev.rollinkxx.openhands.data.SettingsStore
import dev.rollinkxx.openhands.data.SkillInfo
import dev.rollinkxx.openhands.data.StartOptions
import dev.rollinkxx.openhands.data.SuggestedTask
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NewConversationScreen(
    api: OpenHandsApi,
    linked: WorkspaceLaunch? = null,
    onBack: () -> Unit,
    onStarted: (String) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    // Choices from the last started conversation are remembered per account, so the usual repo,
    // branch, model and profile do not have to be picked again on every new task.
    val defaults = remember { store.lastNewConversation() }
    var prompt by remember { mutableStateOf("") }
    var repository by remember { mutableStateOf(if (linked == null) defaults.repository else "") }
    var branch by remember { mutableStateOf(if (linked == null) defaults.branch else "") }
    var title by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf(defaults.budget) }
    var tagInput by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var showAdvanced by remember { mutableStateOf(false) }
    var orgs by remember { mutableStateOf<List<String>>(emptyList()) }
    var launchOptions by remember { mutableStateOf(LaunchOptions(emptyList(), emptyList())) }
    var agentProfiles by remember { mutableStateOf<List<AgentProfile>>(emptyList()) }
    var skills by remember { mutableStateOf<List<SkillInfo>>(emptyList()) }
    var secretNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var agentProfileId by remember { mutableStateOf(defaults.agentProfileId) }
    var llmProfileId by remember { mutableStateOf(defaults.llmProfileId) }
    var disabledSkills by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSecrets by remember { mutableStateOf<Set<String>>(emptySet()) }
    var repositories by remember { mutableStateOf<List<RepositoryItem>>(emptyList()) }
    var branches by remember { mutableStateOf<List<BranchItem>>(emptyList()) }
    var suggestedTasks by remember { mutableStateOf<List<SuggestedTask>>(emptyList()) }
    var sandboxSpecs by remember { mutableStateOf<List<SandboxSpec>>(emptyList()) }
    var models by remember { mutableStateOf<List<ModelInfo>>(emptyList()) }
    var selectedSuggested by remember { mutableStateOf<SuggestedTask?>(null) }
    var sandboxSpecId by remember { mutableStateOf(defaults.sandboxSpecId) }
    var llmModel by remember { mutableStateOf(defaults.llmModel) }
    var shortcuts by remember { mutableStateOf(store.promptShortcuts()) }
    var manageShortcuts by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val provider = "github"
    val dictation = rememberVoiceInput(
        onResult = { spoken ->
            prompt = if (prompt.isBlank()) spoken else prompt.trimEnd() + " " + spoken
        },
        onError = { error = it },
    )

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
        if (linked == null) {
            try {
                suggestedTasks = api.searchSuggestedTasks()
            } catch (_: Exception) {
                // Optional.
            }
            try {
                sandboxSpecs = api.searchSandboxSpecs()
            } catch (_: Exception) {
                // Optional.
            }
        }
        try {
            models = api.searchModels()
        } catch (_: Exception) {
            // Optional.
        }
    }

    LaunchedEffect(repository) {
        if (linked != null) return@LaunchedEffect
        delay(400)
        val value = repository.trim()
        try {
            if (value.contains('/')) {
                repositories = emptyList()
                branches = api.searchBranches(provider, value, branch.trim().ifEmpty { null })
            } else {
                branches = emptyList()
                repositories = api.searchRepositories(provider, value.ifEmpty { null })
            }
        } catch (_: Exception) {
            // Suggestions are optional.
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
                    llmModel = llmModel,
                    llmProfile = llmProfileId,
                    agentProfileId = agentProfileId,
                    maxBudget = budgetValue,
                    tags = tags,
                    disabledSkills = disabledSkills.toList(),
                    secretNames = selectedSecrets.toList(),
                    sandboxSpecId = if (linked == null) sandboxSpecId else null,
                    suggestedTask = if (linked == null) selectedSuggested else null,
                    sandboxId = linked?.sandboxId,
                    sourceConversationId = linked?.sourceConversationId,
                    sandboxWorkspace = linked?.mode?.apiValue,
                )
                val task = api.startConversation(
                    prompt = text,
                    repository = if (linked == null) repository.trim().ifEmpty { null } else null,
                    branch = if (linked == null) branch.trim().ifEmpty { null } else null,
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
                    if (linked == null) {
                        store.saveLastNewConversation(
                            NewConversationDefaults(
                                repository = repository.trim(),
                                branch = branch.trim(),
                                llmProfileId = llmProfileId,
                                agentProfileId = agentProfileId,
                                llmModel = llmModel,
                                sandboxSpecId = sandboxSpecId,
                                budget = budget.trim(),
                            ),
                        )
                    }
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
            Text("Percakapan Baru", color = Ink, fontSize = AppType.heading2.fontSize, fontWeight = FontWeight.Bold)
        }

        if (linked != null) {
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 3.dp, bottom = 3.dp)
                    .hardShadow(radius = 14.dp, shift = 2.dp)
                    .background(Color.White, RoundedCornerShape(14.dp))
                    .border(1.5.dp, Ink, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = linked.mode.title,
                    color = Ink,
                    fontSize = AppType.chip.fontSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Dari: ${linked.sourceTitle?.takeIf { it.isNotBlank() } ?: linked.sourceConversationId}",
                    color = Ink,
                    fontSize = AppType.meta.fontSize,
                    modifier = Modifier.padding(top = 2.dp),
                )
                val repo = linked.sourceRepository?.takeIf { it.isNotBlank() }
                if (repo != null) {
                    Text(
                        text = repo + (linked.sourceBranch?.takeIf { it.isNotBlank() }?.let { " \u00B7 $it" } ?: ""),
                        color = Muted,
                        fontSize = AppType.tiny.fontSize,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(
                    text = linked.mode.hint,
                    color = Muted,
                    fontSize = AppType.tiny.fontSize,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Perintah untuk agen", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = prompt,
            onValueChange = { prompt = it },
            placeholder = "Contoh: Perbaiki bug di README.md lalu buat PR.",
            modifier = Modifier.fillMaxWidth(),
            maxLines = 8,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectChip(
                label = "Suara",
                selected = false,
                onClick = { dictation() },
                modifier = Modifier.testTagCompat("voice_prompt"),
            )
            SelectChip(
                label = "Simpan pintasan",
                selected = false,
                onClick = {
                    if (store.savePromptShortcut(prompt)) {
                        shortcuts = store.promptShortcuts()
                        info = "Pintasan prompt disimpan."
                        error = null
                    } else {
                        info = null
                        error = if (prompt.isBlank()) "Tulis perintah dulu untuk dijadikan pintasan." else "Perintah itu sudah ada di pintasan."
                    }
                },
            )
            if (shortcuts.isNotEmpty()) {
                SelectChip(label = "Kelola", selected = false, onClick = { manageShortcuts = true })
            }
        }
        if (shortcuts.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SectionLabel("PINTASAN PROMPT")
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (shortcut in shortcuts) {
                    SelectChip(
                        label = shortcutLabel(shortcut),
                        selected = prompt.trim() == shortcut,
                        onClick = { prompt = shortcut },
                    )
                }
            }
        }
        if (info != null) {
            Spacer(Modifier.height(6.dp))
            Text(info!!, color = Muted, fontSize = AppType.meta.fontSize)
        }

        if (linked == null && suggestedTasks.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SectionLabel("TUGAS DISARANKAN (PR / ISSUE)")
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (task in suggestedTasks.take(6)) {
                    SelectChip(
                        label = "${task.repo} #${task.issueNumber} \u00B7 ${task.title.take(36)}",
                        selected = selectedSuggested == task,
                        onClick = {
                            if (selectedSuggested == task) {
                                selectedSuggested = null
                            } else {
                                selectedSuggested = task
                                repository = task.repo
                                if (prompt.isBlank()) prompt = "Kerjakan tugas ini: ${task.title}"
                                title = task.title
                            }
                        },
                    )
                }
            }
        }

        if (linked == null) {
            Spacer(Modifier.height(14.dp))
            Text("Repository (opsional)", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = repository,
                onValueChange = {
                    repository = it
                    if (selectedSuggested != null && it != selectedSuggested?.repo) selectedSuggested = null
                },
                placeholder = "owner/repo",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            if (repositories.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (repo in repositories.take(12)) {
                        SelectChip(
                            label = repo.fullName,
                            selected = repository == repo.fullName,
                            onClick = {
                                repository = repo.fullName
                                if (repo.mainBranch != null && branch.isBlank()) branch = repo.mainBranch
                            },
                        )
                    }
                }
            }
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
            Text("Branch (opsional)", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            PaperTextField(
                value = branch,
                onValueChange = { branch = it },
                placeholder = "main",
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            if (branches.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (item in branches.take(15)) {
                        SelectChip(
                            label = item.name,
                            selected = branch == item.name,
                            onClick = { branch = item.name },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Judul (opsional)", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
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

            if (models.isNotEmpty()) {
                SectionLabel("MODEL (OPSIONAL)")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SelectChip(label = "Default", selected = llmModel == null, onClick = { llmModel = null })
                    for (model in models.take(30)) {
                        SelectChip(
                            label = model.name,
                            selected = llmModel == model.name,
                            onClick = { llmModel = if (llmModel == model.name) null else model.name },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (linked == null && sandboxSpecs.isNotEmpty()) {
                SectionLabel("UKURAN SANDBOX (OPSIONAL)")
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SelectChip(label = "Default", selected = sandboxSpecId == null, onClick = { sandboxSpecId = null })
                    for (spec in sandboxSpecs) {
                        SelectChip(
                            label = spec.name ?: spec.id,
                            selected = sandboxSpecId == spec.id,
                            onClick = { sandboxSpecId = if (sandboxSpecId == spec.id) null else spec.id },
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
                Text(statusText, color = Muted, fontSize = AppType.meta.fontSize)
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
            text = if (linked == null) {
                "Percakapan baru membuat sandbox di OpenHands Cloud dan bisa memakai kuota akun."
            } else {
                "Percakapan baru memakai sandbox dan repository dari percakapan sumber, tanpa menyalin riwayat chat. Kuota akun tetap berlaku."
            },
            color = Muted,
            fontSize = AppType.tiny.fontSize,
            lineHeight = 16.sp,
        )
    }

    if (manageShortcuts) {
        PaperDialog(title = "Pintasan prompt", onDismiss = { manageShortcuts = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (shortcuts.isEmpty()) {
                    Text("Belum ada pintasan.", color = Muted, fontSize = AppType.meta.fontSize)
                }
                for (shortcut in shortcuts) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = shortcut,
                            color = Ink,
                            fontSize = AppType.meta.fontSize,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        SelectChip(label = "Pakai", selected = false, onClick = {
                            prompt = shortcut
                            manageShortcuts = false
                        })
                        Spacer(Modifier.width(4.dp))
                        SelectChip(label = "Hapus", selected = false, onClick = {
                            store.removePromptShortcut(shortcut)
                            shortcuts = store.promptShortcuts()
                        })
                    }
                }
            }
            DialogActions(confirmLabel = "Tutup", onDismiss = { manageShortcuts = false }, onConfirm = { manageShortcuts = false })
        }
    }
}

private fun shortcutLabel(text: String): String {
    val first = text.lineSequence().first().trim()
    return if (first.length > 34) first.take(33) + "\u2026" else first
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

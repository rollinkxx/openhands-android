package dev.rollinkxx.openhands.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollinkxx.openhands.data.ApiKeyInfo
import dev.rollinkxx.openhands.data.ApiSettings
import dev.rollinkxx.openhands.data.GitInfo
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SecretInfo
import dev.rollinkxx.openhands.ui.theme.AmberSoft
import dev.rollinkxx.openhands.ui.theme.Coral
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Tangerine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    api: OpenHandsApi,
    settings: ApiSettings,
    secureScreen: Boolean,
    onSecureChange: (Boolean) -> Unit,
    biometricLock: Boolean,
    onBiometricChange: (Boolean) -> Unit,
    onEditConnection: () -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
) {
    var credits by remember { mutableStateOf<String?>(null) }
    var keyInfo by remember { mutableStateOf<ApiKeyInfo?>(null) }
    var gitInfo by remember { mutableStateOf<GitInfo?>(null) }
    var secrets by remember { mutableStateOf<List<SecretInfo>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var addingSecret by remember { mutableStateOf(false) }
    var deletingSecret by remember { mutableStateOf<SecretInfo?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        try {
            credits = api.getCredits()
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
    }

    LaunchedEffect(api) { load() }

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
            Text("Pengaturan", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = gitInfo?.login?.let { "@$it" } ?: gitInfo?.name ?: "-",
                        color = Ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = gitInfo?.email ?: "GitHub belum terhubung",
                        color = Muted,
                        fontSize = 11.5.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Kredit", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(
                    text = credits?.let { "$it USD" } ?: "memuat...",
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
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
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = "Ganti API key / server",
                onClick = onEditConnection,
                background = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "KEAMANAN") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kunci layar (FLAG_SECURE)", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Screenshot dan pratinjau aplikasi diblokir di layar chat, pengaturan, dan percakapan baru.",
                        color = Muted,
                        fontSize = 11.sp,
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
                    Text("Kunci biometrik saat membuka", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Lindungi kunci API dan riwayat dengan sidik jari / wajah / PIN perangkat.",
                        color = Muted,
                        fontSize = 11.sp,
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
                fontSize = 11.sp,
            )
        }

        Spacer(Modifier.height(12.dp))

        SettingsCard(title = "SECRET (HANYA NAMA)") {
            if (error != null) {
                ErrorCard(error!!)
                Spacer(Modifier.height(8.dp))
            }
            if (secrets.isEmpty()) {
                Text("Belum ada secret.", color = Muted, fontSize = 12.sp)
            }
            for (secret in secrets) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(secret.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (!secret.description.isNullOrBlank()) {
                            Text(secret.description, color = Muted, fontSize = 11.sp)
                        }
                    }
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

        if (info != null) {
            Spacer(Modifier.height(10.dp))
            Text(info!!, color = Muted, fontSize = 11.5.sp)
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
            fontSize = 11.sp,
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
                fontSize = 11.sp,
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

    val removing = deletingSecret
    if (removing != null) {
        PaperDialog(title = "Hapus secret?", onDismiss = { deletingSecret = null }) {
            Text(
                text = "Secret \"${removing.name}\" akan dihapus dari akun OpenHands Cloud.",
                color = Muted,
                fontSize = 12.5.sp,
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

    if (confirmLogout) {
        PaperDialog(title = "Keluar dari akun?", onDismiss = { confirmLogout = false }) {
            Text(
                text = "API key dan alamat server akan dihapus dari perangkat ini. Kamu perlu memasukkan API key lagi untuk masuk.",
                color = Muted,
                fontSize = 12.5.sp,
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
        Text(text = title, color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
        Text(label, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
    }
}

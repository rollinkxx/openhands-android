package dev.rollinkxx.openhands.ui

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.rollinkxx.openhands.AgentWatch
import dev.rollinkxx.openhands.data.AccountInfo
import dev.rollinkxx.openhands.data.ApiSettings
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SettingsStore
import dev.rollinkxx.openhands.data.UserAccount
import dev.rollinkxx.openhands.data.accountLabelFor
import dev.rollinkxx.openhands.ui.theme.AppType
import dev.rollinkxx.openhands.ui.theme.Ink
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.Tangerine
import dev.rollinkxx.openhands.ui.theme.Coral
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun OpenHandsApp(initialConversationId: String? = null) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    var accounts by remember { mutableStateOf(store.accounts()) }
    var activeAccountId by remember { mutableStateOf(store.activeAccountId()) }
    var account by remember { mutableStateOf<UserAccount?>(null) }
    var editingSetup by remember { mutableStateOf(settings == null) }
    var addingAccount by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var openConversationId by remember { mutableStateOf(initialConversationId) }
    var showNewConversation by remember { mutableStateOf(false) }
    var workspaceLaunch by remember { mutableStateOf<WorkspaceLaunch?>(null) }
    var missionSource by remember { mutableStateOf<WorkspaceLaunch?>(null) }
    var secureScreen by remember { mutableStateOf(store.secureScreen()) }
    var biometricLock by remember { mutableStateOf(store.biometricLock()) }
    var unlocked by remember { mutableStateOf(!store.biometricLock()) }

    val api = remember(settings) {
        settings?.let { OpenHandsApi(it.baseUrl, it.apiKey) }
    }

    // Open the conversation from a tapped notification.
    LaunchedEffect(initialConversationId) {
        if (initialConversationId != null) openConversationId = initialConversationId
    }

    // Background check for finished agents; stops after logout. A new settings object means a
    // different account or key, so old tracked conversations are dropped instead of watched
    // with the new credentials.
    LaunchedEffect(settings) {
        AgentWatch.cancel(context)
        if (settings != null) AgentWatch.schedule(context)
    }

    fun refreshAccounts() {
        accounts = store.accounts()
        activeAccountId = store.activeAccountId()
    }

    fun switchAccount(id: String) {
        if (!store.switchAccount(id)) return
        refreshAccounts()
        settings = store.load()
        account = null
        openConversationId = null
        showNewConversation = false
        workspaceLaunch = null
        missionSource = null
        showSettings = false
        editingSetup = false
    }

    val secure = settings != null && secureScreen &&
        (openConversationId != null || showSettings || showNewConversation)
    SystemBars(lightStatusIcons = false, secure = secure)

    // Biometric lock gate.
    if (biometricLock && !unlocked) {
        BiometricLockGate(
            onUnlocked = { unlocked = true },
            onDisable = {
                store.setBiometricLock(false)
                biometricLock = false
                unlocked = true
            },
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Paper),
        ) {
        PaperBackground(Modifier.fillMaxSize())
        val conversationId = openConversationId
        when {
            api == null || editingSetup -> SetupScreen(
                initial = if (addingAccount) null else settings,
                canCancel = settings != null,
                adding = addingAccount,
                onCancel = {
                    editingSetup = false
                    addingAccount = false
                },
                onDone = { newSettings, user ->
                    if (addingAccount || activeAccountId == null) {
                        store.addAccount(
                            newSettings.baseUrl,
                            newSettings.apiKey,
                            accountLabelFor(user, newSettings.baseUrl),
                        )
                    } else {
                        store.updateAccount(
                            activeAccountId!!,
                            newSettings.baseUrl,
                            newSettings.apiKey,
                            accountLabelFor(user, newSettings.baseUrl),
                        )
                    }
                    refreshAccounts()
                    settings = store.load()
                    account = user
                    editingSetup = false
                    addingAccount = false
                    showSettings = false
                    openConversationId = null
                    missionSource = null
                },
            )

            conversationId != null -> ChatScreen(
                api = api,
                conversationId = conversationId,
                onBack = { openConversationId = null },
            )

            missionSource != null -> MissionScreen(
                api = api,
                accountId = activeAccountId?.takeIf { it.isNotBlank() } ?: SettingsStore.DEFAULT_ACCOUNT_ID,
                sourceConversationId = missionSource!!.sourceConversationId,
                sourceTitle = missionSource!!.sourceTitle,
                sandboxId = missionSource!!.sandboxId,
                onBack = { missionSource = null },
                onOpenConversation = { id ->
                    missionSource = null
                    openConversationId = id
                },
            )

            showNewConversation -> NewConversationScreen(
                api = api,
                linked = workspaceLaunch,
                onBack = {
                    showNewConversation = false
                    workspaceLaunch = null
                },
                onStarted = { id ->
                    showNewConversation = false
                    workspaceLaunch = null
                    openConversationId = id
                },
            )

            showSettings -> SettingsScreen(
                api = api,
                settings = settings!!,
                accounts = accounts,
                activeAccountId = activeAccountId,
                onSwitchAccount = { switchAccount(it) },
                onAddAccount = {
                    addingAccount = true
                    editingSetup = true
                },
                secureScreen = secureScreen,
                onSecureChange = {
                    store.setSecureScreen(it)
                    secureScreen = it
                },
                biometricLock = biometricLock,
                onBiometricChange = {
                    store.setBiometricLock(it)
                    biometricLock = it
                    if (!it) unlocked = true
                },
                onEditConnection = {
                    addingAccount = false
                    editingSetup = true
                },
                onLogout = {
                    store.removeActiveAccount()
                    refreshAccounts()
                    settings = store.load()
                    account = null
                    openConversationId = null
                    showNewConversation = false
                    workspaceLaunch = null
                    missionSource = null
                    if (settings == null) {
                        showSettings = false
                        editingSetup = true
                    } else {
                        // Another saved account became active; show its conversations.
                        showSettings = false
                        editingSetup = false
                    }
                },
                onBack = { showSettings = false },
            )

            else -> ConversationsScreen(
                api = api,
                accountId = activeAccountId,
                account = account,
                onAccount = { account = it },
                onOpen = { openConversationId = it },
                onNew = {
                    workspaceLaunch = null
                    showNewConversation = true
                },
                onNewInWorkspace = {
                    workspaceLaunch = it
                    showNewConversation = true
                },
                onMission = { missionSource = it },
                onSettings = { showSettings = true },
            )
        }
    }
    }
}

/**
 * Status bar icons stay dark on the paper background. The screen behind the status bar
 * is drawn edge-to-edge (transparent status bar), so no color is set there.
 */
@Composable
private fun SystemBars(lightStatusIcons: Boolean, secure: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(lightStatusIcons) {
        val window = (context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !lightStatusIcons
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
            }
        }
        onDispose {}
    }
    DisposableEffect(secure) {
        val window = (context as? Activity)?.window
        if (window != null) {
            if (secure) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose {}
    }
}

@Composable
private fun SetupScreen(
    initial: ApiSettings?,
    canCancel: Boolean,
    adding: Boolean = false,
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
        if (key.isEmpty()) {
            error = "API key belum diisi."
            return
        }
        if (baseUrl.isBlank()) {
            error = "Alamat server belum diisi."
            return
        }
        val base = try {
            SettingsStore.normalizeBaseUrl(baseUrl)
        } catch (e: IllegalArgumentException) {
            error = e.message ?: "Alamat server harus diawali https://"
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
            .statusBarsPaddingCompat()
            .padding(horizontal = 20.dp, vertical = 22.dp)
            .navigationBarsPaddingCompat(),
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
                Text(
                    if (adding) "Tambah akun" else "OpenHands Cloud",
                    color = Ink,
                    fontSize = AppType.title.fontSize,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (adding) "Akun atau server baru" else "Masuk dengan API key",
                    color = Muted,
                    fontSize = AppType.meta.fontSize,
                )
            }
        }

        Spacer(Modifier.height(26.dp))
        Text("Alamat server", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            placeholder = SettingsStore.DEFAULT_BASE_URL,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            testTag = "base_url_field",
        )

        Spacer(Modifier.height(16.dp))
        Text("API key", color = Ink, fontSize = AppType.chip.fontSize, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        PaperTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            placeholder = "Tempel API key OpenHands",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            testTag = "api_key_field",
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Buat API key di app.all-hands.dev, menu Settings > API Keys. API key dienkripsi dengan Android Keystore dan hanya disimpan di perangkat ini. Alamat server wajib https://.",
            color = Muted,
            fontSize = AppType.tiny.fontSize,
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
fun BiometricLockGate(onUnlocked: () -> Unit, onDisable: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry) {
        if (activity == null) {
            onDisable()
            return@LaunchedEffect
        }
        val bm = BiometricManager.from(context)
        val can = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            // No biometric available: disable lock.
            onDisable()
            return@LaunchedEffect
        }
        val executor = ContextCompat.getMainExecutor(context)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    error = errString.toString()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka kunci")
            .setSubtitle("Verifikasi identitas Anda")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Aplikasi terkunci", color = Ink, fontSize = AppType.title.fontSize, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Gunakan sidik jari / wajah / PIN perangkat untuk membuka.", color = Muted, fontSize = AppType.meta.fontSize)
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error!!, color = Coral, fontSize = AppType.meta.fontSize)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(text = "Coba lagi", onClick = { error = null; retry++ }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        PrimaryButton(text = "Matikan kunci", onClick = onDisable, background = Color.White, modifier = Modifier.fillMaxWidth())
    }
}

internal fun JSONObject.optStringOrNullUi(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = optString(key)
    return value.ifBlank { null }
}

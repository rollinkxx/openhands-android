package dev.rollinkxx.openhands.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ApiSettings(
    val baseUrl: String,
    val apiKey: String,
)

/** Upper bound for one draft, and for how many drafts are kept. */
const val MAX_DRAFT_CHARS = 8_000
const val MAX_DRAFTS = 20

/**
 * Parses the draft map, dropping entries that are blank or over the cap. A corrupt value yields an
 * empty map instead of throwing: a broken draft must never stop the chat from opening.
 */
fun decodeDrafts(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return try {
        val json = org.json.JSONObject(raw)
        val out = LinkedHashMap<String, String>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val text = json.optString(key)
            if (key.isNotBlank() && text.isNotBlank()) out[key] = text.take(MAX_DRAFT_CHARS)
        }
        out
    } catch (_: Exception) {
        emptyMap()
    }
}

/** Serialises at most [max] drafts, keeping the most recently added ones. */
fun encodeDrafts(drafts: Map<String, String>, max: Int = MAX_DRAFTS): String {
    val kept = if (drafts.size <= max) drafts else {
        val tail = drafts.entries.toList().takeLast(max)
        LinkedHashMap<String, String>().apply { tail.forEach { put(it.key, it.value) } }
    }
    val json = org.json.JSONObject()
    for ((key, value) in kept) json.put(key, value)
    return json.toString()
}

/**
 * Stores the saved accounts and their encrypted API keys.
 *
 * Several accounts or servers can be kept side by side and switched without a logout. Drafts,
 * prompt shortcuts and the last new-conversation choices are scoped to the active account, so
 * switching never shows one account's text inside another account. A single-account install from
 * older versions is migrated on first access into the account id `default`.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun ensureMigrated() {
        if (prefs.contains(KEY_ACCOUNTS)) return
        val legacyKey = readLegacyKey()
        if (legacyKey.isNullOrBlank()) {
            prefs.edit().putString(KEY_ACCOUNTS, "[]").remove(KEY_BASE).remove(KEY_API_ENC).remove(LEGACY_KEY).apply()
            return
        }
        val base = prefs.getString(KEY_BASE, DEFAULT_BASE_URL)?.trim().orEmpty().ifBlank { DEFAULT_BASE_URL }
        val account = StoredAccount(DEFAULT_ACCOUNT_ID, accountLabelFor(null, base), base, encrypt(legacyKey))
        val editor = prefs.edit()
            .putString(KEY_ACCOUNTS, encodeAccounts(listOf(account)))
            .putString(KEY_ACTIVE, DEFAULT_ACCOUNT_ID)
            .remove(KEY_BASE)
            .remove(KEY_API_ENC)
            .remove(LEGACY_KEY)
        // Move pre-existing drafts to the default account's scope.
        prefs.getString(KEY_DRAFTS, null)?.let { editor.putString(scopedKey(KEY_DRAFTS, DEFAULT_ACCOUNT_ID), it) }
        editor.remove(KEY_DRAFTS).apply()
    }

    private fun accountsInternal(): List<StoredAccount> = decodeAccounts(prefs.getString(KEY_ACCOUNTS, null))

    private fun writeAccounts(list: List<StoredAccount>, activeId: String?) {
        val editor = prefs.edit().putString(KEY_ACCOUNTS, encodeAccounts(list))
        if (activeId == null) editor.remove(KEY_ACTIVE) else editor.putString(KEY_ACTIVE, activeId)
        editor.apply()
    }

    fun accounts(): List<AccountInfo> {
        ensureMigrated()
        return accountsInternal().map { it.toInfo() }
    }

    fun activeAccountId(): String? {
        ensureMigrated()
        val id = prefs.getString(KEY_ACTIVE, null) ?: return null
        return id.takeIf { activeId -> accountsInternal().any { it.id == activeId } }
    }

    fun activeAccount(): AccountInfo? {
        ensureMigrated()
        val id = activeAccountId() ?: return null
        return accountsInternal().firstOrNull { it.id == id }?.toInfo()
    }

    fun load(): ApiSettings? {
        ensureMigrated()
        val id = activeAccountId() ?: return null
        val account = accountsInternal().firstOrNull { it.id == id } ?: return null
        val key = account.apiKeyEnc?.let { decrypt(it) }?.takeIf { it.isNotBlank() } ?: return null
        return ApiSettings(normalizeBaseUrlOrRaw(account.baseUrl), key)
    }

    /** Updates the active account, or creates the first one. Returns the account id. */
    fun save(baseUrl: String, apiKey: String): String {
        ensureMigrated()
        val base = normalizeBaseUrl(baseUrl)
        val key = apiKey.trim()
        val list = accountsInternal().toMutableList()
        val activeId = activeAccountId()
        val index = list.indexOfFirst { it.id == activeId }
        if (index >= 0) {
            val old = list[index]
            list[index] = old.copy(
                baseUrl = base,
                apiKeyEnc = encrypt(key),
                label = old.label.ifBlank { accountLabelFor(null, base) },
            )
            writeAccounts(list, old.id)
            return old.id
        }
        return addAccount(base, key, accountLabelFor(null, base))
    }

    /** Adds a new account/server and makes it active. Returns the new account id. */
    fun addAccount(baseUrl: String, apiKey: String, label: String? = null): String {
        ensureMigrated()
        val base = normalizeBaseUrl(baseUrl)
        val key = apiKey.trim()
        val id = UUID.randomUUID().toString()
        val account = StoredAccount(
            id = id,
            label = label?.trim()?.ifBlank { null } ?: accountLabelFor(null, base),
            baseUrl = base,
            apiKeyEnc = encrypt(key),
        )
        val list = accountsInternal() + account
        writeAccounts(list, id)
        return id
    }

    /** Renames an account or updates its server/key without changing which account is active. */
    fun updateAccount(id: String, baseUrl: String, apiKey: String?, label: String? = null) {
        ensureMigrated()
        val base = normalizeBaseUrl(baseUrl)
        val list = accountsInternal().toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return
        val old = list[index]
        list[index] = old.copy(
            baseUrl = base,
            apiKeyEnc = if (apiKey.isNullOrBlank()) old.apiKeyEnc else encrypt(apiKey.trim()),
            label = label?.trim()?.ifBlank { null } ?: old.label,
        )
        writeAccounts(list, prefs.getString(KEY_ACTIVE, null))
    }

    fun switchAccount(id: String): Boolean {
        ensureMigrated()
        val exists = accountsInternal().any { it.id == id }
        if (!exists) return false
        prefs.edit().putString(KEY_ACTIVE, id).apply()
        return true
    }

    /**
     * Removes the active account and its scoped data. When another account is left it becomes
     * active. Returns true when an account remains, false when none is left.
     */
    fun removeActiveAccount(): Boolean {
        ensureMigrated()
        val list = accountsInternal().toMutableList()
        val id = activeAccountId()
        if (id != null) {
            list.removeAll { it.id == id }
            prefs.edit()
                .remove(scopedKey(KEY_DRAFTS, id))
                .remove(scopedKey(KEY_SHORTCUTS, id))
                .remove(scopedKey(KEY_LAST_OPTIONS, id))
                .apply()
        }
        val next = list.firstOrNull()?.id
        writeAccounts(list, next)
        return next != null
    }

    /** Removes every account and every piece of user text. Used by logout-all and by tests. */
    fun clear() {
        val editor = prefs.edit()
            .remove(KEY_ACCOUNTS).remove(KEY_ACTIVE).remove(KEY_API_ENC).remove(LEGACY_KEY).remove(KEY_BASE)
        for (key in prefs.all.keys) {
            if (key == KEY_DRAFTS || key.startsWith(KEY_DRAFTS + "_") ||
                key == KEY_SHORTCUTS || key.startsWith(KEY_SHORTCUTS + "_") ||
                key == KEY_LAST_OPTIONS || key.startsWith(KEY_LAST_OPTIONS + "_")
            ) {
                editor.remove(key)
            }
        }
        editor.apply()
    }

    private fun scopedKey(base: String, accountId: String?): String =
        "${base}_${accountId ?: activeAccountId() ?: "none"}"

    /**
     * Draft message per conversation, so leaving a chat (or the process being killed) does not throw
     * away what the user typed. Stored as one JSON object keyed by conversation id: a single read and
     * a single write, with a hard cap so this file cannot grow without bound.
     */
    fun draft(conversationId: String): String = drafts()[conversationId].orEmpty()

    fun saveDraft(conversationId: String, text: String) {
        ensureMigrated()
        val trimmed = text.take(MAX_DRAFT_CHARS)
        val current = drafts().toMutableMap()
        if (trimmed.isBlank()) current.remove(conversationId) else current[conversationId] = trimmed
        prefs.edit().putString(scopedKey(KEY_DRAFTS, null), encodeDrafts(current, MAX_DRAFTS)).apply()
    }

    fun clearDraft(conversationId: String) {
        ensureMigrated()
        val current = drafts().toMutableMap()
        if (current.remove(conversationId) != null) {
            prefs.edit().putString(scopedKey(KEY_DRAFTS, null), encodeDrafts(current, MAX_DRAFTS)).apply()
        }
    }

    fun clearAllDrafts() {
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            if (key == KEY_DRAFTS || key.startsWith(KEY_DRAFTS + "_")) editor.remove(key)
        }
        editor.apply()
    }

    private fun drafts(): Map<String, String> {
        ensureMigrated()
        return decodeDrafts(prefs.getString(scopedKey(KEY_DRAFTS, null), null).orEmpty())
    }

    /** Saved prompt shortcuts of the active account. Starter prompts apply until the user saves any. */
    fun promptShortcuts(): List<String> {
        ensureMigrated()
        val stored = decodeShortcuts(prefs.getString(scopedKey(KEY_SHORTCUTS, null), null))
        return stored ?: DEFAULT_PROMPT_SHORTCUTS
    }

    fun savePromptShortcut(text: String): Boolean {
        ensureMigrated()
        val clean = text.trim().take(MAX_SHORTCUT_CHARS)
        if (clean.isBlank()) return false
        val current = promptShortcuts()
        if (clean in current) return false
        val next = normalizeShortcuts(listOf(clean) + current)
        prefs.edit().putString(scopedKey(KEY_SHORTCUTS, null), encodeShortcuts(next)).apply()
        return true
    }

    fun removePromptShortcut(text: String) {
        ensureMigrated()
        val next = promptShortcuts().filterNot { it == text }
        prefs.edit().putString(scopedKey(KEY_SHORTCUTS, null), encodeShortcuts(next)).apply()
    }

    fun lastNewConversation(): NewConversationDefaults {
        ensureMigrated()
        return decodeNewConversationDefaults(prefs.getString(scopedKey(KEY_LAST_OPTIONS, null), null))
    }

    fun saveLastNewConversation(value: NewConversationDefaults) {
        ensureMigrated()
        prefs.edit().putString(scopedKey(KEY_LAST_OPTIONS, null), encodeNewConversationDefaults(value)).apply()
    }

    fun secureScreen(): Boolean = prefs.getBoolean(KEY_SECURE, true)

    fun setSecureScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SECURE, enabled).apply()
    }

    fun biometricLock(): Boolean = prefs.getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    private fun readLegacyKey(): String? {
        val legacy = prefs.getString(LEGACY_KEY, null)?.trim().orEmpty()
        if (legacy.isNotEmpty()) return legacy
        val stored = prefs.getString(KEY_API_ENC, null) ?: return null
        return decrypt(stored)
    }

    private fun encrypt(plain: String): String? {
        if (plain.isEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keyStoreKey())
            val iv = cipher.iv
            val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(iv + body, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            if (raw.size <= IV_SIZE) return null
            val iv = raw.copyOfRange(0, IV_SIZE)
            val body = raw.copyOfRange(IV_SIZE, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyStoreKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun keyStoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://app.all-hands.dev"
        const val DEFAULT_ACCOUNT_ID = "default"

        /** Tests only. Never set to true in app code; release builds always require https. */
        @Volatile
        var allowInsecureForTests: Boolean = false
        const val PREFS = "openhands_settings"
        private const val KEY_BASE = "base_url"
        private const val KEY_API_ENC = "api_key_enc"
        private const val LEGACY_KEY = "api_key"
        private const val KEY_ACCOUNTS = "accounts"
        private const val KEY_ACTIVE = "active_account_id"
        private const val KEY_SECURE = "secure_screen"
        private const val KEY_BIOMETRIC = "biometric_lock"
        private const val KEY_DRAFTS = "drafts"
        private const val KEY_SHORTCUTS = "prompt_shortcuts"
        private const val KEY_LAST_OPTIONS = "last_new_options"
        private const val ALIAS = "openhands_settings_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12

        /** Only https URLs are accepted. Returns the URL without a trailing slash. */
        @Throws(IllegalArgumentException::class)
        fun normalizeBaseUrl(raw: String): String {
            val base = raw.trim().trimEnd('/')
            val https = base.startsWith("https://", ignoreCase = true) && base.length > "https://".length
            val testHttp = allowInsecureForTests && base.startsWith("http://", ignoreCase = true) && base.length > "http://".length
            require(https || testHttp) { "Alamat server harus diawali https://" }
            return base
        }

        /** Stored URLs were validated when saved; an old insecure value must not stop the app. */
        private fun normalizeBaseUrlOrRaw(raw: String): String = try {
            normalizeBaseUrl(raw)
        } catch (_: IllegalArgumentException) {
            raw.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
        }
    }
}

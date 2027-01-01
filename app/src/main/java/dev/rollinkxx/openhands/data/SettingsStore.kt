package dev.rollinkxx.openhands.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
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
 * Stores the API key encrypted with an Android Keystore AES/GCM key.
 * The preferences file is excluded from Auto Backup in res/xml.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): ApiSettings? {
        val key = readKey()
        if (key.isNullOrBlank()) return null
        val base = prefs.getString(KEY_BASE, DEFAULT_BASE_URL)?.trim().orEmpty()
        return ApiSettings(base.ifBlank { DEFAULT_BASE_URL }, key)
    }

    fun save(baseUrl: String, apiKey: String) {
        val base = normalizeBaseUrl(baseUrl)
        val key = apiKey.trim()
        val editor = prefs.edit().putString(KEY_BASE, base).remove(LEGACY_KEY)
        val encrypted = encrypt(key)
        if (encrypted != null) {
            editor.putString(KEY_API_ENC, encrypted)
        } else {
            // Keystore is unavailable: keep the key in memory only for this screen.
            editor.remove(KEY_API_ENC)
        }
        editor.apply()
    }

    fun clear() {
        // Drafts hold the user's own text: a logout (or a fresh test) must not leave them behind.
        prefs.edit().remove(KEY_API_ENC).remove(LEGACY_KEY).remove(KEY_BASE).remove(KEY_DRAFTS).apply()
    }

    /**
     * Draft message per conversation, so leaving a chat (or the process being killed) does not throw
     * away what the user typed. Stored as one JSON object keyed by conversation id: a single read and
     * a single write, with a hard cap so this file cannot grow without bound.
     */
    fun draft(conversationId: String): String = drafts()[conversationId].orEmpty()

    fun saveDraft(conversationId: String, text: String) {
        val trimmed = text.take(MAX_DRAFT_CHARS)
        val current = drafts().toMutableMap()
        if (trimmed.isBlank()) current.remove(conversationId) else current[conversationId] = trimmed
        prefs.edit().putString(KEY_DRAFTS, encodeDrafts(current, MAX_DRAFTS)).apply()
    }

    fun clearDraft(conversationId: String) {
        val current = drafts().toMutableMap()
        if (current.remove(conversationId) != null) {
            prefs.edit().putString(KEY_DRAFTS, encodeDrafts(current, MAX_DRAFTS)).apply()
        }
    }

    fun clearAllDrafts() {
        prefs.edit().remove(KEY_DRAFTS).apply()
    }

    private fun drafts(): Map<String, String> =
        decodeDrafts(prefs.getString(KEY_DRAFTS, null).orEmpty())

    fun secureScreen(): Boolean = prefs.getBoolean(KEY_SECURE, true)

    fun setSecureScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SECURE, enabled).apply()
    }

    fun biometricLock(): Boolean = prefs.getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    private fun readKey(): String? {
        val legacy = prefs.getString(LEGACY_KEY, null)?.trim().orEmpty()
        if (legacy.isNotEmpty()) {
            val migrated = encrypt(legacy)
            val editor = prefs.edit().remove(LEGACY_KEY)
            if (migrated != null) editor.putString(KEY_API_ENC, migrated)
            editor.apply()
            return legacy
        }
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

        /** Tests only. Never set to true in app code; release builds always require https. */
        @Volatile
        var allowInsecureForTests: Boolean = false
        const val PREFS = "openhands_settings"
        private const val KEY_BASE = "base_url"
        private const val KEY_API_ENC = "api_key_enc"
        private const val LEGACY_KEY = "api_key"
        private const val KEY_SECURE = "secure_screen"
        private const val KEY_BIOMETRIC = "biometric_lock"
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
    }
}

private const val KEY_DRAFTS = "drafts"

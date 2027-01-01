package dev.rollinkxx.openhands.data

import org.json.JSONArray
import org.json.JSONObject

/** One saved account/server entry. The key is stored encrypted, or null when Keystore failed. */
data class StoredAccount(
    val id: String,
    val label: String,
    val baseUrl: String,
    val apiKeyEnc: String?,
)

/** Public view of a saved account; never carries the key. */
data class AccountInfo(
    val id: String,
    val label: String,
    val baseUrl: String,
)

fun StoredAccount.toInfo(): AccountInfo = AccountInfo(id, label, baseUrl)

/** Human label for an account when the user did not give one. */
fun accountLabelFor(user: UserAccount?, baseUrl: String): String {
    val name = user?.email?.takeIf { it.isNotBlank() }
        ?: user?.gitName?.takeIf { it.isNotBlank() }
    if (name != null) return name
    return try {
        java.net.URI(baseUrl).host?.removePrefix("www.")?.ifBlank { null } ?: baseUrl
    } catch (_: Exception) {
        baseUrl
    }
}

fun encodeAccounts(accounts: List<StoredAccount>): String {
    val array = JSONArray()
    for (account in accounts) {
        array.put(
            JSONObject()
                .put("id", account.id)
                .put("label", account.label)
                .put("base_url", account.baseUrl)
                .put("api_key_enc", account.apiKeyEnc ?: JSONObject.NULL),
        )
    }
    return array.toString()
}

fun decodeAccounts(raw: String?): List<StoredAccount> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        val out = ArrayList<StoredAccount>(array.length())
        val seen = HashSet<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val base = obj.optString("base_url")
            if (id.isBlank() || base.isBlank() || !seen.add(id)) continue
            val label = obj.optString("label").ifBlank { base }
            val enc = if (obj.has("api_key_enc") && !obj.isNull("api_key_enc")) obj.optString("api_key_enc") else null
            out.add(StoredAccount(id, label, base, enc))
        }
        out
    } catch (_: Exception) {
        emptyList()
    }
}

const val MAX_SHORTCUTS = 12
const val MAX_SHORTCUT_CHARS = 2_000

/** Starter prompts; users can edit them by deleting and saving their own. */
val DEFAULT_PROMPT_SHORTCUTS: List<String> = listOf(
    "Perbaiki bug ini, jalankan tes, lalu buat PR.",
    "Tinjau perubahan kode dan jelaskan risikonya.",
    "Cari penyebab kegagalan tes lalu perbaiki.",
)

fun normalizeShortcuts(items: List<String>): List<String> {
    val out = ArrayList<String>()
    for (item in items) {
        val text = item.trim().take(MAX_SHORTCUT_CHARS)
        if (text.isNotBlank() && text !in out) out.add(text)
    }
    return out.take(MAX_SHORTCUTS)
}

fun encodeShortcuts(items: List<String>): String = JSONArray(normalizeShortcuts(items)).toString()

/** Returns null when nothing was stored, so the caller can fall back to the starter list. */
fun decodeShortcuts(raw: String?): List<String>? {
    if (raw == null) return null
    return try {
        val array = JSONArray(raw)
        val out = ArrayList<String>()
        for (i in 0 until array.length()) {
            val text = array.optString(i)
            if (text.isNotBlank()) out.add(text)
        }
        normalizeShortcuts(out)
    } catch (_: Exception) {
        null
    }
}

/** Last choices of the new-conversation screen, remembered per account. */
data class NewConversationDefaults(
    val repository: String = "",
    val branch: String = "",
    val llmProfileId: String? = null,
    val agentProfileId: String? = null,
    val llmModel: String? = null,
    val sandboxSpecId: String? = null,
    val budget: String = "",
)

fun encodeNewConversationDefaults(value: NewConversationDefaults): String =
    JSONObject()
        .put("repository", value.repository)
        .put("branch", value.branch)
        .put("llm_profile_id", value.llmProfileId ?: JSONObject.NULL)
        .put("agent_profile_id", value.agentProfileId ?: JSONObject.NULL)
        .put("llm_model", value.llmModel ?: JSONObject.NULL)
        .put("sandbox_spec_id", value.sandboxSpecId ?: JSONObject.NULL)
        .put("budget", value.budget)
        .toString()

fun decodeNewConversationDefaults(raw: String?): NewConversationDefaults {
    if (raw.isNullOrBlank()) return NewConversationDefaults()
    return try {
        val obj = JSONObject(raw)
        fun textOrNull(key: String): String? =
            if (obj.has(key) && !obj.isNull(key)) obj.optString(key).ifBlank { null } else null
        NewConversationDefaults(
            repository = obj.optString("repository"),
            branch = obj.optString("branch"),
            llmProfileId = textOrNull("llm_profile_id"),
            agentProfileId = textOrNull("agent_profile_id"),
            llmModel = textOrNull("llm_model"),
            sandboxSpecId = textOrNull("sandbox_spec_id"),
            budget = obj.optString("budget"),
        )
    } catch (_: Exception) {
        NewConversationDefaults()
    }
}

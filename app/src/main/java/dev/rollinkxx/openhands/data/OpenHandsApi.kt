package dev.rollinkxx.openhands.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiException(val statusCode: Int, message: String) : Exception(message)

data class UserAccount(val email: String?, val gitName: String?)

data class DailyQuota(
    val dailyLimit: Int?,
    val usedToday: Int,
    val remaining: Int?,
    val resetAt: String?,
)

data class PullRequestRef(val number: Int, val repository: String?)

data class AcpModel(val id: String, val name: String?)

data class ConversationRepo(val repository: String, val branch: String?, val folder: String, val primary: Boolean)

data class ConversationSummary(
    val id: String,
    val title: String?,
    val repository: String?,
    val branch: String?,
    val sandboxId: String?,
    val sandboxStatus: String,
    val executionStatus: String?,
    val updatedAt: String,
    val createdAt: String = "",
    val llmModel: String? = null,
    val cost: Double = 0.0,
    val tokens: Int = 0,
    val maxBudget: Double? = null,
    val pullRequests: List<PullRequestRef> = emptyList(),
    val tags: Map<String, String> = emptyMap(),
    val acpModels: List<AcpModel> = emptyList(),
    val repositories: List<ConversationRepo> = emptyList(),
    val conversationUiUrl: String? = null,
    /** Agent server base for the direct WebSocket stream, e.g. https://host/api/conversations/{id}. */
    val conversationUrl: String? = null,
    /** One-time session key for the agent server (header/WebSocket auth, never put in a URL). */
    val sessionApiKey: String? = null,
)

val ConversationSummary.repoFolder: String?
    get() = repositories.firstOrNull { it.primary }?.folder ?: repositories.firstOrNull()?.folder

data class SandboxSpec(val id: String, val name: String?)

data class SuggestedTask(
    val gitProvider: String,
    val repo: String,
    val taskType: String,
    val issueNumber: Int,
    val title: String,
)

data class RepositoryItem(val fullName: String, val mainBranch: String?)

data class BranchItem(val name: String)

data class OrgInfo(val id: String, val name: String, val credits: Double? = null)

data class OrgUsage(
    val totalSpend: Double,
    val previousSpend: Double,
    val dailySpend: List<Pair<String, Double>>,
    val recent: List<Triple<String, String?, Double>>,
)

data class BudgetInfo(val enabled: Boolean, val monthlyLimit: Double?, val currentSpend: Double?)

data class ReleaseInfo(val appVersion: String, val sdkVersion: String)

data class ApiKeyItem(val id: Int, val name: String?, val createdAt: String, val lastUsedAt: String?)

data class ModelInfo(val provider: String?, val name: String)

data class SandboxItem(val id: String, val status: String, val createdAt: String)

data class AuditEvent(val occurredAt: String, val action: String, val actor: String?, val outcome: String?)

data class CreatedApiKey(val id: Int, val name: String?, val key: String)

val ConversationSummary.isActive: Boolean
    get() = sandboxStatus.equals("RUNNING", ignoreCase = true) && executionStatus.equals("running", ignoreCase = true)

data class ConversationPage(
    val items: List<ConversationSummary>,
    val nextPageId: String?,
)

data class EventPage(
    val items: List<JSONObject>,
    val nextPageId: String?,
)

data class StartTask(
    val id: String,
    val status: String,
    val appConversationId: String?,
    val detail: String?,
)

data class SendMessageResult(
    val success: Boolean,
    val sandboxStatus: String?,
    val message: String?,
)

data class PendingMessage(
    val id: String,
    val queued: Boolean,
    val position: Int,
)

data class GitChange(val path: String, val status: String)

data class GitDiff(
    val modified: String,
    val original: String,
    val diff: String,
)

data class PlanArtifact(
    val path: String,
    val exists: Boolean,
    val content: String,
)

data class AgentProfile(val id: String?, val name: String, val agentKind: String)

data class LlmProfileOption(val id: String, val name: String, val model: String?)

data class LaunchOptions(
    val llmProfiles: List<LlmProfileOption>,
    val secretNames: List<String>,
)

data class ProfileInfo(val name: String, val model: String?)

data class SkillInfo(val name: String, val description: String?, val type: String?)

data class ApiKeyInfo(val id: Int, val name: String?, val authType: String?)

data class SecretInfo(val id: String, val name: String, val description: String?)

data class GitInfo(val login: String?, val name: String?, val email: String?, val avatarUrl: String?)

data class StartOptions(
    val llmModel: String? = null,
    val llmProfile: String? = null,
    val agentProfileId: String? = null,
    val maxBudget: Double? = null,
    val tags: Map<String, String> = emptyMap(),
    val disabledSkills: List<String> = emptyList(),
    val secretNames: List<String> = emptyList(),
    val sandboxSpecId: String? = null,
    val suggestedTask: SuggestedTask? = null,
    // Reuse an existing conversation's sandbox: together with sandboxWorkspace
    // ("new" or "same") it creates a fresh conversation in that sandbox.
    val sandboxId: String? = null,
    val sourceConversationId: String? = null,
    val sandboxWorkspace: String? = null,
)

/**
 * Client for the OpenHands Cloud API V1 app server.
 * Auth: Authorization: Bearer <api key>.
 */
class OpenHandsApi(baseUrl: String, private val apiKey: String) {

    private val root = baseUrl.trim().trimEnd('/')

    private fun request(method: String, path: String, body: JSONObject? = null): String {
        val conn = (URL(root + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) {
            throw ApiException(code, extractError(text).ifBlank { "HTTP $code" })
        }
        return text
    }

    private fun extractError(text: String): String {
        if (text.isBlank()) return ""
        return try {
            val json = JSONObject(text)
            when (val detail = json.opt("detail")) {
                is String -> detail
                is JSONArray -> {
                    val first = detail.optJSONObject(0)
                    first?.optString("msg").orEmpty()
                }
                else -> json.optString("error").ifBlank { json.optString("message") }
            }
        } catch (_: Exception) {
            text.take(300)
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun query(vararg pairs: Pair<String, String?>): String {
        val parts = pairs.mapNotNull { (key, value) ->
            if (value.isNullOrBlank()) null else "$key=${enc(value)}"
        }
        return if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    }

    suspend fun usersMe(): UserAccount = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/users/me"))
        UserAccount(
            email = json.optStringOrNull("email"),
            gitName = json.optStringOrNull("git_user_name"),
        )
    }

    suspend fun searchConversations(
        query: String? = null,
        tag: String? = null,
        pageId: String? = null,
        limit: Int = 30,
    ): ConversationPage = withContext(Dispatchers.IO) {
        val trimmedQuery = query?.trim()?.ifEmpty { null }
        val text = request(
            "GET",
            "/api/v1/app-conversations/search" + query(
                "title__contains" to trimmedQuery,
                "message__contains" to trimmedQuery,
                "tags__contains" to tag?.trim()?.ifEmpty { null },
                "page_id" to pageId,
                "limit" to limit.toString(),
            ),
        )
        val json = JSONObject(text)
        val items = json.optJSONArray("items") ?: JSONArray()
        val list = ArrayList<ConversationSummary>(items.length())
        for (i in 0 until items.length()) {
            items.optJSONObject(i)?.let { list.add(parseConversation(it)) }
        }
        ConversationPage(list, json.optStringOrNull("next_page_id"))
    }

    suspend fun listConversations(limit: Int = 50): List<ConversationSummary> =
        searchConversations(limit = limit).items

    suspend fun countConversations(query: String? = null, tag: String? = null): Int =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/app-conversations/count" + query(
                    "title__contains" to query?.trim()?.ifEmpty { null },
                    "message__contains" to query?.trim()?.ifEmpty { null },
                    "tags__contains" to tag?.trim()?.ifEmpty { null },
                ),
            )
            text.trim().toIntOrNull() ?: 0
        }

    suspend fun getConversation(id: String): ConversationSummary? = withContext(Dispatchers.IO) {
        val text = request("GET", "/api/v1/app-conversations?ids=${enc(id)}")
        val array = JSONArray(text)
        array.optJSONObject(0)?.let { parseConversation(it) }
    }

    suspend fun updateConversation(
        id: String,
        title: String? = null,
        tags: Map<String, String?>? = null,
    ): ConversationSummary = withContext(Dispatchers.IO) {
        val body = JSONObject()
        if (title != null) body.put("title", title)
        if (tags != null) {
            val obj = JSONObject()
            for ((key, value) in tags) {
                if (value == null) obj.put(key, JSONObject.NULL) else obj.put(key, value)
            }
            body.put("tags", obj)
        }
        val json = JSONObject(request("PATCH", "/api/v1/app-conversations/${enc(id)}", body))
        parseConversation(json)
    }

    suspend fun deleteConversation(id: String): Unit = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/app-conversations/${enc(id)}")
        Unit
    }

    suspend fun startConversation(
        prompt: String,
        repository: String?,
        branch: String?,
        title: String?,
        options: StartOptions = StartOptions(),
    ): StartTask = withContext(Dispatchers.IO) {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
        val initialMessage = JSONObject()
            .put("role", "user")
            .put("content", content)
            .put("run", true)
        val body = JSONObject().put("initial_message", initialMessage)
        val linkedSource = options.sourceConversationId?.trim()?.ifEmpty { null }
        if (linkedSource == null) {
            if (!repository.isNullOrBlank()) body.put("selected_repository", repository.trim())
            if (!branch.isNullOrBlank()) body.put("selected_branch", branch.trim())
        }
        if (!title.isNullOrBlank()) body.put("title", title.trim())
        if (!options.llmModel.isNullOrBlank()) body.put("llm_model", options.llmModel.trim())
        if (!options.llmProfile.isNullOrBlank()) body.put("llm_profile", options.llmProfile.trim())
        if (!options.agentProfileId.isNullOrBlank()) body.put("agent_profile_id", options.agentProfileId.trim())
        options.maxBudget?.let { body.put("max_budget_per_run", it) }
        if (linkedSource == null) {
            if (!options.sandboxSpecId.isNullOrBlank()) body.put("sandbox_spec_id", options.sandboxSpecId.trim())
            options.suggestedTask?.let { task ->
                body.put(
                    "suggested_task",
                    JSONObject()
                        .put("git_provider", task.gitProvider)
                        .put("repo", task.repo)
                        .put("task_type", task.taskType)
                        .put("issue_number", task.issueNumber)
                        .put("title", task.title),
                )
            }
            if (!options.sandboxId.isNullOrBlank()) body.put("sandbox_id", options.sandboxId.trim())
        } else {
            // source_conversation_id and sandbox_workspace must always be sent together.
            // The server inherits the sandbox and repositories from the source conversation.
            body.put("source_conversation_id", linkedSource)
            val workspace = options.sandboxWorkspace?.trim()?.lowercase()
            body.put("sandbox_workspace", if (workspace == "same") "same" else "new")
            if (!options.sandboxId.isNullOrBlank()) body.put("sandbox_id", options.sandboxId.trim())
        }
        if (options.disabledSkills.isNotEmpty()) {
            body.put("disabled_skills", JSONArray(options.disabledSkills))
        }
        if (options.tags.isNotEmpty()) {
            val tags = JSONObject()
            for ((key, value) in options.tags) tags.put(key, value)
            body.put("tags", tags)
        }
        val json = JSONObject(request("POST", "/api/v1/app-conversations", body))
        parseStartTask(json)
    }

    suspend fun getStartTask(id: String): StartTask? = withContext(Dispatchers.IO) {
        val text = request("GET", "/api/v1/app-conversations/start-tasks?ids=${enc(id)}")
        val trimmed = text.trim()
        val obj = when {
            trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
            trimmed.startsWith("{") -> JSONObject(trimmed)
            else -> null
        }
        obj?.let { parseStartTask(it) }
    }

    /**
     * Latest events first from the API, returned oldest first.
     * Pass [beforeTimestamp] (ISO time of the oldest event already loaded) to load older events.
     */
    suspend fun searchEvents(
        conversationId: String,
        limit: Int = 100,
        beforeTimestamp: String? = null,
        kinds: List<String>? = null,
    ): EventPage = withContext(Dispatchers.IO) {
        val text = request(
            "GET",
            "/api/v1/conversation/${enc(conversationId)}/events/search" + query(
                "limit" to limit.toString(),
                "sort_order" to "TIMESTAMP_DESC",
                "timestamp__lt" to beforeTimestamp,
                "kind__eq" to kinds?.firstOrNull(),
            ),
        )
        val json = JSONObject(text)
        val items = json.optJSONArray("items") ?: JSONArray()
        val list = ArrayList<JSONObject>(items.length())
        for (i in 0 until items.length()) {
            items.optJSONObject(i)?.let { list.add(it) }
        }
        list.reverse()
        EventPage(list, json.optStringOrNull("next_page_id"))
    }

    suspend fun queuePendingMessage(conversationId: String, text: String): PendingMessage =
        withContext(Dispatchers.IO) {
            val content = JSONArray().put(JSONObject().put("type", "text").put("text", text))
            val body = JSONObject()
                .put("role", "user")
                .put("content", content)
                .put("run", true)
            val json = JSONObject(
                request("POST", "/api/v1/conversations/${enc(conversationId)}/pending-messages", body),
            )
            PendingMessage(
                id = json.optString("id"),
                queued = json.optBoolean("queued", false),
                position = json.optInt("position", 0),
            )
        }

    suspend fun sendMessage(
        conversationId: String,
        text: String,
        imageUrls: List<String> = emptyList(),
    ): SendMessageResult =
        withContext(Dispatchers.IO) {
            val content = JSONArray().put(JSONObject().put("type", "text").put("text", text))
            if (imageUrls.isNotEmpty()) {
                content.put(
                    JSONObject()
                        .put("type", "image")
                        .put("image_urls", JSONArray(imageUrls)),
                )
            }
            val body = JSONObject()
                .put("role", "user")
                .put("content", content)
                .put("run", true)
            val json = JSONObject(
                request("POST", "/api/v1/app-conversations/${enc(conversationId)}/send-message", body),
            )
            SendMessageResult(
                success = json.optBoolean("success", false),
                sandboxStatus = json.optStringOrNull("sandbox_status"),
                message = json.optStringOrNull("message"),
            )
        }

    suspend fun resumeSandbox(sandboxId: String): Unit = withContext(Dispatchers.IO) {
        request("POST", "/api/v1/sandboxes/${enc(sandboxId)}/resume")
        Unit
    }

    suspend fun pauseSandbox(sandboxId: String): Unit = withContext(Dispatchers.IO) {
        request("POST", "/api/v1/sandboxes/${enc(sandboxId)}/pause")
        Unit
    }

    suspend fun deleteSandbox(sandboxId: String): Unit = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/sandboxes/${enc(sandboxId)}")
        Unit
    }

    suspend fun listFiles(conversationId: String, path: String? = null, repository: String? = null): List<String> =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/app-conversations/${enc(conversationId)}/files" + query(
                    "path" to path,
                    "repository" to repository,
                ),
            )
            val trimmed = text.trim()
            val array = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("files") ?: obj.optJSONArray("items") ?: obj.optJSONArray("paths") ?: JSONArray()
                }
                else -> JSONArray()
            }
            val out = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                val v = array.opt(i)
                when (v) {
                    is String -> if (v.isNotBlank()) out.add(v)
                    is JSONObject -> {
                        val p = v.optString("path").ifBlank { v.optString("file_path") }.ifBlank { v.optString("name") }
                        if (p.isNotBlank()) out.add(p)
                    }
                }
            }
            out
        }

    suspend fun getFile(conversationId: String, filePath: String, repository: String? = null): String =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/app-conversations/${enc(conversationId)}/file" + query(
                    "file_path" to filePath,
                    "repository" to repository,
                ),
            )
            val trimmed = text.trim()
            when {
                trimmed.startsWith("\"") -> try { JSONTokener(trimmed).nextValue().toString() } catch (_: Exception) { trimmed }
                trimmed.startsWith("{") -> try {
                    val obj = JSONObject(trimmed)
                    obj.optString("content").ifBlank { obj.optString("file_content") }.ifBlank { obj.optString("text") }.ifBlank { trimmed }
                } catch (_: Exception) { trimmed }
                else -> trimmed
            }
        }

    suspend fun getGitChanges(conversationId: String, repository: String? = null): List<GitChange> =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/app-conversations/${enc(conversationId)}/git/changes" + query("repository" to repository),
            )
            val trimmed = text.trim()
            val array = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("changes") ?: obj.optJSONArray("files") ?: obj.optJSONArray("items") ?: JSONArray()
                }
                else -> JSONArray()
            }
            val out = ArrayList<GitChange>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val path = obj.optString("path").ifBlank { obj.optString("file_path") }.ifBlank { obj.optString("name") }
                if (path.isNotBlank()) {
                    val status = obj.optString("status").ifBlank { obj.optString("change_type") }.ifBlank { "M" }
                    out.add(GitChange(path, status))
                }
            }
            out
        }

    suspend fun getGitDiff(conversationId: String, path: String, repository: String? = null): GitDiff =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/app-conversations/${enc(conversationId)}/git/diff" + query(
                    "path" to path,
                    "repository" to repository,
                ),
            )
            val json = if (text.trim().startsWith("{")) JSONObject(text.trim()) else JSONObject()
            GitDiff(
                modified = json.optString("modified").ifBlank { json.optString("new_content") }.ifBlank { json.optString("content") },
                original = json.optString("original").ifBlank { json.optString("old_content") },
                diff = json.optString("diff").ifBlank { json.optString("patch") },
            )
        }

    suspend fun getPlan(conversationId: String): PlanArtifact = withContext(Dispatchers.IO) {
        val text = request(
                "GET",
                "/api/v1/app-conversations/${enc(conversationId)}/plan",
            )
            val trimmed = text.trim()
            val json = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONObject()
            PlanArtifact(
                path = json.optString("path").ifBlank { json.optString("file_path") },
                exists = json.optBoolean("exists", json.has("content") || json.has("plan")),
                content = json.optString("content").ifBlank { json.optString("plan") }.ifBlank { json.optString("text") },
            )
    }

    suspend fun listAgentProfiles(): List<AgentProfile> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/agent-profiles"))
        val array = json.optJSONArray("profiles") ?: JSONArray()
        val out = ArrayList<AgentProfile>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            if (name.isNotBlank()) {
                out.add(AgentProfile(obj.optStringOrNull("id"), name, obj.optString("agent_kind", "openhands")))
            }
        }
        out
    }

    suspend fun getLaunchOptions(): LaunchOptions = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/agent-profiles/launch-options"))
        val profiles = ArrayList<LlmProfileOption>()
        val lp = json.optJSONArray("llm_profiles") ?: JSONArray()
        for (i in 0 until lp.length()) {
            val obj = lp.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isNotBlank()) profiles.add(LlmProfileOption(id, obj.optString("name", id), obj.optStringOrNull("model")))
        }
        val secrets = ArrayList<String>()
        val sp = json.optJSONArray("secrets") ?: JSONArray()
        for (i in 0 until sp.length()) {
            val obj = sp.optJSONObject(i) ?: continue
            val name = obj.optString("name").ifBlank { obj.optString("id") }
            if (name.isNotBlank()) secrets.add(name)
        }
        LaunchOptions(profiles, secrets)
    }

    suspend fun listProfiles(): List<ProfileInfo> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/settings/profiles"))
        val array = json.optJSONArray("profiles") ?: JSONArray()
        val out = ArrayList<ProfileInfo>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            if (name.isNotBlank()) out.add(ProfileInfo(name, obj.optStringOrNull("model")))
        }
        out
    }

    suspend fun getGitInfo(): GitInfo = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/users/git-info"))
        GitInfo(
            login = json.optStringOrNull("login"),
            name = json.optStringOrNull("name"),
            email = json.optStringOrNull("email"),
            avatarUrl = json.optStringOrNull("avatar_url"),
        )
    }

    suspend fun getGitOrganizations(): List<String> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/users/git-organizations"))
        val array = json.optJSONArray("organizations") ?: JSONArray()
        val out = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val org = array.optString(i)
            if (org.isNotBlank()) out.add(org)
        }
        out
    }

    suspend fun searchSkills(limit: Int = 100): List<SkillInfo> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/skills/search?limit=$limit"))
        val array = json.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<SkillInfo>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            if (name.isNotBlank()) {
                out.add(SkillInfo(name, obj.optStringOrNull("description"), obj.optStringOrNull("type")))
            }
        }
        out
    }

    suspend fun getCredits(): String? = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/billing/credits"))
        json.optStringOrNull("credits")
    }

    suspend fun getQuotaStatus(): DailyQuota = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/quota/status"))
        DailyQuota(
            dailyLimit = json.optIntOrNull("daily_limit"),
            usedToday = json.optInt("used_today", 0),
            remaining = json.optIntOrNull("remaining"),
            resetAt = json.optStringOrNull("reset_at"),
        )
    }

    suspend fun getCurrentKey(): ApiKeyInfo = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/keys/current"))
        ApiKeyInfo(
            id = json.optInt("id"),
            name = json.optStringOrNull("name"),
            authType = json.optStringOrNull("auth_type"),
        )
    }

    suspend fun searchSecrets(): List<SecretInfo> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/secrets/search?limit=100"))
        val array = json.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<SecretInfo>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            if (name.isNotBlank()) {
                out.add(
                    SecretInfo(
                        id = obj.optString("id").ifBlank { name },
                        name = name,
                        description = obj.optStringOrNull("description"),
                    ),
                )
            }
        }
        out
    }

    suspend fun createSecret(name: String, value: String, description: String? = null): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("name", name.trim())
                .put("value", value)
                .put("scope", "personal")
                .put("system_managed", false)
                .put("delivery", "direct")
                .put("proxy_hosts", JSONArray())
            if (!description.isNullOrBlank()) body.put("description", description.trim())
            request("POST", "/api/v1/secrets", body)
            Unit
        }

    suspend fun deleteSecret(secretId: String): Unit = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/secrets/${enc(secretId)}")
        Unit
    }

    suspend fun addConversationSecrets(conversationId: String, secretNames: List<String>): Unit =
        withContext(Dispatchers.IO) {
            if (secretNames.isEmpty()) return@withContext
            val body = JSONObject()
                .put("secret_names", JSONArray(secretNames))
                .put("secrets", JSONObject())
            request("POST", "/api/v1/app-conversations/${enc(conversationId)}/secrets", body)
            Unit
        }

    suspend fun exportConversation(conversationId: String): String = withContext(Dispatchers.IO) {
        request("GET", "/api/v1/app-conversations/${enc(conversationId)}/download")
    }

    suspend fun switchModel(conversationId: String, model: String): Unit = withContext(Dispatchers.IO) {
        request(
            "POST",
            "/api/v1/app-conversations/${enc(conversationId)}/switch_acp_model",
            JSONObject().put("model", model),
        )
        Unit
    }

    suspend fun switchProfile(conversationId: String, profileName: String): Unit = withContext(Dispatchers.IO) {
        request(
            "POST",
            "/api/v1/app-conversations/${enc(conversationId)}/switch_profile",
            JSONObject().put("profile_name", profileName),
        )
        Unit
    }

    suspend fun switchEffort(conversationId: String, effort: String): Unit = withContext(Dispatchers.IO) {
        request(
            "POST",
            "/api/v1/app-conversations/${enc(conversationId)}/switch_acp_effort",
            JSONObject().put("effort", effort),
        )
        Unit
    }

    suspend fun searchRepositories(provider: String = "github", search: String? = null): List<RepositoryItem> =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/git/repositories/search" + query(
                    "provider" to provider,
                    "query" to search?.trim()?.ifEmpty { null },
                    "limit" to "30",
                ),
            )
            val array = JSONObject(text).optJSONArray("items") ?: JSONArray()
            val out = ArrayList<RepositoryItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("full_name")
                if (name.isNotBlank()) out.add(RepositoryItem(name, obj.optStringOrNull("main_branch")))
            }
            out
        }

    suspend fun searchBranches(provider: String, repository: String, search: String? = null): List<BranchItem> =
        withContext(Dispatchers.IO) {
            val text = request(
                "GET",
                "/api/v1/git/branches/search" + query(
                    "provider" to provider,
                    "repository" to repository,
                    "query" to (search?.trim().orEmpty()),
                    "limit" to "30",
                ),
            )
            val array = JSONObject(text).optJSONArray("items") ?: JSONArray()
            val out = ArrayList<BranchItem>()
            for (i in 0 until array.length()) {
                val name = array.optJSONObject(i)?.optString("name").orEmpty()
                if (name.isNotBlank()) out.add(BranchItem(name))
            }
            out
        }

    suspend fun searchSuggestedTasks(): List<SuggestedTask> = withContext(Dispatchers.IO) {
        val text = request("GET", "/api/v1/git/suggested-tasks/search?limit=20")
        val array = JSONObject(text).optJSONArray("items") ?: JSONArray()
        val out = ArrayList<SuggestedTask>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val repo = obj.optString("repo")
            val title = obj.optString("title")
            if (repo.isBlank()) continue
            out.add(
                SuggestedTask(
                    gitProvider = obj.optString("git_provider", "github"),
                    repo = repo,
                    taskType = obj.optString("task_type"),
                    issueNumber = obj.optInt("issue_number"),
                    title = title,
                ),
            )
        }
        out
    }

    suspend fun searchSandboxSpecs(): List<SandboxSpec> = withContext(Dispatchers.IO) {
        val text = request("GET", "/api/v1/sandbox-specs/search?limit=50")
        val array = JSONObject(text).optJSONArray("items") ?: JSONArray()
        val out = ArrayList<SandboxSpec>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isNotBlank()) out.add(SandboxSpec(id, obj.optStringOrNull("name")))
        }
        out
    }

    suspend fun searchModels(search: String? = null): List<ModelInfo> = withContext(Dispatchers.IO) {
        val text = request(
            "GET",
            "/api/v1/config/models/search" + query(
                "limit" to "50",
                "query" to search?.trim()?.ifEmpty { null },
            ),
        )
        val array = JSONObject(text).optJSONArray("items") ?: JSONArray()
        val out = ArrayList<ModelInfo>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name")
            if (name.isNotBlank()) out.add(ModelInfo(obj.optStringOrNull("provider"), name))
        }
        out
    }

    suspend fun updateSecret(secretId: String, name: String, description: String?): Unit =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("name", name.trim())
                .put("scope", "personal")
                .put("system_managed", false)
                .put("delivery", "direct")
                .put("proxy_hosts", JSONArray())
            if (!description.isNullOrBlank()) body.put("description", description.trim()) else body.put("description", JSONObject.NULL)
            request("PUT", "/api/v1/secrets/${enc(secretId)}", body)
            Unit
        }

    suspend fun listOrganizations(): Pair<List<OrgInfo>, String?> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/organizations?limit=50"))
        val array = json.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<OrgInfo>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isNotBlank()) {
                out.add(
                    OrgInfo(
                        id = id,
                        name = obj.optString("name", id),
                        credits = if (obj.has("credits") && !obj.isNull("credits")) obj.optDouble("credits") else null,
                    ),
                )
            }
        }
        out to json.optStringOrNull("current_org_id")
    }

    suspend fun switchOrganization(orgId: String): Unit = withContext(Dispatchers.IO) {
        request("POST", "/api/organizations/${enc(orgId)}/switch")
        Unit
    }

    suspend fun getMyUsage(orgId: String): OrgUsage = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/organizations/${enc(orgId)}/conversations/my-usage"))
        val daily = ArrayList<Pair<String, Double>>()
        json.optJSONArray("daily_spend")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                daily.add((obj.optString("date") to obj.optDouble("cost", 0.0)))
            }
        }
        val recent = ArrayList<Triple<String, String?, Double>>()
        json.optJSONArray("recent_usage")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                recent.add(Triple(obj.optString("conversation_id"), obj.optStringOrNull("title"), obj.optDouble("accumulated_cost", 0.0)))
            }
        }
        OrgUsage(
            totalSpend = json.optDouble("total_spend", 0.0),
            previousSpend = json.optDouble("previous_period_spend", 0.0),
            dailySpend = daily,
            recent = recent,
        )
    }

    suspend fun getMyBudget(orgId: String): BudgetInfo = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/organizations/${enc(orgId)}/budgets/me?include_spend=true"))
        BudgetInfo(
            enabled = json.optBoolean("enabled", false),
            monthlyLimit = if (json.has("monthly_limit") && !json.isNull("monthly_limit")) json.optDouble("monthly_limit") else null,
            currentSpend = if (json.has("current_spend") && !json.isNull("current_spend")) json.optDouble("current_spend") else null,
        )
    }

    suspend fun stopOrgConversation(orgId: String, conversationId: String): Unit = withContext(Dispatchers.IO) {
        request("POST", "/api/organizations/${enc(orgId)}/conversations/${enc(conversationId)}/stop")
        Unit
    }

    suspend fun listAuditEvents(orgId: String, limit: Int = 10): List<AuditEvent> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/organizations/${enc(orgId)}/audit-events?limit=$limit"))
        val array = json.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<AuditEvent>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            out.add(
                AuditEvent(
                    occurredAt = obj.optString("occurred_at"),
                    action = obj.optString("action"),
                    actor = obj.optStringOrNull("actor_email"),
                    outcome = obj.optStringOrNull("outcome"),
                ),
            )
        }
        out
    }

    suspend fun exportOrgConversationsCsv(orgId: String): String = withContext(Dispatchers.IO) {
        request("GET", "/api/organizations/${enc(orgId)}/conversations/export")
    }

    suspend fun getReleaseInfo(): ReleaseInfo = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/release"))
        ReleaseInfo(json.optString("app_version"), json.optString("sdk_version"))
    }

    suspend fun listApiKeys(): List<ApiKeyItem> = withContext(Dispatchers.IO) {
        val array = JSONArray(request("GET", "/api/keys"))
        val out = ArrayList<ApiKeyItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            out.add(
                ApiKeyItem(
                    id = obj.optInt("id"),
                    name = obj.optStringOrNull("name"),
                    createdAt = obj.optString("created_at"),
                    lastUsedAt = obj.optStringOrNull("last_used_at"),
                ),
            )
        }
        out
    }

    suspend fun createApiKey(name: String): CreatedApiKey = withContext(Dispatchers.IO) {
        val json = JSONObject(
            request("POST", "/api/keys", JSONObject().put("name", name.trim().ifEmpty { "OpenHands Android" })),
        )
        CreatedApiKey(json.optInt("id"), json.optStringOrNull("name"), json.optString("key"))
    }

    suspend fun deleteApiKey(keyId: Int): Unit = withContext(Dispatchers.IO) {
        request("DELETE", "/api/keys/$keyId")
        Unit
    }

    suspend fun listSandboxes(limit: Int = 30): List<SandboxItem> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/sandboxes/search?limit=$limit"))
        val array = json.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<SandboxItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isNotBlank()) out.add(SandboxItem(id, obj.optString("status"), obj.optString("created_at")))
        }
        out
    }

    suspend fun deleteProfile(name: String): Unit = withContext(Dispatchers.IO) {
        request("DELETE", "/api/v1/settings/profiles/${enc(name)}")
        Unit
    }

    suspend fun saveProfile(name: String): Unit = withContext(Dispatchers.IO) {
        request("POST", "/api/v1/settings/profiles/${enc(name)}", JSONObject())
        Unit
    }

    private fun parseConversation(json: JSONObject): ConversationSummary {
        val prs = ArrayList<PullRequestRef>()
        val prArray = json.optJSONArray("pull_requests")
        if (prArray != null) {
            for (i in 0 until prArray.length()) {
                val pr = prArray.optJSONObject(i) ?: continue
                prs.add(PullRequestRef(pr.optInt("number"), pr.optStringOrNull("repository")))
            }
        }
        val tags = LinkedHashMap<String, String>()
        json.optJSONObject("tags")?.let { obj ->
            for (key in obj.keys()) {
                val value = obj.optString(key)
                if (value.isNotBlank()) tags[key] = value
            }
        }
        val repos = ArrayList<ConversationRepo>()
        json.optJSONArray("repositories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                val folder = r.optString("folder")
                if (folder.isNotBlank()) {
                    repos.add(
                        ConversationRepo(
                            repository = r.optString("repository"),
                            branch = r.optStringOrNull("branch"),
                            folder = folder,
                            primary = r.optBoolean("primary", false),
                        ),
                    )
                }
            }
        }
        val models = ArrayList<AcpModel>()
        val modelArray = json.optJSONArray("acp_available_models")
        if (modelArray != null) {
            for (i in 0 until modelArray.length()) {
                val m = modelArray.optJSONObject(i) ?: continue
                val id = m.optString("model_id")
                if (id.isNotBlank()) models.add(AcpModel(id, m.optStringOrNull("name")))
            }
        }
        val metrics = json.optJSONObject("metrics")
        val usage = metrics?.optJSONObject("accumulated_token_usage")
        val tokens = if (usage == null) {
            0
        } else {
            usage.optInt("prompt_tokens") + usage.optInt("completion_tokens")
        }
        return ConversationSummary(
            id = json.optString("id"),
            title = json.optStringOrNull("title"),
            repository = json.optStringOrNull("selected_repository")
                ?: json.optStringOrNull("repository")
                ?: json.optStringOrNull("repo")
                ?: json.optStringOrNull("selected_repo"),
            branch = json.optStringOrNull("selected_branch")
                ?: json.optStringOrNull("branch"),
            sandboxId = json.optStringOrNull("sandbox_id"),
            sandboxStatus = json.optString("sandbox_status", "MISSING"),
            executionStatus = json.optStringOrNull("execution_status"),
            updatedAt = json.optString("updated_at"),
            createdAt = json.optString("created_at"),
            llmModel = json.optStringOrNull("llm_model"),
            cost = metrics?.optDouble("accumulated_cost", 0.0) ?: 0.0,
            tokens = tokens,
            maxBudget = if (metrics != null && metrics.has("max_budget_per_task") && !metrics.isNull("max_budget_per_task")) {
                metrics.optDouble("max_budget_per_task")
            } else {
                null
            },
            pullRequests = prs,
            tags = tags,
            acpModels = models,
            repositories = repos,
            conversationUiUrl = json.optStringOrNull("conversation_ui_url"),
            conversationUrl = json.optStringOrNull("conversation_url"),
            sessionApiKey = json.optStringOrNull("session_api_key"),
        )
    }

    private fun parseStartTask(json: JSONObject): StartTask = StartTask(
        id = json.optString("id"),
        status = json.optString("status", "WORKING"),
        appConversationId = json.optStringOrNull("app_conversation_id"),
        detail = json.optStringOrNull("detail"),
    )
}

private fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = optString(key)
    return value.ifBlank { null }
}

private fun JSONObject.optIntOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return optInt(key)
}
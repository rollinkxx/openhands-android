package dev.rollinkxx.openhands.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiException(val statusCode: Int, message: String) : Exception(message)

data class UserAccount(val email: String?, val gitName: String?)

data class ConversationSummary(
    val id: String,
    val title: String?,
    val repository: String?,
    val branch: String?,
    val sandboxId: String?,
    val sandboxStatus: String,
    val executionStatus: String?,
    val updatedAt: String,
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

    suspend fun usersMe(): UserAccount = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/users/me"))
        UserAccount(
            email = json.optStringOrNull("email"),
            gitName = json.optStringOrNull("git_user_name"),
        )
    }

    suspend fun listConversations(limit: Int = 50): List<ConversationSummary> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "/api/v1/app-conversations/search?limit=$limit"))
        parseConversationPage(json)
    }

    suspend fun getConversation(id: String): ConversationSummary? = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(id, "UTF-8")
        val text = request("GET", "/api/v1/app-conversations?ids=$encoded")
        val array = JSONArray(text)
        array.optJSONObject(0)?.let { parseConversation(it) }
    }

    suspend fun startConversation(
        prompt: String,
        repository: String?,
        branch: String?,
        title: String?,
    ): StartTask = withContext(Dispatchers.IO) {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
        val initialMessage = JSONObject()
            .put("role", "user")
            .put("content", content)
            .put("run", true)
        val body = JSONObject().put("initial_message", initialMessage)
        if (!repository.isNullOrBlank()) body.put("selected_repository", repository.trim())
        if (!branch.isNullOrBlank()) body.put("selected_branch", branch.trim())
        if (!title.isNullOrBlank()) body.put("title", title.trim())
        val json = JSONObject(request("POST", "/api/v1/app-conversations", body))
        parseStartTask(json)
    }

    suspend fun getStartTask(id: String): StartTask? = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(id, "UTF-8")
        val text = request("GET", "/api/v1/app-conversations/start-tasks?ids=$encoded")
        val trimmed = text.trim()
        val obj = when {
            trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
            trimmed.startsWith("{") -> JSONObject(trimmed)
            else -> null
        }
        obj?.let { parseStartTask(it) }
    }

    suspend fun searchEvents(conversationId: String, limit: Int = 100): List<JSONObject> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(conversationId, "UTF-8")
            val text = request(
                "GET",
                "/api/v1/conversation/$encoded/events/search?limit=$limit&sort_order=TIMESTAMP_DESC",
            )
            val items = JSONObject(text).optJSONArray("items") ?: JSONArray()
            val list = ArrayList<JSONObject>(items.length())
            for (i in 0 until items.length()) {
                items.optJSONObject(i)?.let { list.add(it) }
            }
            // API returned newest first; the chat reads oldest first.
            list.reverse()
            list
        }

    suspend fun sendMessage(conversationId: String, text: String): SendMessageResult =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(conversationId, "UTF-8")
            val content = JSONArray().put(JSONObject().put("type", "text").put("text", text))
            val body = JSONObject()
                .put("role", "user")
                .put("content", content)
                .put("run", true)
            val json = JSONObject(
                request("POST", "/api/v1/app-conversations/$encoded/send-message", body),
            )
            SendMessageResult(
                success = json.optBoolean("success", false),
                sandboxStatus = json.optStringOrNull("sandbox_status"),
                message = json.optStringOrNull("message"),
            )
        }

    suspend fun resumeSandbox(sandboxId: String): Unit = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(sandboxId, "UTF-8")
        request("POST", "/api/v1/sandboxes/$encoded/resume")
        Unit
    }

    private fun parseConversationPage(json: JSONObject): List<ConversationSummary> {
        val items = json.optJSONArray("items") ?: return emptyList()
        val result = ArrayList<ConversationSummary>(items.length())
        for (i in 0 until items.length()) {
            items.optJSONObject(i)?.let { result.add(parseConversation(it)) }
        }
        return result
    }

    private fun parseConversation(json: JSONObject): ConversationSummary = ConversationSummary(
        id = json.optString("id"),
        title = json.optStringOrNull("title"),
        repository = json.optStringOrNull("selected_repository"),
        branch = json.optStringOrNull("selected_branch"),
        sandboxId = json.optStringOrNull("sandbox_id"),
        sandboxStatus = json.optString("sandbox_status", "MISSING"),
        executionStatus = json.optStringOrNull("execution_status"),
        updatedAt = json.optString("updated_at"),
    )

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

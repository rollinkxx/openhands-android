package dev.rollinkxx.openhands

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.rollinkxx.openhands.data.SettingsStore
import okhttp3.HttpUrl
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

internal class TestBackend : Dispatcher() {
    val requests = CopyOnWriteArrayList<String>()
    val pendingBodies = CopyOnWriteArrayList<String>()
    val paused = AtomicBoolean(false)
    @Volatile
    var finishedNow = false
    @Volatile
    var lastSearchHadPageId = false

    /**
     * Rows served by the events endpoint instead of the fixed six-row page. A chat needs more rows
     * than one screen before "does it open on the newest message" can be answered at all.
     */
    @Volatile
    var historyRows = 0

    /** Events served in front of [historyRows]; [upsertMessage] replaces one by id. */
    val appendedEvents = CopyOnWriteArrayList<JSONObject>()

    fun setConversationFinished(finished: Boolean) {
        finishedNow = finished
    }

    fun historyText(index: Int): String = "Riwayat $index dari $historyRows."

    /** How many event pages the client has fetched, so a test can tell a poll happened. */
    fun eventsRequests(): Int = requests.count { it.endsWith("/events/search") }

    /** Adds an event, or replaces the one with the same id so a message can grow in place. */
    fun upsertMessage(id: String, role: String, text: String, timestamp: String) {
        val event = messageEvent(id, role, text, timestamp)
        val at = appendedEvents.indexOfFirst { it.optString("id") == id }
        if (at >= 0) appendedEvents[at] = event else appendedEvents.add(event)
    }

    fun json(code: Int, body: String): MockResponse =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    override fun dispatch(request: RecordedRequest): MockResponse {
        val method = request.method.orEmpty()
        val url = request.requestUrl ?: return json(400, """{"detail":"bad url"}""")
        val path = url.encodedPath
        requests.add("$method $path")

        if (method == "POST" && path.endsWith("/pending-messages")) {
            pendingBodies.add(request.body.readUtf8())
            return json(201, """{"id":"pm${pendingBodies.size}","queued":true,"position":${pendingBodies.size}}""")
        }
        if (path == "/api/v1/conversations/conv1/pending-messages") {
            return json(400, """{"detail":"use POST"}""")
        }

        return when {
            method == "GET" && path == "/api/v1/app-conversations/search" -> searchResponse(url)
            method == "GET" && path == "/api/v1/app-conversations/count" -> {
                val title = url.queryParameter("title__contains")
                if (title != null && !"Perbaiki README".contains(title, ignoreCase = true)) json(200, "0")
                else json(200, "42")
            }
            method == "GET" && path == "/api/billing/credits" -> json(200, """{"credits":"0.00"}""")
            method == "GET" && path == "/api/v1/users/me" ->
                json(200, """{"email":"uji@example.com","git_user_name":"rollinkxx"}""")
            method == "GET" && path == "/api/v1/users/git-info" ->
                json(200, """{"login":"rollinkxx","name":"R","email":"uji@example.com","avatar_url":""}""")
            method == "GET" && path == "/api/v1/users/git-organizations" ->
                json(200, """{"provider":"github","organizations":["rollinkxx"]}""")
            method == "GET" && path == "/api/v1/app-conversations" -> {
                val ids = url.queryParameter("ids").orEmpty()
                val body = if (ids == "conv2") conversationJson("conv2", "Riset API", "finished")
                else conversationJson("conv1", "Perbaiki README", if (finishedNow) "finished" else "running")
                json(200, "[$body]")
            }
            method == "GET" && path == "/api/v1/conversation/conv1/events/search" -> eventsResponse(url)
            method == "GET" && path == "/api/v1/app-conversations/conv1/files" ->
                json(200, """["README.md","src/App.kt"]""")
            method == "GET" && path == "/api/v1/app-conversations/conv1/file" -> {
                val filePath = url.queryParameter("file_path").orEmpty()
                val content = if (filePath == "README.md") "# Proyek\nIsi README" else "fun main() {}"
                json(200, JSONObject.quote(content))
            }
            method == "GET" && path == "/api/v1/app-conversations/conv1/git/changes" -> {
                if (paused.get()) pausedResponse() else json(
                    200,
                    """[{"status":"M","path":"src/a.kt"},{"status":"MODIFIED","path":"src/b.kt"},
                        {"status":"A","path":"src/c.kt"},{"status":"ADDED","path":"src/d.kt"},
                        {"status":"D","path":"src/e.kt"},{"status":"M","path":"src/f.kt"}]""",
                )
            }
            method == "GET" && path == "/api/v1/app-conversations/conv1/git/diff" -> {
                if (paused.get()) pausedResponse() else json(
                    200,
                    JSONObject()
                        .put("modified", "fun main() {}")
                        .put("original", "")
                        .put("diff", "@@ -0,0 +1,2 @@\n+fun main() {}\n+// baru")
                        .toString(),
                )
            }
            method == "GET" && path == "/api/v1/app-conversations/conv1/plan" -> json(
                200,
                JSONObject()
                    .put("path", "PLAN.md")
                    .put("exists", true)
                    .put("content", "# Rencana\n- [x] Baca README\n- [ ] Tulis laporan")
                    .toString(),
            )
            method == "GET" && path == "/api/v1/app-conversations/conv1/download" ->
                json(200, """{"conversation":{"id":"conv1"}}""")
            method == "GET" && path == "/api/v1/settings/profiles" ->
                json(200, """{"profiles":[{"name":"default","model":"gpt-5"}],"active_profile":"default"}""")
            method == "GET" && path == "/api/v1/secrets/search" ->
                json(200, """{"items":[{"id":"s1","name":"API_TOKEN","description":"Token uji"}],"next_page_id":null}""")
            method == "GET" && path == "/api/keys/current" ->
                json(200, """{"id":9,"name":"HP","org_id":"o","user_id":"u","auth_type":"api_key"}""")
            method == "GET" && path == "/api/v1/skills/search" ->
                json(200, """{"items":[{"name":"github-actions-docs","type":"repo","source":"x","triggers":[],"description":"Docs"}],"next_page_id":null}""")
            method == "GET" && path == "/api/agent-profiles" ->
                json(200, """{"profiles":[],"active_agent_profile_id":null,"org_default_agent_profile_id":null}""")
            method == "GET" && path == "/api/agent-profiles/launch-options" ->
                json(200, """{"llm_profiles":[],"secrets":[],"mcp_servers":[],"capabilities":{}}""")
            method == "POST" && path == "/api/v1/app-conversations/conv1/send-message" ->
                json(200, """{"success":true,"sandbox_status":"RUNNING"}""")
            method == "POST" && (path == "/api/v1/sandboxes/sb1/resume" || path == "/api/v1/sandboxes/sb1/pause") ->
                json(200, """{"success":true}""")
            method == "DELETE" && path == "/api/v1/sandboxes/sb1" -> json(200, """{"success":true}""")
            method == "PATCH" && path == "/api/v1/app-conversations/conv1" -> json(
                200,
                conversationJson("conv1", "Perbaiki README", "running"),
            )
            method == "DELETE" && path == "/api/v1/app-conversations/conv1" -> json(200, """{"success":true}""")
            method == "POST" && (path == "/api/v1/app-conversations/conv1/switch_acp_model" ||
                path == "/api/v1/app-conversations/conv1/switch_profile") -> json(200, """{"success":true}""")
            else -> json(404, """{"detail":"not found: $method $path"}""")
        }
    }

    private fun pausedResponse(): MockResponse =
        json(409, """{"detail":"Sandbox is paused; resume it before reading files."}""")

    private fun searchResponse(url: HttpUrl): MockResponse {
        lastSearchHadPageId = url.queryParameter("page_id") != null
        val title = url.queryParameter("title__contains")
        val tag = url.queryParameter("tags__contains")
        if ((title != null && !"Perbaiki README".contains(title, ignoreCase = true)) ||
            (tag != null && tag != "prioritas=tinggi")
        ) {
            return json(200, """{"items":[],"next_page_id":null}""")
        }
        if (url.queryParameter("page_id") == "2") {
            return json(200, """{"items":[${conversationJson("conv2", "Riset API", "finished")}],"next_page_id":null}""")
        }
        return json(200, """{"items":[${conversationJson("conv1", "Perbaiki README", "running")}],"next_page_id":"2"}""")
    }

    private fun eventsResponse(url: HttpUrl): MockResponse {
        if (url.queryParameter("timestamp__lt") != null) {
            val old = messageEvent("m0", "user", "Pesan paling lama dari riwayat.", "2026-12-29T08:00:00Z")
            return json(200, JSONObject().put("items", JSONArray().put(old)).put("next_page_id", JSONObject.NULL).toString())
        }
        if (historyRows > 0) return historyEventsResponse()
        val items = JSONArray()
        // Newest first, like the API.
        for (i in appendedEvents.indices.reversed()) items.put(appendedEvents[i])
        items.put(messageEvent("m3", "assistant", "Selesai membaca README. Saya buat catatan kecil.", "2026-12-29T09:00:05Z"))
        items.put(observationEvent("o2", "terminal", "a2", "2026-12-29T09:00:04Z"))
        items.put(actionEvent("a2", "file_editor", "str_replace", "src/App.kt", "2026-12-29T09:00:03Z"))
        items.put(actionEvent("a1", "file_editor", "create", "src/New.kt", "2026-12-29T09:00:02Z"))
        items.put(terminalAction("a0", "terminal", "ls -la", "2026-12-29T09:00:01Z"))
        items.put(messageEvent("m1", "user", "Tolong perbaiki README.", "2026-12-29T09:00:00Z"))
        return json(
            200,
            JSONObject().put("items", items).put("next_page_id", "older1").toString(),
        )
    }

    /**
     * A page long enough to need more than one screen, so "opens on the newest message" can be
     * measured. The API returns newest first, so runtime events come before the history rows.
     */
    private fun historyEventsResponse(): MockResponse {
        val items = JSONArray()
        for (i in appendedEvents.indices.reversed()) items.put(appendedEvents[i])
        for (i in historyRows downTo 1) {
            val role = if (i % 2 == 0) "user" else "assistant"
            items.put(messageEvent("h$i", role, historyText(i), historyTimestamp(i)))
        }
        return json(200, JSONObject().put("items", items).put("next_page_id", JSONObject.NULL).toString())
    }

    private fun historyTimestamp(index: Int): String =
        String.format(java.util.Locale.US, "2026-12-29T09:%02d:%02dZ", index / 60, index % 60)

    private fun conversationJson(id: String, title: String, execution: String): String {
        val sandboxStatus = if (paused.get()) "PAUSED" else "RUNNING"
        return JSONObject()
            .put("id", id)
            .put("title", title)
            .put("selected_repository", "rollinkxx/openhands-android")
            .put("selected_branch", "main")
            .put("sandbox_id", "sb1")
            .put("sandbox_status", sandboxStatus)
            .put("execution_status", execution)
            .put("updated_at", "2026-12-29T10:00:00Z")
            .put("created_at", "2026-12-29T09:00:00Z")
            .put("llm_model", "gpt-5")
            .put(
                "metrics",
                JSONObject()
                    .put("accumulated_cost", 0.42)
                    .put("max_budget_per_task", 5.0)
                    .put(
                        "accumulated_token_usage",
                        JSONObject().put("prompt_tokens", 1200).put("completion_tokens", 300),
                    ),
            )
            .put("pull_requests", JSONArray().put(JSONObject().put("number", 7).put("repository", "rollinkxx/openhands-android")))
            .put("tags", JSONObject().put("prioritas", "tinggi"))
            .put("acp_available_models", JSONArray().put(JSONObject().put("model_id", "gpt-5").put("name", "GPT-5")))
            .toString()
    }

    private fun messageEvent(id: String, role: String, text: String, timestamp: String): JSONObject =
        JSONObject()
            .put("id", id)
            .put("kind", "MessageEvent")
            .put("timestamp", timestamp)
            .put(
                "llm_message",
                JSONObject()
                    .put("role", role)
                    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))),
            )

    private fun actionEvent(id: String, tool: String, command: String, path: String, timestamp: String): JSONObject =
        JSONObject()
            .put("id", id)
            .put("kind", "ActionEvent")
            .put("timestamp", timestamp)
            .put("tool_name", tool)
            .put(
                "action",
                JSONObject()
                    .put("kind", "FileEditorAction")
                    .put("command", command)
                    .put("path", path),
            )

    private fun terminalAction(id: String, tool: String, command: String, timestamp: String): JSONObject =
        JSONObject()
            .put("id", id)
            .put("kind", "ActionEvent")
            .put("timestamp", timestamp)
            .put("tool_name", tool)
            .put("action", JSONObject().put("kind", "TerminalAction").put("command", command))

    private fun observationEvent(id: String, tool: String, actionId: String, timestamp: String): JSONObject =
        JSONObject()
            .put("id", id)
            .put("kind", "ObservationEvent")
            .put("timestamp", timestamp)
            .put("tool_name", tool)
            .put("action_id", actionId)
            .put(
                "observation",
                JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "ok"))),
            )
}

@RunWith(AndroidJUnit4::class)
class UiFlowTest {

    @get:Rule(order = 0)
    val notificationPermission: TestRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            TestRule { base, _ -> base }
        }

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var backend: TestBackend
    private lateinit var context: Context
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SettingsStore.allowInsecureForTests = true
        backend = TestBackend()
        server = MockWebServer()
        server.dispatcher = backend
        server.start()
        val store = SettingsStore(context)
        store.clear()
        store.setSecureScreen(false)
        store.save(server.url("/").toString().trimEnd('/'), "test-key")
    }

    @After
    fun tearDown() {
        scenario?.close()
        context.stopService(Intent(context, AgentWatchService::class.java))
        AgentWatchService.pollIntervalMs = 30_000
        AgentMonitor.clear(context)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
        server.shutdown()
        SettingsStore(context).clear()
        SettingsStore.allowInsecureForTests = false
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun waitText(text: String, timeoutMs: Long = 20_000) {
        compose.waitUntil(timeoutMs) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun shot(name: String) {
        try {
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
            FileOutputStream(File(dir, name)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (e: Exception) {
            InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle())
            android.util.Log.w("UiFlowTest", "Screenshot failed: $name", e)
        }
    }

    @Test
    fun conversationsScreenShowsDataSearchAndPagination() {
        launch()
        waitText("Perbaiki README")
        waitText("Kredit 0.00")
        waitText("42 percakapan")
        compose.onNodeWithText("Biaya $0.42 \u00B7 1.5k token", substring = true).assertExists()
        compose.onNodeWithText("PR #7 \u00B7 rollinkxx/openhands-android").assertExists()
        assertTrue(compose.onAllNodesWithText("#prioritas=tinggi").fetchSemanticsNodes().isNotEmpty())
        shot("01-beranda.png")

        compose.onNodeWithTag("conversations_list").performScrollToNode(hasText("Muat lebih banyak"))
        compose.onNodeWithText("Muat lebih banyak").performClick()
        compose.waitUntil(20_000) { backend.lastSearchHadPageId }
        compose.onNodeWithTag("conversations_list").performScrollToNode(hasText("Riset API"))
        waitText("Riset API")

        compose.onNodeWithTag("search_field").performTextClearance()
        compose.onNodeWithTag("search_field").performTextInput("tidakada")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Perbaiki README").fetchSemanticsNodes().isEmpty()
        }
        waitText("0 percakapan")
    }

    @Test
    fun chatShowsFileSummaryMaskotQueueOlderMessagesAndPanel() {
        launch()
        waitText("Perbaiki README")
        shot("01b-beranda.png")
        compose.onNodeWithText("Perbaiki README").performClick()

        waitText("Selesai membaca README. Saya buat catatan kecil.")
        waitText("2 file berubah")
        compose.onAllNodesWithText("2 file berubah").assertCountEquals(1)
        compose.onNodeWithText("Lihat di Perubahan \u2192").assertExists()
        // File paths never appear in the chat bubble.
        compose.onAllNodesWithText("src/App.kt").assertCountEquals(0)
        compose.onAllNodesWithText("src/New.kt").assertCountEquals(0)
        // Mascot shows while the agent is running.
        compose.onNodeWithTag("mascot").assertExists()

        // Ensure the composer is composed and editable before typing: performTextInput
        // on a node that is not yet laid out can silently drop the text, which previously
        // made the optimistic-bubble wait below time out intermittently (flaky, 20 s).
        compose.onNodeWithTag("composer").assertIsDisplayed()
        compose.onNodeWithTag("composer").performTextInput("Pesan antre")
        compose.onNodeWithContentDescription("Kirim").performClick()
        // The optimistic bubble shows the message at once, before the server event exists.
        // The chat list is pinned to the latest message, but under emulator load the new
        // bubble can land just outside the viewport; scroll to it while waiting instead of
        // only polling semantics (a LazyColumn does not compose off-screen rows).
        compose.waitUntil(30_000) {
            runCatching {
                compose.onNodeWithTag("chat_list")
                    .performScrollToNode(hasText("Pesan antre"))
            }.isSuccess || compose.onAllNodesWithText("Pesan antre").fetchSemanticsNodes().isNotEmpty()
        }
        waitText("Pesan antre")
        waitText("Antre 1/10")
        waitText("1. Pesan antre")
        assertTrue(backend.pendingBodies.any { it.contains("Pesan antre") })
        shot("02-chat-antrean.png")

        compose.onNodeWithTag("chat_list").performScrollToNode(hasText("Muat pesan lama"))
        compose.onNodeWithText("Muat pesan lama").performClick()
        // The older page is inserted above the current position, so the row can be loaded but still
        // outside the viewport (a LazyColumn does not compose rows it does not show). Scroll to it
        // until it exists, then assert it: the point of the step is that the page loaded, not that it
        // happened to land on screen.
        compose.waitUntil(20_000) {
            runCatching {
                compose.onNodeWithTag("chat_list")
                    .performScrollToNode(hasText("Pesan paling lama dari riwayat."))
            }.isSuccess
        }
        waitText("Pesan paling lama dari riwayat.")

        compose.onNodeWithTag("chat_list").performScrollToNode(hasText("2 file berubah"))
        compose.onNodeWithText("Lihat di Perubahan \u2192").performClick()
        waitText("Panel kerja")
        waitText("src/a.kt")
        compose.onNodeWithText("src/f.kt").assertDoesNotExist()
        compose.onNodeWithTag("changes_list").performScrollToNode(hasText("Lihat semua 6 file"))
        shot("03-panel-perubahan.png")
        compose.onNodeWithText("Lihat semua 6 file").performClick()
        waitText("src/f.kt")

        compose.onNodeWithText("src/a.kt").performClick()
        waitText("+fun main() {}")
        shot("04-diff.png")
        compose.onNodeWithText("Tutup").performClick()

        compose.onNodeWithTag("filter_A").performClick()
        waitText("src/c.kt")
        waitText("src/d.kt")
        compose.onAllNodesWithText("src/a.kt").assertCountEquals(0)

        compose.onNodeWithText("Plan").performClick()
        waitText("Baca README")
        waitText("Tulis laporan")
        shot("05-plan.png")

        compose.onNodeWithText("File").performClick()
        waitText("README.md")
        waitText("src/App.kt")
        compose.onNodeWithText("README.md").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("# Proyek", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Tutup").performClick()
    }

    @Test
    fun chatBackReturnsToConversationList() {
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performClick()
        waitText("Selesai membaca README. Saya buat catatan kecil.")
        scenario!!.onActivity { activity -> activity.onBackPressedDispatcher.onBackPressed() }
        waitText("Percakapan Baru")
        compose.onNodeWithTag("search_field").assertExists()
    }

    @Test
    fun pausedSandboxShowsResumeBannerInPanel() {
        backend.paused.set(true)
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performClick()
        waitText("2 file berubah")
        compose.onNodeWithText("Lihat di Perubahan \u2192").performClick()
        waitText("Sandbox dijeda. Lanjutkan sandbox untuk memuat data.")
        backend.paused.set(false)
        compose.onNodeWithText("Lanjutkan").performClick()
        waitText("src/a.kt", timeoutMs = 25_000)
    }

    @Test
    fun settingsShowsAccountSecretsAndLogoutClearsKey() {
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithContentDescription("Pengaturan").performClick()
        waitText("Pengaturan")
        waitText("@rollinkxx")
        waitText("0.00 USD")
        waitText("API_TOKEN")
        waitText("Mati")
        waitText("HP")
        shot("06-pengaturan.png")

        compose.onNodeWithContentDescription("Kembali").performClick()
        waitText("Perbaiki README")
        compose.onNodeWithContentDescription("Pengaturan").performClick()
        waitText("Pengaturan")
        compose.onNodeWithText("Keluar").performScrollTo().performClick()
        waitText("Keluar dari akun?")
        compose.onNodeWithTag("confirm_logout").performClick()
        waitText("Simpan & Uji Koneksi")
        assertNull(SettingsStore(context).load())
    }

    @Test
    fun runningConversationStartsForegroundWatchAndNotifiesWhenFinished() {
        AgentWatchService.pollIntervalMs = 200
        AgentMonitor.clear(context)
        backend.setConversationFinished(false)
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performClick()
        compose.waitUntil(20_000) { AgentWatchService.running }
        compose.waitUntil(20_000) { AgentMonitor.tracked(context).contains("conv1") }
        backend.setConversationFinished(true)
        compose.waitUntil(20_000) { AgentMonitor.tracked(context).isEmpty() }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        compose.waitUntil(20_000) {
            manager.activeNotifications.any { it.notification.channelId == "agent_done" }
        }
        val done = manager.activeNotifications
            .first { it.notification.channelId == "agent_done" }.notification
        assertEquals(R.drawable.ic_stat_notify, done.smallIcon.resId)
    }

    @Test
    fun setupRejectsPlainHttpUrl() {
        SettingsStore.allowInsecureForTests = false
        SettingsStore(context).clear()
        launch()
        waitText("Masuk dengan API key")
        compose.onNodeWithTag("base_url_field").performTextReplacement("http://example.com")
        compose.onNodeWithTag("api_key_field").performTextInput("kunci-uji")
        compose.onNodeWithText("Simpan & Uji Koneksi").performClick()
        waitText("Alamat server harus diawali https://")
        assertTrue(backend.requests.isEmpty())
        shot("00-setup.png")
    }

    @Test
    fun secureFlagIsSetInChatWhenEnabled() {
        SettingsStore(context).setSecureScreen(true)
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performClick()
        waitText("Selesai membaca README. Saya buat catatan kecil.")
        compose.waitForIdle()
        scenario!!.onActivity { activity ->
            val flags = activity.window.attributes.flags
            assertTrue(
                "FLAG_SECURE harus aktif di layar chat",
                flags and WindowManager.LayoutParams.FLAG_SECURE != 0,
            )
        }
    }

    @Test
    fun longPressConversationOffersWorkspaceOptions() {
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performTouchInput { longClick() }
        waitText("New workspace in this sandbox")
        waitText("Same workspace")
        compose.onNodeWithText("Same workspace").performClick()
        waitText("Perintah untuk agen")
        waitText("Dari: Perbaiki README")
        compose.onNodeWithText("Repository (opsional)").assertDoesNotExist()
        compose.onNodeWithText("Branch (opsional)").assertDoesNotExist()
    }

    @Test
    fun longPressConversationOffersAgentNetwork() {
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Perbaiki README").performTouchInput { longClick() }
        waitText("Jaringan agen")
        compose.onNodeWithText("Jaringan agen").performClick()
        waitText("Misi agen")
        waitText("Tujuan misi")
        compose.onNodeWithText("Buat rencana").assertIsNotEnabled()
    }

    @Test
    fun newConversationShowsAdvancedOptions() {
        launch()
        waitText("Perbaiki README")
        compose.onNodeWithText("Percakapan Baru").performClick()
        waitText("Perintah untuk agen")
        compose.onNodeWithText("Opsi lanjutan").performScrollTo().performClick()
        waitText("BUDGET MAKSIMUM (USD)")
        waitText("SKILL DINONAKTIFKAN")
        compose.onNodeWithText("github-actions-docs").assertExists()
        shot("07-percakapan-baru.png")
    }
}

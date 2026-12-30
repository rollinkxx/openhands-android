package dev.rollinkxx.openhands.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var api: OpenHandsApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = OpenHandsApi(server.url("/").toString().trimEnd('/'), "test-key")
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun json(body: String, code: Int = 200): MockResponse =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun conversationJson(id: String = "conv1", execution: String = "running") = """
        {"id":"$id","title":"Perbaiki README","selected_repository":"rollinkxx/openhands-android",
         "selected_branch":"main","sandbox_id":"sb1","sandbox_status":"RUNNING","execution_status":"$execution",
         "updated_at":"2026-12-29T10:00:00Z","created_at":"2026-12-29T09:00:00Z","llm_model":"gpt-5",
         "metrics":{"accumulated_cost":0.42,"max_budget_per_task":5.0,
           "accumulated_token_usage":{"prompt_tokens":1200,"completion_tokens":300}},
         "pull_requests":[{"number":7,"repository":"rollinkxx/openhands-android"}],
         "tags":{"prioritas":"tinggi"},
         "acp_available_models":[{"model_id":"gpt-5","name":"GPT-5"}]}
    """.trimIndent()

    @Test
    fun searchConversationsSendsFiltersAndParsesFields() = runBlocking {
        server.enqueue(json("""{"items":[${conversationJson()}],"next_page_id":"page2"}"""))
        val page = api.searchConversations(query = "fix bug", tag = "prioritas=tinggi", limit = 30)

        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("Bearer test-key", req.getHeader("Authorization"))
        val path = req.path.orEmpty()
        assertTrue(path, path.startsWith("/api/v1/app-conversations/search?"))
        assertTrue(path, path.contains("title__contains=fix+bug"))
        assertTrue(path, path.contains("tags__contains=prioritas%3Dtinggi"))
        assertTrue(path, path.contains("limit=30"))

        assertEquals("page2", page.nextPageId)
        val item = page.items.single()
        assertEquals("conv1", item.id)
        assertEquals("Perbaiki README", item.title)
        assertEquals("gpt-5", item.llmModel)
        assertEquals(0.42, item.cost, 0.0001)
        assertEquals(1500, item.tokens)
        assertEquals(5.0, item.maxBudget!!, 0.0001)
        assertEquals(7, item.pullRequests.single().number)
        assertEquals("tinggi", item.tags["prioritas"])
        assertEquals("gpt-5", item.acpModels.single().id)
    }

    @Test
    fun searchConversationsSendsPageId() = runBlocking {
        server.enqueue(json("""{"items":[],"next_page_id":null}"""))
        api.searchConversations(pageId = "page2", limit = 10)
        val path = server.takeRequest().path.orEmpty()
        assertTrue(path, path.contains("page_id=page2"))
        assertTrue(path, path.contains("limit=10"))
        assertFalse(path, path.contains("title__contains"))
    }

    @Test
    fun countCreditsAndAccount() = runBlocking {
        server.enqueue(json("42"))
        server.enqueue(json("""{"credits":"0.00"}"""))
        server.enqueue(json("""{"email":"uji@example.com","git_user_name":"rollinkxx"}"""))
        assertEquals(42, api.countConversations(query = "abc", tag = "a=b"))
        assertEquals("0.00", api.getCredits())
        val user = api.usersMe()
        assertEquals("uji@example.com", user.email)
        assertEquals("rollinkxx", user.gitName)
        val countPath = server.takeRequest().path.orEmpty()
        assertTrue(countPath, countPath.startsWith("/api/v1/app-conversations/count?"))
        assertTrue(countPath, countPath.contains("title__contains=abc"))
        server.takeRequest()
        server.takeRequest()
        Unit
    }

    @Test
    fun updateAndDeleteConversation() = runBlocking {
        server.enqueue(json(conversationJson()))
        server.enqueue(json("""{"success":true}"""))
        val updated = api.updateConversation("conv1", title = "Judul baru", tags = mapOf("prioritas" to "tinggi"))
        assertEquals("conv1", updated.id)
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/v1/app-conversations/conv1", patch.path)
        val body = JSONObject(patch.body.readUtf8())
        assertEquals("Judul baru", body.getString("title"))
        assertEquals("tinggi", body.getJSONObject("tags").getString("prioritas"))

        api.deleteConversation("conv1")
        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertEquals("/api/v1/app-conversations/conv1", delete.path)
    }

    @Test
    fun gitChangesDiffPlanFilesAndFile() = runBlocking {
        server.enqueue(json("""[{"status":"M","path":"src/App.kt"},{"status":"ADDED","path":"src/New.kt"},{"status":"D","path":"old.txt"}]"""))
        server.enqueue(json("""{"modified":"fun main() {}","original":"","diff":"@@ -0,0 +1 @@\n+fun main() {}"}"""))
        server.enqueue(json("""{"path":"PLAN.md","exists":true,"content":"# Plan\n- [x] Satu\n- [ ] Dua"}"""))
        server.enqueue(json("""["README.md","src/App.kt"]"""))
        server.enqueue(json("\"# Proyek\\nIsi README\""))

        val changes = api.getGitChanges("conv1", repository = "repo")
        assertEquals(3, changes.size)
        assertEquals("M", changes[0].status)
        assertEquals("ADDED", changes[1].status)
        assertTrue(server.takeRequest().path.orEmpty().contains("repository=repo"))

        val diff = api.getGitDiff("conv1", "src/App.kt")
        assertTrue(diff.diff.contains("+fun main() {}"))
        assertEquals("fun main() {}", diff.modified)
        val diffPath = server.takeRequest().path.orEmpty()
        assertTrue(diffPath, diffPath.contains("/git/diff?path=src%2FApp.kt"))

        val plan = api.getPlan("conv1")
        assertTrue(plan.exists)
        assertEquals("PLAN.md", plan.path)
        assertTrue(plan.content.contains("- [ ] Dua"))
        server.takeRequest()

        val files = api.listFiles("conv1")
        assertEquals(listOf("README.md", "src/App.kt"), files)
        server.takeRequest()

        val content = api.getFile("conv1", "README.md")
        assertEquals("# Proyek\nIsi README", content)
        val filePath = server.takeRequest().path.orEmpty()
        assertTrue(filePath, filePath.contains("file_path=README.md"))
    }

    @Test
    fun pauseConflictThrowsApiException() = runBlocking {
        server.enqueue(json("""{"detail":"Sandbox is paused; resume it before reading files."}""", 409))
        try {
            api.getGitChanges("conv1")
            fail("Expected ApiException")
        } catch (e: ApiException) {
            assertEquals(409, e.statusCode)
            assertTrue(e.message.orEmpty().contains("paused"))
        }
    }

    @Test
    fun queuePendingMessagePostsToConversationsEndpoint() = runBlocking {
        server.enqueue(json("""{"id":"pm1","queued":true,"position":1}""", 201))
        val result = api.queuePendingMessage("conv1", "Halo agen")
        assertEquals("pm1", result.id)
        assertTrue(result.queued)
        assertEquals(1, result.position)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/conversations/conv1/pending-messages", req.path)
        assertTrue(req.body.readUtf8().contains("Halo agen"))
    }

    @Test
    fun searchEventsLoadsOlderWithTimestampAndReversesOrder() = runBlocking {
        server.enqueue(
            json(
                """{"items":[{"id":"e2","kind":"MessageEvent","timestamp":"t2"},{"id":"e1","kind":"MessageEvent","timestamp":"t1"}]}""",
            ),
        )
        val page = api.searchEvents("conv1", limit = 100, beforeTimestamp = "2026-12-29T08:00:00+00:00")
        assertEquals(listOf("e1", "e2"), page.items.map { it.getString("id") })
        val path = server.takeRequest().path.orEmpty()
        assertTrue(path, path.startsWith("/api/v1/conversation/conv1/events/search?"))
        assertTrue(path, path.contains("sort_order=TIMESTAMP_DESC"))
        assertTrue(path, path.contains("timestamp__lt=2026-12-29T08%3A00%3A00%2B00%3A00"))
        assertTrue(path, path.contains("limit=100"))
    }

    @Test
    fun sandboxControlsAndExportsAndSwitch() = runBlocking {
        repeat(5) { server.enqueue(json("""{"success":true}""")) }
        api.pauseSandbox("sb1")
        assertEquals("/api/v1/sandboxes/sb1/pause", server.takeRequest().path)
        api.resumeSandbox("sb1")
        assertEquals("/api/v1/sandboxes/sb1/resume", server.takeRequest().path)
        api.deleteSandbox("sb1")
        val del = server.takeRequest()
        assertEquals("DELETE", del.method)
        assertEquals("/api/v1/sandboxes/sb1", del.path)
        api.switchModel("conv1", "gpt-5")
        val model = server.takeRequest()
        assertEquals("/api/v1/app-conversations/conv1/switch_acp_model", model.path)
        assertEquals("gpt-5", JSONObject(model.body.readUtf8()).getString("model"))
        api.switchProfile("conv1", "default")
        val profile = server.takeRequest()
        assertEquals("/api/v1/app-conversations/conv1/switch_profile", profile.path)
        assertEquals("default", JSONObject(profile.body.readUtf8()).getString("profile_name"))

        server.enqueue(json("""{"conversation":{"id":"conv1"}}"""))
        val export = api.exportConversation("conv1")
        assertTrue(export.contains("conv1"))
        assertEquals("/api/v1/app-conversations/conv1/download", server.takeRequest().path)
    }

    @Test
    fun launchOptionsSecretsSkillsProfilesAndGitInfo() = runBlocking {
        server.enqueue(json("""{"profiles":[{"id":"p1","name":"Default","agent_kind":"openhands"}],"active_agent_profile_id":null}"""))
        server.enqueue(json("""{"llm_profiles":[{"id":"lp1","name":"Cepat","model":"gpt-5"}],"secrets":[{"name":"API_TOKEN"}],"mcp_servers":[],"capabilities":{}}"""))
        server.enqueue(json("""{"profiles":[{"name":"default","model":"gpt-5"}],"active_profile":"default"}"""))
        server.enqueue(json("""{"login":"rollinkxx","name":"R","email":"uji@example.com","avatar_url":"https://x/a.png"}"""))
        server.enqueue(json("""{"provider":"github","organizations":["rollinkxx","OpenHands"]}"""))
        server.enqueue(json("""{"items":[{"name":"github-actions-docs","type":"repo","source":"x","triggers":[],"description":"Docs"}],"next_page_id":null}"""))
        server.enqueue(json("""{"items":[{"id":"s1","name":"API_TOKEN","description":"Token uji"}],"next_page_id":null}"""))
        server.enqueue(json("""{"message":"ok"}"""))
        server.enqueue(json("""{"message":"ok"}"""))
        server.enqueue(json("""{"success":true}"""))
        server.enqueue(json("""{"id":9,"name":"HP","org_id":"o","user_id":"u","auth_type":"api_key"}"""))

        val agents = api.listAgentProfiles()
        assertEquals("Default", agents.single().name)
        server.takeRequest()
        val options = api.getLaunchOptions()
        assertEquals("Cepat", options.llmProfiles.single().name)
        assertEquals(listOf("API_TOKEN"), options.secretNames)
        server.takeRequest()
        assertEquals("default", api.listProfiles().single().name)
        server.takeRequest()
        val git = api.getGitInfo()
        assertEquals("rollinkxx", git.login)
        server.takeRequest()
        assertEquals(listOf("rollinkxx", "OpenHands"), api.getGitOrganizations())
        server.takeRequest()
        assertEquals("github-actions-docs", api.searchSkills().single().name)
        server.takeRequest()
        val secrets = api.searchSecrets()
        assertEquals("API_TOKEN", secrets.single().name)
        assertEquals("s1", secrets.single().id)
        server.takeRequest()
        api.createSecret("API_TOKEN", "rahasia", "Token uji")
        val create = server.takeRequest()
        assertEquals("POST", create.method)
        assertEquals("/api/v1/secrets", create.path)
        val body = JSONObject(create.body.readUtf8())
        assertEquals("API_TOKEN", body.getString("name"))
        assertEquals("rahasia", body.getString("value"))
        assertEquals("personal", body.getString("scope"))
        api.deleteSecret("s1")
        val deleted = server.takeRequest()
        assertEquals("DELETE", deleted.method)
        assertEquals("/api/v1/secrets/s1", deleted.path)
        api.addConversationSecrets("conv1", listOf("API_TOKEN"))
        val add = server.takeRequest()
        assertEquals("/api/v1/app-conversations/conv1/secrets", add.path)
        assertEquals("API_TOKEN", JSONObject(add.body.readUtf8()).getJSONArray("secret_names").getString(0))
        val key = api.getCurrentKey()
        assertEquals("HP", key.name)
        server.takeRequest()
        Unit
    }

    @Test
    fun startConversationSendsOptionsAndReadsStartTask() = runBlocking {
        server.enqueue(json("""{"id":"task1","status":"READY","app_conversation_id":"conv9","detail":null}"""))
        server.enqueue(json("""[{"id":"task1","status":"READY","app_conversation_id":"conv9","detail":null}]"""))
        val task = api.startConversation(
            prompt = "Tolong perbaiki",
            repository = "rollinkxx/openhands-android",
            branch = "main",
            title = "Perbaikan",
            options = StartOptions(
                llmProfile = "lp1",
                agentProfileId = "p1",
                maxBudget = 2.5,
                tags = mapOf("prioritas" to "tinggi"),
                disabledSkills = listOf("skill-a"),
            ),
        )
        assertEquals("READY", task.status)
        assertEquals("conv9", task.appConversationId)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/app-conversations", req.path)
        val body = JSONObject(req.body.readUtf8())
        assertEquals("Tolong perbaiki", body.getJSONObject("initial_message").getJSONArray("content").getJSONObject(0).getString("text"))
        assertEquals("lp1", body.getString("llm_profile"))
        assertEquals("p1", body.getString("agent_profile_id"))
        assertEquals(2.5, body.getDouble("max_budget_per_run"), 0.0001)
        assertEquals("tinggi", body.getJSONObject("tags").getString("prioritas"))
        assertEquals("skill-a", body.getJSONArray("disabled_skills").getString(0))

        val polled = api.getStartTask("task1")
        assertNotNull(polled)
        assertEquals("conv9", polled!!.appConversationId)
    }
}

package dev.rollinkxx.openhands

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.rollinkxx.openhands.data.SettingsStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Login flow without the notification permission pre-granted. */
@RunWith(AndroidJUnit4::class)
class LoginFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var server: MockWebServer
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        SettingsStore.allowInsecureForTests = true
        val store = SettingsStore(ApplicationProvider.getApplicationContext())
        store.clear()
        store.setSecureScreen(false)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                val body = when {
                    path == "/api/v1/users/me" ->
                        """{"email":"uji@example.com","git_user_name":"rollinkxx"}"""
                    path == "/api/v1/users/git-info" ->
                        """{"login":"rollinkxx","name":"R","email":"uji@example.com","avatar_url":""}"""
                    path == "/api/v1/users/git-organizations" ->
                        """{"provider":"github","organizations":[]}"""
                    path == "/api/v1/app-conversations/search" -> {
                        val item = JSONObject()
                            .put("id", "conv1")
                            .put("title", "Perbaiki README")
                            .put("sandbox_status", "RUNNING")
                            .put("execution_status", "running")
                            .put("updated_at", "2026-12-29T10:00:00Z")
                            .put("created_at", "2026-12-29T09:00:00Z")
                        JSONObject().put("items", JSONArray().put(item)).put("next_page_id", JSONObject.NULL).toString()
                    }
                    path == "/api/v1/app-conversations/count" -> "1"
                    path == "/api/billing/credits" -> """{"credits":"0.00"}"""
                    else -> """{"detail":"not found: $path"}"""
                }
                val code = if (path == "/api/v1/app-conversations/count") 200 else if (body.startsWith("{\"detail\"")) 404 else 200
                return MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        scenario?.close()
        server.shutdown()
        SettingsStore(ApplicationProvider.getApplicationContext()).clear()
        SettingsStore.allowInsecureForTests = false
    }

    @Test
    fun loginShowsConversationsWithoutNotificationPermission() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("Simpan & Uji Koneksi").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("base_url_field").performTextReplacement(server.url("/").toString().trimEnd('/'))
        compose.onNodeWithTag("api_key_field").performTextInput("kunci-uji")
        compose.onNodeWithText("Simpan & Uji Koneksi").performClick()
        compose.waitUntil(25_000) {
            compose.onAllNodesWithText("Perbaiki README").fetchSemanticsNodes().isNotEmpty()
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithText(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text))
}

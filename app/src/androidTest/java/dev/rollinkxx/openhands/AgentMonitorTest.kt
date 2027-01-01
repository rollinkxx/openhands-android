package dev.rollinkxx.openhands

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.rollinkxx.openhands.data.OpenHandsApi
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentMonitorTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var api: OpenHandsApi

    @Volatile
    private var status = "running"

    @Volatile
    private var code = 200

    @Volatile
    private var missing = false

    @Volatile
    private var eventsJson = "[]"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AgentMonitor.clear(context)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                if (path == "/api/v1/conversation/c1/events/search") {
                    return MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "application/json")
                        .setBody("""{"items":$eventsJson,"next_page_id":null}""")
                }
                if (path != "/api/v1/app-conversations") {
                    return MockResponse().setResponseCode(404).setBody("""{"detail":"not found"}""")
                }
                if (code != 200) {
                    return MockResponse().setResponseCode(code).setBody("""{"detail":"error"}""")
                }
                val body = if (missing) {
                    "[]"
                } else {
                    """[{"id":"c1","title":"Judul","sandbox_status":"RUNNING","execution_status":"$status"}]"""
                }
                return MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setBody(body)
            }
        }
        server.start()
        api = OpenHandsApi(server.url("/").toString().trimEnd('/'), "key")
    }

    @After
    fun tearDown() {
        server.shutdown()
        AgentMonitor.clear(context)
    }

    @Test
    fun checkReturnsFinishedOnceAndClearsTracked() = runBlocking {
        AgentMonitor.track(context, "c1")
        status = "running"
        assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
        assertEquals(setOf("c1"), AgentMonitor.tracked(context))
        status = "finished"
        assertEquals(listOf(FinishedAgent("c1", "Judul", true)), AgentMonitor.check(context, api))
        assertEquals(emptySet<String>(), AgentMonitor.tracked(context))
        assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
    }

    @Test
    fun checkKeepsIdOnServerError() = runBlocking {
        AgentMonitor.track(context, "c1")
        code = 500
        assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
        assertEquals(setOf("c1"), AgentMonitor.tracked(context))
    }

    @Test
    fun waitingForDecisionNotifiesOnceAndStaysTracked() = runBlocking {
        AgentMonitor.track(context, "c1")
        // Waiting for approval: one high-priority decision, not a "finished" alert.
        status = "waiting_for_confirmation"
        assertEquals(
            listOf(
                FinishedAgent(
                    "c1",
                    "Judul",
                    true,
                    AgentDecision(AgentDecisionKind.CONFIRMATION, null),
                ),
            ),
            AgentMonitor.check(context, api),
        )
        assertEquals(setOf("c1"), AgentMonitor.tracked(context))
        // Same pending state on the next poll must not notify again.
        assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))

        // An unanswered ask_user question while the task still counts as running.
        status = "running"
        eventsJson = """[{"id":"a1","kind":"ActionEvent","tool_name":"ask_user","action":{"kind":"AskUserAction","question":"Pilih branch?"}}]"""
        assertEquals(
            listOf(
                FinishedAgent(
                    "c1",
                    "Judul",
                    true,
                    AgentDecision(AgentDecisionKind.QUESTION, "Pilih branch?"),
                ),
            ),
            AgentMonitor.check(context, api),
        )
        assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
        assertEquals(setOf("c1"), AgentMonitor.tracked(context))

        // Once the task really stops, the normal finished alert comes and the id is cleared.
        status = "finished"
        assertEquals(listOf(FinishedAgent("c1", "Judul", true)), AgentMonitor.check(context, api))
        assertEquals(emptySet<String>(), AgentMonitor.tracked(context))
    }

    @Test
    fun missingConversationIsRemovedWithoutNotify() = runBlocking {
        AgentMonitor.track(context, "c1")
        missing = true
        assertEquals(listOf(FinishedAgent("c1", null, false)), AgentMonitor.check(context, api))
        assertEquals(emptySet<String>(), AgentMonitor.tracked(context))
    }
}

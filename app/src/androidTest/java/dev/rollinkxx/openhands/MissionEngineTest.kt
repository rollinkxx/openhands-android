package dev.rollinkxx.openhands

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.rollinkxx.openhands.data.AppDatabase
import dev.rollinkxx.openhands.data.Mission
import dev.rollinkxx.openhands.data.MissionDao
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.ui.MissionPlan
import dev.rollinkxx.openhands.ui.PlannedWorker
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class MissionEngineTest {
    private lateinit var server: MockWebServer
    private lateinit var db: AppDatabase
    private lateinit var dao: MissionDao
    private lateinit var api: OpenHandsApi
    private lateinit var engine: MissionEngine

    private val posts = CopyOnWriteArrayList<String>()
    private val tracked = CopyOnWriteArrayList<String>()
    @Volatile private var failFirstStart = false
    @Volatile private var execStatus: Map<String, String> = emptyMap()

    private val plan = MissionPlan(
        listOf(
            PlannedWorker("kode", "Modul PDF", "Buat modul"),
            PlannedWorker("uji", "Uji PDF", "Tulis uji"),
        ),
    )

    @Before fun setUp() {
        posts.clear()
        tracked.clear()
        failFirstStart = false
        execStatus = emptyMap()

        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val method = request.method.orEmpty()
                val url = request.requestUrl ?: return json(400, """{"detail":"bad url"}""")
                val path = url.encodedPath
                return when {
                    method == "POST" && path == "/api/v1/app-conversations" -> {
                        posts.add(request.body.readUtf8())
                        val n = posts.size
                        if (failFirstStart && n == 1) {
                            json(200, """{"id":"t1","status":"ERROR","app_conversation_id":null,"detail":"gagal mulai"}""")
                        } else {
                            json(200, """{"id":"t$n","status":"READY","app_conversation_id":"w$n","detail":null}""")
                        }
                    }
                    method == "GET" && path == "/api/v1/app-conversations" -> {
                        val ids = (url.queryParameter("ids") ?: "").split(",").filter { it.isNotBlank() }
                        val array = JSONArray()
                        for (id in ids) {
                            array.put(
                                JSONObject()
                                    .put("id", id)
                                    .put("title", id.uppercase())
                                    .put("sandbox_id", "sb1")
                                    .put("sandbox_status", "RUNNING")
                                    .put("execution_status", execStatus[id] ?: "running")
                                    .put("updated_at", "2027-01-02T00:00:00Z"),
                            )
                        }
                        json(200, array.toString())
                    }
                    method == "GET" && path.startsWith("/api/v1/conversation/") && path.endsWith("/events/search") -> json(
                        200,
                        """{"items":[{"id":"e1","kind":"MessageEvent","llm_message":{"role":"assistant","content":[{"type":"text","text":"Selesai mengerjakan."}]},"timestamp":"2027-01-02T00:00:00Z"}],"next_page_id":null}""",
                    )
                    method == "GET" && path.startsWith("/api/v1/app-conversations/") && path.endsWith("/git/changes") ->
                        json(200, """[{"path":"a.txt","status":"M"}]""")
                    method == "GET" && path.startsWith("/api/v1/app-conversations/") && path.endsWith("/git/diff") ->
                        json(200, """{"diff":"@@ -0,0 +1 @@\n+isi baru","modified":"isi baru","original":""}""")
                    else -> json(404, """{"detail":"not found: $method $path"}""")
                }
            }

            private fun json(code: Int, body: String): MockResponse =
                MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)
        }
        server.start()

        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.missionDao()
        api = OpenHandsApi(server.url("/").toString().trimEnd('/'), "test-key")
        engine = MissionEngine(api, dao, "acc1", track = { tracked.addAll(it) })
    }

    @After fun tearDown() {
        db.close()
        server.shutdown()
    }

    private fun insertMission() = runBlocking {
        dao.upsertMission(Mission("m1", "acc1", "src1", "Judul", "sb1", "Tujuan besar", "RUNNING", null, 1L, 1L))
    }

    @Test fun startWorkersUsesSharedSandboxAndPersistsIds() = runBlocking {
        insertMission()
        val workers = engine.startWorkers("m1", plan)
        assertEquals(listOf("w1", "w2"), workers.map { it.conversationId })
        assertEquals(listOf("RUNNING", "RUNNING"), workers.map { it.stage })
        assertEquals(listOf("w1", "w2"), tracked.toList())
        val bodies = posts.take(2).map { JSONObject(it) }
        for (body in bodies) {
            assertEquals("src1", body.getString("source_conversation_id"))
            assertEquals("sb1", body.getString("sandbox_id"))
            assertEquals("new", body.getString("sandbox_workspace"))
            assertFalse(body.has("selected_repository"))
            assertFalse(body.has("selected_branch"))
        }
        assertEquals("Modul PDF", dao.workers("m1", "acc1")[0].title)
    }

    @Test fun startWorkersKeepsGoingAfterOneFailure() = runBlocking {
        insertMission()
        failFirstStart = true
        val workers = engine.startWorkers("m1", plan)
        assertEquals("FAILED", workers[0].stage)
        assertEquals("gagal mulai", workers[0].detail)
        assertEquals("RUNNING", workers[1].stage)
        assertEquals("w2", workers[1].conversationId)
    }

    @Test fun refreshMarksReadyToMergeWhenAllWorkersDone() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        execStatus = mapOf("w1" to "finished", "w2" to "finished")
        assertEquals("READY_TO_MERGE", engine.refresh("m1").status)
        execStatus = mapOf("w1" to "running", "w2" to "finished")
        assertEquals("RUNNING", engine.refresh("m1").status)
    }

    @Test fun startMergeSendsSummaryAndDiffAndStoresMergeId() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        execStatus = mapOf("w1" to "finished", "w2" to "finished")
        engine.refresh("m1")
        val mergeId = engine.startMerge("m1")
        assertTrue(mergeId.startsWith("w"))
        val prompt = JSONObject(posts.last()).getJSONObject("initial_message")
            .getJSONArray("content").getJSONObject(0).getString("text")
        assertTrue(prompt.contains("Tujuan besar"))
        assertTrue(prompt.contains("Selesai mengerjakan."))
        assertTrue(prompt.contains("isi baru"))
        assertEquals(mergeId, dao.mission("m1", "acc1")!!.mergeConversationId)
        assertEquals("MERGING", dao.mission("m1", "acc1")!!.status)
    }
}

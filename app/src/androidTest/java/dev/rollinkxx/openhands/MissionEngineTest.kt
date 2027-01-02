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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    private val replies = CopyOnWriteArrayList<String>()
    private val tracked = CopyOnWriteArrayList<String>()
    @Volatile private var failFirstStart = false
    @Volatile private var manyChanges = false
    @Volatile private var eventText = "Selesai mengerjakan."
    @Volatile private var execStatus: Map<String, String> = emptyMap()

    private val plan = MissionPlan(
        listOf(
            PlannedWorker("kode", "Modul PDF", "Buat modul"),
            PlannedWorker("uji", "Uji PDF", "Tulis uji"),
        ),
    )

    @Before fun setUp() {
        posts.clear()
        replies.clear()
        tracked.clear()
        failFirstStart = false
        manyChanges = false
        eventText = "Selesai mengerjakan."
        execStatus = emptyMap()

        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val method = request.method.orEmpty()
                val url = request.requestUrl ?: return json(400, """{"detail":"bad url"}""")
                val path = url.encodedPath
                return when {
                    method == "POST" && path == "/api/v1/app-conversations" -> {
                        val body = request.body.readUtf8()
                        posts.add(body)
                        val n = posts.size
                        val title = try {
                            JSONObject(body).optString("title")
                        } catch (_: Exception) {
                            ""
                        }
                        if (failFirstStart && title.contains("Modul PDF")) {
                            json(200, """{"id":"t$n","status":"ERROR","app_conversation_id":null,"detail":"gagal mulai"}""")
                        } else {
                            json(200, """{"id":"t$n","status":"READY","app_conversation_id":"w$n","detail":null}""")
                        }
                    }
                    method == "POST" && path.endsWith("/send-message") -> {
                        replies.add(request.body.readUtf8())
                        json(200, """{"success":true,"sandbox_status":"RUNNING","message":null}""")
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
                        JSONObject()
                            .put(
                                "items",
                                JSONArray().put(
                                    JSONObject()
                                        .put("id", "e1")
                                        .put("kind", "MessageEvent")
                                        .put(
                                            "llm_message",
                                            JSONObject()
                                                .put("role", "assistant")
                                                .put(
                                                    "content",
                                                    JSONArray().put(JSONObject().put("type", "text").put("text", eventText)),
                                                ),
                                        )
                                        .put("timestamp", "2027-01-02T00:00:00Z"),
                                ),
                            )
                            .put("next_page_id", JSONObject.NULL)
                            .toString(),
                    )
                    method == "GET" && path.startsWith("/api/v1/app-conversations/") && path.endsWith("/git/changes") -> {
                        val array = JSONArray()
                        val count = if (manyChanges) 12 else 1
                        for (i in 0 until count) {
                            val name = if (manyChanges) "f$i.txt" else "a.txt"
                            array.put(JSONObject().put("path", name).put("status", "M"))
                        }
                        json(200, array.toString())
                    }
                    method == "GET" && path.startsWith("/api/v1/app-conversations/") && path.endsWith("/git/diff") -> {
                        val file = url.queryParameter("path") ?: "file"
                        json(200, JSONObject().put("diff", "@@ -0,0 +1 @@\n+isi baru $file").put("modified", "isi baru $file").put("original", "").toString())
                    }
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

    private fun promptOf(body: String): String =
        JSONObject(body).getJSONObject("initial_message").getJSONArray("content").getJSONObject(0).getString("text")

    @Test fun startWorkersUsesSharedSandboxAndPersistsIds() = runBlocking {
        insertMission()
        val workers = engine.startWorkers("m1", plan)
        assertEquals(listOf("Modul PDF", "Uji PDF"), workers.map { it.title })
        assertEquals(listOf("RUNNING", "RUNNING"), workers.map { it.stage })
        val byTitle = workers.associate { it.title to it.conversationId }
        assertNotNull(byTitle["Modul PDF"])
        assertNotNull(byTitle["Uji PDF"])
        assertTrue(tracked.containsAll(workers.map { it.conversationId }))
        val bodies = posts.take(2).map { JSONObject(it) }
        for (body in bodies) {
            assertEquals("src1", body.getString("source_conversation_id"))
            assertEquals("sb1", body.getString("sandbox_id"))
            assertEquals("new", body.getString("sandbox_workspace"))
            assertFalse(body.has("selected_repository"))
            assertFalse(body.has("selected_branch"))
        }
    }

    @Test fun workerWithSameWorkspaceSendsSameAndStoresIt() = runBlocking {
        insertMission()
        val samePlan = MissionPlan(
            listOf(
                PlannedWorker("kode", "Modul PDF", "Buat modul", dev.rollinkxx.openhands.ui.WORKSPACE_SAME),
            ),
        )
        val workers = engine.startWorkers("m1", samePlan)
        val body = JSONObject(posts.last())
        assertEquals("same", body.getString("sandbox_workspace"))
        assertEquals("same", workers[0].workspace)
    }

    @Test fun startWorkersKeepsGoingAfterOneFailure() = runBlocking {
        insertMission()
        failFirstStart = true
        val workers = engine.startWorkers("m1", plan)
        assertEquals("FAILED", workers[0].stage)
        assertEquals("gagal mulai", workers[0].detail)
        assertEquals("RUNNING", workers[1].stage)
        assertNotNull(workers[1].conversationId)
    }

    @Test fun refreshMarksReadyToMergeWhenAllWorkersDone() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        assertEquals("READY_TO_MERGE", engine.refresh("m1").status)
        execStatus = ids.associateWith { "finished" } + (ids.first() to "running")
        assertEquals("RUNNING", engine.refresh("m1").status)
    }

    @Test fun waitingWorkerKeepsQuestionAndReplyClearsIt() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val worker = dao.workers("m1", "acc1").first()
        val id = worker.conversationId!!
        eventText = "Boleh saya ubah file build.gradle?"
        execStatus = mapOf(id to "waiting_for_confirmation")
        engine.refresh("m1")
        val waiting = dao.worker(worker.id, "acc1")!!
        assertEquals("WAITING", waiting.stage)
        assertTrue(waiting.detail!!.contains("build.gradle"))
        engine.sendWorkerReply(worker.id, "Ya, boleh.")
        val sent = replies.last()
        assertTrue(sent.contains("Ya, boleh."))
        val after = dao.worker(worker.id, "acc1")!!
        assertEquals("RUNNING", after.stage)
        assertEquals(null, after.detail)
    }

    @Test fun startMergeSendsSummaryAndDiffAndStoresMergeId() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        engine.refresh("m1")
        val mergeId = engine.startMerge("m1")
        assertTrue(mergeId.startsWith("w"))
        val prompt = promptOf(posts.last())
        assertTrue(prompt.contains("Tujuan besar"))
        assertTrue(prompt.contains("Selesai mengerjakan."))
        assertTrue(prompt.contains("isi baru"))
        assertEquals(mergeId, dao.mission("m1", "acc1")!!.mergeConversationId)
        assertEquals("MERGING", dao.mission("m1", "acc1")!!.status)
    }

    @Test fun startMergeIncludesAllChangedFiles() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        engine.refresh("m1")
        manyChanges = true
        engine.startMerge("m1")
        val prompt = promptOf(posts.last())
        assertTrue(prompt.contains("f0.txt"))
        assertTrue(prompt.contains("f11.txt"))
    }

    @Test fun verifyFlowFinishesMissionOnlyWhenPassed() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        engine.refresh("m1")
        val mergeId = engine.startMerge("m1")
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished")
        assertEquals("READY_TO_VERIFY", engine.refresh("m1").status)

        val verifyId = engine.startVerify("m1")
        val body = JSONObject(posts.last())
        assertEquals(mergeId, body.getString("source_conversation_id"))
        assertEquals("same", body.getString("sandbox_workspace"))
        assertTrue(promptOf(posts.last()).contains("HASIL: LULUS"))
        assertEquals(verifyId, dao.mission("m1", "acc1")!!.verifyConversationId)
        assertEquals("VERIFYING", dao.mission("m1", "acc1")!!.status)

        eventText = "Laporan.\nHASIL: LULUS"
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished") + (verifyId to "finished")
        assertEquals("DONE", engine.refresh("m1").status)
        assertEquals("PASSED", dao.mission("m1", "acc1")!!.verifyVerdict)
    }

    @Test fun verifyFlowReportsFailureWhenVerdictIsGagal() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        engine.refresh("m1")
        val mergeId = engine.startMerge("m1")
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished")
        engine.refresh("m1")
        val verifyId = engine.startVerify("m1")
        eventText = "Masih kurang uji.\nHASIL: GAGAL"
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished") + (verifyId to "finished")
        assertEquals("VERIFY_FAILED", engine.refresh("m1").status)
    }

    @Test fun startMergeWithSameWorkerRunsInSameWorkspaceAndSkipsDiff() = runBlocking {
        insertMission()
        val samePlan = MissionPlan(
            listOf(
                PlannedWorker("kode", "Modul PDF", "Buat modul", dev.rollinkxx.openhands.ui.WORKSPACE_SAME),
                PlannedWorker("uji", "Uji PDF", "Tulis uji"),
            ),
        )
        engine.startWorkers("m1", samePlan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        engine.refresh("m1")
        engine.startMerge("m1")
        val body = JSONObject(posts.last())
        assertEquals("same", body.getString("sandbox_workspace"))
        assertEquals("src1", body.getString("source_conversation_id"))
        val prompt = promptOf(posts.last())
        assertTrue(prompt.contains("sudah ada di workspace ini"))
        assertTrue(prompt.contains("Jangan terapkan ulang"))
        assertEquals(1, Regex("isi baru").findAll(prompt).count())
    }

    @Test fun reverifyAfterFailedVerificationStartsNewCheckerWithPreviousAnswer() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        val ids = dao.workers("m1", "acc1").mapNotNull { it.conversationId }
        execStatus = ids.associateWith { "finished" }
        engine.refresh("m1")
        val mergeId = engine.startMerge("m1")
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished")
        engine.refresh("m1")
        val verifyId = engine.startVerify("m1")
        eventText = "Masih kurang uji.\nHASIL: GAGAL"
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished") + (verifyId to "finished")
        assertEquals("VERIFY_FAILED", engine.refresh("m1").status)

        val secondId = engine.reverify("m1")
        assertTrue(secondId != verifyId)
        val body = JSONObject(posts.last())
        assertEquals(mergeId, body.getString("source_conversation_id"))
        assertEquals("same", body.getString("sandbox_workspace"))
        val prompt = promptOf(posts.last())
        assertTrue(prompt.contains("Masih kurang uji."))
        val saved = dao.mission("m1", "acc1")!!
        assertEquals(secondId, saved.verifyConversationId)
        assertEquals("VERIFYING", saved.status)
        assertNull(saved.verifyVerdict)

        eventText = "Sudah lengkap.\nHASIL: LULUS"
        execStatus = ids.associateWith { "finished" } + (mergeId to "finished") + (secondId to "finished")
        assertEquals("DONE", engine.refresh("m1").status)
        assertEquals("PASSED", dao.mission("m1", "acc1")!!.verifyVerdict)
    }

    @Test fun retryWorkerRestartsFailedWorker() = runBlocking {
        insertMission()
        failFirstStart = true
        engine.startWorkers("m1", plan)
        val failed = dao.workers("m1", "acc1").first()
        assertEquals("FAILED", failed.stage)
        failFirstStart = false
        engine.retryWorker("m1", failed.id)
        val retried = dao.worker(failed.id, "acc1")!!
        assertEquals("RUNNING", retried.stage)
        assertNotNull(retried.conversationId)
    }

    @Test fun addWorkerAppendsWithoutCap() = runBlocking {
        insertMission()
        engine.startWorkers("m1", plan)
        engine.addWorker("m1", PlannedWorker("dok", "Dokumen", "Tulis dokumen"))
        val workers = dao.workers("m1", "acc1")
        assertEquals(3, workers.size)
        assertEquals("Dokumen", workers[2].title)
        assertEquals(2, workers[2].position)
        assertNotNull(workers[2].conversationId)
        engine.addWorker("m1", PlannedWorker("", "", "Tugas empat"))
        engine.addWorker("m1", PlannedWorker("", "", "Tugas lima"))
        engine.addWorker("m1", PlannedWorker("", "", "Tugas enam"))
        val more = dao.workers("m1", "acc1")
        assertEquals(6, more.size)
        assertNotNull(more[5].conversationId)
    }
}

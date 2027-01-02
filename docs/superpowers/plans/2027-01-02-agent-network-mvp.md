# Jaringan Agen MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Satu percakapan sumber memecah tujuan menjadi 2–4 pekerja agen di sandbox yang sama (`workspace = new`), memantau statusnya, lalu membuat satu percakapan penggabung dengan ringkasan dan diff.

**Architecture:** `MissionLogic.kt` berisi fungsi murni (parser rencana, prompt, status). `MissionEngine.kt` menjalankan efek samping (start pekerja lewat `OpenHandsApi`, simpan ke Room `MissionDao`, panggil callback `track` untuk `AgentMonitor`). `MissionScreen.kt` mengatur alur perencana → rencana → pekerja → gabung dan polling 3 detik. Tidak ada perubahan workflow, tidak ada library baru.

**Tech Stack:** Kotlin, Jetpack Compose, Room 2.6.1, MockWebServer 4.12.0, org.json.

**Spec:** `docs/superpowers/specs/2027-01-02-agent-network-mvp.md`

## Global Constraints

- Jangan ubah `.github/workflows/*`.
- Jangan tambah library pihak ketiga atau Firebase.
- Commit/push hanya jika pengguna meminta.
- Semua pekerja dan penggabung dibuat dengan `StartOptions(sourceConversationId = mission.sourceConversationId, sandboxId = mission.sandboxId, sandboxWorkspace = "new")`; `repository` dan `branch` selalu `null` (server mewarisi dari percakapan sumber).
- `MAX_MISSION_WORKERS = 4`, `MERGE_SUMMARY_MAX_CHARS = 4_000`, `MERGE_DIFF_MAX_CHARS = 8_000`.
- Room naik ke versi 5; migrasi `4 → 5` hanya menambah dua tabel, tidak menghapus data lama.
- Layar memakai warna/tipografi yang sudah ada (`Paper`, `Ink`, `Muted`, `Tangerine`, `Coral`, `AppType`, `PaperIconButton`, `PrimaryButton`) dan teks UI berbahasa Indonesia.
- Perintah cek lokal (repo tanpa `gradlew`; pasang env toolchain bila ada):
  `export JAVA_HOME=/tmp/tc/jdk ANDROID_HOME=/tmp/tc/sdk ANDROID_SDK_ROOT=/tmp/tc/sdk; export PATH=$JAVA_HOME/bin:/tmp/tc/gradle-8.10.2/bin:$PATH`
  lalu `gradle :app:testDebugUnitTest`, `gradle :app:compileDebugAndroidTestKotlin`.
- Test instrumented (`MissionDaoTest`, `MissionEngineTest`, `UiFlowTest`) dijalankan di emulator/CI dengan `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=<class>`.

## Review Focus

- Balasan perencana tidak pernah selesai atau pengguna menutup layar: perencanaan berhenti dengan pesan galat setelah batas poll, tidak membuat misi, dan tidak mengirim pekerja.
- Balasan perencana berisi teks lain di sekitar JSON atau lebih dari 4 pekerja: parser mengambil JSON yang benar dan memotong kelebihan; tidak ada crash.
- Satu pekerja gagal dimulai atau sandbox hilang: pekerja itu `FAILED`/`MISSING`, pekerja lain tetap jalan atau selesai, dan `Gabung hasil` tetap tersedia bila ada minimal satu pekerja `DONE`.
- Ketuk ganda tombol mulai/gabung: tombol dinonaktifkan selama proses berjalan sehingga tidak ada misi atau percakapan ganda.
- Kembali dari layar lalu buka lagi: misi terakhir untuk percakapan sumber dimuat ulang dari Room, bukan dibuat baru.

---

### Task 1: Logika misi murni

**Files:**
- Create: `app/src/main/java/dev/rollinkxx/openhands/ui/MissionLogic.kt`
- Test: `app/src/test/java/dev/rollinkxx/openhands/ui/MissionLogicTest.kt`

**Interfaces:**
- Produces:
  - `const val MAX_MISSION_WORKERS = 4`, `const val MERGE_SUMMARY_MAX_CHARS = 4_000`, `const val MERGE_DIFF_MAX_CHARS = 8_000`
  - `enum class WorkerStage { STARTING, RUNNING, WAITING, DONE, FAILED, MISSING }`
  - `enum class MissionStatus { RUNNING, READY_TO_MERGE, MERGING, DONE, FAILED }`
  - `data class PlannedWorker(val role: String, val title: String, val prompt: String)`
  - `data class MissionPlan(val workers: List<PlannedWorker>)`
  - `data class WorkerResult(val title: String, val summary: String?, val diff: String?)`
  - `fun plannerPrompt(goal: String, maxWorkers: Int = MAX_MISSION_WORKERS): String`
  - `fun parseMissionPlan(text: String, maxWorkers: Int = MAX_MISSION_WORKERS): MissionPlan?`
  - `fun latestAssistantText(events: List<JSONObject>): String?`
  - `fun workerStageFor(executionStatus: String?): WorkerStage`
  - `fun deriveMissionStatus(workerStages: List<WorkerStage>, mergeStage: WorkerStage?): MissionStatus`
  - `fun buildMergePrompt(goal: String, workers: List<WorkerResult>): String`

- [ ] **Step 1: Write the failing test** in `MissionLogicTest.kt`

```kotlin
class MissionLogicTest {
    private fun events(vararg texts: Pair<String, String>): List<JSONObject> = texts.map { (role, text) ->
        JSONObject()
            .put("kind", "MessageEvent")
            .put("llm_message", JSONObject().put("role", role)
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))))
    }

    @Test fun parsesPlanFromFencedJsonWithExtraText() {
        val text = "Ini rencananya:\n```json\n{\"workers\":[{\"role\":\"kode\",\"title\":\"Modul PDF\",\"prompt\":\"Buat modul\"},{\"role\":\"uji\",\"title\":\"Uji PDF\",\"prompt\":\"Tulis uji\"}]}\n```\nSemoga membantu."
        val plan = parseMissionPlan(text)
        assertEquals(2, plan!!.workers.size)
        assertEquals("Modul PDF", plan.workers[0].title)
        assertEquals("kode", plan.workers[0].role)
        assertEquals("Tulis uji", plan.workers[1].prompt)
    }

    @Test fun parsesRawJsonAndCapsWorkers() {
        val items = (1..6).joinToString(",") { "{\"prompt\":\"Tugas $it\"}" }
        val plan = parseMissionPlan("{\"workers\":[$items]}")
        assertEquals(4, plan!!.workers.size)
        assertEquals("Pekerja 1", plan.workers[0].title)
        assertEquals("pekerja", plan.workers[0].role)
        assertEquals("Tugas 4", plan.workers[3].prompt)
    }

    @Test fun rejectsBlankPromptsAndMissingWorkers() {
        assertNull(parseMissionPlan("tidak ada json"))
        assertNull(parseMissionPlan("{\"workers\":[{\"prompt\":\"  \"}]}"))
        assertNull(parseMissionPlan("{\"workers\":[]}"))
    }

    @Test fun plannerPromptNamesGoalAndLimit() {
        val prompt = plannerPrompt("Tambahkan ekspor PDF", 3)
        assertTrue(prompt.contains("Tambahkan ekspor PDF"))
        assertTrue(prompt.contains("maksimal 3"))
        assertTrue(prompt.contains("\"workers\""))
    }

    @Test fun workerStageFollowsServerStatuses() {
        assertEquals(WorkerStage.RUNNING, workerStageFor("running"))
        assertEquals(WorkerStage.WAITING, workerStageFor("waiting_for_confirmation"))
        assertEquals(WorkerStage.WAITING, workerStageFor("paused"))
        assertEquals(WorkerStage.FAILED, workerStageFor("error"))
        assertEquals(WorkerStage.FAILED, workerStageFor("failed"))
        assertEquals(WorkerStage.DONE, workerStageFor("finished"))
        assertEquals(WorkerStage.DONE, workerStageFor(null))
    }

    @Test fun missionStatusIsDerivedFromWorkersAndMerge() {
        assertEquals(MissionStatus.RUNNING, deriveMissionStatus(listOf(WorkerStage.RUNNING, WorkerStage.DONE), null))
        assertEquals(MissionStatus.RUNNING, deriveMissionStatus(listOf(WorkerStage.STARTING), null))
        assertEquals(MissionStatus.READY_TO_MERGE, deriveMissionStatus(listOf(WorkerStage.DONE, WorkerStage.FAILED, WorkerStage.MISSING), null))
        assertEquals(MissionStatus.FAILED, deriveMissionStatus(listOf(WorkerStage.FAILED, WorkerStage.MISSING), null))
        assertEquals(MissionStatus.RUNNING, deriveMissionStatus(emptyList(), null))
        assertEquals(MissionStatus.MERGING, deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.RUNNING))
        assertEquals(MissionStatus.MERGING, deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.WAITING))
        assertEquals(MissionStatus.DONE, deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE))
        assertEquals(MissionStatus.FAILED, deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.FAILED))
    }

    @Test fun latestAssistantTextSkipsUserAndToolEvents() {
        val list = events("user" to "Halo", "assistant" to "Jawaban lama", "assistant" to "Jawaban baru")
        assertEquals("Jawaban baru", latestAssistantText(list))
        assertNull(latestAssistantText(emptyList()))
    }

    @Test fun mergePromptCarriesSummaryDiffAndTruncation() {
        val longDiff = "+" + "x".repeat(MERGE_DIFF_MAX_CHARS + 50)
        val prompt = buildMergePrompt("Tujuan besar", listOf(
            WorkerResult("Modul PDF", "Ringkasan kerja", "diff singkat"),
            WorkerResult("Uji", null, longDiff),
        ))
        assertTrue(prompt.contains("Tujuan besar"))
        assertTrue(prompt.contains("Modul PDF"))
        assertTrue(prompt.contains("Ringkasan kerja"))
        assertTrue(prompt.contains("diff singkat"))
        assertTrue(prompt.contains("dipotong"))
    }
}
```

- [ ] **Step 2: Run the test and confirm it fails**

Run: `gradle :app:testDebugUnitTest --tests 'dev.rollinkxx.openhands.ui.MissionLogicTest'`
Expected: compile error, `MissionLogic` symbols do not exist.

- [ ] **Step 3: Implement `MissionLogic.kt` in package `dev.rollinkxx.openhands.ui`**

Rules the tests do not pin:
- `parseMissionPlan`: candidates = fenced blocks (between triple backticks, last one containing `"workers"`), then whole trimmed text if it starts with `{`, then substring from first `{` to last `}`. First candidate that parses to a JSON object with non-empty `workers` array wins. Item requires non-blank `prompt` (else item skipped); `role` defaults `"pekerja"`, `title` defaults `"Pekerja ${index + 1}"`; take first `maxWorkers` valid items; return null when none.
- `plannerPrompt`: Indonesian template containing goal, `maksimal $maxWorkers`, the rules from the spec (batas file tidak tumpang tindih, prompt mandiri, pisah tulis dan baca), and the exact JSON shape `{"workers":[{"role":"kode","title":"Judul singkat","prompt":"Instruksi lengkap"}]}` inside a fenced json block; instruct "Balas HANYA dengan satu blok kode JSON".
- `latestAssistantText`: `buildEntries(events).lastOrNull { it.kind == EntryKind.AGENT }?.text`.
- `workerStageFor`: `running` → RUNNING; `waiting_for_confirmation`, `paused` → WAITING; `error`, `failed` → FAILED; anything else including null/blank → DONE.
- `deriveMissionStatus`: mergeStage non-null wins (RUNNING/STARTING/WAITING → MERGING, DONE → DONE, FAILED/MISSING → FAILED); else any STARTING/RUNNING/WAITING → RUNNING; else empty list → RUNNING; else any DONE → READY_TO_MERGE; else FAILED.
- `buildMergePrompt`: Indonesian instruction to merge the workers' work in the shared sandbox, then per worker a `## <title>` section with `Ringkasan:` (summary clipped to `MERGE_SUMMARY_MAX_CHARS` or `"(tidak ada ringkasan)"`) and `Diff:` (diff clipped to `MERGE_DIFF_MAX_CHARS` or `"(tidak ada diff)"`); clipping appends `\n…(dipotong)`.

- [ ] **Step 4: Run the test and confirm it passes**

Run: the same command as Step 2. Expected: PASS for all 8 tests.

---

### Task 2: Room v5 — misi dan pekerja

**Files:**
- Create: `app/src/main/java/dev/rollinkxx/openhands/data/Mission.kt`
- Modify: `app/src/main/java/dev/rollinkxx/openhands/data/AppDatabase.kt`
- Test: `app/src/androidTest/java/dev/rollinkxx/openhands/data/MissionDaoTest.kt`

**Interfaces:**
- Produces:
  - `@Entity(tableName = "missions", primaryKeys = ["id", "accountId"]) data class Mission(val id: String, val accountId: String, val sourceConversationId: String, val sourceTitle: String?, val sandboxId: String?, val goal: String, val status: String, val mergeConversationId: String? = null, val createdAt: Long, val updatedAt: Long)`
  - `@Entity(tableName = "mission_workers", primaryKeys = ["id", "accountId"]) data class MissionWorker(val id: String, val accountId: String, val missionId: String, val position: Int, val role: String, val title: String, val prompt: String, val conversationId: String? = null, val stage: String, val detail: String? = null, val updatedAt: Long)`
  - `@Dao interface MissionDao` with:
    - `suspend fun upsertMission(mission: Mission)`
    - `suspend fun upsertWorkers(workers: List<MissionWorker>)`
    - `suspend fun mission(id: String, accountId: String): Mission?`
    - `suspend fun latestForSource(sourceConversationId: String, accountId: String): Mission?`
    - `suspend fun workers(missionId: String, accountId: String): List<MissionWorker>`
    - `suspend fun deleteWorkers(missionId: String, accountId: String)`
  - `AppDatabase.version = 5`, `AppDatabase.missionDao(): MissionDao`, `MIGRATION_4_5`.

- [ ] **Step 1: Write the failing test** in `MissionDaoTest.kt`

```kotlin
@RunWith(AndroidJUnit4::class)
class MissionDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: MissionDao

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.missionDao()
    }
    @After fun tearDown() { db.close() }

    @Test fun missionAndWorkersRoundTripPerAccount() = runBlocking {
        val m = Mission("m1", "acc1", "src1", "Judul", "sb1", "Tujuan", "RUNNING", null, 1L, 1L)
        dao.upsertMission(m)
        assertEquals(m, dao.mission("m1", "acc1"))
        assertNull(dao.mission("m1", "acc2"))
        assertEquals(m, dao.latestForSource("src1", "acc1"))

        val w1 = MissionWorker("w1", "acc1", "m1", 0, "kode", "Modul", "Buat modul", null, "STARTING", null, 1L)
        val w2 = MissionWorker("w2", "acc1", "m1", 1, "uji", "Uji", "Tulis uji", "c2", "RUNNING", null, 1L)
        dao.upsertWorkers(listOf(w2, w1))
        assertEquals(listOf("w1", "w2"), dao.workers("m1", "acc1").map { it.id })
        dao.deleteWorkers("m1", "acc1")
        assertEquals(emptyList<MissionWorker>(), dao.workers("m1", "acc1"))
    }
}
```

- [ ] **Step 2: Run the test and confirm it fails**

Run: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.data.MissionDaoTest`
Expected: compile error, `Mission`, `MissionWorker`, `MissionDao` missing.

- [ ] **Step 3: Implement `Mission.kt` and update `AppDatabase.kt`**

Room SQL for `MIGRATION_4_5` must match the entities exactly:

```sql
CREATE TABLE IF NOT EXISTS `missions` (`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `sourceConversationId` TEXT NOT NULL, `sourceTitle` TEXT, `sandboxId` TEXT, `goal` TEXT NOT NULL, `status` TEXT NOT NULL, `mergeConversationId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`, `accountId`))
CREATE TABLE IF NOT EXISTS `mission_workers` (`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `missionId` TEXT NOT NULL, `position` INTEGER NOT NULL, `role` TEXT NOT NULL, `title` TEXT NOT NULL, `prompt` TEXT NOT NULL, `conversationId` TEXT, `stage` TEXT NOT NULL, `detail` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`, `accountId`))
```

Use `@Insert(onConflict = OnConflictStrategy.REPLACE)` for both upserts. `latestForSource` uses `ORDER BY createdAt DESC LIMIT 1`. `workers` uses `ORDER BY position ASC`. Add entities and migration to `@Database`, add `MIGRATION_4_5` to `addMigrations`, bump `version = 5`.

- [ ] **Step 4: Run the test and confirm it passes**

Run: the same command as Step 2 (emulator/CI). Expected: PASS.

Also compile locally: `gradle :app:compileDebugAndroidTestKotlin` → BUILD SUCCESSFUL.

---

### Task 3: Engine misi (mulai pekerja, refresh, gabung)

**Files:**
- Create: `app/src/main/java/dev/rollinkxx/openhands/MissionEngine.kt`
- Test: `app/src/androidTest/java/dev/rollinkxx/openhands/MissionEngineTest.kt`

**Interfaces:**
- Consumes: `MissionLogic` (Task 1), `Mission`, `MissionWorker`, `MissionDao` (Task 2), `OpenHandsApi.startConversation/getStartTask/getConversation/sendMessage/searchEvents/getGitChanges/getGitDiff`, `StartOptions`, `StartTask`.
- Produces:
  - `class MissionEngine(private val api: OpenHandsApi, private val dao: MissionDao, private val accountId: String, private val track: (List<String>) -> Unit = {}, private val startPollMs: Long = 2_000L, private val maxStartPolls: Int = 90)`
  - `suspend fun startWorkers(missionId: String, plan: MissionPlan, onProgress: (MissionWorker) -> Unit = {}): List<MissionWorker>`
  - `suspend fun refresh(missionId: String): Mission`
  - `suspend fun startMerge(missionId: String, onStatus: (String) -> Unit = {}): String`

- [ ] **Step 1: Write the failing test** in `MissionEngineTest.kt`

Setup: `MockWebServer` with a `Dispatcher`, real `OpenHandsApi`, in-memory `AppDatabase`, `MissionDao`; insert mission `Mission("m1", "acc1", "src1", "Judul", "sb1", "Tujuan besar", "RUNNING", null, 1L, 1L)` before each test. Dispatcher behavior:
- `POST /api/v1/app-conversations`: record body strings in a list; if `failFirstStart && posts.size == 1` return `{"id":"t1","status":"ERROR","app_conversation_id":null,"detail":"gagal mulai"}`; else return `{"id":"t${n}","status":"READY","app_conversation_id":"w${n}","detail":null}` with `n = posts.size`.
- `GET /api/v1/app-conversations?ids=...`: parse each id from `ids`; return `[{"id":"w1","title":"W1","sandbox_id":"sb1","sandbox_status":"RUNNING","execution_status":"<map[w1] ?: running>","updated_at":"2027-01-02T00:00:00Z"}]` (one object per id). `@Volatile var execStatus: Map<String, String> = emptyMap()`.
- `GET /api/v1/conversation/<id>/events/search`: `{"items":[{"id":"e1","kind":"MessageEvent","llm_message":{"role":"assistant","content":[{"type":"text","text":"Selesai mengerjakan."}]},"timestamp":"2027-01-02T00:00:00Z"}],"next_page_id":null}`.
- `GET /api/v1/app-conversations/<id>/git/changes`: `[{"path":"a.txt","status":"M"}]`.
- `GET /api/v1/app-conversations/<id>/git/diff`: `{"diff":"@@ -0,0 +1 @@\\n+isi baru","modified":"isi baru","original":""}`.
- other paths: 404.

Tests (use `plan = MissionPlan(listOf(PlannedWorker("kode","Modul PDF","Buat modul"), PlannedWorker("uji","Uji PDF","Tulis uji")))`; `engine = MissionEngine(api, dao, "acc1", track = { tracked.addAll(it) })`):

```kotlin
@Test fun startWorkersUsesSharedSandboxAndPersistsIds() = runBlocking {
    val workers = engine.startWorkers("m1", plan)
    assertEquals(listOf("w1", "w2"), workers.map { it.conversationId })
    assertEquals(listOf("RUNNING", "RUNNING"), workers.map { it.stage })
    assertEquals(listOf("w1", "w2"), tracked)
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
    failFirstStart = true
    val workers = engine.startWorkers("m1", plan)
    assertEquals("FAILED", workers[0].stage)
    assertEquals("gagal mulai", workers[0].detail)
    assertEquals("RUNNING", workers[1].stage)
    assertEquals("w2", workers[1].conversationId)
}

@Test fun refreshMarksReadyToMergeWhenAllWorkersDone() = runBlocking {
    engine.startWorkers("m1", plan)
    execStatus = mapOf("w1" to "finished", "w2" to "finished")
    assertEquals("READY_TO_MERGE", engine.refresh("m1").status)
    execStatus = mapOf("w1" to "running", "w2" to "finished")
    assertEquals("RUNNING", engine.refresh("m1").status)
}

@Test fun startMergeSendsSummaryAndDiffAndStoresMergeId() = runBlocking {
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
```

- [ ] **Step 2: Run the test and confirm it fails**

Run: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.MissionEngineTest`
Expected: compile error, `MissionEngine` missing.

- [ ] **Step 3: Implement `MissionEngine.kt`**

- Private helper `awaitStart(task: StartTask, onStatus: (String) -> Unit): StartTask`: while status not `READY`/`ERROR` and attempts < `maxStartPolls`, `onStatus(task.status)`, `delay(startPollMs)`, `getStartTask(task.id)` (throw `IllegalStateException("Status memulai tidak ditemukan.")` when null). Return the last task.
- `startWorkers`: load mission (`error("Misi tidak ditemukan.")`); build worker rows from `plan.workers` with new UUID ids, `position = index`, `stage = WorkerStage.STARTING.name`, `updatedAt = now`; `dao.deleteWorkers` then `dao.upsertWorkers`; if `sandboxId` not blank and `api.getConversation(sourceConversationId)?.sandboxStatus.equals("PAUSED", ignoreCase = true)`, try `api.resumeSandbox(sandboxId)` ignoring errors. Then for each row sequentially: call `api.startConversation(prompt = row.prompt, repository = null, branch = null, title = row.title, options = StartOptions(sourceConversationId = mission.sourceConversationId, sandboxId = mission.sandboxId, sandboxWorkspace = "new"))`, `awaitStart`, then on `READY` with non-blank `appConversationId` set `conversationId`, `stage = RUNNING.name`, `detail = null` and call `track(listOf(id))`; on `ERROR` or blank id set `stage = FAILED.name`, `detail = task.detail ?: "Gagal memulai pekerja."`; catch `CancellationException` rethrow, catch other `Exception` set `FAILED` with `e.message ?: "Gagal memulai pekerja."`. Upsert the row after each worker and call `onProgress(row)`. After all, call `refresh(missionId)` and return the refreshed worker list from `dao.workers`.
- `refresh`: load mission and workers; update each worker with `conversationId != null` by fetching `api.getConversation(id)`: null → `MISSING`; sandbox status `ERROR`/`MISSING` → `FAILED` with `detail = "Sandbox ${conv.sandboxStatus}"`; else `workerStageFor(conv.executionStatus)`; network error (except `CancellationException`) keeps the old stage. Upsert updated workers. If `mission.mergeConversationId != null`: fetch its conversation; on error return mission with only `updatedAt` updated (keep status); null → mergeStage = MISSING; else `workerStageFor(executionStatus)` (sandbox error → FAILED). Compute `status = deriveMissionStatus(stages, mergeStage).name`, save `mission.copy(status = status, updatedAt = now)`, return it.
- `startMerge`: load mission and workers; take workers with `conversationId != null && stage == WorkerStage.DONE.name`; if none throw `IllegalStateException("Belum ada pekerjaan yang selesai.")`. For each, `summary = try { latestAssistantText(api.searchEvents(id, limit = 30).items) } catch (...) { null }`, `changes = try { api.getGitChanges(id) } catch (...) { emptyList() }`, `diff = changes.take(10).mapNotNull { c -> try { api.getGitDiff(id, c.path).diff.takeIf { it.isNotBlank() } } catch (...) { null } }.joinToString("\n").ifBlank { null }`; build `WorkerResult(worker.title, summary, diff)`. Prompt = `buildMergePrompt(mission.goal, results)`. Start conversation with `title = "Gabung: ${mission.sourceTitle?.take(40) ?: mission.goal.take(40)}"` and same `StartOptions(sourceConversationId, sandboxId, sandboxWorkspace = "new")`, `awaitStart` with `onStatus`; require `READY` and non-blank id else throw `IllegalStateException(task.detail ?: "Gagal memulai penggabung.")`. Save mission `mergeConversationId = id`, `status = MERGING.name`, `updatedAt = now`; call `track(listOf(id))`; return id.

- [ ] **Step 4: Run the test and confirm it passes**

Run: the same command as Step 2 (emulator/CI). Expected: PASS for all 4 tests.

Also compile locally: `gradle :app:compileDebugAndroidTestKotlin` → BUILD SUCCESSFUL.

---

### Task 4: Layar Misi dan navigasi

**Files:**
- Create: `app/src/main/java/dev/rollinkxx/openhands/ui/MissionScreen.kt`
- Modify: `app/src/main/java/dev/rollinkxx/openhands/ui/ConversationsScreen.kt`
- Modify: `app/src/main/java/dev/rollinkxx/openhands/ui/App.kt`
- Modify: `app/src/androidTest/java/dev/rollinkxx/openhands/UiFlowTest.kt`
- Modify: `README.md`

**Interfaces:**
- Consumes: `MissionLogic` (Task 1), `MissionDao`/`AppDatabase` (Task 2), `MissionEngine` (Task 3).
- Produces:
  - `@Composable fun MissionScreen(api: OpenHandsApi, accountId: String, sourceConversationId: String, sourceTitle: String?, sandboxId: String?, onBack: () -> Unit, onOpenConversation: (String) -> Unit)`
  - `ConversationsScreen` gets new parameter `onMission: (WorkspaceLaunch) -> Unit = {}`; long-press sheet adds item `"Jaringan agen"` with hint `"Pecah tujuan jadi beberapa agen yang bekerja bersamaan di sandbox ini."` that calls `onMission(WorkspaceLaunch(...))` using the same fields as the workspace items.
  - `App.kt` holds `var missionSource by remember { mutableStateOf<WorkspaceLaunch?>(null) }`; when non-null renders `MissionScreen(api, accountId = activeAccountId.orEmpty(), sourceConversationId = missionSource.sourceConversationId, sourceTitle = missionSource.sourceTitle, sandboxId = missionSource.sandboxId, onBack = { missionSource = null }, onOpenConversation = { id -> missionSource = null; openConversationId = id })` before `showNewConversation`. Reset `missionSource = null` on account switch, logout, and add/edit account.

- [ ] **Step 1: Write the failing UI test** in `UiFlowTest.kt`

```kotlin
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
```

- [ ] **Step 2: Run the test and confirm it fails**

Run: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.UiFlowTest#longPressConversationOffersAgentNetwork`
Expected: fails because "Jaringan agen" is not in the sheet.

- [ ] **Step 3: Implement `MissionScreen.kt`**

State in the composable (`remember`, `mutableStateOf`):
- `dao = remember { AppDatabase.get(context).missionDao() }`, `engine = remember(api, accountId) { MissionEngine(api, dao, accountId, track = { ids -> AgentMonitor.trackAll(context, ids) }) }`
- `mission by remember { mutableStateOf<Mission?>(null) }`, `workers by remember { mutableStateOf<List<MissionWorker>>(emptyList()) }`, `goal`, `plan: MissionPlan?`, `busy: Boolean`, `statusText`, `error: String?`.
- `LaunchedEffect(sourceConversationId, accountId)`: load `dao.latestForSource(sourceConversationId, accountId)`; set mission, workers, goal = mission?.goal.orEmpty().
- `LaunchedEffect(mission?.id, mission?.status)`: if mission exists and status is `RUNNING` or `MERGING`, loop: `delay(3_000)`; `val fresh = engine.refresh(id)` (catch other exceptions → `continue`); `mission = fresh`; `workers = dao.workers(id, accountId)`; `break` when `fresh.status` is not `RUNNING` and not `MERGING`. Leaving composition cancels the effect.

UI (Column with `statusBarsPadding` and `navigationBarsPadding`, background `Paper`, 16.dp horizontal padding):
- Header row: `PaperIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", onBack)` + Text `"Misi agen"` (`AppType.message`, bold, `Ink`) + subtitle `sourceTitle ?: sourceConversationId`.
- No mission yet (`mission == null`): label `"Tujuan misi"`, `OutlinedTextField` placeholder `"Tulis tujuan besar..."`, `PrimaryButton("Buat rencana", enabled = !busy && goal.isNotBlank())`.
- `plan == null && busy`: `CircularProgressIndicator` + `statusText`.
- `plan != null && mission == null`: Text `"Rencana (${plan.workers.size} pekerja)"`; one card per worker with title (bold), role (meta, `Muted`), prompt (body, max 4 lines with ellipsis); `PrimaryButton("Mulai ${plan.workers.size} pekerja", enabled = !busy)`; secondary text button `"Susun ulang"` resets `plan = null`.
- Mission exists: status line from `mission.status` (`RUNNING` → "Misi berjalan", `READY_TO_MERGE` → "Semua pekerja selesai", `MERGING` → "Agen penggabung sedang bekerja...", `DONE` → "Misi selesai", `FAILED` → "Misi gagal"); worker cards show title, role, stage label (`STARTING` → "menyiapkan", `RUNNING` → "bekerja", `WAITING` → "menunggu keputusan", `DONE` → "selesai", `FAILED` → "gagal", `MISSING` → "hilang"), and `detail` if present; card is clickable when `conversationId != null` and calls `onOpenConversation(conversationId)`.
- Actions by status: `READY_TO_MERGE` → `PrimaryButton("Gabung hasil", enabled = !busy)`; `MERGING`/`DONE` with `mergeConversationId != null` → `PrimaryButton("Buka penggabung") { onOpenConversation(id) }`; any status → text button `"Muat ulang"` calling refresh.
- `error != null` → Text error in `Coral`/`ErrorRed`.

Behavior functions inside composable:
- `plan()` (scope.launch): guard `busy`; `busy = true`; baseline = `try { latestAssistantText(api.searchEvents(sourceConversationId, limit = 10).items) } catch { null }`; `api.sendMessage(sourceConversationId, plannerPrompt(goal.trim()))`; loop up to 150: `delay(2_000)`; `statusText = "Agen menyusun rencana..."`; `conv = api.getConversation(sourceConversationId)`; if `conv?.executionStatus?.lowercase()` in `running`, `paused`, `waiting_for_confirmation` continue; `text = latestAssistantText(api.searchEvents(sourceConversationId, limit = 30).items)`; if `text == null || text == baseline` continue; `val parsed = parseMissionPlan(text)`; if parsed != null set `plan = parsed`, `busy = false`, return; else retry up to 3 idle checks then set `error = "Rencana tidak bisa dibaca. Coba lagi."`. On timeout: `error = "Agen belum selesai menyusun rencana. Buka percakapan sumber lalu coba lagi."`. Catch `CancellationException` rethrow; other exceptions set `error = e.message ?: "Gagal menyusun rencana."`; always `busy = false` (finally) when done/failed.
- `start(plan)` (scope.launch): guard `busy`; `busy = true`; create `Mission(id = UUID.randomUUID().toString(), accountId, sourceConversationId, sourceTitle, sandboxId, goal = goal.trim(), status = MissionStatus.RUNNING.name, createdAt = now, updatedAt = now)`; `dao.upsertMission(m)`; set `mission = m`; call `engine.startWorkers(m.id, plan)`; `workers = dao.workers(m.id, accountId)`; `mission = dao.mission(m.id, accountId) ?: m`; catch sets `error`; finally `busy = false`.
- `merge()` (scope.launch): guard `busy`; `busy = true`; `val id = engine.startMerge(m.id)`; reload mission/workers (status MERGING); on success maybe immediately `onOpenConversation(id)` is NOT automatic; show button "Buka penggabung". Catch sets `error`; finally `busy = false`.

Use existing `OutlinedTextField` styling from `NewConversationScreen.kt` (copy its colors/shape locally or reuse its private helper if public — do not change unrelated composables).

- [ ] **Step 4: Wire `ConversationsScreen.kt` and `App.kt`**

Add `onMission: (WorkspaceLaunch) -> Unit = {}` to `ConversationsScreen`, add the sheet item in the `PaperSheet` block next to the `WorkspaceMode` loop (before "Ganti nama"), pass `onMission` from `App.kt`. In `App.kt` add `missionSource` state, reset it in `switchAccount`, `onLogout`, `onDone` of setup, and render `MissionScreen` when non-null (see Interfaces). Ensure the `when` branch order keeps `conversationId != null` → ChatScreen first, then `missionSource != null` → MissionScreen, then `showNewConversation`.

- [ ] **Step 5: Update `README.md`**

Add one bullet under the features list (near the workspace long-press bullet): "Long-press a conversation → **Jaringan agen** splits a goal into up to 4 worker conversations in the same sandbox (`sandbox_workspace=new`), tracks them, and starts one merge conversation with their summaries and diffs."

- [ ] **Step 6: Run the test and compile checks**

Run: `gradle :app:compileDebugAndroidTestKotlin` and `gradle :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL, all unit tests pass.
Run on emulator/CI: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.UiFlowTest#longPressConversationOffersAgentNetwork`
Expected: PASS.

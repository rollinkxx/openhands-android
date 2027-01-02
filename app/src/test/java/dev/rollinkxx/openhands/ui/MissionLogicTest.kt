package dev.rollinkxx.openhands.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun parsesAllWorkersWithoutCapAndNormalizesWorkspace() {
        val items = (1..6).joinToString(",") { i ->
            val workspace = when (i) {
                2 -> ",\"workspace\":\"same\""
                3 -> ",\"workspace\":\"lain\""
                else -> ""
            }
            "{\"prompt\":\"Tugas $i\"$workspace}"
        }
        val plan = parseMissionPlan("{\"workers\":[$items]}")
        assertEquals(6, plan!!.workers.size)
        assertEquals("Pekerja 1", plan.workers[0].title)
        assertEquals("pekerja", plan.workers[0].role)
        assertEquals(WORKSPACE_NEW, plan.workers[0].workspace)
        assertEquals(WORKSPACE_SAME, plan.workers[1].workspace)
        assertEquals(WORKSPACE_NEW, plan.workers[2].workspace)
        assertEquals("Tugas 6", plan.workers[5].prompt)
    }

    @Test fun rejectsBlankPromptsAndMissingWorkers() {
        assertNull(parseMissionPlan("tidak ada json"))
        assertNull(parseMissionPlan("{\"workers\":[{\"prompt\":\"  \"}]}"))
        assertNull(parseMissionPlan("{\"workers\":[]}"))
    }

    @Test fun plannerPromptNamesGoalAndLetsPlannerChooseWorkersAndWorkspace() {
        val prompt = plannerPrompt("Tambahkan ekspor PDF")
        assertTrue(prompt.contains("Tambahkan ekspor PDF"))
        assertTrue(prompt.contains("Tidak ada batas jumlah"))
        assertTrue(prompt.contains("\"workspace\""))
        assertTrue(prompt.contains("\"same\""))
        assertTrue(prompt.contains("\"new\""))
        assertTrue(prompt.contains("\"workers\""))
    }

    @Test fun normalizedWorkerFillsDefaultsAndValidatesPlan() {
        val normalized = normalizedWorker(PlannedWorker("  ", "  ", "  Buat modul  "), 2)
        assertEquals("pekerja", normalized.role)
        assertEquals("Pekerja 3", normalized.title)
        assertEquals("Buat modul", normalized.prompt)
        assertEquals(WORKSPACE_NEW, normalized.workspace)
        assertEquals(WORKSPACE_SAME, normalizedWorker(PlannedWorker("kode", "J", "P", " SAME "), 0).workspace)
        assertEquals(WORKSPACE_NEW, normalizedWorker(PlannedWorker("kode", "J", "P", "lain"), 0).workspace)
        assertTrue(isValidPlan(listOf(normalized)))
        assertTrue(isValidPlan((1..10).map { PlannedWorker("kode", "J$it", "Tugas $it") }))
        assertFalse(isValidPlan(emptyList()))
        assertFalse(isValidPlan(listOf(PlannedWorker("kode", "Judul", "  "))))
        assertFalse(isValidPlan(listOf(PlannedWorker("kode", "Judul", "Tugas", "lain"))))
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
        assertEquals(MissionStatus.READY_TO_VERIFY, deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE))
        assertEquals(MissionStatus.FAILED, deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.FAILED))
    }

    @Test fun missionStatusFollowsVerificationStage() {
        assertEquals(
            MissionStatus.VERIFYING,
            deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE, WorkerStage.RUNNING),
        )
        assertEquals(
            MissionStatus.VERIFYING,
            deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE, WorkerStage.WAITING),
        )
        assertEquals(
            MissionStatus.DONE,
            deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE, WorkerStage.DONE, VerifyVerdict.PASSED.name),
        )
        assertEquals(
            MissionStatus.VERIFY_FAILED,
            deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE, WorkerStage.DONE, VerifyVerdict.FAILED.name),
        )
        assertEquals(
            MissionStatus.VERIFY_FAILED,
            deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE, WorkerStage.DONE, null),
        )
        assertEquals(
            MissionStatus.VERIFY_FAILED,
            deriveMissionStatus(listOf(WorkerStage.DONE), WorkerStage.DONE, WorkerStage.MISSING),
        )
    }

    @Test fun verifyVerdictReadsLastVerdictLine() {
        assertNull(parseVerifyVerdict(null))
        assertNull(parseVerifyVerdict("Semua tes lulus tanpa baris penanda."))
        assertEquals(VerifyVerdict.PASSED, parseVerifyVerdict("Laporan.\nhasil: lulus"))
        assertEquals(VerifyVerdict.FAILED, parseVerifyVerdict("Ada yang kurang.\nHASIL: GAGAL\nCatatan lain"))
        assertEquals(
            VerifyVerdict.FAILED,
            parseVerifyVerdict("HASIL: LULUS\nRupanya salah.\nHASIL: GAGAL"),
        )
    }

    @Test fun verifyPromptNamesGoalAndVerdictLines() {
        val prompt = buildVerifyPrompt("Tambahkan ekspor PDF")
        assertTrue(prompt.contains("Tambahkan ekspor PDF"))
        assertTrue(prompt.contains("HASIL: LULUS"))
        assertTrue(prompt.contains("HASIL: GAGAL"))
    }

    @Test fun latestAssistantTextSkipsUserAndToolEvents() {
        val list = events("user" to "Halo", "assistant" to "Jawaban lama", "assistant" to "Jawaban baru")
        assertEquals("Jawaban baru", latestAssistantText(list))
        assertNull(latestAssistantText(emptyList()))
    }

    @Test fun workerQuestionIsTrimmedAndClipped() {
        assertNull(workerQuestion("   "))
        val long = "x".repeat(WORKER_QUESTION_MAX_CHARS + 20)
        val clipped = workerQuestion(long)!!
        assertTrue(clipped.contains("…"))
        assertTrue(clipped.length <= WORKER_QUESTION_MAX_CHARS + 3)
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

    @Test fun mergePromptSkipsDiffForSameWorkspaceWorkers() {
        val results = listOf(
            WorkerResult("Modul PDF", "Ringkasan baru", "diff baru", WORKSPACE_NEW),
            WorkerResult("Penyesuaian", "Ringkasan sama", "diff sumber", WORKSPACE_SAME),
        )
        assertEquals(WORKSPACE_SAME, mergeWorkspaceFor(results))
        assertEquals(WORKSPACE_NEW, mergeWorkspaceFor(listOf(results[0])))
        val prompt = buildMergePrompt("Tujuan besar", results)
        assertTrue(prompt.contains("sudah ada di workspace ini"))
        assertTrue(prompt.contains("Jangan terapkan ulang"))
        assertTrue(prompt.contains("diff baru"))
        assertFalse(prompt.contains("diff sumber"))
        assertTrue(prompt.contains("Ringkasan sama"))
    }

    @Test fun verifyPromptCarriesPreviousFailure() {
        val prompt = buildVerifyPrompt("Tujuan", "Masih kurang uji.\nHASIL: GAGAL")
        assertTrue(prompt.contains("Pemeriksaan sebelumnya"))
        assertTrue(prompt.contains("Masih kurang uji."))
        assertTrue(prompt.contains("HASIL: LULUS"))
        assertFalse(buildVerifyPrompt("Tujuan").contains("Pemeriksaan sebelumnya"))
    }
}

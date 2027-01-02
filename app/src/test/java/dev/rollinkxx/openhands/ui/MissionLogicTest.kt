package dev.rollinkxx.openhands.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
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

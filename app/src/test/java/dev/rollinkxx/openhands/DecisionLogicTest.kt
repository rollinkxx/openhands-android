package dev.rollinkxx.openhands

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DecisionLogicTest {
    private fun ask(id: String, question: String) = JSONObject()
        .put("id", id)
        .put("kind", "ActionEvent")
        .put("tool_name", "ask_user")
        .put("action", JSONObject().put("kind", "AskUserAction").put("question", question))

    private fun answer(askId: String) = JSONObject()
        .put("id", "ans-$askId")
        .put("kind", "AskUserAnswerEvent")
        .put("ask_id", askId)

    private fun userMessage() = JSONObject()
        .put("id", "m-user")
        .put("kind", "MessageEvent")
        .put("llm_message", JSONObject().put("role", "user").put("content", JSONArray()))

    @Test
    fun unansweredAskUserIsAPendingQuestion() {
        assertEquals(
            "Pilih branch?",
            pendingAskUser(listOf(ask("a1", "Pilih branch?"))),
        )
    }

    @Test
    fun answerOrObservationClearsTheQuestion() {
        assertNull(pendingAskUser(listOf(ask("a1", "Pilih branch?"), answer("a1"))))
        val observed = JSONObject()
            .put("id", "o1")
            .put("kind", "ObservationEvent")
            .put("action_id", "a1")
        assertNull(pendingAskUser(listOf(ask("a1", "Pilih branch?"), observed)))
    }

    @Test
    fun aNewUserMessageClearsAnOldQuestionAndTheNewestQuestionWins() {
        assertNull(pendingAskUser(listOf(ask("a1", "Lama?"), userMessage())))
        assertEquals(
            "Baru?",
            pendingAskUser(listOf(ask("a1", "Lama?"), ask("a2", "Baru?"))),
        )
    }

    @Test
    fun blankQuestionStillProducesReadableFallback() {
        assertNotNull(pendingAskUser(listOf(ask("a1", ""))))
        assertEquals("Agen bertanya dan menunggu jawaban.", pendingAskUser(listOf(ask("a1", ""))))
    }

    @Test
    fun confirmationStatusIsADecisionButRunningWithoutQuestionIsNot() {
        assertEquals(
            AgentDecision(AgentDecisionKind.CONFIRMATION, null),
            decisionFor("waiting_for_confirmation", emptyList()),
        )
        assertNull(decisionFor("running", emptyList()))
        assertEquals(
            AgentDecision(AgentDecisionKind.QUESTION, "Hapus file?"),
            decisionFor("running", listOf(ask("a1", "Hapus file?"))),
        )
        assertNull(decisionFor("finished", listOf(ask("a1", "Hapus file?"))))
        assertNull(decisionFor("error", listOf(ask("a1", "Hapus file?"))))
    }
}

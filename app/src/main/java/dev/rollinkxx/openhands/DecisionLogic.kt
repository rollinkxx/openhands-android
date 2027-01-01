package dev.rollinkxx.openhands

import org.json.JSONObject

/** Why an agent is waiting for the user. */
enum class AgentDecisionKind { CONFIRMATION, QUESTION }

data class AgentDecision(val kind: AgentDecisionKind, val question: String?)

/**
 * A pending question from the `ask_user` tool, or null when the agent is not waiting for an answer.
 *
 * Events are read oldest first. A question stays pending until the agent gets an answer
 * (AskUserAnswerEvent with the same ask_id), the tool call is observed, or the user sends a new
 * message. The newest unanswered question wins.
 */
fun pendingAskUser(events: List<JSONObject>): String? {
    val pending = LinkedHashMap<String, String>()
    for (e in events) {
        when (e.optString("kind")) {
            "ActionEvent" -> {
                val action = e.optJSONObject("action")
                val tool = e.optString("tool_name")
                val isAsk = tool == "ask_user" || action?.optString("kind") == "AskUserAction"
                if (isAsk) {
                    val id = e.optString("id")
                    if (id.isNotBlank()) pending[id] = action?.optString("question").orEmpty()
                }
            }
            "AskUserAnswerEvent" -> {
                val askId = e.optString("ask_id")
                if (askId.isNotBlank()) pending.remove(askId) else pending.clear()
            }
            "ObservationEvent" -> {
                val actionId = e.optString("action_id")
                if (actionId.isNotBlank()) pending.remove(actionId)
            }
            "MessageEvent" -> {
                val role = e.optJSONObject("llm_message")?.optString("role")
                if (role == "user" || e.optString("source") == "user") pending.clear()
            }
        }
    }
    if (pending.isEmpty()) return null
    val question = pending.values.lastOrNull()?.trim().orEmpty()
    return question.ifBlank { "Agen bertanya dan menunggu jawaban." }
}

/**
 * Classifies a conversation snapshot. Returns a decision when the agent waits for the user, and
 * null when it is running, finished or failed.
 */
fun decisionFor(executionStatus: String?, lastEvents: List<JSONObject>): AgentDecision? = when (executionStatus?.lowercase()) {
    "waiting_for_confirmation" -> AgentDecision(AgentDecisionKind.CONFIRMATION, null)
    "running", "paused" -> pendingAskUser(lastEvents)?.let { AgentDecision(AgentDecisionKind.QUESTION, it) }
    else -> null
}

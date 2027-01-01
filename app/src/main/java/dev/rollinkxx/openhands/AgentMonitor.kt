package dev.rollinkxx.openhands

import android.content.Context
import dev.rollinkxx.openhands.data.OpenHandsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A tracked conversation that needs attention: either it stopped, or it is waiting for a decision
 * from the user ([decision] is set and the conversation stays tracked until it moves on).
 * [notify] is false when the conversation disappeared.
 */
data class FinishedAgent(
    val id: String,
    val title: String?,
    val notify: Boolean,
    val decision: AgentDecision? = null,
)

/**
 * Shared state for running conversations. The foreground service and the WorkManager
 * fallback both use this object, so a finished conversation is handled only once.
 */
object AgentMonitor {
    const val WATCH_PREFS = "openhands_agent_watch"
    private const val KEY_RUNNING = "running_ids"
    private const val KEY_DECISION_NOTIFIED = "decision_notified_ids"
    private val mutex = Mutex()

    /** One notification per distinct decision: same id with a new kind or question notifies again. */
    private fun decisionKey(id: String, decision: AgentDecision): String =
        id + "\n" + decision.kind.name + "\n" + decision.question.orEmpty()

    private fun forgetDecisions(notified: MutableSet<String>, id: String) {
        notified.removeAll { it.startsWith(id + "\n") }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(WATCH_PREFS, Context.MODE_PRIVATE)

    fun tracked(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_RUNNING, emptySet()).orEmpty().toSet()

    fun track(context: Context, conversationId: String) {
        if (conversationId.isBlank()) return
        val ids = tracked(context).toMutableSet()
        if (ids.add(conversationId)) save(context, ids)
    }

    fun trackAll(context: Context, ids: Collection<String>) {
        val current = tracked(context).toMutableSet()
        var changed = false
        for (id in ids) {
            if (id.isNotBlank() && current.add(id)) changed = true
        }
        if (changed) save(context, current)
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_RUNNING).remove(KEY_DECISION_NOTIFIED).apply()
    }

    private fun save(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_RUNNING, ids).apply()
    }

    /**
     * Checks every tracked conversation. Finished ids are removed from the tracked set
     * before they are returned. Network errors keep the id for the next check.
     */
    suspend fun check(context: Context, api: OpenHandsApi): List<FinishedAgent> = mutex.withLock {
        val ids = tracked(context)
        if (ids.isEmpty()) return emptyList()
        val remaining = LinkedHashSet<String>()
        val finished = ArrayList<FinishedAgent>()
        val notified = prefs(context).getStringSet(KEY_DECISION_NOTIFIED, emptySet()).orEmpty().toMutableSet()
        for (id in ids) {
            val conv = try {
                api.getConversation(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                remaining.add(id)
                continue
            }
            if (conv == null) {
                forgetDecisions(notified, id)
                finished.add(FinishedAgent(id, null, false))
                continue
            }
            val status = conv.executionStatus?.lowercase().orEmpty()
            if (status == "running" || status == "paused") {
                // The agent can ask a question while the task still counts as running. One small
                // events page tells us whether the ask_user tool is waiting for an answer.
                val events = try {
                    api.searchEvents(id, limit = 10).items
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                val question = pendingAskUser(events)
                if (question != null) {
                    val decision = AgentDecision(AgentDecisionKind.QUESTION, question)
                    if (notified.add(decisionKey(id, decision))) {
                        finished.add(FinishedAgent(id, conv.title, true, decision))
                    }
                    remaining.add(id)
                } else if (status == "running") {
                    forgetDecisions(notified, id)
                    remaining.add(id)
                } else {
                    // Paused with no pending question: the agent stopped, same as before.
                    forgetDecisions(notified, id)
                    finished.add(FinishedAgent(id, conv.title, true))
                }
                continue
            }
            if (status == "waiting_for_confirmation") {
                val decision = AgentDecision(AgentDecisionKind.CONFIRMATION, null)
                if (notified.add(decisionKey(id, decision))) {
                    finished.add(FinishedAgent(id, conv.title, true, decision))
                }
                remaining.add(id)
                continue
            }
            forgetDecisions(notified, id)
            finished.add(FinishedAgent(id, conv.title, true))
        }
        save(context, remaining)
        prefs(context).edit().putStringSet(KEY_DECISION_NOTIFIED, notified).apply()
        finished
    }
}

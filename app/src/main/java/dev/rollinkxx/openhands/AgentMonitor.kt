package dev.rollinkxx.openhands

import android.content.Context
import dev.rollinkxx.openhands.data.OpenHandsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A tracked conversation that is no longer running. [notify] is false when it disappeared. */
data class FinishedAgent(val id: String, val title: String?, val notify: Boolean)

/**
 * Shared state for running conversations. The foreground service and the WorkManager
 * fallback both use this object, so a finished conversation is handled only once.
 */
object AgentMonitor {
    const val WATCH_PREFS = "openhands_agent_watch"
    private const val KEY_RUNNING = "running_ids"
    private val mutex = Mutex()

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
        prefs(context).edit().remove(KEY_RUNNING).apply()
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
        for (id in ids) {
            val conv = try {
                api.getConversation(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                remaining.add(id)
                continue
            }
            when {
                conv == null -> finished.add(FinishedAgent(id, null, false))
                conv.executionStatus != "running" -> finished.add(FinishedAgent(id, conv.title, true))
                else -> remaining.add(id)
            }
        }
        save(context, remaining)
        finished
    }
}

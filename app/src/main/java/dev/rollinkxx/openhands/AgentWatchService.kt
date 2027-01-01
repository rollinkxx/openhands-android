package dev.rollinkxx.openhands

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that polls tracked running conversations every [pollIntervalMs].
 * It starts only from a visible screen and stops itself when nothing is tracked.
 */
class AgentWatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_CONVERSATION_ID)?.let { AgentMonitor.track(this, it) }
        val tracked = AgentMonitor.tracked(this)
        if (tracked.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = AgentNotifications.runningNotification(this, tracked.first(), tracked.size)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                AgentNotifications.RUNNING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(AgentNotifications.RUNNING_NOTIFICATION_ID, notification)
        }
        if (pollJob?.isActive != true) {
            pollJob = scope.launch { pollLoop() }
        }
        return START_STICKY
    }

    private suspend fun pollLoop() {
        while (scope.isActive && AgentMonitor.tracked(this).isNotEmpty()) {
            delay(pollIntervalMs)
            val settings = SettingsStore(this).load() ?: break
            val api = OpenHandsApi(settings.baseUrl, settings.apiKey)
            val finished = try {
                AgentMonitor.check(this, api)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            for (agent in finished) {
                if (!agent.notify) continue
                if (agent.decision != null) {
                    AgentNotifications.notifyNeedsDecision(this, agent.id, agent.title, agent.decision)
                } else {
                    AgentNotifications.notifyFinished(this, agent.id, agent.title)
                }
            }
            val left = AgentMonitor.tracked(this)
            if (left.isEmpty()) break
            try {
                NotificationManagerCompat.from(this).notify(
                    AgentNotifications.RUNNING_NOTIFICATION_ID,
                    AgentNotifications.runningNotification(this, left.first(), left.size),
                )
            } catch (_: SecurityException) {
                // Notification permission was revoked; keep polling.
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_CONVERSATION_ID = "conversation_id"

        /** Tests only override this. The default is 30 seconds. */
        @Volatile
        var pollIntervalMs: Long = 30_000

        @Volatile
        var running: Boolean = false

        fun start(context: Context, conversationId: String) {
            val intent = Intent(context, AgentWatchService::class.java)
                .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

package dev.rollinkxx.openhands

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.rollinkxx.openhands.data.OpenHandsApi
import dev.rollinkxx.openhands.data.SettingsStore
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Fallback check every 15 minutes. The foreground service does the fast polling. */
class AgentWatchWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val store = SettingsStore(applicationContext)
        val settings = store.load() ?: return Result.success()
        val api = OpenHandsApi(settings.baseUrl, settings.apiKey)

        val conversations = try {
            api.searchConversations(limit = 30).items
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        }

        AgentMonitor.trackAll(
            applicationContext,
            conversations.filter { it.executionStatus == "running" }.map { it.id },
        )
        val finished = try {
            AgentMonitor.check(applicationContext, api)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        }
        for (agent in finished) {
            if (!agent.notify) continue
            if (agent.decision != null) {
                AgentNotifications.notifyNeedsDecision(applicationContext, agent.id, agent.title, agent.decision)
            } else {
                AgentNotifications.notifyFinished(applicationContext, agent.id, agent.title)
            }
        }
        return Result.success()
    }
}

/** Local notifications for running and finished agents. No server push is needed. */
object AgentNotifications {
    const val CHANNEL_ID = "agent_done"
    const val DECISION_CHANNEL_ID = "agent_decision"
    const val RUNNING_CHANNEL_ID = "agent_running"
    const val RUNNING_NOTIFICATION_ID = 4201
    const val EXTRA_CONVERSATION_ID = "conversation_id"

    private fun ensureChannel(context: Context, id: String, name: String, importance: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(id, name, importance))
        }
    }

    /** Ongoing notification for the foreground service. The notification must exist even without permission. */
    fun runningNotification(context: Context, conversationId: String, count: Int): Notification {
        ensureChannel(context, RUNNING_CHANNEL_ID, "Agen berjalan", NotificationManager.IMPORTANCE_LOW)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            RUNNING_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, RUNNING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle("Agen sedang bekerja")
            .setContentText("$count agen berjalan. Ketuk untuk membuka.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .build()
    }

    /** High-priority alert for an agent that waits for an answer or an approval. */
    fun notifyNeedsDecision(
        context: Context,
        conversationId: String,
        title: String?,
        decision: AgentDecision,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context, DECISION_CHANNEL_ID, "Agen butuh keputusan", NotificationManager.IMPORTANCE_HIGH)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val requestCode = conversationId.hashCode() + 17
        val pending = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val who = title?.takeIf { it.isNotBlank() } ?: "Agen"
        val body = when (decision.kind) {
            AgentDecisionKind.CONFIRMATION ->
                "Agen menunggu persetujuan. Ketuk untuk memeriksa sebelum lanjut."
            AgentDecisionKind.QUESTION ->
                decision.question?.takeIf { it.isNotBlank() }
                    ?: "Agen bertanya dan menunggu jawaban. Ketuk untuk menjawab."
        }
        val notification = NotificationCompat.Builder(context, DECISION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(who)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .addAction(R.drawable.ic_stat_notify, "Buka", pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked.
        }
    }

    fun notifyFinished(context: Context, conversationId: String, title: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context, CHANNEL_ID, "Agen selesai", NotificationManager.IMPORTANCE_DEFAULT)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = title?.takeIf { it.isNotBlank() } ?: "Agen selesai"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(text)
            .setContentText("Agen sudah selesai bekerja. Ketuk untuk melihat hasil.")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(conversationId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked.
        }
    }
}

/** Schedules the periodic background check (the shortest WorkManager interval is 15 minutes). */
object AgentWatch {
    private const val WORK_NAME = "agent-watch-periodic"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<AgentWatchWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        AgentMonitor.clear(context)
        context.applicationContext.stopService(Intent(context, AgentWatchService::class.java))
    }
}

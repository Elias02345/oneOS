package app.oneos.icons.batch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.oneos.data.BatchKind
import app.oneos.data.BatchProgress
import app.oneos.data.BatchScheduler
import app.oneos.data.GraphOwner
import app.oneos.generation.BatchOutcome
import app.oneos.generation.GenerationProblem
import app.oneos.generation.ProviderId
import app.oneos.icons.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import app.oneos.design.R as DesignR

private val Context.graph get() = (applicationContext as GraphOwner).graph

/** Plant Batches als eindeutige Arbeit ein, damit nie zwei zugleich laufen. */
class WorkBatchScheduler(private val context: Context) : BatchScheduler {
    override fun schedule(batchId: Long, replace: Boolean) {
        CoroutineScope(Dispatchers.Default).launch {
            val offline = context.graph.settings.current().provider == ProviderId.TEST
            val request = OneTimeWorkRequestBuilder<BatchWorker>()
                .setInputData(workDataOf(BatchWorker.BATCH_ID to batchId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (offline) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE
            WorkManager.getInstance(context).enqueueUniqueWork(BatchWorker.NAME, policy, request)
        }
    }
}

/** Arbeitet einen Batch ab, auch wenn die App geschlossen ist. */
class BatchWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val batchId = parameters.inputData.getLong(BATCH_ID, 0)

    override suspend fun doWork(): Result = coroutineScope {
        val batches = applicationContext.graph.batches
        val updates = launch {
            batches.latest.filterNotNull().collect { progress ->
                if (progress.batch.id == batchId) showProgress(progress)
            }
        }
        val outcome = batches.run(batchId)
        updates.cancel()
        // Ohne Verbindung wartet der WorkManager, bis das Netz zurück ist, und setzt dann fort.
        if (outcome == BatchOutcome.Stopped(GenerationProblem.OFFLINE)) return@coroutineScope Result.retry()
        report(outcome)
        Result.success()
    }

    private suspend fun showProgress(progress: BatchProgress) = try {
        setForeground(foreground(progress))
    } catch (_: IllegalStateException) {
        // Aus dem Hintergrund darf kein Dienst starten. Der Batch läuft dann in kürzeren Abschnitten weiter.
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        foreground(applicationContext.graph.batches.latest.filterNotNull().first())

    private fun foreground(progress: BatchProgress): ForegroundInfo {
        createChannel()
        val total = progress.jobs.size
        val finished = progress.done + progress.failed
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(DesignR.drawable.ic_notification)
            .setContentTitle(applicationContext.getString(R.string.notification_title))
            .setContentText(applicationContext.getString(R.string.notification_progress, finished, total))
            .setProgress(total, finished, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .addAction(0, applicationContext.getString(R.string.batch_pause), action(BatchActionReceiver.PAUSE))
            .addAction(0, applicationContext.getString(R.string.batch_cancel), action(BatchActionReceiver.CANCEL))
            .build()
        return ForegroundInfo(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private suspend fun report(outcome: BatchOutcome) {
        val progress = applicationContext.graph.batches.latest.first() ?: return
        if (progress.batch.kind == BatchKind.SINGLE || progress.batch.id != batchId) return
        val text = when {
            outcome is BatchOutcome.Stopped -> applicationContext.getString(R.string.notification_stopped)
            progress.done + progress.failed < progress.jobs.size -> return
            progress.batch.kind == BatchKind.SAMPLE -> applicationContext.getString(R.string.notification_samples)
            else -> applicationContext.resources.getQuantityString(R.plurals.notification_done, progress.done, progress.done)
        }
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        manager.notify(
            RESULT_ID,
            NotificationCompat.Builder(applicationContext, CHANNEL)
                .setSmallIcon(DesignR.drawable.ic_notification)
                .setContentTitle(applicationContext.getString(R.string.notification_title))
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(openApp())
                .build(),
        )
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL,
            applicationContext.getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun openApp(): PendingIntent? =
        applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.let {
            PendingIntent.getActivity(applicationContext, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }

    private fun action(name: String) = PendingIntent.getBroadcast(
        applicationContext,
        name.hashCode(),
        Intent(applicationContext, BatchActionReceiver::class.java).setAction(name).putExtra(BATCH_ID, batchId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val NAME = "batch"
        const val BATCH_ID = "batch"
        private const val CHANNEL = "batch"
        private const val PROGRESS_ID = 1
        private const val RESULT_ID = 2
    }
}

/** Pause und Abbruch aus der Benachrichtigung. */
class BatchActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val batchId = intent.getLongExtra(BatchWorker.BATCH_ID, 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    PAUSE -> context.graph.batches.pause(batchId)
                    CANCEL -> context.graph.batches.cancel(batchId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val PAUSE = "app.oneos.icons.PAUSE"
        const val CANCEL = "app.oneos.icons.CANCEL"
    }
}

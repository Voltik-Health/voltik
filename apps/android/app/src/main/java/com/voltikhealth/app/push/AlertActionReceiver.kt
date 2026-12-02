package com.voltikhealth.app.push

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.voltikhealth.app.VoltikApplication
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.session.SessionMode
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * "Confirmar" on an alert notification. Closes the notification at once and
 * hands the acknowledgement to WorkManager, which sends it as soon as there is
 * a network, so the person never has to open the app for it. Not exported in
 * the manifest: only the app's own immutable PendingIntent reaches it.
 */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CONFIRM) return
        val id = intent.getStringExtra(Notifications.EXTRA_ALERT_ID) ?: return
        Notifications.cancel(context, id)
        AcknowledgeAlertWorker.enqueue(context, id)
    }

    companion object {
        const val ACTION_CONFIRM = "com.voltikhealth.app.action.CONFIRM_ALERT"

        fun confirmIntent(context: Context, alertId: String): PendingIntent = PendingIntent.getBroadcast(
            context, alertId.hashCode(),
            Intent(context, AlertActionReceiver::class.java)
                .setAction(ACTION_CONFIRM)
                .putExtra(Notifications.EXTRA_ALERT_ID, alertId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** POST /v1/me/alerts/{id}/acknowledge for an alert confirmed from its notification. */
class AcknowledgeAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ALERT_ID) ?: return Result.failure()
        val container = (applicationContext as VoltikApplication).container
        // Signed out in the meantime: the alert is no longer this phone's to confirm.
        val session = container.session.session.first()
        if (session?.mode != SessionMode.Api) return Result.failure()
        return outcome(container.repositories(SessionMode.Api).alerts.acknowledge(id).exceptionOrNull())
    }

    companion object {
        const val KEY_ALERT_ID = "alert_id"

        /** What to do after the API call: done, try again later (offline, 5xx) or give up (signed out). */
        internal fun outcome(error: Throwable?): ListenableWorker.Result = when (error) {
            null -> ListenableWorker.Result.success()
            // Already resolved, dismissed or gone: nothing left to confirm.
            is AppError.NotFound, is AppError.Rejected -> ListenableWorker.Result.success()
            is AppError.Offline, is AppError.Server -> ListenableWorker.Result.retry()
            else -> ListenableWorker.Result.failure()
        }

        fun enqueue(context: Context, alertId: String) {
            val request = OneTimeWorkRequestBuilder<AcknowledgeAlertWorker>()
                .setInputData(workDataOf(KEY_ALERT_ID to alertId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()
            // One acknowledgement per alert, however many times "Confirmar" is tapped.
            WorkManager.getInstance(context).enqueueUniqueWork("ack-$alertId", ExistingWorkPolicy.KEEP, request)
        }
    }
}

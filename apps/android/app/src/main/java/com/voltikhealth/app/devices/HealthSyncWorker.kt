package com.voltikhealth.app.devices

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.voltikhealth.app.VoltikApplication
import java.util.concurrent.TimeUnit

/** Runs [HealthSync] about every 15 minutes, the shortest period Android allows; it may wait longer to save battery. */
class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        outcome((applicationContext as VoltikApplication).container.healthSync.sync(), runAttemptCount)

    companion object {
        const val NAME = "health-sync"

        private const val QUICK_RETRIES = 3

        internal fun outcome(o: SyncOutcome, attempt: Int): ListenableWorker.Result = when (o) {
            // After a few tries back to every 15 minutes: the wait between retries grows to 5 hours.
            SyncOutcome.Retry -> if (attempt < QUICK_RETRIES) ListenableWorker.Result.retry() else ListenableWorker.Result.success()
            // Failed too: the next period tries again, sooner would not help.
            SyncOutcome.Done, SyncOutcome.Skipped, SyncOutcome.Busy, SyncOutcome.Failed -> ListenableWorker.Result.success()
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }

        /** Scheduled only while the signed-in person shares something. */
        fun update(context: Context, state: DeviceSyncState) {
            if (!state.active || state.shares.isEmpty()) {
                cancel(context)
                return
            }
            val request = PeriodicWorkRequestBuilder<HealthSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // KEEP: opening the app does not restart the 15 minutes.
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

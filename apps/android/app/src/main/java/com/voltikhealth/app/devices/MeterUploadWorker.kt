package com.voltikhealth.app.devices

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.voltikhealth.app.VoltikApplication

/** Sends the meter readings that could not go when they were read, once there is a network. Only the phone has them by then. */
class MeterUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = resultOf((applicationContext as VoltikApplication).container.meterSync.send())

    companion object {
        const val NAME = "meter-upload"

        /** Only what may work later is tried again; the rest waits for the app to open. */
        internal fun resultOf(outcome: SyncOutcome): Result = if (outcome == SyncOutcome.Retry) Result.retry() else Result.success()

        internal fun request() = OneTimeWorkRequestBuilder<MeterUploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()

        fun schedule(context: Context) {
            // REPLACE: a new reading also starts the waiting time between attempts again.
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request())
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}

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
    override suspend fun doWork(): Result =
        if ((applicationContext as VoltikApplication).container.meterSync.send() == SyncOutcome.Retry) Result.retry() else Result.success()

    companion object {
        const val NAME = "meter-upload"

        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<MeterUploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            // REPLACE: a new reading also starts the waiting time between attempts again.
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}

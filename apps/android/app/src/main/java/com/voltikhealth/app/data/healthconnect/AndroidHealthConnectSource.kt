package com.voltikhealth.app.data.healthconnect

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.RemoteException
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.voltikhealth.app.domain.HealthSupport
import java.io.IOException
import java.time.Instant
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/** The Health Connect of the phone. Only reads: Voltik never writes to it. */
class AndroidHealthConnectSource(private val context: Context) : HealthConnectSource {
    // Created on first use: creating it fails where Health Connect does not exist.
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    override fun availability(): HealthSupport = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthSupport.Available
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthSupport.UpdateRequired
        else -> HealthSupport.Unavailable
    }

    override fun offersBackground(): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    override suspend fun granted(): Set<HealthAccess> = reading {
        val permissions = client.permissionController.getGrantedPermissions()
        PERMISSIONS.filterValues { it in permissions }.keys
    }

    override suspend fun changesToken(kind: HealthKind): String = reading {
        client.getChangesToken(ChangesTokenRequest(setOf(recordType(kind))))
    }

    override suspend fun changes(token: String): HealthChanges = reading {
        val r = try {
            client.getChanges(token)
        } catch (e: IllegalArgumentException) {
            // From Android 14 the SDK reports a bad token as expired, so this is a record it cannot read.
            if (Build.VERSION.SDK_INT >= 34) throw e
            // Before, also a token of another Health Connect (reinstalled, data cleared): start again.
            return@reading HealthChanges(emptyList(), token, hasMore = false, expired = true)
        }
        // Deletions are ignored: the API's batch upload only adds.
        HealthChanges(
            records = r.changes.filterIsInstance<UpsertionChange>().mapNotNull { it.record.toHealthRecord() },
            nextToken = r.nextChangesToken,
            hasMore = r.hasMore,
            expired = r.changesTokenExpired,
        )
    }

    override suspend fun read(kind: HealthKind, from: Instant, to: Instant, page: String?): HealthPage = reading {
        val r = client.readRecords(
            ReadRecordsRequest(
                recordType = recordType(kind),
                timeRangeFilter = TimeRangeFilter.between(from, to),
                ascendingOrder = true,
                pageSize = PAGE_SIZE,
                pageToken = page,
            ),
        )
        // The last page may come with "" instead of null.
        HealthPage(r.records.mapNotNull { it.toHealthRecord() }, r.pageToken?.takeIf { it.isNotEmpty() })
    }

    override suspend fun totals(session: HealthRecord.Exercise, access: Set<HealthAccess>): ExerciseTotals {
        val metrics = buildSet {
            if (HealthAccess.Steps in access) add(StepsRecord.COUNT_TOTAL)
            if (HealthAccess.HeartRate in access) add(HeartRateRecord.BPM_AVG)
            // Active calories, not total: Health Connect may fill the total with an estimate of the basal rate.
            if (HealthAccess.Calories in access) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
        }
        if (metrics.isEmpty()) return ExerciseTotals()
        return reading {
            val r = client.aggregate(
                AggregateRequest(
                    metrics = metrics,
                    timeRangeFilter = TimeRangeFilter.between(session.startedAt, session.endedAt),
                    // Otherwise the steps counted by the phone in the pocket would be mixed in.
                    dataOriginFilter = setOf(DataOrigin(session.origin.packageName)),
                ),
            )
            ExerciseTotals(
                steps = r[StepsRecord.COUNT_TOTAL],
                avgBpm = r[HeartRateRecord.BPM_AVG],
                activeKcal = r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories,
            )
        }
    }

    override fun appName(packageName: String): String? = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Turns the exceptions of the SDK into [HealthConnectError]. */
    private suspend fun <T> reading(block: suspend () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw HealthConnectError.NotAllowed(e)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e // is an IllegalStateException, but means "stop", not "failed"
    } catch (e: IllegalStateException) {
        throw HealthConnectError.Temporary(e) // the read quota, among others
    } catch (e: IOException) {
        throw HealthConnectError.Temporary(e)
    } catch (e: RemoteException) {
        throw HealthConnectError.Temporary(e)
    } catch (e: IllegalArgumentException) {
        throw HealthConnectError.Unreadable(e)
    } catch (e: UnsupportedOperationException) {
        throw HealthConnectError.Unreadable(e)
    }

    companion object {
        private const val PAGE_SIZE = 200

        /** The Android permission of each access, also declared in the manifest. */
        val PERMISSIONS: Map<HealthAccess, String> = mapOf(
            HealthAccess.HeartRate to HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthAccess.Steps to HealthPermission.getReadPermission(StepsRecord::class),
            HealthAccess.Exercise to HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthAccess.Calories to HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthAccess.Glucose to HealthPermission.getReadPermission(BloodGlucoseRecord::class),
            HealthAccess.Background to HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND,
        )

        private fun recordType(kind: HealthKind): KClass<out Record> = when (kind) {
            HealthKind.HeartRate -> HeartRateRecord::class
            HealthKind.Exercise -> ExerciseSessionRecord::class
            HealthKind.Glucose -> BloodGlucoseRecord::class
        }
    }
}

internal fun Record.toHealthRecord(): HealthRecord? = when (this) {
    is HeartRateRecord -> HealthRecord.HeartRate(
        metadata.id, startTime, metadata.origin(), samples.map { HeartBeat(it.time, it.beatsPerMinute.toInt()) },
    )
    is ExerciseSessionRecord -> HealthRecord.Exercise(metadata.id, startTime, endTime, metadata.origin(), exerciseType, title)
    is BloodGlucoseRecord -> HealthRecord.Glucose(
        metadata.id, time, level.inMilligramsPerDeciliter.roundToInt(),
        fromSensor = specimenSource == BloodGlucoseRecord.SPECIMEN_SOURCE_INTERSTITIAL_FLUID,
    )
    else -> null
}

private fun Metadata.origin() = HealthOrigin(
    packageName = dataOrigin.packageName,
    type = when (device?.type) {
        Device.TYPE_WATCH -> WearableType.Watch
        // The API knows watches and bands: a ring or a chest strap is closer to a band.
        Device.TYPE_FITNESS_BAND, Device.TYPE_RING, Device.TYPE_CHEST_STRAP -> WearableType.Band
        Device.TYPE_PHONE -> WearableType.Phone
        null, Device.TYPE_UNKNOWN -> WearableType.Unknown
        else -> WearableType.Other
    },
    manufacturer = device?.manufacturer?.trim()?.takeIf { it.isNotEmpty() },
    model = device?.model?.trim()?.takeIf { it.isNotEmpty() },
)

package com.voltikhealth.app.data.healthconnect

import com.voltikhealth.app.domain.HealthSupport
import java.time.Instant

// What the app reads from Health Connect, without any type of its SDK: the sync
// (devices/HealthSync.kt) is tested with a fake of HealthConnectSource.

/** The records we follow. Each one has its own changes token, as Google recommends. */
enum class HealthKind { HeartRate, Exercise, Glucose }

/** What the person can allow in Health Connect. */
enum class HealthAccess { HeartRate, Steps, Exercise, Calories, Glucose, Background }

enum class WearableType { Watch, Band, Phone, Other, Unknown }

/** The app that wrote a record and the device it came from. Health Connect gives no serial number. */
data class HealthOrigin(
    val packageName: String,
    val type: WearableType,
    val manufacturer: String? = null,
    val model: String? = null,
)

data class HeartBeat(val at: Instant, val bpm: Int)

sealed interface HealthRecord {
    val id: String
    val startedAt: Instant

    data class HeartRate(
        override val id: String,
        override val startedAt: Instant,
        val origin: HealthOrigin,
        val samples: List<HeartBeat>,
    ) : HealthRecord

    /** [type] is an `ExerciseSessionRecord.EXERCISE_TYPE_*`. */
    data class Exercise(
        override val id: String,
        override val startedAt: Instant,
        val endedAt: Instant,
        val origin: HealthOrigin,
        val type: Int,
        val title: String?,
    ) : HealthRecord

    /** [fromSensor]: measured under the skin (CGM). False for a finger-prick or when the app did not say. */
    data class Glucose(
        override val id: String,
        override val startedAt: Instant,
        val valueMgDl: Int,
        val fromSensor: Boolean,
    ) : HealthRecord
}

/** What was measured during a session; null when there is no data or no permission. */
data class ExerciseTotals(val steps: Long? = null, val avgBpm: Long? = null, val activeKcal: Double? = null)

data class HealthPage(val records: List<HealthRecord>, val nextPage: String?)

/** [expired]: the token was not used for 30 days, so its changes are lost and the history must be read again. */
data class HealthChanges(val records: List<HealthRecord>, val nextToken: String, val hasMore: Boolean, val expired: Boolean = false)

sealed class HealthConnectError(cause: Throwable) : Exception(cause) {
    /** The permission was not given, or was taken back. */
    class NotAllowed(cause: Throwable) : HealthConnectError(cause)
    /** Too many reads, or Health Connect did not answer: worth trying later. */
    class Temporary(cause: Throwable) : HealthConnectError(cause)
    /** Another app wrote something the SDK cannot read: trying again soon gives the same. */
    class Unreadable(cause: Throwable) : HealthConnectError(cause)
}

/** Every function that reads throws only [HealthConnectError]. */
interface HealthConnectSource {
    fun availability(): HealthSupport
    /** Whether this Health Connect offers reading with the app closed at all. */
    fun offersBackground(): Boolean
    suspend fun granted(): Set<HealthAccess>
    /** Marks this moment: [changes] then lists what was written after it, whatever the time of the data. */
    suspend fun changesToken(kind: HealthKind): String
    suspend fun changes(token: String): HealthChanges
    /** Records in [from, to), oldest first. */
    suspend fun read(kind: HealthKind, from: Instant, to: Instant, page: String?): HealthPage
    /** Only asks for the totals in [access], and only from the app that recorded the session. */
    suspend fun totals(session: HealthRecord.Exercise, access: Set<HealthAccess>): ExerciseTotals
    /** The name of an installed app, or null when Android does not show it to us. */
    fun appName(packageName: String): String?
}

package com.voltikhealth.app.devices

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.voltikhealth.app.data.healthconnect.HealthKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What the person shares from the watch. Everything starts off: each one is chosen in "Dispositivos". */
enum class HealthShare {
    HeartRate,
    /** Steps of each exercise session: the API has no daily steps. */
    Steps,
    /** Exercise sessions: name, duration, intensity and calories. */
    Effort,
    Glucose,
}

/**
 * How far one kind of record was sent. Times are epoch milliseconds.
 * [token] says where the next changes start. While [readFrom] is set, the
 * history from there on still has to be read before the changes.
 */
@Serializable
data class KindProgress(
    /** Nothing measured before this is ever sent. */
    val floor: Long,
    val token: String? = null,
    val readFrom: Long? = null,
    val syncedAt: Long? = null,
    /** Record id to how much of it was sent, for the latest heart rate records: some apps add to the same one all day. */
    val sent: Map<String, SentBeats> = emptyMap(),
)

/** The API has the [count] samples of a record up to [until]. */
@Serializable
data class SentBeats(val until: Long, val count: Int)

/** Holds no health values: only choices, positions and device ids. */
@Serializable
data class DeviceSyncState(
    /** The account these choices belong to; null when nobody chose anything. */
    val userId: String? = null,
    /** False from the moment a session ends until the same person signs in again. */
    val active: Boolean = false,
    val shares: Set<HealthShare> = emptySet(),
    val progress: Map<HealthKind, KindProgress> = emptyMap(),
    /** Origin of the data (HealthSync.originKey) to the id of the device in the API. */
    val devices: Map<String, String> = emptyMap(),
    /** Origins whose device was removed from the account: their data is not sent. */
    val removed: Set<String> = emptySet(),
    /** Shared here but not allowed in Health Connect. */
    val notAllowed: Set<HealthKind> = emptySet(),
    /** When everything shared and allowed was last sent. */
    val lastSyncAt: Long? = null,
    /** How the last attempt that got to read ended. */
    val lastOutcome: SyncOutcome? = null,
    /** How many items the API refused, and when. Kept for a day: the next sync, minutes later, would hide it. */
    val lastRejected: Int = 0,
    val rejectedAt: Long? = null,
)

class DeviceSyncStore(private val store: DataStore<Preferences>, private val log: (String) -> Unit) {
    val state: Flow<DeviceSyncState> = store.data.map { decode(it[STATE]) }

    suspend fun read(): DeviceSyncState = state.first()

    /** One atomic change; returns the new state. */
    suspend fun update(change: (DeviceSyncState) -> DeviceSyncState): DeviceSyncState {
        val saved = store.edit { it[STATE] = json.encodeToString(DeviceSyncState.serializer(), change(decode(it[STATE]))) }
        return decode(saved[STATE])
    }

    /** Unreadable (an older format): back to "nothing shared", the safe side. Sending again later makes no duplicates. */
    private fun decode(text: String?): DeviceSyncState = try {
        text?.let { json.decodeFromString(DeviceSyncState.serializer(), it) }
    } catch (e: SerializationException) {
        log("state: ${e.javaClass.simpleName}") // not the message: it quotes the state
        null
    } ?: DeviceSyncState()

    private companion object {
        val STATE = stringPreferencesKey("device_sync")
        val json = Json { ignoreUnknownKeys = true }
    }
}

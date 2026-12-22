package com.voltikhealth.app.devices

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.voltikhealth.app.data.session.TokenCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException

/** A reading on the phone that the API does not have yet. */
@Serializable
data class PendingReading(val key: String, val measuredAt: Long, val valueMgDl: Int)

/** Times are epoch milliseconds. */
@Serializable
data class StoredMeter(
    val address: String,
    val serial: String,
    val model: String,
    /** In the API; null until it is registered. */
    val deviceId: String? = null,
    /** Nothing measured before this is ever sent. */
    val floor: Long,
    /** The records in the meter's memory at the last reading (MeterSync.key): only others are new. */
    val seen: Set<String> = emptySet(),
    val lastReadAt: Long,
    val lastValueMgDl: Int? = null,
    val lastMeasuredAt: Long? = null,
    val batteryPercent: Int? = null,
    /** The API does not know about the last reading yet. */
    val toReport: Boolean = true,
)

@Serializable
data class MeterState(
    val userId: String? = null,
    /** False from the moment a session ends until the same person signs in again. */
    val active: Boolean = false,
    val meters: List<StoredMeter> = emptyList(),
    val pending: List<PendingReading> = emptyList(),
    /** Readings of the last upload that the API did not accept. */
    val refused: Int = 0,
)

/** Unlike DeviceSyncStore this holds glucose values, so all of it is encrypted with [cipher]. */
class MeterStore(private val store: DataStore<Preferences>, private val cipher: TokenCipher, private val log: (String) -> Unit) {
    val state: Flow<MeterState> = store.data.map { it[STATE] }
        .distinctUntilChanged() // the watch's progress is in the same file
        .map(::decode).flowOn(Dispatchers.Default)

    suspend fun read(): MeterState = state.first()

    /** One atomic change; returns the new state. Throws IOException when it was not saved. */
    suspend fun update(change: (MeterState) -> MeterState): MeterState {
        lateinit var next: MeterState
        store.edit {
            next = change(decode(it[STATE]))
            it[STATE] = try {
                cipher.encrypt(json.encodeToString(MeterState.serializer(), next))
            } catch (e: GeneralSecurityException) {
                throw IOException(e)
            } catch (e: ProviderException) { // the Keystore's own failures
                throw IOException(e)
            }
        }
        return next
    }

    /** Unreadable (the key was lost): the meter still has its readings, and sending them again makes no duplicates. */
    private fun decode(text: String?): MeterState {
        if (text == null) return MeterState()
        val plain = cipher.decrypt(text)
        if (plain == null) {
            log("state: cannot decrypt")
            return MeterState()
        }
        return try {
            json.decodeFromString(MeterState.serializer(), plain)
        } catch (e: SerializationException) {
            log("state: ${e.javaClass.simpleName}") // not the message: it quotes the state
            MeterState()
        }
    }

    private companion object {
        val STATE = stringPreferencesKey("meter_state")
        val json = Json { ignoreUnknownKeys = true }
    }
}

package com.voltikhealth.app.devices

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.DeviceStatusUpdateDto
import com.voltikhealth.app.data.api.GlucoseReadingInputDto
import com.voltikhealth.app.data.ble.MeterReadout
import com.voltikhealth.app.data.ble.MeterRecord
import com.voltikhealth.app.data.ble.MeterSource
import com.voltikhealth.app.data.repo.HealthUploads
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterSkip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Finger-prick readings: from the meter to the phone, and from the phone to the API.
 *
 * They are two steps because the meter is only awake for a moment and the network may
 * not be there. What was read stays encrypted on the phone (MeterStore) until the API
 * answers. The idempotency key comes from the meter, so nothing is stored twice.
 */
class MeterSync(
    private val source: MeterSource,
    private val uploads: HealthUploads,
    private val store: MeterStore,
    private val clock: Clock,
    /** Whether someone is signed in to the API now. */
    private val signedIn: suspend () -> Boolean,
    /** Schedules [send] for when there is a network, also if the app is closed before that. */
    private val sendLater: () -> Unit,
    /** Counts and codes only, never health values. */
    private val log: (String) -> Unit,
) {
    private val mutex = Mutex()
    @Volatile private var running: Job? = null
    /** Set while nobody is signed in, even if the store could not be written. */
    @Volatile private var detached = false

    val state: Flow<MeterState> get() = store.state

    /**
     * Reads the meter and keeps what is new. Sending it is [send]. [fromNow]: nothing that is on the meter
     * now is sent, not even later, because it may be someone else's.
     */
    suspend fun read(address: String, fromNow: Boolean = false): MeterReadResult = tracked {
        if (detached || !store.read().active) throw AppError.SignedOut
        val readout = source.read(address)
        val now = clock.instant()
        var result = MeterReadResult(0, emptyMap())
        store.update { s ->
            val known = s.meters.firstOrNull { it.serial == readout.serial }
            val floor = known?.floor ?: now.minus(HealthSync.FIRST_DAYS).toEpochMilli()
            // The whole memory is read each time and compared: sequence numbers start again when a meter is reset.
            // With [fromNow] all of it only becomes "seen", whatever its time: a limit on the time would also keep
            // out what is measured next on a meter whose clock is behind.
            val unseen = if (fromNow) emptyList() else readout.records.distinctBy { key(readout, it) }.filter { key(readout, it) !in known?.seen.orEmpty() }
            // A record in the future means a wrong clock, for the ones before it too: they only look right
            // because they are old enough. A low of an hour ago would alert as if it were now. Those
            // measured after it are right again: the clock was set in between.
            val wrongUntil = unseen.filter { it.measuredAt > now.plus(CLOCK_TOLERANCE) }.maxOfOrNull { it.sequence } ?: -1
            val fresh = unseen.map {
                when {
                    it.skip != null -> it
                    it.measuredAt.toEpochMilli() < floor -> it.copy(skip = MeterSkip.TooOld)
                    it.sequence <= wrongUntil -> it.copy(skip = MeterSkip.WrongClock)
                    // Within the tolerance it is now: a time ahead would hide the sensor's next readings.
                    else -> it.copy(measuredAt = minOf(it.measuredAt, now))
                }
            }
            val good = fresh.filter { it.skip == null }
            val skipped = fresh.mapNotNull { it.skip }.groupingBy { it }.eachCount()
            result = MeterReadResult(good.size, if (readout.unreadable == 0) skipped else skipped + (MeterSkip.Unreadable to readout.unreadable), good.count { it.atLimit })
            val newest = good.maxByOrNull { it.measuredAt }?.takeIf { it.measuredAt.toEpochMilli() >= (known?.lastMeasuredAt ?: 0) }
            val meter = StoredMeter(
                address = address,
                serial = readout.serial,
                model = readout.model,
                deviceId = known?.deviceId,
                floor = floor,
                seen = readout.records.mapTo(mutableSetOf()) { key(readout, it) },
                lastReadAt = now.toEpochMilli(),
                lastValueMgDl = newest?.valueMgDl ?: known?.lastValueMgDl,
                lastMeasuredAt = newest?.measuredAt?.toEpochMilli() ?: known?.lastMeasuredAt,
                batteryPercent = readout.batteryPercent,
            )
            s.copy(
                meters = s.meters.filter { it.serial != readout.serial } + meter,
                pending = (s.pending + good.map { PendingReading(key(readout, it), it.measuredAt.toEpochMilli(), checkNotNull(it.valueMgDl)) }).distinctBy { it.key },
            )
        }
        sendLater() // before anything is tried: from here on only the phone knows about these readings
        result
    }

    /** Sends what waits. Never throws: also used by the worker. */
    suspend fun send(): SyncOutcome = try {
        tracked { sendAll() }
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive() // our caller was cancelled
        SyncOutcome.Skipped // stopped by whenStopped()
    } catch (e: IOException) {
        log("store: ${e.javaClass.simpleName}")
        SyncOutcome.Retry
    } catch (e: AppError) {
        log("send: ${e.message}")
        when {
            e is AppError.SignedOut -> SyncOutcome.Skipped
            e is AppError.Offline || e is AppError.Server || (e is AppError.Rejected && e.status in RETRY_STATUS) -> SyncOutcome.Retry
            else -> SyncOutcome.Failed
        }
    }

    private suspend fun sendAll(): SyncOutcome {
        val state = store.read()
        val meters = state.meters.filter { it.toReport }
        if (detached || !state.active || (state.pending.isEmpty() && meters.isEmpty()) || !signedIn()) return SyncOutcome.Skipped
        // The readings first: they matter more than the list of devices, and do not need it (the API takes no device for them).
        var refused = 0
        for (batch in state.pending.chunked(HealthUploads.MAX_BATCH)) {
            val result = uploads.glucose(
                batch.map { GlucoseReadingInputDto(it.key, Instant.ofEpochMilli(it.measuredAt).toString(), it.valueMgDl, "manual_fingerstick") },
            ).getOrThrow()
            if (result.rejected.isNotEmpty()) log("rejected ${result.rejected.groupingBy { it.code }.eachCount()}")
            refused += result.rejected.size
            val sent = batch.mapTo(mutableSetOf()) { it.key }
            store.update { s -> s.copy(pending = s.pending.filter { it.key !in sent }, refused = refused) }
        }
        meters.forEach { report(it) }
        return SyncOutcome.Done
    }

    private suspend fun report(m: StoredMeter) {
        val status = DeviceStatusUpdateDto("active", m.batteryPercent, m.lastMeasuredAt?.let { Instant.ofEpochMilli(it).toString() })
        suspend fun register() = uploads.registerDevice("glucometer", m.model.take(MAX_TEXT), m.serial.take(MAX_TEXT)).getOrThrow()
        var id = m.deviceId ?: register()
        try {
            uploads.deviceStatus(id, status).getOrThrow()
        } catch (e: AppError.NotFound) {
            // Removed on the web, but read again here since: the person uses it.
            id = register()
            uploads.deviceStatus(id, status).getOrThrow()
        }
        store.update { s -> s.copy(meters = s.meters.map { if (it.serial == m.serial) it.copy(deviceId = id, toReport = false) else it }) }
    }

    /**
     * The person removed this meter: [delete] takes it out of the API, with nothing being sent meanwhile
     * that would register it again. What was already read is still sent.
     */
    suspend fun remove(deviceId: String, serial: String?, delete: suspend () -> Unit) = whenStopped {
        try {
            delete()
            store.update { s -> s.copy(meters = s.meters.filter { it.deviceId != deviceId && it.serial != serial }) }
        } finally {
            if (store.read().pending.isNotEmpty()) sendLater() // the upload may be what was stopped
        }
    }

    /** [userId] is signed in. Someone else's meters and readings are forgotten. */
    suspend fun attach(userId: String) {
        store.read().let { if (!detached && it.active && it.userId == userId) return }
        whenStopped {
            store.update { s -> if (s.userId == userId) s.copy(active = true) else MeterState(userId = userId, active = true) }
            detached = false
        }
    }

    /** The session ended; the same rules as [HealthSync.detach]. The meter still has the readings that were not sent. */
    suspend fun detach(forget: Boolean) {
        detached = true
        whenStopped {
            try {
                store.update { if (forget) MeterState() else it.copy(active = false) }
            } catch (e: IOException) {
                log("store: ${e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun <T> whenStopped(block: suspend () -> T): T {
        running?.cancelAndJoin()
        return mutex.withLock { block() }
    }

    /** One at a time, and in a job that [whenStopped] can stop. */
    private suspend fun <T> tracked(block: suspend () -> T): T = mutex.withLock {
        coroutineScope {
            val job = async(Dispatchers.Default) { block() }
            running = job
            try {
                job.await()
            } finally {
                running = null
            }
        }
    }

    companion object {
        /** The same as the API. */
        private val CLOCK_TOLERANCE: Duration = Duration.ofMinutes(5)
        private const val MAX_TEXT = 100
        private const val MAX_SERIAL = 60
        private val RETRY_STATUS = setOf(408, 429)

        /** Serial and sequence number, plus the time the meter wrote: after a reset the numbers start again. */
        fun key(m: MeterReadout, r: MeterRecord): String = "${m.serial.take(MAX_SERIAL)}-${r.sequence}-${r.baseTime}"
    }
}

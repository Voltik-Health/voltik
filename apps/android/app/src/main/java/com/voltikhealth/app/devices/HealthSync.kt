package com.voltikhealth.app.devices

import com.voltikhealth.app.data.api.ActivityCreateDto
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.BatchResultDto
import com.voltikhealth.app.data.api.GlucoseReadingInputDto
import com.voltikhealth.app.data.api.HeartRateInputDto
import com.voltikhealth.app.data.healthconnect.HealthAccess
import com.voltikhealth.app.data.healthconnect.HealthConnectError
import com.voltikhealth.app.data.healthconnect.HealthConnectSource
import com.voltikhealth.app.data.healthconnect.HealthKind
import com.voltikhealth.app.data.healthconnect.HealthOrigin
import com.voltikhealth.app.data.healthconnect.HealthRecord
import com.voltikhealth.app.data.healthconnect.WearableType
import com.voltikhealth.app.data.healthconnect.usualIntensity
import com.voltikhealth.app.data.repo.HealthUploads
import com.voltikhealth.app.data.repo.api
import com.voltikhealth.app.domain.BackgroundRead
import com.voltikhealth.app.domain.HIGHEST_MGDL
import com.voltikhealth.app.domain.HealthSupport
import com.voltikhealth.app.domain.LOWEST_MGDL
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.ShareToggle
import com.voltikhealth.app.domain.WatchSharing
import com.voltikhealth.app.domain.estimateIntensity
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
import java.time.LocalDate
import java.time.Period
import kotlin.math.roundToInt

enum class SyncOutcome {
    /** Everything shared and allowed was sent. */
    Done,
    /** Nothing to do: nobody signed in, nothing shared, no Health Connect, or the app is not on screen and may not read in the background. */
    Skipped,
    /** Another sync is running. */
    Busy,
    /** Offline, API down or Health Connect busy: try again soon, from where it stopped. */
    Retry,
    /** The API refused the request itself: trying again soon would not help. */
    Failed,
}

/**
 * Sends what watches leave in Health Connect to the API. Used by the 15-minute
 * worker and when the app opens, one at a time.
 *
 * There is no queue on the phone: Health Connect already keeps the data. The
 * position (DeviceSyncStore) only moves after the API answered, so a sync cut in
 * the middle repeats at most one page, and the idempotency keys, made of Health
 * Connect ids, keep repeated items from being stored twice.
 */
class HealthSync(
    private val source: HealthConnectSource,
    private val uploads: HealthUploads,
    private val store: DeviceSyncStore,
    private val clock: Clock,
    /** Whether the app is on screen now. */
    private val inForeground: () -> Boolean,
    /** Whether someone is signed in to the API now. */
    private val signedIn: suspend () -> Boolean,
    private val birthDate: suspend () -> Result<LocalDate?>,
    private val exerciseName: (Int) -> String,
    /** Counts and codes only, never health values. */
    private val log: (String) -> Unit,
) {
    private val mutex = Mutex()
    @Volatile private var running: Job? = null
    /** Set while nobody is signed in, even if the store could not be written. */
    @Volatile private var detached = false

    suspend fun sync(): SyncOutcome {
        if (!mutex.tryLock()) return SyncOutcome.Busy
        try {
            return coroutineScope {
                val job = async(Dispatchers.Default) { syncAll() } // a first sync can be many thousands of samples
                running = job
                try {
                    job.await()
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive() // our caller was cancelled
                    SyncOutcome.Skipped // stopped by whenStopped()
                }
            }
        } catch (e: IOException) {
            log("store: ${e.javaClass.simpleName}") // the phone's disk; the network's are AppError
            return SyncOutcome.Retry
        } finally {
            running = null
            mutex.unlock()
        }
    }

    /** Emits also when a sync in the background moves on. */
    val state: Flow<DeviceSyncState> get() = store.state

    /** For the "Dispositivos" screen. What is allowed is asked every time: the person can change it outside the app. */
    suspend fun sharing(): WatchSharing {
        val s = store.read().takeIf { it.active } ?: DeviceSyncState() // never what someone else chose
        val support = source.availability()
        val access = if (support != HealthSupport.Available) emptySet() else try {
            source.granted()
        } catch (e: HealthConnectError) {
            log("permissions: ${e.cause?.javaClass?.simpleName}")
            throw AppError.Server // the screen offers to try again, instead of saying that nothing is allowed
        }
        return WatchSharing(
            support = support,
            toggles = HealthShare.entries.map { ShareToggle(it.shown, it in s.shares, access.containsAll(it.access)) },
            background = when {
                HealthAccess.Background in access -> BackgroundRead.Allowed
                support == HealthSupport.Available && source.offersBackground() -> BackgroundRead.Missing
                else -> BackgroundRead.Unsupported
            },
            lastSyncAt = s.lastSyncAt?.let(Instant::ofEpochMilli),
            failed = s.lastOutcome == SyncOutcome.Failed,
            refused = s.lastRejected,
            removedWatch = s.removed.isNotEmpty(),
        )
    }

    /**
     * Changes what is shared. The first time sends the last [FIRST_DAYS] days; later
     * only what comes from now on. The first watch data shared again also takes back
     * a watch that was removed.
     */
    suspend fun setShared(shares: Set<HealthShare>, on: Boolean): DeviceSyncState = whenStopped {
        val now = clock.instant()
        if (!store.read().active) throw AppError.Server // nobody to keep the choice for: it would be lost
        store.update { state ->
            val again = on && shares.any { it in WATCH_SHARES } && state.shares.none { it in WATCH_SHARES }
            shares.fold(state) { s, share ->
                val kind = share.kind
                val starts = on && kind != null && (share !in s.shares || kind in s.notAllowed)
                s.copy(
                    shares = if (on) s.shares + share else s.shares - share,
                    progress = if (!starts) s.progress else {
                        val synced = s.progress[kind]?.syncedAt
                        val floor = if (synced == null) now.minus(FIRST_DAYS) else now
                        s.progress + (checkNotNull(kind) to KindProgress(floor.toEpochMilli(), syncedAt = synced))
                    },
                    removed = if (again) emptySet() else s.removed,
                    notAllowed = if (kind == null) s.notAllowed else s.notAllowed - kind,
                )
            }
        }
    }

    /** Watches that were removed may send again, from now on. */
    suspend fun reconnectWatches(): DeviceSyncState = whenStopped { store.update { it.copy(removed = emptySet()) } }

    /**
     * The person removed this device: its data is not sent again, and without another
     * watch nothing is shared from one. [serial] is its [originKey] when it came from
     * Health Connect, maybe from another phone or before signing in here.
     */
    suspend fun deviceRemoved(id: String, serial: String?): DeviceSyncState = whenStopped {
        store.update { s ->
            val here = s.devices.filterValues { it == id }.keys
            val left = s.devices - here
            s.copy(
                devices = left,
                removed = s.removed + here + setOfNotNull(serial?.takeIf { it.startsWith(ORIGIN_PREFIX) }),
                shares = if (here.isNotEmpty() && left.isEmpty()) s.shares - WATCH_SHARES else s.shares,
            )
        }
    }

    /** [userId] is signed in: their choices apply again. Someone else's are forgotten. */
    suspend fun attach(userId: String): DeviceSyncState {
        // The usual app start: a sync that the worker is running can go on.
        store.read().let { if (!detached && it.active && it.userId == userId) return it }
        return whenStopped {
            store.update { s -> if (s.userId == userId) s.copy(active = true) else DeviceSyncState(userId = userId, active = true) }
                .also { detached = false }
        }
    }

    /**
     * The session ended. Returns only when no upload is running, so nothing of
     * this person can go out with the next person's token. [forget] on sign-out
     * and account deletion; a session that only expired keeps the choices.
     */
    suspend fun detach(forget: Boolean) {
        detached = true
        whenStopped {
            try {
                store.update { if (forget) DeviceSyncState() else it.copy(active = false) }
            } catch (e: IOException) {
                // Signing out must not fail for this: [detached] holds, and attach() checks whose choices these are.
                log("store: ${e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun <T> whenStopped(block: suspend () -> T): T {
        running?.cancelAndJoin()
        return mutex.withLock { block() }
    }

    private suspend fun syncAll(): SyncOutcome {
        val state = store.read()
        val kinds = HealthKind.entries.filter { it.share in state.shares }
        if (detached || !state.active || kinds.isEmpty() || !signedIn()) return SyncOutcome.Skipped
        if (source.availability() != HealthSupport.Available) return SyncOutcome.Skipped
        val access = try {
            source.granted()
        } catch (e: HealthConnectError) {
            log("permissions: ${e.cause?.javaClass?.simpleName}")
            return if (e is HealthConnectError.Unreadable) SyncOutcome.Failed else SyncOutcome.Retry
        }
        noteAllowed(kinds, access)
        val canRead = { HealthAccess.Background in access || inForeground() }
        if (!canRead()) return SyncOutcome.Skipped

        val visited = mutableSetOf<HealthKind>()
        val notAllowed = mutableSetOf<HealthKind>()
        var rejected = 0
        var outcome = SyncOutcome.Done
        for (kind in kinds) {
            visited += kind
            if (kind.access !in access) {
                notAllowed += kind
                continue
            }
            try {
                KindSync(kind, access, state.shares, canRead) { rejected += it }.run()
            } catch (e: LeftScreen) {
                visited -= kind
                outcome = SyncOutcome.Skipped // goes on from here the next time the app opens
                break
            } catch (e: HealthConnectError.NotAllowed) {
                notAllowed += kind
            } catch (e: HealthConnectError.Temporary) {
                log("$kind: ${e.cause?.javaClass?.simpleName}")
                outcome = SyncOutcome.Retry
            } catch (e: HealthConnectError.Unreadable) {
                log("$kind: ${e.cause?.javaClass?.simpleName}")
                if (outcome == SyncOutcome.Done) outcome = SyncOutcome.Failed
            } catch (e: AppError) {
                log("$kind: ${e.message}")
                when {
                    e is AppError.Offline || e is AppError.Server || (e is AppError.Rejected && e.status in RETRY_STATUS) -> {
                        outcome = SyncOutcome.Retry
                        break // the other kinds would fail too
                    }
                    e is AppError.SignedOut -> return SyncOutcome.Skipped
                    outcome == SyncOutcome.Done -> outcome = SyncOutcome.Failed
                }
            }
        }
        val now = clock.millis()
        store.update {
            val before = if (it.rejectedAt != null && now - it.rejectedAt < REFUSED_SHOWN.toMillis()) it.lastRejected else 0
            it.copy(
                notAllowed = it.notAllowed - visited + notAllowed,
                lastSyncAt = if (outcome == SyncOutcome.Done && notAllowed.size < kinds.size) now else it.lastSyncAt,
                lastOutcome = if (outcome == SyncOutcome.Skipped) it.lastOutcome else outcome,
                lastRejected = before + rejected,
                rejectedAt = if (rejected > 0) now else it.rejectedAt,
            )
        }
        return outcome
    }

    /**
     * Takes note of what Health Connect does not allow, also when nothing can be read now.
     * What is allowed again starts from now: what was measured in between was not shared.
     */
    private suspend fun noteAllowed(kinds: List<HealthKind>, access: Set<HealthAccess>) {
        val (allowed, refused) = kinds.partition { it.access in access }
        store.update { s ->
            val back = allowed.filter { it in s.notAllowed }
            s.copy(
                progress = s.progress + back.associateWith { KindProgress(clock.millis(), syncedAt = s.progress[it]?.syncedAt) },
                notAllowed = s.notAllowed - back.toSet() + refused,
            )
        }
    }

    /** One kind of record: first the history, then the changes since. */
    private inner class KindSync(
        private val kind: HealthKind,
        private val access: Set<HealthAccess>,
        private val shares: Set<HealthShare>,
        private val canRead: () -> Boolean,
        private val onRejected: (Int) -> Unit,
    ) {
        private var age: Int? = null
        private var ageLoaded = false

        suspend fun run() {
            var restarted = false
            while (true) {
                if (!readHistory()) return
                if (readChanges()) return
                if (restarted) throw HealthConnectError.Temporary(IllegalStateException("token expired twice"))
                restarted = true
            }
        }

        private suspend fun progress(): KindProgress =
            store.read().progress[kind] ?: KindProgress(clock.instant().minus(FIRST_DAYS).toEpochMilli())

        private suspend fun save(change: (KindProgress) -> KindProgress) {
            val next = change(progress())
            store.update { it.copy(progress = it.progress + (kind to next)) }
        }

        /**
         * Every read goes through here. In the background and without its permission
         * Health Connect does not fail: it answers with only our own records, that is,
         * nothing, and the position would move past data nobody saw.
         */
        private suspend fun <T> whole(read: suspend () -> T): T {
            if (!canRead()) throw LeftScreen()
            val result = try {
                read()
            } catch (e: HealthConnectError.NotAllowed) {
                throw if (canRead()) e else LeftScreen()
            }
            if (!canRead()) throw LeftScreen()
            return result
        }

        /** False when it stopped at a session that is not settled yet: the next sync goes on from there. */
        private suspend fun readHistory(): Boolean {
            if (progress().token == null) {
                // Before reading, so what is written meanwhile shows up in the changes.
                val token = whole { source.changesToken(kind) }
                save { it.copy(token = token, readFrom = it.readFrom ?: it.floor) }
            }
            val from = Instant.ofEpochMilli(progress().readFrom ?: return true)
            val until = clock.instant()
            var page: String? = null
            if (from < until) {
                do {
                    val p = whole { source.read(kind, from, until, page) }
                    send(p.records)
                    unsettled(p.records).minOfOrNull { it.startedAt }?.let { first ->
                        save { it.copy(readFrom = first.toEpochMilli()) }
                        return false
                    }
                    p.records.maxOfOrNull { it.startedAt }?.let { last ->
                        save { it.copy(readFrom = maxOf(it.readFrom ?: 0, last.toEpochMilli())) }
                    }
                    page = p.nextPage
                } while (page != null)
            }
            save { it.copy(readFrom = null, syncedAt = clock.millis()) }
            return true
        }

        /** False when the token expired and the history must be read again. */
        private suspend fun readChanges(): Boolean {
            do {
                val token = checkNotNull(progress().token)
                val c = whole { source.changes(token) }
                if (c.expired) {
                    log("$kind: token expired")
                    val oldest = clock.instant().minus(READABLE_DAYS).toEpochMilli()
                    // Days before the last sync too: data measured then may have reached the phone after it.
                    val overlap = progress().syncedAt?.minus(FIRST_DAYS.toMillis()) ?: 0
                    save { it.copy(token = null, readFrom = maxOf(it.floor, overlap, oldest)) }
                    return false
                }
                send(c.records)
                if (unsettled(c.records).isNotEmpty()) return true // this page comes again in the next sync
                save { it.copy(token = c.nextToken, syncedAt = clock.millis()) }
            } while (c.hasMore)
            return true
        }

        /**
         * Sessions that ended just now. Watches often write the steps and the heart rate some minutes after
         * the session, or make a session that goes on longer, and the API keeps the first version it gets.
         */
        private fun unsettled(records: List<HealthRecord>): List<HealthRecord.Exercise> {
            val now = clock.instant()
            return records.filterIsInstance<HealthRecord.Exercise>()
                .filter { it.endedAt > now.minus(SETTLE_TIME) && it.endedAt <= now.plus(CLOCK_TOLERANCE) }
        }

        private suspend fun send(records: List<HealthRecord>) {
            val floor = Instant.ofEpochMilli(progress().floor)
            val recent = records.filter { it is HealthRecord.HeartRate || it.startedAt >= floor }
            sendHeartRate(recent.filterIsInstance<HealthRecord.HeartRate>(), floor)
            sendExercise(recent.filterIsInstance<HealthRecord.Exercise>())
            sendGlucose(recent.filterIsInstance<HealthRecord.Glucose>())
        }

        private suspend fun sendHeartRate(records: List<HealthRecord.HeartRate>, floor: Instant) {
            val before = progress().sent
            val now = mutableMapOf<String, SentBeats>()
            val items = records.flatMap { r ->
                // The API takes heart rate only from a watch or band.
                val samples = r.samples.filter { it.at >= floor && it.bpm in HEART_RATE_LIMITS }
                val device = if (samples.isEmpty() || !r.origin.mayBeWearable) null else deviceId(r.origin)
                if (device == null) return@flatMap emptyList()
                now[r.id] = SentBeats(samples.maxOf { it.at.toEpochMilli() }, samples.size)
                // A record that grew comes back whole. Only its end is new, unless samples also came in the middle.
                val had = before[r.id]
                val (old, new) = samples.partition { had != null && it.at.toEpochMilli() <= had.until }
                (if (old.size == had?.count) new else samples).map { HeartRateInputDto("hc-${r.id}-${it.at}", it.at.toString(), it.bpm, device) }
            }
            val allTaken = upload(items, { it.deviceId }, uploads::heartRate)
            // What was refused may be taken later (a watch's clock that is ahead), so it is not noted as sent.
            if (allTaken && now.isNotEmpty()) {
                save { p -> p.copy(sent = (p.sent + now).entries.sortedByDescending { it.value.until }.take(SENT_RECORDS).associate { it.key to it.value }) }
            }
        }

        private suspend fun sendExercise(records: List<HealthRecord.Exercise>) {
            // The watch's clock may be a little ahead: the same tolerance as the API.
            val latest = clock.instant().plus(CLOCK_TOLERANCE)
            val waiting = unsettled(records)
            val items = records.mapNotNull { r ->
                if (r in waiting) return@mapNotNull null
                val minutes = Duration.between(r.startedAt, r.endedAt).toMinutes()
                // An unfinished session comes again, as a change, when it ends.
                if (r.endedAt > latest || minutes !in 1..MAX_MINUTES || isRemoved(r.origin)) return@mapNotNull null
                val wanted = buildSet {
                    if (HealthShare.Steps in shares && HealthAccess.Steps in access) add(HealthAccess.Steps)
                    if (HealthShare.HeartRate in shares && HealthAccess.HeartRate in access) add(HealthAccess.HeartRate)
                    if (HealthAccess.Calories in access) add(HealthAccess.Calories)
                }
                val totals = try {
                    whole { source.totals(r, wanted) }
                } catch (e: HealthConnectError.NotAllowed) {
                    // Steps, heart rate or calories were taken away meanwhile, not the sessions: the next sync knows it.
                    throw HealthConnectError.Temporary(e)
                }
                // Out of the API's limits: left out, or the whole session would be refused.
                val bpm = totals.avgBpm?.takeIf { it in 30..250 }?.toInt()
                ActivityCreateDto(
                    idempotencyKey = "hc-exercise-${r.id}",
                    name = (r.title?.trim()?.takeIf { it.isNotEmpty() } ?: exerciseName(r.type)).take(MAX_TEXT),
                    startedAt = r.startedAt.toString(),
                    durationMinutes = minutes.toInt(),
                    intensity = estimateIntensity(bpm, if (bpm == null) null else age(), usualIntensity(r.type)).api,
                    totalSteps = totals.steps?.takeIf { it in 0..200_000 }?.toInt(),
                    avgHeartRateBpm = bpm,
                    caloriesKcal = totals.activeKcal?.takeIf { it in 0.0..15_000.0 }?.roundToInt(),
                    // A session typed by hand or recorded by the phone has no watch.
                    deviceId = if (r.origin.isWearable) deviceId(r.origin) else null,
                )
            }
            upload(items, { it.deviceId }, uploads::activities)
        }

        private suspend fun sendGlucose(records: List<HealthRecord.Glucose>) {
            val items = records.mapNotNull { r ->
                // The same rules as for the meter: out of the limits the API would refuse it, and a severe low would raise no alert.
                if (r.valueMgDl <= 0) return@mapNotNull null
                val value = r.valueMgDl.coerceIn(LOWEST_MGDL, HIGHEST_MGDL)
                // A finger-prick among sensor readings would show as a jump in the forecast
                // (GlucoseSource in the contract), so only what is surely a sensor counts as one.
                val source = if (r.fromSensor) "health_connect_sync" else "manual_fingerstick"
                GlucoseReadingInputDto("hc-glucose-${r.id}", r.startedAt.toString(), value, source)
            }
            upload(items, { null }, uploads::glucose)
        }

        private suspend fun age(): Int? {
            if (!ageLoaded) {
                age = birthDate().getOrThrow()?.let { Period.between(it, LocalDate.now(clock)).years }
                ageLoaded = true
            }
            return age
        }

        /** Whether the API took all of them. Throws the [AppError] of the first batch that fails; the position then stays where it was. */
        private suspend fun <T> upload(items: List<T>, device: (T) -> String?, send: suspend (List<T>) -> Result<BatchResultDto>): Boolean {
            var allTaken = true
            for (batch in items.chunked(HealthUploads.MAX_BATCH)) {
                val result = send(batch).getOrThrow()
                if (result.rejected.isEmpty()) continue
                allTaken = false
                onRejected(result.rejected.size)
                log("$kind: rejected ${result.rejected.groupingBy { it.code }.eachCount()}")
                // Removed on the web or on another phone: respect it instead of registering it again.
                val gone = result.rejected.filter { it.code == "unknown_device" }.mapNotNull { r -> batch.getOrNull(r.index)?.let(device) }.toSet()
                if (gone.isNotEmpty()) {
                    store.update { s ->
                        val origins = s.devices.filterValues { it in gone }.keys
                        s.copy(devices = s.devices - origins, removed = s.removed + origins)
                    }
                }
            }
            return allTaken
        }
    }

    /** The app left the screen in the middle of a sync that may only read while on it. */
    private class LeftScreen : Exception()

    private suspend fun isRemoved(origin: HealthOrigin) = originKey(origin) in store.read().removed

    /** The id of the watch in the API, registered the first time it is seen; null when it was removed. */
    private suspend fun deviceId(origin: HealthOrigin): String? {
        val key = originKey(origin)
        val state = store.read()
        if (key in state.removed) return null
        state.devices[key]?.let { return it }
        val model = origin.model
        val maker = origin.manufacturer
        val name = when {
            model != null && maker != null && !model.startsWith(maker, ignoreCase = true) -> "$maker $model"
            else -> model ?: maker ?: source.appName(origin.packageName) ?: origin.packageName
        }
        val type = if (origin.type == WearableType.Band) "smartband" else "smartwatch"
        val id = uploads.registerDevice(type, name.take(MAX_TEXT), key).getOrThrow()
        store.update { it.copy(devices = it.devices + (key to id)) }
        return id
    }

    companion object {
        val FIRST_DAYS: Duration = Duration.ofDays(7)
        /** Without the history permission Health Connect shows 30 days. */
        val READABLE_DAYS: Duration = Duration.ofDays(30)
        private val CLOCK_TOLERANCE: Duration = Duration.ofMinutes(5)
        private val SETTLE_TIME: Duration = Duration.ofMinutes(20)
        private val REFUSED_SHOWN: Duration = Duration.ofDays(1)
        /** What the API takes. */
        private val HEART_RATE_LIMITS = 25..250
        /** Only the latest records still grow; one that is forgotten is sent whole again, without duplicates. */
        private const val SENT_RECORDS = 50
        private const val MAX_MINUTES = 1440L
        private const val MAX_TEXT = 100
        private const val ORIGIN_PREFIX = "hc:"
        private val RETRY_STATUS = setOf(408, 429)

        /** Stands for the serial number, which Health Connect does not give: the same watch and app, the same device. */
        fun originKey(o: HealthOrigin): String =
            listOf(ORIGIN_PREFIX.dropLast(1), o.packageName, o.manufacturer.orEmpty(), o.model.orEmpty()).joinToString(":").take(MAX_TEXT)

        private val HealthOrigin.isWearable get() = type == WearableType.Watch || type == WearableType.Band
        /** Many apps do not say which device measured; a heart rate then comes most likely from a watch. */
        private val HealthOrigin.mayBeWearable get() = isWearable || type == WearableType.Unknown

        private val HealthKind.share get() = when (this) {
            HealthKind.HeartRate -> HealthShare.HeartRate
            HealthKind.Exercise -> HealthShare.Effort
            HealthKind.Glucose -> HealthShare.Glucose
        }
        private val WATCH_SHARES = setOf(HealthShare.HeartRate, HealthShare.Steps, HealthShare.Effort)
        private val HealthShare.access get() = when (this) {
            HealthShare.HeartRate -> setOf(HealthAccess.HeartRate)
            HealthShare.Steps -> setOf(HealthAccess.Steps, HealthAccess.Exercise) // they go inside the sessions
            HealthShare.Effort -> setOf(HealthAccess.Exercise)
            HealthShare.Glucose -> setOf(HealthAccess.Glucose)
        }
        private val HealthShare.shown get() = ShareKind.entries.first { it.share == this }
        private val HealthShare.kind get() = HealthKind.entries.firstOrNull { it.share == this }
        private val HealthKind.access get() = when (this) {
            HealthKind.HeartRate -> HealthAccess.HeartRate
            HealthKind.Exercise -> HealthAccess.Exercise
            HealthKind.Glucose -> HealthAccess.Glucose
        }
    }
}

/** Null for what the API has no place for. */
internal val ShareKind.share: HealthShare? get() = when (this) {
    ShareKind.HeartRate -> HealthShare.HeartRate
    ShareKind.Steps -> HealthShare.Steps
    ShareKind.Effort -> HealthShare.Effort
    ShareKind.Glucose -> HealthShare.Glucose
    ShareKind.Sleep -> null
}

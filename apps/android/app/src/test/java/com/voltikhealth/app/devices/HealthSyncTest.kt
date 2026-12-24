package com.voltikhealth.app.devices

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.voltikhealth.app.LISBON
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.healthconnect.ExerciseTotals
import com.voltikhealth.app.data.healthconnect.HealthAccess
import com.voltikhealth.app.data.healthconnect.HealthChanges
import com.voltikhealth.app.data.healthconnect.HealthConnectError
import com.voltikhealth.app.data.healthconnect.HealthConnectSource
import com.voltikhealth.app.data.healthconnect.HealthKind
import com.voltikhealth.app.data.healthconnect.HealthOrigin
import com.voltikhealth.app.data.healthconnect.HealthPage
import com.voltikhealth.app.data.healthconnect.HealthRecord
import com.voltikhealth.app.data.healthconnect.HeartBeat
import com.voltikhealth.app.data.healthconnect.WearableType
import com.voltikhealth.app.data.repo.HealthUploads
import com.voltikhealth.app.domain.BackgroundRead
import com.voltikhealth.app.domain.HealthSupport
import com.voltikhealth.app.domain.ShareKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val WATCH = HealthOrigin("com.watch.app", WearableType.Watch, "Samsung", "Galaxy Watch6")

private fun ago(minutes: Long): Instant = NOW.minus(Duration.ofMinutes(minutes))
private fun beats(id: String, vararg minutesAgo: Long, origin: HealthOrigin = WATCH) =
    HealthRecord.HeartRate(id, ago(minutesAgo.max()), origin, minutesAgo.map { HeartBeat(ago(it), 80) })
private fun session(id: String, start: Long = 60, end: Long = 25, origin: HealthOrigin = WATCH, title: String? = null) =
    HealthRecord.Exercise(id, ago(start), ago(end), origin, ExerciseSessionRecord.EXERCISE_TYPE_WALKING, title)

/** Health Connect in memory. A token is the number of changes already seen. */
private class FakeSource : HealthConnectSource {
    var available = HealthSupport.Available
    var access: Set<HealthAccess> = HealthAccess.entries.toSet()
    val history = mutableListOf<HealthRecord>()
    val written = mutableListOf<HealthRecord>()
    var pageSize = 100
    var expireOnce = false
    var error: HealthConnectError? = null
    var totals = ExerciseTotals()
    var askedTotals: Set<HealthAccess>? = null
    val reads = mutableListOf<Instant>()
    var onRead: suspend () -> Unit = {}
    var onChanges: suspend () -> Unit = {}
    var totalsError: HealthConnectError? = null
    /** Whether Health Connect hides the records of other apps, as it does in the background. */
    var hidden: () -> Boolean = { false }

    private fun List<HealthRecord>.of(kind: HealthKind) = filter {
        when (kind) {
            HealthKind.HeartRate -> it is HealthRecord.HeartRate
            HealthKind.Exercise -> it is HealthRecord.Exercise
            HealthKind.Glucose -> it is HealthRecord.Glucose
        }
    }

    override fun availability() = available
    override fun offersBackground() = true
    override suspend fun granted() = access
    override suspend fun changesToken(kind: HealthKind) = "${kind.name}/${written.of(kind).size}"
    override suspend fun changes(token: String): HealthChanges {
        if (expireOnce) {
            expireOnce = false
            return HealthChanges(emptyList(), token, hasMore = false, expired = true)
        }
        onChanges()
        error?.let { throw it }
        // As Health Connect does: no failure, no records, and a position past them.
        if (hidden()) return HealthChanges(emptyList(), token.substringBefore('/').let { "$it/${written.of(HealthKind.valueOf(it)).size}" }, hasMore = false)
        val (kind, seen) = token.split("/").let { HealthKind.valueOf(it[0]) to it[1].toInt() }
        val all = written.of(kind)
        val next = minOf(seen + pageSize, all.size)
        return HealthChanges(all.subList(seen, next), "${kind.name}/$next", hasMore = next < all.size)
    }
    override suspend fun read(kind: HealthKind, from: Instant, to: Instant, page: String?): HealthPage {
        reads += from
        onRead()
        error?.let { throw it }
        if (hidden()) return HealthPage(emptyList(), null)
        val all = history.of(kind).filter { it.startedAt >= from && it.startedAt < to }.sortedBy { it.startedAt }
        val start = page?.toInt() ?: 0
        val end = minOf(start + pageSize, all.size)
        return HealthPage(all.subList(start, end), end.takeIf { it < all.size }?.toString())
    }
    override suspend fun totals(session: HealthRecord.Exercise, access: Set<HealthAccess>): ExerciseTotals {
        askedTotals = access
        totalsError?.let { throw it }
        return totals
    }
    override fun appName(packageName: String): String? = null
}

/** The API's rules that matter here: keys are stored once, removed devices are refused. */
private class FakeApi : Dispatcher() {
    val stored = linkedMapOf<String, JsonObject>()
    val devices = linkedMapOf<String, JsonObject>()
    val removedIds = mutableSetOf<String>()
    val batchSizes = mutableListOf<Int>()
    var batches = 0
    var rejectAll = false
    /** The batch with this number (from 1) gets this status instead. */
    var fail: Pair<Int, Int>? = null

    override fun dispatch(request: RecordedRequest): MockResponse {
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        if (request.url.encodedPath == "/v1/me/devices") {
            val serial = body.text("serial_or_mac")!!
            devices[serial] = body
            return json(201, """{"id":"device-${devices.keys.indexOf(serial)}","device_type":"smartwatch","brand_model":"x","connection_status":"active"}""")
        }
        batches++
        fail?.let { (n, status) -> if (n == batches) return json(status, """{"code":"x","message":"x"}""") }
        val items = body.values.single().jsonArray.map { it.jsonObject }
        batchSizes += items.size
        var inserted = 0
        val rejected = mutableListOf<String>()
        items.forEachIndexed { i, item ->
            when {
                rejectAll -> rejected += """{"index":$i,"code":"measured_at_in_future"}"""
                item.text("device_id") in removedIds -> rejected += """{"index":$i,"code":"unknown_device"}"""
                stored.putIfAbsent(item.text("idempotency_key")!!, item) == null -> inserted++
            }
        }
        return json(200, """{"inserted":$inserted,"duplicates":${items.size - inserted - rejected.size},"rejected":$rejected}""")
    }

    private fun json(code: Int, body: String) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()
}

private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.content

class HealthSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val api = FakeApi()
    private val source = FakeSource()
    private val logs = mutableListOf<String>()
    private var signedIn = true
    private var onScreen = true
    private var diskFull = false
    private var now = NOW
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = LISBON
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }
    private lateinit var store: DeviceSyncStore
    private lateinit var sync: HealthSync

    @Before fun setUp() {
        server.dispatcher = api
        server.start()
        val file = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("d.preferences_pb").also { it.delete() } }
        store = DeviceSyncStore(
            object : DataStore<Preferences> {
                override val data = file.data
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                    if (diskFull) throw IOException("disk full") else file.updateData(transform)
            },
        ) { logs += it }
        sync = HealthSync(
            source, HealthUploads(ApiClient.create(server.url("/").toString(), { "t" }, {}, "test")), store, clock,
            inForeground = { onScreen },
            signedIn = { signedIn },
            birthDate = { Result.success(LocalDate.of(1968, 3, 2)) }, // 58 years old: 220 - 58 = 162
            exerciseName = { "Caminhada" },
            log = { logs += it },
        )
    }

    @After fun tearDown() = server.close()

    private suspend fun share(vararg shares: HealthShare) {
        sync.attach("ana")
        shares.forEach { sync.setShared(setOf(it), true) }
    }

    @Test fun `nothing leaves the phone until the person shares it`() = runTest {
        source.history += beats("r1", 10)
        sync.attach("ana")
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertEquals(0, server.requestCount)
    }

    @Test fun `heart rate goes with the watch, the record id and the sample time`() = runTest {
        source.history += beats("r1", 10, 5)
        share(HealthShare.HeartRate)
        assertEquals(SyncOutcome.Done, sync.sync())
        val device = api.devices.values.single()
        assertEquals("smartwatch", device.text("device_type"))
        assertEquals("Samsung Galaxy Watch6", device.text("brand_model"))
        assertEquals("hc:com.watch.app:Samsung:Galaxy Watch6", device.text("serial_or_mac"))
        assertEquals(setOf("hc-r1-${ago(10)}", "hc-r1-${ago(5)}"), api.stored.keys)
        assertEquals("device-0", api.stored.values.first().text("device_id"))
        assertEquals(NOW.toEpochMilli(), store.read().lastSyncAt)
    }

    @Test fun `the second sync sends only what is new, even when it was measured before`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        sync.sync()
        val before = api.batches
        sync.sync()
        assertEquals("nothing new, nothing sent", before, api.batches)

        source.written += beats("late", 300) // the watch reached the phone hours later
        sync.sync()
        assertTrue("hc-late-${ago(300)}" in api.stored)
        assertEquals(2, api.stored.size)
        assertEquals("the watch is registered once", 1, api.devices.size)
    }

    @Test fun `a failure in the middle resumes and stores nothing twice`() = runTest {
        source.pageSize = 1
        source.history += listOf(beats("a", 30), beats("b", 20), beats("c", 10))
        api.fail = 2 to 503
        share(HealthShare.HeartRate)
        assertEquals(SyncOutcome.Retry, sync.sync())
        assertEquals(1, api.stored.size)
        assertNull(store.read().lastSyncAt)

        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(3, api.stored.size)
        assertEquals("reads again from the last page that arrived", ago(30), source.reads[2])
    }

    @Test fun `a change that could not be sent is sent next time`() = runTest {
        share(HealthShare.HeartRate)
        sync.sync()
        source.written += beats("n", 1)
        api.fail = api.batches + 1 to 503
        assertEquals(SyncOutcome.Retry, sync.sync())
        assertTrue(api.stored.isEmpty())
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(1, api.stored.size)
    }

    @Test fun `offline is retried, a refused request is not`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        api.fail = 1 to 400
        assertEquals(SyncOutcome.Failed, sync.sync())
        api.fail = 2 to 429
        assertEquals(SyncOutcome.Retry, sync.sync())
        server.close()
        assertEquals(SyncOutcome.Retry, sync.sync())
    }

    @Test fun `an expired token reads again from the last sync, without duplicates`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        sync.sync()
        now = NOW.plus(Duration.ofDays(40)) // the phone was off for more than a month
        source.history += listOf(beats("lost", -24 * 60), beats("recent", -39 * 24 * 60))
        source.expireOnce = true
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals("Health Connect shows 30 days", now.minus(Duration.ofDays(30)), source.reads.last())
        assertEquals(setOf("hc-r1-${ago(10)}", "hc-recent-${ago(-39 * 24 * 60)}"), api.stored.keys)
        assertNull(store.read().progress.getValue(HealthKind.HeartRate).readFrom)
    }

    @Test fun `batches have at most 500 items`() = runTest {
        source.history += HealthRecord.HeartRate("r", ago(1200), WATCH, (1L..1200L).map { HeartBeat(ago(it), 70) })
        share(HealthShare.HeartRate)
        sync.sync()
        assertEquals(listOf(500, 500, 200), api.batchSizes)
        assertEquals(1200, api.stored.size)
    }

    @Test fun `only the last 7 days the first time, only from now on after turning it off and on`() = runTest {
        source.history += listOf(beats("old", 8 * 24 * 60), beats("recent", 6 * 24 * 60))
        share(HealthShare.HeartRate)
        sync.sync()
        assertEquals(listOf("hc-recent-${ago(6 * 24 * 60)}"), api.stored.keys.toList())

        sync.setShared(setOf(HealthShare.HeartRate), false)
        source.written += beats("private", 5)
        source.history += beats("private", 5)
        assertEquals(SyncOutcome.Skipped, sync.sync())
        sync.setShared(setOf(HealthShare.HeartRate), true)
        sync.sync()
        assertEquals(1, api.stored.size)
    }

    @Test fun `a permission taken away stops only that kind and is remembered for the screen`() = runTest {
        source.history += listOf(beats("r1", 10), HealthRecord.Glucose("g1", ago(10), 110, fromSensor = true))
        source.access -= HealthAccess.HeartRate
        share(HealthShare.HeartRate, HealthShare.Glucose)
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(setOf("hc-glucose-g1"), api.stored.keys)
        assertEquals(setOf(HealthKind.HeartRate), store.read().notAllowed)
    }

    @Test fun `off screen it needs the background permission`() = runTest {
        source.history += beats("r1", 10)
        source.access -= HealthAccess.Background
        onScreen = false
        share(HealthShare.HeartRate)
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertTrue(source.reads.isEmpty())
        source.access += HealthAccess.Background
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(1, api.stored.size)
    }

    @Test fun `leaving the app in the middle of a read never counts the missing data as sent`() = runTest {
        source.pageSize = 1
        source.history += listOf(beats("a", 30), beats("b", 20), beats("c", 10))
        source.access -= HealthAccess.Background
        share(HealthShare.HeartRate)
        // Off screen, Health Connect answers with nothing instead of failing.
        source.onRead = { if (source.reads.size == 2) onScreen = false }
        source.hidden = { !onScreen }
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertEquals(1, api.stored.size)
        assertNull(store.read().lastSyncAt)
        assertTrue(store.read().notAllowed.isEmpty())

        onScreen = true
        source.onRead = {}
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(3, api.stored.size)
    }

    @Test fun `leaving the app while the changes are read loses nothing either`() = runTest {
        share(HealthShare.HeartRate)
        source.access -= HealthAccess.Background
        source.hidden = { !onScreen }
        sync.sync()
        source.written += beats("r1", 5)
        source.onChanges = { onScreen = false }
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertTrue(api.stored.isEmpty())
        source.onChanges = {}
        onScreen = true
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(1, api.stored.size)
    }

    @Test fun `a change that cannot be read now is read next time`() = runTest {
        share(HealthShare.HeartRate)
        sync.sync()
        source.written += beats("r1", 5)
        source.error = HealthConnectError.Temporary(IllegalStateException())
        assertEquals(SyncOutcome.Retry, sync.sync())
        source.error = null
        sync.sync()
        assertEquals(1, api.stored.size)
    }

    @Test fun `a session waits until its steps and heart rate had time to come`() = runTest {
        source.history += session("first", start = 40, end = 5)
        source.history += session("older", start = 90, end = 60)
        share(HealthShare.Effort)
        sync.sync()
        assertEquals(setOf("hc-exercise-older"), api.stored.keys)
        now = NOW.plus(Duration.ofMinutes(15))
        sync.sync()
        assertEquals(setOf("hc-exercise-older", "hc-exercise-first"), api.stored.keys)

        source.written += session("change", start = -5, end = -14) // ended a minute ago
        sync.sync()
        assertEquals(2, api.stored.size)
        now = NOW.plus(Duration.ofMinutes(40))
        source.totals = ExerciseTotals(steps = 900)
        sync.sync()
        assertEquals("900", api.stored["hc-exercise-change"]!!.text("total_steps"))
    }

    @Test fun `steps taken away in the middle do not stop the sessions`() = runTest {
        source.history += session("s1")
        share(HealthShare.Effort, HealthShare.Steps)
        source.totalsError = HealthConnectError.NotAllowed(SecurityException())
        assertEquals(SyncOutcome.Retry, sync.sync())
        assertTrue(store.read().notAllowed.isEmpty())
        source.totalsError = null
        sync.sync()
        assertEquals(1, api.stored.size)
    }

    @Test fun `the sessions of a removed watch stop too`() = runTest {
        share(HealthShare.HeartRate, HealthShare.Effort)
        source.history += beats("r1", 10)
        source.history += beats("r2", 9, origin = WATCH.copy(model = "Other"))
        sync.sync()
        val first = store.read().devices.entries.first()
        sync.deviceRemoved(first.value, first.key)
        val origin = if (first.key.endsWith("Other")) WATCH.copy(model = "Other") else WATCH
        source.written += session("s1", origin = origin)
        sync.sync()
        assertTrue(api.stored.keys.none { it.startsWith("hc-exercise") })
    }

    @Test fun `signed out by the API, nothing moves on`() = runTest {
        source.history += beats("r1", 5)
        share(HealthShare.HeartRate)
        api.fail = 1 to 401
        assertEquals(SyncOutcome.Skipped, sync.sync())
        api.fail = null
        sync.sync()
        assertEquals(1, api.stored.size)
    }

    @Test fun `what was refused stays on the screen for a day`() = runTest {
        source.history += beats("r1", 5)
        share(HealthShare.HeartRate)
        api.rejectAll = true
        sync.sync()
        api.rejectAll = false
        sync.sync()
        assertEquals(1, sync.sharing().refused)
        now = NOW.plus(Duration.ofHours(25))
        sync.sync()
        assertEquals(0, sync.sharing().refused)
    }

    @Test fun `a sync cut by the network keeps what it knew about the other permissions`() = runTest {
        source.access -= HealthAccess.Glucose
        share(HealthShare.HeartRate, HealthShare.Glucose)
        sync.sync()
        assertEquals(setOf(HealthKind.Glucose), store.read().notAllowed)
        source.written += beats("n", 1)
        api.fail = api.batches + 1 to 503
        assertEquals(SyncOutcome.Retry, sync.sync())
        assertEquals(setOf(HealthKind.Glucose), store.read().notAllowed)
    }

    @Test fun `a lost token also recovers what was measured before the last sync but arrived after it`() = runTest {
        share(HealthShare.HeartRate)
        sync.sync()
        source.history += beats("late", 300)
        source.expireOnce = true
        now = NOW.plusSeconds(3600)
        sync.sync()
        assertEquals(setOf("hc-late-${ago(300)}"), api.stored.keys)
    }

    @Test fun `Health Connect busy is retried, missing is not`() = runTest {
        share(HealthShare.HeartRate)
        source.error = HealthConnectError.Temporary(IllegalStateException("quota"))
        assertEquals(SyncOutcome.Retry, sync.sync())
        source.available = HealthSupport.UpdateRequired
        assertEquals(SyncOutcome.Skipped, sync.sync())
    }

    @Test fun `a record nobody can read stops only its kind and shows as a failure`() = runTest {
        source.history += listOf(beats("r1", 10), HealthRecord.Glucose("g1", ago(10), 110, fromSensor = true))
        source.onRead = { source.error = if (source.reads.size == 1) HealthConnectError.Unreadable(IllegalArgumentException("bpm 999")) else null }
        share(HealthShare.HeartRate, HealthShare.Glucose)
        assertEquals(SyncOutcome.Failed, sync.sync())
        assertEquals(setOf("hc-glucose-g1"), api.stored.keys)
        assertEquals(SyncOutcome.Failed, store.read().lastOutcome)
        assertFalse("no health values in the log", logs.any { "999" in it })
    }

    @Test fun `what the API refuses is counted for the screen`() = runTest {
        source.history += beats("r1", 10, 5)
        api.rejectAll = true
        share(HealthShare.HeartRate)
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(2, store.read().lastRejected)
    }

    @Test fun `a full disk never crashes the sync nor stops the sign-out`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        diskFull = true
        assertEquals(SyncOutcome.Retry, sync.sync())
        sync.detach(forget = true)
        val sent = api.batches
        assertEquals("signed out, even if it could not be saved", SyncOutcome.Skipped, sync.sync())
        assertEquals(sent, api.batches)
        diskFull = false
        assertTrue(sync.attach("rui").shares.isEmpty())
    }

    @Test fun `a session takes its totals and an intensity from the heart rate`() = runTest {
        source.history += session("s1", title = " Volta ao parque ")
        source.totals = ExerciseTotals(steps = 4120, avgBpm = 120, activeKcal = 180.4) // 120 of 162: 74 %
        share(HealthShare.HeartRate, HealthShare.Steps, HealthShare.Effort)
        sync.sync()
        val a = api.stored.getValue("hc-exercise-s1")
        assertEquals("Volta ao parque", a.text("activity_name"))
        assertEquals("35", a.text("duration_minutes"))
        assertEquals("moderate", a.text("intensity"))
        assertEquals("4120", a.text("total_steps"))
        assertEquals("120", a.text("avg_heart_rate_bpm"))
        assertEquals("180", a.text("calories_burned_kcal"))
        assertEquals("device-0", a.text("device_id"))
    }

    @Test fun `steps and heart rate that are not shared are not even read`() = runTest {
        source.history += session("s1")
        share(HealthShare.Effort)
        sync.sync()
        assertEquals(setOf(HealthAccess.Calories), source.askedTotals)
        val a = api.stored.getValue("hc-exercise-s1")
        assertEquals("Caminhada", a.text("activity_name"))
        assertEquals("light", a.text("intensity"))
        assertNull(a["total_steps"])
        assertNull(a["avg_heart_rate_bpm"])
    }

    @Test fun `sessions still going or too short are left out, and the phone is not a watch`() = runTest {
        val phone = HealthOrigin("com.phone.app", WearableType.Phone, "Google", "Pixel")
        source.history += listOf(session("going", 30, -10), session("short", 30, 30), session("phone", origin = phone), beats("camera", 5, origin = phone))
        share(HealthShare.Effort, HealthShare.HeartRate)
        sync.sync()
        assertEquals(setOf("hc-exercise-phone"), api.stored.keys)
        assertNull(api.stored.values.single()["device_id"])
        assertTrue(api.devices.isEmpty())
    }

    @Test fun `only sensor glucose counts as a sensor, and no glucose names a device`() = runTest {
        source.history += listOf(HealthRecord.Glucose("cgm", ago(10), 110, true), HealthRecord.Glucose("finger", ago(5), 130, false))
        share(HealthShare.Glucose)
        sync.sync()
        assertEquals("health_connect_sync", api.stored.getValue("hc-glucose-cgm").text("source"))
        assertEquals("manual_fingerstick", api.stored.getValue("hc-glucose-finger").text("source"))
        assertTrue(api.stored.values.all { it["device_id"] == null })
    }

    @Test fun `a watch removed elsewhere is not registered again`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        sync.sync()
        api.removedIds += "device-0"
        api.devices.clear()
        source.written += beats("r2", 2)
        assertEquals(SyncOutcome.Done, sync.sync())
        source.written += beats("r3", 1)
        assertEquals(SyncOutcome.Done, sync.sync())
        assertEquals(1, api.stored.size)
        assertTrue(api.devices.isEmpty())
        assertEquals(setOf(HealthSync.originKey(WATCH)), store.read().removed)
        assertTrue(logs.single().contains("unknown_device"))
    }

    @Test fun `another person starts with nothing shared, the same person keeps the choices`() = runTest {
        share(HealthShare.HeartRate)
        sync.detach(forget = false) // the session expired
        source.history += beats("r1", 10)
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertEquals(setOf(HealthShare.HeartRate), sync.attach("ana").shares)
        assertTrue(sync.attach("rui").shares.isEmpty())
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertEquals(0, server.requestCount)
    }

    @Test fun `signing out stops a running sync before it returns, and forgets`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        val reading = CompletableDeferred<Unit>()
        source.onRead = { reading.complete(Unit); awaitCancellation() }
        val running = async { sync.sync() }
        reading.await()
        assertEquals(SyncOutcome.Busy, sync.sync())
        sync.detach(forget = true)
        assertEquals(SyncOutcome.Skipped, running.await())
        assertEquals(DeviceSyncState(), store.read())
        assertEquals(0, server.requestCount)
    }

    @Test fun `signed out, nothing is read`() = runTest {
        share(HealthShare.HeartRate)
        signedIn = false
        assertEquals(SyncOutcome.Skipped, sync.sync())
        assertFalse(source.reads.isNotEmpty())
    }

    @Test fun `the screen gets what is chosen, allowed and last sent`() = runTest {
        source.history += beats("r1", 10)
        source.access = setOf(HealthAccess.HeartRate, HealthAccess.Exercise)
        share(HealthShare.HeartRate, HealthShare.Glucose)
        sync.sync()
        val s = sync.sharing()
        assertEquals(listOf(ShareKind.HeartRate, ShareKind.Steps, ShareKind.Effort, ShareKind.Glucose), s.toggles.map { it.kind })
        assertEquals(listOf(ShareKind.HeartRate, ShareKind.Glucose), s.toggles.filter { it.on }.map { it.kind })
        assertEquals(listOf(ShareKind.HeartRate, ShareKind.Effort), s.toggles.filter { it.allowed }.map { it.kind })
        assertEquals(BackgroundRead.Missing, s.background)
        assertEquals(NOW, s.lastSyncAt)
        source.available = HealthSupport.UpdateRequired
        assertEquals(HealthSupport.UpdateRequired, sync.sharing().support)
        assertTrue(sync.sharing().toggles.none { it.allowed })
    }

    @Test fun `a removed watch stops, and only comes back when asked`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate, HealthShare.Glucose)
        sync.sync()
        val after = sync.deviceRemoved("device-0", null)
        assertEquals(setOf(HealthShare.Glucose), after.shares) // glucose does not come from the watch
        assertTrue(sync.sharing().removedWatch)
        // Sharing from a watch again, after nothing was, is asking for it.
        assertTrue(sync.setShared(setOf(HealthShare.HeartRate), true).removed.isEmpty())
        now = NOW.plusSeconds(300)
        source.history += beats("r2", -1) // measured after sharing again
        sync.sync()
        assertEquals(1, store.read().devices.size)
    }

    @Test fun `with another watch in use a removed one stays out until connected again`() = runTest {
        val old = WATCH.copy(model = "Old Watch")
        source.history += listOf(beats("r1", 10), beats("r2", 9, origin = old))
        share(HealthShare.HeartRate)
        sync.sync()
        sync.deviceRemoved(store.read().devices.getValue(HealthSync.originKey(old)), HealthSync.originKey(old))
        assertEquals(setOf(HealthShare.HeartRate), store.read().shares)
        sync.setShared(setOf(HealthShare.Steps, HealthShare.Effort), true)
        assertEquals(setOf(HealthSync.originKey(old)), store.read().removed)
        assertTrue(sync.reconnectWatches().removed.isEmpty())
    }

    @Test fun `what is measured while the permission was taken away is never sent`() = runTest {
        source.history += beats("r1", 10)
        share(HealthShare.HeartRate)
        sync.sync()
        source.access = emptySet()
        onScreen = false // noticed even when nothing could be read
        sync.sync()
        assertEquals(setOf(HealthKind.HeartRate), store.read().notAllowed)
        onScreen = true
        source.written += beats("between", -5)
        source.history += beats("between", -5)
        now = NOW.plusSeconds(600)
        source.access = HealthAccess.entries.toSet()
        sync.sync()
        now = NOW.plusSeconds(720)
        source.written += beats("after", -11)
        sync.sync()
        assertEquals(listOf("r1", "after"), api.stored.keys.map { it.split("-")[1] })
    }

    @Test fun `a watch this phone never saw is not registered after it is removed`() = runTest {
        share(HealthShare.HeartRate)
        sync.deviceRemoved("from-another-phone", HealthSync.originKey(WATCH))
        source.history += beats("r1", 10)
        sync.sync()
        assertEquals(0, server.requestCount)
        assertTrue(sync.sharing().removedWatch)
    }

    @Test fun `with nobody attached a choice fails instead of being lost, and nothing chosen shows`() = runTest {
        assertTrue(runCatching { sync.setShared(setOf(HealthShare.HeartRate), true) }.exceptionOrNull() is AppError)
        share(HealthShare.HeartRate)
        sync.detach(forget = false)
        assertTrue(sync.sharing().toggles.none { it.on })
    }

    @Test fun `glucose and heart rate follow the limits of the API`() = runTest {
        fun glucose(id: String, value: Int) = HealthRecord.Glucose(id, ago(5), value, fromSensor = false)
        source.history += listOf(glucose("lo", 15), glucose("hi", 600), glucose("none", 0), glucose("ok", 104))
        source.history += HealthRecord.HeartRate("r1", ago(9), WATCH, listOf(24, 25, 250, 251).mapIndexed { i, bpm -> HeartBeat(ago(9L - i), bpm) })
        share(HealthShare.Glucose, HealthShare.HeartRate)
        sync.sync()
        assertEquals(
            mapOf("hc-glucose-lo" to "20", "hc-glucose-hi" to "550", "hc-glucose-ok" to "104"),
            api.stored.filterKeys { it.startsWith("hc-glucose") }.mapValues { it.value.text("value_mg_dl") },
        )
        assertEquals(listOf("25", "250"), api.stored.filterKeys { it.startsWith("hc-r1") }.values.map { it.text("bpm") })
    }

    @Test fun `a record that grows sends only what is new in it`() = runTest {
        share(HealthShare.HeartRate)
        sync.sync()
        suspend fun sent(record: HealthRecord): Int {
            api.batchSizes.clear()
            source.written += record
            sync.sync()
            return api.batchSizes.sum()
        }
        assertEquals(3, sent(beats("day", 30, 29, 28)))
        assertEquals(2, sent(beats("day", 30, 29, 28, 20, 19)))
        assertEquals(0, sent(beats("day", 30, 29, 28, 20, 19)))
        // Samples that arrive late, in the middle: all of it again, and none is lost.
        assertEquals(7, sent(beats("day", 30, 29, 28, 25, 20, 19, 10)))
        assertEquals(7, api.stored.size)
        // Refused now, it may be taken later: not noted as sent.
        api.rejectAll = true
        assertEquals(1, sent(beats("day", 30, 29, 28, 25, 20, 19, 10, 5)))
        api.rejectAll = false
        assertEquals(1, sent(beats("day", 30, 29, 28, 25, 20, 19, 10, 5)))
        assertEquals(8, api.stored.size)
    }

    @Test fun `a record that grew without a network is sent when it is back`() = runTest {
        share(HealthShare.HeartRate)
        sync.sync()
        source.written += beats("day", 30)
        sync.sync()
        source.written += beats("day", 30, 20)
        api.fail = api.batches + 1 to 503
        assertEquals(SyncOutcome.Retry, sync.sync())
        assertEquals(1, api.stored.size)
        sync.sync()
        assertEquals(2, api.stored.size)
    }
}

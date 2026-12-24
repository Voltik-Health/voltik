package com.voltikhealth.app.devices

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.ble.MeterReadout
import com.voltikhealth.app.data.ble.MeterRecord
import com.voltikhealth.app.data.ble.MeterSource
import com.voltikhealth.app.data.repo.HealthUploads
import com.voltikhealth.app.data.repo.RemoteMeterRepository
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.MeterActivity
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterSkip
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.util.Base64

private const val ADDRESS = "AA:BB:CC:DD:EE:FF"

private fun record(sequence: Int, minutesAgo: Long, value: Int? = 110, skip: MeterSkip? = null): MeterRecord {
    val at = NOW.minus(Duration.ofMinutes(minutesAgo))
    return MeterRecord(sequence, "t$minutesAgo", at, value, skip)
}

private class FakeMeter : MeterSource {
    var records = listOf<MeterRecord>()
    var serial = "SN1"
    var unreadable = 0
    var onRead: suspend () -> Unit = {}
    override fun readiness(toSearch: Boolean) = MeterReadiness.Ready
    override fun search() = emptyFlow<List<FoundMeter>>()
    override suspend fun read(address: String): MeterReadout {
        onRead()
        return MeterReadout(serial, "Accu-Chek Guide", 80, records, unreadable)
    }
}

class MeterSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val meter = FakeMeter()
    private val stored = linkedMapOf<String, JsonObject>()
    private val requests = mutableListOf<Pair<String, JsonObject>>()
    /** Path ending to the status it answers instead. */
    private val fail = mutableMapOf<String, Int>()
    private val gone = mutableSetOf<String>()
    private var registered = 0
    private var refuseFirst = false
    private var scheduled = 0
    private lateinit var sync: MeterSync
    private lateinit var store: MeterStore
    private val file by lazy { PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("m.preferences_pb").also { it.delete() } } }

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                requests += "${request.method} $path" to body
                fail.entries.firstOrNull { path.endsWith(it.key) }?.let { return json(it.value, """{"code":"x","message":"x"}""") }
                if (path == "/v1/me/devices") return json(201, """{"id":"m${++registered}","device_type":"glucometer","brand_model":"x","connection_status":"active"}""")
                if (path.endsWith("/status")) {
                    return if (path.split("/")[4] in gone) json(404, """{"code":"not_found","message":"x"}""")
                    else json(200, """{"id":"m1","device_type":"glucometer","brand_model":"x","connection_status":"active"}""")
                }
                val items = body.values.single().jsonArray.map { it.jsonObject }
                val inserted = items.count { stored.putIfAbsent(it["idempotency_key"]!!.jsonPrimitive.content, it) == null }
                return json(200, """{"inserted":$inserted,"duplicates":${items.size - inserted},"rejected":${if (refuseFirst) """[{"index":0,"code":"measured_at_in_future"}]""" else "[]"}}""")
            }
        }
        server.start()
        store = MeterStore(
            file,
            object : TokenCipher {
                override fun encrypt(plain: String): String = Base64.getEncoder().encodeToString(plain.toByteArray())
                override fun decrypt(stored: String) = runCatching { String(Base64.getDecoder().decode(stored)) }.getOrNull()
            },
        ) {}
        sync = MeterSync(meter, HealthUploads(ApiClient.create(server.url("/").toString(), { "t" }, {}, "test")), store, FIXED_CLOCK, { true }, { scheduled++ }, {})
    }

    @After fun tearDown() = server.close()

    private fun json(code: Int, body: String) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Test fun `a reading goes as a finger-prick, without a device, and the meter is registered`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(7, 5, 104))
        assertEquals(1, sync.read(ADDRESS).new)
        assertEquals(SyncOutcome.Done, sync.send())
        val sent = stored.values.single()
        assertEquals("SN1-7-t5", sent["idempotency_key"]!!.jsonPrimitive.content)
        assertEquals("manual_fingerstick", sent["source"]!!.jsonPrimitive.content)
        assertEquals("104", sent["value_mg_dl"]!!.jsonPrimitive.content)
        assertFalse("device_id" in sent)
        val device = requests.single { it.first == "POST /v1/me/devices" }.second
        assertEquals("glucometer", device["device_type"]!!.jsonPrimitive.content)
        assertEquals("SN1", device["serial_or_mac"]!!.jsonPrimitive.content)
        val status = requests.single { it.first == "PATCH /v1/me/devices/m1/status" }.second
        assertEquals("80", status["battery_percent"]!!.jsonPrimitive.content)
        assertEquals(NOW.minusSeconds(300).toString(), status["last_reading_at"]!!.jsonPrimitive.content)
        assertEquals(SyncOutcome.Skipped, sync.send()) // nothing left
    }

    @Test fun `reading twice sends only what is new, also after the meter is reset`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 60), record(2, 50))
        sync.read(ADDRESS)
        assertEquals(0, sync.read(ADDRESS).new)
        meter.records = listOf(record(1, 10)) // memory cleared: the numbers start again
        assertEquals(1, sync.read(ADDRESS).new)
        sync.send()
        assertEquals(3, stored.size)
    }

    @Test fun `without a network the readings wait, and go once later`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5))
        sync.read(ADDRESS)
        fail["/batch"] = 503
        assertEquals(SyncOutcome.Retry, sync.send())
        assertEquals(1, store.read().pending.size)
        fail.clear()
        assertEquals(SyncOutcome.Done, sync.send())
        assertTrue(store.read().pending.isEmpty())
        assertEquals(1, stored.size)
    }

    @Test fun `what is not a sure blood reading stays out, and is counted once`() = runTest {
        sync.attach("ana")
        meter.records = listOf(
            record(1, 5), record(2, 6, skip = MeterSkip.ControlSolution), record(3, 7, null, MeterSkip.NoValue),
            record(4, 8 * 24 * 60),
        )
        val r = sync.read(ADDRESS)
        assertEquals(1, r.new)
        assertEquals(mapOf(MeterSkip.ControlSolution to 1, MeterSkip.NoValue to 1, MeterSkip.TooOld to 1), r.skipped)
        assertTrue(sync.read(ADDRESS).skipped.isEmpty())
        sync.send()
        assertEquals(1, stored.size)
    }

    @Test fun `a clock that is ahead makes the readings before it wrong too, and not those after it was set`() = runTest {
        sync.attach("ana")
        // One hour ahead: 1 looks fine, being old enough, and is an hour late. Then the person set the clock.
        meter.records = listOf(record(1, 30, 48), record(2, -60, 90), record(3, 2, 120))
        val r = sync.read(ADDRESS)
        assertEquals(1, r.new)
        assertEquals(mapOf(MeterSkip.WrongClock to 2), r.skipped)
        assertEquals(listOf(120), store.read().pending.map { it.valueMgDl })
    }

    @Test fun `a time a little ahead is sent as now`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, -4))
        sync.read(ADDRESS)
        assertEquals(NOW.toEpochMilli(), store.read().pending.single().measuredAt)
    }

    @Test fun `a shared meter can start with nothing of what it has`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 60), record(2, 5))
        assertEquals(0, sync.read(ADDRESS, fromNow = true).new)
        assertEquals(0, sync.read(ADDRESS).new)
        assertTrue(store.read().pending.isEmpty())
        assertEquals(1, store.read().meters.size)
    }

    @Test fun `each answer of the API keeps or lets go of the readings`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5))
        sync.read(ADDRESS)
        for ((status, outcome) in listOf(400 to SyncOutcome.Failed, 401 to SyncOutcome.Skipped, 429 to SyncOutcome.Retry, 500 to SyncOutcome.Retry)) {
            fail["/batch"] = status
            assertEquals("$status", outcome, sync.send())
            assertEquals("$status", 1, store.read().pending.size)
        }
        fail.clear()
        fail["/status"] = 503 // the reading went, the device did not
        assertEquals(SyncOutcome.Retry, sync.send())
        assertTrue(store.read().pending.isEmpty())
        assertTrue(store.read().meters.single().toReport)
    }

    @Test fun `a reading the API refuses is told`() = runTest {
        sync.attach("ana")
        refuseFirst = true
        meter.records = listOf(record(1, 5))
        sync.read(ADDRESS)
        assertEquals(SyncOutcome.Done, sync.send())
        assertEquals(1, store.read().refused)
        assertTrue(store.read().pending.isEmpty())
    }

    @Test fun `the upload waits for a network and is tried again only when that can help`() {
        assertEquals(NetworkType.CONNECTED, MeterUploadWorker.request().workSpec.constraints.requiredNetworkType)
        assertEquals(ListenableWorker.Result.retry(), MeterUploadWorker.resultOf(SyncOutcome.Retry))
        SyncOutcome.entries.filter { it != SyncOutcome.Retry }.forEach { assertEquals(ListenableWorker.Result.success(), MeterUploadWorker.resultOf(it)) }
    }

    @Test fun `an exception nobody expects does not leave the screen reading for ever`() = runTest {
        sync.attach("ana")
        meter.onRead = { throw IllegalStateException("phone") }
        val repo = RemoteMeterRepository(meter, sync, CoroutineScope(SupervisorJob() + Dispatchers.Default), FIXED_CLOCK) {}
        assertTrue(repo.read(ADDRESS).isFailure)
        assertTrue(repo.status.first().activity is MeterActivity.Failed)
    }

    @Test fun `a meter removed on the web and read again is registered again`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5))
        sync.read(ADDRESS)
        sync.send()
        gone += "m1"
        sync.read(ADDRESS)
        assertEquals(SyncOutcome.Done, sync.send())
        assertEquals("m2", store.read().meters.single().deviceId)
        assertTrue(runCatching { sync.remove("m2", "SN1") { throw AppError.Offline } }.isFailure)
        assertEquals(1, store.read().meters.size) // still in the API, so still here
        sync.remove("m2", "SN1") {}
        assertTrue(store.read().meters.isEmpty())
    }

    @Test fun `a reading that fails keeps nothing`() = runTest {
        sync.attach("ana")
        meter.onRead = { throw MeterError.Interrupted() }
        assertTrue(runCatching { sync.read(ADDRESS) }.exceptionOrNull() is MeterError.Interrupted)
        assertTrue(store.read().meters.isEmpty())
    }

    @Test fun `a reading stopped from outside is an answer, not silence`() = runTest {
        sync.attach("ana")
        meter.onRead = { throw kotlinx.coroutines.CancellationException("Request cancelled.") }
        val repo = RemoteMeterRepository(meter, sync, CoroutineScope(SupervisorJob() + Dispatchers.Default), FIXED_CLOCK) {}
        assertTrue(repo.read(ADDRESS).exceptionOrNull() is MeterError.Interrupted)
        assertTrue(repo.status.first().activity is MeterActivity.Failed)
    }

    @Test fun `what stayed out is still told to who left the screen, and only to them`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5, null, MeterSkip.NoValue))
        meter.unreadable = 1
        val repo = RemoteMeterRepository(meter, sync, CoroutineScope(SupervisorJob() + Dispatchers.Default), FIXED_CLOCK) {}
        repo.read(ADDRESS)
        val told = repo.status.first().activity as MeterActivity.Read
        assertEquals(mapOf(MeterSkip.NoValue to 1, MeterSkip.Unreadable to 1), told.result.skipped)
        sync.attach("rui")
        assertEquals(MeterActivity.None, repo.status.first().activity)
    }

    @Test fun `readings are scheduled before they are sent, and again when a removal stops them`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5))
        sync.read(ADDRESS)
        assertEquals(1, scheduled)
        sync.remove("none", "SN1") {}
        assertEquals(2, scheduled)
        assertEquals(1, store.read().pending.size)
    }

    @Test fun `signing out stops a reading and forgets, and nobody gets the readings of another person`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5))
        sync.read(ADDRESS)
        val connected = CompletableDeferred<Unit>()
        meter.onRead = { connected.complete(Unit); awaitCancellation() }
        val running = async { runCatching { sync.read(ADDRESS) } }
        connected.await()
        sync.detach(forget = false)
        assertTrue(running.await().isFailure)
        assertEquals(SyncOutcome.Skipped, sync.send())
        sync.attach("rui")
        assertTrue(store.read().pending.isEmpty())
        meter.onRead = {}
        sync.detach(forget = true)
        assertTrue(runCatching { sync.read(ADDRESS) }.exceptionOrNull() is AppError.SignedOut)
        assertTrue(requests.isEmpty())
    }

    @Test fun `glucose is not readable in the file`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5, 137))
        sync.read(ADDRESS)
        val onDisk = file.data.first()[stringPreferencesKey("meter_state")]!!
        assertFalse(onDisk.contains("137") || onDisk.contains("valueMgDl"))
    }

    @Test fun `from now on, a meter whose clock is behind still sends what is measured next`() = runTest {
        sync.attach("ana")
        // The second one is someone else's too: only the clock, a little ahead, puts it after now.
        val theirs = listOf(record(1, 60), record(2, -3))
        meter.records = theirs
        val first = sync.read(ADDRESS, fromNow = true)
        assertEquals(0, first.new)
        assertTrue(first.skipped.isEmpty())
        meter.records = theirs + record(3, 62, 48) // measured now, on a clock an hour behind
        assertEquals(1, sync.read(ADDRESS).new)
        assertEquals(listOf(48), store.read().pending.map { it.valueMgDl })
    }

    @Test fun `a record the meter sends twice counts once`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 5), record(1, 5), record(2, 4, null, MeterSkip.NoValue), record(2, 4, null, MeterSkip.NoValue))
        val r = sync.read(ADDRESS)
        assertEquals(1, r.new)
        assertEquals(mapOf(MeterSkip.NoValue to 1), r.skipped)
    }

    @Test fun `an old record is old, even when the clock was wrong after it`() = runTest {
        sync.attach("ana")
        meter.records = listOf(record(1, 8 * 24 * 60), record(2, 30), record(3, -60))
        assertEquals(mapOf(MeterSkip.TooOld to 1, MeterSkip.WrongClock to 2), sync.read(ADDRESS).skipped)
    }
}

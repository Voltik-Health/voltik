package com.voltikhealth.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.ble.AndroidMeterSource
import com.voltikhealth.app.data.healthconnect.AndroidHealthConnectSource
import com.voltikhealth.app.data.repo.HealthUploads
import com.voltikhealth.app.data.repo.IrisAnswer
import com.voltikhealth.app.data.repo.RemoteAccountRepository
import com.voltikhealth.app.data.repo.RemoteCareRepository
import com.voltikhealth.app.data.repo.RemoteDeviceRepository
import com.voltikhealth.app.data.repo.RemoteDiaryRepository
import com.voltikhealth.app.data.repo.RemoteGlucoseRepository
import com.voltikhealth.app.data.repo.RemoteIrisRepository
import com.voltikhealth.app.data.repo.RemoteProfessionalRepository
import com.voltikhealth.app.data.repo.RemoteReportRepository
import com.voltikhealth.app.data.repo.needsConsent
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.devices.DeviceSyncState
import com.voltikhealth.app.devices.DeviceSyncStore
import com.voltikhealth.app.devices.HealthShare
import com.voltikhealth.app.devices.HealthSync
import com.voltikhealth.app.devices.MeterStore
import com.voltikhealth.app.devices.MeterSync
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.DexcomAnswer
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.IrisRating
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.Thresholds
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The repositories against a fake API server: real HTTP, real JSON. */
class RemoteRepositoriesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private var unauthorized = 0
    private var token: String? = "session-token"
    private lateinit var api: VoltikApi

    @Before fun setUp() {
        server.start()
        api = ApiClient.create(server.url("/").toString(), { token }, { unauthorized++ }, "test")
    }

    @After fun tearDown() = server.close()

    private fun json(code: Int, body: String = "") =
        MockResponse.Builder().code(code).apply { if (body.isNotEmpty()) addHeader("Content-Type", "application/json").body(body) }.build()

    private fun sessionStore() = SessionStore(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("s.preferences_pb").also { it.delete() } },
        object : TokenCipher {
            override fun encrypt(plain: String) = "enc:$plain"
            override fun decrypt(stored: String) = stored.removePrefix("enc:")
        },
    )

    @Test fun `sends the bearer token and the user agent`() = runTest {
        server.enqueue(json(200, """{"id":"u1","full_name":"Ana","account_status":"active"}"""))
        RemoteAccountRepository(api, sessionStore()).me().getOrThrow()
        val request = server.takeRequest()
        assertEquals("Bearer session-token", request.headers["Authorization"])
        assertEquals("test", request.headers["User-Agent"])
        assertEquals("/v1/me", request.url.encodedPath)
    }

    @Test fun `401 ends the session, except on sign-in`() = runTest {
        server.enqueue(json(401, """{"code":"unauthenticated","message":"x"}"""))
        val result = RemoteAccountRepository(api, sessionStore()).me()
        assertEquals(AppError.SignedOut, result.exceptionOrNull())
        assertEquals(1, unauthorized)

        server.enqueue(json(401, """{"code":"invalid_provider_token","message":"x"}"""))
        RemoteAccountRepository(api, sessionStore()).signInWithGoogle("bad")
        assertEquals(1, unauthorized)
    }

    @Test fun `sign-in stores the session`() = runTest {
        val store = sessionStore()
        server.enqueue(
            json(200, """{"access_token":"new-token","token_type":"Bearer","expires_at":"2026-12-04T14:05:00Z",
                "user":{"id":"u1","full_name":"Ana","account_status":"active"}}"""),
        )
        token = null
        val user = RemoteAccountRepository(api, store).signInWithGoogle("google-id-token").getOrThrow()
        assertEquals("Ana", user.fullName)
        assertEquals("new-token", store.currentToken)
        assertTrue(server.takeRequest().body!!.utf8().contains("\"id_token\":\"google-id-token\""))
    }

    @Test fun `sign-in with Microsoft has its own endpoint, and an email of another provider is refused`() = runTest {
        val store = sessionStore()
        server.enqueue(
            json(200, """{"access_token":"new-token","token_type":"Bearer","expires_at":"2026-12-04T14:05:00Z",
                "user":{"id":"u1","full_name":"Ana","account_status":"active"}}"""),
        )
        token = null
        RemoteAccountRepository(api, store).signInWithMicrosoft("microsoft-id-token").getOrThrow()
        assertEquals("new-token", store.currentToken)
        val request = server.takeRequest()
        assertEquals("/v1/auth/microsoft", request.url.encodedPath)
        assertTrue(request.body!!.utf8().contains("\"id_token\":\"microsoft-id-token\""))

        server.enqueue(json(409, """{"code":"email_in_use","message":"x"}"""))
        val refused = RemoteAccountRepository(api, sessionStore()).signInWithMicrosoft("t").exceptionOrNull()
        assertEquals("email_in_use", (refused as AppError.Rejected).code)
    }

    @Test fun `no patient profile yet is null, not an error`() = runTest {
        server.enqueue(json(404, """{"code":"patient_profile_not_found","message":"x"}"""))
        assertNull(RemoteAccountRepository(api, sessionStore()).patient().getOrThrow())
    }

    @Test fun `onboarding sends both consents`() = runTest {
        server.enqueue(
            json(201, """{"id":"p1","birth_date":"1968-03-02","diabetes_type":"type_1",
                "target_min_mg_dl":70,"target_max_mg_dl":180,"critical_low_mg_dl":55,"critical_high_mg_dl":250}"""),
        )
        RemoteAccountRepository(api, sessionStore()).completeOnboarding(
            com.voltikhealth.app.domain.NewPatient(java.time.LocalDate.of(1968, 3, 2), com.voltikhealth.app.domain.DiabetesType.Type1, null, " ", 80, 170),
        ).getOrThrow()
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body.contains("\"target_min_mg_dl\":80"))
        assertTrue(body.contains("\"target_max_mg_dl\":170"))
        assertTrue(body.contains("\"terms_of_service\""))
        assertTrue(body.contains("\"health_data_processing\""))
        assertTrue(!body.contains("occupation"))
    }

    @Test fun `latest reading 204 means none yet`() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())
        assertNull(RemoteGlucoseRepository(api, FIXED_CLOCK).latest().getOrThrow())
    }

    @Test fun `range follows the cursor`() = runTest {
        server.enqueue(json(200, """{"items":[{"id":1,"measured_at":"2026-11-27T13:00:00Z","value_mg_dl":100,"source":"cgm_sensor"}],"next_cursor":"c2"}"""))
        server.enqueue(json(200, """{"items":[{"id":2,"measured_at":"2026-11-27T13:05:00Z","value_mg_dl":110,"source":"cgm_sensor"}]}"""))
        val list = RemoteGlucoseRepository(api, FIXED_CLOCK).range(NOW.minus(Duration.ofHours(2)), NOW).getOrThrow()
        assertEquals(listOf(100, 110), list.map { it.valueMgDl })
        server.takeRequest()
        assertEquals("c2", server.takeRequest().url.queryParameter("cursor"))
    }

    @Test fun `a rejected manual reading is an error`() = runTest {
        server.enqueue(json(200, """{"inserted":0,"duplicates":0,"rejected":[{"index":0,"code":"value_out_of_range"}]}"""))
        val result = RemoteGlucoseRepository(api, FIXED_CLOCK).addManual(600, NOW, "k1")
        assertTrue(result.exceptionOrNull() is AppError.Rejected)
    }

    @Test fun `server errors and offline map to calm errors`() = runTest {
        server.enqueue(json(503, """{"code":"service_unavailable","message":"x"}"""))
        assertEquals(AppError.Server, RemoteGlucoseRepository(api, FIXED_CLOCK).latest().exceptionOrNull())
        server.close()
        assertEquals(AppError.Offline, RemoteGlucoseRepository(api, FIXED_CLOCK).latest().exceptionOrNull())
    }

    @Test fun `target range is a PATCH of the patient`() = runTest {
        server.enqueue(json(200, """{"id":"p1","birth_date":"1968-03-02","diabetes_type":"type_1","target_min_mg_dl":80,"target_max_mg_dl":170,"critical_low_mg_dl":55,"critical_high_mg_dl":250}"""))
        val p = RemoteAccountRepository(api, sessionStore()).updateThresholds(Thresholds(80, 170)).getOrThrow()
        val req = server.takeRequest()
        assertEquals("PATCH", req.method)
        assertEquals("/v1/me/patient", req.url.encodedPath)
        assertTrue(req.body!!.utf8().contains("\"target_min_mg_dl\":80"))
        assertEquals(170, p.thresholds.targetMax)
    }

    @Test fun `diary day joins meals, insulin and activity of that day`() = runTest {
        server.enqueue(json(200, """{"items":[{"id":"m1","meal_type":"lunch","meal_date":"2026-11-27","status":"eaten","total_carbs_g":65,
            "items":[{"id":"i1","food_name":"Arroz de pato","serving_description":"prato","serving_quantity":1,"carbs_g":65}]},
            {"id":"m2","meal_type":"dinner","meal_date":"2026-11-27","status":"cancelled","items":[]}]}"""))
        server.enqueue(json(200, """{"items":[{"id":"l1","insulin_type":"rapid_bolus","dose_units":8,"administered_at":"2026-11-27T12:50:00Z"}]}"""))
        server.enqueue(json(200, """{"items":[{"id":"a1","activity_name":"Obra","started_at":"2026-11-27T08:00:00Z","duration_minutes":270,"intensity":"vigorous"}]}"""))
        val d = RemoteDiaryRepository(api, FIXED_CLOCK).day(LocalDate.of(2026, 11, 27)).getOrThrow()
        val first = server.takeRequest()
        assertEquals("/v1/me/meals", first.url.encodedPath)
        assertEquals("2026-11-27", first.url.queryParameter("date"))
        assertEquals(65.0, d.carbs, 0.0)
        assertTrue(d.meals[MealSlot.Dinner].isNullOrEmpty())
        assertEquals(8.0, d.insulinUnits, 0.0)
        assertEquals(270, d.activeMinutes)
    }

    @Test fun `food search needs two letters and a new meal is one serving`() = runTest {
        val repo = RemoteDiaryRepository(api, FIXED_CLOCK)
        assertTrue(repo.foods("a").getOrThrow().isEmpty())
        assertEquals(0, server.requestCount)
        server.enqueue(json(201, """{"id":"m9","meal_type":"afternoon_snack","meal_date":"2026-11-27","status":"planned","items":[]}"""))
        repo.addFood(LocalDate.of(2026, 11, 27), MealSlot.Snack, Food("f", "Maçã", "unidade", 15.0, "s1"), 1.5, eaten = false, idempotencyKey = "k").getOrThrow()
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body, body.contains("\"meal_type\":\"afternoon_snack\""))
        assertTrue(body, body.contains("\"status\":\"planned\""))
        assertTrue(body, body.contains("\"serving_id\":\"s1\""))
        assertFalse(body, body.contains("eaten_at"))
    }

    @Test fun `stats without readings are null`() = runTest {
        server.enqueue(json(200, """{"readings_count":0,"coverage_percent":0}"""))
        assertNull(RemoteGlucoseRepository(api, FIXED_CLOCK).stats(Period.Day, LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 27)).getOrThrow())
    }

    @Test fun `latest prediction maps the forecast, its time and an unknown risk, and handles 204`() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())
        assertNull(RemoteGlucoseRepository(api, FIXED_CLOCK).prediction().getOrThrow())

        server.enqueue(json(200, """{"id":9,"horizon_minutes":30,"predicted_mg_dl":82,"ci_low_mg_dl":58,"ci_high_mg_dl":96,"predicted_risk":"imminent_hypoglycemia","model_version":"voltik-hgb-v1.1.0","based_on_measured_at":"2026-11-27T13:03:00Z","created_at":"2026-11-27T13:03:04Z"}"""))
        val p = RemoteGlucoseRepository(api, FIXED_CLOCK).prediction().getOrThrow()!!
        assertEquals(82, p.valueMgDl)
        assertEquals(30, p.minutesAhead)
        assertEquals(58, p.ciLowMgDl)
        assertEquals(96, p.ciHighMgDl)
        assertEquals("imminent_hypoglycemia", p.predictedRisk)
        assertEquals(Instant.parse("2026-11-27T13:33:00Z"), p.targetAt)

        server.enqueue(json(200, """{"id":10,"horizon_minutes":30,"predicted_mg_dl":120,"ci_low_mg_dl":105,"ci_high_mg_dl":131,"predicted_risk":null,"model_version":"v","based_on_measured_at":"2026-11-27T13:03:00Z","created_at":"2026-11-27T13:03:04Z"}"""))
        assertEquals("unknown", RemoteGlucoseRepository(api, FIXED_CLOCK).prediction().getOrThrow()!!.predictedRisk)
    }

    @Test fun `what the API does not have yet says so`() = runTest {
        assertEquals(AppError.NotFound, RemoteProfessionalRepository(api, FIXED_CLOCK).threads().exceptionOrNull())
    }

    @Test fun `Iris asks for the consent first and takes it back`() = runTest {
        val iris = RemoteIrisRepository(api)
        val terms = """{"consent_type":"terms_of_service","document_version":"1.0","created_at":"2026-11-01T10:00:00Z","revoked_at":null}"""
        fun ai(revoked: String) = """{"consent_type":"external_ai_processing","document_version":"1.0","created_at":"2026-11-01T10:00:00Z","revoked_at":$revoked}"""
        server.enqueue(json(200, """{"items":[$terms]}"""))
        assertTrue(iris.greeting().exceptionOrNull()!!.needsConsent)
        server.enqueue(json(200, """{"items":[${ai("\"2026-11-02T10:00:00Z\"")},$terms]}"""))
        assertTrue(iris.greeting().exceptionOrNull()!!.needsConsent)
        server.enqueue(json(200, """{"items":[${ai("null")},$terms]}"""))
        assertTrue(iris.greeting().getOrThrow().startsWith("Olá"))
        repeat(3) { server.takeRequest() }

        server.enqueue(json(201, ai("null")))
        iris.setConsent(true).getOrThrow()
        with(server.takeRequest()) {
            assertEquals("POST /v1/me/consents", "$method ${url.encodedPath}")
            assertEquals("""{"consent_type":"external_ai_processing","document_version":"1.0"}""", body!!.utf8())
        }
        server.enqueue(json(204))
        iris.setConsent(false).getOrThrow()
        with(server.takeRequest()) { assertEquals("DELETE /v1/me/consents/external_ai_processing", "$method ${url.encodedPath}") }
    }

    @Test fun `Iris answers, is rated and gives the tip of the day`() = runTest {
        val iris = RemoteIrisRepository(api)
        server.enqueue(json(201, """{"id":"m1","question":"Como correu a semana?","answer":"Correu bem.","rating":null,"created_at":"2026-11-27T13:03:00Z"}"""))
        assertEquals(IrisAnswer("m1", "Correu bem."), iris.ask("Como correu a semana?").getOrThrow())
        assertEquals("""{"question":"Como correu a semana?","language":"pt"}""", server.takeRequest().body!!.utf8())
        server.enqueue(json(204))
        iris.rate("m1", IrisRating.NotHelpful).getOrThrow()
        with(server.takeRequest()) {
            assertEquals("PUT /v1/me/iris/messages/m1/rating", "$method ${url.encodedPath}")
            assertEquals("""{"rating":"not_helpful"}""", body!!.utf8())
        }
        server.enqueue(json(200, """{"date":"2026-11-27","text":"Uma dica."}"""))
        assertEquals("Uma dica.", iris.insight().getOrThrow())
        server.enqueue(json(204))
        assertNull(iris.insight().getOrThrow())
        // Without the consent there is no tip, and that is not an error on the home screen.
        server.enqueue(json(403, """{"code":"consent_required","message":"m","details":[]}"""))
        assertNull(iris.insight().getOrThrow())
        server.enqueue(json(503, """{"code":"service_unavailable","message":"m","details":[]}"""))
        assertEquals(AppError.Server, iris.insight().exceptionOrNull())
    }

    @Test fun `a Dexcom account is connected with what the browser brought back`() = runTest {
        val devices = deviceRepository(this)
        fun device(account: String?) = """{"id":"d1","device_type":"cgm_sensor","brand_model":"Dexcom","connection_status":"active","connected_account":${account?.let { "\"$it\"" }}}"""
        server.enqueue(json(200, """{"authorization_url":"https://sandbox-api.dexcom.com/login"}"""))
        assertEquals("https://sandbox-api.dexcom.com/login", devices.startDexcom(replace = true).getOrThrow())
        assertEquals("GET /v1/me/integrations/dexcom/connect?replace=true", server.takeRequest().let { "${it.method} ${it.url.encodedPath}?${it.url.encodedQuery}" })
        val answer = DexcomAnswer("the-code", "the-state")
        server.enqueue(json(200, device("dexcom")))
        assertTrue(devices.finishDexcom(answer).getOrThrow().fromDexcom)
        with(server.takeRequest()) {
            assertEquals("POST /v1/me/integrations/dexcom", "$method ${url.encodedPath}")
            assertEquals("""{"code":"the-code","state":"the-state"}""", body!!.utf8())
        }
        // The answer was lost on the way: the account is there all the same.
        server.enqueue(json(502, "")); server.enqueue(json(200, """{"items":[${device("dexcom")}]}"""))
        assertEquals("d1", devices.finishDexcom(answer).getOrThrow().id)
        // Lost before it was connected, with another sensor in use.
        server.enqueue(json(502, "")); server.enqueue(json(200, """{"items":[${device(null)}]}"""))
        assertEquals(AppError.Server, devices.finishDexcom(answer).exceptionOrNull())
        server.enqueue(json(409, """{"code":"active_sensor_exists","message":"m","details":[]}"""))
        assertEquals("active_sensor_exists", (devices.finishDexcom(answer).exceptionOrNull() as AppError.Rejected).code)
    }

    @Test fun `a report without the summary of Iris can ask for it`() = runTest {
        fun report(summary: String) = """{"id":"r1","period_type":"week","start_date":"2026-11-16","end_date":"2026-11-22","time_in_range_percent":72.0,
            "time_below_range_percent":4.0,"time_above_range_percent":24.0,"mean_glucose_mg_dl":150,"iris_summary":$summary}"""
        val reports = RemoteReportRepository(api, RemoteCareRepository(api, FIXED_CLOCK))
        server.enqueue(json(200, report("null"))); server.enqueue(json(200, report("\"Correu bem.\"")))
        assertTrue(reports.report("r1").getOrThrow().irisMissing)
        val explained = reports.explain("r1").getOrThrow()
        assertEquals(listOf("Correu bem."), explained.simple)
        assertFalse(explained.irisMissing)
        server.takeRequest()
        with(server.takeRequest()) { assertEquals("POST /v1/me/reports/r1/iris-summary", "$method ${url.encodedPath}") }
    }

    @Test fun `a planned meal of another day keeps the hour it was planned for`() = runTest {
        val meal = """{"id":"m1","meal_type":"dinner","meal_date":"2026-11-26","status":"eaten","items":[]}"""
        server.enqueue(json(200, meal)); server.enqueue(json(200, meal))
        val diary = RemoteDiaryRepository(api, FIXED_CLOCK)
        val dinner = Instant.parse("2026-11-26T20:00:00Z")
        diary.markEaten(LocalDate.of(2026, 11, 26), "m1", dinner).getOrThrow()
        diary.markEaten(LocalDate.of(2026, 11, 27), "m1").getOrThrow()
        assertTrue(server.takeRequest().body!!.utf8().contains("$dinner"))
        assertTrue(server.takeRequest().body!!.utf8().contains("${FIXED_CLOCK.instant()}"))
    }

    private val store by lazy { DeviceSyncStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("d.preferences_pb").also { it.delete() } }) {} }
    private val sync by lazy {
        val noHealthConnect = AndroidHealthConnectSource(android.content.ContextWrapper(null)) // never asked here
        HealthSync(noHealthConnect, HealthUploads(api), store, FIXED_CLOCK, { true }, { true }, { Result.success(null) }, { "" }, {})
    }

    private fun deviceRepository(scope: CoroutineScope, onShares: (DeviceSyncState) -> Unit = {}): RemoteDeviceRepository {
        val plain = object : TokenCipher {
            override fun encrypt(plain: String) = plain
            override fun decrypt(stored: String) = stored
        }
        val meterStore = MeterStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("e.preferences_pb").also { it.delete() } }, plain) {}
        val meters = MeterSync(AndroidMeterSource(android.content.ContextWrapper(null)), HealthUploads(api), meterStore, FIXED_CLOCK, { true }, {}, {})
        return RemoteDeviceRepository(api, sync, meters, scope, onShares)
    }

    @Test fun `heart rate, removing a watch and the schedule`() = runTest {
        val scheduled = mutableListOf<Set<HealthShare>>()
        val devices = deviceRepository(this) { scheduled += it.shares }

        server.enqueue(json(204))
        assertNull(devices.latestHeartRate().getOrThrow())
        server.enqueue(json(200, """{"measured_at":"2026-10-16T09:30:00Z","bpm":71,"device_id":"d1"}"""))
        assertEquals(HeartRate(71, Instant.parse("2026-10-16T09:30:00Z")), devices.latestHeartRate().getOrThrow())

        sync.attach("ana")
        val watch = Device("d1", DeviceKind.Smartwatch, "Watch", DeviceStatus.Active, null, null, null, serial = "hc:watch")
        devices.setShared(setOf(ShareKind.HeartRate, ShareKind.Sleep), true).getOrThrow()
        assertEquals(setOf(HealthShare.HeartRate), scheduled.last())
        store.update { it.copy(devices = mapOf("hc:watch" to "d1")) }

        server.enqueue(json(500))
        assertEquals(AppError.Server, devices.remove(watch).exceptionOrNull())
        assertEquals(1, store.read().devices.size) // still connected: nothing changed
        server.enqueue(json(404, """{"code":"not_found","message":"x"}""")) // removed meanwhile on another phone
        devices.remove(watch).getOrThrow()
        assertEquals(setOf("hc:watch"), store.read().removed)
        assertEquals(emptySet<HealthShare>(), scheduled.last())
    }
}

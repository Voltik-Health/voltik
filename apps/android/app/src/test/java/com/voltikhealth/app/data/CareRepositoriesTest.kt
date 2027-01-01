package com.voltikhealth.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.repo.RemoteAccountRepository
import com.voltikhealth.app.data.repo.RemoteCareRepository
import com.voltikhealth.app.data.repo.RemoteCaregiverRepository
import com.voltikhealth.app.data.repo.RemoteCircleRepository
import com.voltikhealth.app.data.repo.RemoteProfessionalRepository
import com.voltikhealth.app.data.repo.RemoteReportRepository
import com.voltikhealth.app.data.repo.wholeDays
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.data.session.TokenCipher
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.DayRecord
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.PlanSource
import com.voltikhealth.app.domain.Trend
import java.time.Clock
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

/** The people around the patient, against a fake API server. The answers are the examples of api/openapi.yaml. */
class CareRepositoriesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private lateinit var api: VoltikApi
    private lateinit var account: RemoteAccountRepository

    /** The moment of the contract's examples. */
    private val clock: Clock = Clock.fixed(Instant.parse("2026-10-16T12:00:00Z"), FIXED_CLOCK.zone)
    private val circle by lazy { RemoteCircleRepository(api, account, clock) }
    private val caregiver by lazy { RemoteCaregiverRepository(api, clock) }
    private val professional by lazy { RemoteProfessionalRepository(api, clock) }

    @Before fun setUp() {
        server.start()
        api = ApiClient.create(server.url("/").toString(), { "session-token" }, {}, "test")
        val cipher = object : TokenCipher { override fun encrypt(plain: String) = plain; override fun decrypt(stored: String) = stored }
        account = RemoteAccountRepository(api, SessionStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) { tmp.newFile("s.preferences_pb").also { it.delete() } }, cipher))
    }

    @After fun tearDown() { AppLanguage.english = false; server.close() }

    private fun answer(code: Int, body: String = "") =
        server.enqueue(MockResponse.Builder().code(code).apply { if (body.isNotEmpty()) addHeader("Content-Type", "application/json").body(body) }.build())
    private fun refuse(status: Int, code: String) = answer(status, """{"code":"$code","message":"x"}""")
    /** The method, the path and the body of the next request. */
    private fun asked(): String = server.takeRequest().let { r -> listOfNotNull(r.method, r.url.encodedPath, r.body?.utf8()?.ifEmpty { null }).joinToString(" ") }

    // ---------- invitations ----------

    private val invite = """{"id":"i1","invite_type":"caregiver","code":"K7MQ2XRP","permission_level":"alerts_and_values","relationship":"Filha","expires_at":"2026-10-19T09:30:00Z","created_at":"2026-10-16T09:30:00Z"}"""

    @Test fun `an invitation has a level only for a caregiver`() = runTest {
        answer(201, invite)
        val made = circle.invite(InviteKind.Caregiver, CarePermission.AlertsAndValues, " Filha ").getOrThrow()
        assertEquals("""POST /v1/me/care-invites {"invite_type":"caregiver","permission_level":"alerts_and_values","relationship":"Filha"}""", asked())
        assertEquals("K7MQ2XRP", made.code)
        assertEquals(CarePermission.AlertsAndValues, made.permission)

        answer(201, """{"id":"i2","invite_type":"health_professional","code":"K7MQ2XRQ","permission_level":null,"relationship":null,"expires_at":"2026-10-19T09:30:00Z","created_at":"2026-10-16T09:30:00Z"}""")
        val doctor = circle.invite(InviteKind.Professional, CarePermission.Full, "Filha").getOrThrow()
        assertEquals("the API refuses them for a clinician", """POST /v1/me/care-invites {"invite_type":"health_professional"}""", asked())
        assertEquals(InviteKind.Professional, doctor.kind)
        assertNull(doctor.permission)
    }

    @Test fun `cancelling an invitation that is gone is done, and one that was used is not`() = runTest {
        refuse(404, "not_found")
        assertTrue(circle.cancelInvite("i1").isSuccess)
        assertEquals("DELETE /v1/me/care-invites/i1", asked())
        refuse(409, "invalid_state")
        assertEquals(AppError.Rejected(409, "invalid_state"), circle.cancelInvite("i1").exceptionOrNull())
    }

    @Test fun `a code opens a patient, and a wrong one is never taken for something still to come`() = runTest {
        answer(200, """{"invite_type":"caregiver","patient_id":"p1","patient_full_name":"Manuel Sousa","link_id":"l1","permission_level":"alerts_and_values","assignment_id":null}""")
        val who = account.acceptInvite("k7mq 2xrp").getOrThrow()
        assertEquals("""POST /v1/care-invites/accept {"code":"k7mq 2xrp"}""", asked())
        assertEquals("Manuel Sousa", who.name)
        assertEquals("p1", who.patientId)
        assertEquals(InviteKind.Caregiver, who.kind)

        refuse(404, "invite_not_found")
        assertEquals(AppError.Rejected(404, "invite_not_found"), account.acceptInvite("AAAA AAAA").exceptionOrNull())
        refuse(422, "self_link")
        assertEquals("self_link", (account.acceptInvite("K7MQ2XRP").exceptionOrNull() as AppError.Rejected).code)
        refuse(429, "rate_limited")
        assertEquals(429, (account.acceptInvite("K7MQ2XRP").exceptionOrNull() as AppError.Rejected).status)
    }

    @Test fun `who has no patient profile accepts the terms by themselves`() = runTest {
        answer(201, """{"consent_type":"terms_of_service","document_version":"1.0","accepted_at":"2026-10-16T12:00:00Z","withdrawn_at":null}""")
        assertTrue(account.acceptTerms().isSuccess)
        assertEquals("""POST /v1/me/consents {"consent_type":"terms_of_service","document_version":"1.0"}""", asked())
    }

    // ---------- care team ----------

    @Test fun `the team is only who has access now`() = runTest {
        answer(200, """{"caregivers":[
            {"id":"l1","user_id":"u2","full_name":"Ana Sousa","relationship":"Filha","permission_level":"alerts_and_values","status":"active","linked_at":"2026-10-16T10:02:00Z","revoked_at":null,"revocation_reason":null},
            {"id":"l2","user_id":"u3","full_name":"Rui Sousa","relationship":null,"permission_level":"full_access","status":"revoked","linked_at":"2026-10-01T10:02:00Z","revoked_at":"2026-10-10T10:02:00Z","revocation_reason":"x"},
            {"id":"l3","user_id":"u4","full_name":"Eva Sousa","relationship":null,"permission_level":"a_new_level","status":"active","linked_at":"2026-10-16T10:02:00Z","revoked_at":null,"revocation_reason":null}],
          "clinicians":[{"id":"f1","professional_id":"h1","full_name":"Dra. Rita Almeida","specialty":"endocrinology","specialty_label":"Endocrinologia e Nutrição","institution":"Voltik clinical team","status":"active","start_date":"2026-10-16","end_date":null},
            {"id":"f2","professional_id":"h2","full_name":"Dr. Gil Reis","specialty":"endocrinology","specialty_label":"Endocrinologia e Nutrição","institution":null,"status":"completed","start_date":"2026-01-16","end_date":"2026-02-01"}]}""")
        val team = circle.team().getOrThrow()
        assertEquals(listOf("Ana Sousa", "Eva Sousa"), team.caregivers.map { it.name })
        assertEquals("a level this version does not know shows the least", CarePermission.AlertsOnly, team.caregivers[1].permission)
        assertEquals("", team.caregivers[1].relation)
        assertEquals(listOf("Dra. Rita Almeida"), team.clinicians.map { it.name })
        assertEquals(3, team.size)
    }

    @Test fun `taking away an access that has ended is done`() = runTest {
        answer(204)
        assertTrue(circle.revokeCaregiver("l1", "  ").isSuccess)
        assertEquals("a blank reason is no reason", "POST /v1/me/caregivers/l1/revoke {}", asked())
        refuse(409, "invalid_state")
        assertTrue("the doctor ended it first", circle.endFollowUp("f1").isSuccess)
        assertEquals("""POST /v1/assignments/f1/end {"transfer":false}""", asked())
        answer(500, "{}")
        assertEquals(AppError.Server, circle.endFollowUp("f1").exceptionOrNull())
        answer(200, """{"id":"l1","user_id":"u2","full_name":"Ana Sousa","relationship":"Filha","permission_level":"alerts_only","status":"active","linked_at":null,"revoked_at":null,"revocation_reason":null}""")
        server.takeRequest()
        assertTrue(circle.setPermission("l1", CarePermission.AlertsOnly).isSuccess)
        assertEquals("""PATCH /v1/me/caregivers/l1 {"permission_level":"alerts_only"}""", asked())
    }

    // ---------- emergency contacts ----------

    private val joana = """{"id":"c1","full_name":"Joana Sousa","relationship":"Mulher","phone":"+351913456789","call_priority":1,"notify_by_sms":true,"created_at":"2026-10-16T09:40:00Z","updated_at":"2026-10-16T09:40:00Z"}"""

    @Test fun `changing a contact sends only what changed`() = runTest {
        val before = EmergencyContact("Joana Sousa", "Mulher", "+351913456789", "c1")
        assertEquals("nothing changed, nothing is asked", before, circle.updateContact(before, before).getOrThrow())
        answer(200, joana)
        circle.updateContact(before, before.copy(name = "Joana S.", relation = "")).getOrThrow()
        assertEquals("""PATCH /v1/me/emergency-contacts/c1 {"full_name":"Joana S.","relationship":null}""", asked())
        assertEquals("the first change asked for nothing", 1, server.requestCount)
        answer(200, joana)
        circle.updateContact(before, before.copy(sms = false)).getOrThrow()
        assertEquals("""PATCH /v1/me/emergency-contacts/c1 {"notify_by_sms":false}""", asked())
    }

    @Test fun `contacts are added, ordered and removed`() = runTest {
        answer(201, joana)
        val c = circle.addContact(EmergencyContact("Joana Sousa", "", "+351913456789")).getOrThrow()
        assertEquals("""POST /v1/me/emergency-contacts {"full_name":"Joana Sousa","phone":"+351913456789","notify_by_sms":true}""", asked())
        assertEquals(EmergencyContact("Joana Sousa", "Mulher", "+351913456789", "c1", true), c)
        answer(200, """{"items":[$joana]}""")
        assertEquals(listOf("c1"), circle.orderContacts(listOf("c1")).getOrThrow().map { it.id })
        assertEquals("""PUT /v1/me/emergency-contacts/order {"contact_ids":["c1"]}""", asked())
        refuse(404, "not_found")
        assertTrue("already gone", circle.removeContact("c1").isSuccess)
        refuse(409, "contact_exists")
        assertEquals("contact_exists", (circle.addContact(c).exceptionOrNull() as AppError.Rejected).code)
    }

    // ---------- plan ----------

    @Test fun `the plan says where it comes from and until when`() = runTest {
        val company = """"company":{"company_name":"Transportes Atlântico, S.A.","contract_end_date":"2027-09-30","activated_at":"2026-10-16T09:50:00Z","active":%s}"""
        answer(200, """{"source":"company","plan_label":"Plano Empresarial",${company.format("true")},"subscription":null}""")
        val active = circle.redeemCompanyCode(" MVALE-7Q4K ").getOrThrow()
        assertEquals("""POST /v1/me/license {"code":"MVALE-7Q4K"}""", asked())
        assertEquals("Transportes Atlântico, S.A.", active.sponsor)
        assertEquals(PlanSource.Company, active.source)
        assertEquals(LocalDate.of(2027, 9, 30), active.endsOn)

        answer(200, """{"source":"free","plan_label":"Plano Gratuito",${company.format("false")},"subscription":null}""")
        val ended = circle.subscription().getOrThrow()
        assertEquals(PlanSource.Free, ended.source)
        assertEquals("still theirs, so there is no field for another code", "Transportes Atlântico, S.A.", ended.sponsor)

        // Who also pays for a plan of their own: the licence of the company still says whether it counts.
        val family = """"subscription":{"plan_code":"premium_family","status":"active","end_at":null}"""
        answer(200, """{"source":"subscription","plan_label":"Plano Premium Familiar",${company.format("true")},$family}""")
        assertTrue(circle.subscription().getOrThrow().sponsorActive)
        answer(200, """{"source":"subscription","plan_label":"Plano Premium Familiar",${company.format("false")},$family}""")
        assertFalse(circle.subscription().getOrThrow().sponsorActive)

        answer(200, """{"source":"subscription","plan_label":"Plano Plus","company":null,"subscription":{"status":"active","end_at":"2026-12-31T23:30:00Z"}}""")
        val own = circle.subscription().getOrThrow()
        assertNull(own.sponsor)
        assertEquals(LocalDate.of(2026, 12, 31), own.endsOn)

        refuse(404, "code_not_found")
        assertEquals(AppError.Rejected(404, "code_not_found"), circle.redeemCompanyCode("X").exceptionOrNull())
    }

    @Test fun `plans and specialties are in the app's language, and an unknown one keeps its name`() = runTest {
        suspend fun plan(source: String, label: String, subscription: String = "null"): String {
            answer(200, """{"source":"$source","plan_label":"$label","company":null,"subscription":$subscription}""")
            return circle.subscription().getOrThrow().planName
        }
        assertEquals("Plano Gratuito", plan("free", "Plano Gratuito"))
        AppLanguage.english = true
        assertEquals("Free plan", plan("free", "Plano Gratuito"))
        assertEquals("Premium family plan", plan("subscription", "Plano Premium Familiar", """{"plan_code":"premium_family","status":"active","end_at":null}"""))
        assertEquals("Plano Plus", plan("subscription", "Plano Plus", """{"plan_code":"plus","status":"active","end_at":null}"""))
        answer(200, """{"caregivers":[],"clinicians":[{"id":"f1","full_name":"Dra. Rita Almeida","specialty":"endocrinology","specialty_label":"Endocrinologia e Nutrição","status":"active","start_date":"2026-10-16"}]}""")
        assertEquals("Endocrinology and nutrition", circle.team().getOrThrow().clinicians.single().specialty)
    }

    // ---------- caregiver ----------

    private fun followed(id: String, name: String, value: String = """{"value_mg_dl":64,"trend":"falling","measured_at":"2026-10-16T11:55:00Z","range_status":"low"}""") =
        """{"link_id":"l-$id","patient_id":"$id","full_name":"$name","permission_level":"alerts_and_values","linked_at":"2026-10-16T10:02:00Z","connected_account":"dexcom","latest_glucose":$value,
            "recent_series":[{"bucket_start":"2026-10-16T11:45:00Z","mean_mg_dl":67,"min_mg_dl":64,"max_mg_dl":70,"readings_count":3}],"pending_alerts":2,"pending_critical_alerts":1}"""

    @Test fun `followed people go by their first name, unless two share it`() = runTest {
        answer(200, """{"items":[${followed("p1", "Manuel Sousa")},${followed("p2", "Maria Fernandes")},${followed("p3", "Manuel Reis", "null")}]}""")
        val people = caregiver.followed().getOrThrow()
        assertEquals(listOf("Manuel Sousa", "Maria", "Manuel Reis"), people.map { it.shortName })
        val p = people.first()
        assertEquals("l-p1", p.linkId)
        assertEquals(GlucoseStatus.Low, p.latest!!.statusAt(clock.instant()))
        assertEquals(Trend.Falling, p.latest.trend)
        assertEquals("in the middle of its 15 minutes", Instant.parse("2026-10-16T11:52:30Z"), p.series.single().at)
        assertEquals(2 to 1, p.pending to p.pendingCritical)
        assertTrue(p.fromDexcom)
        assertNull("the API gives no number to call", p.phone)
        assertNull(people[2].latest)
    }

    private fun alert(id: String, at: String, status: String = "pending") =
        """{"id":"$id","alert_type":"critical_low","severity":"critical","title":"Glicemia muito baixa","message":"Às 17:42 a glicemia estava em 52 mg/dL.","iris_suggested_action":null,"triggered_at":"$at","ack_status":"$status"}"""
    private fun ofManuel(alert: String) = """{"patient_id":"p1","patient_full_name":"Manuel Sousa","alert":$alert}"""
    private fun page(vararg items: String, next: String? = null) = """{"items":[${items.joinToString()}],"next_cursor":${next?.let { "\"$it\"" }}}"""

    /** Two requests go at the same time: each answer goes by what was asked, and [asked] keeps the questions. */
    private fun alertsOnServer(path: String, answers: (ackStatus: String?, cursor: String?) -> String): List<okhttp3.HttpUrl> {
        val asked = java.util.concurrent.CopyOnWriteArrayList<okhttp3.HttpUrl>()
        server.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse {
                asked += request.url
                assertEquals(path, request.url.encodedPath)
                return MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(answers(request.url.queryParameter("ack_status"), request.url.queryParameter("cursor"))).build()
            }
        }
        return asked
    }

    @Test fun `alerts of the family come with whose they are, every one still to see among them`() = runTest {
        val low = ofManuel(alert("a1", "2026-10-15T16:42:00Z")); val old = ofManuel(alert("a0", "2026-08-01T16:42:00Z")); val seen = ofManuel(alert("a2", "2026-10-14T16:42:00Z", "acknowledged"))
        val asked = alertsOnServer("/v1/caregiving/alerts") { ackStatus, cursor ->
            if (ackStatus == null) (if (cursor == null) page(low, next = "c2") else page(seen)) else page(low, old)
        }
        val alerts = caregiver.alerts().getOrThrow()
        assertEquals("newest first, each one once, also the one of two months ago", listOf("a1", "a2", "a0"), alerts.map { it.alert.id })
        assertEquals("p1" to "Manuel Sousa", alerts.first().personId to alerts.first().personName)
        assertEquals(listOf(true, false, true), alerts.map { it.alert.pending })
        val (recent, pending) = asked.partition { it.queryParameter("ack_status") == null }
        assertEquals("30 days, to the last page", listOf(null, "c2"), recent.map { it.queryParameter("cursor") })
        assertEquals(setOf("2026-09-16T12:00:00Z"), recent.map { it.queryParameter("from") }.toSet())
        assertNull("the API counts the ones to see however old they are", pending.single().queryParameter("from"))
        assertEquals("pending", pending.single().queryParameter("ack_status"))
        assertTrue(asked.all { it.queryParameter("limit") == "200" })
    }

    @Test fun `what is still to see about one person has no limit of days nor of pages`() = runTest {
        val asked = alertsOnServer("/v1/patients/p1/alerts") { _, cursor -> if (cursor == null) page(alert("a1", "2026-10-15T16:42:00Z"), next = "c2") else page(alert("a0", "2026-08-01T16:42:00Z")) }
        assertEquals(listOf("a1", "a0"), caregiver.pendingOf("p1").getOrThrow().map { it.id })
        assertTrue(asked.all { it.queryParameter("ack_status") == "pending" && it.queryParameter("from") == null })
        assertEquals(listOf(null, "c2"), asked.map { it.queryParameter("cursor") })
    }

    @Test fun `a page that fails is never shown as the whole list`() = runTest {
        server.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse =
                if (request.url.queryParameter("ack_status") == null) MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(page()).build() else MockResponse.Builder().code(500).build()
        }
        assertEquals(AppError.Server, caregiver.alerts().exceptionOrNull())
        assertEquals(AppError.Server, caregiver.pendingOf("p1").exceptionOrNull())
        assertEquals(AppError.Server, professional.alerts("p1").exceptionOrNull())
    }

    private fun dashboard(level: String, rest: String) =
        """{"patient_id":"p1","full_name":"Manuel Sousa","permission_level":"$level","from":"2026-10-15T12:00:00Z","to":"2026-10-16T12:00:00Z","alerts":[],$rest}"""
    private val values = """"limits":{"target_min_mg_dl":80,"target_max_mg_dl":160,"critical_low_mg_dl":55,"critical_high_mg_dl":250},
        "latest_glucose":{"value_mg_dl":142,"trend":"stable","measured_at":"2026-10-16T11:55:00Z","range_status":"in_range"},
        "glucose_series":{"resolution":"15m","items":[{"bucket_start":"2026-10-16T11:45:00Z","mean_mg_dl":141,"min_mg_dl":139,"max_mg_dl":143,"readings_count":3}]},
        "latest_heart_rate":{"bpm":71,"measured_at":"2026-10-16T11:50:00Z"},
        "latest_prediction":{"id":48211,"horizon_minutes":30,"predicted_mg_dl":136,"ci_low_mg_dl":118,"ci_high_mg_dl":155,"predicted_risk":"none","model_version":"m","based_on_measured_at":"2026-10-16T11:55:00Z","created_at":"2026-10-16T11:55:02Z"}"""

    @Test fun `with the values come the person's own limits and the forecast, not the diary`() = runTest {
        answer(200, dashboard("alerts_and_values", """$values,"meals":null,"insulin_logs":null,"activities":null"""))
        val day = caregiver.day("p1").getOrThrow()
        assertEquals("GET /v1/patients/p1/dashboard", asked())
        assertEquals("Manuel Sousa", day.name)
        assertEquals(80 to 160, day.thresholds!!.targetMin to day.thresholds.targetMax)
        assertEquals(142, day.latest!!.valueMgDl)
        assertEquals(71, day.heartRate!!.bpm)
        assertEquals(136, day.prediction!!.valueMgDl)
        assertEquals(1, day.series.size)
        assertNull("null is not an empty diary", day.records)
    }

    @Test fun `with only the alerts nothing else is there`() = runTest {
        answer(200, dashboard("alerts_only", """"limits":null,"latest_glucose":null,"glucose_series":null,"latest_heart_rate":null,"latest_prediction":null,"meals":null,"insulin_logs":null,"activities":null"""))
        val day = caregiver.day("p1").getOrThrow()
        assertEquals(CarePermission.AlertsOnly, day.permission)
        assertNull(day.latest); assertNull(day.thresholds); assertNull(day.heartRate); assertNull(day.prediction); assertNull(day.records)
        assertTrue(day.series.isEmpty())
    }

    @Test fun `with everything, only what was eaten in the 24 hours is in the diary`() = runTest {
        fun meal(id: String, at: String, status: String = "eaten") = """{"id":"$id","meal_type":"lunch","meal_date":"${at.take(10)}","eaten_at":${if (status == "eaten") "\"$at\"" else "null"},"status":"$status","items":[{"id":"i$id","food_name":"Sopa $id","serving_description":"taça","serving_quantity":1,"carbs_g":14,"is_eaten":true}]}"""
        answer(200, dashboard("full_access", """$values,"meals":[${meal("1", "2026-10-15T08:00:00Z")},${meal("2", "2026-10-16T11:00:00Z")},${meal("3", "2026-10-16T11:30:00Z", "planned")}],
            "insulin_logs":[{"id":"n1","insulin_type":"rapid","dose_units":6,"administered_at":"2026-10-16T10:55:00Z"}],
            "activities":[{"id":"w1","activity_name":"Caminhar","intensity":"light","started_at":"2026-10-15T18:00:00Z","duration_minutes":30}]"""))
        val records = caregiver.day("p1").getOrThrow().records!!
        assertEquals("newest first", listOf("Meal", "Insulin", "Activity"), records.map { it::class.simpleName })
        assertEquals(listOf("Sopa 2"), (records.first() as DayRecord.Meal).items.map { it.foodName })
    }

    @Test fun `an access that ended is told apart from something still to come`() = runTest {
        refuse(404, "not_found")
        assertEquals(AppError.NoAccess, caregiver.day("p1").exceptionOrNull())
        refuse(404, "not_found")
        assertEquals(AppError.NoAccess, caregiver.pendingOf("p1").exceptionOrNull())
        refuse(404, "not_found")
        assertTrue("already not following", caregiver.leave(FollowedPerson("p1", "l1", "Ana", "Ana Sousa", CarePermission.Full)).isSuccess)
        server.takeRequest(); server.takeRequest()
        assertEquals("DELETE /v1/caregiving/l1", asked())
    }

    // ---------- health professional ----------

    @Test fun `the clinician sees the alerts the list counts, also the old ones`() = runTest {
        val asked = alertsOnServer("/v1/patients/p1/alerts") { ackStatus, _ -> if (ackStatus == null) page(alert("a1", "2026-10-15T16:42:00Z", "acknowledged")) else page(alert("a0", "2026-08-01T16:42:00Z")) }
        val alerts = professional.alerts("p1").getOrThrow()
        assertEquals(listOf("2026-10-15T16:42:00Z", "2026-08-01T16:42:00Z").map(Instant::parse), alerts.map { it.at })
        assertEquals(2, asked.size)
    }

    /** The API counts hours, and 90 days with the change to winter time have one more. */
    @Test fun `ninety days over a change of the clocks fit the limit of the server`() {
        val clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), FIXED_CLOCK.zone)
        val limit = java.time.Duration.ofDays(90)
        fun length(from: String, to: String) = wholeDays(LocalDate.parse(from), LocalDate.parse(to), clock).let { (a, b) -> java.time.Duration.between(a, b) }
        assertEquals("the hour too many", limit, length("2026-09-26", "2026-12-24"))
        assertEquals("nothing is lost over the change to summer time", limit.minusHours(1), length("2026-02-01", "2026-05-01"))
        assertEquals(limit, length("2026-05-01", "2026-07-29"))
        assertEquals("fewer days keep all their hours", java.time.Duration.ofDays(30).plusHours(1), length("2026-10-01", "2026-10-30"))
    }

    @Test fun `a patient without readings has no share, which is not zero`() = runTest {
        answer(200, """{"items":[{"assignment_id":"f1","patient_id":"p1","full_name":"Manuel Sousa","age":58,"diabetes_type":"type_2","start_date":"2026-10-16","latest_glucose":{"value_mg_dl":142,"trend":"stable","measured_at":"2026-10-16T11:55:00Z","range_status":"in_range"},"time_in_range_percent":72.4,"time_below_range_percent":3.1,"critical_alerts_7d":1,"pending_alerts":0,"next_consultation_at":null},
            {"assignment_id":"f2","patient_id":"p2","full_name":"Maria Reis","age":70,"diabetes_type":"type_1","start_date":"2026-10-16","latest_glucose":null,"time_in_range_percent":null,"time_below_range_percent":null,"critical_alerts_7d":0,"pending_alerts":0,"next_consultation_at":null}]}""")
        val (manuel, maria) = professional.patients().getOrThrow()
        assertEquals(72, manuel.timeInRangePct)
        assertEquals(1, manuel.criticalWeek)
        assertNull(maria.timeInRangePct)
        assertNull(maria.latest)
    }

    private fun record(stats: String, series: String = "") = """{"patient_id":"p1","full_name":"Manuel Sousa","age":58,"assignment_id":"f1","assignment_start_date":"2026-10-16",
        "profile":{"id":"p1","birth_date":"1968-03-14","gender":"male","diabetes_type":"type_2","current_therapy":"oral_medication","target_min_mg_dl":70,"target_max_mg_dl":180,"critical_low_mg_dl":55,"critical_high_mg_dl":250},
        "from":"2026-10-02T12:00:00Z","to":"2026-10-16T12:00:00Z","stats":$stats,"glucose_series":{"resolution":"1h","items":[$series]},"alerts":[],"meals":[],"insulin_logs":[],"activities":[],"latest_report":null,"next_consultation_at":null}"""

    @Test fun `the file of some days has the three shares, which add up to 100`() = runTest {
        answer(200, record("""{"from":"2026-10-02T12:00:00Z","to":"2026-10-16T12:00:00Z","readings_count":3950,"coverage_percent":98,"time_in_range_percent":72.4,"time_below_range_percent":3.1,"time_below_54_percent":0.6,"time_above_range_percent":24.5,"time_above_250_percent":5.2,"mean_glucose_mg_dl":152,"coefficient_of_variation_percent":32,"gmi_percent":6.9,"hypo_episodes":2,"hyper_episodes":7}"""))
        val f = professional.file("p1", LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 15)).getOrThrow()
        val url = server.takeRequest().url
        assertEquals("whole days, in the patient's own time", "2026-10-01T23:00:00Z" to "2026-10-15T23:00:00Z", url.queryParameter("from") to url.queryParameter("to"))
        assertEquals("15m", url.queryParameter("resolution"))
        assertEquals(Triple(3, 72, 25), Triple(f.stats!!.belowPct, f.stats.timeInRangePct, f.stats.abovePct))
        assertEquals(98, f.coveragePct)
        assertEquals(6.9, f.gmi!!, 0.0)
        assertEquals(32, f.cvPct)
    }

    @Test fun `days without readings have no numbers, and never more than 90 days are asked for`() = runTest {
        answer(200, record("""{"from":"2026-10-02T12:00:00Z","to":"2026-10-16T12:00:00Z","readings_count":0,"coverage_percent":0,"time_in_range_percent":null,"time_below_range_percent":null,"mean_glucose_mg_dl":null,"hypo_episodes":0,"hyper_episodes":0}"""))
        val f = professional.file("p1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 10, 15)).getOrThrow()
        assertNull(f.stats)
        assertTrue(f.typicalDay.isEmpty())
        val url = server.takeRequest().url
        val days = java.time.Duration.between(Instant.parse(url.queryParameter("from")), Instant.parse(url.queryParameter("to"))).toHours()
        assertTrue("$days hours", days in 1..(90 * 24))
        assertEquals("1h", url.queryParameter("resolution"))
    }

    @Test fun `a report made by the professional stays with the patient`() = runTest {
        val report = """{"id":"r3","period_type":"custom","start_date":"2026-10-02","end_date":"2026-10-15","generated_by_role":"professional","coverage_percent":97.1,"low_coverage":false,"time_in_range_percent":71.8,"time_below_range_percent":3.4,"time_below_54_percent":0.7,"time_above_range_percent":24.8,"time_above_250_percent":5.5,"mean_glucose_mg_dl":153,"coefficient_of_variation_percent":32.2,"gmi_percent":6.97,"hypo_episodes":3,"hyper_episodes":11,"iris_summary":null,"work_impact_analysis":null}"""
        val reports = RemoteReportRepository(api, RemoteCareRepository(api, FIXED_CLOCK))
        answer(201, report)
        val r = reports.createFor("p1", LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 15)).getOrThrow()
        assertEquals("""POST /v1/patients/p1/reports {"period_type":"custom","start_date":"2026-10-02","end_date":"2026-10-15"}""", asked())
        assertEquals("**72% do tempo** no intervalo.", r.simple.single())
        assertFalse("only the patient asks Iris for the summary", r.irisMissing)
        assertEquals("TIR 70–180 mg/dL: 72%; TBR <70: 3% (<54: 1%); TAR >180: 25% (>250: 6%).", r.technical.first())
        answer(200, """{"items":[$report],"next_cursor":null}""")
        assertEquals("r3", reports.reportOf("p1", "r3").getOrThrow().id)
        refuse(409, "no_readings")
        assertEquals(409, (reports.createFor("p1", LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 15)).exceptionOrNull() as AppError.Rejected).status)
        refuse(404, "not_found")
        assertEquals("the follow-up ended", AppError.NoAccess, reports.reportsOf("p1").exceptionOrNull())
    }
}

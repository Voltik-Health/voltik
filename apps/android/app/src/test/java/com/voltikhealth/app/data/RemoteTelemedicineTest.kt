package com.voltikhealth.app.data

import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.data.api.ApiClient
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.RemoteCareRepository
import com.voltikhealth.app.data.repo.RemoteReportRepository
import com.voltikhealth.app.data.repo.slotTaken
import com.voltikhealth.app.data.repo.tooManyVisits
import com.voltikhealth.app.domain.OWN_REPORT
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Report
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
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
import org.junit.Test

/** Messages and teleconsultations (DVT-89) against a fake API server. It is 14:05 on 27 November. */
class RemoteTelemedicineTest {
    private val server = MockWebServer()
    private lateinit var care: RemoteCareRepository
    private lateinit var reports: RemoteReportRepository

    /** The answer to each "METHOD /path", and what was asked, in order. */
    private val answers = mutableMapOf<String, Pair<Int, String>>()
    private val asked = mutableListOf<Pair<String, String>>()
    private val rita = Professional("Rita Carvalho", "Endocrinologia", "h1")

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val query = request.url.encodedQuery?.let { "?$it" }.orEmpty()
                val key = "${request.method} ${request.url.encodedPath}"
                asked += (key + query) to request.body?.utf8().orEmpty()
                val (code, body) = answers[key + query] ?: answers[key] ?: (404 to """{"code":"not_found","message":"x"}""")
                return MockResponse.Builder().code(code).apply { if (body.isNotEmpty()) addHeader("Content-Type", "application/json").body(body) }.build()
            }
        }
        server.start()
        val api = ApiClient.create(server.url("/").toString(), { "t" }, {}, "test")
        care = RemoteCareRepository(api, FIXED_CLOCK)
        reports = RemoteReportRepository(api, care)
        answers["GET /v1/me/conversations"] = 200 to """{"items":[
            ${conversation("a1", unread = 2, last = message("m9", "professional", "Falamos na consulta."))},
            ${conversation("a0", active = false, professional = "h0", name = "Tiago Moura")},
            ${conversation("a7", role = "professional")}]}"""
    }

    @After fun tearDown() = server.close()

    private fun conversation(id: String, role: String = "patient", active: Boolean = true, professional: String = "h1", name: String = "Rita Carvalho", unread: Int = 0, last: String = "null") =
        """{"id":"$id","my_role":"$role","patient_id":"p1","patient_full_name":"Manuel","professional_id":"$professional","professional_full_name":"$name",
            "professional_specialty_label":"Endocrinologia","active":$active,"unread_count":$unread,"last_message":$last}"""

    private fun message(id: String, from: String, text: String, at: String = "2026-11-27T10:00:00Z", more: String = "") =
        """{"id":"$id","sender_role":"$from","body":"$text","attachment_type":"none","attached_report":null,"sent_at":"$at","read_at":null$more}"""

    private fun visit(id: String, at: String, status: String = "scheduled", role: String = "patient", more: String = "") =
        """{"id":"$id","assignment_id":"a1","my_role":"$role","professional_id":"h1","professional_full_name":"Rita Carvalho","professional_specialty_label":"Endocrinologia",
            "scheduled_at":"$at","duration_minutes":30,"consultation_type":"video","status":"$status"$more}"""

    private fun report(id: String) = Report(id, "x", PeriodStats(70, 140, 1, 1), emptyList(), emptyList(), from = LocalDate.of(2026, 11, 14), to = LocalDate.of(2026, 11, 27))

    @Test fun `the team is who follows the patient now, and the conversations are also the old ones`() = runTest {
        assertEquals(listOf(rita), care.professionals().getOrThrow())
        val threads = care.threads().getOrThrow()
        assertEquals(listOf("a1", "a0"), threads.map { it.id }) // not the one where this person is the doctor
        assertEquals(2, threads[0].unread)
        assertEquals("Falamos na consulta.", threads[0].messages.single().text)
        assertTrue(threads[1].ended)
        assertEquals("a1", care.threadWith(rita).getOrThrow())
        assertEquals(AppError.NotFound, care.threadWith(Professional("Tiago Moura", "", "h0")).exceptionOrNull())
    }

    @Test fun `a conversation loads every page, is marked as read, and then only asks for what is new`() = runTest {
        val attached = """{"id":"m2","sender_role":"patient","body":"Segue.","attachment_type":"clinical_report_pdf","attached_report":{"id":"r1","start_date":"2026-11-14","end_date":"2026-11-27"},"sent_at":"2026-11-27T11:00:00Z","read_at":null}"""
        val gone = """{"id":"m3","sender_role":"patient","body":"Segue outro.","attachment_type":"clinical_report_pdf","attached_report":null,"sent_at":"2026-11-27T12:00:00Z","read_at":null}"""
        answers["GET /v1/conversations/a1/messages"] = 200 to """{"items":[${message("m1", "professional", "Bom dia")}],"has_more":true,"read_up_to":"2026-11-27T11:00:00Z"}"""
        answers["GET /v1/conversations/a1/messages?after=m1"] = 200 to """{"items":[$attached,$gone],"has_more":false,"read_up_to":"2026-11-27T11:00:00Z"}"""
        answers["POST /v1/conversations/a1/read"] = 204 to ""
        val t = care.thread("a1").getOrThrow()
        assertEquals("Rita Carvalho", t.with)
        assertEquals(listOf(false, true, true), t.messages.map { it.fromMe })
        assertEquals("14 a 27 nov", t.messages[1].attachment)
        assertEquals("r1", t.messages[1].reportId)
        assertTrue(t.messages[1].read)
        assertEquals("Relatório apagado", t.messages[2].attachment)
        assertNull(t.messages[2].reportId)
        assertFalse(t.messages[2].read)
        assertEquals("POST /v1/conversations/a1/read", asked.last().first)

        // Nothing new, but the other side read the last message meanwhile.
        asked.clear()
        answers["GET /v1/conversations/a1/messages?after=m3"] = 200 to """{"items":[],"has_more":false,"read_up_to":"2026-11-27T12:00:00Z"}"""
        val later = care.thread("a1", t).getOrThrow()
        assertEquals(3, later.messages.size)
        assertTrue(later.messages[2].read)
        assertEquals(listOf("GET /v1/conversations/a1/messages?after=m3"), asked.map { it.first })
    }

    @Test fun `a report of the server goes by its id, and one made on the phone is created there first`() = runTest {
        answers["POST /v1/conversations/a1/messages"] = 201 to message("m1", "patient", "Envio o relatório.")
        care.send("a1", "Olá").getOrThrow()
        assertEquals("""{"body":"Olá"}""", asked.last().second)
        care.send("a1", "Segue", report("r1")).getOrThrow()
        assertEquals("""{"body":"Segue","attached_report_id":"r1"}""", asked.last().second)

        answers["GET /v1/me/reports"] = 200 to """{"items":[]}"""
        answers["POST /v1/me/reports"] = 201 to made("r2", "2026-11-14", "2026-11-27", "2026-11-27T14:05:00Z")
        assertEquals("a1", reports.share(report("${OWN_REPORT}20771:20784"), rita).getOrThrow())
        assertEquals("""{"period_type":"custom","start_date":"2026-11-14","end_date":"2026-11-27"}""", asked[asked.size - 2].second)
        assertEquals("""{"body":"Envio o relatório.","attached_report_id":"r2"}""", asked.last().second)
    }

    private fun made(id: String, from: String, to: String, at: String) =
        """{"id":"$id","period_type":"custom","start_date":"$from","end_date":"$to","time_in_range_percent":70,"time_below_range_percent":3,"time_above_range_percent":27,"mean_glucose_mg_dl":140,"created_at":"$at"}"""

    @Test fun `sending a report again uses the one on the server, unless its last day had not ended`() = runTest {
        answers["POST /v1/conversations/a1/messages"] = 201 to message("m1", "patient", "Segue")
        answers["POST /v1/me/reports"] = 201 to made("new", "2026-11-14", "2026-11-26", "2026-11-27T14:05:00Z")
        val mine = report("${OWN_REPORT}20771:20783").copy(to = LocalDate.of(2026, 11, 26))
        suspend fun sent(vararg onServer: String): String {
            answers["GET /v1/me/reports"] = 200 to """{"items":[${onServer.joinToString()}]}"""
            asked.clear()
            care.send("a1", "Segue", mine).getOrThrow()
            return asked.last().second.substringAfter("attached_report_id\":\"").substringBefore('"')
        }
        assertEquals("r5", sent(made("r4", "2026-11-13", "2026-11-26", "2026-11-27T09:00:00Z"), made("r5", "2026-11-14", "2026-11-26", "2026-11-27T09:00:00Z")))
        assertTrue("no other is made", asked.none { it.first == "POST /v1/me/reports" })
        // Made at 18:00 of the last day: the numbers of that evening are missing.
        assertEquals("new", sent(made("r6", "2026-11-14", "2026-11-26", "2026-11-26T18:00:00Z")))
        assertEquals("new", sent())
    }

    @Test fun `next appointments, the one going on included, and the past ones`() = runTest {
        answers["GET /v1/me/teleconsultations"] = 200 to """{"items":[
            ${visit("old", "2026-11-02T10:00:00Z", "completed", more = ""","clinical_notes":"Rever em 3 meses."""")},
            ${visit("missed", "2026-11-03T10:00:00Z", "no_show")},
            ${visit("off", "2026-11-04T10:00:00Z", "cancelled")},
            ${visit("now", "2026-11-27T13:30:00Z", "in_progress")},
            ${visit("next", "2026-11-30T10:00:00Z")},
            ${visit("mine", "2026-11-30T11:00:00Z", role = "professional")}]}"""
        val next = care.upcoming().getOrThrow()
        assertEquals(listOf("now", "next"), next.map { it.id })
        assertEquals(rita, next[0].professional)
        assertTrue(next[0].canJoin(FIXED_CLOCK.instant()))
        assertEquals("GET /v1/me/teleconsultations?from=2026-11-27T13:05:00Z", java.net.URLDecoder.decode(asked.last().first, "UTF-8"))
        val past = care.past().getOrThrow()
        assertEquals(listOf("missed", "old"), past.map { it.id })
        assertTrue(past[0].missed)
        assertEquals("Rever em 3 meses.", past[1].notes)
    }

    @Test fun `free hours, booking, and an hour someone took first`() = runTest {
        answers["GET /v1/me/teleconsultations/slots"] = 200 to """{"items":["2026-11-30T09:00:00Z","2026-11-30T16:30:00Z"],"duration_minutes":30}"""
        assertEquals(listOf(LocalTime.of(9, 0), LocalTime.of(16, 30)), care.slots(rita, LocalDate.of(2026, 11, 30)).getOrThrow())
        assertEquals("GET /v1/me/teleconsultations/slots?professional_id=h1&date=2026-11-30", asked.last().first)

        answers["POST /v1/me/teleconsultations"] = 201 to visit("v1", "2026-11-30T09:00:00Z")
        assertEquals("v1", care.book(rita, Instant.parse("2026-11-30T09:00:00Z")).getOrThrow().id)
        assertEquals("""{"professional_id":"h1","scheduled_at":"2026-11-30T09:00:00Z"}""", asked.last().second)

        answers["POST /v1/me/teleconsultations"] = 409 to """{"code":"slot_taken","message":"x"}"""
        assertTrue(care.book(rita, Instant.parse("2026-11-30T09:00:00Z")).exceptionOrNull()!!.slotTaken)
        answers["POST /v1/me/teleconsultations"] = 409 to """{"code":"consultation_limit_reached","message":"x"}"""
        val limit = care.book(rita, Instant.parse("2026-11-30T09:00:00Z")).exceptionOrNull()!!
        assertTrue(limit.tooManyVisits && !limit.slotTaken)
    }

    @Test fun `far from Portugal, an hour is on the day of the phone it falls on`() = runTest {
        val macau = RemoteCareRepository(ApiClient.create(server.url("/").toString(), { "t" }, {}, "test"), FIXED_CLOCK.withZone(ZoneId.of("Asia/Macau")))
        answers["GET /v1/me/teleconsultations/slots?professional_id=h1&date=2026-11-30"] = 200 to """{"items":["2026-11-30T09:00:00Z","2026-11-30T16:30:00Z"],"duration_minutes":30}"""
        answers["GET /v1/me/teleconsultations/slots?professional_id=h1&date=2026-12-01"] = 200 to """{"items":["2026-12-01T09:00:00Z"],"duration_minutes":30}"""
        assertEquals(listOf(LocalTime.of(0, 30), LocalTime.of(17, 0)), macau.slots(rita, LocalDate.of(2026, 12, 1)).getOrThrow())
    }

    @Test fun `moving an appointment books the new hour before it cancels the old one`() = runTest {
        answers["GET /v1/me/teleconsultations"] = 200 to """{"items":[${visit("v1", "2026-11-30T09:00:00Z")}]}"""
        answers["POST /v1/me/teleconsultations"] = 409 to """{"code":"slot_taken","message":"x"}"""
        answers["POST /v1/teleconsultations/v1/cancel"] = 204 to ""
        val at = Instant.parse("2026-12-01T10:00:00Z")
        assertTrue(care.reschedule("v1", at).exceptionOrNull()!!.slotTaken)
        assertTrue("the old one stays", asked.none { it.first.endsWith("/cancel") })

        answers["POST /v1/me/teleconsultations"] = 201 to visit("v2", "2026-12-01T10:00:00Z")
        val moved = care.reschedule("v1", at).getOrThrow()
        assertEquals("v2", moved.visit.id)
        assertFalse(moved.oldStays)
        assertEquals(listOf("POST /v1/me/teleconsultations", "POST /v1/teleconsultations/v1/cancel"), asked.takeLast(2).map { it.first })

        answers["POST /v1/teleconsultations/v1/cancel"] = 503 to ""
        assertTrue("the person is told that there are two", care.reschedule("v1", at).getOrThrow().oldStays)
    }

    @Test fun `the link of the room is asked for when it opens`() = runTest {
        answers["GET /v1/me/teleconsultations"] = 200 to """{"items":[${visit("v1", "2026-11-27T14:10:00Z", more = ""","join_url":"https://meet.ffmuc.net/voltik-abc"""")}]}"""
        val v = care.upcoming().getOrThrow().single()
        assertEquals("https://meet.ffmuc.net/voltik-abc", care.joinLink(v).getOrThrow())
        answers["GET /v1/me/teleconsultations"] = 200 to """{"items":[${visit("v1", "2026-11-27T14:10:00Z", "cancelled", more = ""","join_url":null""")}]}"""
        assertEquals(AppError.NotFound, care.joinLink(v).exceptionOrNull())
    }
}

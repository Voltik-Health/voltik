package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.MessageCreateDto
import com.voltikhealth.app.data.api.MessageDto
import com.voltikhealth.app.data.api.ReportCreateDto
import com.voltikhealth.app.data.api.TeleconsultationCreateDto
import com.voltikhealth.app.data.api.TeleconsultationDto
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.api.apiCall
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.OWN_REPORT
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.domain.datesTitle
import com.voltikhealth.app.domain.tr
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val PATIENT = "patient"
private val LISBON: ZoneId = ZoneId.of("Europe/Lisbon")

/** Someone took the hour first, or the person has another appointment then. */
val Throwable.slotTaken: Boolean get() = this is AppError.Rejected && code == "slot_taken"

/** The person has all the appointments to come that the API allows (3). */
val Throwable.tooManyVisits: Boolean get() = this is AppError.Rejected && code == "consultation_limit_reached"

/**
 * The patient's teleconsultations and messages (DVT-89). There is one conversation with each
 * doctor who follows the person, so the list of conversations is also the list of doctors.
 */
class RemoteCareRepository(private val api: VoltikApi, private val clock: Clock) : CareRepository {
    private suspend fun conversations() = api.conversations().items.filter { it.myRole == PATIENT }

    override suspend fun professionals(): Result<List<Professional>> = apiCall {
        conversations().filter { it.active }.map { Professional(it.professionalName, it.specialty, it.professionalId) }
    }

    // ---------- teleconsultations ----------

    private suspend fun visits(from: Instant? = null, to: Instant? = null) =
        api.teleconsultations(from?.toString(), to?.toString()).items.filter { it.myRole == PATIENT }

    private fun TeleconsultationDto.toAppointment() =
        Appointment(id, Professional(professionalName, specialty, professionalId), Instant.parse(scheduledAt), notes = clinicalNotes, missed = status == "no_show")

    /** Still to happen, or happening. */
    private fun TeleconsultationDto.isAhead(now: Instant) =
        (status == "scheduled" || status == "in_progress") && now.isBefore(Instant.parse(scheduledAt).plus(Appointment.OPEN_AFTER))

    override suspend fun upcoming(): Result<List<Appointment>> = apiCall {
        val now = clock.instant()
        visits(from = now.minus(Appointment.OPEN_AFTER)).filter { it.isAhead(now) }.map { it.toAppointment() }
    }

    override suspend fun past(): Result<List<Appointment>> = apiCall {
        val now = clock.instant()
        visits(to = now).filter { it.status != "cancelled" && !it.isAhead(now) }.map { it.toAppointment() }.asReversed()
    }

    override suspend fun slots(professional: Professional, date: LocalDate): Result<List<LocalTime>> = apiCall {
        // The API's days are Portuguese; far from Portugal, the day of the phone has hours of two of them.
        listOf(date.atStartOfDay(clock.zone), date.plusDays(1).atStartOfDay(clock.zone).minusNanos(1))
            .map { it.withZoneSameInstant(LISBON).toLocalDate() }.distinct()
            .flatMap { api.teleconsultationSlots(professional.id, it.toString()).items }
            .map { Instant.parse(it).atZone(clock.zone) }.filter { it.toLocalDate() == date }.map { it.toLocalTime() }
    }

    /** The API has no field for the reason, and the screen does not ask for it. */
    override suspend fun book(professional: Professional, at: Instant, reason: String?): Result<Appointment> = apiCall {
        api.bookTeleconsultation(TeleconsultationCreateDto(professional.id, at.toString())).toAppointment()
    }

    /**
     * Books the new hour first, so the person never ends up with none. If the old one then fails to
     * be cancelled, the screen says so: both show in the list and it can be cancelled there.
     */
    override suspend fun reschedule(id: String, at: Instant): Result<Moved> = apiCall {
        val old = visits(from = clock.instant()).firstOrNull { it.id == id } ?: throw AppError.NotFound
        val new = api.bookTeleconsultation(TeleconsultationCreateDto(old.professionalId, at.toString())).toAppointment()
        Moved(new, oldStays = cancel(id).isFailure)
    }

    override suspend fun cancel(id: String): Result<Unit> = apiCall { api.cancelTeleconsultation(id).orThrow().let { } }

    /** Asked for when the person taps: the API only gives the link while the room is open. */
    override suspend fun joinLink(visit: Appointment): Result<String?> = apiCall {
        visits(from = visit.at, to = visit.at.plusSeconds(1)).firstOrNull { it.id == visit.id }?.joinUrl ?: throw AppError.NotFound
    }

    // ---------- messages ----------

    private fun MessageDto.toMessage() = ChatMessage(
        fromMe = senderRole == PATIENT, text = body,
        attachment = attachedReport?.let { datesTitle(LocalDate.parse(it.startDate), LocalDate.parse(it.endDate)) }
            ?: if (attachmentType == "none") null else tr("Relatório apagado", "Deleted report"),
        at = Instant.parse(sentAt), read = readAt != null, id = id, reportId = attachedReport?.id,
    )

    override suspend fun threads(): Result<List<Thread>> = apiCall {
        conversations().map { c ->
            val with = Professional(c.professionalName, c.specialty, c.professionalId)
            Thread(c.id, with.name, with.initials, with.specialty, listOfNotNull(c.lastMessage?.toMessage()), unread = c.unreadCount, ended = !c.active)
        }
    }

    /** With [known], only asks for the messages after the ones it has. What arrives is marked as read: it is on screen. */
    override suspend fun thread(id: String, known: Thread?): Result<Thread> = apiCall {
        val thread = known ?: threads().getOrThrow().firstOrNull { it.id == id }?.copy(messages = emptyList()) ?: throw AppError.NotFound
        val messages = thread.messages.toMutableList()
        var page = api.messages(id, messages.lastOrNull()?.id)
        messages += page.items.map { it.toMessage() }
        while (page.hasMore) {
            page = api.messages(id, messages.last().id)
            messages += page.items.map { it.toMessage() }
        }
        if (messages.drop(thread.messages.size).any { !it.fromMe && !it.read }) apiCall { api.markConversationRead(id) }
        val readUpTo = page.readUpTo?.let(Instant::parse)
        thread.copy(messages = messages.map { if (it.fromMe && !it.read && readUpTo != null && !readUpTo.isBefore(it.at)) it.copy(read = true) else it })
    }

    override suspend fun threadWith(professional: Professional): Result<String> = apiCall {
        conversations().firstOrNull { it.active && it.professionalId == professional.id }?.id ?: throw AppError.NotFound
    }

    override suspend fun send(threadId: String, text: String, attachment: Report?): Result<Unit> = apiCall {
        api.sendMessage(threadId, MessageCreateDto(text, attachment?.let { onServer(it) })).let { }
    }

    /**
     * A report the person made lives on this phone: the server makes the same one, for the doctor to open.
     * Sent again, the one already there is used, unless it was made before its last day ended: its numbers still changed.
     */
    private suspend fun onServer(report: Report): String {
        if (!report.id.startsWith(OWN_REPORT)) return report.id
        val (from, to) = report.from.toString() to report.to.toString()
        val made = api.reports(limit = 100).items.firstOrNull { r ->
            r.startDate == from && r.endDate == to && r.createdAt?.let { Instant.parse(it).atZone(LISBON).toLocalDate().isAfter(report.to) } == true
        }
        return made?.id ?: api.createReport(ReportCreateDto("custom", from, to)).id
    }
}

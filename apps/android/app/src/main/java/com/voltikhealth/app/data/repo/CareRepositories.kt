package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.AssignmentEndDto
import com.voltikhealth.app.data.api.CareInviteCreateDto
import com.voltikhealth.app.data.api.CaregiverRevocationDto
import com.voltikhealth.app.data.api.CaregiverUpdateDto
import com.voltikhealth.app.data.api.CodeDto
import com.voltikhealth.app.data.api.ContactOrderDto
import com.voltikhealth.app.data.api.EmergencyContactCreateDto
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.api.apiCall
import com.voltikhealth.app.domain.AgendaEntry
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.Availability
import com.voltikhealth.app.domain.CareInvite
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.CareTeam
import com.voltikhealth.app.domain.DayChart
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.FollowedAlert
import com.voltikhealth.app.domain.FollowedDay
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.PatientFile
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.PersonalData
import com.voltikhealth.app.domain.Subscription
import com.voltikhealth.app.domain.Thread
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period as DatePeriod
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The people around the patient, from the API (DVT-88): who the patient shares with, who a
// caregiver follows and the patients of a health professional.

/** About someone else, a 404 means that they do not share it, or no longer do: never "coming soon". */
internal suspend fun <T> patientCall(block: suspend () -> T): Result<T> =
    apiCall(block).recoverCatching { throw if (it is AppError.NotFound) AppError.NoAccess else it }

/** Taking away what is already gone is what the person asked for. */
private suspend fun gone(block: suspend () -> Unit): Result<Unit> =
    apiCall(block).recoverCatching { if (it !is AppError.NotFound) throw it }

/** How far back the lists of alerts go. */
private val ALERT_DAYS: Duration = Duration.ofDays(30)

/** An alert nobody confirmed yet. */
private const val PENDING = "pending"

/** A whole list, one page after the other: [page] gives the items after a cursor, and the next cursor. */
private suspend fun <T> everyPage(page: suspend (cursor: String?) -> Pair<List<T>, String?>): List<T> {
    val all = mutableListOf<T>()
    var cursor: String? = null
    do {
        val (items, next) = page(cursor)
        all += items
        cursor = next
    } while (cursor != null)
    return all
}

/** The alerts of the last days and every one still to see: the API counts those however old they are, so none may be missing. One can come twice. */
private suspend fun <T> recentAndPending(clock: Clock, page: suspend (ackStatus: String?, from: String?, cursor: String?) -> Pair<List<T>, String?>): List<T> = coroutineScope {
    val recent = async { everyPage { page(null, clock.instant().minus(ALERT_DAYS).toString(), it) } }
    val pending = async { everyPage { page(PENDING, null, it) } }
    recent.await() + pending.await()
}

class RemoteCircleRepository(private val api: VoltikApi, private val account: AccountRepository, private val clock: Clock) : CircleRepository {
    override suspend fun personalData(): Result<PersonalData> = coroutineScope {
        val license = async { subscription().getOrNull() }
        val user = account.me().getOrElse { return@coroutineScope Result.failure(it) }
        val patient = account.patient().getOrElse { return@coroutineScope Result.failure(it) }
        Result.success(
            PersonalData(
                name = user.fullName,
                age = patient?.birthDate?.let { DatePeriod.between(it, LocalDate.now(clock)).years },
                occupation = patient?.occupation,
                diabetesType = patient?.diabetesType,
                company = license.await()?.sponsor,
                account = user.email.orEmpty(),
            ),
        )
    }

    override suspend fun emergencyContacts(): Result<List<EmergencyContact>> = apiCall { api.emergencyContacts().items.map { it.toContact() } }

    override suspend fun addContact(contact: EmergencyContact): Result<EmergencyContact> = apiCall {
        api.createEmergencyContact(EmergencyContactCreateDto(contact.name, contact.relation.ifBlank { null }, contact.phone, contact.sms)).toContact()
    }

    /** Only what changed is sent: the API writes to the contact again when the number is new. */
    override suspend fun updateContact(before: EmergencyContact, after: EmergencyContact): Result<EmergencyContact> = apiCall {
        val fields = buildJsonObject {
            if (after.name != before.name) put("full_name", after.name)
            if (after.relation != before.relation) put("relationship", after.relation.ifBlank { null })
            if (after.phone != before.phone) put("phone", after.phone)
            if (after.sms != before.sms) put("notify_by_sms", after.sms)
        }
        if (fields.isEmpty()) before else api.updateEmergencyContact(before.id ?: throw AppError.NotFound, fields).toContact()
    }

    override suspend fun removeContact(id: String): Result<Unit> = gone { api.deleteEmergencyContact(id).orThrow() }

    override suspend fun orderContacts(ids: List<String>): Result<List<EmergencyContact>> =
        apiCall { api.orderEmergencyContacts(ContactOrderDto(ids)).items.map { it.toContact() } }

    override suspend fun team(): Result<CareTeam> = apiCall { api.careTeam().toTeam() }

    override suspend fun setPermission(caregiverId: String, permission: CarePermission): Result<Unit> =
        apiCall { api.updateCaregiver(caregiverId, CaregiverUpdateDto(permission.api)).let { } }

    override suspend fun revokeCaregiver(caregiverId: String, reason: String?): Result<Unit> =
        gone { api.revokeCaregiver(caregiverId, CaregiverRevocationDto(reason?.trim()?.ifEmpty { null })).orThrow() }

    /** A 409 says that the follow-up had already ended, by the other side for example. */
    override suspend fun endFollowUp(clinicianId: String): Result<Unit> =
        gone { api.endAssignment(clinicianId, AssignmentEndDto(transfer = false)).orThrow() }.recoverCatching { if ((it as? AppError.Rejected)?.status != 409) throw it }

    override suspend fun invites(): Result<List<CareInvite>> = apiCall { api.careInvites().items.map { it.toInvite() } }

    override suspend fun invite(kind: InviteKind, permission: CarePermission?, relation: String): Result<CareInvite> = apiCall {
        val caregiver = kind == InviteKind.Caregiver
        api.createCareInvite(CareInviteCreateDto(kind.api, permission?.api.takeIf { caregiver }, relation.trim().ifEmpty { null }.takeIf { caregiver })).toInvite()
    }

    override suspend fun cancelInvite(id: String): Result<Unit> = gone { api.cancelCareInvite(id).orThrow() }

    override suspend fun subscription(): Result<Subscription> = apiCall { api.license().toSubscription(clock.zone) }

    override suspend fun redeemCompanyCode(code: String): Result<Subscription> = apiCall { api.redeemLicense(CodeDto(code.trim())).toSubscription(clock.zone) }
}

class RemoteCaregiverRepository(private val api: VoltikApi, private val clock: Clock) : CaregiverRepository {
    override suspend fun followed(): Result<List<FollowedPerson>> = apiCall { api.followedPatients().items.toFollowed() }

    override suspend fun day(personId: String): Result<FollowedDay> = patientCall { api.patientDashboard(personId, EVERY_15_MINUTES).toDay(clock.zone) }

    override suspend fun alerts(): Result<List<FollowedAlert>> = apiCall {
        recentAndPending(clock) { ackStatus, from, next -> api.followedAlerts(ackStatus, from, next).let { it.items to it.nextCursor } }
            .map { it.toFollowedAlert() }.distinctBy { it.alert.id }.sortedByDescending { it.alert.triggeredAt }
    }

    override suspend fun pendingOf(personId: String): Result<List<Alert>> = patientCall {
        everyPage { next -> api.patientAlerts(personId, ackStatus = PENDING, cursor = next).let { it.items to it.nextCursor } }.map { it.toAlert(own = false) }
    }

    override suspend fun leave(person: FollowedPerson): Result<Unit> = gone { api.stopFollowing(person.linkId).orThrow() }

    /** The API only has the messages between a patient and a clinician (DVT-89). */
    override suspend fun threads(): Result<List<Thread>> = notYet()
}

/** Appointments and messages are in the API (DVT-89), but for the professional only the web portal has them: those tabs say it. */
class RemoteProfessionalRepository(private val api: VoltikApi, private val clock: Clock) : ProfessionalRepository {
    override suspend fun patients(): Result<List<PatientSummary>> = apiCall { api.professionalPatients().items.map { it.toSummary() } }

    override suspend fun file(patientId: String, from: LocalDate, to: LocalDate): Result<PatientFile> = patientCall {
        val (start, end) = wholeDays(from, to, clock)
        // Up to a month each quarter of an hour counts for the typical day; after that an hour is enough, and much lighter.
        val resolution = if (ChronoUnit.DAYS.between(from, to) <= 31) EVERY_15_MINUTES else EVERY_HOUR
        api.clinicalRecord(patientId, start.toString(), end.toString(), resolution).toFile(from, to, clock.zone)
    }

    override suspend fun lastDay(patientId: String): Result<DayChart> = patientCall {
        val now = clock.instant()
        val record = api.clinicalRecord(patientId, now.minus(Duration.ofHours(24)).toString(), now.toString(), EVERY_15_MINUTES)
        DayChart(record.profile.toPatient().thresholds, record.glucoseSeries.toPoints())
    }

    override suspend fun diary(patientId: String, date: LocalDate): Result<DiaryDay> = patientCall {
        val (start, end) = wholeDays(date, date, clock)
        api.clinicalRecord(patientId, start.toString(), end.toString(), EVERY_HOUR).toDiaryDay(date, clock.zone)
    }

    override suspend fun alerts(patientId: String): Result<List<AlertItem>> = patientCall {
        recentAndPending(clock) { ackStatus, from, next -> api.patientAlerts(patientId, ackStatus, from, next).let { it.items to it.nextCursor } }
            .map { it.toAlert(own = false) }.distinctBy { it.id }.sortedByDescending { it.triggeredAt }.map { it.toAlertItem() }
    }

    override suspend fun agenda(date: LocalDate): Result<List<AgendaEntry>> = notYet()
    override suspend fun reschedule(id: String, date: LocalDate, time: LocalTime): Result<Unit> = notYet()
    override suspend fun cancel(id: String, message: String): Result<Unit> = notYet()
    override suspend fun slots(date: LocalDate): Result<List<LocalTime>> = notYet()
    override suspend fun availability(): Result<Availability> = notYet()
    override suspend fun setAvailability(availability: Availability): Result<Unit> = notYet()
    override suspend fun threads(): Result<List<Thread>> = notYet()
    override suspend fun threadFor(patientId: String): Result<String> = notYet()
}

/** The most the API gives at once. */
private const val MAX_DAYS = 90L

/** From the start of [from] to the end of [to], or to now; at most the 90 days the API gives at once. */
internal fun wholeDays(from: LocalDate, to: LocalDate, clock: Clock): Pair<Instant, Instant> {
    val zone = clock.zone
    val last = maxOf(from, to)
    val first = maxOf(minOf(from, to), last.minusDays(MAX_DAYS - 1))
    val end = minOf(last.plusDays(1).atStartOfDay(zone).toInstant(), clock.instant())
    // The API counts hours: 90 days with the change to winter time have one too many, which is left out at the start.
    val start = maxOf(first.atStartOfDay(zone).toInstant(), end.minus(Duration.ofDays(MAX_DAYS)))
    return start to if (end.isAfter(start)) end else start.plusSeconds(1)
}

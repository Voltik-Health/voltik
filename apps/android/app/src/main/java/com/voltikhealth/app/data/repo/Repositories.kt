package com.voltikhealth.app.data.repo

import com.voltikhealth.app.domain.DexcomAnswer
import java.time.LocalTime
import com.voltikhealth.app.domain.Availability
import com.voltikhealth.app.domain.SyncResult
import com.voltikhealth.app.domain.ActivityEntry
import com.voltikhealth.app.domain.AgendaEntry
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.CareInvite
import com.voltikhealth.app.domain.CareTeam
import com.voltikhealth.app.domain.DayChart
import com.voltikhealth.app.domain.DayParts
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.FollowedAlert
import com.voltikhealth.app.domain.FollowedDay
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.InsulinDose
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterStatus
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PatientFile
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.PersonalData
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.ProfileEdit
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.IrisRating
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.Subscription
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.WatchSharing
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// What the screens can ask for. Each interface has two implementations: Remote*
// (the Voltik API, api/openapi.yaml) and Demo* (the prototype's example data,
// staging only). Every function returns Result: failures are AppError
// (data/api/AppError.kt). A feature the API does not offer yet fails with
// AppError.NotFound and the screen says it is coming soon.

interface AccountRepository {
    suspend fun signInWithGoogle(idToken: String): Result<User>
    suspend fun signInWithMicrosoft(idToken: String): Result<User>
    suspend fun me(): Result<User>
    /** The patient profile, or null when onboarding was not completed. */
    suspend fun patient(): Result<Patient?>
    suspend fun completeOnboarding(patient: NewPatient): Result<Patient>
    /** PATCH /v1/me/patient with the new target range. */
    suspend fun updateThresholds(thresholds: Thresholds): Result<Patient>
    /** A code from a patient: from then on this account follows them, and has a new profile for it. */
    suspend fun acceptInvite(code: String): Result<JoinedPatient>
    /** The terms, for who uses the app without being a patient; a patient accepts them with the first questions. */
    suspend fun acceptTerms(): Result<Unit>
    /** PATCH /v1/me and /v1/me/patient, only with what changed since [user] and [patient]. */
    suspend fun updateProfile(user: User, patient: Patient?, edit: ProfileEdit): Result<Pair<User, Patient?>>
    /** Starts the GDPR erasure: the account is deactivated now and erased after 30 days. */
    suspend fun deleteAccount(): Result<Unit>
}

interface GlucoseRepository {
    /** The most recent reading, or null when there is none yet. */
    suspend fun latest(): Result<GlucoseReading?>
    /** Every reading with from <= measured_at < to, oldest first. */
    suspend fun range(from: Instant, to: Instant): Result<List<GlucoseReading>>
    /** The forecast for the next 30 minutes, or null when the server has none. */
    suspend fun prediction(): Result<Prediction?>
    /** Points of the chart of a period, oldest first (mg/dL). */
    suspend fun series(period: Period, from: LocalDate, to: LocalDate): Result<List<Int>>
    suspend fun stats(period: Period, from: LocalDate, to: LocalDate): Result<PeriodStats?>
    /** A fingerstick value typed by the patient. Safe to retry: the same reading is never stored twice. */
    suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String): Result<Unit>
    /** Only fingerstick values can be deleted; a sensor's cannot. */
    suspend fun deleteManual(id: Long): Result<Unit>
    /** The fingerstick values of a day, for the diary. */
    suspend fun manual(from: Instant, to: Instant): Result<List<GlucoseReading>> =
        range(from, to).map { list -> list.filter { it.source == ReadingSource.Fingerstick } }
    /** Time in range by time of day over a period. */
    suspend fun dayParts(from: LocalDate, to: LocalDate, thresholds: Thresholds): Result<DayParts>
}

interface AlertRepository {
    suspend fun pending(): Result<List<Alert>>
    suspend fun since(from: Instant): Result<List<Alert>>
    suspend fun acknowledge(id: String): Result<Alert>
    /** The alert list of the history and of the caregiver screens. */
    suspend fun recent(): Result<List<AlertItem>>
}

interface DeviceRepository {
    suspend fun devices(): Result<List<Device>>
    /** The device stops sending; its readings stay in the history. */
    suspend fun remove(device: Device): Result<Unit>
    /** The newest heart rate of the watch, or null when there is none yet. */
    suspend fun latestHeartRate(): Result<HeartRate?>
    /** What the watch shares through Health Connect, chosen on this phone. */
    suspend fun sharing(): Result<WatchSharing>
    suspend fun setShared(kinds: Set<ShareKind>, on: Boolean): Result<Unit>
    /** Watches that were removed may send again. */
    suspend fun reconnectWatches(): Result<Unit>
    suspend fun syncNow(): Result<SyncResult>
    /** The page where the person allows Voltik to read their Dexcom account. [replace]: instead of the sensor in use. */
    suspend fun startDexcom(replace: Boolean): Result<String>
    /** Connects the account with what that page brought back. */
    suspend fun finishDexcom(answer: DexcomAnswer): Result<Device>
    /** Emits when [sharing] changed, also when a sync in the background ended. */
    val sharingChanges: Flow<Unit>
}

/** The Bluetooth glucose meter. [search] and [read] fail with a [com.voltikhealth.app.domain.MeterError]. */
interface MeterRepository {
    val status: Flow<MeterStatus>
    /** [toSearch]: for a search, which up to Android 11 needs more than reading a paired meter. */
    fun readiness(toSearch: Boolean): MeterReadiness
    fun search(): Flow<List<FoundMeter>>
    /**
     * Goes on when the screen that asked is left. Sends the new readings too, now or when there is a network.
     * [fromNow]: nothing that the meter has now, only what is measured from here on.
     */
    suspend fun read(address: String, fromNow: Boolean = false): Result<MeterReadResult>
}

/** The functions that add something give back its id, so the person can undo it. */
interface DiaryRepository {
    suspend fun day(date: LocalDate): Result<DiaryDay>
    /** Dishes and foods matching [query]; the example data lists all of them for a blank query. */
    suspend fun foods(query: String): Result<List<Food>>
    suspend fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean, idempotencyKey: String, at: Instant? = null): Result<String>
    /** Dishes logged in the last days, most recent first. */
    suspend fun recentFoods(): Result<List<Food>>
    /** A new quantity and time for something already logged. */
    suspend fun updateFood(date: LocalDate, item: DiaryItem, quantity: Double, at: Instant?): Result<Unit>
    suspend fun deleteFood(date: LocalDate, item: DiaryItem): Result<Unit>
    suspend fun updateInsulin(dose: InsulinDose): Result<Unit>
    suspend fun deleteInsulin(id: String): Result<Unit>
    suspend fun updateActivity(activity: ActivityEntry): Result<Unit>
    suspend fun deleteActivity(id: String): Result<Unit>
    /** "Comi isto": a planned item was eaten, at [at] or now. */
    suspend fun markEaten(date: LocalDate, itemId: String, at: Instant? = null): Result<Unit>
    suspend fun addInsulin(at: Instant, units: Double, kind: InsulinKind, idempotencyKey: String): Result<String>
    suspend fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity, idempotencyKey: String): Result<String>
}

interface ReportRepository {
    suspend fun reports(): Result<List<Report>>
    suspend fun report(id: String): Result<Report>
    /** Sends the report as a message to [to]; gives back the id of that conversation. */
    suspend fun share(report: Report, to: Professional): Result<String>
    /** A temporary link to the report's PDF; null in the example data (nothing to download). */
    suspend fun pdfLink(id: String): Result<String?>
    /** Asks Iris for the plain summary of a report that has none ([Report.irisMissing]). */
    suspend fun explain(id: String): Result<Report>
    /** The reports of a patient, for a caregiver who sees everything or for their health professional. Newest first. */
    suspend fun reportsOf(patientId: String): Result<List<Report>>
    suspend fun reportOf(patientId: String, id: String): Result<Report>
    /** Made by the health professional; it stays with the patient's reports. */
    suspend fun createFor(patientId: String, from: LocalDate, to: LocalDate): Result<Report>
}

/** An appointment at its new hour. [oldStays]: the one before could not be cancelled, and the person has both. */
data class Moved(val visit: Appointment, val oldStays: Boolean = false)

/** Teleconsultations and messages with the Voltik clinical team. */
interface CareRepository {
    suspend fun professionals(): Result<List<Professional>>
    suspend fun upcoming(): Result<List<Appointment>>
    suspend fun past(): Result<List<Appointment>>
    suspend fun book(professional: Professional, at: Instant, reason: String? = null): Result<Appointment>
    suspend fun threads(): Result<List<Thread>>
    /** With [known], the same conversation with what arrived since then. */
    suspend fun thread(id: String, known: Thread? = null): Result<Thread>
    suspend fun send(threadId: String, text: String, attachment: Report? = null): Result<Unit>
    /** The hours still free for an appointment with [professional]. */
    suspend fun slots(professional: Professional, date: LocalDate): Result<List<LocalTime>>
    suspend fun reschedule(id: String, at: Instant): Result<Moved>
    suspend fun cancel(id: String): Result<Unit>
    /** The video room, to open in the browser; null in the example data, which has its own screen. */
    suspend fun joinLink(visit: Appointment): Result<String?> = Result.success(null)
    /** The conversation with one of the doctors, for "Mensagem" beside their name. */
    suspend fun threadWith(professional: Professional): Result<String>
}

/** The Iris assistant. Never suggests doses or diagnoses. */
interface IrisRepository {
    /** The first message. Fails with `consent_required` ([needsConsent]) until the person accepts. */
    suspend fun greeting(): Result<String>
    suspend fun insight(): Result<String?>
    suspend fun ask(question: String): Result<IrisAnswer>
    suspend fun rate(id: String, rating: IrisRating): Result<Unit>
    /** Accepts, or takes back, the consent to have the records read by an external AI. */
    suspend fun setConsent(on: Boolean): Result<Unit>
}

/** [id] is null in the example data: there is nothing to rate. */
data class IrisAnswer(val id: String?, val text: String)

/** The people around the patient: emergency contacts, who sees their data, and the plan. */
interface CircleRepository {
    suspend fun personalData(): Result<PersonalData>
    /** By the order they are told of an alert nobody answers. */
    suspend fun emergencyContacts(): Result<List<EmergencyContact>>
    /** The contact gets a text saying that they are one. */
    suspend fun addContact(contact: EmergencyContact): Result<EmergencyContact>
    suspend fun updateContact(before: EmergencyContact, after: EmergencyContact): Result<EmergencyContact>
    suspend fun removeContact(id: String): Result<Unit>
    /** [ids]: every contact, in the new order. */
    suspend fun orderContacts(ids: List<String>): Result<List<EmergencyContact>>
    /** Who sees the patient's data now. */
    suspend fun team(): Result<CareTeam>
    suspend fun setPermission(caregiverId: String, permission: CarePermission): Result<Unit>
    suspend fun revokeCaregiver(caregiverId: String, reason: String? = null): Result<Unit>
    suspend fun endFollowUp(clinicianId: String): Result<Unit>
    /** The codes nobody used yet. */
    suspend fun invites(): Result<List<CareInvite>>
    /** [permission] and [relation] are only for a caregiver. */
    suspend fun invite(kind: InviteKind, permission: CarePermission?, relation: String): Result<CareInvite>
    suspend fun cancelInvite(id: String): Result<Unit>
    suspend fun subscription(): Result<Subscription>
    suspend fun redeemCompanyCode(code: String): Result<Subscription>
}

interface CaregiverRepository {
    suspend fun followed(): Result<List<FollowedPerson>>
    /** The last 24 hours of one person, with what they share. */
    suspend fun day(personId: String): Result<FollowedDay>
    /** The alerts of everyone followed, newest first: the ones of the last days, and every one still to see. */
    suspend fun alerts(): Result<List<FollowedAlert>>
    /** What nobody confirmed yet about one person, however old, newest first. */
    suspend fun pendingOf(personId: String): Result<List<Alert>>
    /** Stops following. Only a new invite undoes it. */
    suspend fun leave(person: FollowedPerson): Result<Unit>
    suspend fun threads(): Result<List<Thread>>
}

interface ProfessionalRepository {
    suspend fun patients(): Result<List<PatientSummary>>
    suspend fun file(patientId: String, from: LocalDate, to: LocalDate): Result<PatientFile>
    /** The last 24 hours. */
    suspend fun lastDay(patientId: String): Result<DayChart>
    suspend fun diary(patientId: String, date: LocalDate): Result<DiaryDay>
    suspend fun alerts(patientId: String): Result<List<AlertItem>>
    /** The appointments of one day, by hour. */
    suspend fun agenda(date: LocalDate): Result<List<AgendaEntry>>
    /** The patient is told in the conversation, in both cases. */
    suspend fun reschedule(id: String, date: LocalDate, time: LocalTime): Result<Unit>
    suspend fun cancel(id: String, message: String): Result<Unit>
    /** The hours still free on [date]. */
    suspend fun slots(date: LocalDate): Result<List<LocalTime>>
    suspend fun availability(): Result<Availability>
    suspend fun setAvailability(availability: Availability): Result<Unit>
    suspend fun threads(): Result<List<Thread>>
    /** The conversation with one patient, for "Mensagem" on the patient's page. */
    suspend fun threadFor(patientId: String): Result<String>
}

interface PushRepository {
    /** Registers this phone's FCM token. Returns the id the API gave it. */
    suspend fun register(fcmToken: String): Result<String>
    suspend fun unregister(id: String): Result<Unit>
}

/** All repositories of one session (API or example data). */
data class Repositories(
    val account: AccountRepository,
    val glucose: GlucoseRepository,
    val alerts: AlertRepository,
    val devices: DeviceRepository,
    val meters: MeterRepository,
    val diary: DiaryRepository,
    val reports: ReportRepository,
    val care: CareRepository,
    val iris: IrisRepository,
    val circle: CircleRepository,
    val caregiver: CaregiverRepository,
    val professional: ProfessionalRepository,
    val push: PushRepository,
)

/** Version of the legal documents the app shows (terms, health data). Bumped with the texts. */
object LegalDocuments {
    const val VERSION = "1.0"
}

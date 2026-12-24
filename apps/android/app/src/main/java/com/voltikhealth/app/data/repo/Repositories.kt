package com.voltikhealth.app.data.repo

import com.voltikhealth.app.domain.ActivityEntry
import com.voltikhealth.app.domain.AgendaEntry
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterStatus
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.InviteCode
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.PersonalData
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.Subscription
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.WatchSharing
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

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
    suspend fun syncNow(): Result<Unit>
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

interface DiaryRepository {
    suspend fun day(date: LocalDate): Result<DiaryDay>
    /** Dishes and foods matching [query]; the example data lists all of them for a blank query. */
    suspend fun foods(query: String): Result<List<Food>>
    suspend fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean, idempotencyKey: String): Result<Unit>
    /** "Comi isto": a planned item was eaten. */
    suspend fun markEaten(date: LocalDate, itemId: String): Result<Unit>
    suspend fun addInsulin(at: Instant, units: Double, kind: InsulinKind, idempotencyKey: String): Result<Unit>
    suspend fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity, idempotencyKey: String): Result<Unit>
}

interface ReportRepository {
    suspend fun reports(): Result<List<Report>>
    suspend fun report(id: String): Result<Report>
    suspend fun shareWithDoctor(id: String): Result<String>
    /** A temporary link to the report's PDF; null in the example data (nothing to download). */
    suspend fun pdfLink(id: String): Result<String?>
}

/** Teleconsultations and messages with the Voltik clinical team. */
interface CareRepository {
    suspend fun professionals(): Result<List<Professional>>
    suspend fun upcoming(): Result<List<Appointment>>
    suspend fun past(): Result<List<Appointment>>
    suspend fun book(professional: Professional, at: Instant): Result<Appointment>
    suspend fun threads(): Result<List<Thread>>
    suspend fun thread(id: String): Result<Thread>
    suspend fun send(threadId: String, text: String, attachment: String? = null): Result<Thread>
}

/** The Iris assistant. Never suggests doses or diagnoses. */
interface IrisRepository {
    suspend fun greeting(): Result<String>
    suspend fun insight(): Result<String?>
    suspend fun ask(question: String): Result<String>
}

/** The people around the patient: emergency contacts, caregivers, subscription. */
interface CircleRepository {
    suspend fun personalData(): Result<PersonalData>
    suspend fun emergencyContacts(): Result<List<EmergencyContact>>
    suspend fun addEmergencyContact(contact: EmergencyContact): Result<Unit>
    suspend fun removeEmergencyContact(index: Int): Result<Unit>
    suspend fun moveEmergencyContactUp(index: Int): Result<Unit>
    suspend fun caregivers(): Result<List<Caregiver>>
    suspend fun revokeCaregiver(index: Int): Result<Unit>
    suspend fun inviteCaregiver(permission: CarePermission): Result<InviteCode>
    suspend fun subscription(): Result<Subscription>
}

interface CaregiverRepository {
    suspend fun followed(): Result<List<FollowedPerson>>
    suspend fun alertsFor(person: FollowedPerson): Result<List<AlertItem>>
    suspend fun threads(): Result<List<Thread>>
}

interface ProfessionalRepository {
    suspend fun patients(): Result<List<PatientSummary>>
    suspend fun agenda(): Result<Pair<LocalDate, List<AgendaEntry>>>
    suspend fun threads(): Result<List<Thread>>
    /** The conversation with one patient, for "Mensagem" on the patient's page. */
    suspend fun threadFor(patient: PatientSummary): Result<String>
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

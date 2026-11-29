package com.voltikhealth.app.data.repo

import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.User
import java.time.Instant

// What the screens can ask for. Each interface has two implementations: Remote*
// (the Voltik API) and Demo* (example data built into the app, staging only).
// Every function returns Result: failures are AppError (data/api/AppError.kt).

interface AccountRepository {
    suspend fun signInWithGoogle(idToken: String): Result<User>
    suspend fun me(): Result<User>
    /** The patient profile, or null when onboarding was not completed. */
    suspend fun patient(): Result<Patient?>
    suspend fun completeOnboarding(patient: NewPatient): Result<Patient>
    /** Starts the GDPR erasure: the account is deactivated now and erased after 30 days. */
    suspend fun deleteAccount(): Result<Unit>
}

interface GlucoseRepository {
    /** The most recent reading, or null when there is none yet. */
    suspend fun latest(): Result<GlucoseReading?>
    /** Every reading with from <= measured_at < to, oldest first. */
    suspend fun range(from: Instant, to: Instant): Result<List<GlucoseReading>>
    /** A fingerstick value typed by the patient. Safe to retry: the same reading is never stored twice. */
    suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String): Result<Unit>
}

interface AlertRepository {
    suspend fun pending(): Result<List<Alert>>
    suspend fun since(from: Instant): Result<List<Alert>>
    suspend fun acknowledge(id: String): Result<Alert>
}

interface DeviceRepository {
    suspend fun devices(): Result<List<Device>>
}

interface PushRepository {
    /** Registers this phone's FCM token. Returns the id the API gave it. */
    suspend fun register(fcmToken: String): Result<String>
    suspend fun unregister(id: String): Result<Unit>
}

/** All repositories of one session (API or demo). */
data class Repositories(
    val account: AccountRepository,
    val glucose: GlucoseRepository,
    val alerts: AlertRepository,
    val devices: DeviceRepository,
    val push: PushRepository,
)

/** Version of the legal documents the app shows (terms, health data). Bumped with the texts. */
object LegalDocuments {
    const val VERSION = "1.0"
}

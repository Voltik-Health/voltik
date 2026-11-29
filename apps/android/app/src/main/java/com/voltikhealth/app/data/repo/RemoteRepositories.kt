package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.ConsentAcceptanceDto
import com.voltikhealth.app.data.api.GlucoseReadingBatchDto
import com.voltikhealth.app.data.api.GlucoseReadingInputDto
import com.voltikhealth.app.data.api.GoogleSignInRequest
import com.voltikhealth.app.data.api.PatientCreateDto
import com.voltikhealth.app.data.api.PushTokenRegistrationDto
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.api.apiCall
import com.voltikhealth.app.data.api.httpError
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.User
import retrofit2.Response
import java.time.Instant

class RemoteAccountRepository(private val api: VoltikApi, private val session: SessionStore) : AccountRepository {
    override suspend fun signInWithGoogle(idToken: String): Result<User> = apiCall {
        val s = api.signInWithGoogle(GoogleSignInRequest(idToken))
        session.saveApiSession(s.accessToken, runCatching { Instant.parse(s.expiresAt) }.getOrNull())
        s.user.toUser()
    }

    override suspend fun me(): Result<User> = apiCall { api.getMe().toUser() }

    override suspend fun patient(): Result<Patient?> = apiCall { api.getPatient().toPatient() }
        .recoverCatching { if (it is AppError.NotFound || (it is AppError.Rejected && it.code == "patient_profile_not_found")) null else throw it }

    override suspend fun completeOnboarding(patient: NewPatient): Result<Patient> = apiCall {
        api.createPatient(
            PatientCreateDto(
                birthDate = patient.birthDate.toString(),
                diabetesType = patient.diabetesType.api,
                currentTherapy = patient.therapy?.api,
                occupation = patient.occupation?.trim()?.takeIf { it.isNotEmpty() },
                consents = listOf(
                    ConsentAcceptanceDto("terms_of_service", LegalDocuments.VERSION),
                    ConsentAcceptanceDto("health_data_processing", LegalDocuments.VERSION),
                ),
            ),
        ).toPatient()
    }

    override suspend fun deleteAccount(): Result<Unit> = apiCall { api.deleteMe().orThrow().let { } }
}

class RemoteGlucoseRepository(private val api: VoltikApi) : GlucoseRepository {
    override suspend fun latest(): Result<GlucoseReading?> = apiCall {
        val r = api.latestGlucose()
        if (r.code() == 204) null else r.orThrow()?.toReading()
    }

    override suspend fun range(from: Instant, to: Instant): Result<List<GlucoseReading>> = apiCall {
        val all = mutableListOf<GlucoseReading>()
        var cursor: String? = null
        do {
            val page = api.glucoseReadings(from.toString(), to.toString(), cursor = cursor)
            page.items.mapTo(all) { it.toReading() }
            cursor = page.nextCursor
        } while (cursor != null && all.size < MAX_READINGS)
        all
    }

    override suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String): Result<Unit> = apiCall {
        val result = api.uploadGlucose(
            GlucoseReadingBatchDto(
                listOf(GlucoseReadingInputDto(idempotencyKey, measuredAt.toString(), valueMgDl, "manual_fingerstick")),
            ),
        )
        result.rejected.firstOrNull()?.let { throw AppError.Rejected(400, it.code) }
    }

    private companion object {
        /** About 90 days of 5-minute readings: more than any screen shows. */
        const val MAX_READINGS = 30_000
    }
}

class RemoteAlertRepository(private val api: VoltikApi) : AlertRepository {
    override suspend fun pending(): Result<List<Alert>> = apiCall { api.alerts(ackStatus = "pending").items.map { it.toAlert() } }
    override suspend fun since(from: Instant): Result<List<Alert>> =
        apiCall { api.alerts(from = from.toString(), limit = 200).items.map { it.toAlert() } }
    override suspend fun acknowledge(id: String): Result<Alert> = apiCall { api.acknowledgeAlert(id).toAlert() }
}

class RemoteDeviceRepository(private val api: VoltikApi) : DeviceRepository {
    override suspend fun devices(): Result<List<Device>> = apiCall { api.devices().items.map { it.toDevice() } }
}

class RemotePushRepository(private val api: VoltikApi) : PushRepository {
    override suspend fun register(fcmToken: String): Result<String> =
        apiCall { api.registerPushToken(PushTokenRegistrationDto("android", fcmToken)).id }
    override suspend fun unregister(id: String): Result<Unit> = apiCall { api.unregisterPushToken(id).orThrow().let { } }
}

/** The body of a successful response, or the matching [AppError]. */
private fun <T> Response<T>.orThrow(): T? {
    if (isSuccessful) return body()
    throw httpError(code(), errorBody()?.string())
}

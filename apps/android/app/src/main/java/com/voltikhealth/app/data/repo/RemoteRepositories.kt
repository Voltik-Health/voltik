package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.ActivityCreateDto
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.ConsentAcceptanceDto
import com.voltikhealth.app.data.api.GlucoseReadingBatchDto
import com.voltikhealth.app.data.api.GlucoseReadingInputDto
import com.voltikhealth.app.data.api.GoogleSignInRequest
import com.voltikhealth.app.data.api.InsulinLogCreateDto
import com.voltikhealth.app.data.api.MealCreateDto
import com.voltikhealth.app.data.api.MealEatenDto
import com.voltikhealth.app.data.api.MealItemInputDto
import com.voltikhealth.app.data.api.MicrosoftSignInRequest
import com.voltikhealth.app.data.api.PatientCreateDto
import com.voltikhealth.app.data.api.PatientUpdateDto
import com.voltikhealth.app.data.api.PushTokenRegistrationDto
import com.voltikhealth.app.data.api.SessionDto
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.api.apiCall
import com.voltikhealth.app.data.api.httpError
import com.voltikhealth.app.data.session.SessionStore
import com.voltikhealth.app.devices.DeviceSyncState
import com.voltikhealth.app.devices.HealthSync
import com.voltikhealth.app.devices.MeterSync
import com.voltikhealth.app.devices.SyncOutcome
import com.voltikhealth.app.devices.share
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
import com.voltikhealth.app.domain.InsulinKind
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import retrofit2.Response
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period as DatePeriod

class RemoteAccountRepository(private val api: VoltikApi, private val session: SessionStore) : AccountRepository {
    override suspend fun signInWithGoogle(idToken: String): Result<User> =
        apiCall { start(api.signInWithGoogle(GoogleSignInRequest(idToken))) }

    override suspend fun signInWithMicrosoft(idToken: String): Result<User> =
        apiCall { start(api.signInWithMicrosoft(MicrosoftSignInRequest(idToken))) }

    private suspend fun start(s: SessionDto): User {
        session.saveApiSession(s.accessToken, runCatching { Instant.parse(s.expiresAt) }.getOrNull())
        return s.user.toUser()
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
                targetMin = patient.targetMin,
                targetMax = patient.targetMax,
                consents = listOf(
                    ConsentAcceptanceDto("terms_of_service", LegalDocuments.VERSION),
                    ConsentAcceptanceDto("health_data_processing", LegalDocuments.VERSION),
                ),
            ),
        ).toPatient()
    }

    override suspend fun updateThresholds(thresholds: Thresholds): Result<Patient> = apiCall {
        api.updatePatient(PatientUpdateDto(targetMin = thresholds.targetMin, targetMax = thresholds.targetMax)).toPatient()
    }

    override suspend fun deleteAccount(): Result<Unit> = apiCall { api.deleteMe().orThrow().let { } }
}

class RemoteGlucoseRepository(private val api: VoltikApi, private val clock: Clock) : GlucoseRepository {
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

    override suspend fun prediction(): Result<Prediction?> = apiCall {
        val r = api.latestPrediction()
        if (r.code() == 204) null else r.orThrow()?.toPrediction()
    }

    override suspend fun series(period: Period, from: LocalDate, to: LocalDate): Result<List<Int>> {
        val (start, end) = bounds(from, to)
        return range(start, end).map { readings -> downsample(readings.map { it.valueMgDl }, CHART_POINTS) }
    }

    override suspend fun stats(period: Period, from: LocalDate, to: LocalDate): Result<PeriodStats?> = apiCall {
        val (start, end) = bounds(from, to)
        val s = api.stats(start.toString(), end.toString())
        val tir = s.timeInRange
        val mean = s.mean
        if (s.readingsCount == 0 || tir == null || mean == null) null
        else PeriodStats(tir.toInt(), mean, s.hypoEpisodes, s.hyperEpisodes)
    }

    override suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String): Result<Unit> = apiCall {
        val result = api.uploadGlucose(
            GlucoseReadingBatchDto(
                listOf(GlucoseReadingInputDto(idempotencyKey, measuredAt.toString(), valueMgDl, "manual_fingerstick")),
            ),
        )
        result.rejected.firstOrNull()?.let { throw AppError.Rejected(400, it.code) }
    }

    /** From the start of [from] to the end of [to], clamped to <= 90 days and start < end (DVT-79 CheckRange). */
    private fun bounds(from: LocalDate, to: LocalDate): Pair<Instant, Instant> {
        val zone = clock.zone
        val orderedFrom = minOf(from, to)
        val orderedTo = maxOf(from, to)
        val clampedFrom = if (java.time.temporal.ChronoUnit.DAYS.between(orderedFrom, orderedTo) > 89) orderedTo.minusDays(89) else orderedFrom
        val start = clampedFrom.atStartOfDay(zone).toInstant()
        val rawEnd = minOf(orderedTo.plusDays(1).atStartOfDay(zone).toInstant(), clock.instant())
        val end = if (!rawEnd.isAfter(start)) start.plusSeconds(1) else rawEnd
        return start to end
    }

    companion object {
        /** About 90 days of 5-minute readings: more than any screen shows. */
        const val MAX_READINGS = 30_000
        const val CHART_POINTS = 180

        /** Averages consecutive values so a long period stays a readable line. */
        fun downsample(values: List<Int>, points: Int): List<Int> {
            if (values.size <= points) return values
            val size = values.size.toDouble() / points
            return (0 until points).map { i ->
                val a = (i * size).toInt()
                val b = ((i + 1) * size).toInt().coerceAtMost(values.size).coerceAtLeast(a + 1)
                values.subList(a, b).average().toInt()
            }
        }
    }
}

class RemoteAlertRepository(private val api: VoltikApi, private val clock: Clock) : AlertRepository {
    override suspend fun pending(): Result<List<Alert>> = apiCall { api.alerts(ackStatus = "pending").items.map { it.toAlert() } }
    override suspend fun since(from: Instant): Result<List<Alert>> =
        apiCall { api.alerts(from = from.toString(), limit = 200).items.map { it.toAlert() } }
    override suspend fun acknowledge(id: String): Result<Alert> = apiCall { api.acknowledgeAlert(id).toAlert() }
    override suspend fun recent(): Result<List<AlertItem>> =
        since(clock.instant().minusSeconds(30L * 24 * 3600)).map { list -> list.map { it.toAlertItem() } }
}

/**
 * [watch] and [onSharingChanged] (the 15-minute schedule): sharing is chosen on the phone,
 * not in the API. A sync runs in [scope], so it goes on when the person leaves the screen.
 */
class RemoteDeviceRepository(
    private val api: VoltikApi,
    private val watch: HealthSync,
    private val meters: MeterSync,
    private val scope: CoroutineScope,
    private val onSharingChanged: (DeviceSyncState) -> Unit,
) : DeviceRepository {
    override suspend fun devices(): Result<List<Device>> = apiCall { api.devices().items.map { it.toDevice() } }

    override suspend fun remove(device: Device): Result<Unit> = apiCall {
        withContext(NonCancellable) {
            meters.remove(device.id, device.serial) {
                try {
                    api.removeDevice(device.id).orThrow()
                } catch (e: AppError.NotFound) {
                    // Already removed on another phone.
                }
            }
            onSharingChanged(watch.deviceRemoved(device.id, device.serial))
        }
    }

    override suspend fun latestHeartRate(): Result<HeartRate?> = apiCall {
        val r = api.latestHeartRate()
        if (r.code() == 204) null else r.orThrow()?.let { HeartRate(it.bpm, Instant.parse(it.measuredAt)) }
    }

    override suspend fun sharing(): Result<WatchSharing> = apiCall { watch.sharing() }

    override suspend fun setShared(kinds: Set<ShareKind>, on: Boolean): Result<Unit> = apiCall {
        // Both or neither: leaving the screen in between would share without the schedule.
        withContext(NonCancellable) { onSharingChanged(watch.setShared(kinds.mapNotNull { it.share }.toSet(), on)) }
    }

    override suspend fun reconnectWatches(): Result<Unit> = apiCall { watch.reconnectWatches().let { } }

    override suspend fun syncNow(): Result<Unit> = when (scope.async { watch.sync() }.await()) {
        SyncOutcome.Done, SyncOutcome.Busy, SyncOutcome.Skipped -> Result.success(Unit)
        SyncOutcome.Retry, SyncOutcome.Failed -> Result.failure(AppError.Server)
    }

    override val sharingChanges: Flow<Unit> = watch.state
        .map { listOf(it.shares, it.devices, it.removed, it.lastSyncAt, it.lastOutcome, it.lastRejected) }
        .distinctUntilChanged().drop(1).map { }
        .catch { if (it !is IOException) throw it } // the phone's disk: sharing() reports it to the screen
}

class RemoteDiaryRepository(private val api: VoltikApi, private val clock: Clock) : DiaryRepository {
    override suspend fun day(date: LocalDate): Result<DiaryDay> = apiCall {
        val zone = clock.zone
        val from = date.atStartOfDay(zone).toInstant().toString()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toString()
        val meals = api.meals(date.toString()).items.filter { it.status != "cancelled" }
        val insulin = api.insulinLogs(from, to).items.map { it.toDose() }
        val activities = api.activities(from, to).items.map { it.toActivity() }
        DiaryDay(
            date = date,
            meals = meals.groupBy { slotOf(it.mealType) }.mapValues { (_, list) -> list.flatMap { it.toDiaryItems() } },
            insulin = insulin,
            activities = activities,
        )
    }

    override suspend fun foods(query: String): Result<List<Food>> {
        if (query.trim().length < 2) return Result.success(emptyList())
        return apiCall {
            api.foods(query.trim()).items.mapNotNull { f ->
                val serving = f.servings.firstOrNull() ?: return@mapNotNull null
                Food(f.id, listOfNotNull(f.name, f.brand).joinToString(" · "), serving.description, serving.carbsG, serving.id)
            }
        }
    }

    override suspend fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean, idempotencyKey: String): Result<Unit> = apiCall {
        val serving = food.servingId ?: throw AppError.Rejected(400, "serving_required")
        api.createMeal(
            MealCreateDto(
                idempotencyKey = idempotencyKey,
                mealType = apiMealType(slot),
                status = if (eaten) "eaten" else "planned",
                mealDate = date.toString(),
                eatenAt = if (eaten) eatenAt(date, slot).toString() else null,
                items = listOf(MealItemInputDto(serving, quantity)),
            ),
        )
        Unit
    }

    override suspend fun markEaten(date: LocalDate, itemId: String): Result<Unit> = apiCall {
        api.mealEaten(itemId, MealEatenDto(clock.instant().toString()))
        Unit
    }

    override suspend fun addInsulin(at: Instant, units: Double, kind: InsulinKind, idempotencyKey: String): Result<Unit> = apiCall {
        api.createInsulinLog(
            InsulinLogCreateDto(
                idempotencyKey = idempotencyKey,
                insulinType = if (kind == InsulinKind.Rapid) "rapid_bolus" else "basal",
                doseUnits = units,
                administeredAt = at.toString(),
                reason = if (kind == InsulinKind.Rapid) "meal" else "scheduled_basal",
            ),
        )
        Unit
    }

    override suspend fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity, idempotencyKey: String): Result<Unit> = apiCall {
        api.createActivity(ActivityCreateDto(idempotencyKey, name, startedAt.toString(), minutes, intensity.api))
        Unit
    }

    /** The usual time of each meal, or now if that is still to come today (the API refuses the future). */
    private fun eatenAt(date: LocalDate, slot: MealSlot): Instant {
        val usual = when (slot) {
            MealSlot.Breakfast -> LocalTime.of(8, 0)
            MealSlot.Lunch -> LocalTime.of(13, 0)
            MealSlot.Snack -> LocalTime.of(16, 0)
            MealSlot.Dinner -> LocalTime.of(20, 0)
            MealSlot.Other -> LocalTime.of(11, 0)
        }
        return minOf(date.atTime(usual).atZone(clock.zone).toInstant(), clock.instant())
    }
}

class RemoteReportRepository(private val api: VoltikApi) : ReportRepository {
    override suspend fun reports(): Result<List<Report>> = apiCall { api.reports().items.map { it.toReport() } }
    override suspend fun report(id: String): Result<Report> = apiCall { api.report(id).toReport() }
    /** Sharing goes with the clinical team's messages, which the API does not have yet. */
    override suspend fun shareWithDoctor(id: String): Result<String> = notYet()
    override suspend fun pdfLink(id: String): Result<String?> = apiCall { api.reportPdf(id).url }
}

class RemotePushRepository(private val api: VoltikApi) : PushRepository {
    override suspend fun register(fcmToken: String): Result<String> =
        apiCall { api.registerPushToken(PushTokenRegistrationDto("android", fcmToken)).id }
    override suspend fun unregister(id: String): Result<Unit> = apiCall { api.unregisterPushToken(id).orThrow().let { } }
}

/** Personal data comes from the API; the circle around the patient does not exist there yet. */
class RemoteCircleRepository(private val account: AccountRepository, private val clock: Clock) : CircleRepository {
    override suspend fun personalData(): Result<PersonalData> {
        val user = account.me().getOrElse { return Result.failure(it) }
        val patient = account.patient().getOrElse { return Result.failure(it) }
        return Result.success(
            PersonalData(
                name = user.fullName,
                age = patient?.birthDate?.let { DatePeriod.between(it, LocalDate.now(clock)).years },
                occupation = patient?.occupation,
                diabetesType = patient?.diabetesType,
                company = null,
                account = listOfNotNull("Google", user.email).joinToString(" · "),
            ),
        )
    }
    override suspend fun emergencyContacts(): Result<List<EmergencyContact>> = notYet()
    override suspend fun addEmergencyContact(contact: EmergencyContact): Result<Unit> = notYet()
    override suspend fun removeEmergencyContact(index: Int): Result<Unit> = notYet()
    override suspend fun moveEmergencyContactUp(index: Int): Result<Unit> = notYet()
    override suspend fun caregivers(): Result<List<Caregiver>> = notYet()
    override suspend fun revokeCaregiver(index: Int): Result<Unit> = notYet()
    override suspend fun inviteCaregiver(permission: CarePermission): Result<InviteCode> = notYet()
    override suspend fun subscription(): Result<Subscription> = notYet()
}

/** Teleconsultations and messages: not in the API yet. */
object RemoteCareRepository : CareRepository {
    override suspend fun professionals(): Result<List<Professional>> = notYet()
    override suspend fun upcoming(): Result<List<Appointment>> = notYet()
    override suspend fun past(): Result<List<Appointment>> = notYet()
    override suspend fun book(professional: Professional, at: Instant): Result<Appointment> = notYet()
    override suspend fun threads(): Result<List<Thread>> = notYet()
    override suspend fun thread(id: String): Result<Thread> = notYet()
    override suspend fun send(threadId: String, text: String, attachment: String?): Result<Thread> = notYet()
}

/** The Iris chat needs the assistant service; until then the app does not pretend. */
object RemoteIrisRepository : IrisRepository {
    override suspend fun greeting(): Result<String> = notYet()
    override suspend fun insight(): Result<String?> = Result.success(null)
    override suspend fun ask(question: String): Result<String> = notYet()
}

object RemoteCaregiverRepository : CaregiverRepository {
    override suspend fun followed(): Result<List<FollowedPerson>> = notYet()
    override suspend fun alertsFor(person: FollowedPerson): Result<List<AlertItem>> = notYet()
    override suspend fun threads(): Result<List<Thread>> = notYet()
}

object RemoteProfessionalRepository : ProfessionalRepository {
    override suspend fun patients(): Result<List<PatientSummary>> = notYet()
    override suspend fun agenda(): Result<Pair<LocalDate, List<AgendaEntry>>> = notYet()
    override suspend fun threads(): Result<List<Thread>> = notYet()
    override suspend fun threadFor(patient: PatientSummary): Result<String> = notYet()
}

/** The API does not offer this yet: the screen shows "Disponível em breve". */
private fun <T> notYet(): Result<T> = Result.failure(AppError.NotFound)

/** The body of a successful response, or the matching [AppError]. */
private fun <T> Response<T>.orThrow(): T? {
    if (isSuccessful) return body()
    throw httpError(code(), errorBody()?.string())
}

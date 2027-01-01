package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AcceptedInviteDto
import com.voltikhealth.app.data.api.CareInviteDto
import com.voltikhealth.app.data.api.CareTeamDto
import com.voltikhealth.app.data.api.CaregivingAlertDto
import com.voltikhealth.app.data.api.ClinicalRecordDto
import com.voltikhealth.app.data.api.ClinicianPatientDto
import com.voltikhealth.app.data.api.EmergencyContactDto
import com.voltikhealth.app.data.api.FollowedPatientDto
import com.voltikhealth.app.data.api.GlucoseSeriesDto
import com.voltikhealth.app.data.api.GlucoseSeriesPointDto
import com.voltikhealth.app.data.api.GlucoseSnapshotDto
import com.voltikhealth.app.data.api.LicenseDto
import com.voltikhealth.app.data.api.MealDto
import com.voltikhealth.app.data.api.PatientDashboardDto
import com.voltikhealth.app.domain.CareClinician
import com.voltikhealth.app.domain.CareInvite
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.CareTeam
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.DayRecord
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.FollowedAlert
import com.voltikhealth.app.domain.FollowedDay
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.LastValue
import com.voltikhealth.app.domain.PatientFile
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.PlanSource
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.SeriesPoint
import com.voltikhealth.app.domain.Subscription
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.relationName
import com.voltikhealth.app.domain.tr
import com.voltikhealth.app.domain.typicalDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// From the API's JSON to the types of domain/Care.kt. A level, a band or a kind this version
// does not know becomes the safest one, so a newer API never shows more, or shows green.

// ---------- values of someone else ----------

private fun bandOf(rangeStatus: String): GlucoseStatus = when (rangeStatus) {
    "critical_low" -> GlucoseStatus.CriticalLow
    "low" -> GlucoseStatus.Low
    "in_range" -> GlucoseStatus.InRange
    "high" -> GlucoseStatus.High
    "critical_high" -> GlucoseStatus.CriticalHigh
    else -> GlucoseStatus.Stale
}

internal fun GlucoseSnapshotDto.toLastValue() = LastValue(valueMgDl, Instant.parse(measuredAt), trendOf(trend), bandOf(rangeStatus))

const val EVERY_15_MINUTES = "15m"
const val EVERY_HOUR = "1h"

/** Each point in the middle of its minutes, where a chart should show it. */
private fun List<GlucoseSeriesPointDto>.toPoints(resolution: String): List<SeriesPoint> {
    val half = if (resolution == EVERY_HOUR) 1_800L else 450L
    return map { SeriesPoint(Instant.parse(it.bucketStart).plusSeconds(half), it.mean, it.min, it.max) }
}

internal fun GlucoseSeriesDto.toPoints(): List<SeriesPoint> = items.toPoints(resolution)

/** For the calculations that ask for readings (typical day, chart): one per point, with its mean. */
internal fun GlucoseSeriesDto.toReadings(): List<GlucoseReading> =
    toPoints().mapIndexed { i, p -> GlucoseReading(i.toLong(), p.at, p.mean, Trend.Unknown, ReadingSource.Sensor) }

// ---------- caregiver ----------

/** People go by their first name; two who share it keep the whole name, so nobody is taken for someone else. */
internal fun List<FollowedPatientDto>.toFollowed(): List<FollowedPerson> {
    fun first(name: String) = name.trim().substringBefore(' ')
    val same = groupingBy { first(it.fullName).lowercase() }.eachCount()
    return map {
        FollowedPerson(
            id = it.patientId,
            linkId = it.linkId,
            shortName = if (same.getValue(first(it.fullName).lowercase()) > 1) it.fullName else first(it.fullName),
            fullName = it.fullName,
            permission = CarePermission.from(it.permissionLevel),
            latest = it.latestGlucose?.toLastValue(),
            series = it.recentSeries.orEmpty().toPoints(EVERY_15_MINUTES),
            pending = it.pendingAlerts,
            pendingCritical = it.pendingCriticalAlerts,
            fromDexcom = it.connectedAccount == "dexcom",
        )
    }
}

internal fun CaregivingAlertDto.toFollowedAlert() = FollowedAlert(patientId, patientFullName, alert.toAlert(own = false))

/** The API brings the meals of whole days: only what was eaten in its range stays. */
internal fun PatientDashboardDto.toDay(zone: ZoneId): FollowedDay {
    val start = Instant.parse(from)
    val end = Instant.parse(to)
    val shared = meals != null || insulinLogs != null || activities != null
    val records = meals.orEmpty().filter { it.status == "eaten" }.mapNotNull { meal ->
        val items = meal.toDiaryItems(zone)
        items.firstOrNull()?.at?.let { DayRecord.Meal(it, slotOf(meal.mealType), items) }
    } + insulinLogs.orEmpty().map { it.toDose() }.map { DayRecord.Insulin(it.at, it) } +
        activities.orEmpty().map { it.toActivity() }.map { DayRecord.Activity(it.startedAt, it) }
    return FollowedDay(
        name = fullName,
        permission = CarePermission.from(permissionLevel),
        thresholds = limits?.let { Thresholds(it.targetMin, it.targetMax, it.criticalLow, it.criticalHigh) },
        latest = latestGlucose?.toLastValue(),
        series = glucoseSeries?.toPoints().orEmpty(),
        heartRate = latestHeartRate?.let { HeartRate(it.bpm, Instant.parse(it.measuredAt)) },
        prediction = latestPrediction?.toPrediction(),
        alerts = alerts.map { it.toAlert(own = false) }.sortedByDescending { it.triggeredAt },
        records = if (shared) records.filter { !it.at.isBefore(start) && !it.at.isAfter(end) }.sortedByDescending { it.at } else null,
    )
}

private fun kindOf(api: String) = InviteKind.entries.firstOrNull { it.api == api } ?: InviteKind.Caregiver

internal fun AcceptedInviteDto.toJoined() = JoinedPatient(patientId, patientFullName, kindOf(inviteType), permissionLevel?.let(CarePermission::from))

// ---------- the patient's side ----------

internal fun CareInviteDto.toInvite() = CareInvite(
    id = id,
    kind = kindOf(inviteType),
    code = code,
    permission = permissionLevel?.let(CarePermission::from),
    relation = relationName(relationship.orEmpty()),
    expiresAt = Instant.parse(expiresAt),
)

/** The API names plans and specialties in Portuguese only; a code that is not here keeps the name it came with. */
private val ENGLISH_NAMES = mapOf(
    "free" to "Free plan", "company" to "Company plan", "premium_individual" to "Premium individual plan", "premium_family" to "Premium family plan",
    "endocrinology" to "Endocrinology and nutrition", "general_practice" to "General practice", "diabetes_nursing" to "Diabetes nursing", "clinical_nutrition" to "Clinical nutrition",
)

private fun named(code: String?, fromApi: String) = tr(fromApi, ENGLISH_NAMES[code] ?: fromApi)

/** The API also brings who had access before: only who has it now is shown. */
internal fun CareTeamDto.toTeam() = CareTeam(
    caregivers = caregivers.filter { it.status == "active" }.map { Caregiver(it.id, it.fullName, relationName(it.relationship.orEmpty()), CarePermission.from(it.permissionLevel)) },
    clinicians = clinicians.filter { it.status == "active" }.map { CareClinician(it.id, it.fullName, named(it.specialty, it.specialtyLabel), it.institution, LocalDate.parse(it.startDate)) },
)

internal fun EmergencyContactDto.toContact() = EmergencyContact(fullName, relationName(relationship.orEmpty()), phone, id, notifyBySms)

internal fun LicenseDto.toSubscription(zone: ZoneId): Subscription {
    val from = when (source) {
        "company" -> PlanSource.Company
        "subscription" -> PlanSource.Subscription
        else -> PlanSource.Free
    }
    return Subscription(
        planName = named(if (from == PlanSource.Subscription) subscription?.planCode else source, planLabel),
        sponsor = company?.companyName,
        sponsorActive = company?.active == true,
        // The plan in force; a company licence that no longer counts is told apart by its own date.
        active = from != PlanSource.Subscription || subscription?.status == "active",
        source = from,
        endsOn = when (from) {
            PlanSource.Subscription -> subscription?.endAt?.let { Instant.parse(it).atZone(zone).toLocalDate() }
            else -> company?.contractEndDate?.let(LocalDate::parse)
        },
    )
}

// ---------- health professional ----------

internal fun ClinicianPatientDto.toSummary() = PatientSummary(
    id = patientId,
    name = fullName,
    age = age,
    diabetesType = DiabetesType.from(diabetesType),
    latest = latestGlucose?.toLastValue(),
    timeInRangePct = timeInRange?.roundToInt(),
    belowPct = timeBelowRange?.roundToInt(),
    pending = pendingAlerts,
    criticalWeek = criticalAlerts7d,
)

internal fun ClinicalRecordDto.toFile(from: LocalDate, to: LocalDate, zone: ZoneId) = PatientFile(
    from = from,
    to = to,
    stats = stats.toStats(),
    gmi = stats.gmi,
    cvPct = stats.variation?.roundToInt(),
    typicalDay = typicalDay(glucoseSeries.toReadings(), zone),
    therapy = Therapy.from(profile.currentTherapy),
)

/** One day of the record: the API brings the meals of every day it touches. */
internal fun ClinicalRecordDto.toDiaryDay(date: LocalDate, zone: ZoneId) = diaryDayOf(
    date, meals.filter { it.mealDate == date.toString() && it.status == "eaten" }, insulinLogs.map { it.toDose() }, activities.map { it.toActivity() }, zone,
)

internal fun diaryDayOf(
    date: LocalDate, meals: List<MealDto>, insulin: List<com.voltikhealth.app.domain.InsulinDose>, activities: List<com.voltikhealth.app.domain.ActivityEntry>, zone: ZoneId,
) = DiaryDay(date, meals.groupBy { slotOf(it.mealType) }.mapValues { (_, list) -> list.flatMap { it.toDiaryItems(zone) } }, insulin, activities)

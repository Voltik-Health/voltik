package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.ActivityDto
import com.voltikhealth.app.data.api.AlertDto
import com.voltikhealth.app.data.api.ClinicalReportDto
import com.voltikhealth.app.data.api.InsulinLogDto
import com.voltikhealth.app.data.api.MealDto
import com.voltikhealth.app.data.api.DeviceDto
import com.voltikhealth.app.data.api.GlucosePredictionDto
import com.voltikhealth.app.data.api.GlucoseReadingDto
import com.voltikhealth.app.data.api.MeDto
import com.voltikhealth.app.data.api.PatientDto
import com.voltikhealth.app.domain.ActivityEntry
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.InsulinDose
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.User
import java.time.Instant
import java.time.LocalDate

// From the API's JSON (snake_case strings) to the app's types. Unknown enum values
// become Unknown instead of crashing, so a newer API never breaks an older app.

internal fun MeDto.toUser() = User(
    id = id,
    fullName = fullName,
    email = email,
    photoUrl = profilePhotoUrl,
    profileTypes = profileTypes.map {
        when (it) {
            "patient" -> ProfileType.Patient
            "caregiver" -> ProfileType.Caregiver
            "health_professional" -> ProfileType.HealthProfessional
            "company_manager" -> ProfileType.CompanyManager
            "admin" -> ProfileType.Admin
            else -> ProfileType.Unknown
        }
    }.toSet(),
)

internal fun PatientDto.toPatient() = Patient(
    birthDate = LocalDate.parse(birthDate),
    diabetesType = DiabetesType.from(diabetesType),
    therapy = Therapy.from(currentTherapy),
    occupation = occupation,
    thresholds = Thresholds(targetMin, targetMax, criticalLow, criticalHigh),
)

internal fun GlucoseReadingDto.toReading() = GlucoseReading(
    id = id,
    measuredAt = Instant.parse(measuredAt),
    valueMgDl = valueMgDl,
    trend = when (trend) {
        "rising_fast" -> Trend.RisingFast
        "rising" -> Trend.Rising
        "stable" -> Trend.Stable
        "falling" -> Trend.Falling
        "falling_fast" -> Trend.FallingFast
        else -> Trend.Unknown
    },
    source = when (source) {
        "cgm_sensor" -> ReadingSource.Sensor
        "manual_fingerstick" -> ReadingSource.Fingerstick
        else -> ReadingSource.HealthSync
    },
)

internal fun GlucosePredictionDto.toPrediction() = Prediction(
    valueMgDl = predictedMgDl,
    minutesAhead = horizonMinutes,
    ciLowMgDl = ciLowMgDl,
    ciHighMgDl = ciHighMgDl,
    // An unknown or missing value shows the numbers without advice.
    predictedRisk = predictedRisk ?: "unknown",
    basedOnAt = Instant.parse(basedOnMeasuredAt),
    createdAt = Instant.parse(createdAt),
)

internal fun AlertDto.toAlert() = Alert(
    id = id,
    type = alertType,
    severity = when (severity) {
        "critical" -> AlertSeverity.Critical
        "warning" -> AlertSeverity.Warning
        else -> AlertSeverity.Info
    },
    title = title,
    message = message,
    suggestedAction = suggestedAction,
    triggeredAt = Instant.parse(triggeredAt),
    pending = ackStatus == "pending",
)

internal fun DeviceDto.toDevice() = Device(
    id = id,
    kind = when (deviceType) {
        "cgm_sensor" -> DeviceKind.CgmSensor
        "smartwatch" -> DeviceKind.Smartwatch
        "smartband" -> DeviceKind.Smartband
        "glucometer" -> DeviceKind.Glucometer
        else -> DeviceKind.Unknown
    },
    model = brandModel,
    status = when (connectionStatus) {
        "active" -> DeviceStatus.Active
        "disconnected" -> DeviceStatus.Disconnected
        "warming_up" -> DeviceStatus.WarmingUp
        "expired" -> DeviceStatus.Expired
        "replaced" -> DeviceStatus.Replaced
        else -> DeviceStatus.Unknown
    },
    batteryPercent = batteryPercent,
    lastSyncedAt = lastSyncedAt?.let(Instant::parse),
    sensorExpiresAt = sensorExpiresAt?.let(Instant::parse),
    serial = serialOrMac,
)

internal fun Alert.toAlertItem() = AlertItem(
    whenLabel = null,
    title = title,
    detail = message,
    level = when {
        severity == AlertSeverity.Critical -> AlertLevel.Risk
        type.contains("disconnect") || type.contains("stale") || type.contains("offline") -> AlertLevel.Plain
        else -> AlertLevel.Warn
    },
    at = triggeredAt,
)

/** The API's seven meal types fold into the diary's five sections. */
internal fun slotOf(mealType: String): MealSlot = when (mealType) {
    "breakfast" -> MealSlot.Breakfast
    "lunch" -> MealSlot.Lunch
    "afternoon_snack" -> MealSlot.Snack
    "dinner" -> MealSlot.Dinner
    else -> MealSlot.Other
}

internal fun apiMealType(slot: MealSlot): String = when (slot) {
    MealSlot.Breakfast -> "breakfast"
    MealSlot.Lunch -> "lunch"
    MealSlot.Snack -> "afternoon_snack"
    MealSlot.Dinner -> "dinner"
    MealSlot.Other -> "other"
}

/**
 * Each item of a meal becomes a diary line. The id is the meal's: "Comi isto"
 * confirms the whole planned meal (POST /v1/me/meals/{id}/eaten).
 */
internal fun MealDto.toDiaryItems(): List<DiaryItem> {
    val eaten = status == "eaten"
    if (items.isEmpty()) return listOf(DiaryItem(id, "Refeição", 1.0, "dose", totalCarbsG, eaten))
    return items.filter { it.isEaten || !eaten }.map {
        DiaryItem(id, it.foodName, it.servingQuantity, it.servingDescription, it.carbsG, eaten)
    }
}

internal fun InsulinLogDto.toDose() = InsulinDose(
    id = id,
    at = Instant.parse(administeredAt),
    units = doseUnits,
    kind = if (insulinType == "basal") InsulinKind.Long else InsulinKind.Rapid,
)

internal val Intensity.api: String get() = when (this) {
    Intensity.Light -> "light"
    Intensity.Moderate -> "moderate"
    Intensity.Vigorous -> "vigorous"
}

internal fun ActivityDto.toActivity() = ActivityEntry(
    id = id,
    name = name,
    startedAt = Instant.parse(startedAt),
    minutes = durationMinutes,
    intensity = when (intensity) {
        "light" -> Intensity.Light
        "vigorous" -> Intensity.Vigorous
        else -> Intensity.Moderate
    },
)

private val MON = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
private val MONL = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")

/** "Semana de 16 a 22 nov", "Mês de outubro": the API's reports are in Portuguese. */
internal fun reportTitle(periodType: String, start: LocalDate, end: LocalDate): String = when {
    periodType == "month" || periodType == "monthly" -> "Mês de ${MONL[start.monthValue - 1]}"
    periodType == "day" -> "${start.dayOfMonth} ${MON[start.monthValue - 1]}"
    periodType == "custom" && start.month == end.month -> "${start.dayOfMonth} a ${end.dayOfMonth} ${MON[end.monthValue - 1]}"
    periodType == "custom" -> "${start.dayOfMonth} ${MON[start.monthValue - 1]} a ${end.dayOfMonth} ${MON[end.monthValue - 1]}"
    start.month == end.month -> "Semana de ${start.dayOfMonth} a ${end.dayOfMonth} ${MON[end.monthValue - 1]}"
    else -> "Semana de ${start.dayOfMonth} ${MON[start.monthValue - 1]} a ${end.dayOfMonth} ${MON[end.monthValue - 1]}"
}

internal fun ClinicalReportDto.toReport(): Report {
    val tir = timeInRange.toInt()
    val stats = PeriodStats(tir, mean, hypoEpisodes, hyperEpisodes)
    val gmiText = gmi?.let { "; GMI estimado ${"%.1f".format(java.util.Locale.ROOT, it).replace('.', ',')}%" } ?: ""
    return Report(
        id = id,
        title = reportTitle(periodType, LocalDate.parse(startDate), LocalDate.parse(endDate)),
        stats = stats,
        simple = listOfNotNull(irisSummary, workImpact).ifEmpty { listOf("Esteve **$tir% do tempo** dentro do seu intervalo.") },
        technical = listOfNotNull(
            "TIR 70–180 mg/dL: $tir% (TBR: ${timeBelowRange.toInt()}%; TAR: ${timeAboveRange.toInt()}%). Glicemia média $mean mg/dL$gmiText.",
            "$hypoEpisodes episódios de hipoglicemia e $hyperEpisodes de hiperglicemia no período.",
            workImpact,
        ),
        lowCoverage = lowCoverage,
    )
}

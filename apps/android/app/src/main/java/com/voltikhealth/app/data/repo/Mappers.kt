package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.ActivityDto
import com.voltikhealth.app.data.api.AlertDto
import com.voltikhealth.app.data.api.ClinicalReportDto
import com.voltikhealth.app.data.api.DeviceDto
import com.voltikhealth.app.data.api.GlucosePredictionDto
import com.voltikhealth.app.data.api.GlucoseReadingDto
import com.voltikhealth.app.data.api.GlucoseStatsDto
import com.voltikhealth.app.data.api.InsulinLogDto
import com.voltikhealth.app.data.api.MeDto
import com.voltikhealth.app.data.api.MealDto
import com.voltikhealth.app.data.api.PatientDto
import com.voltikhealth.app.domain.ActivityEntry
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.InsulinDose
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.User
import com.voltikhealth.app.domain.shareText
import com.voltikhealth.app.domain.tr
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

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
    phone = phone,
)

internal fun PatientDto.toPatient() = Patient(
    birthDate = LocalDate.parse(birthDate),
    diabetesType = DiabetesType.from(diabetesType),
    therapy = Therapy.from(currentTherapy),
    occupation = occupation,
    thresholds = Thresholds(targetMin, targetMax, criticalLow, criticalHigh),
    gender = com.voltikhealth.app.domain.Gender.from(gender),
    weightKg = weightKg,
    heightCm = heightCm,
    id = id,
)

internal fun trendOf(api: String): Trend = when (api) {
    "rising_fast" -> Trend.RisingFast
    "rising" -> Trend.Rising
    "stable" -> Trend.Stable
    "falling" -> Trend.Falling
    "falling_fast" -> Trend.FallingFast
    else -> Trend.Unknown
}

internal fun GlucoseReadingDto.toReading() = GlucoseReading(
    id = id,
    measuredAt = Instant.parse(measuredAt),
    valueMgDl = valueMgDl,
    trend = trendOf(trend),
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

/**
 * The API writes its alerts in Portuguese only. In English the app says the same in its
 * own words, from the kind of alert, so the two languages never mix on screen.
 */
fun alertTitle(type: String, fromApi: String): String = if (!AppLanguage.english) fromApi else when (type) {
    "critical_low" -> "Very low glucose"
    "predicted_low" -> "Risk of low glucose"
    "critical_high" -> "Very high glucose"
    "predicted_high" -> "Risk of high glucose"
    "sensor_disconnected" -> if (DEXCOM in fromApi) "Dexcom account disconnected" else "Sensor disconnected"
    "sensor_expiring" -> "Sensor about to expire"
    else -> "Voltik alert"
}

/** The glucose that an alert talks about. The hour of a late reading comes before it, and is not it. */
fun glucoseIn(message: String): Int? = Regex("""\d{2,3}(?=(?:\s|\u00A0)*mg/dL)""").find(message)?.value?.toInt()

/** [own]: about the person reading it. A caregiver must never read "your glucose" about someone else. */
fun alertMessage(type: String, fromApi: String, own: Boolean = true): String {
    if (!AppLanguage.english) return fromApi
    val whose = if (own) "Your glucose" else "Glucose"
    val range = if (own) "your range" else "range"
    val value = glucoseIn(fromApi)
    // A reading that arrived late: the API says when it was ("Às 14:05 a glicemia esteve em 52 mg/dL.").
    val late = Regex("""^Às (\d{2}:\d{2}) """).find(fromApi)?.groupValues?.get(1)
    val lateWord = { word: String -> late?.let { "At $it ${whose.replaceFirstChar { c -> c.lowercase() }} was very $word." } }
    val current = if (value == null) null else if (late != null) "At $late ${whose.replaceFirstChar { it.lowercase() }} was $value mg/dL." else "$whose is $value mg/dL."
    return when (type) {
        "critical_low" -> current ?: lateWord("low") ?: "$whose is very low."
        "predicted_low" -> if (value != null) "The experimental forecast for the next 30 minutes is about $value mg/dL." else "$whose may drop below $range in the next 30 minutes."
        "critical_high" -> current ?: lateWord("high") ?: "$whose is very high."
        "predicted_high" -> "$whose may rise above $range in the next 30 minutes."
        "sensor_disconnected" -> if (DEXCOM in fromApi) "Dexcom stopped giving the readings to Voltik. " + (if (own) "Open Devices and sign in to your account again." else "Only the person with the account can connect it again.") else "There are no new readings from the sensor."
        "sensor_expiring" -> "The sensor is about to expire. Keep a new one at hand."
        else -> "Open Voltik to see what happened."
    }
}

/** An alert about the account says its name. The others are about a sensor near the phone. */
private const val DEXCOM = "Dexcom"

private fun alertAction(type: String): String? = when (type) {
    "critical_low", "predicted_low" -> "Check with a finger-prick and follow the plan for lows agreed with your doctor."
    "critical_high", "predicted_high" -> "Check with a finger-prick and follow the plan agreed with your doctor."
    "sensor_disconnected" -> "Bring the phone close to the sensor."
    else -> null
}

internal fun AlertDto.toAlert(own: Boolean = true) = Alert(
    id = id,
    type = alertType,
    severity = when (severity) {
        "critical" -> AlertSeverity.Critical
        "warning" -> AlertSeverity.Warning
        else -> AlertSeverity.Info
    },
    title = alertTitle(alertType, title),
    message = alertMessage(alertType, message, own),
    suggestedAction = if (AppLanguage.english && suggestedAction != null) alertAction(alertType) else suggestedAction,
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
    startedAt = firstReadingAt?.let(Instant::parse),
    serial = serialOrMac,
    fromDexcom = connectedAccount == "dexcom",
)

internal fun Alert.toAlertItem() = AlertItem(
    whenLabel = null,
    title = title,
    detail = message,
    level = when {
        severity == AlertSeverity.Critical -> AlertLevel.Risk
        type.startsWith("sensor") -> AlertLevel.Plain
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
internal fun MealDto.toDiaryItems(zone: ZoneId = ZoneId.systemDefault()): List<DiaryItem> {
    val eaten = status == "eaten"
    val at = eatenAt?.let(Instant::parse)
        ?: plannedTime?.let { t -> runCatching { LocalDate.parse(mealDate).atTime(LocalTime.parse(t.take(5))).atZone(zone).toInstant() }.getOrNull() }
    // Only carbohydrates: the quantity is the grams. A dish of the person's own has its name in the notes.
    if (items.isEmpty()) return listOf(DiaryItem(id, notes?.takeIf { it.isNotBlank() } ?: tr("Refeição", "Meal"), totalCarbsG, "g", totalCarbsG, eaten, at))
    return items.filter { it.isEaten || !eaten }.map {
        DiaryItem(id, it.foodName, it.servingQuantity, it.servingDescription, it.carbsG, eaten, at, it.id, it.servingId)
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

private fun day(d: LocalDate): String = DateTimeFormatter.ofPattern("d MMM", if (AppLanguage.english) Locale.UK else Locale.forLanguageTag("pt-PT")).format(d).replace(".", "")
private fun month(d: LocalDate): String = d.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, if (AppLanguage.english) Locale.UK else Locale.forLanguageTag("pt-PT"))

/** "Semana de 16 a 22 nov" / "Week of 16 to 22 Nov", "Mês de outubro" / "October". */
internal fun reportTitle(periodType: String, start: LocalDate, end: LocalDate): String {
    val range = (if (start.month == end.month) "${start.dayOfMonth}" else day(start)) + tr(" a ", " to ") + day(end)
    return when (periodType) {
        "month", "monthly" -> tr("Mês de ${month(start)}", month(start))
        "day" -> day(start)
        "custom" -> range
        else -> tr("Semana de $range", "Week of $range")
    }
}

/** The server's shares as whole numbers that add up to 100: in range and below are its own, above is the rest. */
private fun figures(within: Double, below: Double, below54: Double?, above250: Double?, mean: Int, lows: Int, highs: Int, coverage: Double?): PeriodStats {
    val low = below.roundToInt().coerceIn(0, 100)
    val tir = within.roundToInt().coerceIn(0, 100 - low)
    val high = 100 - tir - low
    return PeriodStats(tir, mean, lows, highs, low, high, below54?.roundToInt()?.coerceAtMost(low), above250?.roundToInt()?.coerceAtMost(high), coverage?.roundToInt())
}

/** Null without readings. */
internal fun GlucoseStatsDto.toStats(): PeriodStats? {
    val within = timeInRange; val average = mean
    if (readingsCount == 0 || within == null || average == null) return null
    return figures(within, timeBelowRange ?: 0.0, timeBelow54, timeAbove250, average, hypoEpisodes, hyperEpisodes, coveragePercent)
}

/** [own]: read by the patient. */
internal fun ClinicalReportDto.toReport(own: Boolean = true): Report {
    val stats = figures(timeInRange, timeBelowRange, timeBelow54, timeAbove250, mean, hypoEpisodes, hyperEpisodes, coveragePercent)
    val tir = stats.timeInRangePct
    val gmiText = gmi?.let {
        val n = "%.1f".format(Locale.ROOT, it)
        tr("; GMI estimado ${n.replace('.', ',')}%", "; estimated GMI $n%")
    } ?: ""
    val variationText = variation?.let { "; CV ${it.roundToInt()}%" } ?: ""
    val veryLow = stats.veryLowPct?.let { " (<54: $it%)" } ?: ""
    val veryHigh = stats.veryHighPct?.let { " (>250: $it%)" } ?: ""
    return Report(
        id = id,
        title = reportTitle(periodType, LocalDate.parse(startDate), LocalDate.parse(endDate)),
        stats = stats,
        simple = listOfNotNull(irisSummary, workImpact).ifEmpty {
            listOf(if (own) tr("Esteve **$tir% do tempo** dentro do seu intervalo.", "You were in range **$tir% of the time**.") else tr("**$tir% do tempo** no intervalo.", "In range **$tir% of the time**."))
        },
        technical = listOfNotNull(
            "TIR 70–180 mg/dL: $tir%; TBR <70: ${shareText(stats.belowPct ?: 0, hypoEpisodes)}$veryLow; TAR >180: ${shareText(stats.abovePct ?: 0, hyperEpisodes)}$veryHigh.",
            tr("Glicemia média", "Mean glucose") + " $mean mg/dL$gmiText$variationText.",
            tr("$hypoEpisodes episódios de hipoglicemia e $hyperEpisodes de hiperglicemia no período.", "$hypoEpisodes hypoglycaemia and $hyperEpisodes hyperglycaemia episodes in the period."),
            workImpact,
        ),
        lowCoverage = lowCoverage,
        from = LocalDate.parse(startDate), to = LocalDate.parse(endDate),
        irisMissing = own && irisSummary == null, // only the patient can ask for it
    )
}

package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AlertDto
import com.voltikhealth.app.data.api.DeviceDto
import com.voltikhealth.app.data.api.GlucoseReadingDto
import com.voltikhealth.app.data.api.MeDto
import com.voltikhealth.app.data.api.PatientDto
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.Patient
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
)

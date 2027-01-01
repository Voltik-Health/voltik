package com.voltikhealth.app.domain

import java.time.Instant
import java.time.LocalDate

// What the screens work with. The API's JSON (data/api/ApiModels.kt) is turned into
// these types by the repositories, so a change in the wire format stays in one place.

enum class ProfileType { Patient, Caregiver, HealthProfessional, CompanyManager, Admin, Unknown }

data class User(
    val id: String,
    val fullName: String,
    val email: String?,
    val photoUrl: String?,
    val profileTypes: Set<ProfileType>,
    /** E.164, "+351912345678". */
    val phone: String? = null,
) {
    val firstName: String get() = fullName.trim().substringBefore(' ').ifBlank { fullName }

    /** What the app opens as for this account, the person's own values first (UC007). It gives no access: the server checks every request. */
    val roles: List<Role> get() = listOfNotNull(
        Role.Patient.takeIf { ProfileType.Patient in profileTypes },
        Role.Caregiver.takeIf { ProfileType.Caregiver in profileTypes },
        Role.Professional.takeIf { ProfileType.HealthProfessional in profileTypes },
    )
}

enum class Gender(val api: String) {
    Female("female"), Male("male"), Other("other"), Undisclosed("undisclosed");
    companion object { fun from(api: String?) = entries.firstOrNull { it.api == api } }
}

enum class DiabetesType(val api: String) {
    Type1("type_1"), Type2("type_2"), Gestational("gestational"), Lada("lada"), Mody("mody");
    companion object { fun from(api: String?) = entries.firstOrNull { it.api == api } }
}

enum class Therapy(val api: String) {
    MultipleDailyInjections("multiple_daily_injections"),
    InsulinPump("insulin_pump"),
    OralMedication("oral_medication"),
    DietOnly("diet_only");
    companion object { fun from(api: String?) = entries.firstOrNull { it.api == api } }
}

/** The patient's limits, in mg/dL. The API keeps criticalLow < targetMin < targetMax < criticalHigh. */
data class Thresholds(
    val targetMin: Int = Clinical.DEFAULT_TARGET_MIN,
    val targetMax: Int = Clinical.DEFAULT_TARGET_MAX,
    val criticalLow: Int = Clinical.CRITICAL_LOW,
    val criticalHigh: Int = Clinical.CRITICAL_HIGH,
)

data class Patient(
    val birthDate: LocalDate,
    val diabetesType: DiabetesType?,
    val therapy: Therapy?,
    val occupation: String?,
    val thresholds: Thresholds,
    val gender: Gender? = null,
    val weightKg: Double? = null,
    val heightCm: Int? = null,
    /** The patient profile's id, which is not the user's: it tells whose alert a push is about. Empty in the example data. */
    val id: String = "",
)

/** Filled in during onboarding. */
data class NewPatient(
    val birthDate: LocalDate,
    val diabetesType: DiabetesType,
    val therapy: Therapy?,
    val occupation: String?,
    /** The target range agreed with the doctor; 70–180 unless changed. */
    val targetMin: Int = Clinical.DEFAULT_TARGET_MIN,
    val targetMax: Int = Clinical.DEFAULT_TARGET_MAX,
)

/** components.md: seven directions; the API sends five (no "slow" ones) or unknown. */
enum class Trend { RisingFast, Rising, RisingSlow, Stable, FallingSlow, Falling, FallingFast, Unknown }

enum class ReadingSource { Sensor, Fingerstick, HealthSync }

data class GlucoseReading(
    val id: Long,
    val measuredAt: Instant,
    val valueMgDl: Int,
    val trend: Trend,
    val source: ReadingSource,
)

enum class AlertSeverity { Info, Warning, Critical }

data class Alert(
    val id: String,
    val type: String,
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val suggestedAction: String?,
    val triggeredAt: Instant,
    val pending: Boolean,
)

enum class DeviceKind { CgmSensor, Smartwatch, Smartband, Glucometer, Unknown }
enum class DeviceStatus { Active, Disconnected, WarmingUp, Expired, Replaced, Unknown }

data class Device(
    val id: String,
    val kind: DeviceKind,
    val model: String,
    val status: DeviceStatus,
    val batteryPercent: Int?,
    val lastSyncedAt: Instant?,
    val sensorExpiresAt: Instant?,
    /** When the first reading of this sensor arrived. */
    val startedAt: Instant? = null,
    val serial: String? = null,
    /**
     * Its values come from the person's Dexcom account, hours late, and not from a sensor near the
     * phone. [DeviceStatus.Disconnected] then means that they have to sign in at Dexcom again.
     */
    val fromDexcom: Boolean = false,
)

/** What the Dexcom page brought back. Without a [code], the person said no. */
data class DexcomAnswer(val code: String?, val state: String?)

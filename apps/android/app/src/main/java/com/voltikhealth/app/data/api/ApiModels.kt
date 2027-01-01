package com.voltikhealth.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// JSON bodies of the Voltik API, named and shaped as in api/openapi.yaml
// (components.schemas). Unknown fields are ignored (see ApiClient), so the API can
// add fields without breaking older versions of the app.

@Serializable
data class GoogleSignInRequest(@SerialName("id_token") val idToken: String)

@Serializable
data class MicrosoftSignInRequest(@SerialName("id_token") val idToken: String)

@Serializable
data class SessionDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("token_type") val tokenType: String,
    @SerialName("expires_at") val expiresAt: String,
    val user: MeDto,
)

@Serializable
data class MeDto(
    val id: String,
    val email: String? = null,
    @SerialName("full_name") val fullName: String,
    val phone: String? = null,
    @SerialName("profile_photo_url") val profilePhotoUrl: String? = null,
    @SerialName("account_status") val accountStatus: String,
    @SerialName("profile_types") val profileTypes: List<String> = emptyList(),
)

@Serializable
data class ConsentAcceptanceDto(
    @SerialName("consent_type") val consentType: String,
    @SerialName("document_version") val documentVersion: String,
)

@Serializable
data class PatientCreateDto(
    @SerialName("birth_date") val birthDate: String,
    @SerialName("diabetes_type") val diabetesType: String,
    @SerialName("current_therapy") val currentTherapy: String? = null,
    val occupation: String? = null,
    @SerialName("target_min_mg_dl") val targetMin: Int? = null,
    @SerialName("target_max_mg_dl") val targetMax: Int? = null,
    val consents: List<ConsentAcceptanceDto>,
)

@Serializable
data class PatientDto(
    val id: String,
    @SerialName("birth_date") val birthDate: String,
    val occupation: String? = null,
    @SerialName("diabetes_type") val diabetesType: String,
    @SerialName("current_therapy") val currentTherapy: String? = null,
    @SerialName("target_min_mg_dl") val targetMin: Int,
    @SerialName("target_max_mg_dl") val targetMax: Int,
    @SerialName("critical_low_mg_dl") val criticalLow: Int,
    @SerialName("critical_high_mg_dl") val criticalHigh: Int,
    val gender: String? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    @SerialName("height_cm") val heightCm: Int? = null,
)

@Serializable
data class GlucoseReadingDto(
    val id: Long,
    @SerialName("measured_at") val measuredAt: String,
    @SerialName("value_mg_dl") val valueMgDl: Int,
    val trend: String = "unknown",
    val source: String,
)

@Serializable
data class GlucoseReadingPageDto(
    val items: List<GlucoseReadingDto>,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class GlucoseReadingInputDto(
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("measured_at") val measuredAt: String,
    @SerialName("value_mg_dl") val valueMgDl: Int,
    val source: String,
)

@Serializable
data class GlucoseReadingBatchDto(val readings: List<GlucoseReadingInputDto>)

@Serializable
data class RejectedItemDto(val index: Int, val code: String, val message: String? = null)

@Serializable
data class BatchResultDto(val inserted: Int, val duplicates: Int, val rejected: List<RejectedItemDto> = emptyList())

@Serializable
data class AlertDto(
    val id: String,
    @SerialName("alert_type") val alertType: String,
    val severity: String,
    val title: String,
    val message: String,
    @SerialName("iris_suggested_action") val suggestedAction: String? = null,
    @SerialName("triggered_at") val triggeredAt: String,
    @SerialName("ack_status") val ackStatus: String,
)

@Serializable
data class AlertPageDto(val items: List<AlertDto>, @SerialName("next_cursor") val nextCursor: String? = null)

@Serializable
data class DeviceDto(
    val id: String,
    @SerialName("device_type") val deviceType: String,
    @SerialName("brand_model") val brandModel: String,
    @SerialName("connection_status") val connectionStatus: String,
    @SerialName("serial_or_mac") val serialOrMac: String? = null,
    @SerialName("battery_percent") val batteryPercent: Int? = null,
    @SerialName("sensor_expires_at") val sensorExpiresAt: String? = null,
    @SerialName("first_reading_at") val firstReadingAt: String? = null,
    @SerialName("last_synced_at") val lastSyncedAt: String? = null,
    @SerialName("connected_account") val connectedAccount: String? = null,
)

@Serializable
data class DexcomAuthorizationDto(@SerialName("authorization_url") val authorizationUrl: String)

@Serializable
data class DexcomConnectionDto(val code: String, val state: String)

@Serializable
data class DeviceCreateDto(
    @SerialName("device_type") val deviceType: String,
    @SerialName("brand_model") val brandModel: String,
    @SerialName("serial_or_mac") val serialOrMac: String,
)

@Serializable
data class HeartRateInputDto(
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("measured_at") val measuredAt: String,
    val bpm: Int,
    @SerialName("device_id") val deviceId: String,
)

/** What is null is not sent, and the API leaves it as it was. */
@Serializable
data class DeviceStatusUpdateDto(
    @SerialName("connection_status") val connectionStatus: String? = null,
    @SerialName("battery_percent") val batteryPercent: Int? = null,
    @SerialName("last_reading_at") val lastReadingAt: String? = null,
)

@Serializable
data class HeartRateDto(@SerialName("measured_at") val measuredAt: String, val bpm: Int)

@Serializable
data class HeartRateBatchDto(val samples: List<HeartRateInputDto>)

@Serializable
data class DeviceListDto(val items: List<DeviceDto>)

@Serializable
data class PushTokenRegistrationDto(val platform: String, @SerialName("push_token") val pushToken: String)

@Serializable
data class PushTokenDto(val id: String, val platform: String, @SerialName("is_active") val isActive: Boolean)

@Serializable
data class ErrorDetailDto(val field: String, val issue: String)

@Serializable
data class ErrorDto(val code: String, val message: String, val details: List<ErrorDetailDto> = emptyList())

// ---------- DVT-79: patient update, stats, diary, reports ----------

@Serializable
data class PatientUpdateDto(
    @SerialName("target_min_mg_dl") val targetMin: Int? = null,
    @SerialName("target_max_mg_dl") val targetMax: Int? = null,
)

@Serializable
data class GlucoseStatsDto(
    @SerialName("readings_count") val readingsCount: Int,
    @SerialName("coverage_percent") val coveragePercent: Double,
    @SerialName("time_in_range_percent") val timeInRange: Double? = null,
    @SerialName("time_below_range_percent") val timeBelowRange: Double? = null,
    @SerialName("time_below_54_percent") val timeBelow54: Double? = null,
    @SerialName("time_above_250_percent") val timeAbove250: Double? = null,
    @SerialName("mean_glucose_mg_dl") val mean: Int? = null,
    @SerialName("coefficient_of_variation_percent") val variation: Double? = null,
    @SerialName("gmi_percent") val gmi: Double? = null,
    @SerialName("hypo_episodes") val hypoEpisodes: Int = 0,
    @SerialName("hyper_episodes") val hyperEpisodes: Int = 0,
)

@Serializable
data class FoodServingDto(
    val id: String,
    @SerialName("serving_description") val description: String,
    @SerialName("carbs_g") val carbsG: Double,
)

@Serializable
data class FoodDto(
    val id: String,
    @SerialName("food_name") val name: String,
    val brand: String? = null,
    val servings: List<FoodServingDto> = emptyList(),
)

@Serializable
data class FoodListDto(val items: List<FoodDto>)

@Serializable
data class MealItemDto(
    val id: String,
    @SerialName("food_name") val foodName: String,
    @SerialName("serving_description") val servingDescription: String,
    @SerialName("serving_quantity") val servingQuantity: Double,
    @SerialName("carbs_g") val carbsG: Double,
    @SerialName("is_eaten") val isEaten: Boolean = true,
    @SerialName("food_id") val foodId: String? = null,
    @SerialName("serving_id") val servingId: String? = null,
)

@Serializable
data class MealDto(
    val id: String,
    @SerialName("meal_type") val mealType: String,
    @SerialName("meal_date") val mealDate: String,
    val status: String,
    @SerialName("total_carbs_g") val totalCarbsG: Double = 0.0,
    @SerialName("eaten_at") val eatenAt: String? = null,
    @SerialName("planned_time") val plannedTime: String? = null,
    val notes: String? = null,
    val items: List<MealItemDto> = emptyList(),
)

@Serializable
data class MealListDto(val items: List<MealDto>)

@Serializable
data class MealItemInputDto(
    @SerialName("serving_id") val servingId: String,
    @SerialName("serving_quantity") val servingQuantity: Double,
    /** Only when replacing the items of a meal, to keep an existing one. */
    val id: String? = null,
    @SerialName("is_eaten") val isEaten: Boolean? = null,
)

@Serializable
data class MealItemsReplaceDto(val items: List<MealItemInputDto>)

@Serializable
data class MealUpdateDto(
    @SerialName("eaten_at") val eatenAt: String? = null,
    @SerialName("planned_time") val plannedTime: String? = null,
    @SerialName("total_carbs_g") val totalCarbsG: Double? = null,
)

@Serializable
data class InsulinLogUpdateDto(
    @SerialName("insulin_type") val insulinType: String,
    @SerialName("dose_units") val doseUnits: Double,
    @SerialName("administered_at") val administeredAt: String,
)

@Serializable
data class ActivityUpdateDto(
    @SerialName("activity_name") val name: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("duration_minutes") val durationMinutes: Int,
    val intensity: String,
)

@Serializable
data class MealCreateDto(
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("meal_type") val mealType: String,
    val status: String,
    @SerialName("meal_date") val mealDate: String? = null,
    @SerialName("eaten_at") val eatenAt: String? = null,
    @SerialName("planned_time") val plannedTime: String? = null,
    val items: List<MealItemInputDto>? = null,
    @SerialName("total_carbs_g") val totalCarbsG: Double? = null,
    val notes: String? = null,
)

@Serializable
data class MealEatenDto(@SerialName("eaten_at") val eatenAt: String? = null)

@Serializable
data class InsulinLogDto(
    val id: String,
    @SerialName("insulin_type") val insulinType: String,
    @SerialName("dose_units") val doseUnits: Double,
    @SerialName("administered_at") val administeredAt: String,
)

@Serializable
data class InsulinLogListDto(val items: List<InsulinLogDto>)

@Serializable
data class InsulinLogCreateDto(
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("insulin_type") val insulinType: String,
    @SerialName("dose_units") val doseUnits: Double,
    @SerialName("administered_at") val administeredAt: String,
    val reason: String,
)

@Serializable
data class ActivityDto(
    val id: String,
    @SerialName("activity_name") val name: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("duration_minutes") val durationMinutes: Int,
    val intensity: String,
)

@Serializable
data class ActivityListDto(val items: List<ActivityDto>)

@Serializable
data class ActivityCreateDto(
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("activity_name") val name: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("duration_minutes") val durationMinutes: Int,
    val intensity: String,
    // Only for sessions read from a watch (POST /v1/me/activities/batch).
    @SerialName("total_steps") val totalSteps: Int? = null,
    @SerialName("avg_heart_rate_bpm") val avgHeartRateBpm: Int? = null,
    @SerialName("calories_burned_kcal") val caloriesKcal: Int? = null,
    @SerialName("device_id") val deviceId: String? = null,
)

@Serializable
data class ActivityBatchDto(val activities: List<ActivityCreateDto>)

@Serializable
data class ClinicalReportDto(
    val id: String,
    @SerialName("period_type") val periodType: String,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("coverage_percent") val coveragePercent: Double? = null,
    @SerialName("low_coverage") val lowCoverage: Boolean = false,
    @SerialName("time_in_range_percent") val timeInRange: Double,
    @SerialName("time_below_range_percent") val timeBelowRange: Double,
    @SerialName("time_below_54_percent") val timeBelow54: Double? = null,
    @SerialName("time_above_range_percent") val timeAboveRange: Double,
    @SerialName("time_above_250_percent") val timeAbove250: Double? = null,
    @SerialName("mean_glucose_mg_dl") val mean: Int,
    @SerialName("coefficient_of_variation_percent") val variation: Double? = null,
    @SerialName("gmi_percent") val gmi: Double? = null,
    @SerialName("hypo_episodes") val hypoEpisodes: Int = 0,
    @SerialName("hyper_episodes") val hyperEpisodes: Int = 0,
    @SerialName("iris_summary") val irisSummary: String? = null,
    @SerialName("work_impact_analysis") val workImpact: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class ReportPageDto(val items: List<ClinicalReportDto>, @SerialName("next_cursor") val nextCursor: String? = null)

@Serializable
data class FileLinkDto(val url: String, @SerialName("expires_at") val expiresAt: String? = null)

@Serializable
data class GlucosePredictionDto(
    val id: Long,
    @SerialName("horizon_minutes") val horizonMinutes: Int,
    @SerialName("predicted_mg_dl") val predictedMgDl: Int,
    @SerialName("ci_low_mg_dl") val ciLowMgDl: Int,
    @SerialName("ci_high_mg_dl") val ciHighMgDl: Int,
    @SerialName("predicted_risk") val predictedRisk: String? = null,
    @SerialName("based_on_measured_at") val basedOnMeasuredAt: String,
    @SerialName("created_at") val createdAt: String,
)

// --- Iris (DVT-84) ---

@Serializable
data class IrisQuestionDto(val question: String, val language: String)

@Serializable
data class IrisMessageDto(val id: String, val answer: String)

@Serializable
data class IrisRatingDto(val rating: String)

@Serializable
data class IrisInsightDto(val text: String)

@Serializable
data class ConsentDto(
    @SerialName("consent_type") val consentType: String,
    @SerialName("revoked_at") val revokedAt: String? = null,
)

@Serializable
data class ConsentListDto(val items: List<ConsentDto>)

// ---------- DVT-88: the people around the patient ----------

/** A code typed by the person: of a care invite or of a company's licence. */
@Serializable
data class CodeDto(val code: String)

@Serializable
data class CompanyLicenseDto(
    @SerialName("company_name") val companyName: String,
    @SerialName("contract_end_date") val contractEndDate: String? = null,
    val active: Boolean,
)

@Serializable
data class SubscriptionSummaryDto(@SerialName("plan_code") val planCode: String? = null, val status: String, @SerialName("end_at") val endAt: String? = null)

@Serializable
data class LicenseDto(
    val source: String,
    @SerialName("plan_label") val planLabel: String,
    val company: CompanyLicenseDto? = null,
    val subscription: SubscriptionSummaryDto? = null,
)

@Serializable
data class EmergencyContactDto(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val relationship: String? = null,
    val phone: String,
    @SerialName("call_priority") val callPriority: Int = 1,
    @SerialName("notify_by_sms") val notifyBySms: Boolean = true,
)

@Serializable
data class EmergencyContactListDto(val items: List<EmergencyContactDto>)

@Serializable
data class EmergencyContactCreateDto(
    @SerialName("full_name") val fullName: String,
    val relationship: String? = null,
    val phone: String,
    @SerialName("notify_by_sms") val notifyBySms: Boolean,
)

@Serializable
data class ContactOrderDto(@SerialName("contact_ids") val contactIds: List<String>)

@Serializable
data class CareInviteDto(
    val id: String,
    @SerialName("invite_type") val inviteType: String,
    val code: String,
    @SerialName("permission_level") val permissionLevel: String? = null,
    val relationship: String? = null,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
data class CareInviteListDto(val items: List<CareInviteDto>)

@Serializable
data class CareInviteCreateDto(
    @SerialName("invite_type") val inviteType: String,
    @SerialName("permission_level") val permissionLevel: String? = null,
    val relationship: String? = null,
)

@Serializable
data class AcceptedInviteDto(
    @SerialName("invite_type") val inviteType: String,
    @SerialName("patient_id") val patientId: String,
    @SerialName("patient_full_name") val patientFullName: String,
    @SerialName("permission_level") val permissionLevel: String? = null,
)

@Serializable
data class CaregiverLinkDto(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val relationship: String? = null,
    @SerialName("permission_level") val permissionLevel: String,
    val status: String,
)

@Serializable
data class ClinicianAssignmentDto(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val specialty: String? = null,
    @SerialName("specialty_label") val specialtyLabel: String,
    val institution: String? = null,
    val status: String,
    @SerialName("start_date") val startDate: String,
)

/** Also who had access before. */
@Serializable
data class CareTeamDto(val caregivers: List<CaregiverLinkDto>, val clinicians: List<ClinicianAssignmentDto>)

@Serializable
data class CaregiverUpdateDto(@SerialName("permission_level") val permissionLevel: String)

@Serializable
data class CaregiverRevocationDto(val reason: String? = null)

@Serializable
data class AssignmentEndDto(val transfer: Boolean)

@Serializable
data class GlucoseSnapshotDto(
    @SerialName("value_mg_dl") val valueMgDl: Int,
    val trend: String = "unknown",
    @SerialName("measured_at") val measuredAt: String,
    @SerialName("range_status") val rangeStatus: String,
)

@Serializable
data class GlucoseSeriesPointDto(
    @SerialName("bucket_start") val bucketStart: String,
    @SerialName("mean_mg_dl") val mean: Int,
    @SerialName("min_mg_dl") val min: Int,
    @SerialName("max_mg_dl") val max: Int,
)

@Serializable
data class GlucoseSeriesDto(val resolution: String, val items: List<GlucoseSeriesPointDto>)

/** What the permission does not allow comes as null, here and in the dashboard. */
@Serializable
data class FollowedPatientDto(
    @SerialName("link_id") val linkId: String,
    @SerialName("patient_id") val patientId: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("permission_level") val permissionLevel: String,
    @SerialName("latest_glucose") val latestGlucose: GlucoseSnapshotDto? = null,
    @SerialName("recent_series") val recentSeries: List<GlucoseSeriesPointDto>? = null,
    @SerialName("connected_account") val connectedAccount: String? = null,
    @SerialName("pending_alerts") val pendingAlerts: Int = 0,
    @SerialName("pending_critical_alerts") val pendingCriticalAlerts: Int = 0,
)

@Serializable
data class FollowedPatientListDto(val items: List<FollowedPatientDto>)

@Serializable
data class CaregivingAlertDto(
    @SerialName("patient_id") val patientId: String,
    @SerialName("patient_full_name") val patientFullName: String,
    val alert: AlertDto,
)

@Serializable
data class CaregivingAlertPageDto(val items: List<CaregivingAlertDto>, @SerialName("next_cursor") val nextCursor: String? = null)

@Serializable
data class GlucoseLimitsDto(
    @SerialName("target_min_mg_dl") val targetMin: Int,
    @SerialName("target_max_mg_dl") val targetMax: Int,
    @SerialName("critical_low_mg_dl") val criticalLow: Int,
    @SerialName("critical_high_mg_dl") val criticalHigh: Int,
)

@Serializable
data class PatientDashboardDto(
    @SerialName("patient_id") val patientId: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("permission_level") val permissionLevel: String,
    val from: String,
    val to: String,
    val limits: GlucoseLimitsDto? = null,
    val alerts: List<AlertDto> = emptyList(),
    @SerialName("latest_glucose") val latestGlucose: GlucoseSnapshotDto? = null,
    @SerialName("glucose_series") val glucoseSeries: GlucoseSeriesDto? = null,
    @SerialName("latest_heart_rate") val latestHeartRate: HeartRateDto? = null,
    @SerialName("latest_prediction") val latestPrediction: GlucosePredictionDto? = null,
    val meals: List<MealDto>? = null,
    @SerialName("insulin_logs") val insulinLogs: List<InsulinLogDto>? = null,
    val activities: List<ActivityDto>? = null,
)

@Serializable
data class ClinicianPatientDto(
    @SerialName("patient_id") val patientId: String,
    @SerialName("full_name") val fullName: String,
    val age: Int,
    @SerialName("diabetes_type") val diabetesType: String,
    @SerialName("latest_glucose") val latestGlucose: GlucoseSnapshotDto? = null,
    @SerialName("time_in_range_percent") val timeInRange: Double? = null,
    @SerialName("time_below_range_percent") val timeBelowRange: Double? = null,
    @SerialName("critical_alerts_7d") val criticalAlerts7d: Int = 0,
    @SerialName("pending_alerts") val pendingAlerts: Int = 0,
)

@Serializable
data class ClinicianPatientListDto(val items: List<ClinicianPatientDto>)

@Serializable
data class ClinicalRecordDto(
    val profile: PatientDto,
    val stats: GlucoseStatsDto,
    @SerialName("glucose_series") val glucoseSeries: GlucoseSeriesDto,
    val meals: List<MealDto> = emptyList(),
    @SerialName("insulin_logs") val insulinLogs: List<InsulinLogDto> = emptyList(),
    val activities: List<ActivityDto> = emptyList(),
)

@Serializable
data class ReportCreateDto(
    @SerialName("period_type") val periodType: String,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
)

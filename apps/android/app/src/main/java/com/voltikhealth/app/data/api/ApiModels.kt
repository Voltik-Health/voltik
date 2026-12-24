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
)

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
    @SerialName("mean_glucose_mg_dl") val mean: Int? = null,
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
    @SerialName("low_coverage") val lowCoverage: Boolean = false,
    @SerialName("time_in_range_percent") val timeInRange: Double,
    @SerialName("time_below_range_percent") val timeBelowRange: Double,
    @SerialName("time_above_range_percent") val timeAboveRange: Double,
    @SerialName("mean_glucose_mg_dl") val mean: Int,
    @SerialName("gmi_percent") val gmi: Double? = null,
    @SerialName("hypo_episodes") val hypoEpisodes: Int = 0,
    @SerialName("hyper_episodes") val hyperEpisodes: Int = 0,
    @SerialName("iris_summary") val irisSummary: String? = null,
    @SerialName("work_impact_analysis") val workImpact: String? = null,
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

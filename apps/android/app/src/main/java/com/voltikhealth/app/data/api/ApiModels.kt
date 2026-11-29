package com.voltikhealth.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// JSON bodies of the Voltik API, named and shaped as in api/openapi.yaml
// (components.schemas). Unknown fields are ignored (see ApiClient), so the API can
// add fields without breaking older versions of the app.

@Serializable
data class GoogleSignInRequest(@SerialName("id_token") val idToken: String)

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
    @SerialName("battery_percent") val batteryPercent: Int? = null,
    @SerialName("sensor_expires_at") val sensorExpiresAt: String? = null,
    @SerialName("last_synced_at") val lastSyncedAt: String? = null,
)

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

package com.voltikhealth.app.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The endpoints the app uses, one function per operation of api/openapi.yaml.
 * `Response<...>` is used where the API can answer without a body (204).
 */
interface VoltikApi {
    @POST("v1/auth/google")
    suspend fun signInWithGoogle(@Body body: GoogleSignInRequest): SessionDto

    @GET("v1/me")
    suspend fun getMe(): MeDto

    @DELETE("v1/me")
    suspend fun deleteMe(): Response<Unit>

    @POST("v1/me/patient")
    suspend fun createPatient(@Body body: PatientCreateDto): PatientDto

    @GET("v1/me/patient")
    suspend fun getPatient(): PatientDto

    @GET("v1/me/glucose-readings/latest")
    suspend fun latestGlucose(): Response<GlucoseReadingDto>

    @GET("v1/me/glucose-readings")
    suspend fun glucoseReadings(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("limit") limit: Int = 5000,
        @Query("cursor") cursor: String? = null,
    ): GlucoseReadingPageDto

    @POST("v1/me/glucose-readings/batch")
    suspend fun uploadGlucose(@Body body: GlucoseReadingBatchDto): BatchResultDto

    @GET("v1/me/alerts")
    suspend fun alerts(
        @Query("ack_status") ackStatus: String? = null,
        @Query("from") from: String? = null,
        @Query("limit") limit: Int = 50,
    ): AlertPageDto

    @POST("v1/me/alerts/{id}/acknowledge")
    suspend fun acknowledgeAlert(@Path("id") id: String): AlertDto

    @GET("v1/me/devices")
    suspend fun devices(): DeviceListDto

    @POST("v1/me/push-tokens")
    suspend fun registerPushToken(@Body body: PushTokenRegistrationDto): PushTokenDto

    @DELETE("v1/me/push-tokens/{id}")
    suspend fun unregisterPushToken(@Path("id") id: String): Response<Unit>
}

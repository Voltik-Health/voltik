package com.voltikhealth.app.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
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

    @POST("v1/auth/microsoft")
    suspend fun signInWithMicrosoft(@Body body: MicrosoftSignInRequest): SessionDto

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

    @GET("v1/me/predictions/latest")
    suspend fun latestPrediction(): Response<GlucosePredictionDto>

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

    @POST("v1/me/devices")
    suspend fun registerDevice(@Body body: DeviceCreateDto): DeviceDto

    @DELETE("v1/me/devices/{id}")
    suspend fun removeDevice(@Path("id") id: String): Response<Unit>

    @PATCH("v1/me/devices/{id}/status")
    suspend fun updateDeviceStatus(@Path("id") id: String, @Body body: DeviceStatusUpdateDto): DeviceDto

    /** 204 while there is no watch data. */
    @GET("v1/me/heart-rate/latest")
    suspend fun latestHeartRate(): Response<HeartRateDto>

    @POST("v1/me/heart-rate/batch")
    suspend fun uploadHeartRate(@Body body: HeartRateBatchDto): BatchResultDto

    @POST("v1/me/activities/batch")
    suspend fun uploadActivities(@Body body: ActivityBatchDto): BatchResultDto

    @POST("v1/me/push-tokens")
    suspend fun registerPushToken(@Body body: PushTokenRegistrationDto): PushTokenDto

    @DELETE("v1/me/push-tokens/{id}")
    suspend fun unregisterPushToken(@Path("id") id: String): Response<Unit>

    @PATCH("v1/me/patient")
    suspend fun updatePatient(@Body body: PatientUpdateDto): PatientDto

    @GET("v1/me/stats")
    suspend fun stats(@Query("from") from: String, @Query("to") to: String): GlucoseStatsDto

    @GET("v1/foods")
    suspend fun foods(@Query("q") q: String, @Query("limit") limit: Int = 30): FoodListDto

    @GET("v1/me/meals")
    suspend fun meals(@Query("date") date: String): MealListDto

    @POST("v1/me/meals")
    suspend fun createMeal(@Body body: MealCreateDto): MealDto

    @POST("v1/me/meals/{id}/eaten")
    suspend fun mealEaten(@Path("id") id: String, @Body body: MealEatenDto): MealDto

    @GET("v1/me/insulin-logs")
    suspend fun insulinLogs(@Query("from") from: String, @Query("to") to: String): InsulinLogListDto

    @POST("v1/me/insulin-logs")
    suspend fun createInsulinLog(@Body body: InsulinLogCreateDto): InsulinLogDto

    @GET("v1/me/activities")
    suspend fun activities(@Query("from") from: String, @Query("to") to: String): ActivityListDto

    @POST("v1/me/activities")
    suspend fun createActivity(@Body body: ActivityCreateDto): ActivityDto

    @GET("v1/me/reports")
    suspend fun reports(@Query("limit") limit: Int = 20): ReportPageDto

    @GET("v1/me/reports/{id}")
    suspend fun report(@Path("id") id: String): ClinicalReportDto

    @GET("v1/reports/{id}/pdf")
    suspend fun reportPdf(@Path("id") id: String): FileLinkDto
}

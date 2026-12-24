package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.ActivityBatchDto
import com.voltikhealth.app.data.api.ActivityCreateDto
import com.voltikhealth.app.data.api.BatchResultDto
import com.voltikhealth.app.data.api.DeviceCreateDto
import com.voltikhealth.app.data.api.DeviceStatusUpdateDto
import com.voltikhealth.app.data.api.GlucoseReadingBatchDto
import com.voltikhealth.app.data.api.GlucoseReadingInputDto
import com.voltikhealth.app.data.api.HeartRateBatchDto
import com.voltikhealth.app.data.api.HeartRateInputDto
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.api.apiCall

/**
 * Sends what the phone read from watches and meters. Not part of [Repositories]:
 * the screens never upload, and the example data has nothing to send.
 * Each list has at most [MAX_BATCH] items, the limit of the API.
 */
class HealthUploads(private val api: VoltikApi) {
    /** Returns the id of the device; registering the same [serial] again returns the same one. */
    suspend fun registerDevice(type: String, brandModel: String, serial: String): Result<String> =
        apiCall { api.registerDevice(DeviceCreateDto(type, brandModel, serial)).id }

    suspend fun deviceStatus(id: String, status: DeviceStatusUpdateDto): Result<Unit> = apiCall { api.updateDeviceStatus(id, status).let { } }

    suspend fun heartRate(samples: List<HeartRateInputDto>): Result<BatchResultDto> = apiCall { api.uploadHeartRate(HeartRateBatchDto(samples)) }
    suspend fun activities(items: List<ActivityCreateDto>): Result<BatchResultDto> = apiCall { api.uploadActivities(ActivityBatchDto(items)) }
    suspend fun glucose(readings: List<GlucoseReadingInputDto>): Result<BatchResultDto> = apiCall { api.uploadGlucose(GlucoseReadingBatchDto(readings)) }

    companion object {
        const val MAX_BATCH = 500
    }
}

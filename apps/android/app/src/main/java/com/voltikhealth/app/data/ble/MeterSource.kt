package com.voltikhealth.app.data.ble

import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterSkip
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Glucose meters over Bluetooth, without the types of Android or of the Nordic library,
 * so MeterSync is tested on the JVM. Everything here may throw [MeterError].
 */
interface MeterSource {
    /** Only a search ([toSearch]) needs location, up to Android 11: a paired meter is read without it. */
    fun readiness(toSearch: Boolean): MeterReadiness

    /** The meters nearby, as they show up. Searches until it is cancelled. */
    fun search(): Flow<List<FoundMeter>>

    /** Connects (Android asks to pair the first time), gets every stored record and disconnects. */
    suspend fun read(address: String): MeterReadout
}

/** [serial] is the meter's serial number or, without one, its Bluetooth address. [unreadable]: records that do not follow the profile. */
data class MeterReadout(val serial: String, val model: String, val batteryPercent: Int?, val records: List<MeterRecord>, val unreadable: Int = 0)

/**
 * [baseTime] is the time as the meter wrote it, which never changes for a record;
 * [measuredAt] is what it means in the phone's time zone. [skip] is null when
 * [valueMgDl] is a good reading. [atLimit]: the meter said LO or HI, and the value is the API's limit.
 */
data class MeterRecord(val sequence: Int, val baseTime: String, val measuredAt: Instant, val valueMgDl: Int?, val skip: MeterSkip?, val atLimit: Boolean = false)

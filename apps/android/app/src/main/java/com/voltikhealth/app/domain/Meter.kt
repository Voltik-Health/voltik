package com.voltikhealth.app.domain

import java.time.Instant

// The Bluetooth glucose meter (DVT-82).

/** A meter found nearby. [address] is its Bluetooth address. */
data class FoundMeter(val address: String, val name: String?)

/** How "Sincronizar agora" ended when nothing failed: everything went, there was nothing to send, or another sync was already running. */
enum class SyncResult { Done, Nothing, Running }

/** A meter this phone already read. [lastValueMgDl] and [lastMeasuredAt]: its newest reading. */
data class LinkedMeter(
    val address: String,
    val model: String,
    val lastValueMgDl: Int?,
    val lastMeasuredAt: Instant?,
    /** The API has the meter and its last reading time. The screen loads the devices again when this changes. */
    val reported: Boolean = false,
    /** Its id in the API and its serial number, to find the same meter in the list of devices. */
    val deviceId: String? = null,
    val serial: String? = null,
)

/** The same meter: two of the same model are not. */
fun LinkedMeter.isSame(d: Device): Boolean = when {
    deviceId != null && d.id == deviceId -> true
    serial != null && d.serial != null -> serial == d.serial
    else -> deviceId == null && d.model == model
}

/** [waiting]: readings already on the phone that the API does not have yet. [refused]: those it did not accept the last time. */
data class MeterStatus(val meters: List<LinkedMeter> = emptyList(), val waiting: Int = 0, val refused: Int = 0, val activity: MeterActivity = MeterActivity.None)

/** The reading now, or how the last one ended. It outlives the screen: what stayed out is only told once. */
sealed interface MeterActivity {
    data object None : MeterActivity
    data class Reading(val address: String) : MeterActivity
    data class Read(val result: MeterReadResult, val at: Instant) : MeterActivity
    data class Failed(val error: Throwable, val at: Instant) : MeterActivity
}

/** Why a record of the meter is not sent as a glucose reading. */
enum class MeterSkip {
    /** A test of the meter with control solution, not blood. */
    ControlSolution,
    /** The meter itself reported a problem with the strip, the sample or the sensor. */
    Unreliable,
    /** It does not follow the Bluetooth profile, so nothing in it can be trusted. */
    Unreadable,
    /** Without a number, or with one that contradicts what the meter says about it. */
    NoValue,
    /** The meter's clock was ahead when it was measured, or it says its time is not right. */
    WrongClock,
    /** Measured before the days that are sent the first time. */
    TooOld,
}

/** One reading of the meter: how many were [new], how many of those were LO or HI ([atLimit]), and why others stayed out. */
data class MeterReadResult(val new: Int, val skipped: Map<MeterSkip, Int>, val atLimit: Int = 0)

/** What is missing before the phone can look for a meter. */
enum class MeterReadiness { Ready, NotAllowed, BluetoothOff, LocationOff, Unsupported }

sealed class MeterError(cause: Throwable? = null) : Exception(cause) {
    class NotAllowed(cause: Throwable? = null) : MeterError(cause)
    class BluetoothOff(cause: Throwable? = null) : MeterError(cause)
    /** Up to Android 11 a search needs it on. */
    class LocationOff(cause: Throwable? = null) : MeterError(cause)
    /** Android refused to search, for example after too many searches in a row. */
    class SearchFailed(cause: Throwable? = null) : MeterError(cause)
    /** Off, too far, or no longer waiting for a connection. */
    class OutOfReach(cause: Throwable? = null) : MeterError(cause)
    /** The pairing was refused or its code was wrong. */
    class NotPaired(cause: Throwable? = null) : MeterError(cause)
    /** Without the standard Glucose Profile. */
    class NotSupported(cause: Throwable? = null) : MeterError(cause)
    /** The connection worked and the reading did not. Nothing was kept. */
    class Interrupted(cause: Throwable? = null) : MeterError(cause)
}

package com.voltikhealth.app.domain

import java.time.Instant

// The Bluetooth glucose meter (DVT-82).

/** A meter found nearby. [address] is its Bluetooth address. */
data class FoundMeter(val address: String, val name: String?)

/** A meter this phone already read. [lastValueMgDl] and [lastMeasuredAt]: its newest reading. */
data class LinkedMeter(
    val address: String,
    val model: String,
    val lastReadAt: Instant,
    val lastValueMgDl: Int?,
    val lastMeasuredAt: Instant?,
    /** The API has the meter and its last reading time. */
    val reported: Boolean = false,
)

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
    /** "HI" or "LO", or a value the API does not take: there is no number to store. */
    OutOfRange,
    /** The meter's clock is ahead or it says its time is not right. */
    WrongClock,
    /** Measured before the days that are sent the first time. */
    TooOld,
}

/** One reading of the meter: how many were [new] and why others stayed out. */
data class MeterReadResult(val new: Int, val skipped: Map<MeterSkip, Int>)

/** What is missing before the phone can look for a meter. */
enum class MeterReadiness { Ready, NotAllowed, BluetoothOff, LocationOff, Unsupported }

sealed class MeterError(cause: Throwable? = null) : Exception(cause) {
    class NotAllowed(cause: Throwable? = null) : MeterError(cause)
    class BluetoothOff(cause: Throwable? = null) : MeterError(cause)
    /** Off, too far, or no longer waiting for a connection. */
    class OutOfReach(cause: Throwable? = null) : MeterError(cause)
    /** The pairing was refused or its code was wrong. */
    class NotPaired(cause: Throwable? = null) : MeterError(cause)
    /** Without the standard Glucose Profile. */
    class NotSupported(cause: Throwable? = null) : MeterError(cause)
    /** The connection worked and the reading did not. Nothing was kept. */
    class Interrupted(cause: Throwable? = null) : MeterError(cause)
}

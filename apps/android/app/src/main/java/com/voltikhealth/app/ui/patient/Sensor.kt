package com.voltikhealth.app.ui.patient

import androidx.compose.runtime.Composable
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.ui.kit.s
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// The state of the glucose sensor, worked out in one place: the home screen, the
// profile and "Dispositivos" always say the same.

/** The sensor in use: one already replaced never counts, and a working one comes before one that ended. */
fun currentSensor(devices: List<Device>): Device? {
    val order = listOf(DeviceStatus.Active, DeviceStatus.WarmingUp, DeviceStatus.Disconnected, DeviceStatus.Unknown, DeviceStatus.Expired)
    return devices.filter { it.kind == DeviceKind.CgmSensor && it.status in order }
        .sortedWith(compareBy<Device> { order.indexOf(it.status) }.thenByDescending { it.startedAt ?: it.lastSyncedAt ?: Instant.EPOCH }).firstOrNull()
}

/** What we can say about the glucose sensor. */
internal enum class SensorState {
    None, Unknown, Connected, WarmingUp, NoData, Lost, Ended,
    /** A Dexcom account: it works, and its values are always about 3 hours old. */
    Delayed,
    /** A Dexcom account that no longer lets Voltik in: the person has to sign in there again. */
    SignIn,
}

internal data class SensorInfo(
    val state: SensorState,
    /** When its last value was measured. */
    val lastData: Instant? = null,
    val changeAt: Instant? = null,
    /** Calendar days until it must be changed; negative when the date has passed. */
    val daysLeft: Int? = null,
    /** How much of its life is used, 0..1. */
    val used: Float? = null,
    val battery: Int? = null,
)

/** From this many days on, the change of sensor is a warning. */
internal const val CHANGE_SOON_DAYS = 2

/**
 * The state of the sensor from the devices ([devices] is null when they could not be
 * loaded) and from the last value of the sensor ([latest]). "Connected" needs a recent value: a sensor that
 * syncs but sends nothing is not fine.
 */
internal fun sensorInfo(devices: List<Device>?, latest: GlucoseReading?, now: Instant, zone: ZoneId, online: Boolean): SensorInfo {
    fun recent(at: Instant?) = at != null && Duration.between(at, now).toMinutes() <= Clinical.STALE_MINUTES
    val d = devices?.let(::currentSensor)
    // Only values of this sensor count: not a finger-prick, nor what the one before it sent.
    val fromSensor = latest?.takeIf { it.source != ReadingSource.Fingerstick && d?.startedAt?.isAfter(it.measuredAt) != true }?.measuredAt
    if (d == null) {
        if (recent(fromSensor)) return SensorInfo(SensorState.Connected, fromSensor)
        return SensorInfo(if (devices == null) SensorState.Unknown else SensorState.None)
    }
    if (d.fromDexcom) return SensorInfo(if (d.status == DeviceStatus.Disconnected) SensorState.SignIn else SensorState.Delayed, fromSensor)
    val ends = d.sensorExpiresAt
    val state = when {
        d.status == DeviceStatus.Expired || d.status == DeviceStatus.Replaced -> SensorState.Ended
        d.status == DeviceStatus.WarmingUp -> SensorState.WarmingUp
        d.status != DeviceStatus.Disconnected && recent(fromSensor) -> SensorState.Connected
        ends != null && !ends.isAfter(now) -> SensorState.Ended
        d.status == DeviceStatus.Disconnected -> SensorState.Lost
        fromSensor == null && d.lastSyncedAt == null || !online -> SensorState.NoData
        else -> SensorState.Lost
    }
    if (state == SensorState.Ended) return SensorInfo(state, fromSensor)
    val started = d.startedAt
    return SensorInfo(
        state, fromSensor, ends,
        daysLeft = ends?.let { ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), it.atZone(zone).toLocalDate()).toInt() },
        used = if (started != null && ends != null && started.isBefore(ends)) {
            (Duration.between(started, now).seconds.toFloat() / Duration.between(started, ends).seconds).coerceIn(0f, 1f)
        } else null,
        battery = d.batteryPercent,
    )
}

/** Its state in a word, the same on every screen. */
@Composable
internal fun sensorWord(state: SensorState): String = when (state) {
    SensorState.Connected -> s(R.string.home_sensor_on)
    SensorState.WarmingUp -> s(R.string.home_sensor_warming)
    SensorState.NoData -> s(R.string.home_sensor_waiting)
    SensorState.Lost -> s(R.string.home_sensor_lost)
    SensorState.Ended -> s(R.string.home_sensor_ended)
    SensorState.Delayed -> s(R.string.dexcom_state_on)
    SensorState.SignIn -> s(R.string.dexcom_state_off)
    SensorState.None -> s(R.string.home_sensor_none_title)
    SensorState.Unknown -> ""
}

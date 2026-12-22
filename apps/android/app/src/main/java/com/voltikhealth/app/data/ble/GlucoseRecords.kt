package com.voltikhealth.app.data.ble

import android.bluetooth.BluetoothDevice
import com.voltikhealth.app.domain.MeterSkip
import no.nordicsemi.android.ble.common.callback.glucose.GlucoseMeasurementResponse
import no.nordicsemi.android.ble.common.profile.glucose.GlucoseMeasurementCallback.GlucoseStatus
import no.nordicsemi.android.ble.common.profile.glucose.GlucoseMeasurementCallback.UNIT_mol_L
import no.nordicsemi.android.ble.common.profile.glucose.GlucoseTypes
import no.nordicsemi.android.ble.data.Data
import java.util.Locale
import kotlin.math.roundToInt

/** What the API takes. "When the meter shows LO or HI, send 20 or 550" (createGlucoseReading in the contract). */
internal const val LOWEST_MGDL = 20
internal const val HIGHEST_MGDL = 550

/**
 * "Sensor result higher" and "lower than the device can process": bits 5 and 6 of the status in the
 * Bluetooth specification. Read here because the Nordic library (2.11.0) has the two names swapped.
 */
private const val STATUS_HIGHER = 0x0020
private const val STATUS_LOWER = 0x0040

/** A number that comes with "higher" or "lower" must at least be on that side, or the record contradicts itself. */
private const val NOT_HIGH_BELOW = 300
private const val NOT_LOW_ABOVE = 70

private const val LOCATION_CONTROL_SOLUTION = 4

/** The same factor as Health Connect, so a reading is the same number whichever way it comes. */
private const val MG_DL_PER_MMOL_L = 18.0

/** One Glucose Measurement (0x2A18), or null when it does not follow the profile. */
internal fun glucoseRecord(device: BluetoothDevice, data: Data): MeterRecord? {
    val m = GlucoseMeasurementResponse().apply { onDataReceived(device, data) }
    val time = m.time
    if (!m.isValid || time == null) return null
    val amount = m.glucoseConcentration // NaN or infinite for "HI", "LO" and "no value"
    val perMgDl = if (m.unit == UNIT_mol_L) 1000.0 * MG_DL_PER_MMOL_L else 100_000.0
    val mgDl = amount?.takeIf { it.isFinite() }?.let { (it * perMgDl).roundToInt() }
    val status = m.status
    // The date and time field as sent: year (2 bytes), month, day, hours, minutes, seconds.
    val year = data.getIntValue(Data.FORMAT_UINT16_LE, 3)
    val date = (5..9).map { data.getIntValue(Data.FORMAT_UINT8, it) ?: 0 }
    val higher = status != null && status.value and STATUS_HIGHER != 0
    val lower = status != null && status.value and STATUS_LOWER != 0
    val high = higher || amount == Float.POSITIVE_INFINITY || (mgDl != null && mgDl > HIGHEST_MGDL)
    val low = lower || amount == Float.NEGATIVE_INFINITY || (mgDl != null && mgDl in 1 until LOWEST_MGDL)
    val value = when {
        mgDl != null && mgDl <= 0 -> null
        high && low -> null
        high -> HIGHEST_MGDL.takeIf { mgDl == null || mgDl >= NOT_HIGH_BELOW }
        low -> LOWEST_MGDL.takeIf { mgDl == null || mgDl <= NOT_LOW_ABOVE }
        else -> mgDl
    }
    val skip = when {
        m.type == GlucoseTypes.TYPE_CONTROL_SOLUTION || m.sampleLocation == LOCATION_CONTROL_SOLUTION -> MeterSkip.ControlSolution
        status != null && status.unreliable -> MeterSkip.Unreliable
        // Zero means "not known" in the profile, and the library would make it a real date.
        (status != null && status.timeFault) || year == 0 || date[0] == 0 || date[1] == 0 -> MeterSkip.WrongClock
        value == null -> MeterSkip.NoValue
        else -> null
    }
    val baseTime = "%04d".format(Locale.ROOT, year) + date.joinToString("") { "%02d".format(Locale.ROOT, it) }
    return MeterRecord(m.sequenceNumber, baseTime, time.toInstant(), value, skip, atLimit = skip == null && (high || low))
}

private val GlucoseStatus.unreliable
    get() = sensorMalfunction || sampleSizeInsufficient || stripInsertionError || stripTypeIncorrect ||
        sensorTemperatureTooHigh || sensorTemperatureTooLow || sensorReadInterrupted || generalDeviceFault

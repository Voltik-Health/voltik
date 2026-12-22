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

/** What the API takes. */
private val API_RANGE = 20..550

/** The same factor as Health Connect, so a reading is the same number whichever way it comes. */
private const val MG_DL_PER_MMOL_L = 18.0

/** One Glucose Measurement (0x2A18), or null when it does not follow the profile. */
internal fun glucoseRecord(device: BluetoothDevice, data: Data): MeterRecord? {
    val m = GlucoseMeasurementResponse().apply { onDataReceived(device, data) }
    val time = m.time
    if (!m.isValid || time == null) return null
    val amount = m.glucoseConcentration // NaN or infinite for "HI", "LO" and "no value"
    val mgDl = if (amount == null || !amount.isFinite()) null
    else (if (m.unit == UNIT_mol_L) amount * 1000.0 * MG_DL_PER_MMOL_L else amount * 100_000.0).roundToInt()
    val status = m.status
    // The date and time field as sent: year (2 bytes), month, day, hours, minutes, seconds.
    val year = data.getIntValue(Data.FORMAT_UINT16_LE, 3)
    val date = (5..9).map { data.getIntValue(Data.FORMAT_UINT8, it) ?: 0 }
    val skip = when {
        m.type == GlucoseTypes.TYPE_CONTROL_SOLUTION -> MeterSkip.ControlSolution
        status != null && status.unreliable -> MeterSkip.Unreliable
        // Zero means "not known" in the profile, and the library would make it a real date.
        (status != null && status.timeFault) || year == 0 || date[0] == 0 || date[1] == 0 -> MeterSkip.WrongClock
        status != null && (status.sensorResultHigherThenDeviceCanProcess || status.sensorResultLowerThenDeviceCanProcess) -> MeterSkip.OutOfRange
        mgDl == null || mgDl !in API_RANGE -> MeterSkip.OutOfRange
        else -> null
    }
    val baseTime = "%04d".format(Locale.ROOT, year) + date.joinToString("") { "%02d".format(Locale.ROOT, it) }
    return MeterRecord(m.sequenceNumber, baseTime, time.toInstant(), mgDl, skip)
}

private val GlucoseStatus.unreliable
    get() = sensorMalfunction || sampleSizeInsufficient || stripInsertionError || stripTypeIncorrect ||
        sensorTemperatureTooHigh || sensorTemperatureTooLow || sensorReadInterrupted || generalDeviceFault

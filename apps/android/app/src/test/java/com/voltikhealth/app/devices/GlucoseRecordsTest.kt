package com.voltikhealth.app.devices

import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.data.ble.AndroidMeterSource
import com.voltikhealth.app.data.ble.glucoseRecord
import com.voltikhealth.app.data.ble.meterError
import com.voltikhealth.app.data.ble.sentEverything
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterSkip
import no.nordicsemi.android.ble.data.Data
import no.nordicsemi.android.ble.exception.BluetoothDisabledException
import no.nordicsemi.android.ble.exception.DeviceDisconnectedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** The bytes of a Glucose Measurement (0x2A18), as the Bluetooth specification writes them. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = Application::class)
class GlucoseRecordsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val device = app.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice("AA:BB:CC:DD:EE:FF")

    private fun parse(vararg bytes: Int) = glucoseRecord(device, Data(ByteArray(bytes.size) { bytes[it].toByte() }))

    /** Sequence 258, 16 October 2026, 09:30:15. */
    private val head = intArrayOf(0x02, 0x01, 0xEA, 0x07, 10, 16, 9, 30, 15)
    private fun at(time: LocalDateTime) = time.atZone(ZoneId.systemDefault()).toInstant()

    @Test fun `kg per litre, with the meter's time`() {
        // 104 x 10^-5 kg/L = 104 mg/dL, capillary blood from a finger
        val r = parse(0x02, *head, 104, 0xB0, 0x11)!!
        assertEquals(258, r.sequence)
        assertEquals(104, r.valueMgDl)
        assertEquals("20261016093015", r.baseTime)
        assertEquals(at(LocalDateTime.of(2026, 10, 16, 9, 30, 15)), r.measuredAt)
        assertEquals(null, r.skip)
    }

    @Test fun `mol per litre and a time offset`() {
        // 60 minutes later; 60 x 10^-4 mol/L = 6.0 mmol/L
        val r = parse(0x07, *head, 60, 0, 60, 0xC0, 0x11)!!
        assertEquals(108, r.valueMgDl)
        assertEquals("20261016093015", r.baseTime)
        assertEquals(at(LocalDateTime.of(2026, 10, 16, 10, 30, 15)), r.measuredAt)
    }

    @Test fun `what is not a sure blood reading says why`() {
        fun skip(type: Int = 0x11, low: Int = 104, high: Int = 0xB0, status: Int = 0) =
            parse(0x0A, *head, low, high, type, status and 0xFF, status shr 8)!!.skip
        assertEquals(null, skip())
        assertEquals(null, skip(status = 0x0001)) // only the battery is low
        assertEquals(MeterSkip.ControlSolution, skip(type = 0x1A))
        assertEquals(MeterSkip.Unreliable, skip(status = 0x0004)) // too little blood
        assertEquals(MeterSkip.OutOfRange, skip(status = 0x0040)) // HI
        assertEquals(MeterSkip.OutOfRange, skip(low = 0xFF, high = 0x07)) // not a number
        assertEquals(MeterSkip.OutOfRange, skip(low = 0xFE, high = 0x07)) // +infinity
        assertEquals(MeterSkip.OutOfRange, skip(low = 10))
        assertEquals(MeterSkip.WrongClock, skip(status = 0x0800))
        assertEquals(MeterSkip.OutOfRange, parse(0x00, *head)!!.skip) // no value at all
    }

    @Test fun `a date that the meter does not know is not made up`() {
        assertEquals(MeterSkip.WrongClock, parse(0x02, 2, 1, 0xEA, 0x07, 12, 0, 9, 30, 15, 104, 0xB0, 0x11)!!.skip)
        assertEquals(MeterSkip.WrongClock, parse(0x02, 2, 1, 0xEA, 0x07, 0, 5, 9, 30, 15, 104, 0xB0, 0x11)!!.skip)
    }

    @Test fun `only a completed answer means that every record came`() {
        fun answer(vararg b: Int) = sentEverything(device, Data(ByteArray(b.size) { b[it].toByte() }))
        assertTrue(answer(6, 0, 1, 1)) // success
        assertTrue(answer(6, 0, 1, 6)) // no records found
        assertFalse(answer(6, 0, 1, 8)) // procedure not completed
        assertFalse(answer(6, 0, 1, 2)) // not supported
        assertFalse(answer(6, 0, 3, 1)) // the answer to something else
        assertFalse(answer(6, 0))
    }

    @Test fun `losing the meter is not a pairing problem`() {
        assertTrue(meterError(DeviceDisconnectedException(), connected = false) is MeterError.OutOfReach)
        assertTrue(meterError(DeviceDisconnectedException(), connected = true) is MeterError.Interrupted)
        assertTrue(meterError(BluetoothDisabledException(), connected = true) is MeterError.BluetoothOff)
        assertTrue(meterError(SecurityException(), connected = true) is MeterError.NotAllowed)
    }

    @Test fun `a broken record is not a reading`() {
        assertEquals(null, parse(0x02, 1, 0))
        assertEquals(null, parse(0x02, *head)) // says it has a value and has none
    }

    @Test fun `the search needs its permissions, and the manifest declares them`() {
        assertEquals(listOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"), AndroidMeterSource.PERMISSIONS)
        val declared = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue(declared.toList().containsAll(AndroidMeterSource.PERMISSIONS))
        org.robolectric.Shadows.shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        assertEquals(MeterReadiness.NotAllowed, AndroidMeterSource(app).readiness())
    }
}

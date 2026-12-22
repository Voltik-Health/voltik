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
import no.nordicsemi.android.ble.callback.FailCallback
import no.nordicsemi.android.ble.data.Data
import no.nordicsemi.android.ble.exception.BluetoothDisabledException
import no.nordicsemi.android.ble.exception.DeviceDisconnectedException
import no.nordicsemi.android.ble.exception.RequestFailedException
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
        assertEquals(MeterSkip.NoValue, skip(low = 0xFF, high = 0x07)) // not a number
        assertEquals(MeterSkip.WrongClock, skip(status = 0x0800))
        assertEquals(MeterSkip.NoValue, parse(0x00, *head)!!.skip) // no value at all
    }

    @Test fun `LO and HI are the limits of the API, never each other`() {
        fun value(low: Int, high: Int, status: Int = 0) =
            parse(0x0A, *head, low, high, 0x11, status and 0xFF, status shr 8)!!.let { Triple(it.valueMgDl, it.atLimit, it.skip) }
        val lo = Triple(20, true, null)
        val hi = Triple(550, true, null)
        val nothing = Triple(null, false, MeterSkip.NoValue)
        assertEquals(hi, value(0xFE, 0x07)) // +infinity
        assertEquals(lo, value(0x02, 0x08)) // -infinity
        // Bit 5 is higher and bit 6 lower in the specification. The library has them the other way round.
        assertEquals(hi, value(0xFF, 0x07, 0x0020))
        assertEquals(lo, value(0xFF, 0x07, 0x0040))
        assertEquals(hi, value(0x58, 0xB2)) // 600 mg/dL
        assertEquals(lo, value(10, 0xB0)) // 10 mg/dL
        assertEquals(Triple(20, false, null), value(20, 0xB0))
        // It says one thing and measures another: nobody knows which.
        assertEquals(nothing, value(104, 0xB0, 0x0020))
        assertEquals(nothing, value(104, 0xB0, 0x0040))
        assertEquals(nothing, value(0xFE, 0x07, 0x0040))
        assertEquals(nothing, value(0, 0xB0))
    }

    @Test fun `a control solution is also known by its place`() {
        assertEquals(MeterSkip.ControlSolution, parse(0x02, *head, 104, 0xB0, 0x41)!!.skip) // type capillary, location 4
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
        assertTrue(meterError(RequestFailedException(null, 137), connected = true) is MeterError.NotPaired)
        assertTrue(meterError(RequestFailedException(null, 8), connected = true) is MeterError.Interrupted) // the link was lost
        assertTrue(meterError(RequestFailedException(null, FailCallback.REASON_TIMEOUT), connected = false) is MeterError.OutOfReach)
        assertTrue(meterError(RequestFailedException(null, FailCallback.REASON_DEVICE_NOT_SUPPORTED), connected = false) is MeterError.NotSupported)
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
        assertEquals(MeterReadiness.NotAllowed, AndroidMeterSource(app).readiness(toSearch = true))
        assertEquals(MeterReadiness.NotAllowed, AndroidMeterSource(app).readiness(toSearch = false))
    }

    @Test @Config(sdk = [30]) fun `up to Android 11 only a search needs location`() {
        org.robolectric.Shadows.shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        val adapter = app.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter
        org.robolectric.Shadows.shadowOf(adapter).setEnabled(true)
        val location = org.robolectric.Shadows.shadowOf(app.getSystemService(android.location.LocationManager::class.java))
        val source = AndroidMeterSource(app)
        assertEquals(MeterReadiness.NotAllowed, source.readiness(toSearch = true))
        assertEquals(MeterReadiness.Ready, source.readiness(toSearch = false))
        org.robolectric.Shadows.shadowOf(app as android.app.Application).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        location.setLocationEnabled(false)
        assertEquals(MeterReadiness.LocationOff, source.readiness(toSearch = true))
        assertEquals(MeterReadiness.Ready, source.readiness(toSearch = false))
        location.setLocationEnabled(true)
        assertEquals(MeterReadiness.Ready, source.readiness(toSearch = true))
    }
}

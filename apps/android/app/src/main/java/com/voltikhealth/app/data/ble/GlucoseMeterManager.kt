package com.voltikhealth.app.data.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_INDICATE
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE
import android.content.Context
import com.voltikhealth.app.domain.MeterError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import no.nordicsemi.android.ble.BleManager
import no.nordicsemi.android.ble.Request
import no.nordicsemi.android.ble.callback.FailCallback
import no.nordicsemi.android.ble.common.callback.RecordAccessControlPointResponse
import no.nordicsemi.android.ble.common.data.RecordAccessControlPointData
import no.nordicsemi.android.ble.data.Data
import no.nordicsemi.android.ble.exception.BluetoothDisabledException
import no.nordicsemi.android.ble.exception.DeviceDisconnectedException
import no.nordicsemi.android.ble.exception.InvalidRequestException
import no.nordicsemi.android.ble.exception.RequestFailedException
import no.nordicsemi.android.ble.ktx.suspend
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private fun uuid(short: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(Locale.ROOT, short))

/** The standard Glucose Profile: the measurements, and the control point that asks for the stored ones. */
internal val GLUCOSE_SERVICE = uuid(0x1808)
private val MEASUREMENT = uuid(0x2A18)
private val RECORD_ACCESS = uuid(0x2A52)
private val DEVICE_INFORMATION = uuid(0x180A)
private val MODEL = uuid(0x2A24)
private val SERIAL = uuid(0x2A25)
private val MANUFACTURER = uuid(0x2A29)
private val BATTERY_SERVICE = uuid(0x180F)
private val BATTERY_LEVEL = uuid(0x2A19)

private const val CONNECT_TIMEOUT_MS = 30_000L
/** Longer, because a meter can ask for its code while connecting. */
private const val FIRST_CONNECT_TIMEOUT_MS = 60_000L
/** A full memory is about a thousand records. */
private const val READ_TIMEOUT_MS = 90_000L
private const val DISCONNECT_TIMEOUT_MS = 3_000L
/** For one read or write, which can include a pairing that Android asks for. */
private const val STEP_TIMEOUT_MS = 40_000L
private const val PAIRING_TIMEOUT_MS = 60_000L
private const val CONNECT_RETRIES = 2
private const val RETRY_DELAY_MS = 300L

/**
 * One connection to a glucose meter, for one reading. The pairing, which the Glucose
 * Profile requires, is asked for at the start: left to the first protected operation,
 * Android would ask for it only in a notification, easy to miss.
 */
internal class GlucoseMeterManager(context: Context) : BleManager(context) {
    private var measurement: BluetoothGattCharacteristic? = null
    private var recordAccess: BluetoothGattCharacteristic? = null
    private var model: BluetoothGattCharacteristic? = null
    private var serial: BluetoothGattCharacteristic? = null
    private var manufacturer: BluetoothGattCharacteristic? = null
    private var battery: BluetoothGattCharacteristic? = null

    override fun isRequiredServiceSupported(gatt: BluetoothGatt): Boolean {
        fun find(service: UUID, characteristic: UUID, vararg properties: Int) =
            gatt.getService(service)?.getCharacteristic(characteristic)?.takeIf { c -> properties.all { c.properties and it != 0 } }
        measurement = find(GLUCOSE_SERVICE, MEASUREMENT, PROPERTY_NOTIFY)
        recordAccess = find(GLUCOSE_SERVICE, RECORD_ACCESS, PROPERTY_WRITE, PROPERTY_INDICATE)
        model = find(DEVICE_INFORMATION, MODEL)
        serial = find(DEVICE_INFORMATION, SERIAL)
        manufacturer = find(DEVICE_INFORMATION, MANUFACTURER)
        battery = find(BATTERY_SERVICE, BATTERY_LEVEL)
        return measurement != null && recordAccess != null
    }

    override fun onServicesInvalidated() {
        measurement = null
        recordAccess = null
        model = null
        serial = null
        manufacturer = null
        battery = null
    }

    @SuppressLint("MissingPermission") // a SecurityException becomes NotAllowed
    suspend fun readAll(device: BluetoothDevice, name: String?): MeterReadout {
        var connected = false
        try {
            val timeout = if (device.bondState == BluetoothDevice.BOND_BONDED) CONNECT_TIMEOUT_MS else FIRST_CONNECT_TIMEOUT_MS
            connectTo(device, timeout)
            connected = true
            return readConnected(device, name)
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive() // our caller was cancelled
            // Nobody cancelled: the library dropped the request. Left as it is, it would fail in silence.
            throw if (connected) MeterError.Interrupted(e) else MeterError.OutOfReach(e)
        } catch (e: Exception) {
            throw meterError(e, connected)
        } finally {
            // Limited, because it waits its turn behind a pairing that was left unanswered. What fails here must not hide why the reading failed.
            withContext(NonCancellable) { withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) { optional { disconnect().suspend() } } }
            close()
        }
    }

    private suspend fun readConnected(device: BluetoothDevice, name: String?): MeterReadout {
        pair(device)
        val records = Collections.synchronizedList(mutableListOf<MeterRecord>())
        val unreadable = AtomicInteger()
        // Without a handler, in the order they arrive, so every record is in the list before the answer that ends them.
        setNotificationCallback(measurement).setHandler(null).with { d, data ->
            glucoseRecord(d, data)?.let(records::add) ?: unreadable.incrementAndGet()
        }
        enableNotifications(measurement).finish()
        enableIndications(recordAccess).finish()
        // Not optional once the meter has it: with the address instead, the same meter would become another device.
        val serialNumber = serial?.let { text(it) }
        val modelName = listOfNotNull(optionalText(manufacturer), optionalText(model)).joinToString(" ")
        val batteryPercent = battery?.let { c ->
            optional { read(c)?.getIntValue(Data.FORMAT_UINT8, 0) }
        }
        val answer = waitForIndication(recordAccess)
            .trigger(writeCharacteristic(recordAccess, RecordAccessControlPointData.reportAllStoredRecords(), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT))
            .timeout(READ_TIMEOUT_MS)
            .suspend()
        if (!sentEverything(device, answer)) throw MeterError.Interrupted(IllegalStateException("record access: $answer"))
        return MeterReadout(
            serial = serialNumber ?: device.address,
            model = modelName.ifBlank { name ?: device.address },
            batteryPercent = batteryPercent?.takeIf { it in 0..100 },
            records = records.toList(),
            unreadable = unreadable.get(),
        )
    }

    /**
     * Tries again here and not with the library's retry(), which can still connect after close(), when the
     * reading was cancelled between two attempts. Android often fails the first attempt (status 133).
     */
    private suspend fun connectTo(device: BluetoothDevice, timeout: Long) {
        repeat(CONNECT_RETRIES) {
            try {
                return connect(device).timeout(timeout).suspend()
            } catch (e: RequestFailedException) {
                if (e.status == FailCallback.REASON_TIMEOUT || e.status == FailCallback.REASON_DEVICE_NOT_SUPPORTED) throw e
            } catch (e: DeviceDisconnectedException) {
                // Again.
            }
            delay(RETRY_DELAY_MS)
        }
        connect(device).timeout(timeout).suspend()
    }

    /**
     * Instead of the library's suspend() for reads and writes, which cannot be cancelled and has no limit:
     * with a meter that stops answering, signing out would wait for ever.
     */
    private suspend fun Request.finish() {
        withTimeoutOrNull(STEP_TIMEOUT_MS) {
            suspendCancellableCoroutine<Unit> { waiting ->
                done { waiting.resume(Unit) }
                    .fail { _, status ->
                        waiting.resumeWithException(
                            when (status) {
                                FailCallback.REASON_DEVICE_DISCONNECTED -> DeviceDisconnectedException()
                                FailCallback.REASON_BLUETOOTH_DISABLED -> BluetoothDisabledException()
                                else -> RequestFailedException(this@finish, status)
                            },
                        )
                    }
                    .invalid { waiting.resumeWithException(InvalidRequestException(this@finish)) }
                    .enqueue()
            }
        } ?: throw MeterError.Interrupted()
    }

    private suspend fun read(c: BluetoothGattCharacteristic): Data? {
        var data: Data? = null
        readCharacteristic(c).with { _, d -> data = d }.finish()
        return data
    }

    /**
     * Does nothing when the meter is already paired. Not the library's suspend(), which cannot be
     * cancelled: signing out would wait for as long as the question is on the screen.
     */
    @SuppressLint("MissingPermission")
    private suspend fun pair(device: BluetoothDevice) {
        // Some meters ask to pair by themselves: a second request would fail, with the first one still on the screen.
        withTimeoutOrNull(PAIRING_TIMEOUT_MS) { while (device.bondState == BluetoothDevice.BOND_BONDING) delay(RETRY_DELAY_MS) }
        askToPair()
    }

    private suspend fun askToPair() = suspendCancellableCoroutine { waiting ->
        createBondInsecure()
            .done { waiting.resume(Unit) }
            .fail { _, status ->
                waiting.resumeWithException(
                    when (status) {
                        FailCallback.REASON_REQUEST_FAILED -> MeterError.NotPaired(IllegalStateException("bond failed"))
                        FailCallback.REASON_BLUETOOTH_DISABLED -> BluetoothDisabledException()
                        else -> DeviceDisconnectedException() // the status of the connection that was lost
                    },
                )
            }
            .invalid { waiting.resumeWithException(MeterError.Interrupted()) }
            .enqueue()
    }

    /** Null when the meter left it empty, also as only zeros. */
    private suspend fun text(c: BluetoothGattCharacteristic): String? =
        read(c)?.getStringValue(0)?.trim { it.isWhitespace() || it == '\u0000' }?.takeIf { s -> s.any { it != '0' } }

    private suspend fun optionalText(c: BluetoothGattCharacteristic?): String? = c?.let { optional { text(it) } }

    /** Only to show or to report: a meter that does not answer these is read all the same. */
    private suspend fun <T> optional(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        null // the library dropped the request, as it does with a disconnection after a timeout
    } catch (e: RequestFailedException) {
        null
    } catch (e: DeviceDisconnectedException) {
        null
    } catch (e: BluetoothDisabledException) {
        null
    } catch (e: InvalidRequestException) {
        null
    }
}

/**
 * Whether the answer of the control point means that every stored record was sent. "No records"
 * counts as completed too. An error does not: there may be only half of them.
 */
internal fun sentEverything(device: BluetoothDevice, answer: Data): Boolean {
    val result = RecordAccessControlPointResponse().apply { onDataReceived(device, answer) }
    // Not wereRecordsFound(): it is also false for an error.
    return result.isValid && result.isOperationCompleted && result.requestCode == REPORT_STORED_RECORDS
}

private const val REPORT_STORED_RECORDS = 1

/** GATT_INSUFFICIENT_AUTHENTICATION and _ENCRYPTION, and the stack's "authentication failed". Not 8: a lost connection has the same number. */
private val NOT_PAIRED = setOf(5, 15, 137)

/** What the library threw, as something the person can act on. The same failure means another thing once [connected]. */
internal fun meterError(e: Exception, connected: Boolean): Exception = when {
    e is MeterError -> e
    e is SecurityException -> MeterError.NotAllowed(e)
    e is BluetoothDisabledException -> MeterError.BluetoothOff(e)
    e is InvalidRequestException -> MeterError.NotSupported(e)
    e is RequestFailedException && e.status == FailCallback.REASON_DEVICE_NOT_SUPPORTED -> MeterError.NotSupported(e)
    e is RequestFailedException && e.status in NOT_PAIRED -> MeterError.NotPaired(e)
    e is RequestFailedException || e is DeviceDisconnectedException -> if (connected) MeterError.Interrupted(e) else MeterError.OutOfReach(e)
    else -> e
}

package com.voltikhealth.app.data.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadiness
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** The phone's Bluetooth. The scanner is Android's: the Nordic library only handles connections. */
@SuppressLint("MissingPermission") // readiness() is asked first, and a SecurityException becomes NotAllowed
class AndroidMeterSource(private val context: Context) : MeterSource {
    private val adapter by lazy { context.getSystemService(BluetoothManager::class.java)?.adapter }
    /** As found: a device made from only its address may be looked for with the wrong kind of address. */
    private val found = ConcurrentHashMap<String, Pair<BluetoothDevice, String?>>()

    override fun readiness(toSearch: Boolean): MeterReadiness = when {
        adapter == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) -> MeterReadiness.Unsupported
        (toSearch || Build.VERSION.SDK_INT >= 31) && PERMISSIONS.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED } -> MeterReadiness.NotAllowed
        adapter?.isEnabled != true -> MeterReadiness.BluetoothOff
        // Up to Android 11 a search finds nothing, and says nothing, while location is off.
        toSearch && Build.VERSION.SDK_INT <= 30 && !LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java)) -> MeterReadiness.LocationOff
        else -> MeterReadiness.Ready
    }

    override fun search(): Flow<List<FoundMeter>> = scan(ScanFilter.Builder().setServiceUuid(ParcelUuid(GLUCOSE_SERVICE)).build())

    private fun scan(filter: ScanFilter): Flow<List<FoundMeter>> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner ?: throw MeterError.BluetoothOff() // null while Bluetooth is off
        val meters = linkedMapOf<String, FoundMeter>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val address = result.device.address
                val name = (result.scanRecord?.deviceName ?: meters[address]?.name)?.trim()?.ifEmpty { null }
                found[address] = result.device to name
                if (meters.put(address, FoundMeter(address, name)) != FoundMeter(address, name)) trySend(meters.values.toList())
            }

            override fun onScanFailed(errorCode: Int) {
                close(MeterError.SearchFailed(IllegalStateException("scan failed: $errorCode")))
            }
        }
        try {
            scanner.startScan(listOf(filter), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        } catch (e: SecurityException) {
            throw MeterError.NotAllowed(e)
        } catch (e: IllegalStateException) {
            throw MeterError.BluetoothOff(e)
        }
        // Android says nothing when Bluetooth or location is turned off: the search would go on for ever, finding nothing.
        launch {
            while (readiness(toSearch = true) == MeterReadiness.Ready) delay(READINESS_CHECK_MS)
            close(
                when (readiness(toSearch = true)) {
                    MeterReadiness.NotAllowed -> MeterError.NotAllowed()
                    MeterReadiness.LocationOff -> MeterError.LocationOff()
                    else -> MeterError.BluetoothOff()
                },
            )
        }
        awaitClose {
            try {
                scanner.stopScan(callback)
            } catch (e: SecurityException) {
                // Permission taken away meanwhile: Android stopped it.
            } catch (e: IllegalStateException) {
                // Bluetooth turned off meanwhile: same.
            }
        }
    }

    override suspend fun read(address: String): MeterReadout = try {
        val (device, name) = locate(address)
        GlucoseMeterManager(context).readAll(device, name)
    } catch (e: SecurityException) {
        throw MeterError.NotAllowed(e)
    }

    /** A paired meter can be called by its address. Another one must first be seen, awake and nearby. */
    private suspend fun locate(address: String): Pair<BluetoothDevice, String?> {
        val adapter = adapter ?: throw MeterError.BluetoothOff()
        if (!adapter.isEnabled) throw MeterError.BluetoothOff()
        adapter.bondedDevices.firstOrNull { it.address == address }?.let { return it to it.name }
        found[address]?.let { return it }
        withTimeoutOrNull(FIND_TIMEOUT_MS) { scan(ScanFilter.Builder().setDeviceAddress(address).build()).first() }
        return found[address] ?: throw MeterError.OutOfReach()
    }

    companion object {
        /** Asked when the person looks for a meter. Android 12 separated Bluetooth from location. */
        val PERMISSIONS: List<String> =
            if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else listOf(Manifest.permission.ACCESS_FINE_LOCATION)

        private const val READINESS_CHECK_MS = 2_000L
        private const val FIND_TIMEOUT_MS = 30_000L
    }
}

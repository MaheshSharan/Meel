package app.meel.core.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import app.meel.core.tracking.HeartRate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

private const val TAG = "HeartRateSensor"
private val SERVICE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
private val MEASUREMENT = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
private val SWITCH = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
private val FIRST_RETRY = 5.seconds
private val LONGEST_RETRY = 120.seconds
private val CONNECT_TIMEOUT = 90.seconds

/** Sensors report about once a second, so a longer silence means the connection is dead even if Android does not say so. */
private val LONGEST_SILENCE = 15.seconds

data class NearbySensor(val address: String, val name: String)

/** Chest straps and watches that speak the standard Bluetooth heart rate service. */
@SuppressLint("MissingPermission") // every entry checks isAllowed first
class HeartRateSensor @Inject constructor(@ApplicationContext private val context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    val exists get() = adapter != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    val isOn get() = adapter?.isEnabled == true
    val isAllowed get() = permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Sensors in reach, the list grows while it is collected. Fails when Android refuses to scan. */
    fun nearby(): Flow<List<NearbySensor>> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner?.takeIf { isAllowed && isOn } ?: throw IllegalStateException("Bluetooth is off or not allowed")
        val found = linkedMapOf<String, NearbySensor>()
        val callback = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name ?: context.getString(R.string.sensor_unnamed)
                found[result.device.address] = NearbySensor(result.device.address, name.take(40))
                trySend(found.values.toList())
            }

            override fun onScanFailed(code: Int) {
                close(IllegalStateException("Scan failed with code $code"))
            }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()
        scanner.startScan(listOf(filter), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        awaitClose { if (isOn && isAllowed) scanner.stopScan(callback) }
    }

    /** Beats per minute from the sensor at [address], null while there is no contact. Connects again by itself for as long as it is collected. */
    fun readings(address: String): Flow<Int?> = flow {
        var wait = FIRST_RETRY
        while (true) {
            var hasAnswered = false
            val device = adapter?.takeIf { isOn && isAllowed }?.getRemoteDevice(address)
            if (device != null) emitAll(connection(device).onEach { hasAnswered = true })
            emit(null)
            // A strap left at home should not cost battery for the whole run.
            wait = if (hasAnswered) FIRST_RETRY else (wait * 2).coerceAtMost(LONGEST_RETRY)
            delay(wait)
        }
    }.catch { Log.w(TAG, "Heart rate stopped: ${it.javaClass.simpleName}") }

    /** One connection. Ends when it is lost. */
    private fun connection(device: BluetoothDevice): Flow<Int?> = callbackFlow {
        val heard = Channel<Unit>(Channel.CONFLATED)
        launch {
            var limit = CONNECT_TIMEOUT
            while (withTimeoutOrNull(limit) { heard.receive() } != null) limit = LONGEST_SILENCE
            Log.i(TAG, "Sensor went silent")
            close()
        }
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, state: Int) {
                if (state == BluetoothProfile.STATE_CONNECTED && gatt.discoverServices()) return
                if (state == BluetoothProfile.STATE_CONNECTING) return
                Log.i(TAG, "Connection ended, status $status")
                close()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val measurement = gatt.getService(SERVICE)?.getCharacteristic(MEASUREMENT)
                if (measurement == null || !gatt.subscribe(measurement)) {
                    Log.w(TAG, "Sensor offers no heart rate, status $status")
                    close()
                }
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                heard.trySend(Unit)
                trySend(HeartRate.parse(value))
            }

            @Deprecated("Android 12 and older call this one")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                // Newer versions call both, and only one may count.
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < 33) onCharacteristicChanged(gatt, characteristic, characteristic.value ?: return)
            }
        }
        val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        awaitClose {
            if (isAllowed) gatt?.disconnect()
            gatt?.close()
        }
    }.conflate()

    private fun BluetoothGatt.subscribe(measurement: BluetoothGattCharacteristic): Boolean {
        val switch = measurement.getDescriptor(SWITCH) ?: return false
        if (!setCharacteristicNotification(measurement, true)) return false
        val on = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= 33) return writeDescriptor(switch, on) == BluetoothStatusCodes.SUCCESS
        @Suppress("DEPRECATION")
        return switch.setValue(on) && writeDescriptor(switch)
    }

    companion object {
        /** Before Android 12 Bluetooth needs no question, but finding devices needs location, which Meel already asks for. */
        val permissions = if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
}

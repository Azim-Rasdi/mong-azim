package app.timbang.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import app.timbang.core.MiScalePacket
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Listens to the Mi Body Composition Scale 2's broadcasts while the app is open.
 * The scale never connects: it advertises service data 0x181B, and the app reads it.
 * "Registering" the scale means saving its address; there is no Android pairing.
 */
class ScaleScanner(private val context: Context) {
    companion object {
        val BODY_COMPOSITION: ParcelUuid = ParcelUuid.fromString("0000181b-0000-1000-8000-00805f9b34fb")
    }

    private data class Seen(val address: String, val packet: MiScalePacket)

    /** Addresses broadcasting 0x181B, each with every packet it sends. Scanning stops when collection stops. */
    @SuppressLint("MissingPermission") // The screens ask for BLUETOOTH_SCAN (or location on Android 11 and older) first.
    private fun scan(address: String?): Flow<Seen> = callbackFlow {
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
            ?: run { close(IllegalStateException("Bluetooth is off")); return@callbackFlow }
        val filter = ScanFilter.Builder().setServiceData(BODY_COMPOSITION, null)
            .apply { if (address != null) setDeviceAddress(address) }
            .build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val data = result.scanRecord?.getServiceData(BODY_COMPOSITION) ?: return
                val packet = MiScalePacket.parse(data) ?: return
                trySend(Seen(result.device.address, packet))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Bluetooth scan failed ($errorCode)"))
            }
        }
        scanner.startScan(listOf(filter), settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    /** Packets from the registered scale only. */
    fun listen(address: String): Flow<MiScalePacket> =
        scan(address).filter { it.address.equals(address, ignoreCase = true) }.map { it.packet }

    /** Addresses that sent a stabilized reading — the setup screen lists them if more than one shows up. */
    fun discover(): Flow<String> = scan(null).filter { it.packet.stabilized }.map { it.address }.distinctUntilChanged()

    /** First-connect registration: the owner steps on the scale; the first stable broadcaster wins. */
    suspend fun firstScale(timeoutMillis: Long = 60_000): String? =
        withTimeoutOrNull(timeoutMillis) { discover().firstOrNull() }
}

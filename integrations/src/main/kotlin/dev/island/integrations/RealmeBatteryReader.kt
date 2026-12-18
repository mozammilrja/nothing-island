package dev.island.integrations

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import dev.island.model.EarbudBattery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume

/** One read from an already paired Air6 Pro. Never initiate pairing or change headset settings. */
internal object RealmeBatteryReader {
    private val service = UUID.fromString("0000079a-d102-11e1-9b23-00025b00a5a5")

    @SuppressLint("MissingPermission") // BluetoothProvider checks BLUETOOTH_CONNECT before launching.
    suspend fun read(device: BluetoothDevice): EarbudBattery? = withTimeoutOrNull(2_800L) {
        withContext(Dispatchers.IO) {
            val socket = runCatching {
                if (device.bondState != BluetoothDevice.BOND_BONDED) return@withContext null
                device.createRfcommSocketToServiceRecord(service)
            }.getOrNull() ?: return@withContext null
            try {
                suspendCancellableCoroutine { result ->
                    // A blocking connect or read only returns when the socket is closed.
                    result.invokeOnCancellation { runCatching { socket.close() } }
                    val levels = runCatching {
                        socket.connect()
                        RealmeBatteryProtocol.query(socket.inputStream, socket.outputStream)
                    }.getOrNull()
                    result.resume(levels)
                }
            } finally {
                runCatching { socket.close() }
            }
        }
    }
}

package dev.dualsense.update.bt

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.util.Log
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.WirelessReading
import dev.dualsense.update.domain.port.WirelessInfoReader
import dev.dualsense.update.protocol.ControllerInfoReader
import dev.dualsense.update.protocol.FeatureChannel
import dev.dualsense.update.protocol.HidException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/** Lê a versão por Bluetooth, quando o Android libera a função oculta para este app. */
@SuppressLint("MissingPermission") // Cada operação confere BLUETOOTH_CONNECT antes de usar o Bluetooth.
class BluetoothController(private val context: Context) : WirelessInfoReader {
    private val permitted get() = context.checkSelfPermission(BLUETOOTH_CONNECT) == PERMISSION_GRANTED

    override suspend fun read(model: ControllerModel): WirelessReading = when {
        !HidHostTransport.canRead() -> WirelessReading.Locked
        !permitted -> WirelessReading.PermissionRequired
        else -> withController(model) { WirelessReading.Read(ControllerInfoReader(FeatureChannel(it)).read()) }
            ?: WirelessReading.Failed
    }

    /** Devolve `null` se o controle não for encontrado ou não responder. */
    private suspend fun <T : Any> withController(model: ControllerModel, block: (HidHostTransport) -> T): T? {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        return try {
            withHidHost(adapter) { hidHost ->
                awaitDevice(hidHost, model)?.let { device ->
                    runInterruptible(Dispatchers.IO) { HidHostTransport(context, hidHost, device).use(block) }
                }
            }
        } catch (e: HidException) {
            Log.w(TAG, "A comunicação por Bluetooth falhou", e)
            null
        } catch (e: SecurityException) {
            // A permissão pode ser retirada no meio da operação.
            Log.w(TAG, "O Android negou o acesso ao Bluetooth", e)
            null
        }
    }

    /** O controle pode aparecer como gamepad um pouco antes de o Bluetooth o dar como conectado. */
    private suspend fun awaitDevice(hidHost: BluetoothProfile, model: ControllerModel): BluetoothDevice? {
        repeat(DEVICE_ATTEMPTS) {
            hidHost.connectedDevices.find { it.isModel(model) }?.let { return it }
            delay(DEVICE_INTERVAL_MS)
        }
        return null
    }

    private fun BluetoothDevice.isModel(model: ControllerModel): Boolean {
        val name = name.orEmpty()
        return "DualSense" in name && ("Edge" in name) == (model == ControllerModel.DUALSENSE_EDGE)
    }

    private suspend fun <T> withHidHost(adapter: BluetoothAdapter, block: suspend (BluetoothProfile) -> T): T? {
        val connected = CompletableDeferred<BluetoothProfile>()
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                // Se a espera já acabou, ninguém mais fecharia esta conexão.
                if (!connected.complete(proxy) && connected.isCancelled) adapter.closeProfileProxy(profile, proxy)
            }

            override fun onServiceDisconnected(profile: Int) = Unit
        }
        if (!adapter.getProfileProxy(context, listener, HidHostTransport.HID_HOST_PROFILE)) return null
        try {
            val proxy = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { connected.await() } ?: return null
            return try {
                block(proxy)
            } finally {
                adapter.closeProfileProxy(HidHostTransport.HID_HOST_PROFILE, proxy)
            }
        } finally {
            connected.cancel()
        }
    }

    private companion object {
        const val TAG = "BluetoothController"
        const val DEVICE_ATTEMPTS = 6
        const val DEVICE_INTERVAL_MS = 500L
        const val SERVICE_TIMEOUT_MS = 5_000L
    }
}

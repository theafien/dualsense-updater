package dev.dualsense.update.bt

import android.content.Context
import android.graphics.Color
import android.hardware.input.InputManager
import android.hardware.lights.Light
import android.hardware.lights.LightState
import android.hardware.lights.LightsManager
import android.hardware.lights.LightsRequest
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.LightTest
import dev.dualsense.update.domain.port.LightTester
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Muda a luz pela API pública do Android, que monta o report sozinha e o envia pelo canal de dados do Bluetooth.
 * O `BluetoothHidHost.sendData` faria o mesmo com os nossos bytes, mas não use: um defeito do Android 16 derruba o
 * serviço de Bluetooth a cada chamada (`HidHostService.handleMessageSendData` converte o tipo errado).
 */
class SystemLight(private val context: Context) : LightTester {

    override suspend fun run(model: ControllerModel): LightTest = withContext(Dispatchers.IO) {
        val (manager, light) = find(model) ?: return@withContext LightTest.Unavailable
        // Ao fechar a sessão, a luz volta para o Android.
        manager.openSession().use { session ->
            for (color in COLORS) {
                val state = LightState.Builder().setColor(color).build()
                session.requestLights(LightsRequest.Builder().addLight(light, state).build())
                delay(COLOR_TIME_MS)
            }
        }
        LightTest.Sent
    }

    private fun find(model: ControllerModel): Pair<LightsManager, Light>? {
        val input = context.getSystemService(InputManager::class.java)
        return input.inputDeviceIds.asSequence().mapNotNull(input::getInputDevice)
            .filter { ControllerModel.fromUsbIds(it.vendorId, it.productId) == model }
            .firstNotNullOfOrNull { device ->
                val manager = device.lightsManager
                manager.lights.find { it.hasRgbControl() }?.let { manager to it }
            }
    }

    private companion object {
        val COLORS = listOf(Color.RED, Color.GREEN, Color.MAGENTA)
        const val COLOR_TIME_MS = 2_000L
    }
}

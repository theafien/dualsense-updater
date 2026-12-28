package dev.dualsense.update.app.platform

import android.content.Context
import android.hardware.BatteryState
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import dev.dualsense.update.domain.model.Battery
import dev.dualsense.update.domain.model.ChargeState
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.WirelessController
import dev.dualsense.update.domain.port.WirelessControllerMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/** Encontra o controle pelas APIs públicas de entrada, as únicas disponíveis por Bluetooth. */
class AndroidGamepadMonitor(context: Context) : WirelessControllerMonitor {
    private val input = context.getSystemService(InputManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val state = MutableStateFlow<WirelessController?>(null)
    override val controller: StateFlow<WirelessController?> = state.asStateFlow()

    private val listener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refresh()
        override fun onInputDeviceRemoved(deviceId: Int) = refresh()
        override fun onInputDeviceChanged(deviceId: Int) = refresh()
    }
    private val poll = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, BATTERY_INTERVAL_MS)
        }
    }

    fun start() {
        stop()
        input.registerInputDeviceListener(listener, handler)
        handler.post(poll)
    }

    fun stop() {
        input.unregisterInputDeviceListener(listener)
        handler.removeCallbacks(poll)
    }

    private fun refresh() {
        state.value = input.inputDeviceIds.asSequence().mapNotNull(input::getInputDevice).firstNotNullOfOrNull {
            // O touchpad e os sensores aparecem como outros dispositivos com os mesmos números.
            if (!it.supportsSource(InputDevice.SOURCE_GAMEPAD)) return@firstNotNullOfOrNull null
            ControllerModel.fromUsbIds(it.vendorId, it.productId)
                ?.let { model -> WirelessController(model, battery(it.batteryState)) }
        }
    }

    private fun battery(state: BatteryState): Battery? {
        if (!state.isPresent || state.capacity.isNaN()) return null
        val charge = when (state.status) {
            BatteryState.STATUS_CHARGING -> ChargeState.CHARGING
            BatteryState.STATUS_FULL -> ChargeState.FULL
            else -> ChargeState.DISCHARGING
        }
        return Battery((state.capacity * 100).roundToInt(), charge)
    }

    private companion object {
        const val BATTERY_INTERVAL_MS = 30_000L
    }
}

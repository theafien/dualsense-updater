package dev.dualsense.update.app.platform

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import dev.dualsense.update.domain.model.ControllerButton
import dev.dualsense.update.domain.model.ControllerInput
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.port.ControllerInputSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Converte os eventos que a Activity recebe do controle por Bluetooth. Só captura na tela de teste. */
class GamepadEventSource : ControllerInputSource {
    private val state = MutableStateFlow(ControllerInput())
    override val input: Flow<ControllerInput> = state

    var capturing: Boolean = false
        set(value) {
            field = value
            state.value = ControllerInput()
        }

    fun onKey(event: KeyEvent): Boolean {
        if (!accepts(event.device)) return false
        val button = KEYS[event.keyCode] ?: return false
        val current = state.value
        state.value = when (event.action) {
            KeyEvent.ACTION_DOWN -> current.copy(buttons = current.buttons + button)
            KeyEvent.ACTION_UP -> current.copy(buttons = current.buttons - button)
            else -> current
        }
        return true
    }

    fun onMotion(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || !accepts(event.device)) return false
        val current = state.value
        state.value = ControllerInput(
            leftX = event.getAxisValue(MotionEvent.AXIS_X),
            leftY = event.getAxisValue(MotionEvent.AXIS_Y),
            rightX = event.getAxisValue(MotionEvent.AXIS_Z),
            rightY = event.getAxisValue(MotionEvent.AXIS_RZ),
            leftTrigger = event.trigger(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE),
            rightTrigger = event.trigger(MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS),
            buttons = current.buttons - DPAD + event.dpad(),
        )
        return true
    }

    private fun accepts(device: InputDevice?): Boolean =
        capturing && device != null && ControllerModel.fromUsbIds(device.vendorId, device.productId) != null

    private fun MotionEvent.trigger(vararg axes: Int): Float = axes.maxOf(::getAxisValue).coerceIn(0f, 1f)

    private fun MotionEvent.dpad(): Set<ControllerButton> = buildSet {
        val x = getAxisValue(MotionEvent.AXIS_HAT_X)
        val y = getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (x < -0.5f) add(ControllerButton.LEFT)
        if (x > 0.5f) add(ControllerButton.RIGHT)
        if (y < -0.5f) add(ControllerButton.UP)
        if (y > 0.5f) add(ControllerButton.DOWN)
    }

    private companion object {
        val DPAD = setOf(ControllerButton.UP, ControllerButton.DOWN, ControllerButton.LEFT, ControllerButton.RIGHT)
        val KEYS = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to ControllerButton.CROSS,
            KeyEvent.KEYCODE_BUTTON_B to ControllerButton.CIRCLE,
            KeyEvent.KEYCODE_BUTTON_X to ControllerButton.SQUARE,
            KeyEvent.KEYCODE_BUTTON_Y to ControllerButton.TRIANGLE,
            KeyEvent.KEYCODE_BUTTON_L1 to ControllerButton.L1,
            KeyEvent.KEYCODE_BUTTON_R1 to ControllerButton.R1,
            KeyEvent.KEYCODE_BUTTON_L2 to ControllerButton.L2,
            KeyEvent.KEYCODE_BUTTON_R2 to ControllerButton.R2,
            KeyEvent.KEYCODE_BUTTON_THUMBL to ControllerButton.L3,
            KeyEvent.KEYCODE_BUTTON_THUMBR to ControllerButton.R3,
            KeyEvent.KEYCODE_BUTTON_SELECT to ControllerButton.CREATE,
            KeyEvent.KEYCODE_BUTTON_START to ControllerButton.OPTIONS,
            KeyEvent.KEYCODE_BUTTON_MODE to ControllerButton.PS,
        )
    }
}

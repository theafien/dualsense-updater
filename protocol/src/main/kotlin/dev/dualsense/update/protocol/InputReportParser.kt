package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.Battery
import dev.dualsense.update.domain.model.ChargeState
import dev.dualsense.update.domain.model.ConnectionType
import dev.dualsense.update.domain.model.ControllerButton
import dev.dualsense.update.domain.model.ControllerButton.*
import dev.dualsense.update.domain.model.ControllerInput

data class InputReport(val input: ControllerInput, val battery: Battery)

/** Traduz o report de entrada. Devolve `null` para reports de outro tipo ou corrompidos. */
class InputReportParser(private val link: ConnectionType, private val hardware: Long) {

    fun parse(report: ByteArray): InputReport? {
        val base = baseOffset(report) ?: return null
        fun byte(index: Int) = report.u8(base + index)

        val buttons = buildSet {
            addAll(DPAD.getOrElse(byte(0x08) and 0x0F) { emptyList() })
            addPressed(byte(0x08) shr 4, FACE)
            addPressed(byte(0x09), SHOULDERS)
            addPressed(byte(0x0A), SYSTEM)
        }
        val input = ControllerInput(
            leftX = axis(byte(1)), leftY = axis(byte(2)),
            rightX = axis(byte(3)), rightY = axis(byte(4)),
            leftTrigger = byte(5) / 255f, rightTrigger = byte(6) / 255f,
            buttons = buttons,
        )
        return InputReport(input, battery(byte(0x35)))
    }

    private fun baseOffset(report: ByteArray): Int? = when (link) {
        ConnectionType.USB -> 0.takeIf { report.size >= 64 && report.u8(0) == 0x01 }
        ConnectionType.BLUETOOTH ->
            1.takeIf { report.size == 78 && report.u8(0) == 0x31 && HidCrc.isValid(HidCrc.INPUT, report) }
    }

    private fun battery(raw: Int): Battery {
        // Hardware antigo não informa a carga; a DLL devolve sempre 5%, o que bloqueia a atualização.
        if (hardware < MIN_HARDWARE_WITH_BATTERY) return Battery(5, ChargeState.ERROR)
        val charge = when (raw shr 4) {
            0 -> ChargeState.DISCHARGING
            1 -> ChargeState.CHARGING
            2 -> ChargeState.FULL
            else -> ChargeState.ERROR
        }
        val level = raw and 0x0F
        val percent = when {
            // O nível pode parar antes de 10 com a carga completa. A DLL mostra o nível; o driver do Linux, 100%.
            charge == ChargeState.FULL -> 100
            level < 10 -> level * 10 + 5
            level == 10 -> 100
            else -> 0
        }
        return Battery(percent, charge)
    }

    private fun axis(raw: Int): Float = ((raw - 128) / 127f).coerceIn(-1f, 1f)

    private fun MutableSet<ControllerButton>.addPressed(bits: Int, buttons: List<ControllerButton>) {
        buttons.forEachIndexed { bit, button -> if ((bits shr bit) and 1 == 1) add(button) }
    }

    private companion object {
        const val MIN_HARDWARE_WITH_BATTERY = 0x0205L
        val DPAD = listOf(
            listOf(UP), listOf(UP, RIGHT), listOf(RIGHT), listOf(DOWN, RIGHT),
            listOf(DOWN), listOf(DOWN, LEFT), listOf(LEFT), listOf(UP, LEFT),
        )
        val FACE = listOf(SQUARE, CROSS, CIRCLE, TRIANGLE)
        val SHOULDERS = listOf(L1, R1, L2, R2, CREATE, OPTIONS, L3, R3)
        val SYSTEM = listOf(PS, TOUCHPAD, MUTE)
    }
}

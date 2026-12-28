package dev.dualsense.update.domain.usecase

import dev.dualsense.update.domain.model.ChargeState
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.FirmwareVersion
import dev.dualsense.update.domain.model.UpdateBlocker

data class ReadinessPolicy(
    /** O app legado exige mais de 5%, o que na escala do controle significa 15% ou mais. */
    val minControllerBattery: Int = 15,
    /** O legado não tem equivalente: o celular alimenta o controle. Valor a calibrar. */
    val minPhoneBattery: Int = 20,
    val flashingEnabled: Boolean,
)

class EvaluateReadiness(private val policy: ReadinessPolicy) {
    operator fun invoke(
        connection: ControllerConnection,
        target: FirmwareVersion?,
        phoneBattery: Int,
    ): Set<UpdateBlocker> = buildSet {
        if (!policy.flashingEnabled) add(UpdateBlocker.FLASHING_LOCKED)
        if (phoneBattery < policy.minPhoneBattery) add(UpdateBlocker.PHONE_BATTERY_LOW)

        if (connection !is ControllerConnection.Connected) {
            add(UpdateBlocker.CONTROLLER_NOT_CONNECTED)
            return@buildSet
        }
        val series = connection.info.series
        if (series == null || series.model != connection.model) add(UpdateBlocker.UNSUPPORTED_SERIES)
        if (target != null && target <= connection.info.firmware) add(UpdateBlocker.NOT_NEWER)

        val battery = connection.battery
        when {
            battery == null || battery.charge == ChargeState.ERROR -> add(UpdateBlocker.CONTROLLER_BATTERY_UNKNOWN)
            battery.percent < policy.minControllerBattery -> add(UpdateBlocker.CONTROLLER_BATTERY_LOW)
        }
    }
}

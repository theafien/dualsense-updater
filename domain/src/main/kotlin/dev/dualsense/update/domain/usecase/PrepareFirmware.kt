package dev.dualsense.update.domain.usecase

import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FirmwareProblem
import dev.dualsense.update.domain.model.FirmwareUnavailableException
import dev.dualsense.update.domain.model.FirmwareVersion
import dev.dualsense.update.domain.port.FirmwareRepository

sealed interface PreparedFirmware {
    data class Ready(val version: FirmwareVersion) : PreparedFirmware
    data class Unavailable(val problem: FirmwareProblem) : PreparedFirmware
}

/** Deixa o arquivo baixado e validado antes de o usuário iniciar a gravação. */
class PrepareFirmware(private val firmware: FirmwareRepository) {
    suspend operator fun invoke(series: ControllerSeries): PreparedFirmware = try {
        PreparedFirmware.Ready(firmware.load(series, firmware.latestVersion(series)).version)
    } catch (e: FirmwareUnavailableException) {
        PreparedFirmware.Unavailable(e.problem)
    }
}

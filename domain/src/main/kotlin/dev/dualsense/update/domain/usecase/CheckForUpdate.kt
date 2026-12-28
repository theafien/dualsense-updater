package dev.dualsense.update.domain.usecase

import dev.dualsense.update.domain.model.ControllerInfo
import dev.dualsense.update.domain.model.FirmwareAvailability
import dev.dualsense.update.domain.model.FirmwareUnavailableException
import dev.dualsense.update.domain.port.FirmwareRepository

class CheckForUpdate(private val firmware: FirmwareRepository) {
    suspend operator fun invoke(controller: ControllerInfo): FirmwareAvailability {
        val series = controller.series ?: return FirmwareAvailability.UnsupportedSeries
        val latest = try {
            firmware.latestVersion(series)
        } catch (e: FirmwareUnavailableException) {
            return FirmwareAvailability.Unknown(e.problem)
        }
        return if (latest > controller.firmware) {
            FirmwareAvailability.UpdateAvailable(controller.firmware, latest)
        } else {
            FirmwareAvailability.UpToDate(controller.firmware)
        }
    }
}

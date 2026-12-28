package dev.dualsense.update.domain.model

/** Imagem oficial já validada. Os bytes são entregues ao controle sem alteração. */
class FirmwareImage(
    val series: ControllerSeries,
    val version: FirmwareVersion,
    private val content: ByteArray,
) {
    val size: Int get() = content.size

    /** Cópia defensiva: ninguém altera a imagem depois da validação. */
    fun toByteArray(): ByteArray = content.copyOf()
}

sealed interface FirmwareAvailability {
    data class UpdateAvailable(val installed: FirmwareVersion, val latest: FirmwareVersion) : FirmwareAvailability
    data class UpToDate(val installed: FirmwareVersion) : FirmwareAvailability
    data object UnsupportedSeries : FirmwareAvailability
    data class Unknown(val reason: FirmwareProblem) : FirmwareAvailability
}

enum class FirmwareProblem { OFFLINE, WIFI_REQUIRED, SERVER_ERROR, INVALID_FILE }

class FirmwareUnavailableException(val problem: FirmwareProblem, message: String, cause: Throwable? = null) :
    Exception(message, cause)

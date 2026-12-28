package dev.dualsense.update.domain.model

enum class UpdateStage { PREPARE, START, WRITE, VERIFY, FINALIZE, RECONNECT }

/** Motivos que impedem o início da gravação. */
enum class UpdateBlocker {
    CONTROLLER_NOT_CONNECTED,
    UNSUPPORTED_SERIES,
    CONTROLLER_BATTERY_UNKNOWN,
    CONTROLLER_BATTERY_LOW,
    PHONE_BATTERY_LOW,
    NOT_NEWER,

    /** Trava de segurança ligada até o protocolo ser validado em controles de teste. */
    FLASHING_LOCKED,
}

enum class FailureReason {
    NOT_READY,
    FIRMWARE_UNAVAILABLE,
    COMMUNICATION,
    REJECTED_BY_CONTROLLER,
    TIMEOUT,
    DID_NOT_RECONNECT,
    VERSION_NOT_INCREASED,
    UNEXPECTED,
}

data class UpdateFailure(
    val stage: UpdateStage,
    val reason: FailureReason,
    /** Código `FW-…` do app legado, quando existe um equivalente. */
    val code: String? = null,
    val blockers: Set<UpdateBlocker> = emptySet(),
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Running(val stage: UpdateStage, val percent: Int) : UpdateState
    data class Reconnecting(val permissionNeeded: Boolean) : UpdateState
    data class Completed(val model: ControllerModel, val previous: FirmwareVersion, val current: FirmwareVersion) :
        UpdateState
    data class Failed(val failure: UpdateFailure) : UpdateState

    val isActive: Boolean get() = this is Running || this is Reconnecting
}

class FlashException(
    val stage: UpdateStage,
    val reason: FailureReason,
    val code: String?,
    cause: Throwable? = null,
) : Exception("Falha em $stage: $reason ${code.orEmpty()}", cause)

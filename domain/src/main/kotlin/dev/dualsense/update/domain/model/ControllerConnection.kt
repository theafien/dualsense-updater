package dev.dualsense.update.domain.model

/** Situação do controle ligado por USB. */
sealed interface ControllerConnection {
    data object Disconnected : ControllerConnection

    /** O controle está no cabo, mas o Android ainda não liberou o acesso. */
    data class PermissionRequired(val model: ControllerModel, val dialogOpen: Boolean) : ControllerConnection

    data class Connected(
        /** Muda a cada conexão. Permite distinguir o controle que voltou do que ainda não reiniciou. */
        val sessionId: Long,
        val model: ControllerModel,
        val info: ControllerInfo,
        val battery: Battery?,
    ) : ControllerConnection

    /** O controle foi detectado, mas não respondeu à leitura inicial. */
    data class Unreadable(val model: ControllerModel) : ControllerConnection
}

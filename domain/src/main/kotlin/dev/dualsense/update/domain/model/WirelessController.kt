package dev.dualsense.update.domain.model

/** Controle pareado por Bluetooth. O Android só informa modelo e, em alguns aparelhos, bateria. */
data class WirelessController(val model: ControllerModel, val battery: Battery?)

/** Resultado da leitura da versão por Bluetooth, que depende de uma função oculta do Android. */
sealed interface WirelessReading {
    data object InProgress : WirelessReading

    /** O Android não liberou a função oculta para este app. */
    data object Locked : WirelessReading

    /** A função está liberada, mas falta a permissão de Bluetooth. */
    data object PermissionRequired : WirelessReading

    data class Read(val info: ControllerInfo) : WirelessReading

    data object Failed : WirelessReading
}

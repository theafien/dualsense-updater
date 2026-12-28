package dev.dualsense.update.domain.model

/** Tentativa de ler a versão pelo canal de dados, o mesmo que muda a luz. */
sealed interface DataChannelTest {
    data object Running : DataChannelTest

    /** O controle foi desconectado ou não tem canal de saída. */
    data object Failed : DataChannelTest

    data class Finished(
        /** O controle recebeu o pedido. Não quer dizer que o entendeu. */
        val requestSent: Boolean,
        /** Quantos reports de cada número chegaram depois do pedido. O 0x01 é o de botões. */
        val received: Map<Int, Int>,
        /** Preenchido só se o controle respondeu com o report da versão. */
        val firmware: FirmwareVersion?,
    ) : DataChannelTest
}

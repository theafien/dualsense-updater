package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.DataChannelTest

/**
 * Tenta ler a versão pelo canal de dados. O HID não prevê um pedido de leitura nele, só reports de entrada e de
 * saída, então o pedido é o número do report da versão seguido de zeros, e a resposta seria um report `0x20`.
 */
class DataChannelProbe(private val send: (ByteArray) -> Boolean, private val receive: () -> ByteArray?) {

    fun run(): DataChannelTest.Finished {
        val request = ByteArray(ControllerInfoReader.INFO_SIZE).also { it[0] = ControllerInfoReader.INFO_REPORT.toByte() }
        val sent = send(request)
        val received = sortedMapOf<Int, Int>()
        var silences = 0
        repeat(MAX_REPORTS) {
            if (silences == MAX_SILENCES) return@repeat
            val report = receive()
            if (report == null || report.isEmpty()) {
                silences++
                return@repeat
            }
            silences = 0
            received.merge(report.u8(0), 1, Int::plus)
            if (report.u8(0) == ControllerInfoReader.INFO_REPORT && report.size == ControllerInfoReader.INFO_SIZE) {
                return DataChannelTest.Finished(sent, received, ControllerInfoReader.firmwareOf(report))
            }
        }
        return DataChannelTest.Finished(sent, received, firmware = null)
    }

    internal companion object {
        /** Uns 2 segundos: o controle manda perto de 250 reports de botões por segundo no USB. */
        const val MAX_REPORTS = 500
        const val MAX_SILENCES = 10
    }
}

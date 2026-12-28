package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.ConnectionType
import java.io.ByteArrayOutputStream

/**
 * Controle simulado. Prova que o código segue o protocolo
 * documentado, não que um controle real aceita os dados.
 */
class SimulatedController(override val link: ConnectionType) : HidTransport {
    private val bluetooth = link == ConnectionType.BLUETOOTH
    private val statusId = if (bluetooth) 0xF7 else 0xF5
    private val header = ByteArrayOutputStream()
    private val body = ByteArrayOutputStream()
    private var lastCommand = -1

    val commands = mutableListOf<Int>()
    val receivedHeader: ByteArray get() = header.toByteArray()
    val receivedBody: ByteArray get() = body.toByteArray()

    /** Respostas forçadas por comando, consumidas em ordem antes do status de sucesso. */
    val scriptedStatus = mutableMapOf<Int, ArrayDeque<Int>>()
    var alwaysBusy = false
    var disconnectAfterReports = Int.MAX_VALUE
    val features = mutableMapOf<Int, ByteArray>()

    override fun setFeature(report: ByteArray) {
        if (commands.size >= disconnectAfterReports) throw HidException("desconectado")
        check(report.size == if (bluetooth) 547 else 64)
        check(report.u8(0) == if (bluetooth) 0xF6 else 0xF4)
        if (bluetooth) check(HidCrc.isValid(HidCrc.FEATURE_SET, report)) { "CRC" }
        lastCommand = report.u8(1)
        commands += lastCommand
        val length = if (bluetooth) report.u16(2) else report.u8(2)
        val start = if (bluetooth) 4 else 3
        when (lastCommand) {
            0 -> header.write(report, start, length)
            1 -> body.write(report, start, length)
            else -> check(length == 0)
        }
    }

    override fun getFeature(reportId: Int, length: Int): ByteArray {
        if (commands.size >= disconnectAfterReports) throw HidException("desconectado")
        val report = features[reportId]?.copyOf(length) ?: ByteArray(length).also {
            if (reportId != statusId) throw HidException("Report não suportado")
            it[0] = reportId.toByte()
            it[1] = lastCommand.toByte()
            it[2] = (if (alwaysBusy) 0x10 else scriptedStatus[lastCommand]?.removeFirstOrNull() ?: 0).toByte()
        }
        if (bluetooth) HidCrc.sign(HidCrc.FEATURE_GET, report)
        return report
    }
}

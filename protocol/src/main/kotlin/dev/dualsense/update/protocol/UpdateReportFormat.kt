package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.ConnectionType

/** Diferenças de formato entre as conexões. O fluxo de gravação é o mesmo nas duas. */
internal class UpdateReportFormat private constructor(
    val commandId: Int,
    val commandSize: Int,
    val statusId: Int,
    val statusSize: Int,
    val maxData: Int,
    private val lengthBytes: Int,
) {
    fun command(command: Int, data: ByteArray = EMPTY, offset: Int = 0, length: Int = 0): ByteArray {
        require(length in 0..maxData)
        return ByteArray(commandSize).also { report ->
            report[0] = commandId.toByte()
            report[1] = command.toByte()
            for (i in 0 until lengthBytes) report[2 + i] = (length shr (8 * i)).toByte()
            data.copyInto(report, 2 + lengthBytes, offset, offset + length)
        }
    }

    companion object {
        private val EMPTY = ByteArray(0)
        private val USB = UpdateReportFormat(0xF4, 64, 0xF5, 64, maxData = 57, lengthBytes = 1)
        private val BLUETOOTH = UpdateReportFormat(0xF6, 547, 0xF7, 8, maxData = 539, lengthBytes = 2)

        fun of(link: ConnectionType) = when (link) {
            ConnectionType.USB -> USB
            ConnectionType.BLUETOOTH -> BLUETOOTH
        }
    }
}

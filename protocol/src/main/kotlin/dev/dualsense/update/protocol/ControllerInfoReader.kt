package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.ControllerInfo
import dev.dualsense.update.domain.model.FirmwareVersion

class ControllerInfoReader(private val channel: FeatureChannel) {
    fun read(): ControllerInfo {
        val report = channel.get(INFO_REPORT, INFO_SIZE)
        return ControllerInfo(
            seriesCode = report.u16(0x16),
            hardware = report.u32(0x18),
            firmware = firmwareOf(report),
            // O endereço é só informativo: a falta dele não impede a atualização.
            bluetoothAddress = try { readAddress() } catch (_: HidException) { null },
        )
    }

    private fun readAddress(): String {
        val report = channel.get(ADDRESS_REPORT, ADDRESS_SIZE)
        return (6 downTo 1).joinToString(":") { "%02X".format(report.u8(it)) }
    }

    internal companion object {
        const val INFO_REPORT = 0x20
        const val INFO_SIZE = 64
        private const val ADDRESS_REPORT = 0x09
        private const val ADDRESS_SIZE = 20

        fun firmwareOf(report: ByteArray) = FirmwareVersion(report.u16(0x2C))
    }
}

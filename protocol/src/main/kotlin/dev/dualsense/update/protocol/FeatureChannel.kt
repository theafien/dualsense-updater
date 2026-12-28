package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.ConnectionType

/** Assina e confere o CRC no Bluetooth. No USB apenas repassa. */
class FeatureChannel(private val transport: HidTransport) {
    val link: ConnectionType get() = transport.link

    fun set(report: ByteArray) {
        if (link == ConnectionType.BLUETOOTH) HidCrc.sign(HidCrc.FEATURE_SET, report)
        transport.setFeature(report)
    }

    fun get(reportId: Int, length: Int): ByteArray {
        val report = transport.getFeature(reportId, length)
        if (link == ConnectionType.BLUETOOTH && !HidCrc.isValid(HidCrc.FEATURE_GET, report)) {
            throw HidException("CRC inválido no report 0x%02X".format(reportId))
        }
        return report
    }
}

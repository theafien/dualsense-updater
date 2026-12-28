package dev.dualsense.update.usb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import dev.dualsense.update.domain.model.ConnectionType
import dev.dualsense.update.domain.model.ControllerInfo
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.port.FlashProgress
import dev.dualsense.update.protocol.ControllerInfoReader
import dev.dualsense.update.protocol.FeatureChannel
import dev.dualsense.update.protocol.FirmwareUpdater
import dev.dualsense.update.protocol.HidException
import dev.dualsense.update.protocol.InputReport
import dev.dualsense.update.protocol.InputReportParser

/** Um controle aberto. As chamadas bloqueiam a thread e não podem ser simultâneas. */
internal class UsbControllerSession private constructor(
    val id: Long,
    val deviceName: String,
    val model: ControllerModel,
    private val transport: UsbHidTransport,
) : AutoCloseable {
    private val channel = FeatureChannel(transport)
    val info: ControllerInfo = ControllerInfoReader(channel).read()
    private val parser = InputReportParser(ConnectionType.USB, info.hardware)

    fun readInput(): InputReport? = transport.readInput()?.let(parser::parse)

    fun flash(image: FirmwareImage, progress: FlashProgress) = FirmwareUpdater(channel).run(image, progress)

    fun probeDataChannel(): DataChannelTest =
        if (transport.hasOutputEndpoint) transport.probeDataChannel() else DataChannelTest.Failed

    override fun close() = transport.close()

    companion object {
        /** Lança [HidException] se o controle não abrir ou não responder. */
        fun open(usb: UsbManager, device: UsbDevice, model: ControllerModel, id: Long): UsbControllerSession {
            val connection = usb.openDevice(device) ?: throw HidException("O Android não abriu o dispositivo")
            val transport = try {
                UsbHidTransport(device, connection)
            } catch (e: HidException) {
                connection.close()
                throw e
            }
            return try {
                UsbControllerSession(id, device.deviceName, model, transport)
            } catch (e: HidException) {
                transport.close()
                throw e
            }
        }
    }
}

package dev.dualsense.update.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import dev.dualsense.update.domain.model.ConnectionType
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.protocol.DataChannelProbe
import dev.dualsense.update.protocol.HidException
import dev.dualsense.update.protocol.HidTransport

/** Feature reports e leitura de entrada pela API USB Host. Todas as chamadas bloqueiam a thread. */
internal class UsbHidTransport(device: UsbDevice, private val connection: UsbDeviceConnection) :
    HidTransport, AutoCloseable {
    override val link = ConnectionType.USB

    // O controle também expõe áudio, por isso a escolha é pela classe e não pela posição.
    private val hid: UsbInterface = (0 until device.interfaceCount).map(device::getInterface)
        .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_HID }
        ?: throw HidException("O dispositivo não tem interface HID")

    private val inputEndpoint = (0 until hid.endpointCount).map(hid::getEndpoint).firstOrNull {
        it.type == UsbConstants.USB_ENDPOINT_XFER_INT && it.direction == UsbConstants.USB_DIR_IN
    } ?: throw HidException("O dispositivo não tem endpoint de entrada")

    private val outputEndpoint = (0 until hid.endpointCount).map(hid::getEndpoint).firstOrNull {
        it.type == UsbConstants.USB_ENDPOINT_XFER_INT && it.direction == UsbConstants.USB_DIR_OUT
    }

    val hasOutputEndpoint: Boolean get() = outputEndpoint != null

    init {
        if (!connection.claimInterface(hid, true)) throw HidException("Interface HID ocupada")
    }

    override fun setFeature(report: ByteArray) {
        val id = report[0].toInt() and 0xFF
        val sent = connection.controlTransfer(
            REQUEST_TYPE_OUT, SET_REPORT, FEATURE or id, hid.id, report, report.size, CONTROL_TIMEOUT_MS,
        )
        if (sent != report.size) throw HidException("SET_REPORT 0x%02X devolveu %d".format(id, sent))
    }

    /** Pede a versão pelos endpoints de interrupção, sem usar o de controle. */
    fun probeDataChannel(): DataChannelTest = DataChannelProbe(::send) {
        val report = ByteArray(INPUT_SIZE)
        val read = connection.bulkTransfer(inputEndpoint, report, report.size, INPUT_TIMEOUT_MS)
        if (read > 0) report.copyOf(read) else null
    }.run()

    private fun send(bytes: ByteArray): Boolean =
        connection.bulkTransfer(outputEndpoint, bytes, bytes.size, OUTPUT_TIMEOUT_MS) == bytes.size

    override fun getFeature(reportId: Int, length: Int): ByteArray {
        val report = ByteArray(length)
        val read = connection.controlTransfer(
            REQUEST_TYPE_IN, GET_REPORT, FEATURE or reportId, hid.id, report, length, CONTROL_TIMEOUT_MS,
        )
        if (read != length || (report[0].toInt() and 0xFF) != reportId) {
            throw HidException("GET_REPORT 0x%02X devolveu %d".format(reportId, read))
        }
        return report
    }

    /** `null` quando nenhum report completo chega dentro do limite. */
    fun readInput(): ByteArray? {
        val report = ByteArray(INPUT_SIZE)
        val read = connection.bulkTransfer(inputEndpoint, report, report.size, INPUT_TIMEOUT_MS)
        return report.takeIf { read == INPUT_SIZE }
    }

    override fun close() {
        connection.releaseInterface(hid)
        connection.close()
    }

    private companion object {
        const val REQUEST_TYPE_OUT = 0x21 // classe, interface, do celular para o controle
        const val REQUEST_TYPE_IN = 0xA1 // classe, interface, do controle para o celular
        const val SET_REPORT = 0x09
        const val GET_REPORT = 0x01
        const val FEATURE = 0x0300
        const val INPUT_SIZE = 64
        const val CONTROL_TIMEOUT_MS = 5_000
        const val INPUT_TIMEOUT_MS = 100
        const val OUTPUT_TIMEOUT_MS = 1_000
    }
}

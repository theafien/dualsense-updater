package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.Battery
import dev.dualsense.update.domain.model.ChargeState
import dev.dualsense.update.domain.model.ConnectionType
import dev.dualsense.update.domain.model.ControllerButton
import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FirmwareVersion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

class ReportsTest {
    private val hardware = 0x0600L

    private fun usbInput(edit: ByteArray.() -> Unit = {}) = ByteArray(64).apply {
        this[0] = 0x01
        for (i in 1..4) this[i] = 0x80.toByte()
        this[0x08] = 0x08
        edit()
    }

    private fun parseUsb(hw: Long = hardware, edit: ByteArray.() -> Unit) =
        InputReportParser(ConnectionType.USB, hw).parse(usbInput(edit))!!

    @ParameterizedTest
    @EnumSource(ConnectionType::class)
    fun `le serie, versao, hardware e endereco`(link: ConnectionType) {
        val controller = SimulatedController(link)
        controller.features[0x20] = ByteArray(64).apply {
            this[0] = 0x20
            this[0x16] = 0x44
            this[0x18] = 0x16; this[0x19] = 0x02; this[0x1B] = 0x01
            this[0x2C] = 0x17; this[0x2D] = 0x02
        }
        controller.features[0x09] = ByteArray(20).apply {
            this[0] = 0x09
            for (i in 1..6) this[i] = (0xA0 + i).toByte()
        }
        val info = ControllerInfoReader(FeatureChannel(controller)).read()
        assertEquals(ControllerSeries.SERIES_0044, info.series)
        assertEquals(FirmwareVersion(0x0217), info.firmware)
        assertEquals(0x01000216L, info.hardware)
        assertEquals("A6:A5:A4:A3:A2:A1", info.bluetoothAddress)
    }

    @Test
    fun `endereco ausente nao impede a leitura`() {
        val controller = SimulatedController(ConnectionType.USB)
        controller.features[0x20] = ByteArray(64).apply { this[0] = 0x20 }
        val info = ControllerInfoReader(FeatureChannel(controller)).read()
        assertNull(info.bluetoothAddress)
        assertNull(info.series)
    }

    @Test
    fun `crc confere com o valor padrao do CRC32`() {
        // CRC32("123456789") = 0xCBF43926; o primeiro byte entra como semente.
        val report = "23456789".toByteArray() + ByteArray(4)
        HidCrc.sign('1'.code, report)
        assertEquals(0xCBF43926L, report.u32(8))
        assertTrue(HidCrc.isValid('1'.code, report))
        report[0] = 0
        assertFalse(HidCrc.isValid('1'.code, report))
    }

    @Test
    fun `get por Bluetooth recusa crc errado`() {
        val transport = object : HidTransport {
            override val link = ConnectionType.BLUETOOTH
            override fun setFeature(report: ByteArray) = Unit
            override fun getFeature(reportId: Int, length: Int) = ByteArray(length)
        }
        assertThrows<HidException> { FeatureChannel(transport).get(0x20, 64) }
    }

    @ParameterizedTest
    @CsvSource(
        "0, 5, DISCHARGING", "9, 95, DISCHARGING", "26, 100, CHARGING", "42, 100, FULL",
        "40, 100, FULL", "24, 85, CHARGING", "8, 85, DISCHARGING",
        "17, 15, CHARGING", "241, 15, ERROR", "11, 0, DISCHARGING",
    )
    fun `traduz bateria e carga`(raw: Int, percent: Int, charge: ChargeState) {
        assertEquals(Battery(percent, charge), parseUsb { this[0x35] = raw.toByte() }.battery)
    }

    @Test
    fun `hardware antigo informa bateria desconhecida`() {
        assertEquals(Battery(5, ChargeState.ERROR), parseUsb(hw = 0x0204) { this[0x35] = 0x0A }.battery)
    }

    @Test
    fun `traduz botoes, gatilhos e eixos`() {
        val input = parseUsb {
            this[1] = 0xFF.toByte(); this[2] = 0
            this[6] = 0xFF.toByte()
            this[0x08] = 0x21 // cruz + cima-direita
            this[0x09] = 0x42 // R1 + L3
            this[0x0A] = 0x05 // PS + mudo
        }.input
        assertEquals(1f, input.leftX)
        assertEquals(-1f, input.leftY)
        assertEquals(0f, input.rightX)
        assertEquals(1f, input.rightTrigger)
        assertEquals(
            setOf(
                ControllerButton.CROSS, ControllerButton.UP, ControllerButton.RIGHT, ControllerButton.R1,
                ControllerButton.L3, ControllerButton.PS, ControllerButton.MUTE,
            ),
            input.buttons,
        )
    }

    @Test
    fun `report Bluetooth vem deslocado em um byte e com crc`() {
        val report = ByteArray(78)
        report[0] = 0x31
        usbInput { this[0x08] = 0x18; this[0x35] = 0x07 }.copyInto(report, 2, 1)
        HidCrc.sign(HidCrc.INPUT, report)
        val parser = InputReportParser(ConnectionType.BLUETOOTH, hardware)
        val parsed = parser.parse(report)!!
        assertEquals(setOf(ControllerButton.SQUARE), parsed.input.buttons)
        assertEquals(75, parsed.battery.percent)
        report[9] = 0
        assertNull(parser.parse(report))
    }

    @Test
    fun `ignora outros reports`() {
        assertNull(InputReportParser(ConnectionType.USB, hardware).parse(ByteArray(64)))
        assertNull(InputReportParser(ConnectionType.USB, hardware).parse(byteArrayOf(1)))
    }
}

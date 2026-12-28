package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.FirmwareVersion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DataChannelProbeTest {
    private val buttons = ByteArray(64).also { it[0] = 0x01 }

    @Test
    fun `sem resposta, so conta os reports de botoes`() {
        val requests = mutableListOf<ByteArray>()
        val result = DataChannelProbe({ requests.add(it) }, { buttons }).run()
        assertTrue(result.requestSent)
        assertEquals(mapOf(0x01 to DataChannelProbe.MAX_REPORTS), result.received)
        assertNull(result.firmware)
        assertEquals(listOf(0x20) + List(63) { 0 }, requests.single().map { it.toInt() })
    }

    @Test
    fun `le a versao se o controle responder`() {
        val answer = ByteArray(64).apply {
            this[0] = 0x20
            this[0x2C] = 0x30
            this[0x2D] = 0x06
        }
        val queue = ArrayDeque(listOf(buttons, answer))
        val result = DataChannelProbe({ true }, { queue.removeFirstOrNull() }).run()
        assertEquals(FirmwareVersion(0x0630), result.firmware)
    }

    @Test
    fun `para cedo se o controle ficar em silencio`() {
        var reads = 0
        val result = DataChannelProbe({ false }, { reads++; null }).run()
        assertFalse(result.requestSent)
        assertEquals(DataChannelProbe.MAX_SILENCES, reads)
    }
}

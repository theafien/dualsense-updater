package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.ConnectionType
import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FailureReason
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FirmwareVersion
import dev.dualsense.update.domain.model.FlashException
import dev.dualsense.update.domain.model.UpdateStage
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class FirmwareUpdaterTest {
    private val content = Random(1).nextBytes(29 * FirmwareUpdater.BLOCK_SIZE)
    private val image = FirmwareImage(ControllerSeries.SERIES_0004, FirmwareVersion(0x0630), content)
    private val time = TestTimeSource()

    private fun updater(controller: SimulatedController) =
        FirmwareUpdater(FeatureChannel(controller), timeSource = time, sleep = { time += it })

    private fun failure(controller: SimulatedController) =
        assertThrows<FlashException> { updater(controller).run(image) { _, _ -> } }

    @ParameterizedTest
    @EnumSource(ConnectionType::class)
    fun `entrega a imagem intacta e na ordem do protocolo`(link: ConnectionType) {
        val controller = SimulatedController(link)
        val progress = mutableListOf<Pair<UpdateStage, Int>>()

        updater(controller).run(image) { stage, percent -> progress += stage to percent }

        assertArrayEquals(content.copyOf(256), controller.receivedHeader)
        assertArrayEquals(content, controller.receivedBody)
        val reportsPerBlock = if (link == ConnectionType.USB) 575 else 61
        assertEquals(29 * reportsPerBlock, controller.commands.count { it == 1 })
        assertEquals(controller.commands.sorted(), controller.commands)
        assertEquals(listOf(2, 3), controller.commands.takeLast(2))
        assertEquals(UpdateStage.WRITE to 100, progress.last { it.first == UpdateStage.WRITE })
        assertEquals(progress.map { it.second }, progress.map { it.second }.sorted())
    }

    @Test
    fun `espera enquanto o controle esta ocupado`() {
        val controller = SimulatedController(ConnectionType.USB)
        controller.scriptedStatus[0] = ArrayDeque(listOf(0x04, 0x10, 0x00))
        controller.scriptedStatus[1] = ArrayDeque(listOf(0x01, 0x10, 0x03))
        controller.scriptedStatus[2] = ArrayDeque(listOf(0x10, 0x10, 0x00))

        updater(controller).run(image) { _, _ -> }

        assertArrayEquals(content, controller.receivedBody)
    }

    @ParameterizedTest
    @CsvSource(
        "0, 1, START, FW-000004-1", "0, 5, START, FW-000004-4", "0, 255, START, FW-000004-7",
        "1, 2, WRITE, FW-000006-1", "1, 4, WRITE, FW-000006-2",
        "2, 1, VERIFY, FW-000008-1", "2, 4, VERIFY, FW-000008-4", "2, 119, VERIFY, FW-000000-1",
    )
    fun `traduz a recusa do controle e encerra a sessao`(command: Int, status: Int, stage: UpdateStage, code: String) {
        val controller = SimulatedController(ConnectionType.USB)
        controller.scriptedStatus[command] = ArrayDeque(listOf(status))

        val error = failure(controller)

        assertEquals(stage, error.stage)
        assertEquals(FailureReason.REJECTED_BY_CONTROLLER, error.reason)
        assertEquals(code, error.code)
        assertEquals(3, controller.commands.last())
    }

    @Test
    fun `cabo solto no meio da gravacao vira erro de comunicacao`() {
        val controller = SimulatedController(ConnectionType.USB).apply { disconnectAfterReports = 1000 }
        val error = failure(controller)
        assertEquals(UpdateStage.WRITE, error.stage)
        assertEquals(FailureReason.COMMUNICATION, error.reason)
        assertEquals("FW-000007-5", error.code)
    }

    @Test
    fun `controle sem resposta termina por tempo, sem comando extra`() {
        val controller = SimulatedController(ConnectionType.USB).apply { alwaysBusy = true }
        val error = failure(controller)
        assertEquals(FailureReason.TIMEOUT, error.reason)
        assertNull(error.code)
        assertEquals(setOf(0), controller.commands.toSet())
    }

    @Test
    fun `recusa imagem que nao fecha blocos de 32 KB`() {
        val controller = SimulatedController(ConnectionType.USB)
        val short = FirmwareImage(image.series, image.version, ByteArray(1000))
        assertThrows<IllegalArgumentException> { updater(controller).run(short) { _, _ -> } }
        assertEquals(emptyList<Int>(), controller.commands)
    }

    @Test
    fun `pausas do legado sao respeitadas`() {
        val pauses = mutableListOf<Long>()
        FirmwareUpdater(FeatureChannel(SimulatedController(ConnectionType.USB)), sleep = { pauses += it.inWholeMilliseconds })
            .run(image) { _, _ -> }
        assertEquals(listOf(50L) + List(29) { 10L }, pauses)
        assertEquals(10.milliseconds.inWholeMilliseconds, pauses.last())
    }
}

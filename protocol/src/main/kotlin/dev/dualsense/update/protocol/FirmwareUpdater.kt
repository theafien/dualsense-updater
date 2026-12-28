package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.FailureReason
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FlashException
import dev.dualsense.update.domain.model.UpdateStage
import dev.dualsense.update.domain.port.FlashProgress
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Grava uma imagem no controle: Start, Write, Verify e Finalize.
 *
 * A chamada bloqueia a thread até o fim e não deve ser interrompida no meio.
 */
class FirmwareUpdater(
    private val channel: FeatureChannel,
    /** Limite por consulta de status. Valor inicial, a calibrar em controles reais. */
    private val statusTimeout: Duration = 30.seconds,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val sleep: (Duration) -> Unit = { Thread.sleep(it.inWholeMilliseconds) },
) {
    private val format = UpdateReportFormat.of(channel.link)

    fun run(image: FirmwareImage, progress: FlashProgress) {
        val bytes = image.toByteArray()
        require(bytes.size % BLOCK_SIZE == 0 && bytes.size > HEADER_SIZE) { "Imagem com tamanho inválido" }

        step(UpdateStage.START) {
            progress.onProgress(UpdateStage.START, 0)
            sendHeader(bytes)
        }
        step(UpdateStage.WRITE) {
            for (offset in bytes.indices step BLOCK_SIZE) {
                writeBlock(bytes, offset)
                progress.onProgress(UpdateStage.WRITE, ((offset + BLOCK_SIZE).toLong() * 100 / bytes.size).toInt())
                sleep(BLOCK_PAUSE)
            }
        }
        step(UpdateStage.VERIFY) {
            progress.onProgress(UpdateStage.VERIFY, 100)
            channel.set(format.command(VERIFY))
            awaitStatus(VERIFY, busy = setOf(0x10), done = setOf(0x00), interval = SLOW_POLL)
        }
        step(UpdateStage.FINALIZE) {
            progress.onProgress(UpdateStage.FINALIZE, 100)
            channel.set(format.command(FINALIZE)) // o controle reinicia e não responde a esta etapa
        }
    }

    private fun sendHeader(bytes: ByteArray) {
        sendChunks(START, bytes, 0, HEADER_SIZE) { first -> if (first) sleep(FIRST_REPORT_PAUSE) }
        awaitStatus(START, busy = setOf(0x04, 0x10), done = setOf(0x00), interval = SLOW_POLL)
    }

    private fun writeBlock(bytes: ByteArray, offset: Int) = sendChunks(WRITE, bytes, offset, BLOCK_SIZE) {
        awaitStatus(WRITE, busy = setOf(0x01, 0x10), done = setOf(0x00, 0x03), interval = FAST_POLL)
    }

    private inline fun sendChunks(
        command: Int, bytes: ByteArray, offset: Int, total: Int, afterEach: (first: Boolean) -> Unit,
    ) {
        for (sent in 0 until total step format.maxData) {
            val length = minOf(format.maxData, total - sent)
            channel.set(format.command(command, bytes, offset + sent, length))
            afterEach(sent == 0)
        }
    }

    private fun awaitStatus(command: Int, busy: Set<Int>, done: Set<Int>, interval: Duration) {
        val start = timeSource.markNow()
        while (true) {
            val report = channel.get(format.statusId, format.statusSize)
            if (report.u8(1) != command) throw HidException("Status de outra etapa: ${report.u8(1)}")
            val status = report.u8(2)
            if (status in done) return
            if (status !in busy) throw StatusException(status)
            if (start.elapsedNow() > statusTimeout) throw HidTimeoutException("Sem resposta na etapa $command")
            sleep(interval)
        }
    }

    private inline fun step(stage: UpdateStage, block: () -> Unit) {
        try {
            block()
        } catch (e: StatusException) {
            releaseController(stage)
            throw FlashException(
                stage, FailureReason.REJECTED_BY_CONTROLLER, UpdateErrorCodes.forStatus(stage, e.status), e,
            )
        } catch (e: HidTimeoutException) {
            // Sem equivalente no legado. Nenhum comando extra vai para um controle que não responde.
            throw FlashException(stage, FailureReason.TIMEOUT, null, e)
        } catch (e: HidException) {
            releaseController(stage)
            throw FlashException(stage, FailureReason.COMMUNICATION, UpdateErrorCodes.forCommunication(stage), e)
        }
    }

    /** Como o app legado, encerra a sessão após um erro, se o controle ainda estiver acessível. */
    private fun releaseController(stage: UpdateStage) {
        if (stage == UpdateStage.FINALIZE) return
        try {
            channel.set(format.command(FINALIZE))
        } catch (_: HidException) {
            // O controle já saiu; o erro original é o que importa.
        }
    }

    private class StatusException(val status: Int) : Exception("Status 0x%02X".format(status))

    companion object {
        const val HEADER_SIZE = 256
        const val BLOCK_SIZE = 32_768

        private const val START = 0
        private const val WRITE = 1
        private const val VERIFY = 2
        private const val FINALIZE = 3

        private val FIRST_REPORT_PAUSE = 50.milliseconds
        private val BLOCK_PAUSE = 10.milliseconds
        private val SLOW_POLL = 10.milliseconds
        private val FAST_POLL = 1.milliseconds
    }
}

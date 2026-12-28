package dev.dualsense.update.domain.usecase

import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.FailureReason
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FirmwareUnavailableException
import dev.dualsense.update.domain.model.FirmwareVersion
import dev.dualsense.update.domain.model.FlashException
import dev.dualsense.update.domain.model.UpdateFailure
import dev.dualsense.update.domain.model.UpdateStage
import dev.dualsense.update.domain.model.UpdateState
import dev.dualsense.update.domain.port.ControllerMonitor
import dev.dualsense.update.domain.port.FirmwareFlasher
import dev.dualsense.update.domain.port.FirmwareRepository
import dev.dualsense.update.domain.port.PhoneBattery
import dev.dualsense.update.domain.port.UpdateJournal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Orquestra a atualização completa. Só informa sucesso depois de reler a versão do controle. */
class UpdateFirmware(
    private val monitor: ControllerMonitor,
    private val firmware: FirmwareRepository,
    private val flasher: FirmwareFlasher,
    private val phoneBattery: PhoneBattery,
    private val journal: UpdateJournal,
    private val evaluateReadiness: EvaluateReadiness,
    private val awaitReconnection: AwaitReconnection,
) {
    operator fun invoke(): Flow<UpdateState> = flow {
        emit(UpdateState.Running(UpdateStage.PREPARE, 0))

        val target = findTarget() ?: return@flow
        val image = loadImage(target) ?: return@flow

        // As condições são conferidas de novo aqui: o download pode ter demorado.
        val connection = monitor.connection.value
        val blockers = evaluateReadiness(connection, image.version, phoneBattery.percent())
        if (blockers.isNotEmpty() || connection !is ControllerConnection.Connected ||
            connection.info.series != image.series
        ) {
            fail(UpdateFailure(UpdateStage.PREPARE, FailureReason.NOT_READY, blockers = blockers))
            return@flow
        }

        journal.markStarted()
        try {
            emitAll(flashAndConfirm(connection, image))
        } finally {
            // Se o processo morrer, esta linha não roda e o app avisa na próxima abertura.
            withContext(NonCancellable) { journal.markFinished() }
        }
    }

    private class Target(val connection: ControllerConnection.Connected, val version: FirmwareVersion)

    private suspend fun FlowCollector<UpdateState>.findTarget(): Target? {
        val connection = monitor.connection.value
        val blockers = evaluateReadiness(connection, target = null, phoneBattery.percent())
        val series = (connection as? ControllerConnection.Connected)?.info?.series
        if (blockers.isNotEmpty() || series == null) {
            fail(UpdateFailure(UpdateStage.PREPARE, FailureReason.NOT_READY, blockers = blockers))
            return null
        }
        return catchingFirmware { Target(connection, firmware.latestVersion(series)) }
    }

    private suspend fun FlowCollector<UpdateState>.loadImage(target: Target): FirmwareImage? =
        catchingFirmware { firmware.load(checkNotNull(target.connection.info.series), target.version) }

    private suspend fun <T> FlowCollector<UpdateState>.catchingFirmware(block: suspend () -> T): T? = try {
        block()
    } catch (_: FirmwareUnavailableException) {
        fail(UpdateFailure(UpdateStage.PREPARE, FailureReason.FIRMWARE_UNAVAILABLE))
        null
    }

    private fun flashAndConfirm(before: ControllerConnection.Connected, image: FirmwareImage): Flow<UpdateState> =
        channelFlow {
            try {
                flasher.flash(before.sessionId, image) { stage, percent ->
                    trySend(UpdateState.Running(stage, percent))
                }
            } catch (e: FlashException) {
                send(UpdateState.Failed(UpdateFailure(e.stage, e.reason, e.code)))
                return@channelFlow
            }

            send(UpdateState.Reconnecting(permissionNeeded = false))
            val after = awaitReconnection(before.sessionId) { send(UpdateState.Reconnecting(it)) }
            send(outcome(before, after))
        }

    private fun outcome(before: ControllerConnection.Connected, after: ControllerConnection.Connected?): UpdateState =
        when {
            after == null -> UpdateState.Failed(
                UpdateFailure(UpdateStage.RECONNECT, FailureReason.DID_NOT_RECONNECT, CODE_DISCONNECTED),
            )
            after.info.firmware <= before.info.firmware -> UpdateState.Failed(
                UpdateFailure(UpdateStage.RECONNECT, FailureReason.VERSION_NOT_INCREASED, CODE_VERSION_NOT_INCREASED),
            )
            else -> UpdateState.Completed(after.model, before.info.firmware, after.info.firmware)
        }

    private suspend fun FlowCollector<UpdateState>.fail(failure: UpdateFailure) = emit(UpdateState.Failed(failure))

    private companion object {
        const val CODE_DISCONNECTED = "FW-000000-2"
        const val CODE_VERSION_NOT_INCREASED = "FW-000011-1"
    }
}

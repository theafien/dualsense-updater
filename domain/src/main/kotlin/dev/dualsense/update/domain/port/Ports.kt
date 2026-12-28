package dev.dualsense.update.domain.port

import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.ControllerInput
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FirmwareVersion
import dev.dualsense.update.domain.model.LightTest
import dev.dualsense.update.domain.model.UpdateStage
import dev.dualsense.update.domain.model.WirelessController
import dev.dualsense.update.domain.model.WirelessReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ControllerMonitor {
    val connection: StateFlow<ControllerConnection>
}

interface ControllerInputSource {
    val input: Flow<ControllerInput>
}

fun interface FlashProgress {
    fun onProgress(stage: UpdateStage, percent: Int)
}

/** Grava a imagem no controle da sessão indicada. Lança `FlashException` em falha. */
interface FirmwareFlasher {
    suspend fun flash(sessionId: Long, image: FirmwareImage, progress: FlashProgress)
}

/** As duas operações lançam `FirmwareUnavailableException` em falha. */
interface FirmwareRepository {
    suspend fun latestVersion(series: ControllerSeries): FirmwareVersion
    suspend fun load(series: ControllerSeries, version: FirmwareVersion): FirmwareImage
}

fun interface PhoneBattery {
    fun percent(): Int
}

/** Marca uma gravação em andamento, para o app perceber que foi encerrado no meio dela. */
interface UpdateJournal {
    suspend fun markStarted()
    suspend fun markFinished()
    suspend fun wasInterrupted(): Boolean
}

interface WirelessControllerMonitor {
    val controller: StateFlow<WirelessController?>
}

/** A gravação de firmware continua exclusiva do USB. */
fun interface WirelessInfoReader {
    suspend fun read(model: ControllerModel): WirelessReading
}

/** Muda a cor da luz do controle ligado por Bluetooth. */
fun interface LightTester {
    suspend fun run(model: ControllerModel): LightTest
}

/** Pede a versão pelo canal de dados e escuta a resposta. Não grava nada. */
fun interface DataChannelReader {
    suspend fun readByDataChannel(): DataChannelTest
}

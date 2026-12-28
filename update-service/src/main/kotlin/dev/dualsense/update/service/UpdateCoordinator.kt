package dev.dualsense.update.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dev.dualsense.update.domain.model.FailureReason
import dev.dualsense.update.domain.model.UpdateFailure
import dev.dualsense.update.domain.model.UpdateStage
import dev.dualsense.update.domain.model.UpdateState
import dev.dualsense.update.domain.usecase.UpdateFirmware
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch

/** Guarda o estado da atualização fora do serviço e das telas, que podem ser recriados. */
class UpdateCoordinator(private val context: Context, private val updateFirmware: UpdateFirmware) {
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    /** Deve ser chamado com o app em primeiro plano. Ignora o pedido se já houver uma atualização. */
    fun start() {
        val current = mutableState.value
        val starting = UpdateState.Running(UpdateStage.PREPARE, 0)
        if (current.isActive || !mutableState.compareAndSet(current, starting)) return
        try {
            ContextCompat.startForegroundService(context, Intent(context, UpdateForegroundService::class.java))
        } catch (_: IllegalStateException) {
            mutableState.value = UNEXPECTED
        }
    }

    fun dismissResult() {
        mutableState.value.let { if (!it.isActive) mutableState.compareAndSet(it, UpdateState.Idle) }
    }

    internal suspend fun run() {
        try {
            updateFirmware().catch { emit(UNEXPECTED) }.collect { mutableState.value = it }
        } catch (e: CancellationException) {
            mutableState.value = UNEXPECTED
            throw e
        }
    }

    internal fun failToStart() {
        mutableState.value = UNEXPECTED
    }

    private companion object {
        val UNEXPECTED = UpdateState.Failed(
            UpdateFailure(UpdateStage.PREPARE, FailureReason.UNEXPECTED, "FW-000000-1"),
        )
    }
}

/** Implementado pela `Application`, para o serviço receber as dependências sem conhecer o app. */
interface UpdateServiceHost {
    val updateCoordinator: UpdateCoordinator
}

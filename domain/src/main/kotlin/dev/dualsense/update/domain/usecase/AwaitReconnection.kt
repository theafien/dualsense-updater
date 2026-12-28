package dev.dualsense.update.domain.usecase

import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.port.ControllerMonitor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Espera o controle voltar depois do reinício. O Android pode pedir a permissão de USB outra vez,
 * e o tempo que o usuário leva para responder não conta no limite.
 */
class AwaitReconnection(
    private val monitor: ControllerMonitor,
    private val timeout: Duration = 15.seconds,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    suspend operator fun invoke(
        previousSessionId: Long,
        onPermissionNeeded: suspend (Boolean) -> Unit,
    ): ControllerConnection.Connected? {
        var remaining = timeout
        while (true) {
            val mark = timeSource.markNow()
            val state = withTimeoutOrNull(remaining) {
                monitor.connection.first { it.isPermission() || it.isNewSession(previousSessionId) }
            } ?: return null
            if (state is ControllerConnection.Connected) return state

            remaining -= mark.elapsedNow()
            onPermissionNeeded(true)
            monitor.connection.first { !it.isPermission() }
            onPermissionNeeded(false)
        }
    }

    private fun ControllerConnection.isPermission() = this is ControllerConnection.PermissionRequired

    private fun ControllerConnection.isNewSession(previous: Long) =
        this is ControllerConnection.Connected && sessionId != previous
}

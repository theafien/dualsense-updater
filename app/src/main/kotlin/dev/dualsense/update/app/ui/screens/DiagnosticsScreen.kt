package dev.dualsense.update.app.ui.screens

import androidx.compose.runtime.Composable
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.components.AppScreen
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.app.ui.state.HomeState
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.DataChannelTest

/** Testes de desenvolvimento. A versão release não tem caminho até esta tela. */
@Composable
fun DiagnosticsScreen(
    state: HomeState,
    dataChannel: DataChannelTest?,
    onReadByDataChannel: () -> Unit,
    onBack: () -> Unit,
) = AppScreen(title = textOf(R.string.diagnostics_title), onBack = onBack) {
    val wired = state.usb as? ControllerConnection.Connected
    if (wired != null) {
        DataChannelSection(dataChannel, wired.info.firmware, onReadByDataChannel)
    } else {
        Notice(textOf(R.string.diagnostics_needs_usb))
    }
}

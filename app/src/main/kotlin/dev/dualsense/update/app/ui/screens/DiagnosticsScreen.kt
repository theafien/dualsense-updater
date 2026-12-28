package dev.dualsense.update.app.ui.screens

import androidx.compose.runtime.Composable
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.components.AppScreen
import dev.dualsense.update.app.ui.components.BodyText
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.PrimaryButton
import dev.dualsense.update.app.ui.components.SectionTitle
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.app.ui.state.HomeState
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.domain.model.LightTest

/** Testes de desenvolvimento. A versão release não tem caminho até esta tela. */
@Composable
fun DiagnosticsScreen(
    state: HomeState,
    light: LightTest?,
    dataChannel: DataChannelTest?,
    onTestLight: (ControllerModel) -> Unit,
    onReadByDataChannel: () -> Unit,
    onBack: () -> Unit,
) = AppScreen(title = textOf(R.string.diagnostics_title), onBack = onBack) {
    // Com o cabo ligado, o app toma o controle do Android, que deixa de oferecer a luz.
    val wireless = state.bluetooth?.model.takeIf { state.usb is ControllerConnection.Disconnected }
    LightTestSection(light, wireless, onTestLight)
    val wired = state.usb as? ControllerConnection.Connected
    if (wired != null) DataChannelSection(dataChannel, wired.info.firmware, onReadByDataChannel)
}

@Composable
private fun LightTestSection(test: LightTest?, model: ControllerModel?, onTest: (ControllerModel) -> Unit) {
    val running = test == LightTest.Running
    SectionTitle(textOf(R.string.light_title))
    BodyText(textOf(R.string.light_text))
    PrimaryButton(textOf(if (running) R.string.light_running else R.string.light_button), enabled = model != null && !running) {
        model?.let(onTest)
    }
    when {
        model == null -> Notice(textOf(R.string.light_needs_bluetooth))
        test == LightTest.Unavailable -> Notice(textOf(R.string.light_unavailable))
        test == LightTest.Sent -> BodyText(textOf(R.string.light_sent))
    }
}

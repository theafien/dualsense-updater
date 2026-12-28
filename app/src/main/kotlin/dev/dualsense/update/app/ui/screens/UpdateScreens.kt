package dev.dualsense.update.app.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.batteryLabel
import dev.dualsense.update.app.ui.components.AppScreen
import dev.dualsense.update.app.ui.components.BodyText
import dev.dualsense.update.app.ui.components.Card
import dev.dualsense.update.app.ui.components.CardDivider
import dev.dualsense.update.app.ui.components.ControllerImage
import dev.dualsense.update.app.ui.components.Headline
import dev.dualsense.update.app.ui.components.InfoRow
import dev.dualsense.update.app.ui.components.LinkButton
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.PrimaryButton
import dev.dualsense.update.app.ui.components.SecondaryButton
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.app.ui.message
import dev.dualsense.update.app.ui.progressText
import dev.dualsense.update.app.ui.shortName
import dev.dualsense.update.app.ui.state.PrepareState
import dev.dualsense.update.app.ui.theme.AppColors
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.UpdateFailure
import dev.dualsense.update.domain.model.UpdateState
import dev.dualsense.update.domain.usecase.PreparedFirmware

@Composable
fun PrepareScreen(state: PrepareState, onStart: () -> Unit, onRetry: () -> Unit, onBack: () -> Unit) {
    val connected = state.connection as? ControllerConnection.Connected
    val firmware = state.firmware
    AppScreen(
        title = textOf(R.string.update_firmware),
        onBack = onBack,
        bottom = {
            if (firmware is PreparedFirmware.Unavailable) {
                SecondaryButton(textOf(R.string.try_again), onRetry)
            } else {
                PrimaryButton(textOf(R.string.prepare_start), state.canStart, onStart)
            }
            LinkButton(textOf(R.string.not_now), onBack)
        },
    ) {
        Headline(textOf(if (state.canStart) R.string.prepare_ready else R.string.prepare_not_ready))
        if (connected != null && firmware is PreparedFirmware.Ready) {
            BodyText(textOf(R.string.update_versions, connected.info.firmware, firmware.version))
        }
        BodyText(textOf(R.string.prepare_keep_cable))
        Card {
            InfoRow(
                textOf(R.string.prepare_cable), textOf(if (connected != null) R.string.ok else R.string.missing),
                R.drawable.ic_usb,
            )
            CardDivider()
            InfoRow(
                textOf(R.string.prepare_controller_battery), batteryLabel(connected?.battery), R.drawable.ic_battery,
            )
            CardDivider()
            InfoRow(
                textOf(R.string.prepare_phone_battery), textOf(R.string.battery_percent, state.phoneBattery),
                R.drawable.ic_phone,
            )
            CardDivider()
            InfoRow(
                textOf(R.string.prepare_file),
                textOf(
                    when (firmware) {
                        is PreparedFirmware.Ready -> R.string.ok
                        is PreparedFirmware.Unavailable -> R.string.missing
                        null -> if (connected != null) R.string.prepare_downloading else R.string.missing
                    },
                ),
                R.drawable.ic_download,
            )
        }
        if (firmware is PreparedFirmware.Unavailable) Notice(textOf(firmware.problem.message))
        state.blockers.forEach { Notice(textOf(it.message)) }
        if (state.canStart) Notice(textOf(R.string.prepare_warning))
    }
}

@Composable
fun UpdateScreen(state: UpdateState, onRequestPermission: () -> Unit, onRetry: () -> Unit, onFinish: () -> Unit) {
    when (state) {
        UpdateState.Idle -> AppScreen {}
        is UpdateState.Running -> RunningScreen(state)
        is UpdateState.Reconnecting -> ReconnectingScreen(state, onRequestPermission)
        is UpdateState.Completed -> CompletedScreen(state, onFinish)
        is UpdateState.Failed -> FailedScreen(state.failure, onRetry, onFinish)
    }
}

@Composable
private fun RunningScreen(state: UpdateState.Running) =
    AppScreen(centered = true, bottom = { Notice(textOf(R.string.do_not_unplug)) }) {
        ControllerImage(active = true)
        Headline(textOf(R.string.updating_title), centered = true)
        Text(textOf(R.string.battery_percent, state.percent), fontSize = 56.sp, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(
            progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth().height(12.dp),
            color = AppColors.Accent, trackColor = AppColors.Divider,
        )
        BodyText(textOf(state.stage.progressText), centered = true)
    }

@Composable
private fun ReconnectingScreen(state: UpdateState.Reconnecting, onRequestPermission: () -> Unit) = AppScreen(
    centered = true,
    bottom = {
        if (state.permissionNeeded) {
            PrimaryButton(textOf(R.string.home_permission_button), onClick = onRequestPermission)
        } else {
            Notice(textOf(R.string.reconnecting_hint))
        }
    },
) {
    ControllerImage(active = false)
    Headline(textOf(R.string.reconnecting_title), centered = true)
    if (state.permissionNeeded) {
        BodyText(textOf(R.string.reconnecting_permission), centered = true)
    } else {
        BodyText(textOf(R.string.reconnecting_text), centered = true)
        CircularProgressIndicator(color = AppColors.Accent)
    }
}

@Composable
private fun CompletedScreen(state: UpdateState.Completed, onFinish: () -> Unit) =
    AppScreen(centered = true, bottom = { PrimaryButton(textOf(R.string.finish), onClick = onFinish) }) {
        ControllerImage(active = true)
        Headline(textOf(R.string.completed_title), centered = true)
        BodyText(textOf(R.string.completed_text, state.model.displayName, state.current), centered = true)
        Card {
            InfoRow(textOf(R.string.previous_version), state.previous.toString())
            CardDivider()
            InfoRow(textOf(R.string.current_version), state.current.toString(), valueColor = AppColors.Success)
        }
    }

@Composable
private fun FailedScreen(failure: UpdateFailure, onRetry: () -> Unit, onFinish: () -> Unit) = AppScreen(
    centered = true,
    bottom = {
        PrimaryButton(textOf(R.string.try_again), onClick = onRetry)
        LinkButton(textOf(R.string.back_home), onFinish)
    },
) {
    ControllerImage(active = false)
    Headline(textOf(R.string.error_title), centered = true)
    BodyText(textOf(failure.reason.message), centered = true)
    failure.blockers.forEach { Notice(textOf(it.message)) }
    Card {
        InfoRow(textOf(R.string.error_stage), textOf(failure.stage.shortName))
        failure.code?.let {
            CardDivider()
            InfoRow(textOf(R.string.error_code), it)
        }
    }
}

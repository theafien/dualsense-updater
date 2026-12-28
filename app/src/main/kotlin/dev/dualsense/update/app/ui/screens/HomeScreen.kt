package dev.dualsense.update.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.batteryLabel
import dev.dualsense.update.app.ui.components.AppIcon
import dev.dualsense.update.app.ui.components.AppScreen
import dev.dualsense.update.app.ui.components.BodyText
import dev.dualsense.update.app.ui.components.Card
import dev.dualsense.update.app.ui.components.CardDivider
import dev.dualsense.update.app.ui.components.Chip
import dev.dualsense.update.app.ui.components.ControllerImage
import dev.dualsense.update.app.ui.components.Headline
import dev.dualsense.update.app.ui.components.InfoRow
import dev.dualsense.update.app.ui.components.LinkButton
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.PrimaryButton
import dev.dualsense.update.app.ui.components.SecondaryButton
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.app.ui.message
import dev.dualsense.update.app.ui.state.HomeState
import dev.dualsense.update.app.ui.theme.AppColors
import dev.dualsense.update.domain.model.Battery
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.FirmwareAvailability
import dev.dualsense.update.domain.model.WirelessReading
import dev.dualsense.update.domain.model.toHex4

class HomeActions(
    val openSettings: () -> Unit,
    val openHowToConnect: () -> Unit,
    val openInfo: () -> Unit,
    val openTest: () -> Unit,
    val openPrepare: () -> Unit,
    val openBluetoothSettings: () -> Unit,
    val allowBluetooth: () -> Unit,
    val readBluetoothAgain: () -> Unit,
    val requestPermission: () -> Unit,
    val checkAgain: () -> Unit,
    val dismissInterruption: () -> Unit,
)

@Composable
fun HomeScreen(state: HomeState, hasUsbHost: Boolean, actions: HomeActions) {
    val usb = state.usb
    val empty = usb is ControllerConnection.Disconnected && state.bluetooth == null
    AppScreen(
        title = textOf(R.string.home_title),
        action = {
            IconButton(actions.openSettings) {
                AppIcon(R.drawable.ic_settings, AppColors.Text, textOf(R.string.settings))
            }
        },
        centered = empty,
        bottom = {
            if (empty) {
                SecondaryButton(textOf(R.string.connect_bluetooth), actions.openBluetoothSettings)
                LinkButton(textOf(R.string.how_to_connect), actions.openHowToConnect)
            }
        },
    ) {
        if (state.interrupted) {
            Notice(textOf(R.string.home_interrupted))
            LinkButton(textOf(R.string.ok), actions.dismissInterruption)
        }
        when {
            usb is ControllerConnection.Connected -> UsbController(usb, state.availability, actions)
            usb is ControllerConnection.PermissionRequired -> PermissionRequest(usb, actions.requestPermission)
            usb is ControllerConnection.Unreadable -> {
                ControllerHeader(usb.model, active = false)
                Notice(textOf(R.string.home_unreadable, usb.model.displayName))
            }
            state.bluetooth != null -> {
                ControllerHeader(state.bluetooth.model)
                ControllerChips(R.drawable.ic_bluetooth, textOf(R.string.connection_bluetooth), state.bluetooth.battery)
                Notice(textOf(R.string.bt_usb_to_update))
                WirelessVersion(state.wirelessReading, actions)
                Tools(actions)
            }
            else -> {
                ControllerImage(active = false)
                Headline(textOf(R.string.home_empty_title), centered = true)
                BodyText(textOf(R.string.home_empty_text), centered = true)
                if (!hasUsbHost) Notice(textOf(R.string.home_no_usb_host))
            }
        }
    }
}

@Composable
private fun ColumnScope.ControllerHeader(model: ControllerModel, active: Boolean = true) {
    ControllerImage(active, Modifier.align(Alignment.CenterHorizontally))
    Headline(model.displayName)
}

@Composable
private fun ControllerChips(icon: Int, connection: String, battery: Battery?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(icon, connection, AppColors.Accent)
        if (battery != null) Chip(R.drawable.ic_battery, batteryLabel(battery), AppColors.Success)
    }
}

@Composable
private fun ColumnScope.UsbController(
    usb: ControllerConnection.Connected, availability: FirmwareAvailability?, actions: HomeActions,
) {
    ControllerHeader(usb.model)
    ControllerChips(R.drawable.ic_usb, textOf(R.string.connection_usb), usb.battery)
    when (availability) {
        null -> UpdateCard(textOf(R.string.checking), textOf(R.string.installed_version_is, usb.info.firmware))
        is FirmwareAvailability.UpdateAvailable -> UpdateCard(
            textOf(R.string.update_available),
            textOf(R.string.update_versions, availability.installed, availability.latest),
        ) { PrimaryButton(textOf(R.string.update_firmware), onClick = actions.openPrepare) }
        is FirmwareAvailability.UpToDate -> UpdateCard(
            textOf(R.string.up_to_date),
            textOf(R.string.up_to_date_text, availability.installed, usb.info.seriesCode.toHex4()),
            icon = R.drawable.ic_check,
            iconColor = AppColors.Success,
        )
        FirmwareAvailability.UnsupportedSeries ->
            UpdateCard(textOf(R.string.unsupported_series_title), textOf(R.string.unsupported_series_text))
        is FirmwareAvailability.Unknown ->
            UpdateCard(textOf(R.string.check_failed), textOf(availability.reason.message)) {
                SecondaryButton(textOf(R.string.try_again), actions.checkAgain)
            }
    }
    Tools(actions)
}

@Composable
private fun UpdateCard(
    title: String,
    text: String,
    icon: Int = R.drawable.ic_download,
    iconColor: Color = AppColors.Accent,
    button: @Composable () -> Unit = {},
) = Card {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(icon, iconColor)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(text, fontSize = 14.sp, color = AppColors.TextSecondary)
            }
        }
        button()
    }
}

@Composable
private fun StatusCard(title: String, text: String, button: @Composable () -> Unit = {}) =
    UpdateCard(title, text, R.drawable.ic_chip, button = button)

@Composable
private fun WirelessVersion(reading: WirelessReading, actions: HomeActions) = when (reading) {
    WirelessReading.InProgress -> StatusCard(textOf(R.string.bt_reading), textOf(R.string.bt_reading_text))
    is WirelessReading.Read -> Card {
        InfoRow(textOf(R.string.info_firmware), reading.info.firmware.toString(), R.drawable.ic_chip)
        CardDivider()
        InfoRow(textOf(R.string.info_series), reading.info.seriesCode.toHex4(), R.drawable.ic_chip)
    }
    WirelessReading.Locked -> StatusCard(textOf(R.string.bt_locked_title), textOf(R.string.bt_locked_text))
    WirelessReading.PermissionRequired ->
        StatusCard(textOf(R.string.bt_permission_title), textOf(R.string.bt_permission_text)) {
            SecondaryButton(textOf(R.string.home_permission_button), actions.allowBluetooth)
        }
    WirelessReading.Failed ->
        StatusCard(textOf(R.string.bt_failed_title), textOf(R.string.bt_failed_text)) {
            SecondaryButton(textOf(R.string.try_again), actions.readBluetoothAgain)
        }
}

@Composable
private fun ColumnScope.PermissionRequest(usb: ControllerConnection.PermissionRequired, onRequest: () -> Unit) {
    ControllerHeader(usb.model, active = false)
    Text(textOf(R.string.home_permission_title), fontSize = 17.sp, fontWeight = FontWeight.Bold)
    BodyText(textOf(R.string.home_permission_text, usb.model.displayName))
    PrimaryButton(textOf(R.string.home_permission_button), enabled = !usb.dialogOpen, onClick = onRequest)
}

@Composable
private fun Tools(actions: HomeActions) = Card {
    InfoRow(textOf(R.string.controller_info), icon = R.drawable.ic_info, onClick = actions.openInfo)
    CardDivider()
    InfoRow(textOf(R.string.test_buttons), icon = R.drawable.ic_gamepad, onClick = actions.openTest)
}

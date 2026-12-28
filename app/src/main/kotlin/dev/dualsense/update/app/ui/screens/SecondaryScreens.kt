package dev.dualsense.update.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dualsense.update.app.BuildConfig
import dev.dualsense.update.app.R
import dev.dualsense.update.app.ui.batteryLabel
import dev.dualsense.update.app.ui.components.AppScreen
import dev.dualsense.update.app.ui.components.BodyText
import dev.dualsense.update.app.ui.components.Card
import dev.dualsense.update.app.ui.components.CardDivider
import dev.dualsense.update.app.ui.components.InfoRow
import dev.dualsense.update.app.ui.components.Notice
import dev.dualsense.update.app.ui.components.SectionTitle
import dev.dualsense.update.app.ui.components.SecondaryButton
import dev.dualsense.update.app.ui.components.textOf
import dev.dualsense.update.app.ui.state.HomeState
import dev.dualsense.update.app.ui.state.TestState
import dev.dualsense.update.app.ui.theme.AppColors
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.FirmwareAvailability
import dev.dualsense.update.domain.model.SONY_VENDOR_ID
import dev.dualsense.update.domain.model.WirelessReading
import dev.dualsense.update.domain.model.toHex4

@Composable
fun HowToConnectScreen(onBack: () -> Unit, openBluetoothSettings: () -> Unit) = AppScreen(
    title = textOf(R.string.how_to_connect),
    onBack = onBack,
    bottom = { SecondaryButton(textOf(R.string.open_bluetooth), openBluetoothSettings) },
) {
    SectionTitle(textOf(R.string.how_usb))
    Card {
        Step(1, R.string.how_usb_1_title, R.string.how_usb_1_text)
        CardDivider()
        Step(2, R.string.how_usb_2_title, R.string.how_usb_2_text)
    }
    SectionTitle(textOf(R.string.how_bt))
    Card {
        Step(1, R.string.how_bt_1_title, R.string.how_bt_1_text)
        CardDivider()
        Step(2, R.string.how_bt_2_title, R.string.how_bt_2_text)
        CardDivider()
        Step(3, R.string.how_bt_3_title, R.string.how_bt_3_text)
    }
}

@Composable
internal fun Step(number: Int, title: Int, text: Int) =
    Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(14.dp)) {
        Text("$number", color = AppColors.Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(textOf(title), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(textOf(text), color = AppColors.TextSecondary, fontSize = 14.sp)
        }
    }

@Composable
fun InfoScreen(state: HomeState, onBack: () -> Unit) =
    AppScreen(title = textOf(R.string.controller_info), onBack = onBack) {
        val usb = state.usb as? ControllerConnection.Connected
        val bluetooth = state.bluetooth
        when {
            usb != null -> Card {
                InfoRow(textOf(R.string.info_model), usb.model.displayName, R.drawable.ic_gamepad)
                CardDivider()
                InfoRow(textOf(R.string.info_connection), textOf(R.string.connection_usb), R.drawable.ic_usb)
                CardDivider()
                InfoRow(textOf(R.string.info_battery), batteryLabel(usb.battery), R.drawable.ic_battery)
                CardDivider()
                InfoRow(textOf(R.string.info_firmware), usb.info.firmware.toString(), R.drawable.ic_chip)
                CardDivider()
                InfoRow(
                    textOf(R.string.info_latest), latestVersionLabel(state.availability), R.drawable.ic_download,
                    valueColor = if (state.availability is FirmwareAvailability.UpToDate) {
                        AppColors.Success
                    } else {
                        AppColors.Text
                    },
                )
                CardDivider()
                InfoRow(textOf(R.string.info_series), usb.info.seriesCode.toHex4(), R.drawable.ic_chip)
                CardDivider()
                InfoRow(
                    textOf(R.string.info_address), maskAddress(usb.info.bluetoothAddress) ?: textOf(R.string.unknown),
                    R.drawable.ic_bluetooth,
                )
                CardDivider()
                InfoRow(
                    textOf(R.string.info_ids), "${SONY_VENDOR_ID.toHex4()} / ${usb.model.productId.toHex4()}",
                    R.drawable.ic_usb,
                )
            }
            bluetooth != null -> {
                val info = (state.wirelessReading as? WirelessReading.Read)?.info
                Card {
                    InfoRow(textOf(R.string.info_model), bluetooth.model.displayName, R.drawable.ic_gamepad)
                    CardDivider()
                    InfoRow(
                        textOf(R.string.info_connection), textOf(R.string.connection_bluetooth), R.drawable.ic_bluetooth,
                    )
                    CardDivider()
                    InfoRow(textOf(R.string.info_battery), batteryLabel(bluetooth.battery), R.drawable.ic_battery)
                    if (info != null) {
                        CardDivider()
                        InfoRow(textOf(R.string.info_firmware), info.firmware.toString(), R.drawable.ic_chip)
                        CardDivider()
                        InfoRow(textOf(R.string.info_series), info.seriesCode.toHex4(), R.drawable.ic_chip)
                    }
                }
                if (info == null) Notice(textOf(R.string.info_bluetooth_notice))
            }
            else -> BodyText(textOf(R.string.info_no_controller))
        }
    }

@Composable
private fun latestVersionLabel(availability: FirmwareAvailability?): String = when (availability) {
    null -> textOf(R.string.checking)
    is FirmwareAvailability.UpdateAvailable -> availability.latest.toString()
    is FirmwareAvailability.UpToDate -> textOf(R.string.info_latest_installed, availability.installed)
    FirmwareAvailability.UnsupportedSeries, is FirmwareAvailability.Unknown -> textOf(R.string.unknown)
}

/** Mostra só o fim do endereço, como no desenho da tela: ele identifica o aparelho. */
private fun maskAddress(address: String?): String? = address?.let { "••:••:••:" + it.takeLast(5) }

@Composable
fun TestScreen(state: TestState, onBack: () -> Unit) =
    AppScreen(title = textOf(R.string.test_title), onBack = onBack) {
        val input = state.input
        BodyText(textOf(R.string.test_text))
        Card {
            Trigger(textOf(R.string.test_left_trigger), input.leftTrigger)
            CardDivider()
            Trigger(textOf(R.string.test_right_trigger), input.rightTrigger)
        }
        Card {
            InfoRow(
                textOf(R.string.test_left_stick), textOf(R.string.test_stick_value, input.leftX, input.leftY),
            )
            CardDivider()
            InfoRow(
                textOf(R.string.test_right_stick), textOf(R.string.test_stick_value, input.rightX, input.rightY),
            )
        }
        Card {
            val pressed = input.buttons.sorted().joinToString { it.label }
            InfoRow(
                textOf(R.string.test_pressed), pressed.ifEmpty { textOf(R.string.none) }, valueColor = AppColors.Accent,
            )
            CardDivider()
            InfoRow(textOf(R.string.test_last), state.lastButton?.label ?: textOf(R.string.none))
        }
    }

@Composable
private fun Trigger(label: String, value: Float) = Column(Modifier.padding(bottom = 12.dp)) {
    InfoRow(label, textOf(R.string.battery_percent, (value * 100).toInt()))
    LinearProgressIndicator(
        progress = { value }, modifier = Modifier.fillMaxWidth(), color = AppColors.Accent,
        trackColor = AppColors.Divider,
    )
}

/** [openDiagnostics] é `null` na versão release, que não tem os testes. */
@Composable
fun SettingsScreen(
    wifiOnly: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    openBluetoothUnlock: () -> Unit,
    openDiagnostics: (() -> Unit)?,
    onBack: () -> Unit,
) =
    AppScreen(title = textOf(R.string.settings), onBack = onBack) {
        SectionTitle(textOf(R.string.settings_updates))
        Card {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .toggleable(wifiOnly, role = Role.Switch, onValueChange = onWifiOnlyChange),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(textOf(R.string.settings_wifi_only), Modifier.weight(1f), fontSize = 15.sp)
                Switch(wifiOnly, onCheckedChange = null)
            }
        }
        SectionTitle(textOf(R.string.settings_bluetooth))
        Card { InfoRow(textOf(R.string.bt_locked_button), icon = R.drawable.ic_bluetooth, onClick = openBluetoothUnlock) }
        if (openDiagnostics != null) {
            SectionTitle(textOf(R.string.settings_diagnostics))
            Card {
                InfoRow(textOf(R.string.diagnostics_title), icon = R.drawable.ic_gamepad, onClick = openDiagnostics)
            }
        }
        SectionTitle(textOf(R.string.settings_about))
        Card { InfoRow(textOf(R.string.settings_version), BuildConfig.VERSION_NAME) }
    }

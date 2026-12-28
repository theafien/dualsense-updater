package dev.dualsense.update.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.dualsense.update.app.BluetoothUnlock
import dev.dualsense.update.app.BuildConfig
import dev.dualsense.update.app.di.AppContainer
import dev.dualsense.update.app.ui.screens.BluetoothUnlockScreen
import dev.dualsense.update.app.ui.screens.DiagnosticsScreen
import dev.dualsense.update.app.ui.screens.HomeActions
import dev.dualsense.update.app.ui.screens.HomeScreen
import dev.dualsense.update.app.ui.screens.HowToConnectScreen
import dev.dualsense.update.app.ui.screens.InfoScreen
import dev.dualsense.update.app.ui.screens.PrepareScreen
import dev.dualsense.update.app.ui.screens.SettingsScreen
import dev.dualsense.update.app.ui.screens.TestScreen
import dev.dualsense.update.app.ui.screens.UpdateScreen
import dev.dualsense.update.app.ui.state.DiagnosticsViewModel
import dev.dualsense.update.app.ui.state.HomeViewModel
import dev.dualsense.update.app.ui.state.PrepareViewModel
import dev.dualsense.update.app.ui.state.SettingsViewModel
import dev.dualsense.update.app.ui.state.TestViewModel
import dev.dualsense.update.domain.model.UpdateState

private object Routes {
    const val HOME = "home"
    const val HOW_TO = "how-to"
    const val BLUETOOTH_UNLOCK = "bluetooth-unlock"
    const val INFO = "info"
    const val TEST = "test"
    const val SETTINGS = "settings"
    const val DIAGNOSTICS = "diagnostics"
    const val PREPARE = "prepare"
    const val UPDATE = "update"
}

@Composable
fun AppNavigation(container: AppContainer) {
    val navigation = rememberNavController()
    val context = LocalContext.current
    val update by container.updateCoordinator.state.collectAsStateWithLifecycle()
    val home = container.viewModel {
        HomeViewModel(usb, gamepads, checkForUpdate, journal, wirelessInfo)
    }
    val homeState by home.state.collectAsStateWithLifecycle()
    val bluetoothPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { home.readWirelessAgain() }

    // Quem reabre o app durante uma atualização volta direto para ela.
    LaunchedEffect(update is UpdateState.Idle) {
        if (update !is UpdateState.Idle) navigation.navigate(Routes.UPDATE) { launchSingleTop = true }
    }

    NavHost(navigation, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                homeState,
                hasUsbHost = context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
                actions = HomeActions(
                    openSettings = { navigation.open(Routes.SETTINGS) },
                    openHowToConnect = { navigation.open(Routes.HOW_TO) },
                    openInfo = { navigation.open(Routes.INFO) },
                    openTest = { navigation.open(Routes.TEST) },
                    openPrepare = { navigation.open(Routes.PREPARE) },
                    openBluetoothSettings = context::openBluetoothSettings,
                    allowBluetooth = { bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                    readBluetoothAgain = home::readWirelessAgain,
                    requestPermission = container.usb::requestPermission,
                    checkAgain = home::checkAgain,
                    dismissInterruption = home::dismissInterruption,
                ),
            )
        }
        composable(Routes.HOW_TO) {
            HowToConnectScreen(navigation::goHome, context::openBluetoothSettings)
        }
        composable(Routes.BLUETOOTH_UNLOCK) {
            BluetoothUnlockScreen(
                unlockCommand = BluetoothUnlock.command(context.packageName),
                openTermuxPage = context::openTermuxPage,
                onBack = { navigation.popBackStack() },
            )
        }
        composable(Routes.INFO) { InfoScreen(homeState, navigation::goHome) }
        composable(Routes.TEST) {
            val test = container.viewModel { TestViewModel(usb, gamepadEvents) }
            val state by test.state.collectAsStateWithLifecycle()
            TestScreen(state, navigation::goHome)
        }
        composable(Routes.SETTINGS) {
            val settings = container.viewModel { SettingsViewModel(this.settings) }
            val wifiOnly by settings.wifiOnly.collectAsStateWithLifecycle()
            SettingsScreen(
                wifiOnly, settings::setWifiOnly,
                openBluetoothUnlock = { navigation.open(Routes.BLUETOOTH_UNLOCK) },
                openDiagnostics = if (BuildConfig.DEBUG) ({ navigation.open(Routes.DIAGNOSTICS) }) else null,
                onBack = navigation::goHome,
            )
        }
        if (BuildConfig.DEBUG) composable(Routes.DIAGNOSTICS) {
            val diagnostics = container.viewModel { DiagnosticsViewModel(lightTester, usb) }
            val light by diagnostics.light.collectAsStateWithLifecycle()
            val dataChannel by diagnostics.dataChannel.collectAsStateWithLifecycle()
            DiagnosticsScreen(
                homeState, light, dataChannel, diagnostics::testLight, diagnostics::readByDataChannel,
                onBack = { navigation.popBackStack() },
            )
        }
        composable(Routes.PREPARE) {
            val prepare = container.viewModel {
                PrepareViewModel(usb, prepareFirmware, evaluateReadiness, phoneBattery)
            }
            val state by prepare.state.collectAsStateWithLifecycle()
            val start = rememberStartWithNotifications(container.updateCoordinator::start)
            PrepareScreen(state, start, prepare::retryDownload, navigation::goHome)
        }
        composable(Routes.UPDATE) {
            val leave = {
                container.updateCoordinator.dismissResult()
                navigation.goHome()
            }
            // Voltar não pode esconder uma gravação em andamento.
            BackHandler { if (!update.isActive) leave() }
            UpdateScreen(
                update,
                onRequestPermission = container.usb::requestPermission,
                onRetry = {
                    leave()
                    navigation.open(Routes.PREPARE)
                },
                onFinish = leave,
            )
        }
    }
}

/** Pede a permissão de notificação uma vez. A atualização começa mesmo que o usuário recuse. */
@Composable
private fun rememberStartWithNotifications(start: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            start()
        }
    }
}

@Composable
private inline fun <reified T : ViewModel> AppContainer.viewModel(crossinline create: AppContainer.() -> T): T {
    val container = this
    return viewModel(factory = viewModelFactory { initializer { container.create() } })
}

private fun NavHostController.open(route: String) = navigate(route) { launchSingleTop = true }

private fun NavHostController.goHome() {
    popBackStack(Routes.HOME, inclusive = false)
}

private fun Context.openBluetoothSettings() = open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

private fun Context.openTermuxPage() =
    open(Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/")))

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Alguns aparelhos não oferecem a tela pedida.
    }
}

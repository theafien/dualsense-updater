package dev.dualsense.update.app.di

import android.content.Context
import dev.dualsense.update.app.BuildConfig
import dev.dualsense.update.app.platform.AndroidGamepadMonitor
import dev.dualsense.update.app.platform.AndroidPhoneBattery
import dev.dualsense.update.app.platform.DataStoreUpdateJournal
import dev.dualsense.update.app.platform.GamepadEventSource
import dev.dualsense.update.app.platform.NetworkDownloadPolicy
import dev.dualsense.update.app.platform.SettingsStore
import dev.dualsense.update.bt.BluetoothController
import dev.dualsense.update.bt.SystemLight
import dev.dualsense.update.domain.port.FirmwareRepository
import dev.dualsense.update.domain.port.LightTester
import dev.dualsense.update.domain.port.PhoneBattery
import dev.dualsense.update.domain.port.UpdateJournal
import dev.dualsense.update.domain.port.WirelessInfoReader
import dev.dualsense.update.domain.usecase.AwaitReconnection
import dev.dualsense.update.domain.usecase.CheckForUpdate
import dev.dualsense.update.domain.usecase.EvaluateReadiness
import dev.dualsense.update.domain.usecase.PrepareFirmware
import dev.dualsense.update.domain.usecase.ReadinessPolicy
import dev.dualsense.update.domain.usecase.UpdateFirmware
import dev.dualsense.update.firmware.FirmwareCache
import dev.dualsense.update.firmware.RemoteFirmwareRepository
import dev.dualsense.update.firmware.UrlConnectionHttpClient
import dev.dualsense.update.service.UpdateCoordinator
import dev.dualsense.update.usb.UsbControllerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Único lugar que conhece as implementações concretas. O resto do app depende das interfaces. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsStore(context)
    val usb = UsbControllerManager(context, scope)
    val gamepads = AndroidGamepadMonitor(context)
    val wirelessInfo: WirelessInfoReader = BluetoothController(context)
    val lightTester: LightTester = SystemLight(context)
    val gamepadEvents = GamepadEventSource()
    val phoneBattery: PhoneBattery = AndroidPhoneBattery(context)
    val journal: UpdateJournal = DataStoreUpdateJournal(context)

    private val firmware: FirmwareRepository = RemoteFirmwareRepository(
        http = UrlConnectionHttpClient(),
        cache = FirmwareCache(File(context.filesDir, "firmware")),
        downloadPolicy = NetworkDownloadPolicy(context, settings),
    )

    val evaluateReadiness = EvaluateReadiness(ReadinessPolicy(flashingEnabled = BuildConfig.FLASH_ENABLED))
    val checkForUpdate = CheckForUpdate(firmware)
    val prepareFirmware = PrepareFirmware(firmware)

    val updateCoordinator = UpdateCoordinator(
        context,
        UpdateFirmware(
            monitor = usb,
            firmware = firmware,
            flasher = usb,
            phoneBattery = phoneBattery,
            journal = journal,
            evaluateReadiness = evaluateReadiness,
            awaitReconnection = AwaitReconnection(usb),
        ),
    )
}

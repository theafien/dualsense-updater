package dev.dualsense.update.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dualsense.update.app.platform.GamepadEventSource
import dev.dualsense.update.app.platform.SettingsStore
import dev.dualsense.update.domain.model.ControllerButton
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.ControllerInfo
import dev.dualsense.update.domain.model.ControllerInput
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.domain.model.FirmwareAvailability
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.LightTest
import dev.dualsense.update.domain.model.UpdateBlocker
import dev.dualsense.update.domain.model.WirelessController
import dev.dualsense.update.domain.model.WirelessReading
import dev.dualsense.update.domain.port.ControllerInputSource
import dev.dualsense.update.domain.port.ControllerMonitor
import dev.dualsense.update.domain.port.DataChannelReader
import dev.dualsense.update.domain.port.LightTester
import dev.dualsense.update.domain.port.PhoneBattery
import dev.dualsense.update.domain.port.UpdateJournal
import dev.dualsense.update.domain.port.WirelessControllerMonitor
import dev.dualsense.update.domain.port.WirelessInfoReader
import dev.dualsense.update.domain.usecase.CheckForUpdate
import dev.dualsense.update.domain.usecase.EvaluateReadiness
import dev.dualsense.update.domain.usecase.PrepareFirmware
import dev.dualsense.update.domain.usecase.PreparedFirmware
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

private val WhileVisible = SharingStarted.WhileSubscribed(5_000)

data class HomeState(
    val usb: ControllerConnection = ControllerConnection.Disconnected,
    val bluetooth: WirelessController? = null,
    /** `null` enquanto a consulta está em andamento. */
    val availability: FirmwareAvailability? = null,
    val interrupted: Boolean = false,
    val wirelessReading: WirelessReading = WirelessReading.InProgress,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    monitor: ControllerMonitor,
    wireless: WirelessControllerMonitor,
    checkForUpdate: CheckForUpdate,
    private val journal: UpdateJournal,
    private val wirelessInfo: WirelessInfoReader,
) : ViewModel() {
    private val refresh = MutableStateFlow(0)
    private val wirelessRefresh = MutableStateFlow(0)
    private val interrupted = MutableStateFlow(false)

    private val controllerInfo: Flow<ControllerInfo?> =
        monitor.connection.map { (it as? ControllerConnection.Connected)?.info }.distinctUntilChanged()

    private val availability: Flow<FirmwareAvailability?> =
        combine(controllerInfo, refresh) { info, _ -> info }.transformLatest { info ->
            emit(null)
            if (info != null) emit(checkForUpdate(info))
        }

    // Só o modelo importa: a bateria muda o tempo todo e não pede nova leitura.
    private val wirelessReading: Flow<WirelessReading> =
        combine(wireless.controller.map { it?.model }.distinctUntilChanged(), wirelessRefresh) { model, _ -> model }
            .transformLatest { model ->
                emit(WirelessReading.InProgress)
                if (model != null) emit(wirelessInfo.read(model))
            }

    val state: StateFlow<HomeState> =
        combine(monitor.connection, wireless.controller, availability, interrupted, wirelessReading, ::HomeState)
            .stateIn(viewModelScope, WhileVisible, HomeState())

    init {
        viewModelScope.launch { interrupted.value = journal.wasInterrupted() }
    }

    fun checkAgain() {
        refresh.value++
    }

    fun readWirelessAgain() {
        wirelessRefresh.value++
    }

    fun dismissInterruption() {
        interrupted.value = false
        viewModelScope.launch { journal.markFinished() }
    }
}

data class PrepareState(
    val connection: ControllerConnection = ControllerConnection.Disconnected,
    /** `null` enquanto o arquivo está sendo baixado. */
    val firmware: PreparedFirmware? = null,
    val phoneBattery: Int = 0,
    val blockers: Set<UpdateBlocker> = emptySet(),
) {
    val canStart: Boolean get() = firmware is PreparedFirmware.Ready && blockers.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class PrepareViewModel(
    monitor: ControllerMonitor,
    prepareFirmware: PrepareFirmware,
    evaluateReadiness: EvaluateReadiness,
    phoneBattery: PhoneBattery,
) : ViewModel() {
    private val retry = MutableStateFlow(0)
    private val series =
        monitor.connection.map { (it as? ControllerConnection.Connected)?.info?.series }.distinctUntilChanged()

    private val firmware: Flow<PreparedFirmware?> =
        combine(series, retry) { series, _ -> series }.transformLatest { series ->
            emit(null)
            if (series != null) emit(prepareFirmware(series))
        }

    private val battery: Flow<Int> = flow {
        while (true) {
            emit(phoneBattery.percent())
            delay(BATTERY_INTERVAL_MS)
        }
    }

    val state: StateFlow<PrepareState> = combine(monitor.connection, firmware, battery) { connection, file, phone ->
        val target = (file as? PreparedFirmware.Ready)?.version
        PrepareState(connection, file, phone, evaluateReadiness(connection, target, phone))
    }.stateIn(viewModelScope, WhileVisible, PrepareState())

    fun retryDownload() {
        retry.value++
    }

    private companion object {
        const val BATTERY_INTERVAL_MS = 10_000L
    }
}

data class TestState(val input: ControllerInput = ControllerInput(), val lastButton: ControllerButton? = null)

class TestViewModel(
    usb: ControllerInputSource,
    private val gamepad: GamepadEventSource,
) : ViewModel() {
    val state: StateFlow<TestState> = merge(usb.input, gamepad.input)
        .runningFold(TestState()) { previous, input ->
            val pressed = input.buttons - previous.input.buttons
            TestState(input, pressed.firstOrNull() ?: previous.lastButton)
        }
        .stateIn(viewModelScope, WhileVisible, TestState())

    init {
        gamepad.capturing = true
    }

    override fun onCleared() {
        gamepad.capturing = false
    }
}

/** Testes de desenvolvimento, que só existem na versão debug. */
class DiagnosticsViewModel(
    private val lightTester: LightTester,
    private val dataChannelReader: DataChannelReader,
) : ViewModel() {
    private val lightTest = MutableStateFlow<LightTest?>(null)

    /** `null` antes do primeiro teste. */
    val light: StateFlow<LightTest?> = lightTest

    private val dataChannelTest = MutableStateFlow<DataChannelTest?>(null)
    val dataChannel: StateFlow<DataChannelTest?> = dataChannelTest

    fun testLight(model: ControllerModel) {
        if (lightTest.value == LightTest.Running) return
        lightTest.value = LightTest.Running
        viewModelScope.launch { lightTest.value = lightTester.run(model) }
    }

    fun readByDataChannel() {
        if (dataChannelTest.value == DataChannelTest.Running) return
        dataChannelTest.value = DataChannelTest.Running
        viewModelScope.launch { dataChannelTest.value = dataChannelReader.readByDataChannel() }
    }
}

class SettingsViewModel(private val settings: SettingsStore) : ViewModel() {
    val wifiOnly: StateFlow<Boolean> = settings.wifiOnly.stateIn(viewModelScope, WhileVisible, true)

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settings.setWifiOnly(enabled) }
    }
}

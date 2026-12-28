package dev.dualsense.update.usb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import dev.dualsense.update.domain.model.ControllerConnection
import dev.dualsense.update.domain.model.ControllerInput
import dev.dualsense.update.domain.model.ControllerModel
import dev.dualsense.update.domain.model.DataChannelTest
import dev.dualsense.update.domain.model.FailureReason
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FlashException
import dev.dualsense.update.domain.model.UpdateStage
import dev.dualsense.update.domain.port.ControllerInputSource
import dev.dualsense.update.domain.port.ControllerMonitor
import dev.dualsense.update.domain.port.DataChannelReader
import dev.dualsense.update.domain.port.FirmwareFlasher
import dev.dualsense.update.domain.port.FlashProgress
import dev.dualsense.update.protocol.HidException
import dev.dualsense.update.protocol.InputReport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * Dono do controle ligado por USB. Um único laço procura, abre e lê o controle, e o [mutex]
 * garante que a leitura pare enquanto o firmware é gravado.
 */
class UsbControllerManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ControllerMonitor, ControllerInputSource, FirmwareFlasher, DataChannelReader {
    private val usb = context.getSystemService(UsbManager::class.java)
    private val permission = UsbPermissionRequester(context, usb)
    private val mutex = Mutex()
    private val state = MutableStateFlow<ControllerConnection>(ControllerConnection.Disconnected)
    private val inputs = MutableSharedFlow<ControllerInput>(replay = 0, extraBufferCapacity = 16)

    private var session: UsbControllerSession? = null
    private var lastSessionId = 0L
    private var job: Job? = null

    /** Último dispositivo para o qual o pedido foi mostrado. Evita reabrir o diálogo após uma recusa. */
    @Volatile private var askedFor: String? = null
    @Volatile private var dialogOpen = false

    override val connection: StateFlow<ControllerConnection> = state.asStateFlow()
    override val input: SharedFlow<ControllerInput> = inputs.asSharedFlow()

    /** Começa a procurar controles. Chamadas repetidas não têm efeito. */
    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        val previous = job
        job = scope.launch(io) {
            previous?.join()
            val answers = permission.register { dialogOpen = false }
            val detachments = registerDetachReceiver()
            try {
                while (isActive) {
                    val pause = mutex.withLock { step() }
                    if (pause) delay(SCAN_INTERVAL)
                }
            } finally {
                answers.close()
                detachments.close()
                withContext(NonCancellable) { mutex.withLock { closeSession() } }
            }
        }
    }

    /** Devolve o controle ao Android, que volta a usá-lo em jogos. */
    @Synchronized
    fun stop() {
        job?.cancel()
    }

    /** Mostra o pedido outra vez depois de uma recusa. */
    fun requestPermission() {
        askedFor = null
    }

    override suspend fun flash(sessionId: Long, image: FirmwareImage, progress: FlashProgress) =
        // Cancelar no meio deixaria o firmware pela metade.
        withContext(NonCancellable + io) {
            mutex.withLock {
                val current = session?.takeIf { it.id == sessionId } ?: throw FlashException(
                    UpdateStage.START, FailureReason.COMMUNICATION, CODE_DISCONNECTED,
                )
                current.flash(image, progress)
            }
        }

    override suspend fun readByDataChannel(): DataChannelTest = withContext(io) {
        mutex.withLock { session?.probeDataChannel() ?: DataChannelTest.Failed }
    }

    /** Um passo do laço. Devolve `true` quando não há nada para ler agora. */
    private suspend fun step(): Boolean {
        val attached = findController()
        val open = session
        if (open != null && open.deviceName != attached?.first?.deviceName) closeSession()
        if (attached == null) {
            askedFor = null
            dialogOpen = false
            state.value = ControllerConnection.Disconnected
            return true
        }

        val (device, model) = attached
        if (session == null && !open(device, model)) return true
        // Enquanto o controle reinicia, as leituras falham na hora; a pausa evita um laço sem espera.
        return !readInputs()
    }

    private fun findController(): Pair<UsbDevice, ControllerModel>? = usb.deviceList.values.firstNotNullOfOrNull {
        ControllerModel.fromUsbIds(it.vendorId, it.productId)?.let { model -> it to model }
    }

    private fun open(device: UsbDevice, model: ControllerModel): Boolean {
        if (!permission.hasPermission(device)) {
            if (askedFor != device.deviceName) {
                askedFor = device.deviceName
                dialogOpen = true
                permission.request(device)
            }
            state.value = ControllerConnection.PermissionRequired(model, dialogOpen)
            return false
        }
        dialogOpen = false
        return try {
            val opened = UsbControllerSession.open(usb, device, model, ++lastSessionId)
            session = opened
            state.value = ControllerConnection.Connected(opened.id, model, opened.info, battery = null)
            true
        } catch (_: HidException) {
            state.value = ControllerConnection.Unreadable(model)
            false
        } catch (_: SecurityException) {
            // A permissão caiu entre a consulta e a abertura; a próxima volta pede de novo.
            false
        }
    }

    /**
     * Lê por um intervalo curto, para que uma gravação consiga assumir o controle entre os passos.
     * Devolve `false` quando nenhum report chegou.
     */
    private fun readInputs(): Boolean {
        val current = session ?: return false
        var last: InputReport? = null
        repeat(READS_PER_STEP) {
            last = (current.readInput() ?: return@repeat).also { inputs.tryEmit(it.input) }
        }
        val battery = last?.battery ?: return false
        val connected = state.value as? ControllerConnection.Connected
        if (connected != null && connected.battery != battery) state.value = connected.copy(battery = battery)
        return true
    }

    private fun closeSession() {
        session?.close()
        session = null
        state.value = ControllerConnection.Disconnected
    }

    /** O laço percebe a saída sozinho; o aviso só torna a tela mais rápida quando não há gravação. */
    private fun registerDetachReceiver(): AutoCloseable {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                scope.launch(io) { mutex.withLock { if (findController() == null) closeSession() } }
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return AutoCloseable { context.unregisterReceiver(receiver) }
    }

    private companion object {
        val SCAN_INTERVAL = 500.milliseconds
        const val READS_PER_STEP = 8
        const val CODE_DISCONNECTED = "FW-000000-2"
    }
}

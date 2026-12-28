package dev.dualsense.update.domain.usecase

import dev.dualsense.update.domain.model.*
import dev.dualsense.update.domain.port.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.time.Duration.Companion.seconds

private val OLD = FirmwareVersion(0x0520)
private val NEW = FirmwareVersion(0x0630)

private fun connected(
    session: Long = 1, version: FirmwareVersion = OLD, series: Int = 0x0004,
    battery: Battery? = Battery(75, ChargeState.CHARGING), model: ControllerModel = ControllerModel.DUALSENSE,
) = ControllerConnection.Connected(session, model, ControllerInfo(series, version, 0x0600, null), battery)

private class FakeMonitor(initial: ControllerConnection) : ControllerMonitor {
    override val connection = MutableStateFlow(initial)
}

private class FakeRepository(
    var latest: FirmwareVersion = NEW, var problem: FirmwareProblem? = null, val onLoad: () -> Unit = {},
) : FirmwareRepository {
    override suspend fun latestVersion(series: ControllerSeries) =
        problem?.let { throw FirmwareUnavailableException(it, "falha") } ?: latest

    override suspend fun load(series: ControllerSeries, version: FirmwareVersion): FirmwareImage {
        onLoad()
        return FirmwareImage(series, version, ByteArray(1))
    }
}

private class FakeJournal : UpdateJournal {
    val events = mutableListOf<String>()
    override suspend fun markStarted() { events += "início" }
    override suspend fun markFinished() { events += "fim" }
    override suspend fun wasInterrupted() = events.lastOrNull() == "início"
}

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateFirmwareTest {
    private val journal = FakeJournal()
    private var flashes = 0

    private fun TestScope.update(
        monitor: FakeMonitor,
        repository: FakeRepository = FakeRepository(),
        phone: Int = 60,
        enabled: Boolean = true,
        onFlash: suspend CoroutineScope.() -> Unit = {},
    ): UpdateFirmware {
        val flasher = object : FirmwareFlasher {
            override suspend fun flash(sessionId: Long, image: FirmwareImage, progress: FlashProgress) {
                flashes++
                progress.onProgress(UpdateStage.WRITE, 50)
                backgroundScope.onFlash()
            }
        }
        return UpdateFirmware(
            monitor, repository, flasher, { phone }, journal,
            EvaluateReadiness(ReadinessPolicy(flashingEnabled = enabled)),
            AwaitReconnection(monitor, timeSource = testTimeSource),
        )
    }

    private fun List<UpdateState>.failure() = (last() as UpdateState.Failed).failure

    @Test
    fun `conclui so depois de reler uma versao maior`() = runTest {
        val monitor = FakeMonitor(connected())
        val states = update(monitor) {
            launch {
                delay(1.seconds)
                monitor.connection.value = ControllerConnection.Disconnected
                delay(5.seconds)
                monitor.connection.value = connected(session = 2, version = NEW)
            }
        }().toList()

        assertEquals(
            listOf(
                UpdateState.Running(UpdateStage.PREPARE, 0),
                UpdateState.Running(UpdateStage.WRITE, 50),
                UpdateState.Reconnecting(false),
                UpdateState.Completed(ControllerModel.DUALSENSE, OLD, NEW),
            ),
            states,
        )
        assertEquals(listOf("início", "fim"), journal.events)
    }

    @Test
    fun `controle que ainda nao reiniciou nao conta como reconexao`() = runTest {
        val failure = update(FakeMonitor(connected()))().toList().failure()
        assertEquals(FailureReason.DID_NOT_RECONNECT, failure.reason)
        assertEquals("FW-000000-2", failure.code)
        assertEquals(15_000, currentTime)
    }

    @Test
    fun `tempo do pedido de permissao nao conta nos 15 segundos`() = runTest {
        val monitor = FakeMonitor(connected())
        val states = update(monitor) {
            launch {
                delay(10.seconds)
                monitor.connection.value = ControllerConnection.PermissionRequired(ControllerModel.DUALSENSE, true)
                delay(60.seconds)
                monitor.connection.value = ControllerConnection.Disconnected
                delay(4.seconds)
                monitor.connection.value = connected(session = 2, version = NEW)
            }
        }().toList()
        assertTrue(UpdateState.Reconnecting(permissionNeeded = true) in states)
        assertTrue(states.last() is UpdateState.Completed)
    }

    @Test
    fun `versao que nao aumentou e falha`() = runTest {
        val monitor = FakeMonitor(connected())
        val failure = update(monitor) { monitor.connection.value = connected(session = 2) }().toList().failure()
        assertEquals(FailureReason.VERSION_NOT_INCREASED, failure.reason)
        assertEquals("FW-000011-1", failure.code)
    }

    @Test
    fun `falha da gravacao preserva etapa e codigo e fecha o registro`() = runTest {
        val states = update(FakeMonitor(connected())) {
            throw FlashException(UpdateStage.VERIFY, FailureReason.REJECTED_BY_CONTROLLER, "FW-000008-4")
        }().toList()
        assertEquals(
            UpdateFailure(UpdateStage.VERIFY, FailureReason.REJECTED_BY_CONTROLLER, "FW-000008-4"), states.failure(),
        )
        assertEquals(listOf("início", "fim"), journal.events)
    }

    @Test
    fun `controle retirado durante o download impede a gravacao`() = runTest {
        val monitor = FakeMonitor(connected())
        val repository = FakeRepository { monitor.connection.value = ControllerConnection.Disconnected }
        val failure = update(monitor, repository)().toList().failure()
        assertEquals(setOf(UpdateBlocker.CONTROLLER_NOT_CONNECTED), failure.blockers)
        assertEquals(0, flashes)
    }

    @Test
    fun `trava de gravacao, versao igual e firmware indisponivel nunca chegam ao controle`() = runTest {
        val locked = update(FakeMonitor(connected()), enabled = false)().toList().failure()
        assertEquals(setOf(UpdateBlocker.FLASHING_LOCKED), locked.blockers)

        val same = update(FakeMonitor(connected(version = NEW)))().toList().failure()
        assertEquals(setOf(UpdateBlocker.NOT_NEWER), same.blockers)

        val offline = update(FakeMonitor(connected()), FakeRepository(problem = FirmwareProblem.OFFLINE))()
            .toList().failure()
        assertEquals(FailureReason.FIRMWARE_UNAVAILABLE, offline.reason)

        assertEquals(0, flashes)
        assertTrue(journal.events.isEmpty())
    }
}

class EvaluateReadinessTest {
    private val evaluate = EvaluateReadiness(ReadinessPolicy(flashingEnabled = true))

    @ParameterizedTest
    @CsvSource("5, false", "15, true", "100, true")
    fun `bateria do controle segue o limite do legado`(percent: Int, ready: Boolean) {
        val blockers = evaluate(connected(battery = Battery(percent, ChargeState.DISCHARGING)), NEW, 60)
        assertEquals(ready, blockers.isEmpty())
    }

    @Test
    fun `serie desconhecida ou de outro modelo e recusada`() {
        assertEquals(setOf(UpdateBlocker.UNSUPPORTED_SERIES), evaluate(connected(series = 0x0099), NEW, 60))
        assertEquals(setOf(UpdateBlocker.UNSUPPORTED_SERIES), evaluate(connected(series = 0x0044), NEW, 60))
    }

    @Test
    fun `bateria desconhecida e celular fraco impedem`() {
        assertEquals(
            setOf(UpdateBlocker.CONTROLLER_BATTERY_UNKNOWN, UpdateBlocker.PHONE_BATTERY_LOW),
            evaluate(connected(battery = null), NEW, 19),
        )
    }
}

class CheckForUpdateTest {
    @Test
    fun `compara versoes e trata serie desconhecida`() = runTest {
        val check = CheckForUpdate(FakeRepository())
        assertEquals(FirmwareAvailability.UpdateAvailable(OLD, NEW), check(connected().info))
        assertEquals(FirmwareAvailability.UpToDate(NEW), check(connected(version = NEW).info))
        assertEquals(FirmwareAvailability.UnsupportedSeries, check(connected(series = 1).info))
        assertEquals(
            FirmwareAvailability.Unknown(FirmwareProblem.OFFLINE),
            CheckForUpdate(FakeRepository(problem = FirmwareProblem.OFFLINE))(connected().info),
        )
    }

    @Test
    fun `versao aceita prefixo e recusa texto estranho`() {
        assertEquals(NEW, FirmwareVersion.parse("0x0630"))
        assertEquals(NEW, FirmwareVersion.parse("0630"))
        assertNull(FirmwareVersion.parse("06300"))
        assertNull(FirmwareVersion.parse("0630/.."))
        assertFalse(FirmwareVersion(0x0217) > NEW)
    }
}

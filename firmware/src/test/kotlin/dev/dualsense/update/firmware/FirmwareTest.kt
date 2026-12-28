package dev.dualsense.update.firmware

import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.ControllerSeries.SERIES_0004
import dev.dualsense.update.domain.model.ControllerSeries.SERIES_0044
import dev.dualsense.update.domain.model.FirmwareProblem
import dev.dualsense.update.domain.model.FirmwareUnavailableException
import dev.dualsense.update.domain.model.FirmwareVersion
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

private val V630 = FirmwareVersion(0x0630)

private fun firmware(series: ControllerSeries = SERIES_0004, version: Int = 0x0630) =
    ByteArray(FirmwareImageValidator.IMAGE_SIZE).apply {
        fun put(offset: Int, value: Int) {
            this[offset] = value.toByte()
            this[offset + 1] = (value shr 8).toByte()
        }
        put(0x62, series.model.productId)
        put(0x74, series.code)
        put(0x78, version)
    }

class FirmwareCatalogTest {
    @Test
    fun `aceita versao com e sem prefixo e guarda o texto original`() {
        val catalog = FirmwareCatalog.parse(
            """{"FwUpdate0004LatestVersion":"0x0630","FwUpdate0044LatestVersion":"0217","ApplicationLatestVersion":"1.2.3.4"}""",
        )
        assertEquals(PublishedFirmware(V630, "0x0630"), catalog[SERIES_0004])
        assertEquals(PublishedFirmware(FirmwareVersion(0x0217), "0217"), catalog[SERIES_0044])
        assertNull(catalog[ControllerSeries.SERIES_000B])
    }

    @Test
    fun `ignora versao que alteraria a url`() {
        assertNull(FirmwareCatalog.parse("""{"FwUpdate0004LatestVersion":"../0630"}""")[SERIES_0004])
    }

    @Test
    fun `recusa conteudo que nao e um objeto json`() {
        assertThrows<IllegalArgumentException> { FirmwareCatalog.parse("<html>") }
        assertThrows<IllegalArgumentException> { FirmwareCatalog.parse("[]") }
    }
}

class FirmwareImageValidatorTest {
    private val validator = FirmwareImageValidator()

    private fun assertRefused(bytes: ByteArray) {
        val error = assertThrows<FirmwareUnavailableException> { validator.validate(bytes, SERIES_0004, V630) }
        assertEquals(FirmwareProblem.INVALID_FILE, error.problem)
    }

    @Test
    fun `aceita o arquivo esperado sem alterar o conteudo`() {
        val bytes = firmware()
        assertArrayEquals(bytes, validator.validate(bytes, SERIES_0004, V630).toByteArray())
    }

    @Test
    fun `recusa tamanho, produto, serie ou versao errados`() {
        assertRefused(firmware().copyOf(FirmwareImageValidator.IMAGE_SIZE - 1))
        assertRefused(ByteArray(0))
        assertRefused(firmware().also { it[0x62] = 0 })
        assertRefused(firmware(ControllerSeries.SERIES_000B))
        assertRefused(firmware(version = 0x0520))
    }

    /** Roda só quando `-Ddualsense.firmwareDir` aponta para os arquivos oficiais, que não ficam no projeto. */
    @Test
    fun `aceita os arquivos oficiais`() {
        val directory = System.getProperty("dualsense.firmwareDir")
        assumeTrue(!directory.isNullOrEmpty())
        for (series in ControllerSeries.entries) {
            val bytes = File(directory, "FWUPDATE${series.id}.bin").readBytes()
            val version = FirmwareVersion((bytes[0x78].toInt() and 0xFF) or ((bytes[0x79].toInt() and 0xFF) shl 8))
            println("Série ${series.id}: versão ${validator.validate(bytes, series, version).version}")
        }
    }
}

class RemoteFirmwareRepositoryTest {
    @TempDir
    lateinit var directory: File

    private val requests = mutableListOf<String>()
    private var info: () -> ByteArray = { """{"FwUpdate0004LatestVersion":"0x0630"}""".toByteArray() }
    private var binary: () -> ByteArray = { firmware() }
    private var downloadAllowed = true

    private fun repository() = RemoteFirmwareRepository(
        http = { url, _ ->
            requests += url
            if (url.endsWith("info.json")) info() else binary()
        },
        cache = FirmwareCache(directory),
        downloadPolicy = { downloadAllowed },
        baseUrl = "https://exemplo.test/fw",
    )

    private suspend fun problemOf(block: suspend () -> Unit): FirmwareProblem = try {
        block()
        throw AssertionError("Deveria falhar")
    } catch (e: FirmwareUnavailableException) {
        e.problem
    }

    @Test
    fun `usa na url o texto da versao como veio`() = runTest {
        repository().load(SERIES_0004, V630)
        assertEquals("https://exemplo.test/fw/fwupdate0004/0x0630/FWUPDATE0004.bin", requests.last())
    }

    @Test
    fun `segunda carga vem do cache`() = runTest {
        val repository = repository()
        repository.load(SERIES_0004, V630)
        requests.clear()
        repository.load(SERIES_0004, V630)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `cache corrompido e baixado de novo`() = runTest {
        FirmwareCache(directory).write(SERIES_0004, V630, ByteArray(10))
        assertEquals(FirmwareImageValidator.IMAGE_SIZE, repository().load(SERIES_0004, V630).size)
        assertTrue(requests.isNotEmpty())
    }

    @Test
    fun `sem rede usa a versao em cache`() = runTest {
        val repository = repository()
        repository.load(SERIES_0004, V630)
        info = { throw IOException("sem rede") }
        assertEquals(V630, repository.latestVersion(SERIES_0004))
        assertEquals(V630, repository.load(SERIES_0004, V630).version)
        assertEquals(FirmwareProblem.OFFLINE, problemOf { repository.latestVersion(SERIES_0044) })
    }

    @Test
    fun `erro do servidor e arquivo invalido sao distinguidos e nao vao para o cache`() = runTest {
        binary = { throw HttpStatusException(404) }
        assertEquals(FirmwareProblem.SERVER_ERROR, problemOf { repository().load(SERIES_0004, V630) })
        binary = { firmware(version = 0x0520) }
        assertEquals(FirmwareProblem.INVALID_FILE, problemOf { repository().load(SERIES_0004, V630) })
        assertTrue(directory.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `respeita a restricao de Wi-Fi sem baixar`() = runTest {
        downloadAllowed = false
        assertEquals(FirmwareProblem.WIFI_REQUIRED, problemOf { repository().load(SERIES_0004, V630) })
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `cache guarda so a versao mais recente`() {
        val cache = FirmwareCache(directory)
        cache.write(SERIES_0004, FirmwareVersion(0x0520), byteArrayOf(1))
        cache.write(SERIES_0004, V630, byteArrayOf(2))
        assertEquals(listOf("FWUPDATE0004-0630.bin"), directory.list().orEmpty().toList())
        assertEquals(V630, cache.newestVersion(SERIES_0004))
    }
}

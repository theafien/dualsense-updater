package dev.dualsense.update.firmware

import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FirmwareProblem
import dev.dualsense.update.domain.model.FirmwareUnavailableException
import dev.dualsense.update.domain.model.FirmwareVersion
import dev.dualsense.update.domain.port.FirmwareRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** Decide se o arquivo pode ser baixado agora, por exemplo quando o usuário só permite Wi-Fi. */
fun interface DownloadPolicy {
    suspend fun isDownloadAllowed(): Boolean
}

/** Baixa só o firmware da série pedida. Sem rede, usa o último arquivo em cache, como o app legado. */
class RemoteFirmwareRepository(
    private val http: HttpClient,
    private val cache: FirmwareCache,
    private val downloadPolicy: DownloadPolicy,
    private val validator: FirmwareImageValidator = FirmwareImageValidator(),
    private val baseUrl: String = OFFICIAL_URL,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : FirmwareRepository {
    private val mutex = Mutex()

    override suspend fun latestVersion(series: ControllerSeries): FirmwareVersion = locked {
        try {
            published(series).version
        } catch (e: FirmwareUnavailableException) {
            cache.newestVersion(series) ?: throw e
        }
    }

    override suspend fun load(series: ControllerSeries, version: FirmwareVersion): FirmwareImage = locked {
        cached(series, version) ?: download(series, version)
    }

    private fun cached(series: ControllerSeries, version: FirmwareVersion): FirmwareImage? {
        val bytes = cache.read(series, version) ?: return null
        return try {
            validator.validate(bytes, series, version)
        } catch (_: FirmwareUnavailableException) {
            cache.delete(series, version)
            null
        }
    }

    private suspend fun download(series: ControllerSeries, version: FirmwareVersion): FirmwareImage {
        if (!downloadPolicy.isDownloadAllowed()) {
            throw FirmwareUnavailableException(FirmwareProblem.WIFI_REQUIRED, "Download permitido só no Wi-Fi")
        }
        val published = published(series)
        if (published.version != version) {
            throw FirmwareUnavailableException(FirmwareProblem.SERVER_ERROR, "A versão $version não está publicada")
        }
        val url = "$baseUrl/fwupdate${series.id}/${published.path}/FWUPDATE${series.id}.bin"
        val image = validator.validate(fetch(url, FirmwareImageValidator.IMAGE_SIZE), series, version)
        try {
            cache.write(series, version, image.toByteArray())
        } catch (_: IOException) {
            // Sem espaço para o cache, a imagem em memória continua válida.
        }
        return image
    }

    private fun published(series: ControllerSeries): PublishedFirmware {
        val catalog = try {
            FirmwareCatalog.parse(fetch("$baseUrl/info.json", MAX_INFO_SIZE).decodeToString())
        } catch (e: IllegalArgumentException) {
            throw FirmwareUnavailableException(FirmwareProblem.SERVER_ERROR, "info.json inválido", e)
        }
        return catalog[series] ?: throw FirmwareUnavailableException(
            FirmwareProblem.SERVER_ERROR, "O servidor não informa a versão da série ${series.id}",
        )
    }

    private fun fetch(url: String, maxBytes: Int): ByteArray = try {
        http.get(url, maxBytes)
    } catch (e: HttpStatusException) {
        throw FirmwareUnavailableException(FirmwareProblem.SERVER_ERROR, "O servidor respondeu ${e.status}", e)
    } catch (e: IOException) {
        throw FirmwareUnavailableException(FirmwareProblem.OFFLINE, "Falha de rede", e)
    }

    private suspend fun <T> locked(block: suspend () -> T): T = mutex.withLock { withContext(io) { block() } }

    companion object {
        const val OFFICIAL_URL = "https://fwupdater.dl.playstation.net/fwupdater"
        private const val MAX_INFO_SIZE = 64 * 1024
    }
}

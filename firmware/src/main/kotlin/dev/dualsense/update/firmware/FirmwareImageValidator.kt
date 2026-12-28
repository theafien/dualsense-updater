package dev.dualsense.update.firmware

import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FirmwareImage
import dev.dualsense.update.domain.model.FirmwareProblem
import dev.dualsense.update.domain.model.FirmwareUnavailableException
import dev.dualsense.update.domain.model.FirmwareVersion

/** Confere o que dá para conferir sem a chave do CMAC, que só o controle conhece. */
class FirmwareImageValidator {
    fun validate(bytes: ByteArray, series: ControllerSeries, version: FirmwareVersion): FirmwareImage {
        check(bytes.size == IMAGE_SIZE) { "Tamanho ${bytes.size}, esperado $IMAGE_SIZE" }
        val productId = bytes.u16(PRODUCT_OFFSET)
        check(productId == series.model.productId) { "Arquivo de outro produto: %04X".format(productId) }
        val fileSeries = bytes.u16(SERIES_OFFSET)
        check(fileSeries == series.code) { "Arquivo da série %04X, esperada ${series.id}".format(fileSeries) }
        val fileVersion = FirmwareVersion(bytes.u16(VERSION_OFFSET))
        check(fileVersion == version) { "Arquivo na versão $fileVersion, esperada $version" }
        return FirmwareImage(series, version, bytes)
    }

    private inline fun check(condition: Boolean, message: () -> String) {
        if (!condition) throw FirmwareUnavailableException(FirmwareProblem.INVALID_FILE, message())
    }

    private fun ByteArray.u16(offset: Int) =
        (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

    companion object {
        const val IMAGE_SIZE = 950_272
        private const val PRODUCT_OFFSET = 0x62
        private const val SERIES_OFFSET = 0x74
        private const val VERSION_OFFSET = 0x78
    }
}

package dev.dualsense.update.firmware

import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FirmwareVersion
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Guarda só a versão mais recente de cada série. */
class FirmwareCache(private val directory: File) {
    fun read(series: ControllerSeries, version: FirmwareVersion): ByteArray? =
        file(series, version).takeIf { it.isFile }?.readBytes()

    fun newestVersion(series: ControllerSeries): FirmwareVersion? = files(series).mapNotNull(::versionOf).maxOrNull()

    fun write(series: ControllerSeries, version: FirmwareVersion, bytes: ByteArray) {
        Files.createDirectories(directory.toPath())
        val target = file(series, version)
        val partial = File(directory, "${target.name}.part")
        partial.writeBytes(bytes)
        // A troca de nome garante que nunca exista um arquivo final pela metade.
        Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        files(series).filter { it != target }.forEach { it.delete() }
    }

    fun delete(series: ControllerSeries, version: FirmwareVersion) {
        file(series, version).delete()
    }

    private fun file(series: ControllerSeries, version: FirmwareVersion) =
        File(directory, "FWUPDATE${series.id}-$version.bin")

    private fun files(series: ControllerSeries): List<File> =
        directory.listFiles { file -> file.name.startsWith("FWUPDATE${series.id}-") && file.extension == "bin" }
            .orEmpty().toList()

    private fun versionOf(file: File) = FirmwareVersion.parse(file.nameWithoutExtension.substringAfter('-'))
}

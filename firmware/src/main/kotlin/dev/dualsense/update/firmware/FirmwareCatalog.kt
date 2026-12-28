package dev.dualsense.update.firmware

import dev.dualsense.update.domain.model.ControllerSeries
import dev.dualsense.update.domain.model.FirmwareVersion
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Versão publicada. [path] é o texto original, porque a URL o usa exatamente como veio. */
data class PublishedFirmware(val version: FirmwareVersion, val path: String)

/** Conteúdo do `info.json`. */
class FirmwareCatalog private constructor(private val entries: Map<ControllerSeries, PublishedFirmware>) {
    operator fun get(series: ControllerSeries): PublishedFirmware? = entries[series]

    companion object {
        /** Campos ausentes ou malformados são ignorados. Lança [IllegalArgumentException] se não for JSON. */
        fun parse(text: String): FirmwareCatalog {
            val json = try {
                Json.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject
            } catch (e: SerializationException) {
                throw IllegalArgumentException("info.json inválido", e)
            } ?: throw IllegalArgumentException("info.json não é um objeto")

            val entries = ControllerSeries.entries.mapNotNull { series ->
                val raw = (json["FwUpdate${series.id}LatestVersion"] as? JsonPrimitive)
                    ?.takeIf { it.isString }?.content ?: return@mapNotNull null
                // A validação do formato também impede que o texto altere o caminho da URL.
                val version = FirmwareVersion.parse(raw) ?: return@mapNotNull null
                series to PublishedFirmware(version, raw.trim())
            }
            return FirmwareCatalog(entries.toMap())
        }
    }
}

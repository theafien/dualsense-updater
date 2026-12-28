package dev.dualsense.update.domain.model

const val SONY_VENDOR_ID = 0x054C

enum class ControllerModel(val productId: Int, val displayName: String) {
    DUALSENSE(0x0CE6, "DualSense"),
    DUALSENSE_EDGE(0x0DF2, "DualSense Edge");

    companion object {
        fun fromUsbIds(vendorId: Int, productId: Int): ControllerModel? =
            if (vendorId == SONY_VENDOR_ID) entries.find { it.productId == productId } else null
    }
}

/** Séries com firmware publicado. Uma série fora desta lista nunca pode ser gravada. */
enum class ControllerSeries(val code: Int, val model: ControllerModel) {
    SERIES_0004(0x0004, ControllerModel.DUALSENSE),
    SERIES_000B(0x000B, ControllerModel.DUALSENSE),
    SERIES_000E(0x000E, ControllerModel.DUALSENSE),
    SERIES_0044(0x0044, ControllerModel.DUALSENSE_EDGE);

    /** Texto usado nos nomes de arquivo e no `info.json`. */
    val id: String get() = code.toHex4()

    companion object {
        fun fromCode(code: Int): ControllerSeries? = entries.find { it.code == code }
    }
}

@JvmInline
value class FirmwareVersion(val value: Int) : Comparable<FirmwareVersion> {
    override fun compareTo(other: FirmwareVersion) = value.compareTo(other.value)
    override fun toString() = value.toHex4()

    companion object {
        private val FORMAT = Regex("(?:0[xX])?([0-9a-fA-F]{1,4})")

        /** Aceita `0630` e `0x0630`. */
        fun parse(text: String): FirmwareVersion? =
            FORMAT.matchEntire(text.trim())?.let { FirmwareVersion(it.groupValues[1].toInt(16)) }
    }
}

enum class ConnectionType { USB, BLUETOOTH }

enum class ChargeState { DISCHARGING, CHARGING, FULL, ERROR }

data class Battery(val percent: Int, val charge: ChargeState)

data class ControllerInfo(
    val seriesCode: Int,
    val firmware: FirmwareVersion,
    val hardware: Long,
    val bluetoothAddress: String?,
) {
    val series: ControllerSeries? get() = ControllerSeries.fromCode(seriesCode)
}

fun Int.toHex4(): String = "%04X".format(this)

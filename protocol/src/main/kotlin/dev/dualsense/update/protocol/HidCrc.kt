package dev.dualsense.update.protocol

import java.util.zip.CRC32

/** CRC32 dos reports Bluetooth: byte inicial + report sem os 4 últimos bytes, em little-endian. */
object HidCrc {
    const val INPUT = 0xA1
    const val FEATURE_GET = 0xA3
    const val FEATURE_SET = 0x53
    private const val SIZE = 4

    fun sign(seed: Int, report: ByteArray) {
        val crc = compute(seed, report)
        val offset = report.size - SIZE
        for (i in 0 until SIZE) report[offset + i] = (crc shr (8 * i)).toByte()
    }

    fun isValid(seed: Int, report: ByteArray): Boolean =
        report.size > SIZE && report.u32(report.size - SIZE) == compute(seed, report)

    private fun compute(seed: Int, report: ByteArray): Long = CRC32().run {
        update(seed)
        update(report, 0, report.size - SIZE)
        value
    }
}

package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.ConnectionType

/** Falha de comunicação HID. */
open class HidException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** O controle parou de responder dentro do limite. O app legado esperava para sempre. */
class HidTimeoutException(message: String) : HidException(message)

/** Único ponto que depende da plataforma. O report ID fica sempre no byte 0. */
interface HidTransport {
    val link: ConnectionType

    /** Envia o report inteiro ou lança [HidException]. */
    fun setFeature(report: ByteArray)

    /** Devolve exatamente [length] bytes ou lança [HidException]. */
    fun getFeature(reportId: Int, length: Int): ByteArray
}

internal fun ByteArray.u8(index: Int): Int = this[index].toInt() and 0xFF
internal fun ByteArray.u16(index: Int): Int = u8(index) or (u8(index + 1) shl 8)
internal fun ByteArray.u32(index: Int): Long = u16(index).toLong() or (u16(index + 2).toLong() shl 16)

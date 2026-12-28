package dev.dualsense.update.protocol

import dev.dualsense.update.domain.model.UpdateStage

/** Códigos exibidos pelo app legado, para o suporte falar a mesma língua. */
object UpdateErrorCodes {
    const val GENERIC = "FW-000000-1"

    private val STATUS = mapOf(
        UpdateStage.START to mapOf(
            0x01 to "FW-000004-1", 0x02 to "FW-000004-2", 0x03 to "FW-000004-3", 0x05 to "FW-000004-4",
            0x06 to "FW-000004-5", 0x11 to "FW-000004-6", 0xFF to "FW-000004-7",
        ),
        UpdateStage.WRITE to mapOf(
            0x02 to "FW-000006-1", 0x04 to "FW-000006-2", 0x11 to "FW-000006-3", 0xFF to "FW-000006-4",
        ),
        UpdateStage.VERIFY to mapOf(
            0x01 to "FW-000008-1", 0x02 to "FW-000008-2", 0x03 to "FW-000008-3",
            0x04 to "FW-000008-4", 0x11 to "FW-000008-5", 0xFF to "FW-000008-6",
        ),
    )
    private val COMMUNICATION = mapOf(
        UpdateStage.START to "FW-000005-8",
        UpdateStage.WRITE to "FW-000007-5",
        UpdateStage.VERIFY to "FW-000009-7",
        UpdateStage.FINALIZE to "FW-000010-1",
    )

    fun forStatus(stage: UpdateStage, status: Int): String = STATUS[stage]?.get(status) ?: GENERIC
    fun forCommunication(stage: UpdateStage): String = COMMUNICATION[stage] ?: GENERIC
}

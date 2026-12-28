package dev.dualsense.update.app.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.dualsense.update.app.R
import dev.dualsense.update.domain.model.Battery
import dev.dualsense.update.domain.model.ChargeState
import dev.dualsense.update.domain.model.FailureReason
import dev.dualsense.update.domain.model.FirmwareProblem
import dev.dualsense.update.domain.model.UpdateBlocker
import dev.dualsense.update.domain.model.UpdateStage

@Composable
fun batteryLabel(battery: Battery?): String = when (battery?.charge) {
    null, ChargeState.ERROR -> stringResource(R.string.unknown)
    ChargeState.CHARGING -> stringResource(R.string.battery_charging, battery.percent)
    ChargeState.FULL -> stringResource(R.string.battery_full, battery.percent)
    ChargeState.DISCHARGING -> stringResource(R.string.battery_percent, battery.percent)
}

@get:StringRes
val FirmwareProblem.message: Int
    get() = when (this) {
        FirmwareProblem.OFFLINE -> R.string.problem_offline
        FirmwareProblem.WIFI_REQUIRED -> R.string.problem_wifi
        FirmwareProblem.SERVER_ERROR -> R.string.problem_server
        FirmwareProblem.INVALID_FILE -> R.string.problem_invalid
    }

@get:StringRes
val UpdateBlocker.message: Int
    get() = when (this) {
        UpdateBlocker.CONTROLLER_NOT_CONNECTED -> R.string.blocker_not_connected
        UpdateBlocker.UNSUPPORTED_SERIES -> R.string.blocker_series
        UpdateBlocker.CONTROLLER_BATTERY_UNKNOWN -> R.string.blocker_controller_battery_unknown
        UpdateBlocker.CONTROLLER_BATTERY_LOW -> R.string.blocker_controller_battery
        UpdateBlocker.PHONE_BATTERY_LOW -> R.string.blocker_phone_battery
        UpdateBlocker.NOT_NEWER -> R.string.blocker_not_newer
        UpdateBlocker.FLASHING_LOCKED -> R.string.blocker_locked
    }

@get:StringRes
val FailureReason.message: Int
    get() = when (this) {
        FailureReason.NOT_READY -> R.string.error_not_ready
        FailureReason.FIRMWARE_UNAVAILABLE -> R.string.error_firmware
        FailureReason.COMMUNICATION -> R.string.error_communication
        FailureReason.REJECTED_BY_CONTROLLER -> R.string.error_rejected
        FailureReason.TIMEOUT -> R.string.error_timeout
        FailureReason.DID_NOT_RECONNECT -> R.string.error_reconnect
        FailureReason.VERSION_NOT_INCREASED -> R.string.error_version
        FailureReason.UNEXPECTED -> R.string.error_unexpected
    }

@get:StringRes
val UpdateStage.progressText: Int
    get() = when (this) {
        UpdateStage.PREPARE -> R.string.stage_prepare
        UpdateStage.START -> R.string.stage_start
        UpdateStage.WRITE -> R.string.stage_write
        UpdateStage.VERIFY -> R.string.stage_verify
        UpdateStage.FINALIZE, UpdateStage.RECONNECT -> R.string.stage_finalize
    }

@get:StringRes
val UpdateStage.shortName: Int
    get() = when (this) {
        UpdateStage.PREPARE -> R.string.stage_name_prepare
        UpdateStage.START -> R.string.stage_name_start
        UpdateStage.WRITE -> R.string.stage_name_write
        UpdateStage.VERIFY -> R.string.stage_name_verify
        UpdateStage.FINALIZE -> R.string.stage_name_finalize
        UpdateStage.RECONNECT -> R.string.stage_name_reconnect
    }

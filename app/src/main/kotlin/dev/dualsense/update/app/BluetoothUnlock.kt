package dev.dualsense.update.app

import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle

/**
 * Reabre o app com as funções ocultas liberadas só para ele, até ser fechado. Só o ADB consegue iniciar:
 * `am instrument --no-hidden-api-checks`. Não chama `finish()`, porque isso encerraria o app.
 */
class BluetoothUnlock : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        targetContext.startActivity(
            Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    companion object {
        fun command(packageName: String): String =
            "adb shell am instrument --no-hidden-api-checks $packageName/${BluetoothUnlock::class.java.name}"
    }
}

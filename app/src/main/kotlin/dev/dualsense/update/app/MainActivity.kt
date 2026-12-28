package dev.dualsense.update.app

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.dualsense.update.app.ui.AppNavigation
import dev.dualsense.update.app.ui.theme.DualSenseTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as DualSenseApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent { DualSenseTheme { AppNavigation(app.container) } }
    }

    override fun onStart() {
        super.onStart()
        app.onForegroundChanged(true)
    }

    override fun onStop() {
        // Girar a tela recria a Activity e não deve soltar o controle.
        if (!isChangingConfigurations) app.onForegroundChanged(false)
        super.onStop()
    }

    // Activity.dispatchKeyEvent é pública; a restrição do ComponentActivity é um falso positivo do lint.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        app.container.gamepadEvents.onKey(event) || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        app.container.gamepadEvents.onMotion(event) || super.dispatchGenericMotionEvent(event)
}

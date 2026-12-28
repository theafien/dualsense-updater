package dev.dualsense.update.app

import android.app.Application
import dev.dualsense.update.app.di.AppContainer
import dev.dualsense.update.service.UpdateCoordinator
import dev.dualsense.update.service.UpdateServiceHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class DualSenseApplication : Application(), UpdateServiceHost {
    lateinit var container: AppContainer
        private set

    override val updateCoordinator: UpdateCoordinator get() = container.updateCoordinator

    private val inForeground = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // O controle fica com o app só enquanto a tela está visível ou há uma atualização em curso.
        container.scope.launch {
            combine(inForeground, updateCoordinator.state) { visible, update -> visible || update.isActive }
                .distinctUntilChanged()
                .collect { needed -> if (needed) container.usb.start() else container.usb.stop() }
        }
    }

    fun onForegroundChanged(visible: Boolean) {
        inForeground.value = visible
        if (visible) container.gamepads.start() else container.gamepads.stop()
    }
}

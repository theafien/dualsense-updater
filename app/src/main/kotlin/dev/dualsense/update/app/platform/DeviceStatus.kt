package dev.dualsense.update.app.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import dev.dualsense.update.domain.port.PhoneBattery
import dev.dualsense.update.firmware.DownloadPolicy
import kotlinx.coroutines.flow.first

class AndroidPhoneBattery(context: Context) : PhoneBattery {
    private val manager = context.getSystemService(BatteryManager::class.java)
    override fun percent(): Int = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
}

class NetworkDownloadPolicy(context: Context, private val settings: SettingsStore) : DownloadPolicy {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override suspend fun isDownloadAllowed(): Boolean {
        if (!settings.wifiOnly.first()) return true
        // Sem rede nenhuma, deixa o download falhar com o erro correto.
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return true
        return network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            network.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}

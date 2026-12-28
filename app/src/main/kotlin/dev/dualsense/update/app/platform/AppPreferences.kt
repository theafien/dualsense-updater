package dev.dualsense.update.app.platform

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dev.dualsense.update.domain.port.UpdateJournal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    val wifiOnly: Flow<Boolean> = context.dataStore.data.map { it[WIFI_ONLY] ?: true }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[WIFI_ONLY] = enabled }
    }

    private companion object {
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
    }
}

class DataStoreUpdateJournal(private val context: Context) : UpdateJournal {
    override suspend fun markStarted() = set(true)
    override suspend fun markFinished() = set(false)
    override suspend fun wasInterrupted(): Boolean = context.dataStore.data.first()[IN_PROGRESS] ?: false

    private suspend fun set(value: Boolean) {
        context.dataStore.edit { it[IN_PROGRESS] = value }
    }

    private companion object {
        val IN_PROGRESS = booleanPreferencesKey("update_in_progress")
    }
}

package com.workflowmonitor.data.store

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Non-secret app settings stored via Jetpack DataStore. */
data class AppSettings(
    val darkMode: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val autoRefreshEnabled: Boolean = true,
    val developerModeEnabled: Boolean = false,
)

private val Context.settingsDataStore by preferencesDataStore(name = "app_settings")

class SettingsStore(private val context: Context) {

    private val DARK_MODE     = booleanPreferencesKey("dark_mode")
    private val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
    private val AUTO_REFRESH  = booleanPreferencesKey("auto_refresh_enabled")
    private val DEV_MODE      = booleanPreferencesKey("developer_mode_enabled")

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            darkMode             = prefs[DARK_MODE] ?: true,
            notificationsEnabled = prefs[NOTIFICATIONS] ?: true,
            autoRefreshEnabled   = prefs[AUTO_REFRESH] ?: true,
            developerModeEnabled = prefs[DEV_MODE] ?: false,
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[DARK_MODE] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[NOTIFICATIONS] = enabled }
    }

    suspend fun setAutoRefreshEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[AUTO_REFRESH] = enabled }
    }

    suspend fun setDeveloperModeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[DEV_MODE] = enabled }
    }
}

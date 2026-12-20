package com.hiki.vpn.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hiki.vpn.domain.model.AppSettings
import com.hiki.vpn.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.hikiPreferences: DataStore<Preferences> by preferencesDataStore(name = "hiki_settings")

/**
 * Пользовательские настройки и активный сервер в Jetpack DataStore (Preferences).
 */
class SettingsDataStore(context: Context) {

    private val dataStore = context.applicationContext.hikiPreferences

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val settings: Flow<AppSettings> = safeData.map { prefs ->
        AppSettings(
            themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
            autoConnect = prefs[Keys.AUTO_CONNECT] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
        )
    }.distinctUntilChanged()

    val activeServerId: Flow<Long?> = safeData.map { prefs ->
        prefs[Keys.ACTIVE_SERVER_ID]?.takeIf { it > 0L }
    }.distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.storageValue }
    }

    suspend fun setAutoConnect(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CONNECT] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setActiveServerId(id: Long?) {
        dataStore.edit { prefs ->
            if (id == null || id <= 0L) prefs.remove(Keys.ACTIVE_SERVER_ID)
            else prefs[Keys.ACTIVE_SERVER_ID] = id
        }
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val ACTIVE_SERVER_ID = longPreferencesKey("active_server_id")
    }
}

package com.hiki.vpn.domain.repository

import com.hiki.vpn.domain.model.AppSettings
import com.hiki.vpn.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAutoConnect(enabled: Boolean)
    suspend fun setNotificationsEnabled(enabled: Boolean)
}

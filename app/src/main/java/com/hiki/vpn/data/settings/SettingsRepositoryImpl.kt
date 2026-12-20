package com.hiki.vpn.data.settings

import com.hiki.vpn.domain.model.AppSettings
import com.hiki.vpn.domain.model.ThemeMode
import com.hiki.vpn.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val store: SettingsDataStore,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = store.settings

    override suspend fun setThemeMode(mode: ThemeMode) = store.setThemeMode(mode)

    override suspend fun setAutoConnect(enabled: Boolean) = store.setAutoConnect(enabled)

    override suspend fun setNotificationsEnabled(enabled: Boolean) = store.setNotificationsEnabled(enabled)
}

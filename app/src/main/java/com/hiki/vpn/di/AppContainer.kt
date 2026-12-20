package com.hiki.vpn.di

import android.content.Context
import android.util.Log
import com.hiki.vpn.data.legacy.LegacyProfileMigrator
import com.hiki.vpn.data.legacy.ProfileStore
import com.hiki.vpn.data.local.HikiDatabase
import com.hiki.vpn.data.repository.ServerRepositoryImpl
import com.hiki.vpn.data.repository.StatsRepositoryImpl
import com.hiki.vpn.data.repository.SubscriptionRepositoryImpl
import com.hiki.vpn.data.security.CryptoManager
import com.hiki.vpn.data.security.KeystoreCryptoManager
import com.hiki.vpn.data.security.ProtocolConfigCodec
import com.hiki.vpn.data.settings.SettingsDataStore
import com.hiki.vpn.data.settings.SettingsRepositoryImpl
import com.hiki.vpn.domain.repository.ServerRepository
import com.hiki.vpn.domain.repository.SettingsRepository
import com.hiki.vpn.domain.repository.StatsRepository
import com.hiki.vpn.domain.repository.SubscriptionRepository
import com.hiki.vpn.domain.vpn.VpnController
import com.hiki.vpn.engine.SingboxEngine
import com.hiki.vpn.engine.VpnControllerImpl
import com.hiki.vpn.parser.LinkParserRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ручной DI-контейнер (без Koin/Hilt).
 * Слои: UI -> Domain (репозитории, VpnController) -> Data/Engine/Parser/Config.
 */
object AppContainer {

    private lateinit var appContext: Context
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var legacyMigrationJob: Job? = null

    val database: HikiDatabase by lazy { HikiDatabase.create(appContext) }

    val cryptoManager: CryptoManager by lazy { KeystoreCryptoManager() }
    val protocolConfigCodec: ProtocolConfigCodec by lazy { ProtocolConfigCodec() }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(appContext) }

    val settingsRepository: SettingsRepository by lazy { SettingsRepositoryImpl(settingsDataStore) }
    val serverRepository: ServerRepository by lazy {
        ServerRepositoryImpl(
            serverDao = database.serverDao(),
            groupDao = database.serverGroupDao(),
            settingsDataStore = settingsDataStore,
            crypto = cryptoManager,
            codec = protocolConfigCodec,
        )
    }
    val subscriptionRepository: SubscriptionRepository by lazy {
        SubscriptionRepositoryImpl(database.subscriptionDao(), database.serverDao())
    }
    val statsRepository: StatsRepository by lazy { StatsRepositoryImpl(database.statsDao()) }

    val linkParserRegistry: LinkParserRegistry by lazy { LinkParserRegistry() }

    /** Устаревший файл этапа 0 — только для миграции. */
    val legacyProfileStore: ProfileStore by lazy { ProfileStore(appContext) }

    val engine: SingboxEngine by lazy { SingboxEngine(appContext) }
    val vpnController: VpnController by lazy { VpnControllerImpl(appContext) }

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext

        // Миграция этапа 0 -> Room выполняется в фоне и не блокирует запуск.
        legacyMigrationJob = appScope.launch {
            runCatching {
                LegacyProfileMigrator(legacyProfileStore, serverRepository).migrateIfNeeded()
            }.onFailure { Log.e(TAG, "Ошибка миграции устаревшего профиля", it) }
        }
    }

    /**
     * Дождаться завершения фоновой миграции профиля этапа 0.
     * Вызывается перед чтением активного сервера для подключения, чтобы
     * свежеустановленное приложение не пыталось подключиться до импорта.
     */
    suspend fun awaitLegacyMigration() {
        legacyMigrationJob?.join()
    }

    fun context(): Context = appContext

    private const val TAG = "HikiAppContainer"
}

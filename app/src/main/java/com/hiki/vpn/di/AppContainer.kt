package com.hiki.vpn.di

import android.content.Context
import com.hiki.vpn.data.ProfileStore
import com.hiki.vpn.engine.SingboxEngine

/**
 * Ручной DI-контейнер (без Koin/Hilt) — как зафиксировано в архитектуре HIKI VPN.
 * На этапе 0 содержит только то, что нужно для проверки VPN-движка.
 */
object AppContainer {

    private lateinit var appContext: Context

    val profileStore: ProfileStore by lazy { ProfileStore(appContext) }

    val engine: SingboxEngine by lazy { SingboxEngine(appContext) }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun context(): Context = appContext
}

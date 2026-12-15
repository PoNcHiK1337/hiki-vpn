package com.hiki.vpn

import android.app.Application
import com.hiki.vpn.di.AppContainer
import com.hiki.vpn.engine.LibboxRuntime

class HikiApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        LibboxRuntime.setup(this)
    }
}

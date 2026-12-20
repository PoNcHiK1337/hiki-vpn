package com.hiki.vpn

import android.app.Application
import com.hiki.vpn.diagnostics.DiagnosticsLog
import com.hiki.vpn.di.AppContainer
import com.hiki.vpn.engine.LibboxRuntime

class HikiApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        DiagnosticsLog.initialize(this)
        // Импортируем отчёт libbox до Libbox.setup(): setup архивирует и
        // пересоздаёт CrashReport-файл.
        DiagnosticsLog.importPreviousNativeCrash()
        AppContainer.init(this)
        LibboxRuntime.setup(this)
        DiagnosticsLog.info(TAG, "Приложение запущено, libbox=${LibboxRuntime.version()}")
    }

    private companion object {
        const val TAG = "HikiApplication"
    }
}

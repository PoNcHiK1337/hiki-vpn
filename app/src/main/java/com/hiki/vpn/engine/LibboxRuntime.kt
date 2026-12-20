package com.hiki.vpn.engine

import android.content.Context
import android.util.Log
import com.hiki.libbox.Libbox
import com.hiki.libbox.SetupOptions
import com.hiki.vpn.BuildConfig
import com.hiki.vpn.diagnostics.DiagnosticsLog
import java.io.File

/**
 * Инициализация libbox (sing-box) — один раз на процесс.
 */
object LibboxRuntime {

    private const val TAG = "HikiLibbox"

    private val lock = Any()
    private var initialized = false

    fun setup(context: Context) {
        synchronized(lock) {
            if (initialized) return

            val baseDir = context.filesDir
            val workingDir = File(baseDir, "working").apply { mkdirs() }
            val tempDir = File(context.cacheDir, "libbox").apply { mkdirs() }

            val options = SetupOptions()
            options.setBasePath(baseDir.absolutePath)
            options.setWorkingPath(workingDir.absolutePath)
            options.setTempPath(tempDir.absolutePath)
            options.setFixAndroidStack(true)
            options.setCommandServerListenPort(0)
            options.setCommandServerSecret("")
            options.setLogMaxLines(2000L)
            options.setDebug(BuildConfig.DEBUG)
            options.setCrashReportSource("HIKI VPN")
            options.setAppVersion(BuildConfig.VERSION_NAME)
            options.setAppMarketingVersion(BuildConfig.VERSION_NAME)
            options.setOomKillerEnabled(false)
            options.setPowerReportEnabled(false)

            Libbox.setup(options)
            initialized = true
            DiagnosticsLog.info(TAG, "libbox setup ok: version=${Libbox.version()}")
            Log.i(TAG, "setup ok: libbox=${Libbox.version()}, go=${Libbox.goVersion()}")
        }
    }

    fun checkConfig(configJson: String) {
        Libbox.checkConfig(configJson)
    }

    fun version(): String = runCatching { Libbox.version() }.getOrDefault("unknown")
}

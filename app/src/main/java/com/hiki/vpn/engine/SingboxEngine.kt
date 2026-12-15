package com.hiki.vpn.engine

import android.content.Context
import android.util.Log
import com.hiki.libbox.CommandServer
import com.hiki.libbox.CommandServerHandler
import com.hiki.libbox.Libbox
import com.hiki.libbox.OverrideOptions
import com.hiki.libbox.SystemProxyStatus

/**
 * Обёртка над libbox CommandServer: запуск/остановка sing-box в процессе приложения.
 * TUN fd создаётся через [PlatformBridge.openTun] во время startOrReloadService.
 */
class SingboxEngine(@Suppress("unused") private val context: Context) {

    @Volatile
    private var server: CommandServer? = null

    @Volatile
    private var bridge: PlatformBridge? = null

    /** Вызывается, если sing-box сам инициировал остановку (фатальная ошибка). */
    @Volatile
    var onStopped: ((String) -> Unit)? = null

    private val handler = object : CommandServerHandler {
        override fun serviceStop() {
            Log.i(TAG, "serviceStop from sing-box")
            onStopped?.invoke("sing-box остановил сервис")
        }

        override fun serviceReload() {
            Log.i(TAG, "serviceReload from sing-box")
        }

        override fun getSystemProxyStatus(): SystemProxyStatus = SystemProxyStatus().apply {
            setAvailable(false)
            setEnabled(false)
        }

        override fun setSystemProxyEnabled(enabled: Boolean) {
            // Системный прокси на этапе 0 не поддерживаем.
        }

        override fun triggerNativeCrash() {
            throw UnsupportedOperationException("native crash trigger отключён")
        }

        override fun writeDebugMessage(message: String) {
            Log.d(TAG, message)
        }

        override fun connectSSHAgent(): Int {
            throw UnsupportedOperationException("SSH agent не поддерживается")
        }
    }

    @Synchronized
    fun start(bridge: PlatformBridge, configJson: String) {
        stop()

        LibboxRuntime.setup(context)

        val newServer = Libbox.newCommandServer(handler, bridge)
        newServer.start()
        try {
            newServer.startOrReloadService(configJson, OverrideOptions())
        } catch (t: Throwable) {
            runCatching { newServer.close() }
            throw t
        }

        server = newServer
        this.bridge = bridge
        Log.i(TAG, "sing-box started")
    }

    @Synchronized
    fun stop() {
        val current = server
        server = null
        if (current != null) {
            runCatching { current.closeService() }
                .onFailure { Log.w(TAG, "closeService failed", it) }
            runCatching { current.close() }
                .onFailure { Log.w(TAG, "close failed", it) }
            Log.i(TAG, "sing-box stopped")
        }
        bridge?.closeTun()
        bridge = null
    }

    fun isRunning(): Boolean = server != null

    companion object {
        private const val TAG = "HikiEngine"
    }
}

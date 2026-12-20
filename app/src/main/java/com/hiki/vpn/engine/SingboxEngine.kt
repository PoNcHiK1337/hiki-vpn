package com.hiki.vpn.engine

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.hiki.libbox.CommandClient
import com.hiki.libbox.CommandClientHandler
import com.hiki.libbox.CommandClientOptions
import com.hiki.libbox.CommandServer
import com.hiki.libbox.CommandServerHandler
import com.hiki.libbox.ConnectionEvents
import com.hiki.libbox.Libbox
import com.hiki.libbox.LogIterator
import com.hiki.libbox.OutboundGroupItemIterator
import com.hiki.libbox.OutboundGroupIterator
import com.hiki.libbox.OverrideOptions
import com.hiki.libbox.StatusMessage
import com.hiki.libbox.StringIterator
import com.hiki.libbox.SystemProxyStatus
import com.hiki.vpn.diagnostics.DiagnosticsLog
import com.hiki.vpn.domain.model.TrafficSnapshot

/**
 * Обёртка над libbox CommandServer + CommandClient:
 *  - CommandServer запускает/останавливает sing-box в процессе приложения;
 *  - CommandClient подписывается на статус (реальный трафик) через command.sock.
 * TUN fd создаётся через [PlatformBridge.openTun] во время startOrReloadService.
 */
class SingboxEngine(@Suppress("unused") private val context: Context) {

    @Volatile
    private var server: CommandServer? = null

    @Volatile
    private var trafficClient: CommandClient? = null

    @Volatile
    private var bridge: PlatformBridge? = null

    private val trafficLock = Any()
    private var lastUploadTotal = -1L
    private var lastDownloadTotal = -1L
    private var lastStatusAt = 0L

    /** Вызывается, если sing-box сам инициировал остановку (фатальная ошибка). */
    @Volatile
    var onStopped: ((String) -> Unit)? = null

    private val handler = object : CommandServerHandler {
        override fun serviceStop() {
            Log.i(TAG, "serviceStop from sing-box")
            DiagnosticsLog.warn(TAG, "sing-box инициировал остановку сервиса")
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
            // Системный прокси не поддерживается.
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

    private val trafficHandler = object : CommandClientHandler {
        override fun clearLogs() = Unit

        override fun connected() {
            Log.i(TAG, "traffic client connected")
        }

        override fun disconnected(message: String?) {
            Log.i(TAG, "traffic client disconnected: $message")
        }

        override fun initializeClashMode(modeList: StringIterator?, currentMode: String?) = Unit

        override fun setDefaultLogLevel(level: Int) = Unit

        override fun updateClashMode(newMode: String?) = Unit

        override fun writeConnectionEvents(events: ConnectionEvents?) = Unit

        override fun writeGroups(message: OutboundGroupIterator?) = Unit

        override fun writeLogs(messageList: LogIterator?) = Unit

        override fun writeOutbounds(message: OutboundGroupItemIterator?) = Unit

        override fun writeStatus(message: StatusMessage?) {
            if (message == null) return
            onTrafficStatus(message)
        }
    }

    @Synchronized
    fun start(bridge: PlatformBridge, configJson: String) {
        stop()

        LibboxRuntime.setup(context)

        val newServer = Libbox.newCommandServer(handler, bridge)
        var serviceStartAttempted = false
        try {
            newServer.start()
            serviceStartAttempted = true
            newServer.startOrReloadService(configJson, OverrideOptions())
        } catch (t: Throwable) {
            DiagnosticsLog.error(TAG, "Не удалось запустить sing-box", t)
            if (serviceStartAttempted) {
                runCatching { newServer.closeService() }
                    .onFailure { DiagnosticsLog.warn(TAG, "closeService after failed start failed", it) }
            }
            runCatching { newServer.close() }
                .onFailure { DiagnosticsLog.warn(TAG, "close server after failed start failed", it) }
            bridge.release()
            throw t
        }

        server = newServer
        this.bridge = bridge
        startTrafficClient()
        DiagnosticsLog.info(TAG, "sing-box запущен")
        Log.i(TAG, "sing-box started")
    }

    @Synchronized
    fun stop() {
        stopTrafficClient()
        val current = server
        server = null
        if (current != null) {
            runCatching { current.closeService() }
                .onFailure { DiagnosticsLog.warn(TAG, "closeService failed", it) }
            runCatching { current.close() }
                .onFailure { DiagnosticsLog.warn(TAG, "close failed", it) }
            Log.i(TAG, "sing-box stopped")
        }
        val currentBridge = bridge
        bridge = null
        currentBridge?.release()
        synchronized(trafficLock) {
            lastUploadTotal = -1L
            lastDownloadTotal = -1L
            lastStatusAt = 0L
        }
    }

    fun isRunning(): Boolean = server != null

    private fun startTrafficClient() {
        runCatching {
            val options = CommandClientOptions().apply {
                // В sing-box 1.14.9 значение передаётся как time.Duration в наносекундах:
                // 1e9 = 1 секунда (проверено в JVM-тесте: 500 приводит к шторму колбэков).
                statusInterval = 1_000_000_000L
                addCommand(Libbox.CommandStatus)
            }
            val client = Libbox.newCommandClient(trafficHandler, options)
            trafficClient = client
            client.connect()
        }.onFailure { error ->
            DiagnosticsLog.warn(TAG, "traffic client unavailable", error)
            Log.w(TAG, "traffic client unavailable: ${error.message}")
            trafficClient = null
        }
    }

    private fun stopTrafficClient() {
        val client = trafficClient
        trafficClient = null
        if (client != null) {
            runCatching { client.disconnect() }
                .onFailure { DiagnosticsLog.warn(TAG, "traffic client disconnect failed", it) }
        }
        synchronized(trafficLock) {
            lastUploadTotal = -1L
            lastDownloadTotal = -1L
            lastStatusAt = 0L
        }
    }

    /**
     * writeStatus вызывается из потока Go. Считаем скорость по разнице
     * накопительных счётчиков и времени между статусами.
     */
    private fun onTrafficStatus(message: StatusMessage) {
        val now = SystemClock.elapsedRealtime()
        val uploadTotal = message.uplinkTotal.coerceAtLeast(0L)
        val downloadTotal = message.downlinkTotal.coerceAtLeast(0L)
        val available = message.trafficAvailable

        val snapshot = synchronized(trafficLock) {
            var uploadSpeed = 0L
            var downloadSpeed = 0L
            if (lastStatusAt > 0L && now > lastStatusAt && lastUploadTotal >= 0L && lastDownloadTotal >= 0L) {
                val elapsed = now - lastStatusAt
                uploadSpeed = ((uploadTotal - lastUploadTotal).coerceAtLeast(0L) * 1000L) / elapsed
                downloadSpeed = ((downloadTotal - lastDownloadTotal).coerceAtLeast(0L) * 1000L) / elapsed
            }
            lastUploadTotal = uploadTotal
            lastDownloadTotal = downloadTotal
            lastStatusAt = now
            TrafficSnapshot(
                uploadBytes = uploadTotal,
                downloadBytes = downloadTotal,
                uploadSpeedBytesPerSec = uploadSpeed,
                downloadSpeedBytesPerSec = downloadSpeed,
                available = available,
            )
        }
        EngineStatus.updateTraffic(snapshot)
    }

    companion object {
        private const val TAG = "HikiEngine"
    }
}

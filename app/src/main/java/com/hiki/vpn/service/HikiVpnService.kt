package com.hiki.vpn.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.util.Log
import com.hiki.vpn.MainActivity
import com.hiki.vpn.R
import com.hiki.vpn.config.EngineConfig
import com.hiki.vpn.diagnostics.DiagnosticsLog
import com.hiki.vpn.di.AppContainer
import com.hiki.vpn.engine.ConnectionErrors
import com.hiki.vpn.engine.EngineStatus
import com.hiki.vpn.engine.IpChecker
import com.hiki.vpn.engine.LibboxRuntime
import com.hiki.vpn.engine.PlatformBridge
import com.hiki.vpn.engine.TunnelIpCheck
import com.hiki.vpn.engine.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class HikiVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val actionMutex = Mutex()

    private val tunnelIpCheck = TunnelIpCheck(
        scope = scope,
        fetch = { IpChecker.fetch() },
        onResult = ::onTunnelIpChecked,
    )

    private lateinit var bridge: PlatformBridge

    @Volatile
    private var sessionStartedAt: Long? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        bridge = PlatformBridge(this, this)
        DiagnosticsLog.info(TAG, "VPN-сервис создан")
        AppContainer.engine.onStopped = { reason ->
            tunnelIpCheck.cancel()
            scope.launch {
                actionMutex.withLock {
                    tunnelIpCheck.cancel()
                    runCatching { AppContainer.engine.stop() }
                        .onFailure { DiagnosticsLog.error(TAG, "engine.stop failed after serviceStop", it) }
                    clearSession()
                    EngineStatus.setState(VpnState.Error(reason))
                    shutdownService()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> handleConnect()
            ACTION_DISCONNECT -> handleDisconnect()
            else -> {
                if (EngineStatus.state.value is VpnState.Idle) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleConnect() {
        tunnelIpCheck.cancel()
        try {
            startForegroundWithType(buildNotification("Подключение…"))
        } catch (t: Throwable) {
            DiagnosticsLog.error(TAG, "startForeground failed", t)
            EngineStatus.setState(
                VpnState.Error(
                    "Не удалось запустить VPN-сервис. Проверьте разрешение на уведомления и попробуйте ещё раз.",
                ),
            )
            DiagnosticsLog.publishDiagnostics()
            runCatching { stopSelf() }
            return
        }

        EngineStatus.setState(VpnState.Connecting)
        EngineStatus.setTunnelIp(null)
        EngineStatus.setIpCheckDone(false)
        EngineStatus.resetTraffic()
        EngineStatus.log("")
        DiagnosticsLog.info(TAG, "Запрошено подключение")

        scope.launch {
            actionMutex.withLock {
                try {
                    AppContainer.awaitLegacyMigration()
                    val profile = AppContainer.serverRepository.getActive()
                        ?: error("Сервер не выбран. Добавьте или выберите сервер на вкладке «Серверы».")
                    DiagnosticsLog.info(TAG, "Профиль загружен: protocol=${profile.protocol}")

                    val config = EngineConfig.build(profile)
                    LibboxRuntime.checkConfig(config)
                    DiagnosticsLog.info(TAG, "Конфигурация sing-box проверена")

                    AppContainer.engine.start(bridge, config)
                    DiagnosticsLog.info(TAG, "Движок sing-box запущен")
                    val startedAt = System.currentTimeMillis()
                    sessionStartedAt = startedAt
                    EngineStatus.setState(VpnState.Connected(startedAt))
                    updateNotification("Подключено · ${profile.displayName}")

                    // Проверка IP идёт в фоне и не удерживает actionMutex,
                    // поэтому отключение VPN не ждёт её завершения.
                    tunnelIpCheck.start()
                    DiagnosticsLog.info(TAG, "Запущена проверка внешнего IP через туннель")
                } catch (t: Throwable) {
                    tunnelIpCheck.cancel()
                    DiagnosticsLog.error(TAG, "Ошибка подключения", t)
                    runCatching { AppContainer.engine.stop() }
                        .onFailure { DiagnosticsLog.error(TAG, "engine.stop failed after connect error", it) }
                    sessionStartedAt = null
                    clearSession()
                    EngineStatus.setState(VpnState.Error(ConnectionErrors.toUserMessage(t)))
                    DiagnosticsLog.publishDiagnostics()
                    shutdownService()
                }
            }
        }
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun handleDisconnect() {
        DiagnosticsLog.info(TAG, "Запрошено отключение")
        // Снимаем проверку IP сразу, не дожидаясь блокировки действий.
        tunnelIpCheck.cancel()
        scope.launch {
            try {
                actionMutex.withLock {
                    tunnelIpCheck.cancel()
                    recordSessionAndStop()
                    EngineStatus.setState(VpnState.Idle)
                    EngineStatus.setIpCheckDone(false)
                    EngineStatus.log("")
                    shutdownService()
                }
            } catch (t: Throwable) {
                tunnelIpCheck.cancel()
                DiagnosticsLog.error(TAG, "Ошибка при отключении", t)
                runCatching { AppContainer.engine.stop() }
                EngineStatus.setState(VpnState.Idle)
                EngineStatus.setIpCheckDone(false)
                shutdownService()
            }
        }
    }

    private fun onTunnelIpChecked(result: Result<String>) {
        if (EngineStatus.state.value !is VpnState.Connected) return
        result.onSuccess { ip ->
            EngineStatus.setTunnelIp(ip)
            EngineStatus.setIpCheckDone(true)
            DiagnosticsLog.info(TAG, "Туннель запущен, внешний IP получен")
        }.onFailure { error ->
            EngineStatus.setTunnelIp(null)
            EngineStatus.setIpCheckDone(true)
            EngineStatus.log("Туннель запущен, но проверить внешний IP через него не удалось")
            DiagnosticsLog.warn(TAG, "IpChecker не смог определить внешний IP", error)
        }
    }

    /**
     * Останавливает движок и сохраняет итоги сессии в Room.
     * Трафик читается до остановки: SingboxEngine.stop() не обнуляет EngineStatus.traffic.
     */
    private suspend fun recordSessionAndStop() {
        val traffic = EngineStatus.traffic.value
        val startedAt = sessionStartedAt
        AppContainer.engine.stop()
        sessionStartedAt = null
        if (startedAt != null) {
            val durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            runCatching {
                AppContainer.statsRepository.recordSession(
                    uploadBytes = traffic.uploadBytes,
                    downloadBytes = traffic.downloadBytes,
                    durationMs = durationMs,
                )
            }.onFailure {
                Log.w(TAG, "Не удалось сохранить статистику сессии", it)
                DiagnosticsLog.warn(TAG, "Не удалось сохранить статистику сессии", it)
            }
        }
        EngineStatus.resetTraffic()
        EngineStatus.setTunnelIp(null)
    }

    private fun clearSession() {
        EngineStatus.resetTraffic()
        EngineStatus.setTunnelIp(null)
        EngineStatus.setIpCheckDone(false)
    }

    private fun shutdownService() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }.onFailure { DiagnosticsLog.warn(TAG, "shutdownService failed", it) }
    }

    override fun onRevoke() {
        DiagnosticsLog.warn(TAG, "VPN-разрешение отозвано системой")
        tunnelIpCheck.cancel()
        scope.launch {
            actionMutex.withLock {
                tunnelIpCheck.cancel()
                runCatching { recordSessionAndStop() }
                    .onFailure { DiagnosticsLog.error(TAG, "recordSessionAndStop failed on revoke", it) }
                EngineStatus.setState(VpnState.Idle)
                EngineStatus.setIpCheckDone(false)
                EngineStatus.log("VPN отключён системой (разрешение отозвано)")
                shutdownService()
            }
        }
    }

    override fun onDestroy() {
        DiagnosticsLog.info(TAG, "VPN-сервис уничтожен")
        tunnelIpCheck.cancel()
        AppContainer.engine.onStopped = null
        // Останавливаем движок в отдельном потоке: closeService блокирующий.
        Thread({
            runCatching { AppContainer.engine.stop() }
                .onFailure { DiagnosticsLog.error(TAG, "engine.stop failed in onDestroy", it) }
        }, "hiki-engine-stop").start()
        scope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "VPN-соединение",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Постоянное уведомление о состоянии VPN"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("HIKI VPN")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification(text: String) {
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, buildNotification(text))
        }.onFailure { DiagnosticsLog.warn(TAG, "updateNotification failed", it) }
    }

    companion object {
        const val ACTION_CONNECT = "com.hiki.vpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.hiki.vpn.action.DISCONNECT"

        private const val TAG = "HikiVpnService"
        private const val CHANNEL_ID = "hiki_vpn"
        private const val NOTIFICATION_ID = 1001
    }
}

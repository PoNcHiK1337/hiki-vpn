package com.hiki.vpn.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import com.hiki.vpn.MainActivity
import com.hiki.vpn.R
import com.hiki.vpn.di.AppContainer
import com.hiki.vpn.engine.EngineConfig
import com.hiki.vpn.engine.EngineStatus
import com.hiki.vpn.engine.IpChecker
import com.hiki.vpn.engine.LibboxRuntime
import com.hiki.vpn.engine.PlatformBridge
import com.hiki.vpn.engine.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class HikiVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var bridge: PlatformBridge

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        bridge = PlatformBridge(this, this)
        AppContainer.engine.onStopped = { reason ->
            scope.launch {
                AppContainer.engine.stop()
                EngineStatus.setTunnelIp(null)
                EngineStatus.setState(VpnState.Error(reason))
                shutdownService()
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
        startForeground(NOTIFICATION_ID, buildNotification("Подключение…"))
        EngineStatus.setState(VpnState.Connecting)
        EngineStatus.setTunnelIp(null)
        EngineStatus.setIpCheckDone(false)

        scope.launch {
            try {
                val profile = AppContainer.profileStore.load()
                    ?.takeIf { it.isFilled }
                    ?: error("Профиль не заполнен. Откройте «Тестовый профиль» и укажите server/uuid.")

                val config = EngineConfig.build(profile)
                LibboxRuntime.checkConfig(config)

                AppContainer.engine.start(bridge, config)

                EngineStatus.setState(VpnState.Connected(System.currentTimeMillis()))
                updateNotification("Подключено · ${profile.name}")

                val ip = runCatching { IpChecker.fetch() }.getOrNull()
                EngineStatus.setTunnelIp(ip)
                EngineStatus.setIpCheckDone(true)
                if (ip == null) {
                    EngineStatus.log("Не удалось проверить внешний IP через туннель")
                }
            } catch (t: Throwable) {
                AppContainer.engine.stop()
                EngineStatus.setState(VpnState.Error(t.message ?: t.toString()))
                shutdownService()
            }
        }
    }

    private fun handleDisconnect() {
        scope.launch {
            AppContainer.engine.stop()
            EngineStatus.setTunnelIp(null)
            EngineStatus.setState(VpnState.Idle)
            shutdownService()
        }
    }

    private fun shutdownService() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        scope.launch {
            AppContainer.engine.stop()
            EngineStatus.setTunnelIp(null)
            EngineStatus.setState(VpnState.Idle)
            shutdownService()
        }
    }

    override fun onDestroy() {
        AppContainer.engine.onStopped = null
        // Останавливаем движок в отдельном потоке: closeService блокирующий.
        Thread { AppContainer.engine.stop() }.start()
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
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val ACTION_CONNECT = "com.hiki.vpn.action.CONNECT"
        const val ACTION_DISCONNECT = "com.hiki.vpn.action.DISCONNECT"

        private const val CHANNEL_ID = "hiki_vpn"
        private const val NOTIFICATION_ID = 1001
    }
}

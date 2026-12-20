package com.hiki.vpn.engine

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.hiki.vpn.domain.model.ConnectionState
import com.hiki.vpn.domain.model.TrafficSnapshot
import com.hiki.vpn.domain.vpn.VpnController
import com.hiki.vpn.service.HikiVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Реализация доменного контракта VPN поверх существующего HikiVpnService и EngineStatus.
 * Прячет libbox/VpnService-детали от UI.
 */
class VpnControllerImpl(private val context: Context) : VpnController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val connectionState: StateFlow<ConnectionState> =
        EngineStatus.state.map { it.toDomain() }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = EngineStatus.state.value.toDomain(),
        )

    override val traffic: StateFlow<TrafficSnapshot> = EngineStatus.traffic
    override val baselineIp: StateFlow<String?> = EngineStatus.baselineIp
    override val tunnelIp: StateFlow<String?> = EngineStatus.tunnelIp
    override val ipCheckDone: StateFlow<Boolean> = EngineStatus.ipCheckDone

    override val logMessage: StateFlow<String?> =
        EngineStatus.lastLog.map { it.ifBlank { null } }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

    override fun connect() {
        val intent = Intent(context, HikiVpnService::class.java)
            .setAction(HikiVpnService.ACTION_CONNECT)
        ContextCompat.startForegroundService(context, intent)
    }

    override fun disconnect() {
        val intent = Intent(context, HikiVpnService::class.java)
            .setAction(HikiVpnService.ACTION_DISCONNECT)
        context.startService(intent)
    }

    override suspend fun refreshBaselineIp() {
        if (EngineStatus.state.value !is VpnState.Idle) return
        runCatching { IpChecker.fetch() }
            .onSuccess { EngineStatus.setBaselineIp(it) }
            .onFailure { Log.w(TAG, "Не удалось получить IP до VPN: ${it.message}") }
    }

    private fun VpnState.toDomain(): ConnectionState = when (this) {
        is VpnState.Idle -> ConnectionState.Disconnected
        is VpnState.Connecting -> ConnectionState.Connecting
        is VpnState.Connected -> ConnectionState.Connected(since)
        is VpnState.Error -> ConnectionState.Failed(message)
    }

    companion object {
        private const val TAG = "HikiVpnController"
    }
}

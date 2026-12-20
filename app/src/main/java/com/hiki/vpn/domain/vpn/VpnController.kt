package com.hiki.vpn.domain.vpn

import com.hiki.vpn.domain.model.ConnectionState
import com.hiki.vpn.domain.model.TrafficSnapshot
import kotlinx.coroutines.flow.StateFlow

/**
 * Публичный контракт VPN для слоя UI/Domain.
 *
 * UI не импортирует libbox и не знает о CommandServer/PlatformBridge.
 * Разрешение VpnService.prepare() запрашивается на уровне Activity/экрана
 * (это API Android, а не движок).
 */
interface VpnController {
    val connectionState: StateFlow<ConnectionState>
    val traffic: StateFlow<TrafficSnapshot>
    val baselineIp: StateFlow<String?>
    val tunnelIp: StateFlow<String?>
    val ipCheckDone: StateFlow<Boolean>

    /** Последнее информационное сообщение движка (может быть null). */
    val logMessage: StateFlow<String?>

    /** Запуск HikiVpnService с действием CONNECT (разрешение уже получено). */
    fun connect()

    /** Запуск HikiVpnService с действием DISCONNECT. */
    fun disconnect()

    /** Запросить внешний IP вне VPN (только если VPN не активен). */
    suspend fun refreshBaselineIp()
}

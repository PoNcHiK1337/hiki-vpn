package com.hiki.vpn.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Реальное состояние VPN-движка (не имитация). */
sealed interface VpnState {
    data object Idle : VpnState
    data object Connecting : VpnState
    data class Connected(val since: Long) : VpnState
    data class Error(val message: String) : VpnState
}

/**
 * Глобальное состояние, общее для Activity и VpnService (один процесс).
 */
object EngineStatus {

    private val _state = MutableStateFlow<VpnState>(VpnState.Idle)
    val state: StateFlow<VpnState> = _state.asStateFlow()

    private val _baselineIp = MutableStateFlow<String?>(null)
    val baselineIp: StateFlow<String?> = _baselineIp.asStateFlow()

    private val _tunnelIp = MutableStateFlow<String?>(null)
    val tunnelIp: StateFlow<String?> = _tunnelIp.asStateFlow()

    private val _lastLog = MutableStateFlow<String>("")
    val lastLog: StateFlow<String> = _lastLog.asStateFlow()

    private val _ipCheckDone = MutableStateFlow(false)
    val ipCheckDone: StateFlow<Boolean> = _ipCheckDone.asStateFlow()

    fun setIpCheckDone(done: Boolean) {
        _ipCheckDone.value = done
    }

    fun setState(state: VpnState) {
        _state.value = state
    }

    fun setBaselineIp(ip: String?) {
        _baselineIp.value = ip
    }

    fun setTunnelIp(ip: String?) {
        _tunnelIp.value = ip
    }

    fun log(message: String) {
        _lastLog.value = message
    }
}

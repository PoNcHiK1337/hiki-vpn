package com.hiki.vpn.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hiki.vpn.domain.model.ConnectionState
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.TrafficSnapshot
import com.hiki.vpn.domain.repository.ServerRepository
import com.hiki.vpn.domain.vpn.VpnController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val traffic: TrafficSnapshot = TrafficSnapshot(),
    val activeServer: ServerProfile? = null,
    val baselineIp: String? = null,
    val tunnelIp: String? = null,
    val ipCheckDone: Boolean = false,
    val logMessage: String? = null,
)

class HomeViewModel(
    serverRepository: ServerRepository,
    private val vpnController: VpnController,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        combine(vpnController.connectionState, vpnController.traffic, ::Pair),
        combine(vpnController.baselineIp, vpnController.tunnelIp, vpnController.ipCheckDone, ::Triple),
        serverRepository.observeActiveServer(),
        vpnController.logMessage,
    ) { (connection, traffic), (baseline, tunnel, ipDone), active, log ->
        HomeUiState(
            connectionState = connection,
            traffic = traffic,
            activeServer = active,
            baselineIp = baseline,
            tunnelIp = tunnel,
            ipCheckDone = ipDone,
            logMessage = log,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            vpnController.connectionState.collect { connection ->
                // Обновляем «IP без VPN» при простое (включая возврат после отключения).
                if (connection is ConnectionState.Disconnected) {
                    vpnController.refreshBaselineIp()
                }
            }
        }
    }

    fun connect() = vpnController.connect()

    fun disconnect() = vpnController.disconnect()

    fun refreshBaseline() {
        viewModelScope.launch { vpnController.refreshBaselineIp() }
    }
}

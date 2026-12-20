package com.hiki.vpn.domain.model

/** Реальное состояние VPN-подключения (не имитация). */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val since: Long) : ConnectionState
    data class Failed(val message: String) : ConnectionState

    val isConnected: Boolean get() = this is Connected
    val isBusy: Boolean get() = this is Connecting
}

/**
 * Счётчики трафика текущей сессии sing-box.
 * [available] = false, если движок ещё не прислал статус или статистика недоступна.
 */
data class TrafficSnapshot(
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val downloadSpeedBytesPerSec: Long = 0L,
    val available: Boolean = false,
)

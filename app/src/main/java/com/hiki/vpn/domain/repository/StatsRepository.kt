package com.hiki.vpn.domain.repository

import kotlinx.coroutines.flow.Flow

/** Итоги завершённой VPN-сессии (сохраняются в Room при отключении). */
data class TrafficSession(
    val id: Long = 0L,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val durationMs: Long,
    val recordedAt: Long,
)

interface StatsRepository {
    suspend fun recordSession(uploadBytes: Long, downloadBytes: Long, durationMs: Long)
    fun observeSessions(): Flow<List<TrafficSession>>
    suspend fun sessionCount(): Int
}

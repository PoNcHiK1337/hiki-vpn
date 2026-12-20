package com.hiki.vpn.data.repository

import com.hiki.vpn.data.local.dao.StatsDao
import com.hiki.vpn.data.local.entity.TrafficStatEntity
import com.hiki.vpn.domain.repository.StatsRepository
import com.hiki.vpn.domain.repository.TrafficSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StatsRepositoryImpl(
    private val statsDao: StatsDao,
) : StatsRepository {

    override suspend fun recordSession(uploadBytes: Long, downloadBytes: Long, durationMs: Long) {
        if (uploadBytes <= 0L && downloadBytes <= 0L && durationMs <= 0L) return
        statsDao.insert(
            TrafficStatEntity(
                uploadBytes = uploadBytes.coerceAtLeast(0L),
                downloadBytes = downloadBytes.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                recordedAt = System.currentTimeMillis(),
            ),
        )
    }

    override fun observeSessions(): Flow<List<TrafficSession>> =
        statsDao.observeAll().map { list ->
            list.map {
                TrafficSession(
                    id = it.id,
                    uploadBytes = it.uploadBytes,
                    downloadBytes = it.downloadBytes,
                    durationMs = it.durationMs,
                    recordedAt = it.recordedAt,
                )
            }
        }

    override suspend fun sessionCount(): Int = statsDao.count()
}

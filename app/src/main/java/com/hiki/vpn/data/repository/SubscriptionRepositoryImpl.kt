package com.hiki.vpn.data.repository

import com.hiki.vpn.data.local.dao.ServerDao
import com.hiki.vpn.data.local.dao.SubscriptionDao
import com.hiki.vpn.data.local.entity.SubscriptionEntity
import com.hiki.vpn.domain.model.Subscription
import com.hiki.vpn.domain.repository.SubscriptionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SubscriptionRepositoryImpl(
    private val subscriptionDao: SubscriptionDao,
    private val serverDao: ServerDao,
) : SubscriptionRepository {

    override fun observeSubscriptions(): Flow<List<Subscription>> =
        subscriptionDao.observeAll()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override fun observeServerCount(subscriptionId: Long): Flow<Int> =
        serverDao.observeCountBySubscription(subscriptionId)

    override suspend fun add(name: String, url: String): Long {
        val normalizedUrl = url.trim()
        require(
            normalizedUrl.startsWith("http://", ignoreCase = true) ||
                normalizedUrl.startsWith("https://", ignoreCase = true),
        ) { "Ссылка на подписку должна начинаться с http:// или https://" }
        require(normalizedUrl.length <= 2048) { "Ссылка на подписку слишком длинная" }

        val normalizedName = name.trim().ifBlank {
            normalizedUrl.substringAfter("://").substringBefore('/').ifBlank { "Подписка" }
        }
        return subscriptionDao.insert(
            SubscriptionEntity(
                name = normalizedName,
                url = normalizedUrl,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun delete(id: Long) {
        withContext(Dispatchers.IO) {
            serverDao.detachSubscription(id)
            subscriptionDao.delete(id)
        }
    }

    override suspend fun markUpdated(id: Long, error: String?) {
        val existing = subscriptionDao.getById(id) ?: return
        subscriptionDao.update(
            existing.copy(
                lastUpdatedAt = if (error == null) System.currentTimeMillis() else existing.lastUpdatedAt,
                lastError = error,
            ),
        )
    }

    private fun SubscriptionEntity.toDomain(): Subscription = Subscription(
        id = id,
        name = name,
        url = url,
        lastUpdatedAt = lastUpdatedAt,
        lastError = lastError,
        createdAt = createdAt,
    )
}

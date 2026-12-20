package com.hiki.vpn.domain.repository

import com.hiki.vpn.domain.model.Subscription
import kotlinx.coroutines.flow.Flow

interface SubscriptionRepository {
    fun observeSubscriptions(): Flow<List<Subscription>>

    /** Количество серверов, импортированных из данной подписки (0 в фазе 1). */
    fun observeServerCount(subscriptionId: Long): Flow<Int>

    suspend fun add(name: String, url: String): Long
    suspend fun delete(id: Long)

    /** Зафиксировать результат обновления подписки (время и/или ошибку). */
    suspend fun markUpdated(id: Long, error: String?)
}

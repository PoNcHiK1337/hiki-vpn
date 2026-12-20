package com.hiki.vpn.domain.model

/** Группа серверов (используется для фильтрации и организации списка). */
data class ServerGroup(
    val id: Long = 0L,
    val name: String,
    val createdAt: Long = 0L,
)

/** Подписка на список серверов. */
data class Subscription(
    val id: Long = 0L,
    val name: String,
    val url: String,
    val lastUpdatedAt: Long? = null,
    val lastError: String? = null,
    val createdAt: Long = 0L,
)

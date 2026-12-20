package com.hiki.vpn.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Сервер в базе Room. Чувствительные поля (configEncrypted, rawLinkEncrypted)
 * хранятся только в зашифрованном виде (AES-GCM, ключ в Android Keystore).
 */
@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val configEncrypted: String,
    val groupId: Long? = null,
    val subscriptionId: Long? = null,
    val favorite: Boolean = false,
    val rawLinkEncrypted: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "server_groups")
data class ServerGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val url: String,
    val lastUpdatedAt: Long? = null,
    val lastError: String? = null,
    val createdAt: Long,
)

@Entity(tableName = "traffic_stats")
data class TrafficStatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val durationMs: Long,
    val recordedAt: Long,
)

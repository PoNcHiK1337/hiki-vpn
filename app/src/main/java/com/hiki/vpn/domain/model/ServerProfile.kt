package com.hiki.vpn.domain.model

/** Сервер (профиль подключения) — основная сущность домена. */
data class ServerProfile(
    val id: Long = 0L,
    val name: String,
    val protocol: VpnProtocol,
    val host: String,
    val port: Int,
    val config: ProtocolConfig,
    val groupId: Long? = null,
    val subscriptionId: Long? = null,
    val favorite: Boolean = false,
    val rawLink: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val endpoint: String
        get() = if (host.contains(':')) "[$host]:$port" else "$host:$port"

    val displayName: String
        get() = name.ifBlank { endpoint }
}

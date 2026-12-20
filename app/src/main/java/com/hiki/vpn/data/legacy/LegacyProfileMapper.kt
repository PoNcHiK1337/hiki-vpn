package com.hiki.vpn.data.legacy

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.domain.model.VpnProtocol

/**
 * Чистое преобразование устаревшего профиля этапа 0 в доменный [ServerProfile].
 * Вынесено отдельно от Android-зависимого [LegacyProfileMigrator], чтобы
 * покрывать совместимость формата JVM-тестами.
 */
object LegacyProfileMapper {

    fun toServerProfile(legacy: TestProfile): ServerProfile? {
        if (!legacy.isFilled) return null
        val transportName = legacy.transport?.trim()?.lowercase()
        val transport = when (transportName) {
            "ws", "websocket" -> Transport.WS
            "grpc" -> Transport.GRPC
            else -> Transport.TCP
        }
        return ServerProfile(
            name = legacy.name.trim().ifBlank { "Импортированный сервер" },
            protocol = VpnProtocol.VLESS,
            host = legacy.server.trim(),
            port = legacy.serverPort,
            config = ProtocolConfig.Vless(
                uuid = legacy.uuid.trim(),
                flow = legacy.flow?.trim()?.ifBlank { null }?.takeIf { transport == Transport.TCP },
                tls = legacy.tlsEnabled,
                sni = legacy.sni?.trim()?.ifBlank { null },
                fingerprint = legacy.fingerprint?.trim()?.ifBlank { null },
                allowInsecure = legacy.allowInsecure,
                transport = transport,
                wsPath = legacy.wsPath?.trim()?.ifBlank { null }?.takeIf { transport == Transport.WS },
                wsHost = legacy.wsHost?.trim()?.ifBlank { null }?.takeIf { transport == Transport.WS },
                grpcServiceName = legacy.grpcServiceName?.trim()?.ifBlank { null }?.takeIf { transport == Transport.GRPC },
            ),
        )
    }
}

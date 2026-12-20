package com.hiki.vpn.domain.model

/**
 * Протокол-специфичные параметры сервера.
 *
 * Модели заведены для всех форматов этапа 1. Фактически разбирается и
 * передаётся в sing-box на этапе 1 только VLESS; остальные типы сохраняются
 * в хранилище, но движок вернёт честную ошибку «протокол пока не поддерживается».
 */
sealed interface ProtocolConfig {

    data class Vless(
        val uuid: String,
        val flow: String? = null,
        val tls: Boolean = true,
        val sni: String? = null,
        val fingerprint: String? = "chrome",
        val allowInsecure: Boolean = false,
        val transport: Transport = Transport.TCP,
        val wsPath: String? = null,
        val wsHost: String? = null,
        val grpcServiceName: String? = null,
        val realityPublicKey: String? = null,
        val realityShortId: String? = null,
    ) : ProtocolConfig

    data class Vmess(
        val uuid: String,
        val alterId: Int = 0,
        val security: String = "auto",
        val tls: Boolean = false,
        val sni: String? = null,
        val allowInsecure: Boolean = false,
        val transport: Transport = Transport.TCP,
        val wsPath: String? = null,
        val wsHost: String? = null,
        val grpcServiceName: String? = null,
    ) : ProtocolConfig

    data class Trojan(
        val password: String,
        val tls: Boolean = true,
        val sni: String? = null,
        val fingerprint: String? = "chrome",
        val allowInsecure: Boolean = false,
        val transport: Transport = Transport.TCP,
        val wsPath: String? = null,
        val wsHost: String? = null,
        val grpcServiceName: String? = null,
    ) : ProtocolConfig

    data class Shadowsocks(
        val method: String,
        val password: String,
        val plugin: String? = null,
        val pluginOptions: String? = null,
    ) : ProtocolConfig

    data class Hysteria2(
        val password: String,
        val sni: String? = null,
        val allowInsecure: Boolean = false,
        val obfs: String? = null,
        val obfsPassword: String? = null,
        val upMbps: Int? = null,
        val downMbps: Int? = null,
    ) : ProtocolConfig

    data class Tuic(
        val uuid: String,
        val password: String,
        val sni: String? = null,
        val allowInsecure: Boolean = false,
        val congestionControl: String? = null,
    ) : ProtocolConfig

    data class Socks(
        val username: String? = null,
        val password: String? = null,
        val version: String = "5",
    ) : ProtocolConfig

    data class Http(
        val username: String? = null,
        val password: String? = null,
        val tls: Boolean = false,
    ) : ProtocolConfig

    /** Неизвестные/будущие параметры или повреждённые данные. */
    data class Raw(
        val format: String = "raw",
        val paramsJson: String = "{}",
    ) : ProtocolConfig
}

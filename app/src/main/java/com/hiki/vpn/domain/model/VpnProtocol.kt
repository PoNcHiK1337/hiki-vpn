package com.hiki.vpn.domain.model

/**
 * Поддерживаемые (или запланированные) протоколы HIKI VPN.
 *
 * [supportedByEngine] отражает фактическую возможность собрать outbound
 * в [com.hiki.vpn.config.EngineConfig] на текущем этапе.
 */
enum class VpnProtocol(
    val displayName: String,
    val schemes: List<String>,
    val supportedByEngine: Boolean,
) {
    VLESS("VLESS", listOf("vless"), true),
    VMESS("VMess", listOf("vmess"), false),
    TROJAN("Trojan", listOf("trojan"), false),
    SHADOWSOCKS("Shadowsocks", listOf("ss"), false),
    HYSTERIA2("Hysteria2", listOf("hysteria2", "hy2"), false),
    TUIC("TUIC", listOf("tuic"), false),
    SOCKS("SOCKS", listOf("socks", "socks5"), false),
    HTTP("HTTP", listOf("http", "https"), false);

    fun supportsScheme(scheme: String): Boolean = scheme.equals(scheme, true) && schemes.any { it == scheme.lowercase() }

    companion object {
        fun fromScheme(scheme: String): VpnProtocol? {
            val normalized = scheme.lowercase()
            return entries.firstOrNull { normalized in it.schemes }
        }

        fun fromStorageName(name: String): VpnProtocol? = entries.firstOrNull { it.name == name }
    }
}

enum class Transport {
    TCP,
    WS,
    GRPC,
}

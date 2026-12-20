package com.hiki.vpn.config

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Transport
import org.json.JSONArray
import org.json.JSONObject

/**
 * Генератор конфигурации sing-box v1.14.x из доменной модели сервера.
 *
 * Схема: tun (hijack DNS) + dns + route + proxy outbound + direct.
 * На этапе 1 реально поддерживается VLESS (tcp/ws/grpc, TLS/Reality, flow).
 * Для остальных протоколов выбрасывается понятная ошибка — без имитации.
 */
object EngineConfig {

    private const val TUN_IPV4 = "172.19.0.1/30"
    private const val TUN_IPV6 = "fdfe:dcba:9876::1/126"
    private const val TUN_DNS_V4 = "172.19.0.2"
    private const val TUN_DNS_V6 = "fdfe:dcba:9876::2"

    fun build(profile: ServerProfile): String {
        require(profile.host.isNotBlank()) { "Не указан адрес сервера" }
        require(profile.port in 1..65535) { "Некорректный порт сервера: ${profile.port}" }

        val outbound = when (val config = profile.config) {
            is ProtocolConfig.Vless -> buildVless(profile, config)
            is ProtocolConfig.Raw -> throw IllegalStateException(
                "Не удалось прочитать параметры профиля (повреждены данные доступа). " +
                    "Удалите сервер и добавьте его заново.",
            )
            else -> throw UnsupportedOperationException(
                "Протокол ${profile.protocol.displayName} пока не поддерживается движком HIKI VPN " +
                    "(на этапе 1 поддерживается VLESS).",
            )
        }

        val root = JSONObject()
        root.put(
            "log",
            JSONObject()
                .put("level", "info")
                .put("timestamp", true),
        )
        root.put("dns", buildDns())
        root.put("inbounds", JSONArray().put(buildTun()))
        root.put("outbounds", JSONArray().put(outbound).put(direct()))
        root.put("route", buildRoute())
        return root.toString(2)
    }

    private fun buildVless(profile: ServerProfile, config: ProtocolConfig.Vless): JSONObject {
        require(config.uuid.isNotBlank()) { "В профиле VLESS не указан UUID" }

        val outbound = JSONObject()
            .put("type", "vless")
            .put("tag", "proxy")
            .put("server", profile.host)
            .put("server_port", profile.port)
            .put("uuid", config.uuid)

        config.flow?.takeIf { it.isNotBlank() }?.let { outbound.put("flow", it) }

        if (config.tls) {
            val tls = JSONObject().put("enabled", true)
            config.sni?.takeIf { it.isNotBlank() }?.let { tls.put("server_name", it) }
            if (config.allowInsecure) tls.put("insecure", true)
            config.fingerprint?.takeIf { it.isNotBlank() }?.let { fp ->
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
            }
            val realityKey = config.realityPublicKey
            if (!realityKey.isNullOrBlank()) {
                val reality = JSONObject()
                    .put("enabled", true)
                    .put("public_key", realityKey)
                config.realityShortId?.takeIf { it.isNotBlank() }?.let { reality.put("short_id", it) }
                tls.put("reality", reality)
            }
            outbound.put("tls", tls)
        }

        when (config.transport) {
            Transport.WS -> {
                val ws = JSONObject()
                    .put("type", "ws")
                    .put("path", config.wsPath?.takeIf { it.isNotBlank() } ?: "/")
                config.wsHost?.takeIf { it.isNotBlank() }?.let {
                    ws.put("headers", JSONObject().put("Host", it))
                }
                outbound.put("transport", ws)
            }

            Transport.GRPC -> outbound.put(
                "transport",
                JSONObject()
                    .put("type", "grpc")
                    .put("service_name", config.grpcServiceName ?: ""),
            )

            Transport.TCP -> Unit
        }

        return outbound
    }

    private fun buildDns(): JSONObject {
        val servers = JSONArray()
            .put(
                JSONObject()
                    .put("type", "udp")
                    .put("tag", "dns-direct")
                    .put("server", "1.1.1.1"),
            )
            .put(
                JSONObject()
                    .put("type", "https")
                    .put("tag", "dns-proxy")
                    .put("server", "1.1.1.1")
                    .put("detour", "proxy"),
            )
        return JSONObject()
            .put("servers", servers)
            .put("final", "dns-proxy")
            .put("strategy", "prefer_ipv4")
    }

    private fun buildTun(): JSONObject = JSONObject()
        .put("type", "tun")
        .put("tag", "tun-in")
        .put("address", JSONArray().put(TUN_IPV4).put(TUN_IPV6))
        .put("mtu", 9000)
        .put("dns_mode", "hijack")
        .put("dns_address", JSONArray().put(TUN_DNS_V4).put(TUN_DNS_V6))
        .put("auto_route", true)
        .put("stack", "mixed")

    private fun direct(): JSONObject = JSONObject()
        .put("type", "direct")
        .put("tag", "direct")

    private fun buildRoute(): JSONObject {
        val rules = JSONArray()
            .put(JSONObject().put("action", "sniff"))
            .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
            .put(JSONObject().put("ip_is_private", true).put("outbound", "direct"))

        return JSONObject()
            .put("rules", rules)
            .put("final", "proxy")
            .put("default_domain_resolver", "dns-direct")
    }
}

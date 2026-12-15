package com.hiki.vpn.engine

import com.hiki.vpn.data.TestProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Генератор конфигурации sing-box v1.14.x для этапа 0.
 * Схема: tun (hijack DNS) + dns + route + VLESS outbound.
 */
object EngineConfig {

    private const val TUN_IPV4 = "172.19.0.1/30"
    private const val TUN_IPV6 = "fdfe:dcba:9876::1/126"
    private const val TUN_DNS_V4 = "172.19.0.2"
    private const val TUN_DNS_V6 = "fdfe:dcba:9876::2"

    fun build(profile: TestProfile): String {
        require(profile.isFilled) { "Профиль не заполнен: нужны server и uuid" }

        val root = JSONObject()

        root.put(
            "log",
            JSONObject()
                .put("level", "info")
                .put("timestamp", true),
        )

        root.put("dns", buildDns())

        root.put("inbounds", JSONArray().put(buildTun()))
        root.put("outbounds", JSONArray().put(buildOutbound(profile)).put(direct()))
        root.put("route", buildRoute())

        return root.toString(2)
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

    private fun buildOutbound(profile: TestProfile): JSONObject {
        val outbound = JSONObject()
            .put("type", "vless")
            .put("tag", "proxy")
            .put("server", profile.server)
            .put("server_port", profile.serverPort)
            .put("uuid", profile.uuid)

        profile.flow?.takeIf { it.isNotBlank() }?.let { outbound.put("flow", it) }

        if (profile.tlsEnabled) {
            val tls = JSONObject().put("enabled", true)
            profile.sni?.takeIf { it.isNotBlank() }?.let { tls.put("server_name", it) }
            if (profile.allowInsecure) tls.put("insecure", true)
            profile.fingerprint?.takeIf { it.isNotBlank() }?.let { fp ->
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", fp))
            }
            outbound.put("tls", tls)
        }

        when (profile.transport?.lowercase()) {
            "ws" -> {
                val ws = JSONObject()
                    .put("type", "ws")
                    .put("path", profile.wsPath?.takeIf { it.isNotBlank() } ?: "/")
                profile.wsHost?.takeIf { it.isNotBlank() }?.let {
                    ws.put("headers", JSONObject().put("Host", it))
                }
                outbound.put("transport", ws)
            }

            "grpc" -> outbound.put(
                "transport",
                JSONObject()
                    .put("type", "grpc")
                    .put("service_name", profile.grpcServiceName ?: ""),
            )
        }

        return outbound
    }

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

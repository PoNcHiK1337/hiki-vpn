package com.hiki.vpn.data.security

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.Transport
import org.json.JSONObject

/**
 * Сериализация [ProtocolConfig] в JSON для шифрованного хранения в Room.
 * Неподдерживаемый/повреждённый JSON превращается в [ProtocolConfig.Raw],
 * что приводит к честной ошибке при попытке подключения.
 */
class ProtocolConfigCodec {

    fun encode(config: ProtocolConfig): String = when (config) {
        is ProtocolConfig.Vless -> JSONObject()
            .put("type", "vless")
            .put("uuid", config.uuid)
            .putNullable("flow", config.flow)
            .put("tls", config.tls)
            .putNullable("sni", config.sni)
            .putNullable("fingerprint", config.fingerprint)
            .put("allowInsecure", config.allowInsecure)
            .put("transport", config.transport.name)
            .putNullable("wsPath", config.wsPath)
            .putNullable("wsHost", config.wsHost)
            .putNullable("grpcServiceName", config.grpcServiceName)
            .putNullable("realityPublicKey", config.realityPublicKey)
            .putNullable("realityShortId", config.realityShortId)

        is ProtocolConfig.Vmess -> JSONObject()
            .put("type", "vmess")
            .put("uuid", config.uuid)
            .put("alterId", config.alterId)
            .put("security", config.security)
            .put("tls", config.tls)
            .putNullable("sni", config.sni)
            .put("allowInsecure", config.allowInsecure)
            .put("transport", config.transport.name)
            .putNullable("wsPath", config.wsPath)
            .putNullable("wsHost", config.wsHost)
            .putNullable("grpcServiceName", config.grpcServiceName)

        is ProtocolConfig.Trojan -> JSONObject()
            .put("type", "trojan")
            .put("password", config.password)
            .put("tls", config.tls)
            .putNullable("sni", config.sni)
            .putNullable("fingerprint", config.fingerprint)
            .put("allowInsecure", config.allowInsecure)
            .put("transport", config.transport.name)
            .putNullable("wsPath", config.wsPath)
            .putNullable("wsHost", config.wsHost)
            .putNullable("grpcServiceName", config.grpcServiceName)

        is ProtocolConfig.Shadowsocks -> JSONObject()
            .put("type", "shadowsocks")
            .put("method", config.method)
            .put("password", config.password)
            .putNullable("plugin", config.plugin)
            .putNullable("pluginOptions", config.pluginOptions)

        is ProtocolConfig.Hysteria2 -> JSONObject()
            .put("type", "hysteria2")
            .put("password", config.password)
            .putNullable("sni", config.sni)
            .put("allowInsecure", config.allowInsecure)
            .putNullable("obfs", config.obfs)
            .putNullable("obfsPassword", config.obfsPassword)
            .putNullable("upMbps", config.upMbps)
            .putNullable("downMbps", config.downMbps)

        is ProtocolConfig.Tuic -> JSONObject()
            .put("type", "tuic")
            .put("uuid", config.uuid)
            .put("password", config.password)
            .putNullable("sni", config.sni)
            .put("allowInsecure", config.allowInsecure)
            .putNullable("congestionControl", config.congestionControl)

        is ProtocolConfig.Socks -> JSONObject()
            .put("type", "socks")
            .putNullable("username", config.username)
            .putNullable("password", config.password)
            .put("version", config.version)

        is ProtocolConfig.Http -> JSONObject()
            .put("type", "http")
            .putNullable("username", config.username)
            .putNullable("password", config.password)
            .put("tls", config.tls)

        is ProtocolConfig.Raw -> JSONObject()
            .put("type", "raw")
            .put("format", config.format)
            .put("paramsJson", config.paramsJson)
    }.toString()

    fun decode(json: String): ProtocolConfig = runCatching { decodeInternal(json) }.getOrElse {
        ProtocolConfig.Raw(format = "unreadable")
    }

    private fun decodeInternal(json: String): ProtocolConfig {
        val o = JSONObject(json)
        return when (o.optString("type")) {
            "vless" -> ProtocolConfig.Vless(
                uuid = o.optString("uuid"),
                flow = o.optNullableString("flow"),
                tls = o.optBoolean("tls", true),
                sni = o.optNullableString("sni"),
                fingerprint = o.optNullableString("fingerprint"),
                allowInsecure = o.optBoolean("allowInsecure", false),
                transport = decodeTransport(o.optString("transport")),
                wsPath = o.optNullableString("wsPath"),
                wsHost = o.optNullableString("wsHost"),
                grpcServiceName = o.optNullableString("grpcServiceName"),
                realityPublicKey = o.optNullableString("realityPublicKey"),
                realityShortId = o.optNullableString("realityShortId"),
            )

            "vmess" -> ProtocolConfig.Vmess(
                uuid = o.optString("uuid"),
                alterId = o.optInt("alterId", 0),
                security = o.optString("security", "auto"),
                tls = o.optBoolean("tls", false),
                sni = o.optNullableString("sni"),
                allowInsecure = o.optBoolean("allowInsecure", false),
                transport = decodeTransport(o.optString("transport")),
                wsPath = o.optNullableString("wsPath"),
                wsHost = o.optNullableString("wsHost"),
                grpcServiceName = o.optNullableString("grpcServiceName"),
            )

            "trojan" -> ProtocolConfig.Trojan(
                password = o.optString("password"),
                tls = o.optBoolean("tls", true),
                sni = o.optNullableString("sni"),
                fingerprint = o.optNullableString("fingerprint"),
                allowInsecure = o.optBoolean("allowInsecure", false),
                transport = decodeTransport(o.optString("transport")),
                wsPath = o.optNullableString("wsPath"),
                wsHost = o.optNullableString("wsHost"),
                grpcServiceName = o.optNullableString("grpcServiceName"),
            )

            "shadowsocks" -> ProtocolConfig.Shadowsocks(
                method = o.optString("method"),
                password = o.optString("password"),
                plugin = o.optNullableString("plugin"),
                pluginOptions = o.optNullableString("pluginOptions"),
            )

            "hysteria2" -> ProtocolConfig.Hysteria2(
                password = o.optString("password"),
                sni = o.optNullableString("sni"),
                allowInsecure = o.optBoolean("allowInsecure", false),
                obfs = o.optNullableString("obfs"),
                obfsPassword = o.optNullableString("obfsPassword"),
                upMbps = o.optNullableInt("upMbps"),
                downMbps = o.optNullableInt("downMbps"),
            )

            "tuic" -> ProtocolConfig.Tuic(
                uuid = o.optString("uuid"),
                password = o.optString("password"),
                sni = o.optNullableString("sni"),
                allowInsecure = o.optBoolean("allowInsecure", false),
                congestionControl = o.optNullableString("congestionControl"),
            )

            "socks" -> ProtocolConfig.Socks(
                username = o.optNullableString("username"),
                password = o.optNullableString("password"),
                version = o.optString("version", "5"),
            )

            "http" -> ProtocolConfig.Http(
                username = o.optNullableString("username"),
                password = o.optNullableString("password"),
                tls = o.optBoolean("tls", false),
            )

            "raw" -> ProtocolConfig.Raw(
                format = o.optString("format", "raw"),
                paramsJson = o.optString("paramsJson", "{}"),
            )

            else -> ProtocolConfig.Raw(format = "unknown")
        }
    }

    private fun decodeTransport(name: String): Transport =
        Transport.entries.firstOrNull { it.name == name } ?: Transport.TCP

    private fun JSONObject.putNullable(key: String, value: Any?): JSONObject {
        if (value != null) put(key, value)
        return this
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null
}

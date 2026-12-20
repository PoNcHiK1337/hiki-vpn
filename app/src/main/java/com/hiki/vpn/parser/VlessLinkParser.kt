package com.hiki.vpn.parser

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.domain.model.VpnProtocol
import java.net.URLDecoder
import java.util.UUID

/**
 * Реальный парсер ссылок формата vless://uuid@host:port?params#name.
 *
 * Поддерживаются транспорты tcp/raw, ws и grpc, TLS/Reality, flow.
 * Неподдерживаемые параметры (например, vless encryption) не игнорируются молча,
 * а приводят к понятной ошибке разбора.
 */
class VlessLinkParser : LinkParser {

    override val schemes: Set<String> = setOf("vless")

    override fun parse(link: String): LinkParseResult {
        return runCatching { parseInternal(link.trim()) }.fold(
            onSuccess = { LinkParseResult.Success(it) },
            onFailure = { LinkParseResult.Failure(it.message ?: "Не удалось разобрать VLESS-ссылку") },
        )
    }

    private fun parseInternal(input: String): ServerProfile {
        require(input.isNotBlank()) { "Пустая ссылка — вставьте ссылку вида vless://UUID@host:port" }
        val schemeIdx = input.indexOf("://")
        require(schemeIdx > 0) { "Ожидается ссылка вида vless://UUID@host:port" }
        val scheme = input.substring(0, schemeIdx).lowercase()
        require(scheme == "vless") { "Парсер VLESS не разбирает схему $scheme://" }

        var rest = input.substring(schemeIdx + 3)

        var fragment: String? = null
        val hashIdx = rest.indexOf('#')
        if (hashIdx >= 0) {
            fragment = rest.substring(hashIdx + 1)
            rest = rest.substring(0, hashIdx)
        }

        var query: String? = null
        val queryIdx = rest.indexOf('?')
        if (queryIdx >= 0) {
            query = rest.substring(queryIdx + 1)
            rest = rest.substring(0, queryIdx)
        }

        rest = rest.trim().removeSuffix("/")
        require(rest.isNotBlank()) { "В ссылке отсутствует UUID@host:port" }

        val atIdx = rest.lastIndexOf('@')
        require(atIdx > 0 && atIdx < rest.length - 1) {
            "В ссылке не найден UUID или адрес сервера (ожидается vless://UUID@host:port)"
        }

        val rawUuid = decode(rest.substring(0, atIdx), plusAsSpace = false).trim()
        require(rawUuid.isNotEmpty()) { "В ссылке пустой UUID" }
        val uuid = runCatching { UUID.fromString(rawUuid).toString() }.getOrElse {
            throw IllegalArgumentException("Некорректный UUID в VLESS-ссылке")
        }

        val (host, port) = parseHostPort(rest.substring(atIdx + 1))
        val params = parseQuery(query)

        val encryption = params["encryption"]?.trim()
        require(encryption.isNullOrEmpty() || encryption.equals("none", true)) {
            "Параметр encryption=$encryption в VLESS пока не поддерживается"
        }

        val security = params["security"]?.trim()?.lowercase()
        val sni = params["sni"]?.ifBlank { null } ?: params["peer"]?.ifBlank { null }
        val fingerprint = params["fp"]?.ifBlank { null }
        val publicKey = params["pbk"]?.ifBlank { null }
        val shortId = params["sid"]?.ifBlank { null }
        val rawFlow = params["flow"]?.ifBlank { null }

        val tls = when (security) {
            "tls", "reality", "xtls" -> true
            "none", "" -> false
            null -> !sni.isNullOrBlank() || !fingerprint.isNullOrBlank() || !publicKey.isNullOrBlank()
            else -> throw IllegalArgumentException("Неизвестный параметр security=$security")
        }
        require(security != "reality" || !publicKey.isNullOrBlank()) {
            "Для security=reality требуется параметр pbk (public key)"
        }

        val transport = when (params["type"]?.trim()?.lowercase() ?: "tcp") {
            "tcp", "raw", "" -> Transport.TCP
            "ws", "websocket" -> Transport.WS
            "grpc" -> Transport.GRPC
            else -> throw IllegalArgumentException(
                "Транспорт ${params["type"]} пока не поддерживается (доступны tcp, ws, grpc)",
            )
        }

        val allowInsecure = when (params["allowinsecure"] ?: params["insecure"] ?: params["allow_insecure"]) {
            "1", "true", "yes" -> true
            else -> false
        }

        val path = params["path"]?.ifBlank { null }
        val wsHost = params["host"]?.ifBlank { null }
        val grpcService = params["servicename"]?.ifBlank { null }

        val name = fragment?.let { decode(it, plusAsSpace = false).trim() }?.ifBlank { null }
            ?: "$host:$port"

        val config = ProtocolConfig.Vless(
            uuid = uuid,
            // flow (xtls-rprx-vision) допустим только для TCP-транспорта.
            flow = rawFlow.takeIf { transport == Transport.TCP },
            tls = tls,
            sni = sni,
            fingerprint = fingerprint ?: if (tls) "chrome" else null,
            allowInsecure = allowInsecure,
            transport = transport,
            wsPath = if (transport == Transport.WS) (path ?: "/") else null,
            wsHost = if (transport == Transport.WS) wsHost else null,
            grpcServiceName = if (transport == Transport.GRPC) (grpcService ?: "") else null,
            realityPublicKey = publicKey.takeIf { security == "reality" },
            realityShortId = shortId.takeIf { security == "reality" },
        )

        return ServerProfile(
            name = name,
            protocol = VpnProtocol.VLESS,
            host = host,
            port = port,
            config = config,
            rawLink = input,
        )
    }

    private fun parseHostPort(value: String): Pair<String, Int> {
        val raw = value.trim()
        require(raw.isNotEmpty()) { "Не указан адрес сервера" }
        require(!raw.startsWith(":")) { "Не указан адрес сервера (ожидается host:port)" }
        val host: String
        val portPart: String
        if (raw.startsWith("[")) {
            val close = raw.indexOf(']')
            require(close > 1 && close + 2 <= raw.length && raw[close + 1] == ':') {
                "Некорректный IPv6-адрес сервера: ожидается [адрес]:порт"
            }
            host = raw.substring(1, close)
            portPart = raw.substring(close + 2)
        } else {
            val colon = raw.lastIndexOf(':')
            require(colon > 0 && colon < raw.length - 1) {
                "Не указан порт сервера (ожидается host:port)"
            }
            host = raw.substring(0, colon)
            portPart = raw.substring(colon + 1)
        }
        val port = portPart.toIntOrNull() ?: throw IllegalArgumentException("Некорректный порт: $portPart")
        require(port in 1..65535) { "Порт должен быть в диапазоне 1..65535" }
        require(host.isNotBlank() && host.none { it.isWhitespace() || it == '/' }) {
            "Некорректный адрес сервера"
        }
        return host to port
    }

    private fun parseQuery(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (part in query.split('&')) {
            if (part.isBlank()) continue
            val eq = part.indexOf('=')
            val rawKey = if (eq >= 0) part.substring(0, eq) else part
            val rawValue = if (eq >= 0) part.substring(eq + 1) else ""
            val key = decode(rawKey, plusAsSpace = true).lowercase()
            if (key.isNotEmpty()) result[key] = decode(rawValue, plusAsSpace = true)
        }
        return result
    }

    private fun decode(value: String, plusAsSpace: Boolean): String {
        val source = if (plusAsSpace) value else value.replace("+", "%2B")
        return runCatching { URLDecoder.decode(source, "UTF-8") }.getOrDefault(value)
    }
}

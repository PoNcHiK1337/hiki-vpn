package com.hiki.vpn.parser

import com.hiki.vpn.domain.model.VpnProtocol

/**
 * Реестр парсеров ссылок. Форматы vmess/trojan/ss/hysteria2/tuic/socks/http
 * распознаются по схеме, но их парсеры появятся на этапе 2 — реестр честно
 * возвращает [LinkParseResult.Unsupported].
 */
class LinkParserRegistry(
    private val parsers: List<LinkParser> = defaultParsers(),
) {
    /** Схемы, для которых уже есть рабочий парсер. */
    fun supportedSchemes(): Set<String> = parsers.flatMap { it.schemes }.toSet()

    /** Все схемы, зарезервированные под форматы импорта. */
    fun recognizedSchemes(): List<String> = VpnProtocol.entries.flatMap { it.schemes }

    fun parse(input: String): LinkParseResult {
        val link = input.trim()
        if (link.isEmpty()) return LinkParseResult.Failure("Вставьте ссылку на сервер")

        val schemeIdx = link.indexOf("://")
        if (schemeIdx <= 0) {
            return LinkParseResult.Failure("Ссылка должна начинаться со схемы, например vless://")
        }
        val scheme = link.substring(0, schemeIdx).lowercase()

        val parser = parsers.firstOrNull { scheme in it.schemes }
        if (parser != null) return parser.parse(link)

        val protocol = VpnProtocol.fromScheme(scheme)
        return if (protocol != null) {
            LinkParseResult.Unsupported(
                protocol,
                "Схема $scheme:// распознана, но парсер ${protocol.displayName} появится на этапе 2. " +
                    "Сейчас поддерживается импорт VLESS-ссылок.",
            )
        } else {
            LinkParseResult.Failure(
                "Неизвестная схема «$scheme://». Поддерживаются: " +
                    recognizedSchemes().joinToString(", ") { "$it://" },
            )
        }
    }

    companion object {
        fun defaultParsers(): List<LinkParser> = listOf(VlessLinkParser())
    }
}

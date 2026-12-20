package com.hiki.vpn.parser

import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.VpnProtocol

/** Результат разбора VPN-ссылки. */
sealed interface LinkParseResult {
    data class Success(val profile: ServerProfile) : LinkParseResult
    data class Unsupported(val protocol: VpnProtocol?, val message: String) : LinkParseResult
    data class Failure(val message: String) : LinkParseResult
}

/**
 * Контракт парсера одного или нескольких форматов ссылок.
 * Реализации не должны имитировать разбор: если формат не поддерживается,
 * они возвращают [LinkParseResult.Unsupported] с понятным сообщением.
 */
interface LinkParser {
    val schemes: Set<String>
    fun parse(link: String): LinkParseResult
}

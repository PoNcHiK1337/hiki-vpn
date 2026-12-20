package com.hiki.vpn.diagnostics

/**
 * Удаляет из диагностических строк секреты: VLESS-ссылки, UUID, ключи Reality,
 * пароли и приватные ключи. Нужен, чтобы локальный журнал можно было безопасно
 * прикладывать к отчёту об ошибке.
 */
internal object DiagnosticsRedactor {

    private val vlessLink = Regex("(?i)vless://[^\\s\"'<>]+")
    private val jsonSecretField = Regex(
        "(?i)\"(uuid|password|passwd|secret|token|public_key|short_id|pbk|sid)\"\\s*:\\s*\"[^\"]*\"",
    )
    private val querySecret = Regex(
        "(?i)\\b(pbk|sid|uuid|password|passwd|secret|token|public_key|short_id)\\s*=\\s*([^&\\s\"',}]+)",
    )
    private val uuid = Regex(
        "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b",
    )
    private val privateKey = Regex(
        "(?s)-----BEGIN [A-Z ]*PRIVATE KEY-----.*?-----END [A-Z ]*PRIVATE KEY-----",
    )

    fun sanitize(text: String): String {
        var result = privateKey.replace(text, "<REDACTED_PRIVATE_KEY>")
        result = vlessLink.replace(result, "<REDACTED_VLESS_LINK>")
        result = jsonSecretField.replace(result) { match ->
            "\"${match.groupValues[1]}\": \"<REDACTED>\""
        }
        result = querySecret.replace(result) { match ->
            "${match.groupValues[1]}=<REDACTED>"
        }
        result = uuid.replace(result, "<REDACTED_UUID>")
        return result
    }
}

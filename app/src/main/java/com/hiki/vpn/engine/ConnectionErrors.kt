package com.hiki.vpn.engine

import java.util.Locale

/**
 * Преобразует техническую ошибку запуска VPN в понятное пользователю сообщение.
 * Полные технические детали остаются только в локальном диагностическом журнале.
 */
object ConnectionErrors {

    fun toUserMessage(error: Throwable): String {
        val raw = error.message?.trim().orEmpty()
        val lower = raw.lowercase(Locale.US)
        val typeName = error.javaClass.simpleName.lowercase(Locale.US)

        return when {
            raw.startsWith("Сервер не выбран") -> raw

            error is SecurityException ||
                typeName.contains("security") ||
                lower.contains("establish()") ||
                lower.contains("vpnservice") ||
                lower.contains("vpn не разреш") ||
                lower.contains("permission") ->
                "Не удалось создать VPN-интерфейс. Проверьте разрешение VPN и убедитесь, что другое VPN-приложение не блокирует подключение."

            lower.contains("checkconfig") ||
                lower.contains("invalid config") ||
                lower.contains("decode config") ||
                lower.contains("конфигурац") ->
                "Конфигурация сервера не прошла проверку. Проверьте параметры VLESS-ссылки."

            lower.contains("timeout") ||
                lower.contains("timed out") ||
                lower.contains("deadline") ->
                "Превышено время ожидания подключения. Проверьте интернет и доступность сервера."

            lower.contains("refused") ||
                lower.contains("unreachable") ||
                lower.contains("no route") ||
                lower.contains("network is") ||
                lower.contains("dial") ->
                "Не удалось подключиться к серверу. Проверьте адрес, порт и интернет-соединение."

            raw.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' } && raw.length <= 240 -> raw

            else -> "Не удалось подключиться к VPN. Технические подробности сохранены в локальном диагностическом журнале."
        }
    }
}

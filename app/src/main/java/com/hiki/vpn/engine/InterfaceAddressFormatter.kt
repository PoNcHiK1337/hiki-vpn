package com.hiki.vpn.engine

/**
 * Форматирование адресов сетевых интерфейсов для libbox.
 *
 * Android возвращает для IPv6 link-local адреса с zone-id (например,
 * "fe80::1%wlan0"), а libbox разбирает префиксы через Go netip.MustParsePrefix,
 * который паникует при наличии IPv6 zone. Поэтому zone-id обязательно
 * отбрасывается, а префикс проверяется на допустимый диапазон.
 */
internal object InterfaceAddressFormatter {

    fun formatPrefix(hostAddress: String?, prefixLength: Int): String? {
        val host = sanitizeHost(hostAddress) ?: return null
        val isIpv6 = host.contains(':')
        if (isIpv6) {
            if (prefixLength !in 0..128) return null
        } else {
            if (prefixLength !in 0..32) return null
        }
        return "$host/$prefixLength"
    }

    fun sanitizeHost(hostAddress: String?): String? {
        val raw = hostAddress?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val host = raw.substringBefore('%')
        if (host.isEmpty()) return null
        if (host.any { it.isWhitespace() }) return null
        return if (host.contains(':')) {
            if (isValidIpv6Literal(host)) host else null
        } else {
            if (isValidIpv4(host)) host else null
        }
    }

    private fun isValidIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() &&
                part.length <= 3 &&
                part.all { it.isDigit() } &&
                (part.toIntOrNull() ?: -1) in 0..255
        }
    }

    private fun isValidIpv6Literal(host: String): Boolean {
        if (!host.contains(':')) return false
        if (host.length > 45) return false
        if (host.contains(":::")) return false
        if (!host.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == ':' || it == '.' }) {
            return false
        }

        val doubleColonIndex = host.indexOf("::")
        val hasDoubleColon = doubleColonIndex >= 0
        if (hasDoubleColon && host.indexOf("::", doubleColonIndex + 2) >= 0) return false

        val groups = ArrayList<String>()
        if (hasDoubleColon) {
            val left = host.substring(0, doubleColonIndex)
            val right = host.substring(doubleColonIndex + 2)
            if (left.isNotEmpty()) {
                val leftGroups = left.split(':')
                if (leftGroups.any { it.isEmpty() }) return false
                groups.addAll(leftGroups)
            }
            if (right.isNotEmpty()) {
                val rightGroups = right.split(':')
                if (rightGroups.any { it.isEmpty() }) return false
                groups.addAll(rightGroups)
            }
        } else {
            val allGroups = host.split(':')
            if (allGroups.any { it.isEmpty() }) return false
            groups.addAll(allGroups)
        }

        var count = 0
        for ((index, group) in groups.withIndex()) {
            if (group.contains('.')) {
                if (index != groups.lastIndex) return false
                if (!isValidIpv4(group)) return false
                count += 2
            } else {
                if (group.length !in 1..4) return false
                if (!group.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return false
                count += 1
            }
        }

        return if (hasDoubleColon) count <= 7 else count == 8
    }
}

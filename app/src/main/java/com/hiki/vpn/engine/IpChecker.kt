package com.hiki.vpn.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Проверка реального внешнего IP. Запрос выполняется из процесса приложения,
 * поэтому при активном VPN он проходит через туннель sing-box.
 */
object IpChecker {

    private val ENDPOINTS = listOf(
        "https://api.ipify.org",
        "https://ifconfig.me/ip",
        "https://icanhazip.com",
    )

    suspend fun fetch(): String = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        for (endpoint in ENDPOINTS) {
            try {
                return@withContext request(endpoint)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("Не удалось определить внешний IP")
    }

    private fun request(endpoint: String): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "HIKI-VPN/0.1")
            instanceFollowRedirects = true
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code от $endpoint")
            }
            val text = connection.inputStream.bufferedReader().use { it.readText() }.trim()
            if (text.isBlank() || text.length > 64) {
                throw IllegalStateException("Некорректный ответ от $endpoint")
            }
            return text
        } finally {
            connection.disconnect()
        }
    }
}

package com.hiki.vpn.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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

    /** Блокирующие HTTP-запросы и их аварийное закрытие при отмене. */
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun fetch(): String = fetch(ENDPOINTS)

    internal suspend fun fetch(endpoints: List<String>): String = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        for (endpoint in endpoints) {
            coroutineContext.ensureActive()
            try {
                return@withContext request(endpoint)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("Не удалось определить внешний IP")
    }

    private suspend fun request(endpoint: String): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "HIKI-VPN/0.1")
            instanceFollowRedirects = true
        }
        return suspendCancellableCoroutine { cont ->
            val worker = ioScope.launch {
                try {
                    cont.resume(executeRequest(connection, endpoint))
                } catch (t: Throwable) {
                    cont.resumeWithException(t)
                } finally {
                    runCatching { connection.disconnect() }
                }
            }
            // При отключении VPN или повторном подключении запрос прерывается,
            // а не продолжает ждать ответа в фоне до тайм-аута.
            cont.invokeOnCancellation {
                worker.cancel()
                ioScope.launch { runCatching { connection.disconnect() } }
            }
        }
    }

    private fun executeRequest(connection: HttpURLConnection, endpoint: String): String {
        val code = connection.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code от $endpoint")
        }
        val text = connection.inputStream.bufferedReader().use { it.readText() }.trim()
        if (text.isBlank() || text.length > 64) {
            throw IllegalStateException("Некорректный ответ от $endpoint")
        }
        return text
    }
}

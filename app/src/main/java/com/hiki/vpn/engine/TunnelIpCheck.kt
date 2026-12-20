package com.hiki.vpn.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Фоновая проверка внешнего IP через уже поднятый туннель.
 *
 * Проверка не удерживает блокировку действий VPN-сервиса: отключение может
 * прервать её в любой момент. Результат устаревшей проверки (после отключения
 * или нового подключения) не применяется к состоянию приложения.
 */
internal class TunnelIpCheck(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> String,
    private val onResult: (Result<String>) -> Unit,
) {
    private val lock = Any()
    private var generation = 0L
    private var job: Job? = null

    fun start() {
        synchronized(lock) {
            job?.cancel()
            val token = ++generation
            job = scope.launch {
                val result = try {
                    Result.success(fetch())
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                deliver(token, result)
            }
        }
    }

    /** Отменяет текущую проверку, не дожидаясь завершения блокирующего запроса. */
    fun cancel() {
        synchronized(lock) {
            generation++
            job?.cancel()
            job = null
        }
    }

    private fun deliver(token: Long, result: Result<String>) {
        synchronized(lock) {
            if (token != generation) return
            job = null
            onResult(result)
        }
    }
}

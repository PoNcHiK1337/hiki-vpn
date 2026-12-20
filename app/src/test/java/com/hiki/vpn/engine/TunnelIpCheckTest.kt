package com.hiki.vpn.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class TunnelIpCheckTest {

    @Test
    fun deliversSuccessfulResult() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val delivered = CompletableDeferred<Result<String>>()
            val check = TunnelIpCheck(
                scope = scope,
                fetch = { "203.0.113.10" },
                onResult = { delivered.complete(it) },
            )
            check.start()

            val result = withTimeout(1_000) { delivered.await() }
            assertEquals("203.0.113.10", result.getOrThrow())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun deliversFailureResult() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val error = IllegalStateException("network is unreachable")
            val delivered = CompletableDeferred<Result<String>>()
            val check = TunnelIpCheck(
                scope = scope,
                fetch = { throw error },
                onResult = { delivered.complete(it) },
            )
            check.start()

            val result = withTimeout(1_000) { delivered.await() }
            assertTrue(result.isFailure)
            assertSame(error, result.exceptionOrNull())
        } finally {
            scope.cancel()
        }
    }

    @Test(timeout = 5_000)
    fun cancelReturnsImmediatelyAndDropsResultThatArrivesLater() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fetchStarted = CompletableDeferred<Unit>()
        val fetchFinished = CompletableDeferred<Unit>()
        var releaseFetch: ((String) -> Unit)? = null
        val results = CopyOnWriteArrayList<Result<String>>()

        val check = TunnelIpCheck(
            scope = scope,
            fetch = {
                val value = suspendCoroutine<String> { continuation ->
                    releaseFetch = { text -> continuation.resume(text) }
                    fetchStarted.complete(Unit)
                }
                fetchFinished.complete(Unit)
                value
            },
            onResult = { results += it },
        )

        try {
            check.start()
            withTimeout(1_000) { fetchStarted.await() }

            val startedAt = System.nanoTime()
            check.cancel()
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
            assertTrue("cancel() не должен ждать завершения запроса", elapsedMs < 500)

            // Имитируем блокирующий сетевой запрос, который завершился уже после отключения.
            releaseFetch!!.invoke("203.0.113.10")
            withTimeout(1_000) { fetchFinished.await() }
            joinChildren(scope)

            assertTrue("результат отменённой проверки не должен применяться", results.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test(timeout = 5_000)
    fun newStartDropsResultOfPreviousCheck() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val firstStarted = CompletableDeferred<Unit>()
        var releaseFirst: ((String) -> Unit)? = null
        val secondDelivered = CompletableDeferred<Result<String>>()
        val results = CopyOnWriteArrayList<Result<String>>()
        val calls = AtomicInteger(0)

        val check = TunnelIpCheck(
            scope = scope,
            fetch = {
                if (calls.getAndIncrement() == 0) {
                    suspendCoroutine<String> { continuation ->
                        releaseFirst = { text -> continuation.resume(text) }
                        firstStarted.complete(Unit)
                    }
                } else {
                    "198.51.100.7"
                }
            },
            onResult = { result ->
                results += result
                if (result.getOrNull() == "198.51.100.7") {
                    secondDelivered.complete(result)
                }
            },
        )

        try {
            check.start()
            withTimeout(1_000) { firstStarted.await() }

            check.start()
            val second = withTimeout(1_000) { secondDelivered.await() }
            assertEquals("198.51.100.7", second.getOrThrow())

            releaseFirst!!.invoke("203.0.113.10")
            joinChildren(scope)

            assertEquals(listOf("198.51.100.7"), results.map { it.getOrNull() })
        } finally {
            scope.cancel()
        }
    }

    private suspend fun joinChildren(scope: CoroutineScope) {
        scope.coroutineContext[Job]?.children?.toList()?.forEach { it.join() }
    }
}

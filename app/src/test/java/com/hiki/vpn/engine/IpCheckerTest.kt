package com.hiki.vpn.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class IpCheckerTest {

    @Test(timeout = 10_000)
    fun cancellationAbortsInFlightRequestAndClosesConnection() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val accepted = CompletableDeferred<Unit>()
        val serverJob = launch(Dispatchers.IO) {
            server.accept().use { socket ->
                accepted.complete(Unit)
                val input = socket.getInputStream()
                // Читаем HTTP-запрос и ждём закрытия соединения клиентом.
                while (input.read() != -1) {
                    // Ничего не отвечаем: запрос должен быть прерван отменой.
                }
            }
        }
        val fetchJob = launch(Dispatchers.Default) {
            IpChecker.fetch(listOf("http://127.0.0.1:${server.localPort}/ip"))
        }

        try {
            withTimeout(2_000) { accepted.await() }

            val startedAt = System.nanoTime()
            fetchJob.cancelAndJoin()
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
            assertTrue("Отмена заняла слишком долго: ${elapsedMs} мс", elapsedMs < 1_000)

            // Закрытие сокета подтверждает, что фоновый запрос действительно прерван.
            withTimeout(2_000) { serverJob.join() }
        } finally {
            server.close()
            fetchJob.cancel()
            serverJob.cancel()
        }
    }
}

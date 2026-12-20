package com.hiki.vpn.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ConnectionErrorsTest {

    @Test
    fun keepsExplicitNoServerMessage() {
        val error = IllegalStateException("Сервер не выбран. Добавьте или выберите сервер на вкладке «Серверы».")
        assertEquals(error.message, ConnectionErrors.toUserMessage(error))
    }

    @Test
    fun mapsEstablishFailureToVpnPermissionHint() {
        val message = ConnectionErrors.toUserMessage(
            IllegalStateException("VpnService.establish() вернул null (VPN не разрешён?)"),
        )
        assertTrue(message.contains("VPN-интерфейс"))
        assertTrue(message.contains("разрешение VPN"))
    }

    @Test
    fun mapsSecurityExceptionToPermissionHint() {
        val message = ConnectionErrors.toUserMessage(SecurityException("not allowed"))
        assertTrue(message.contains("VPN-интерфейс"))
    }

    @Test
    fun mapsConfigErrorToClearMessage() {
        val message = ConnectionErrors.toUserMessage(IllegalArgumentException("checkConfig: invalid config"))
        assertTrue(message.contains("Конфигурация"))
    }

    @Test
    fun mapsTimeoutToClearMessage() {
        val message = ConnectionErrors.toUserMessage(IOException("connect timed out"))
        assertTrue(message.contains("время ожидания"))
    }

    @Test
    fun mapsNetworkFailureToClearMessage() {
        val message = ConnectionErrors.toUserMessage(IOException("dial tcp: connection refused"))
        assertTrue(message.contains("Не удалось подключиться к серверу"))
    }

    @Test
    fun unknownTechnicalErrorDoesNotLeakDetailsToUser() {
        val message = ConnectionErrors.toUserMessage(IOException("secret-internal-stack-detail"))
        assertTrue(message.contains("диагностическом журнале"))
        assertTrue(!message.contains("secret-internal-stack-detail"))
    }
}

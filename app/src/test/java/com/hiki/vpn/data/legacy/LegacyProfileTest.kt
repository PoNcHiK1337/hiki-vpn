package com.hiki.vpn.data.legacy

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.domain.model.VpnProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyProfileTest {

    private val uuid = "11111111-2222-4333-8444-555555555555"

    @Test
    fun legacyJsonRoundTripKeepsFields() {
        val original = TestProfile(
            name = "Мой сервер",
            server = "example.com",
            serverPort = 8443,
            uuid = uuid,
            flow = "xtls-rprx-vision",
            tlsEnabled = true,
            sni = "example.com",
            allowInsecure = true,
            fingerprint = "firefox",
            transport = "ws",
            wsPath = "/ws",
            wsHost = "cdn.example.com",
            grpcServiceName = null,
        )

        val restored = TestProfile.fromJson(original.toJson())

        assertEquals(original, restored)
        assertTrue(restored.isFilled)
    }

    @Test
    fun legacyJsonWithoutOptionalFieldsUsesDefaults() {
        val restored = TestProfile.fromJson(
            """{"server":"example.com","server_port":443,"uuid":"$uuid"}""",
        )

        assertEquals("test", restored.name)
        assertEquals("example.com", restored.server)
        assertEquals(443, restored.serverPort)
        assertEquals(uuid, restored.uuid)
        assertTrue(restored.tlsEnabled)
        assertEquals("chrome", restored.fingerprint)
        assertNull(restored.flow)
        assertNull(restored.transport)
        assertNull(restored.sni)
        assertFalse(restored.allowInsecure)
    }

    @Test
    fun legacyJsonSupportsShortPortKey() {
        val restored = TestProfile.fromJson(
            """{"server":"example.com","port":2053,"uuid":"$uuid"}""",
        )

        assertEquals(2053, restored.serverPort)
    }

    @Test
    fun mapperConvertsFilledProfileToVlessDomainModel() {
        val legacy = TestProfile(
            name = "  ",
            server = " example.com ",
            serverPort = 443,
            uuid = " $uuid ",
            flow = "xtls-rprx-vision",
            tlsEnabled = true,
            sni = "sni.example.com",
            allowInsecure = true,
            fingerprint = "chrome",
            transport = "tcp",
        )

        val mapped = LegacyProfileMapper.toServerProfile(legacy)

        assertNotNull(mapped)
        mapped!!
        assertEquals("Импортированный сервер", mapped.name)
        assertEquals(VpnProtocol.VLESS, mapped.protocol)
        assertEquals("example.com", mapped.host)
        assertEquals(443, mapped.port)

        val config = mapped.config as ProtocolConfig.Vless
        assertEquals(uuid, config.uuid)
        assertEquals("xtls-rprx-vision", config.flow)
        assertTrue(config.tls)
        assertEquals("sni.example.com", config.sni)
        assertEquals("chrome", config.fingerprint)
        assertTrue(config.allowInsecure)
        assertEquals(Transport.TCP, config.transport)
        assertNull(config.wsPath)
    }

    @Test
    fun mapperMapsWebSocketAndDropsTcpFlow() {
        val legacy = TestProfile(
            name = "WS",
            server = "ws.example.com",
            serverPort = 443,
            uuid = uuid,
            flow = "xtls-rprx-vision",
            transport = "WS",
            wsPath = "/chat",
            wsHost = "cdn.example.com",
            grpcServiceName = "ignored",
        )

        val config = LegacyProfileMapper.toServerProfile(legacy)!!.config as ProtocolConfig.Vless

        assertEquals(Transport.WS, config.transport)
        assertNull(config.flow)
        assertEquals("/chat", config.wsPath)
        assertEquals("cdn.example.com", config.wsHost)
        assertNull(config.grpcServiceName)
    }

    @Test
    fun mapperMapsGrpcAndDropsWsFields() {
        val legacy = TestProfile(
            server = "grpc.example.com",
            serverPort = 443,
            uuid = uuid,
            flow = "xtls-rprx-vision",
            transport = "grpc",
            wsPath = "/ignored",
            grpcServiceName = "svc",
        )

        val config = LegacyProfileMapper.toServerProfile(legacy)!!.config as ProtocolConfig.Vless

        assertEquals(Transport.GRPC, config.transport)
        assertNull(config.flow)
        assertNull(config.wsPath)
        assertEquals("svc", config.grpcServiceName)
    }

    @Test
    fun mapperRejectsIncompleteLegacyProfile() {
        assertNull(LegacyProfileMapper.toServerProfile(TestProfile()))
        assertNull(LegacyProfileMapper.toServerProfile(TestProfile(server = "example.com", uuid = "")))
        assertNull(LegacyProfileMapper.toServerProfile(TestProfile(server = "example.com", uuid = uuid, serverPort = 0)))
    }
}

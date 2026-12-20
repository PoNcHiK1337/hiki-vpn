package com.hiki.vpn.config

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.ServerProfile
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.domain.model.VpnProtocol
import com.hiki.vpn.parser.LinkParseResult
import com.hiki.vpn.parser.LinkParserRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class EngineConfigTest {

    private val uuid = "11111111-2222-4333-8444-555555555555"

    private fun profile(
        host: String = "example.com",
        port: Int = 443,
        protocol: VpnProtocol = VpnProtocol.VLESS,
        config: ProtocolConfig = ProtocolConfig.Vless(uuid = uuid),
    ) = ServerProfile(
        name = "test",
        protocol = protocol,
        host = host,
        port = port,
        config = config,
    )

    @Test
    fun buildsVlessTcpTlsConfigWithTunDnsAndRoute() {
        val config = ProtocolConfig.Vless(
            uuid = uuid,
            flow = "xtls-rprx-vision",
            tls = true,
            sni = "example.com",
            fingerprint = "chrome",
            allowInsecure = true,
        )

        val json = JSONObject(EngineConfig.build(profile(config = config)))

        assertEquals("info", json.getJSONObject("log").getString("level"))
        assertEquals("proxy", json.getJSONObject("route").getString("final"))
        val tun = json.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", tun.getString("type"))
        assertEquals("hijack", tun.getString("dns_mode"))
        assertTrue(tun.getBoolean("auto_route"))

        val outbound = json.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("vless", outbound.getString("type"))
        assertEquals("proxy", outbound.getString("tag"))
        assertEquals("example.com", outbound.getString("server"))
        assertEquals(443, outbound.getInt("server_port"))
        assertEquals(uuid, outbound.getString("uuid"))
        assertEquals("xtls-rprx-vision", outbound.getString("flow"))

        val tls = outbound.getJSONObject("tls")
        assertTrue(tls.getBoolean("enabled"))
        assertEquals("example.com", tls.getString("server_name"))
        assertTrue(tls.getBoolean("insecure"))
        assertEquals("chrome", tls.getJSONObject("utls").getString("fingerprint"))
        assertFalse(tls.has("reality"))

        val direct = json.getJSONArray("outbounds").getJSONObject(1)
        assertEquals("direct", direct.getString("type"))
    }

    @Test
    fun omitsTlsBlockAndFlowWhenPlaintext() {
        val config = ProtocolConfig.Vless(
            uuid = uuid,
            flow = "xtls-rprx-vision",
            tls = false,
            fingerprint = "chrome",
            allowInsecure = true,
        )

        val outbound = JSONObject(EngineConfig.build(profile(config = config)))
            .getJSONArray("outbounds")
            .getJSONObject(0)

        assertFalse(outbound.has("tls"))
        assertFalse(outbound.has("transport"))
        assertEquals("xtls-rprx-vision", outbound.getString("flow"))
    }

    @Test
    fun buildsWebSocketTransportWithPathAndHostHeader() {
        val config = ProtocolConfig.Vless(
            uuid = uuid,
            tls = true,
            sni = "example.org",
            transport = Transport.WS,
            wsPath = "/chat",
            wsHost = "cdn.example.org",
        )

        val outbound = JSONObject(EngineConfig.build(profile(config = config)))
            .getJSONArray("outbounds")
            .getJSONObject(0)
        val transport = outbound.getJSONObject("transport")

        assertEquals("ws", transport.getString("type"))
        assertEquals("/chat", transport.getString("path"))
        assertEquals("cdn.example.org", transport.getJSONObject("headers").getString("Host"))
    }

    @Test
    fun webSocketWithoutPathDefaultsToRoot() {
        val config = ProtocolConfig.Vless(uuid = uuid, transport = Transport.WS)

        val transport = JSONObject(EngineConfig.build(profile(config = config)))
            .getJSONArray("outbounds")
            .getJSONObject(0)
            .getJSONObject("transport")

        assertEquals("/", transport.getString("path"))
        assertFalse(transport.has("headers"))
    }

    @Test
    fun buildsGrpcTransport() {
        val config = ProtocolConfig.Vless(
            uuid = uuid,
            tls = true,
            transport = Transport.GRPC,
            grpcServiceName = "MyService",
        )

        val transport = JSONObject(EngineConfig.build(profile(config = config)))
            .getJSONArray("outbounds")
            .getJSONObject(0)
            .getJSONObject("transport")

        assertEquals("grpc", transport.getString("type"))
        assertEquals("MyService", transport.getString("service_name"))
    }

    @Test
    fun buildsRealityTlsSettings() {
        val config = ProtocolConfig.Vless(
            uuid = uuid,
            tls = true,
            sni = "www.example.com",
            fingerprint = "firefox",
            realityPublicKey = "PUBKEY",
            realityShortId = "abcd",
        )

        val tls = JSONObject(EngineConfig.build(profile(config = config)))
            .getJSONArray("outbounds")
            .getJSONObject(0)
            .getJSONObject("tls")

        assertTrue(tls.getBoolean("enabled"))
        assertEquals("firefox", tls.getJSONObject("utls").getString("fingerprint"))
        val reality = tls.getJSONObject("reality")
        assertTrue(reality.getBoolean("enabled"))
        assertEquals("PUBKEY", reality.getString("public_key"))
        assertEquals("abcd", reality.getString("short_id"))
    }

    @Test
    fun parsedVlessLinkFlowsDirectlyIntoEngineConfig() {
        val registry = LinkParserRegistry()
        val result = registry.parse(
            "vless://$uuid@reality.example.com:443?security=reality&sni=www.example.com&fp=chrome" +
                "&pbk=PUBKEY&sid=12ab&type=grpc&serviceName=svc#Reality%20gRPC",
        )
        val parsed = (result as LinkParseResult.Success).profile

        val root = JSONObject(EngineConfig.build(parsed))
        val outbound = root.getJSONArray("outbounds").getJSONObject(0)

        assertEquals("vless", outbound.getString("type"))
        assertEquals("reality.example.com", outbound.getString("server"))
        assertEquals(uuid, outbound.getString("uuid"))
        assertEquals("grpc", outbound.getJSONObject("transport").getString("type"))
        assertEquals("svc", outbound.getJSONObject("transport").getString("service_name"))
        assertEquals("PUBKEY", outbound.getJSONObject("tls").getJSONObject("reality").getString("public_key"))
        assertEquals("12ab", outbound.getJSONObject("tls").getJSONObject("reality").getString("short_id"))
    }

    @Test
    fun unsupportedProtocolsFailHonestly() {
        val vmess = profile(
            protocol = VpnProtocol.VMESS,
            config = ProtocolConfig.Vmess(uuid = uuid),
        )
        val error = assertThrows(UnsupportedOperationException::class.java) {
            EngineConfig.build(vmess)
        }
        assertTrue(error.message!!.contains("VMess"))

        val trojan = profile(
            protocol = VpnProtocol.TROJAN,
            config = ProtocolConfig.Trojan(password = "secret"),
        )
        assertThrows(UnsupportedOperationException::class.java) {
            EngineConfig.build(trojan)
        }
    }

    @Test
    fun unreadableRawConfigFailsWithClearMessage() {
        val raw = profile(
            config = ProtocolConfig.Raw(format = "unreadable"),
        )
        val error = assertThrows(IllegalStateException::class.java) {
            EngineConfig.build(raw)
        }
        assertTrue(error.message!!.contains("Не удалось прочитать параметры"))
    }

    @Test
    fun validatesHostAndPort() {
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig.build(profile(host = "   "))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig.build(profile(port = 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EngineConfig.build(profile(port = 70000))
        }
        val blankUuid = profile(config = ProtocolConfig.Vless(uuid = " "))
        val error = assertThrows(IllegalArgumentException::class.java) {
            EngineConfig.build(blankUuid)
        }
        assertNotNull(error.message)
        assertTrue(error.message!!.contains("UUID"))
    }
}

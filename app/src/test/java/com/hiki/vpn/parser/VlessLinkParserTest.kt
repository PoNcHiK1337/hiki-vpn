package com.hiki.vpn.parser

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.Transport
import com.hiki.vpn.domain.model.VpnProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VlessLinkParserTest {

    private val parser = VlessLinkParser()
    private val registry = LinkParserRegistry()

    private val uuid = "11111111-2222-4333-8444-555555555555"

    @Test
    fun parsesTcpTlsLinkWithEncodedName() {
        val link = "vless://$uuid@example.com:443?type=tcp&security=tls&sni=example.com&fp=chrome" +
            "&flow=xtls-rprx-vision#%D0%93%D0%B5%D1%80%D0%BC%D0%B0%D0%BD%D0%B8%D1%8F"

        val result = parser.parse(link)

        val success = result as LinkParseResult.Success
        val profile = success.profile
        assertEquals(VpnProtocol.VLESS, profile.protocol)
        assertEquals("Германия", profile.name)
        assertEquals("example.com", profile.host)
        assertEquals(443, profile.port)
        assertEquals(link, profile.rawLink)
        assertEquals("example.com:443", profile.endpoint)

        val config = profile.config as ProtocolConfig.Vless
        assertEquals(uuid, config.uuid)
        assertEquals("xtls-rprx-vision", config.flow)
        assertTrue(config.tls)
        assertEquals("example.com", config.sni)
        assertEquals("chrome", config.fingerprint)
        assertFalse(config.allowInsecure)
        assertEquals(Transport.TCP, config.transport)
        assertNull(config.wsPath)
        assertNull(config.realityPublicKey)
    }

    @Test
    fun parsesRealityLink() {
        val link = "vless://$uuid@203.0.113.10:8443?security=reality&sni=www.example.com&fp=firefox" +
            "&pbk=PUBLIC_KEY_123&sid=abcd&type=tcp&flow=xtls-rprx-vision#Reality"

        val profile = (parser.parse(link) as LinkParseResult.Success).profile
        val config = profile.config as ProtocolConfig.Vless

        assertTrue(config.tls)
        assertEquals("www.example.com", config.sni)
        assertEquals("firefox", config.fingerprint)
        assertEquals("PUBLIC_KEY_123", config.realityPublicKey)
        assertEquals("abcd", config.realityShortId)
        assertEquals("xtls-rprx-vision", config.flow)
        assertEquals("203.0.113.10", profile.host)
        assertEquals(8443, profile.port)
    }

    @Test
    fun parsesWebSocketLinkAndDropsTcpOnlyFlow() {
        val link = "vless://$uuid@example.org:443?security=tls&type=ws&path=%2Fchat&host=cdn.example.org" +
            "&sni=example.org&flow=xtls-rprx-vision#WS"

        val profile = (parser.parse(link) as LinkParseResult.Success).profile
        val config = profile.config as ProtocolConfig.Vless

        assertEquals("WS", profile.name)
        assertEquals(Transport.WS, config.transport)
        assertEquals("/chat", config.wsPath)
        assertEquals("cdn.example.org", config.wsHost)
        assertNull(config.flow)
        assertTrue(config.tls)
    }

    @Test
    fun parsesGrpcLink() {
        val link = "vless://$uuid@grpc.example.com:443?security=tls&type=grpc&serviceName=MyService&sni=grpc.example.com#gRPC"

        val profile = (parser.parse(link) as LinkParseResult.Success).profile
        val config = profile.config as ProtocolConfig.Vless

        assertEquals("gRPC", profile.name)
        assertEquals(Transport.GRPC, config.transport)
        assertEquals("MyService", config.grpcServiceName)
    }

    @Test
    fun parsesIpv6LinkAndBuildsBracketedEndpoint() {
        val link = "vless://$uuid@[2001:db8::1]:443?security=none#IPv6"

        val profile = (parser.parse(link) as LinkParseResult.Success).profile
        val config = profile.config as ProtocolConfig.Vless

        assertEquals("2001:db8::1", profile.host)
        assertEquals(443, profile.port)
        assertEquals("[2001:db8::1]:443", profile.endpoint)
        assertFalse(config.tls)
        assertNull(config.fingerprint)
    }

    @Test
    fun defaultsNameToHostPortAndTreatsMissingSecurityWithoutTlsHintsAsPlaintext() {
        val link = "vless://$uuid@plain.example.com:80?type=tcp"

        val profile = (parser.parse(link) as LinkParseResult.Success).profile
        val config = profile.config as ProtocolConfig.Vless

        assertEquals("plain.example.com:80", profile.name)
        assertFalse(config.tls)
        assertNull(config.fingerprint)
    }

    @Test
    fun treatsMissingSecurityWithSniAsTls() {
        val link = "vless://$uuid@tls.example.com:443?sni=tls.example.com"

        val config = (parser.parse(link) as LinkParseResult.Success).profile.config as ProtocolConfig.Vless

        assertTrue(config.tls)
        assertEquals("chrome", config.fingerprint)
    }

    @Test
    fun parsesRawTransportAliasAsTcp() {
        val link = "vless://$uuid@raw.example.com:443?security=tls&type=raw&flow=xtls-rprx-vision#raw"

        val config = (parser.parse(link) as LinkParseResult.Success).profile.config as ProtocolConfig.Vless

        assertEquals(Transport.TCP, config.transport)
        assertEquals("xtls-rprx-vision", config.flow)
    }

    @Test
    fun rejectsInvalidLinksWithClearFailure() {
        val invalid = listOf(
            "" to "пуст",
            "vless://not-a-uuid@example.com:443?security=tls" to "UUID",
            "vless://$uuid@example.com?security=tls" to "порт",
            "vless://$uuid@example.com:70000?security=tls" to "65535",
            "vless://$uuid@example.com:443?security=reality&sni=x" to "pbk",
            "vless://$uuid@example.com:443?security=tls&type=httpupgrade" to "Транспорт",
            "vless://$uuid@example.com:443?security=tls&type=kcp" to "Транспорт",
            "vless://$uuid@example.com:443?security=tls&encryption=aes" to "encryption",
            "vless://$uuid@:443?security=tls" to "адрес",
            "vless://$uuid@[2001:db8::1:443?security=tls" to "IPv6",
            "vless://" to "UUID",
        )

        for ((link, expectedFragment) in invalid) {
            val result = parser.parse(link)
            assertTrue("Ожидалась ошибка для «$link», получено $result", result is LinkParseResult.Failure)
            val message = (result as LinkParseResult.Failure).message
            assertTrue(
                "Сообщение «$message» должно содержать «$expectedFragment» для ссылки «$link»",
                message.contains(expectedFragment, ignoreCase = true),
            )
        }
    }

    @Test
    fun parserRejectsForeignScheme() {
        val result = parser.parse("vmess://something")

        assertTrue(result is LinkParseResult.Failure)
    }

    @Test
    fun registryRecognizesAllReservedSchemesAsUnsupported() {
        val expected = mapOf(
            "vmess" to VpnProtocol.VMESS,
            "trojan" to VpnProtocol.TROJAN,
            "ss" to VpnProtocol.SHADOWSOCKS,
            "hysteria2" to VpnProtocol.HYSTERIA2,
            "hy2" to VpnProtocol.HYSTERIA2,
            "tuic" to VpnProtocol.TUIC,
            "socks" to VpnProtocol.SOCKS,
            "socks5" to VpnProtocol.SOCKS,
            "http" to VpnProtocol.HTTP,
            "https" to VpnProtocol.HTTP,
        )

        for ((scheme, protocol) in expected) {
            val result = registry.parse("$scheme://example-payload")
            assertTrue("$scheme должен распознаваться как Unsupported", result is LinkParseResult.Unsupported)
            val unsupported = result as LinkParseResult.Unsupported
            assertEquals(protocol, unsupported.protocol)
            assertTrue(unsupported.message.contains("этап", ignoreCase = true))
        }
    }

    @Test
    fun registryParsesVlessAndRejectsUnknownSchemes() {
        val good = registry.parse("vless://$uuid@example.com:443?security=tls#ok")
        assertTrue(good is LinkParseResult.Success)
        assertNotNull((good as LinkParseResult.Success).profile)

        val unknown = registry.parse("foo://bar")
        assertTrue(unknown is LinkParseResult.Failure)

        val noScheme = registry.parse("example.com:443")
        assertTrue(noScheme is LinkParseResult.Failure)

        val blank = registry.parse("   ")
        assertTrue(blank is LinkParseResult.Failure)
    }

    @Test
    fun registryExposesSupportedAndRecognizedSchemes() {
        assertTrue(registry.supportedSchemes().contains("vless"))
        assertFalse(registry.supportedSchemes().contains("vmess"))
        assertTrue(registry.recognizedSchemes().containsAll(listOf("vless", "vmess", "trojan", "ss", "hysteria2", "tuic", "socks", "http")))
    }
}

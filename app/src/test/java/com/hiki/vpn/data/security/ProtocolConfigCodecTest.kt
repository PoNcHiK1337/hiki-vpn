package com.hiki.vpn.data.security

import com.hiki.vpn.domain.model.ProtocolConfig
import com.hiki.vpn.domain.model.Transport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolConfigCodecTest {

    private val codec = ProtocolConfigCodec()

    private fun roundTrip(config: ProtocolConfig): ProtocolConfig =
        codec.decode(codec.encode(config))

    @Test
    fun roundTripsVlessAllFields() {
        val config = ProtocolConfig.Vless(
            uuid = "11111111-2222-4333-8444-555555555555",
            flow = "xtls-rprx-vision",
            tls = true,
            sni = "example.com",
            fingerprint = "chrome",
            allowInsecure = true,
            transport = Transport.GRPC,
            wsPath = "/ws",
            wsHost = "cdn.example.com",
            grpcServiceName = "svc",
            realityPublicKey = "PUBKEY",
            realityShortId = "abcd",
        )

        assertEquals(config, roundTrip(config))
    }

    @Test
    fun roundTripsVlessWithNullOptionalFields() {
        val config = ProtocolConfig.Vless(
            uuid = "11111111-2222-4333-8444-555555555555",
            flow = null,
            tls = false,
            sni = null,
            fingerprint = null,
            allowInsecure = false,
            transport = Transport.TCP,
            wsPath = null,
            wsHost = null,
            grpcServiceName = null,
            realityPublicKey = null,
            realityShortId = null,
        )

        assertEquals(config, roundTrip(config))
    }

    @Test
    fun roundTripsAllFutureProtocolModels() {
        val configs = listOf(
            ProtocolConfig.Vmess(
                uuid = "11111111-2222-4333-8444-555555555555",
                alterId = 0,
                security = "auto",
                tls = true,
                sni = "vmess.example.com",
                allowInsecure = false,
                transport = Transport.WS,
                wsPath = "/vmess",
                wsHost = "cdn.example.com",
                grpcServiceName = null,
            ),
            ProtocolConfig.Trojan(
                password = "p@ss",
                tls = true,
                sni = "trojan.example.com",
                fingerprint = "firefox",
                allowInsecure = true,
                transport = Transport.GRPC,
                wsPath = null,
                wsHost = null,
                grpcServiceName = "tj",
            ),
            ProtocolConfig.Shadowsocks(
                method = "aes-256-gcm",
                password = "secret",
                plugin = "obfs-local",
                pluginOptions = "obfs=http",
            ),
            ProtocolConfig.Hysteria2(
                password = "hy-pass",
                sni = "hy.example.com",
                allowInsecure = false,
                obfs = "salamander",
                obfsPassword = "obfs-pass",
                upMbps = 100,
                downMbps = 200,
            ),
            ProtocolConfig.Tuic(
                uuid = "11111111-2222-4333-8444-555555555555",
                password = "tuic-pass",
                sni = "tuic.example.com",
                allowInsecure = false,
                congestionControl = "bbr",
            ),
            ProtocolConfig.Socks(
                username = "user",
                password = "pass",
                version = "5",
            ),
            ProtocolConfig.Http(
                username = "user",
                password = "pass",
                tls = true,
            ),
            ProtocolConfig.Raw(
                format = "custom",
                paramsJson = "{\"a\":1}",
            ),
        )

        for (config in configs) {
            assertEquals(config, roundTrip(config))
        }
    }

    @Test
    fun optionalFieldsThatAreBlankDecodeAsNull() {
        val decoded = codec.decode(
            """
            {"type":"vless","uuid":"u","flow":"","sni":"  ","fingerprint":null,
             "tls":true,"allowInsecure":false,"transport":"WS","wsPath":"/w"}
            """.trimIndent(),
        ) as ProtocolConfig.Vless

        assertEquals(null, decoded.flow)
        assertEquals(null, decoded.sni)
        assertEquals(null, decoded.fingerprint)
        assertEquals(Transport.WS, decoded.transport)
        assertEquals("/w", decoded.wsPath)
    }

    @Test
    fun malformedOrUnknownJsonBecomesRaw() {
        val broken = codec.decode("{not-json")
        assertTrue(broken is ProtocolConfig.Raw)
        assertEquals("unreadable", (broken as ProtocolConfig.Raw).format)

        val unknown = codec.decode("{\"type\":\"wireguard\"}")
        assertTrue(unknown is ProtocolConfig.Raw)
        assertEquals("unknown", (unknown as ProtocolConfig.Raw).format)

        val missingType = codec.decode("{}")
        assertTrue(missingType is ProtocolConfig.Raw)
    }

    @Test
    fun encodeProducesFlatJsonWithTypeDiscriminator() {
        val encoded = codec.encode(ProtocolConfig.Socks(username = "u", password = "p"))
        assertTrue(encoded.contains("\"type\":\"socks\""))
        assertTrue(encoded.contains("\"version\":\"5\""))
    }
}

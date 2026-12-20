package com.hiki.vpn.diagnostics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsRedactorTest {

    private val uuid = "11111111-2222-4333-8444-555555555555"

    @Test
    fun redactsVlessLinkWithCredentials() {
        val link = "vless://$uuid@203.0.113.10:443?security=reality&pbk=REALKEY&sid=abcd&sni=example.com#Node"
        val sanitized = DiagnosticsRedactor.sanitize("failed to parse $link")

        assertFalse(sanitized.contains("vless://"))
        assertFalse(sanitized.contains(uuid))
        assertFalse(sanitized.contains("REALKEY"))
        assertFalse(sanitized.contains("abcd"))
        assertTrue(sanitized.contains("<REDACTED_VLESS_LINK>"))
    }

    @Test
    fun redactsBareUuidAndQuerySecrets() {
        val sanitized = DiagnosticsRedactor.sanitize(
            "uuid=$uuid&pbk=PUBLIC_KEY&sid=short&token=abc",
        )

        assertFalse(sanitized.contains(uuid))
        assertFalse(sanitized.contains("PUBLIC_KEY"))
        assertFalse(sanitized.contains("short"))
        assertFalse(sanitized.contains("token=abc"))
        assertTrue(sanitized.contains("pbk=<REDACTED>"))
        assertTrue(sanitized.contains("sid=<REDACTED>"))
        assertTrue(sanitized.contains("token=<REDACTED>"))
    }

    @Test
    fun redactsSecretsInJsonConfig() {
        val sanitized = DiagnosticsRedactor.sanitize(
            """{"type":"vless","uuid":"$uuid","public_key":"PUB","short_id":"12ab","password":"pass"}""",
        )

        assertFalse(sanitized.contains(uuid))
        assertFalse(sanitized.contains("PUB"))
        assertFalse(sanitized.contains("12ab"))
        assertFalse(sanitized.contains("\"pass\""))
        assertTrue(sanitized.contains("\"uuid\": \"<REDACTED>\""))
        assertTrue(sanitized.contains("\"public_key\": \"<REDACTED>\""))
        assertTrue(sanitized.contains("\"password\": \"<REDACTED>\""))
    }

    @Test
    fun redactsPrivateKeyBlock() {
        val sanitized = DiagnosticsRedactor.sanitize(
            "before\n-----BEGIN PRIVATE KEY-----\nabc123\n-----END PRIVATE KEY-----\nafter",
        )
        assertFalse(sanitized.contains("abc123"))
        assertTrue(sanitized.contains("<REDACTED_PRIVATE_KEY>"))
        assertTrue(sanitized.contains("before"))
        assertTrue(sanitized.contains("after"))
    }

    @Test
    fun keepsStackTraceDiagnosticInformation() {
        val trace = """
            panic: netip.ParsePrefix("fe80::1%wlan0/64"): IPv6 zones cannot be present in a prefix
            github.com/sagernet/sing-box/experimental/libbox.(*platformInterfaceWrapper).NetworkInterfaces
            	service.go:140
        """.trimIndent()

        val sanitized = DiagnosticsRedactor.sanitize(trace)

        assertTrue(sanitized.contains("panic: netip.ParsePrefix"))
        assertTrue(sanitized.contains("NetworkInterfaces"))
        assertTrue(sanitized.contains("service.go:140"))
    }
}

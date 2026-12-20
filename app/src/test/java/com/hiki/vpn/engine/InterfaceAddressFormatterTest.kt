package com.hiki.vpn.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InterfaceAddressFormatterTest {

    @Test
    fun stripsIpv6InterfaceZoneFromLinkLocalPrefix() {
        // Именно такая строка от Android Inet6Address.hostAddress приводила к
        // panic: netip.ParsePrefix("fe80::1%wlan0/64"): IPv6 zones cannot be present in a prefix.
        assertEquals("fe80::1/64", InterfaceAddressFormatter.formatPrefix("fe80::1%wlan0", 64))
    }

    @Test
    fun stripsNumericIpv6ScopeFromLinkLocalPrefix() {
        assertEquals("fe80::abcd:1/64", InterfaceAddressFormatter.formatPrefix("fe80::abcd:1%3", 64))
    }

    @Test
    fun keepsGlobalIpv6Prefix() {
        assertEquals("2001:db8::1/128", InterfaceAddressFormatter.formatPrefix("2001:db8::1", 128))
        assertEquals("::1/128", InterfaceAddressFormatter.formatPrefix("::1", 128))
        assertEquals("::/0", InterfaceAddressFormatter.formatPrefix("::", 0))
    }

    @Test
    fun keepsIpv4Prefix() {
        assertEquals("10.0.0.2/24", InterfaceAddressFormatter.formatPrefix("10.0.0.2", 24))
        assertEquals("0.0.0.0/0", InterfaceAddressFormatter.formatPrefix("0.0.0.0", 0))
    }

    @Test
    fun supportsIpv4EmbeddedIpv6() {
        assertEquals("::ffff:192.0.2.1/128", InterfaceAddressFormatter.formatPrefix("::ffff:192.0.2.1", 128))
    }

    @Test
    fun rejectsNullBlankAndMalformedAddresses() {
        assertNull(InterfaceAddressFormatter.formatPrefix(null, 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("   ", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("%wlan0", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("not-an-ip", 24))
        assertNull(InterfaceAddressFormatter.formatPrefix("999.0.0.1", 24))
        assertNull(InterfaceAddressFormatter.formatPrefix("10.0.0.1.2", 24))
        assertNull(InterfaceAddressFormatter.formatPrefix("1:2:3", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("1:::2", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("1::2::3", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("gggg::1", 64))
        assertNull(InterfaceAddressFormatter.formatPrefix("1:2:3:4:5:6:7:8:9", 64))
    }

    @Test
    fun rejectsOutOfRangePrefixLengths() {
        assertNull(InterfaceAddressFormatter.formatPrefix("10.0.0.1", 33))
        assertNull(InterfaceAddressFormatter.formatPrefix("10.0.0.1", -1))
        assertNull(InterfaceAddressFormatter.formatPrefix("2001:db8::1", 129))
        assertNull(InterfaceAddressFormatter.formatPrefix("2001:db8::1", -1))
    }

    @Test
    fun sanitizesHostsForDnsAndGateways() {
        assertEquals("fe80::1", InterfaceAddressFormatter.sanitizeHost("fe80::1%rmnet_data4"))
        assertEquals("1.1.1.1", InterfaceAddressFormatter.sanitizeHost("1.1.1.1"))
        assertNull(InterfaceAddressFormatter.sanitizeHost("fe80::1%wlan0".substring(0, 0)))
        assertNull(InterfaceAddressFormatter.sanitizeHost("bad host"))
    }
}

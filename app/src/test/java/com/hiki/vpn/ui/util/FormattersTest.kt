package com.hiki.vpn.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun formatsBytesWithBinaryUnits() {
        assertEquals("0 Б", formatBytes(0))
        assertEquals("1023 Б", formatBytes(1023))
        assertEquals("1.0 КБ", formatBytes(1024))
        assertEquals("1.5 КБ", formatBytes(1536))
        assertEquals("1.0 МБ", formatBytes(1024L * 1024L))
        assertEquals("2.5 ГБ", formatBytes((2.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatsSpeedAndNegativeValues() {
        assertEquals("1.0 КБ/с", formatSpeed(1024))
        assertEquals("0 Б/с", formatSpeed(-5))
        assertEquals("—", formatBytes(-1))
    }
}

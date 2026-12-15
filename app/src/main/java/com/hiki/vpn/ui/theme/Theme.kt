package com.hiki.vpn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HikiDark = darkColorScheme(
    primary = Color(0xFF2E6BE6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF16305E),
    onPrimaryContainer = Color(0xFFD6E2FF),
    secondary = Color(0xFF7DA2E8),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFE6EBF2),
    surface = Color(0xFF121821),
    onSurface = Color(0xFFE6EBF2),
    surfaceVariant = Color(0xFF1B2430),
    onSurfaceVariant = Color(0xFFA9B4C3),
    error = Color(0xFFFF6B6B),
    outline = Color(0xFF2A3441),
)

@Composable
fun HikiTheme(content: @Composable () -> Unit) {
    // Тёмная тема — основная для HIKI (светлую добавим позже).
    @Suppress("UNUSED_VARIABLE")
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = HikiDark, content = content)
}

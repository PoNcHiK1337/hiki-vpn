package com.hiki.vpn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hiki.vpn.domain.model.ThemeMode

private val HikiDarkColors = darkColorScheme(
    primary = HikiPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF16305E),
    onPrimaryContainer = Color(0xFFD6E2FF),
    secondary = HikiCyan,
    onSecondary = Color(0xFF06202A),
    secondaryContainer = Color(0xFF15303A),
    onSecondaryContainer = Color(0xFFC5F3FA),
    tertiary = HikiGreen,
    onTertiary = Color(0xFF05261A),
    background = HikiBg,
    onBackground = HikiText,
    surface = HikiSurface,
    onSurface = HikiText,
    surfaceVariant = HikiSurfaceHigh,
    onSurfaceVariant = HikiMuted,
    surfaceContainer = HikiSurface,
    surfaceContainerHigh = HikiSurfaceHigh,
    error = HikiRed,
    onError = Color(0xFF2A0509),
    outline = HikiOutline,
    outlineVariant = Color(0xFF1A263A),
)

private val HikiLightColors = lightColorScheme(
    primary = HikiLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color(0xFF0B2A66),
    secondary = Color(0xFF0E7C94),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F2F8),
    onSecondaryContainer = Color(0xFF06303B),
    tertiary = Color(0xFF15835A),
    onTertiary = Color.White,
    background = HikiLightBg,
    onBackground = HikiLightText,
    surface = HikiLightSurface,
    onSurface = HikiLightText,
    surfaceVariant = HikiLightSurfaceHigh,
    onSurfaceVariant = HikiLightMuted,
    surfaceContainer = HikiLightSurface,
    surfaceContainerHigh = HikiLightSurfaceHigh,
    error = Color(0xFFC62A3A),
    onError = Color.White,
    outline = HikiLightOutline,
    outlineVariant = Color(0xFFE1E8F3),
)

val HikiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun HikiTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) HikiDarkColors else HikiLightColors,
        typography = HikiTypography,
        shapes = HikiShapes,
        content = content,
    )
}

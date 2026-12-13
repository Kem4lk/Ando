package com.ando.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AndoBackground = Color(0xFFF3F3F6)
val AndoCard = Color(0xFFFFFFFF)
val AndoDivider = Color(0xFFE6E6EB)
val AndoTextPrimary = Color(0xFF17171C)
val AndoTextSecondary = Color(0xFF5F5F6B)
val AndoTextTertiary = Color(0xFF9C9CA6)

val AndoGreen = Color(0xFF1E9E52)
val AndoRed = Color(0xFFD93025)
val AndoBlue = Color(0xFF1A73E8)

private val AndoLightScheme = lightColorScheme(
    background = AndoBackground,
    surface = AndoCard,
    surfaceVariant = Color(0xFFEDEDF1),
    onBackground = AndoTextPrimary,
    onSurface = AndoTextPrimary,
    onSurfaceVariant = AndoTextSecondary,
    primary = Color(0xFFD9600B),
)

@Composable
fun AndoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AndoLightScheme,
        typography = AndoTypography,
        content = content,
    )
}

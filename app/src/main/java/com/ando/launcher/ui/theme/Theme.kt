package com.ando.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AndoBackground = Color(0xFFEEEEF3)
val AndoCard = Color(0xFFFFFFFF)
val AndoDivider = Color(0xFFE4E4EA)
val AndoTextPrimary = Color(0xFF16161B)
val AndoTextSecondary = Color(0xFF5D5D6A)
val AndoTextTertiary = Color(0xFF9A9AA6)
val AndoSoft = Color(0xFFF3F3F7)

val AndoGreen = Color(0xFF18A058)
val AndoRed = Color(0xFFE0382B)
val AndoBlue = Color(0xFF2470F0)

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

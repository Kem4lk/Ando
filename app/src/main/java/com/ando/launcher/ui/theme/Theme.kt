package com.ando.launcher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Light or dark, following the phone's own setting. The colours below are read through this,
 * so everything that uses them (inside or outside composition, drawing included) redraws when
 * the phone switches.
 */
object AndoPalette {
    var dark by mutableStateOf(false)
}

private fun pick(light: Long, dark: Long): Color = Color(if (AndoPalette.dark) dark else light)

val AndoBackground: Color get() = pick(0xFFEEEEF3, 0xFF0F0F12)
val AndoCard: Color get() = pick(0xFFFFFFFF, 0xFF1C1C21)
val AndoDivider: Color get() = pick(0xFFE4E4EA, 0xFF2A2A31)
val AndoTextPrimary: Color get() = pick(0xFF16161B, 0xFFF2F2F5)
val AndoTextSecondary: Color get() = pick(0xFF5D5D6A, 0xFFA9A9B5)
val AndoTextTertiary: Color get() = pick(0xFF9A9AA6, 0xFF6E6E7A)
val AndoSoft: Color get() = pick(0xFFF3F3F7, 0xFF26262C)

val AndoGreen = Color(0xFF18A058)
val AndoRed = Color(0xFFE0382B)
val AndoBlue = Color(0xFF2470F0)

@Composable
fun AndoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    if (AndoPalette.dark != dark) AndoPalette.dark = dark
    val scheme = if (dark) {
        darkColorScheme(
            background = AndoBackground,
            surface = AndoCard,
            surfaceVariant = AndoSoft,
            onBackground = AndoTextPrimary,
            onSurface = AndoTextPrimary,
            onSurfaceVariant = AndoTextSecondary,
            primary = Color(0xFFF08A3C),
        )
    } else {
        lightColorScheme(
            background = AndoBackground,
            surface = AndoCard,
            surfaceVariant = Color(0xFFEDEDF1),
            onBackground = AndoTextPrimary,
            onSurface = AndoTextPrimary,
            onSurfaceVariant = AndoTextSecondary,
            primary = Color(0xFFD9600B),
        )
    }
    MaterialTheme(colorScheme = scheme, typography = AndoTypography, content = content)
}

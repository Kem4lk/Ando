package com.ando.launcher.ui.theme

import androidx.compose.runtime.collectAsState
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

/**
 * Light, dark, or changing with the day (Ayarlar → Tema): light while the sun is up where you
 * are (from the weather), dark after sunset; without the weather, light from 7 to 19.
 */
enum class ThemeMode(val label: String) {
    AUTO("Gün içinde"),
    LIGHT("Açık"),
    DARK("Koyu"),
}

object ThemeStore {
    private const val PREFS = "ando_settings"
    private const val KEY = "theme_mode"
    var mode by mutableStateOf(ThemeMode.AUTO)
    /** While Görünüm edits one theme's look, that theme is shown whatever the time. */
    var previewDark by mutableStateOf<Boolean?>(null)

    fun load(context: android.content.Context) {
        val name = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString(KEY, null)
        mode = ThemeMode.values().firstOrNull { it.name == name } ?: ThemeMode.AUTO
        refresh(context)
    }

    fun set(context: android.content.Context, value: ThemeMode) {
        mode = value
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
        refresh(context)
    }

    fun isDark(context: android.content.Context): Boolean = previewDark ?: when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AUTO -> {
            val weather = runCatching { com.ando.launcher.data.WeatherStore.current(context) }.getOrNull()
            if (weather != null) {
                !weather.isDay
            } else {
                val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                h < 7 || h >= 19
            }
        }
    }

    /** Sets the palette now (also for what draws outside the screens: the strip, the wallpaper). */
    fun refresh(context: android.content.Context) {
        val dark = isDark(context)
        if (AndoPalette.dark != dark) AndoPalette.dark = dark
    }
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
    val context = androidx.compose.ui.platform.LocalContext.current
    // Checked every minute, and whenever the weather (day or night) or the choice changes.
    val weatherVersion by com.ando.launcher.data.WeatherStore.version.collectAsState()
    var minute by androidx.compose.runtime.remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            minute++
        }
    }
    val dark = androidx.compose.runtime.remember(ThemeStore.mode, ThemeStore.previewDark, weatherVersion, minute) { ThemeStore.isDark(context) }
    if (AndoPalette.dark != dark) AndoPalette.dark = dark
    // Each theme keeps its own look: turning the theme brings that look back.
    androidx.compose.runtime.LaunchedEffect(dark) { com.ando.launcher.ui.LookProfiles.switchTo(context, dark) }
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

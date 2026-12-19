package com.ando.launcher.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Where home's two sets of icons stand (Ayarlar → "İkonların yeri"): the app icons in colour (the
 * shortcut row) and the plain buttons (the top bar's two rows). Each is at the top of the page or
 * right above the dock; where both are in one place, [coloredFirst] says which is the upper one.
 */
object HomeLayout {
    enum class Place(val label: String) { TOP("Sayfanın üstünde"), DOCK("Dock'un üstünde") }

    /** The two sets. */
    enum class Rows { PLAIN, COLORED }

    private const val PREFS = "ando_settings"

    val colored = mutableStateOf(Place.TOP)
    val plain = mutableStateOf(Place.TOP)
    val coloredFirst = mutableStateOf(false)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        colored.value = Place.values().firstOrNull { it.name == p.getString("home_colored_place", null) } ?: Place.TOP
        plain.value = Place.values().firstOrNull { it.name == p.getString("home_plain_place", null) } ?: Place.TOP
        coloredFirst.value = p.getBoolean("home_colored_first", false)
    }

    fun setColored(context: Context, value: Place) {
        colored.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("home_colored_place", value.name).apply()
    }

    fun setPlain(context: Context, value: Place) {
        plain.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("home_plain_place", value.name).apply()
    }

    fun setColoredFirst(context: Context, value: Boolean) {
        coloredFirst.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("home_colored_first", value).apply()
    }

    /** The sets standing at [place], the upper one first. [hasColored]: the shortcut row has anything to show. */
    fun at(place: Place, hasColored: Boolean): List<Rows> =
        (if (coloredFirst.value) listOf(Rows.COLORED, Rows.PLAIN) else listOf(Rows.PLAIN, Rows.COLORED)).filter { rows ->
            when (rows) {
                Rows.PLAIN -> plain.value == place
                Rows.COLORED -> hasColored && colored.value == place
            }
        }
}

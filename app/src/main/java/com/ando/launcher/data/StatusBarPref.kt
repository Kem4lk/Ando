package com.ando.launcher.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * The status bar (Ayarlar → "Durum çubuğu"):
 * - [Mode.ANDO] (the default): Ando's own bar everywhere, the time at the left and the battery at
 *   the right. On home the phone's bar is hidden and Ando's drawn in its place; over other apps it
 *   is laid over the phone's, in the app's colour.
 * - [Mode.SYSTEM]: the phone's own bar shows everywhere, home's top row under it.
 * - [Mode.HIDDEN]: hidden on home, covered by the strip over apps (the app's name, time, weather).
 */
object StatusBarPref {
    enum class Mode(val label: String) { ANDO("Ando'nun"), SYSTEM("Telefonun"), HIDDEN("Gizli") }

    private const val PREFS = "ando_settings"
    private const val KEY = "status_bar_mode"

    val mode = mutableStateOf(Mode.ANDO)

    /** The phone's own bar is to show. */
    val systemShown: Boolean get() = mode.value == Mode.SYSTEM

    /** Ando draws its own bar (time and battery). */
    val own: Boolean get() = mode.value == Mode.ANDO

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        mode.value = Mode.values().firstOrNull { it.name == saved } ?: Mode.ANDO
    }

    fun set(context: Context, value: Mode) {
        mode.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
    }
}

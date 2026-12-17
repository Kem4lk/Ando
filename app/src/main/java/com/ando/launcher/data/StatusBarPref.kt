package com.ando.launcher.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Whether the phone's own status bar shows (Ayarlar → "Durum çubuğu"). On (the default): it
 * shows everywhere, home included, and home's top row sits under it; the strip over apps is not
 * laid. Off: Ando hides it on home and covers it over other apps, as before.
 */
object StatusBarPref {
    private const val PREFS = "ando_settings"
    private const val KEY = "status_bar_shown"

    val shown = mutableStateOf(true)

    fun load(context: Context) {
        shown.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        shown.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }
}

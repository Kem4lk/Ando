package com.ando.launcher.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * What home shows. By default only what waits for you: an unread message or mail, a code, a
 * mention, a request, a reminder, a missed call not yet returned, a notice with a button to act
 * on. Everything else (songs, pages, photos, likes, campaigns, things already read) stays out of
 * home but can still be found with search. "Her şeyi göster" brings the whole timeline back.
 */
object HomeFeed {
    private const val PREFS = "ando_settings"
    private const val KEY = "home_only_waiting"

    val onlyWaiting = mutableStateOf(true)

    /** "Geçmişi göster" on home: the whole timeline for now, until hidden again or home is left. */
    val peek = mutableStateOf(false)

    fun load(context: Context) {
        onlyWaiting.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        onlyWaiting.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }
}

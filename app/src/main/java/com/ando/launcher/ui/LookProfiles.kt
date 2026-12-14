package com.ando.launcher.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Two looks, one for the light theme and one for the dark (Ayarlar → Görünüm sets both): the icon
 * styles, the frames and glass, the strip, the dock. Whenever the theme turns, the look last chosen
 * for that theme comes back. The first time a theme is used it starts from the other one's look.
 */
object LookProfiles {
    private const val PREFS = "ando_settings"
    private const val ACTIVE = "look_profile_active"

    private val KEYS = listOf(
        "bar_icon_style", "bar_frame_shape", "bar_frame_fill", "bar_glass_dark", "bar_glass_opacity",
        "bottom_icon_style", "action_icon_style", "dock_match_top",
        "strip_tone", "strip_corners", "strip_radius", "strip_clock", "strip_on_home", "strip_home_size",
        "strip_strength", "strip_custom_color", "strip_ink",
    )

    private fun name(dark: Boolean) = if (dark) "dark" else "light"

    /** Puts away the look in use and brings back the one kept for [dark]. */
    fun switchTo(context: Context, dark: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val target = name(dark)
        val current = prefs.getString(ACTIVE, null)
        if (current == target) return
        val all = prefs.all
        val edit = prefs.edit()
        if (current != null) {
            KEYS.forEach { key -> copy(edit, all[key], "$key@$current") }
        }
        val kept = KEYS.any { all.containsKey("$it@$target") }
        if (kept) {
            KEYS.forEach { key -> if (all.containsKey("$key@$target")) copy(edit, all["$key@$target"], key) }
        }
        edit.putString(ACTIVE, target)
        edit.commit()
        reload(context)
    }

    private fun copy(edit: SharedPreferences.Editor, value: Any?, key: String) {
        when (value) {
            is String -> edit.putString(key, value)
            is Boolean -> edit.putBoolean(key, value)
            is Float -> edit.putFloat(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            null -> edit.remove(key)
        }
    }

    private fun reload(context: Context) {
        BarIconStyleStore.load(context)
        BarFrameStore.load(context)
        BottomIconStyleStore.load(context)
        ActionIconStyleStore.load(context)
        DockShared.load(context)
        com.ando.launcher.notifications.StripStyle.load(context)
    }
}

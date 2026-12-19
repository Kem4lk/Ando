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
        // The look over apps (Görünüm → Uygulama içi).
        "strip_tone@app", "strip_corners@app", "strip_radius@app", "strip_clock@app",
        "strip_strength@app", "strip_custom_color@app", "strip_ink@app",
        "dock_match_top@app", "bottom_icon_style@app",
        // The dock's style (Görünüm → Dock).
        "dock_frame", "dock_fill", "dock_shape", "dock_tone", "dock_opacity", "dock_middle_style", "dock_middle_color", "dock_size", "dock_pad", "dock_align",
        // The wallpaper's look (the picture itself is one for both).
        "wallpaper_opacity", "wallpaper_fade_opacity", "wallpaper_fade_height", "wallpaper_fade",
        // The moving gradient, if one is chosen: each theme keeps its own.
        "wallpaper_gradient", "wallpaper_speed", "wallpaper_grain",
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

    /** Whether a default look has been kept ([saveAsDefault]). */
    fun hasDefault(context: Context): Boolean {
        val all = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
        return KEYS.any { all.containsKey("$it@default_light") || all.containsKey("$it@default_dark") }
    }

    /** Keeps the looks now chosen, for both themes, as the default to come back to. */
    fun saveAsDefault(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = prefs.all
        val active = prefs.getString(ACTIVE, null) ?: name(com.ando.launcher.ui.theme.AndoPalette.dark)
        val other = if (active == "dark") "light" else "dark"
        val edit = prefs.edit()
        KEYS.forEach { key ->
            copy(edit, all[key], "$key@default_$active")
            // The other theme's look, or this one's when it has none of its own yet.
            copy(edit, all["$key@$other"] ?: all[key], "$key@default_$other")
        }
        edit.commit()
    }

    /** Brings back the default looks for both themes. */
    fun resetToDefault(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = prefs.all
        val active = prefs.getString(ACTIVE, null) ?: name(com.ando.launcher.ui.theme.AndoPalette.dark)
        val other = if (active == "dark") "light" else "dark"
        val edit = prefs.edit()
        KEYS.forEach { key ->
            if (all.containsKey("$key@default_$active")) copy(edit, all["$key@default_$active"], key)
            if (all.containsKey("$key@default_$other")) copy(edit, all["$key@default_$other"], "$key@$other")
        }
        edit.commit()
        reload(context)
    }

    /** Both looks as text (key=value per line), to be shared or pasted elsewhere. */
    fun export(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = prefs.all
        val active = prefs.getString(ACTIVE, null) ?: name(com.ando.launcher.ui.theme.AndoPalette.dark)
        val other = if (active == "dark") "light" else "dark"
        return buildString {
            appendLine("Agentic Launcher görünüm")
            appendLine("[$active]")
            KEYS.forEach { key -> all[key]?.let { appendLine("$key=$it") } }
            appendLine("[$other]")
            KEYS.forEach { key -> (all["$key@$other"] ?: all[key])?.let { appendLine("$key=$it") } }
        }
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
        Wallpaper.load(context)
        com.ando.launcher.notifications.StripStyle.load(context)
    }
}

package com.ando.launcher.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas

/**
 * Keeps the home-screen wallpaper the same plain colour as Ando's background (light or dark,
 * following the phone's theme), so the system's swipe-up animation shows no different picture
 * behind the home screen. The lock screen wallpaper is left alone.
 */
object WallpaperSync {
    private const val PREFS = "ando_wallpaper"
    private const val KEY_COLOR = "color"

    /** Slow (writes the wallpaper): call off the main thread. */
    fun apply(context: Context) {
        runCatching {
            // Ando's background as chosen (Ayarlar → Tema), not the phone's own light or dark.
            com.ando.launcher.ui.theme.ThemeStore.refresh(context)
            val color = android.graphics.Color.argb(
                255,
                (com.ando.launcher.ui.theme.AndoBackground.red * 255).toInt(),
                (com.ando.launcher.ui.theme.AndoBackground.green * 255).toInt(),
                (com.ando.launcher.ui.theme.AndoBackground.blue * 255).toInt(),
            )
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getInt(KEY_COLOR, 0) == color && prefs.contains(KEY_COLOR)) return
            val manager = WallpaperManager.getInstance(context)
            if (!manager.isWallpaperSupported || !manager.isSetWallpaperAllowed) return
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(color)
            manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
            prefs.edit().putInt(KEY_COLOR, color).apply()
        }
    }
}

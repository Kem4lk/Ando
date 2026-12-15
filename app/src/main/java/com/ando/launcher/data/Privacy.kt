package com.ando.launcher.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.ando.launcher.BuildConfig

/**
 * What may leave the phone. Ando has no server of its own and collects nothing; the only things
 * that ever go out are Ando's own look-ups (the weather, a site's icon and name, an Instagram
 * profile's picture, a video to play, a new version) and, when asked by voice, a request handed
 * to the AI app. "Tamamen cihazda" stops all of them; the Play version cannot go out at all (it
 * has no internet permission), so for it the switch is always on.
 */
object Privacy {
    private const val PREFS = "ando_settings"
    private const val KEY = "on_device_only"

    /** The Play version: no internet, no screen reading, no SMS or call log. */
    val playBuild: Boolean get() = BuildConfig.PLAY

    /** "Tamamen cihazda", as shown in Ayarlar. */
    val onDeviceOnly = mutableStateOf(BuildConfig.PLAY)

    @Volatile
    private var offline = BuildConfig.PLAY

    fun load(context: Context) {
        val on = BuildConfig.PLAY ||
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        offline = on
        onDeviceOnly.value = on
    }

    fun set(context: Context, value: Boolean) {
        if (BuildConfig.PLAY) return
        offline = value
        onDeviceOnly.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }

    /** Whether Ando may look anything up over the network itself. */
    fun networkAllowed(): Boolean = !offline

    /** Whether what was said may be handed to the AI app as a new chat. */
    fun handoffAllowed(): Boolean = !offline
}

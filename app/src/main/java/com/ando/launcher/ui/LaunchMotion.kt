package com.ando.launcher.ui

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import java.lang.ref.WeakReference

/**
 * The little motions between home and the apps: an app grows out of the spot you touched, home
 * sinks back a touch as it goes, and when you come back home settles into place with a soft spring.
 */
object LaunchMotion {
    private var activity: WeakReference<Activity>? = null
    private var touchX = -1f
    private var touchY = -1f

    /** True from the moment home opens something until it is out of sight. */
    val leaving = mutableStateOf(false)

    /** Goes up each time home comes back into view; the home screen springs in on each change. */
    val arrivals = mutableIntStateOf(0)

    fun attach(home: Activity) { activity = WeakReference(home) }

    /** Where the finger last touched home, in screen pixels. */
    fun touch(x: Float, y: Float) { touchX = x; touchY = y }

    fun arrived() { leaving.value = false; arrivals.intValue++ }

    fun gone() { leaving.value = false }

    /** Grows the next screen out of the last touch (or the middle of home if there was none). */
    fun options(): ActivityOptions? {
        val home = activity?.get()?.takeIf { !it.isFinishing } ?: return null
        val view = home.window?.decorView ?: return null
        if (view.width == 0) return null
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val size = (64 * view.resources.displayMetrics.density).toInt()
        val x = (if (touchX >= 0) touchX - loc[0] else view.width / 2f).toInt() - size / 2
        val y = (if (touchY >= 0) touchY - loc[1] else view.height / 2f).toInt() - size / 2
        return runCatching { ActivityOptions.makeScaleUpAnimation(view, x, y, size, size) }.getOrNull()
    }

    fun start(fallback: Context, intent: Intent, extra: Bundle? = null) {
        // Remembered, so a category button shows the app of its kind opened last even without usage access.
        val pkg = intent.`package` ?: intent.component?.packageName ?: runCatching {
            fallback.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        com.ando.launcher.data.LastUse.record(fallback, pkg)
        val home = activity?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
        val opts = options()?.toBundle()?.also { if (extra != null) it.putAll(extra) } ?: extra
        if (home != null && home.hasWindowFocus()) {
            home.startActivity(intent, opts)
            leaving.value = true
        } else {
            fallback.startActivity(intent, opts)
        }
    }

    /** Fires a notification's link with the same growing motion. */
    fun send(pending: PendingIntent): Boolean = runCatching {
        val home = activity?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
        // A notification's link opens the app that posted it.
        home?.let { com.ando.launcher.data.LastUse.record(it, pending.creatorPackage) }
        val opts = (options() ?: if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic() else null)
        if (Build.VERSION.SDK_INT >= 34) {
            opts?.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
        if (home != null && opts != null) {
            val focused = home.hasWindowFocus()
            pending.send(home, 0, null, null, null, null, opts.toBundle())
            if (focused) leaving.value = true
        } else {
            pending.send()
        }
    }.isSuccess

    /** A context whose every startActivity grows out of the touch. */
    fun wrap(base: Context): Context = object : ContextWrapper(base) {
        override fun startActivity(intent: Intent) = start(base, intent)
        override fun startActivity(intent: Intent, options: Bundle?) = start(base, intent, options)
    }
}

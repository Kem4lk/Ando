package com.ando.launcher.notifications

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import java.lang.ref.WeakReference

/**
 * A picture of the home screen as it is right now. While a message is being sent inside an AI
 * app, this picture is laid over the screen so the app working underneath is never seen.
 */
object HomeSnapshot {
    private var window: WeakReference<Window>? = null

    fun attach(window: Window) {
        this.window = WeakReference(window)
    }

    /** Calls [done] on the main thread with the picture, or null when it cannot be taken. */
    fun capture(done: (Bitmap?) -> Unit) {
        val w = window?.get()
        val view = w?.peekDecorView()
        if (w == null || view == null || view.width <= 0 || view.height <= 0) {
            done(null)
            return
        }
        runCatching {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(w, bitmap, { result -> done(if (result == PixelCopy.SUCCESS) bitmap else null) }, Handler(Looper.getMainLooper()))
        }.onFailure { done(null) }
    }
}

package com.ando.launcher.notifications

import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.Build

/**
 * Fires a notification's own link. From Android 14 the sender has to say out loud that the
 * link may open a screen; without that `send()` reports success and nothing opens.
 */
fun PendingIntent.launch(): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 34) {
        val options = ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        send(options.toBundle())
    } else {
        send()
    }
}.isSuccess

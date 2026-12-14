package com.ando.launcher.notifications

import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.Build

/**
 * Fires a notification's own link. From Android 14 the sender has to say out loud that the
 * link may open a screen; without that `send()` reports success and nothing opens.
 */
/** Fires a button that works in the background, never letting it open a screen. */
fun PendingIntent.fireQuietly(): Boolean = runCatching { send() }.isSuccess

/** What a background button did, by its label ("Okundu olarak işaretle" → "Okundu"); null when it opens something. */
fun quietDoneLabel(label: String): String? {
    val l = label.lowercase(java.util.Locale("tr"))
    return when {
        Regex("okundu|okunmuş|read").containsMatchIn(l) -> "Okundu"
        Regex("arşiv|archive").containsMatchIn(l) -> "Arşivlendi"
        Regex("^sil|delete|çöp|trash").containsMatchIn(l) -> "Silindi"
        Regex("sessiz|mute").containsMatchIn(l) -> "Sessize alındı"
        Regex("beğen|like|❤|👍").containsMatchIn(l) -> "Beğenildi"
        Regex("ertele|snooze|sonra hatırlat").containsMatchIn(l) -> "Ertelendi"
        Regex("spam").containsMatchIn(l) -> "Spam'e taşındı"
        Regex("^tamam").containsMatchIn(l) -> "Tamam"
        else -> null
    }
}

/** "İlgilenmiyorum", "Gösterme", "Kapat"…: buttons that say the card is not wanted. */
fun isDismissLabel(label: String): Boolean = Regex(
    "ilgilenm|not interested|gösterme|don.?t show|gizle|hide|kaldır|remove|yoksay|ignore|dismiss|kapat|şimdi değil|not now|hayır|no thanks",
).containsMatchIn(label.lowercase(java.util.Locale("tr")))

fun PendingIntent.launch(): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 34) {
        val options = ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        send(options.toBundle())
    } else {
        send()
    }
}.isSuccess

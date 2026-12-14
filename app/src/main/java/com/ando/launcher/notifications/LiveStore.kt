package com.ando.launcher.notifications

import android.app.PendingIntent
import android.media.session.MediaController
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** One ongoing ("live") notification: navigation, a delivery, a timer, a call, a download... */
data class LiveNotification(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val category: String?,
    val progress: Int,
    val progressMax: Int,
    val indeterminate: Boolean,
    /** Wall-clock base of the notification's chronometer, when it shows one. */
    val chronometerBase: Long?,
    val countDown: Boolean,
    val buttons: List<NotificationButton>,
    val contentIntent: PendingIntent?,
    val largeIcon: ImageBitmap?,
    val postTime: Long,
    /** When this live notification was first seen (it keeps being re-posted as it updates). */
    val since: Long = postTime,
)

/** In-memory only: live notifications exist exactly as long as the system shows them. */
object LiveStore {
    private val _items = MutableStateFlow<List<LiveNotification>>(emptyList())
    val items: StateFlow<List<LiveNotification>> = _items

    fun put(item: LiveNotification) {
        _items.update { list ->
            val previous = list.firstOrNull { it.key == item.key }
            val merged = if (previous != null) item.copy(since = minOf(previous.since, item.since)) else item
            (list.filterNot { it.key == item.key } + merged).sortedByDescending { it.postTime }
        }
    }

    fun remove(key: String) {
        _items.update { list -> list.filterNot { it.key == key } }
    }

    fun clear() {
        _items.value = emptyList()
    }
}

/** What is playing right now, with the controller needed to pause/skip without opening the app. */
data class NowPlaying(
    val packageName: String,
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    /** SystemClock.elapsedRealtime() at which [positionMs] was true. */
    val positionAt: Long,
    val controller: MediaController,
)

object NowPlayingStore {
    val current = MutableStateFlow<NowPlaying?>(null)
}

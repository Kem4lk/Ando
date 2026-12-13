package com.ando.launcher.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

/** One real, timestamped piece of activity — a message, a photo, a call, a file, a track.
 *  Every item stands on its own; the feed is one flat list across every app, sorted by
 *  [timestampMillis] descending, like a single unified history. */
data class TimelineEntry(
    val key: String,
    val appName: String,
    @DrawableRes val appIcon: Int?,
    val appIconBitmap: ImageBitmap?,
    val accent: Color,
    val title: String,
    val subtitle: String,
    val meta: String,
    val timestampMillis: Long,
    val thumbBitmap: ImageBitmap? = null,
    val onClick: (() -> Unit)? = null,
)

/** A pinned quick-action chip (Camera's shutter, Calendar's add-event, ...) shown above the
 *  feed — things you do, not things that already happened, so they don't belong in the history. */
data class QuickAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    /** Set when the action needs a permission that isn't granted yet — tapping should request
     *  it instead of running [onClick]. */
    val missingPermission: String? = null,
    val onClick: () -> Unit,
)

/** One small live stat (battery, storage, network, app version) in the pinned status strip. */
data class DeviceStat(
    val title: String,
    val value: String,
    val onClick: (() -> Unit)? = null,
)

/** One contact's avatar in a "most talked to" strip, built from locally accumulated notification history. */
data class ContactAvatar(
    val name: String,
    val avatar: ImageBitmap?,
    val count: Int,
    val onClick: () -> Unit,
)

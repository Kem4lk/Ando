package com.ando.launcher.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap
import com.ando.launcher.data.AppCatalog
import com.ando.launcher.util.toImageBitmap

/**
 * Feeds three things, all of which stay on the device:
 *  - the history feed: title/text of notifications from the tracked apps
 *    (see [AppCatalog.trackedNotificationPackages]), plus their inline-reply action and buttons
 *    so the launcher can answer or act without opening the app;
 *  - live cards: ongoing notifications from any app (navigation, deliveries, timers, calls...);
 *  - now playing + a real "recently played" history, from active media sessions.
 */
class AndoNotificationListenerService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private val trackedControllers = mutableMapOf<String, MediaController>()
    private val controllerCallbacks = mutableMapOf<MediaController, MediaController.Callback>()

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers -> updateControllers(controllers.orEmpty()) }

    override fun onListenerConnected() {
        com.ando.launcher.data.Privacy.load(applicationContext)
        super.onListenerConnected()
        NotificationStore.loadFromDisk(applicationContext)
        MediaHistoryStore.loadFromDisk(applicationContext)
        LiveStore.clear()
        runCatching { activeNotifications?.forEach { handle(it) } }

        runCatching {
            val manager = getSystemService(MediaSessionManager::class.java)
            mediaSessionManager = manager
            val component = ComponentName(this, AndoNotificationListenerService::class.java)
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            updateControllers(manager.getActiveSessions(component))
        }
    }

    override fun onListenerDisconnected() {
        cleanupControllers()
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        LiveStore.clear()
        NowPlayingStore.current.value = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching { handle(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        LiveStore.remove(sbn.key)
        NotificationStore.markDismissed(sbn.packageName, sbn.key)
    }

    private fun handle(sbn: StatusBarNotification) {
        // The listener is alive even when the home screen is not; any notification is a chance to look for an update.
        com.ando.launcher.update.Updater.check(applicationContext)
        val notification = sbn.notification
        // A WhatsApp call (ringing or ongoing): remembered, so the phone button can show WhatsApp
        // when that was the last call.
        if (notification.category == Notification.CATEGORY_CALL && sbn.packageName in WHATSAPP_PACKAGES) {
            getSharedPreferences("ando_settings", MODE_PRIVATE).edit().putLong("last_whatsapp_call", System.currentTimeMillis()).apply()
        }
        val flags = notification.flags
        // "3 new messages from 2 chats" summaries duplicate the per-chat notifications.
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        // Weather apps keep their forecast as a standing notification: that is a card, not a live activity.
        val weather = sbn.packageName.lowercase().let { p -> "weather" in p || "hava" in p || "meteo" in p || p == "com.sec.android.daemonapp" }
        if (flags and Notification.FLAG_ONGOING_EVENT != 0 && !weather) {
            handleLive(sbn, title, text)
            return
        }

        val packageName = sbn.packageName
        if (title.isBlank() && text.isBlank()) return

        // The long form of the text: the expanded text, or an inbox-style list of lines.
        val longText = listOf(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty(),
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") { it.toString() }.orEmpty(),
        ).map { it.trim() }.maxByOrNull { it.length }.orEmpty()
        val conversation = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.takeIf { it.isNotBlank() }
        if (packageName != applicationContext.packageName) {
            // Everything goes into the search-only archive, with the long form of the text when there is one.
            val bigText = longText
            NotificationArchive.record(
                applicationContext,
                ArchivedNotification(
                    packageName = packageName,
                    title = title,
                    text = if (bigText.length > text.length) bigText else text,
                    conversation = conversation,
                    whenMillis = sbn.postTime,
                    intent = notification.contentIntent,
                ),
            )
        }
        // Every app's notifications reach the feed; for apps Ando knows nothing special about,
        // the system's own chatter and silent (minimum-importance) ones are left out.
        if (packageName == applicationContext.packageName) return
        val known = packageName in AppCatalog.trackedNotificationPackages
        if (!known && (packageName in SYSTEM_NOISE_PACKAGES || isMinImportance(sbn))) return
        // The app's kind of notification, by name, for the card's menu (Mesajlar, Promosyonlar…).
        // The phone's own smart replies for it (Android 10+, made on the phone), when it offers some.
        val systemReplies = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching {
            val ranking = Ranking()
            if (currentRanking.getRanking(sbn.key, ranking)) {
                ranking.channel?.let { ch -> NotificationPrefs.noteChannel(applicationContext, packageName, ch.id, ch.name?.toString()?.ifBlank { null } ?: ch.id) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ranking.smartReplies.orEmpty().mapNotNullTo(systemReplies) { it?.toString()?.trim()?.takeIf { r -> r.isNotEmpty() } }
                }
            }
        }

        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?.takeIf { it.isNotBlank() }
        val isGroup = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        } else {
            conversationTitle != null
        }

        val allActions = notification.actions?.toList().orEmpty()
        val replyAction = allActions.firstOrNull { it.hasFreeFormInput() }
            ?: runCatching { Notification.WearableExtender(notification).actions.firstOrNull { it.hasFreeFormInput() } }.getOrNull()

        val avatar = largeIconOf(notification, 96)
        // Kept on disk too, so a card (a new follower, a like) still shows the person after a restart.
        if (avatar != null) NotificationPictures.saveAvatar(applicationContext, packageName, sbn.postTime, avatar.asAndroidBitmap())
        // The big picture (a liked post, a shared photo), kept a sensible size and on disk.
        val pictureBitmap = pictureOf(notification)
        if (pictureBitmap != null) NotificationPictures.save(applicationContext, packageName, sbn.postTime, pictureBitmap)
        // One-to-one chats carry the person's profile picture; keep it for the contacts strip.
        if (known && avatar != null && !isGroup && title.isNotBlank()) {
            com.ando.launcher.data.AvatarCache.save(applicationContext, title, avatar)
        }
        // A chat's messages as the app lists them (MessagingStyle): who said what, in order.
        val messages = runCatching {
            val style = androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            val self = style?.user?.name?.toString()
            style?.messages.orEmpty().mapNotNull { m ->
                val body = m.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val who = m.person?.name?.toString()?.takeIf { it.isNotBlank() }
                val mine = m.person == null || (who != null && who == self)
                com.ando.launcher.model.ChatLine(if (mine) null else who, body, m.timestamp, fromMe = mine)
            }
        }.getOrDefault(emptyList())
        NotificationStore.record(
            applicationContext,
            packageName,
            CapturedNotification(
                title = title,
                text = text,
                whenMillis = sbn.postTime,
                conversationTitle = conversationTitle,
                isGroup = isGroup,
                contentIntent = notification.contentIntent,
                avatar = avatar,
                key = sbn.key,
                replyAction = replyAction,
                actions = allActions.toButtons(),
                shortcutId = notification.shortcutId?.takeIf { it.isNotBlank() },
                isMessage = notification.category == Notification.CATEGORY_MESSAGE ||
                    extras.containsKey(Notification.EXTRA_MESSAGES) ||
                    extras.getString(Notification.EXTRA_TEMPLATE) == "android.app.Notification\$MessagingStyle",
                picture = pictureBitmap?.asImageBitmap(),
                channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) notification.channelId else null,
                subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() },
                category = sbn.notification.category,
                messages = messages,
                bigText = longText.takeIf { it.length > text.length },
                smartReplies = (systemReplies + replyAction?.remoteInputs.orEmpty().flatMap { ri -> ri.choices.orEmpty().map { it.toString() } })
                    .map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(5),
            ),
        )
    }

    private fun Notification.Action.hasFreeFormInput(): Boolean =
        actionIntent != null && remoteInputs?.any { it.allowFreeFormInput } == true

    private fun List<Notification.Action>.toButtons(): List<NotificationButton> =
        filter { it.remoteInputs.isNullOrEmpty() && it.actionIntent != null && !it.title.isNullOrBlank() }
            .take(3)
            .map { NotificationButton(it.title.toString(), it.actionIntent) }

    /** The notification's big picture (BigPictureStyle), scaled to at most 720px across. */
    private fun pictureOf(notification: Notification): android.graphics.Bitmap? = runCatching {
        val extras = notification.extras
        @Suppress("DEPRECATION")
        val raw: android.graphics.Bitmap? = (extras.getParcelable(Notification.EXTRA_PICTURE) as? android.graphics.Bitmap)
            ?: if (Build.VERSION.SDK_INT >= 31) {
                (extras.getParcelable(Notification.EXTRA_PICTURE_ICON) as? android.graphics.drawable.Icon)
                    ?.loadDrawable(applicationContext)
                    ?.toBitmap()
            } else null
        raw?.let { b ->
            if (b.width <= 720) b.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            else android.graphics.Bitmap.createScaledBitmap(b, 720, (b.height * 720f / b.width).toInt().coerceAtLeast(1), true)
        }
    }.getOrNull()

    private fun largeIconOf(notification: Notification, sizePx: Int): ImageBitmap? = runCatching {
        notification.getLargeIcon()?.loadDrawable(applicationContext)?.toImageBitmap(sizePx)
    }.getOrNull()

    // ---- live (ongoing) notifications ----

    private fun handleLive(sbn: StatusBarNotification, title: String, text: String) {
        val packageName = sbn.packageName
        if (packageName == applicationContext.packageName || packageName in IGNORED_LIVE_PACKAGES) return
        val notification = sbn.notification
        val extras = notification.extras
        // Music gets its own "now playing" card with real transport controls.
        if (notification.category == Notification.CATEGORY_TRANSPORT || extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        if (title.isBlank() && text.isBlank()) return

        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val showChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val buttons = notification.actions?.toList().orEmpty().toButtons()

        // Skip silent "X is running in the background" service notices: keep only notifications
        // that are about something happening (known category, progress, a running clock, buttons).
        val meaningful = notification.category in LIVE_CATEGORIES || progressMax > 0 || indeterminate ||
            showChronometer || buttons.isNotEmpty()
        if (!meaningful || isMinImportance(sbn)) {
            LiveStore.remove(sbn.key)
            return
        }

        LiveStore.put(
            LiveNotification(
                key = sbn.key,
                packageName = packageName,
                title = title,
                text = text,
                category = notification.category,
                progress = extras.getInt(Notification.EXTRA_PROGRESS, 0),
                progressMax = progressMax,
                indeterminate = indeterminate,
                chronometerBase = if (showChronometer && notification.`when` > 0) notification.`when` else null,
                countDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false),
                buttons = buttons,
                contentIntent = notification.contentIntent,
                largeIcon = largeIconOf(notification, 128),
                postTime = sbn.postTime,
            ),
        )
    }

    private fun isMinImportance(sbn: StatusBarNotification): Boolean = runCatching {
        val ranking = Ranking()
        currentRanking.getRanking(sbn.key, ranking) && ranking.importance <= NotificationManager.IMPORTANCE_MIN
    }.getOrDefault(false)

    // ---- media sessions: now playing + real play history ----

    private fun updateControllers(controllers: List<MediaController>) {
        val stillActive = controllers.map { it.packageName }.toSet()
        trackedControllers.entries.removeAll { (packageName, controller) ->
            if (packageName !in stillActive) {
                controllerCallbacks.remove(controller)?.let { runCatching { controller.unregisterCallback(it) } }
                true
            } else {
                false
            }
        }

        controllers.forEach { controller ->
            if (trackedControllers[controller.packageName]?.sessionToken == controller.sessionToken) return@forEach
            trackedControllers[controller.packageName]?.let { old ->
                controllerCallbacks.remove(old)?.let { runCatching { old.unregisterCallback(it) } }
            }
            trackedControllers[controller.packageName] = controller

            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    recordTrack(controller.packageName, metadata)
                    publishNowPlaying()
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    publishNowPlaying()
                }

                override fun onSessionDestroyed() {
                    trackedControllers.remove(controller.packageName)
                    controllerCallbacks.remove(controller)
                    publishNowPlaying()
                }
            }
            runCatching { controller.registerCallback(callback) }
            controllerCallbacks[controller] = callback
            recordTrack(controller.packageName, controller.metadata)
        }
        publishNowPlaying()
    }

    /** A video's thumbnail as it is (16:9), [widthPx] wide. */
    private fun thumbnailOf(metadata: MediaMetadata, widthPx: Int): ImageBitmap? = runCatching {
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        bitmap?.let {
            val height = (it.height * widthPx.toFloat() / it.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(it, widthPx, height, true).asImageBitmap()
        }
    }.getOrNull()

    private fun artOf(metadata: MediaMetadata, sizePx: Int): ImageBitmap? = runCatching {
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        // Square, cut from the middle: a video's 16:9 thumbnail is cropped, not squashed.
        bitmap?.let {
            val side = minOf(it.width, it.height)
            val square = Bitmap.createBitmap(it, (it.width - side) / 2, (it.height - side) / 2, side, side)
            Bitmap.createScaledBitmap(square, sizePx, sizePx, true).asImageBitmap()
        }
    }.getOrNull()

    private fun artistOf(metadata: MediaMetadata): String =
        metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""

    private fun recordTrack(packageName: String, metadata: MediaMetadata?) {
        if (packageName !in AppCatalog.trackedMediaPackages || metadata == null) return
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: return
        MediaHistoryStore.record(
            applicationContext, packageName, title, artistOf(metadata), System.currentTimeMillis(),
            if (packageName == "com.google.android.youtube") thumbnailOf(metadata, 480) else artOf(metadata, 192),
        )
    }

    /** Prefers whatever is actually playing; otherwise the most recent paused session. */
    private fun publishNowPlaying() {
        val candidates = trackedControllers.values.mapNotNull { controller ->
            val metadata = runCatching { controller.metadata }.getOrNull() ?: return@mapNotNull null
            val state = runCatching { controller.playbackState }.getOrNull() ?: return@mapNotNull null
            val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val active = state.state == PlaybackState.STATE_PLAYING || state.state == PlaybackState.STATE_BUFFERING
            if (!active && state.state != PlaybackState.STATE_PAUSED) return@mapNotNull null
            NowPlaying(
                packageName = controller.packageName,
                title = title,
                artist = artistOf(metadata),
                art = artOf(metadata, 256),
                isPlaying = active,
                positionMs = state.position.coerceAtLeast(0),
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
                positionAt = state.lastPositionUpdateTime,
                controller = controller,
            )
        }
        NowPlayingStore.current.value = candidates.firstOrNull { it.isPlaying } ?: candidates.firstOrNull()
    }

    private fun cleanupControllers() {
        controllerCallbacks.forEach { (controller, callback) -> runCatching { controller.unregisterCallback(callback) } }
        controllerCallbacks.clear()
        trackedControllers.clear()
    }

    private companion object {
        val IGNORED_LIVE_PACKAGES = setOf("android", "com.android.systemui")
        val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
        val LIVE_CATEGORIES = setOf(
            Notification.CATEGORY_NAVIGATION,
            Notification.CATEGORY_CALL,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_ALARM,
            "stopwatch",
            "workout",
            "location_sharing",
        )
    }
}

/** System packages whose notifications are status chatter, not something to read later. */
private val SYSTEM_NOISE_PACKAGES = setOf("android", "com.android.systemui", "com.android.providers.downloads")

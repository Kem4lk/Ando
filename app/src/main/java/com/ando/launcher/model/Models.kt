package com.ando.launcher.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

/** One real, timestamped piece of activity. Every item stands on its own; the feed is one
 *  flat list across every app, sorted by [timestampMillis] descending. [content] decides how
 *  the item is drawn — each kind (and sub-kind) has its own layout. */
data class TimelineEntry(
    val key: String,
    val appName: String,
    @DrawableRes val appIcon: Int?,
    val appIconBitmap: ImageBitmap?,
    val accent: Color,
    val meta: String,
    val timestampMillis: Long,
    val content: EntryContent,
    val onClick: (() -> Unit)? = null,
    /** Set when the item can be answered right from its card (voice or typed). */
    val reply: ReplySpec? = null,
    /** The source notification's own buttons (Mark as read, Archive, ...). */
    val actions: List<EntryAction> = emptyList(),
    val onShare: (() -> Unit)? = null,
    /** Your own answers to this item (e.g. SMS you sent after it), shown inside its card. */
    val ownReplies: List<String> = emptyList(),
    /** The app (and kind of notification) it came from, when it is a notification: its card can quiet them. */
    val source: NotificationSource? = null,
    /** It waits for you: something to answer, read, enter or call back (home shows only these by default). */
    val waiting: Boolean = false,
)

/** Where a notification card came from: the app and the notification's channel (its kind). */
data class NotificationSource(val packageName: String, val channelId: String?, val kindId: String? = null)

data class ReplySpec(
    val placeholder: String,
    val chips: List<String>,
    /** Shown under the sent bubble, e.g. "WhatsApp ile gönderildi". */
    val sentLabel: String,
    /** Returns false when the message could not be handed off. */
    val send: (String) -> Boolean,
)

/** A notification's own button. [done] is set for buttons that work in the background
 * ("Okundu olarak işaretle", "Arşivle"…): they never open the app, and say what they did. */
data class EntryAction(
    val label: String,
    val done: String? = null,
    /** "İlgilenmiyorum" and the like: the card goes away (puff) as the button works. */
    val dismiss: Boolean = false,
    /** Shown as a round icon button instead of a labelled pill (the label is kept for screen readers). */
    val icon: ImageVector? = null,
    /** Offered in the card's notification menu (the "rahatsız etme" button) instead of as a button. */
    val inMenu: Boolean = false,
    val onClick: () -> Unit,
)

/** One row of the permission centre. [id] is a runtime permission name or one of the sentinels. */
data class PermissionItem(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val granted: Boolean,
)

enum class CallKind { INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, OTHER }

enum class FileCategory { PDF, IMAGE, VIDEO, AUDIO, ARCHIVE, DOCUMENT, SPREADSHEET, PRESENTATION, APK, OTHER }

sealed interface EntryContent {
    /** WhatsApp / Telegram message; [groupName] set for group chats. */
    /**
     * A conversation waiting for you: [sender] is the chat's name (the person, or the group),
     * [messages] what is unread in it, oldest first, [unread] how many.
     */
    data class Chat(
        val sender: String,
        val text: String,
        val avatar: ImageBitmap?,
        val groupName: String?,
        val messages: List<ChatLine> = emptyList(),
        val unread: Int = 0,
    ) : EntryContent

    /** SMS; [otpCode] set when the body looks like a verification code. */
    data class Sms(val sender: String, val text: String, val outgoing: Boolean, val otpCode: String?) : EntryContent

    /** A ChatGPT / Claude / Gemini notification (usually a finished reply). */
    data class AiChat(val title: String, val text: String) : EntryContent

    /** A conversation seen on screen in an AI app: its title, where it stands and what it is about. */
    data class AiConversation(
        val title: String,
        val status: String,
        /** A reply is being written right now. */
        val live: Boolean,
        val summary: String,
        val draft: String,
        val hasArtifacts: Boolean = false,
    ) : EntryContent

    /** A real usage session of an AI app, from UsageStatsManager. */
    data class AiUsage(val startMillis: Long, val endMillis: Long) : EntryContent

    data class Email(val sender: String, val subject: String) : EntryContent

    data class Photo(
        val image: ImageBitmap?,
        val name: String,
        val album: String,
        val isScreenshot: Boolean,
        val isVideo: Boolean = false,
        val durationMillis: Long = 0,
    ) : EntryContent

    /** Photos, screenshots and videos taken one after another (nothing else between them): one card. */
    data class Gallery(val members: List<TimelineEntry>) : EntryContent

    data class Call(val name: String, val kind: CallKind, val durationSeconds: Long) : EntryContent

    data class FileItem(val name: String, val sizeLabel: String, val extension: String, val category: FileCategory) : EntryContent

    /** An app that was open from [startMillis] to [endMillis], with nothing else known about it. */
    data class AppOpened(val startMillis: Long, val endMillis: Long, val page: String? = null) : EntryContent
    /** A song, or with [video] a video (YouTube): shown with its wide thumbnail. */
    data class Track(val title: String, val artist: String, val art: ImageBitmap?, val video: Boolean = false) : EntryContent

    /** A web page: its title (as on a browser tab), a line under it, and the site's favicon. */
    data class Web(val title: String, val text: String, val icon: ImageBitmap? = null) : EntryContent

    data class Place(val title: String, val text: String) : EntryContent

    /** X / Reddit post-style notification. */
    /** [picture]: the post the notification is about (a liked photo), when the app sent one. */
    data class Social(
        val author: String,
        val text: String,
        val avatar: ImageBitmap?,
        val picture: ImageBitmap? = null,
        /** A new follower: their name and counts ("Ad Soyad · 1.204 takipçi"), and their bio. */
        val details: String? = null,
        val bio: String? = null,
    ) : EntryContent

    /** Any other notification; [weather] when it comes from a weather app (shown with the temperature at the right). */
    data class Generic(val title: String, val text: String, val weather: Boolean = false, val temperature: Int? = null) : EntryContent
}

/** A pinned quick action (camera shutter, add event, ...) shown above the feed. */
data class QuickAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    /** Set when the action needs a permission that isn't granted yet — tapping should request
     *  it instead of running [onClick]. */
    val missingPermission: String? = null,
    /** The icon of the app this action opens, for the "Uygulama" icon set. */
    val appIcon: ImageBitmap? = null,
    /** A category button (maps, mail, video...): it shows and opens the app of that kind used last. */
    val appPicked: Boolean = false,
    /** A long press, where the button has one (Dosyalar: choose the app again). */
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

/**
 * Something to do next, offered while home has no cards: go back to a conversation, play the
 * song left off, open the app usually opened at this hour, write to someone.
 */
data class Suggestion(
    val key: String,
    /** What it is: the conversation, the song, the page, the app or the person. */
    val title: String,
    /** Where and why: "Claude · sohbete devam et". */
    val detail: String,
    val appName: String,
    val icon: ImageBitmap?,
    @DrawableRes val iconRes: Int?,
    val accent: Color,
    /** A person's picture: drawn round. */
    val round: Boolean = false,
    val onClick: () -> Unit,
)

/** One contact's avatar in a "most talked to" strip, built from locally accumulated notification history. */
data class ContactAvatar(
    val name: String,
    val avatar: ImageBitmap?,
    val count: Int,
    /** Where the picture came from, or why there is none (shown on a long press). */
    val pictureSource: String = "",
    val onClick: () -> Unit,
)

/**
 * Folds every run of photos, screenshots and videos that sit next to each other on the feed
 * (nothing from another app between them) into one [EntryContent.Gallery] card. [entries] is newest first.
 */
fun groupMedia(entries: List<TimelineEntry>): List<TimelineEntry> {
    val out = ArrayList<TimelineEntry>(entries.size)
    var i = 0
    while (i < entries.size) {
        val first = entries[i]
        if (first.content !is EntryContent.Photo) {
            out += first
            i++
            continue
        }
        var j = i
        while (j < entries.size && entries[j].content is EntryContent.Photo) j++
        val run = entries.subList(i, j).toList()
        if (run.size == 1) {
            out += first
        } else {
            val media = run.map { it.content as EntryContent.Photo }
            val name = when {
                media.all { it.isScreenshot } -> "Ekran görüntüleri"
                media.all { it.isVideo } -> "Videolar"
                else -> "Fotoğraflar"
            }
            out += first.copy(
                key = "gallery-" + run.last().key,
                appName = name,
                content = EntryContent.Gallery(run),
                onClick = null,
                onShare = null,
            )
        }
        i = j
    }
    return out
}

/** One message in a chat card: who wrote it (null for a one-to-one chat's other person, or you), what, when. */
data class ChatLine(val sender: String?, val text: String, val atMillis: Long, val fromMe: Boolean = false)

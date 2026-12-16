package com.ando.launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

data class CapturedNotification(
    val title: String,
    val text: String,
    val whenMillis: Long,
    /** Group-chat name (WhatsApp/Telegram groups), when the notification carried one. */
    val conversationTitle: String? = null,
    val isGroup: Boolean = false,
    /** Tapping through to the exact chat/screen the notification pointed at, and the sender's
     *  avatar if the notification carried one — only ever set for notifications captured live
     *  in this process, never restored from disk. */
    val contentIntent: PendingIntent? = null,
    val avatar: ImageBitmap? = null,
    /** System key of the live notification, while it is still showing. */
    val key: String? = null,
    /** The notification's own inline "Reply" action — lets us answer without opening the app.
     *  Only usable while the notification is still showing. */
    val replyAction: Notification.Action? = null,
    /** The notification's other buttons (Mark as read, Archive, ...). */
    val actions: List<NotificationButton> = emptyList(),
    /** The app's conversation shortcut (a chat, a thread); unlike [contentIntent] it survives restarts. */
    val shortcutId: String? = null,
    /** A message from a person (Instagram DM, Messenger, Signal, ...), not an app notice. */
    val isMessage: Boolean = false,
    /** The picture the notification shows big (the liked post, a shared photo...), if any. */
    val picture: ImageBitmap? = null,
    /** The app's kind of notification it was posted as (its channel). */
    val channelId: String? = null,
    /** The small line in the notification's header: for Instagram, which of your accounts it is for. */
    val subText: String? = null,
    /** The notification's category as the app posted it (Notification.CATEGORY_*), if any. */
    val category: String? = null,
    /** A chat's messages as the app lists them in the notification (unread ones), oldest first. */
    val messages: List<com.ando.launcher.model.ChatLine> = emptyList(),
    /** The notification's long text (a mail's first lines), when longer than [text]. */
    val bigText: String? = null,
    /** Replies offered with the notification: the phone's own smart replies and the app's choices. */
    val smartReplies: List<String> = emptyList(),
)

/**
 * Notification pictures kept on the phone (app cache), so a card still shows its photo after the
 * app restarts. Named by app and time; the oldest are dropped beyond a few dozen.
 */
object NotificationPictures {
    private fun dir(context: Context) = java.io.File(context.cacheDir, "notification_pictures").apply { mkdirs() }
    private fun file(context: Context, pkg: String, whenMillis: Long) = java.io.File(dir(context), "${pkg}_$whenMillis.jpg")

    fun save(context: Context, pkg: String, whenMillis: Long, bitmap: android.graphics.Bitmap) {
        runCatching {
            file(context, pkg, whenMillis).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
            dir(context).listFiles()?.sortedByDescending { it.lastModified() }?.drop(160)?.forEach { it.delete() }
        }
    }

    private val memory = android.util.LruCache<String, ImageBitmap>(24)

    /** The sender's picture (the notification's large icon), kept so it is still there after a restart. */
    fun saveAvatar(context: Context, pkg: String, whenMillis: Long, bitmap: android.graphics.Bitmap) {
        runCatching {
            java.io.File(dir(context), "${pkg}_${whenMillis}_avatar.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            dir(context).listFiles()?.sortedByDescending { it.lastModified() }?.drop(160)?.forEach { it.delete() }
        }
    }

    fun loadAvatar(context: Context, pkg: String, whenMillis: Long): ImageBitmap? = runCatching {
        val f = java.io.File(dir(context), "${pkg}_${whenMillis}_avatar.png")
        memory.get(f.name) ?: if (!f.exists()) null else
            android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap()?.also { memory.put(f.name, it) }
    }.getOrNull()

    fun load(context: Context, pkg: String, whenMillis: Long): ImageBitmap? = runCatching {
        val f = file(context, pkg, whenMillis)
        memory.get(f.name) ?: if (!f.exists()) null else
            android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap()?.also { memory.put(f.name, it) }
    }.getOrNull()
}

data class NotificationButton(val label: String, val intent: PendingIntent)

/**
 * On-disk log of the last notifications per tracked package, written by
 * [AndoNotificationListenerService] and read by the launcher UI. Nothing here ever
 * leaves the device. Kept generous enough (well beyond what the feed shows at once) that
 * "most talked to" frequency stats (see WhatsApp's contact strip) mean something.
 */
object NotificationStore {
    private const val PREFS = "ando_notifications"
    private const val MAX_PER_PACKAGE = 40

    /** In-memory mirror so the UI can react immediately without re-reading disk. */
    private val _byPackage = MutableStateFlow<Map<String, List<CapturedNotification>>>(emptyMap())
    val byPackage: StateFlow<Map<String, List<CapturedNotification>>> = _byPackage

    @Volatile private var loaded = false

    /** Once per process: a second load would replace live entries (with their tap targets) by bare copies from disk. */
    @Synchronized
    fun loadFromDisk(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, List<CapturedNotification>>()
        for ((key, value) in prefs.all) {
            if (value !is String) continue
            result[key] = decode(value)
        }
        _byPackage.value = result + _byPackage.value
    }

    fun record(context: Context, packageName: String, notification: CapturedNotification) {
        if (notification.title.isBlank() && notification.text.isBlank()) return
        // Apps re-post the same notification when it updates; keep one copy with the newest
        // tap targets but the time it first appeared, so it does not jump up (or come back
        // after being swiped away) when nothing new was said.
        // A chat's notification is updated in place as messages come (the same key): one copy of
        // it, the newest, so a conversation is one card and never a pile of its earlier states.
        val existing = _byPackage.value[packageName].orEmpty().let { list ->
            if (notification.isMessage && notification.key != null) list.filterNot { it.key == notification.key } else list
        }
        val same: (CapturedNotification) -> Boolean = {
            it.title == notification.title && it.text == notification.text &&
                it.conversationTitle == notification.conversationTitle
        }
        val firstSeen = existing.filter(same).minOfOrNull { it.whenMillis }
        val kept = if (firstSeen != null && firstSeen < notification.whenMillis) notification.copy(whenMillis = firstSeen) else notification
        val updated = (existing.filterNot(same) + kept)
            .sortedByDescending { it.whenMillis }
            .take(MAX_PER_PACKAGE)
        _byPackage.update { it + (packageName to updated) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(packageName, encode(updated))
        }
    }

    /** The notification was dismissed: its reply/buttons no longer work, the history entry stays. */
    fun markDismissed(packageName: String, key: String) {
        val list = _byPackage.value[packageName] ?: return
        if (list.none { it.key == key }) return
        _byPackage.update { all ->
            all + (packageName to list.map { if (it.key == key) it.copy(key = null, replyAction = null, actions = emptyList()) else it })
        }
    }

    private fun encode(items: List<CapturedNotification>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("text", item.text)
                    put("when", item.whenMillis)
                    item.conversationTitle?.let { put("conversation", it) }
                    put("group", item.isGroup)
                    item.shortcutId?.let { put("shortcut", it) }
                    if (item.isMessage) put("msg", true)
                    item.channelId?.let { put("ch", it) }
                    item.subText?.let { put("sub", it) }
                    item.category?.let { put("cat", it) }
                    item.bigText?.let { put("big", it) }
                    if (item.messages.isNotEmpty()) {
                        put("msgs", JSONArray().apply {
                            item.messages.forEach { m ->
                                put(JSONObject().apply {
                                    m.sender?.let { put("s", it) }
                                    put("t", m.text)
                                    put("a", m.atMillis)
                                    if (m.fromMe) put("m", true)
                                })
                            }
                        })
                    }
                },
            )
        }
        return array.toString()
    }

    private fun decode(json: String): List<CapturedNotification> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            CapturedNotification(
                title = obj.optString("title"),
                text = obj.optString("text"),
                whenMillis = obj.optLong("when"),
                conversationTitle = if (obj.has("conversation")) obj.optString("conversation") else null,
                isGroup = obj.optBoolean("group", false),
                shortcutId = obj.optString("shortcut").takeIf { it.isNotBlank() },
                isMessage = obj.optBoolean("msg", false),
                channelId = obj.optString("ch").takeIf { it.isNotBlank() },
                subText = obj.optString("sub").takeIf { it.isNotBlank() },
                category = obj.optString("cat").takeIf { it.isNotBlank() },
                bigText = obj.optString("big").takeIf { it.isNotBlank() },
                messages = obj.optJSONArray("msgs")?.let { a ->
                    (0 until a.length()).map { i ->
                        val m = a.getJSONObject(i)
                        com.ando.launcher.model.ChatLine(
                            sender = if (m.has("s")) m.optString("s") else null,
                            text = m.optString("t"),
                            atMillis = m.optLong("a"),
                            fromMe = m.optBoolean("m", false),
                        )
                    }
                }.orEmpty(),
            )
        }
    }.getOrDefault(emptyList())
}

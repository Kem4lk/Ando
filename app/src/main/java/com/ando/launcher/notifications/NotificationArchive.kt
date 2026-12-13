package com.ando.launcher.notifications

import android.app.PendingIntent
import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class ArchivedNotification(
    val packageName: String,
    val title: String,
    val text: String,
    val conversation: String?,
    val whenMillis: Long,
    /** Opens the exact screen the notification pointed at; only for ones seen in this process. */
    val intent: PendingIntent? = null,
)

/**
 * Search-only log of what every app has notified about, so universal search can find a message
 * or alert long after it was swiped away. Stays on the device; the feed does not read it.
 */
object NotificationArchive {
    private const val PREFS = "ando_notification_archive"
    private const val MAX_PER_PACKAGE = 150

    private val lock = Any()
    private var loaded = false
    private val byPackage = HashMap<String, List<ArchivedNotification>>()

    private fun ensureLoaded(context: Context) {
        if (loaded) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        for ((pkg, value) in prefs.all) {
            if (value is String) byPackage[pkg] = decode(pkg, value)
        }
        loaded = true
    }

    fun record(context: Context, item: ArchivedNotification) {
        if (item.title.isBlank() && item.text.isBlank()) return
        synchronized(lock) {
            ensureLoaded(context)
            val others = byPackage[item.packageName].orEmpty().filterNot {
                it.title == item.title && it.text == item.text && it.conversation == item.conversation
            }
            val updated = (listOf(item) + others).take(MAX_PER_PACKAGE)
            byPackage[item.packageName] = updated
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
                putString(item.packageName, encode(updated))
            }
        }
    }

    fun all(context: Context): List<ArchivedNotification> = synchronized(lock) {
        ensureLoaded(context)
        byPackage.values.flatten()
    }

    private fun encode(items: List<ArchivedNotification>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("t", item.title)
                    put("x", item.text)
                    put("w", item.whenMillis)
                    item.conversation?.let { put("c", it) }
                },
            )
        }
        return array.toString()
    }

    private fun decode(packageName: String, json: String): List<ArchivedNotification> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            ArchivedNotification(
                packageName = packageName,
                title = obj.optString("t"),
                text = obj.optString("x"),
                conversation = if (obj.has("c")) obj.optString("c") else null,
                whenMillis = obj.optLong("w"),
            )
        }
    }.getOrDefault(emptyList())
}

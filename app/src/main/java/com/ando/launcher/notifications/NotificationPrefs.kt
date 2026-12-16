package com.ando.launcher.notifications

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the feed shows of each app's notifications (the card's "rahatsız etme" button):
 *  - an app's kinds of notification (its channels: "Mesajlar", "Promosyonlar"…), learnt as they
 *    arrive, each of which can be left out of the feed;
 *  - an app left out altogether;
 *  - an app quiet for a while (its cards come back when the time is up).
 * Only the feed is affected: the phone's own notifications are set in the phone's settings
 * ([openPhoneSettings]).
 */
object NotificationPrefs {
    private const val PREFS = "ando_notification_prefs"

    data class Channel(val id: String, val name: String)

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private val channels = HashMap<String, LinkedHashMap<String, String>>()
    /** Ando's own kinds (NotificationKinds) seen per app. Left out like channels, under "~id". */
    private val kinds = HashMap<String, LinkedHashSet<String>>()
    private val mutedApps = HashSet<String>()
    private val mutedChannels = HashSet<String>()
    private val quietUntil = HashMap<String, Long>()
    @Volatile private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        runCatching {
            val all = JSONObject(p.getString("channels", "{}")!!)
            all.keys().forEach { pkg ->
                val obj = all.getJSONObject(pkg)
                channels[pkg] = LinkedHashMap<String, String>().apply { obj.keys().forEach { put(it, obj.getString(it)) } }
            }
        }
        runCatching {
            val all = JSONObject(p.getString("kinds", "{}")!!)
            all.keys().forEach { pkg ->
                val a = all.getJSONArray(pkg)
                kinds[pkg] = LinkedHashSet<String>().apply { (0 until a.length()).forEach { add(a.getString(it)) } }
            }
        }
        runCatching { JSONArray(p.getString("apps", "[]")).let { a -> (0 until a.length()).forEach { mutedApps += a.getString(it) } } }
        runCatching { JSONArray(p.getString("channels_off", "[]")).let { a -> (0 until a.length()).forEach { mutedChannels += a.getString(it) } } }
        runCatching { JSONObject(p.getString("quiet", "{}")!!).let { o -> o.keys().forEach { quietUntil[it] = o.getLong(it) } } }
    }

    @Synchronized
    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("channels", JSONObject().apply { channels.forEach { (pkg, map) -> put(pkg, JSONObject(map as Map<*, *>)) } }.toString())
            putString("apps", JSONArray(mutedApps.toList()).toString())
            putString("channels_off", JSONArray(mutedChannels.toList()).toString())
            putString("quiet", JSONObject(quietUntil as Map<*, *>).toString())
        }
        _version.value = _version.value + 1
    }

    /** A notification came in on this channel: remembered (by its name) for the app's menu. */
    @Synchronized
    fun noteChannel(context: Context, pkg: String, id: String, name: String) {
        load(context)
        val map = channels.getOrPut(pkg) { LinkedHashMap() }
        if (map[id] == name) return
        map[id] = name
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("channels", JSONObject().apply { channels.forEach { (p, m) -> put(p, JSONObject(m as Map<*, *>)) } }.toString())
        }
    }

    /** Ando sorted one of this app's notifications into [kindId]: remembered for the app's menu. */
    @Synchronized
    fun noteKind(context: Context, pkg: String, kindId: String) {
        load(context)
        if (!kinds.getOrPut(pkg) { LinkedHashSet() }.add(kindId)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("kinds", JSONObject().apply { kinds.forEach { (p, set) -> put(p, JSONArray(set.toList())) } }.toString())
        }
    }

    /** Ando's kinds seen for this app, as channels whose ids start with "~". */
    @Synchronized
    fun kindsOf(pkg: String): List<Channel> = kinds[pkg].orEmpty().mapNotNull { id ->
        NotificationKinds.all[id]?.let { Channel(KIND_PREFIX + id, it.name) }
    }

    const val KIND_PREFIX = "~"

    /** A sender left out (a mail's "Abonelikten çık: bu gönderici"), as a channel id "@name". */
    const val SENDER_PREFIX = "@"

    fun senderId(name: String): String = SENDER_PREFIX + name.trim().lowercase(java.util.Locale("tr"))

    @Synchronized
    fun channelsOf(pkg: String): List<Channel> = channels[pkg].orEmpty().map { (id, name) -> Channel(id, name) }

    @Synchronized
    fun channelName(pkg: String, id: String?): String? = id?.let { channels[pkg]?.get(it) }

    @Synchronized
    fun isAppMuted(pkg: String) = pkg in mutedApps

    @Synchronized
    fun isChannelMuted(pkg: String, id: String) = "$pkg|$id" in mutedChannels

    /** Until when the app is quiet, or null. */
    @Synchronized
    fun quietUntil(pkg: String): Long? = quietUntil[pkg]?.takeIf { it > System.currentTimeMillis() }

    /** True when a notification from [pkg] on [channelId] is to stay out of the feed now. */
    @Synchronized
    fun hides(pkg: String, channelId: String?, kindId: String? = null, sender: String? = null): Boolean =
        pkg in mutedApps || (channelId != null && "$pkg|$channelId" in mutedChannels) ||
            (kindId != null && "$pkg|$KIND_PREFIX$kindId" in mutedChannels) ||
            (!sender.isNullOrBlank() && "$pkg|${senderId(sender)}" in mutedChannels) ||
            (quietUntil[pkg] ?: 0L) > System.currentTimeMillis()

    @Synchronized
    fun setAppMuted(context: Context, pkg: String, muted: Boolean) {
        load(context)
        if (muted) mutedApps += pkg else mutedApps -= pkg
        save(context)
    }

    @Synchronized
    fun setChannelMuted(context: Context, pkg: String, id: String, muted: Boolean) {
        load(context)
        if (muted) mutedChannels += "$pkg|$id" else mutedChannels -= "$pkg|$id"
        save(context)
    }

    /** Quiet for [millis] from now; 0 ends it. */
    @Synchronized
    fun quietFor(context: Context, pkg: String, millis: Long) {
        load(context)
        if (millis <= 0) quietUntil -= pkg else quietUntil[pkg] = System.currentTimeMillis() + millis
        save(context)
    }

    /** Everything left out now: apps, kinds and quiet apps, for Ayarlar to bring back. */
    @Synchronized
    fun muted(): Triple<List<String>, List<Pair<String, Channel>>, List<Pair<String, Long>>> {
        val now = System.currentTimeMillis()
        return Triple(
            mutedApps.sorted(),
            mutedChannels.map { key ->
                val pkg = key.substringBefore('|')
                val id = key.substringAfter('|')
                val name = channels[pkg]?.get(id)
                    ?: id.takeIf { it.startsWith(KIND_PREFIX) }?.let { NotificationKinds.all[it.removePrefix(KIND_PREFIX)]?.name }
                    ?: id.takeIf { it.startsWith(SENDER_PREFIX) }?.let { "Gönderici: " + it.removePrefix(SENDER_PREFIX) }
                pkg to Channel(id, name ?: id)
            },
            quietUntil.filter { it.value > now }.map { it.key to it.value },
        )
    }

    /** The phone's own settings for this kind of notification (or for the app). */
    fun openPhoneSettings(context: Context, pkg: String, channelId: String?) {
        val channel = channelId?.let {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                .putExtra(Settings.EXTRA_CHANNEL_ID, it)
        }
        val app = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        for (intent in listOfNotNull(channel, app)) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}

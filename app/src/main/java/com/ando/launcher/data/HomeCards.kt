package com.ando.launcher.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.ando.launcher.model.CallKind
import com.ando.launcher.model.EntryContent
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.notifications.NotificationKinds
import org.json.JSONArray
import org.json.JSONObject

/**
 * Which cards home shows, app by app and, under each app, kind by kind (Ayarlar → Ana ekran →
 * Kartlar). An app switched off shows none of its cards; a kind switched off none of that kind.
 * What is left out of home can still be found with search.
 *
 * A kind is on or off by default as home already works: what can wait for you (a message, a code,
 * a missed call, a conversation with an AI) is on; what is only history (a song, a photo, a like,
 * a campaign) is off unless "Her şeyi göster" is on. Only a choice that differs from that default
 * is kept. A history kind switched on shows its cards of the last six hours.
 */
object HomeCards {
    /** [usual]: on by default while home shows only what waits. */
    data class Kind(val id: String, val name: String, val usual: Boolean = true)

    /** An app that has had cards, with the kinds seen from it. */
    class App(val name: String, val icon: ImageBitmap?, val iconRes: Int?, val accent: Color, val kinds: List<Kind>)

    private const val PREFS = "ando_home_cards"

    /** Bumped by every choice: home filters again. */
    val version = mutableStateOf(0)

    /** The apps to choose from, by name. */
    val apps = mutableStateOf<List<App>>(emptyList())

    private val appsOff = HashSet<String>()
    private val choice = HashMap<String, Boolean>()
    private val seen = HashMap<String, LinkedHashSet<String>>()
    private val looks = HashMap<String, Triple<ImageBitmap?, Int?, Color>>()
    private var loaded = false

    private val OWN = listOf(
        Kind("message", "Mesajlar"),
        Kind("group", "Grup mesajları"),
        Kind("code", "Doğrulama kodları"),
        Kind("ai_chat", "Sohbetler ve görevler"),
        Kind("ai_session", "Oturumlar"),
        Kind("web", "Açılan sayfalar"),
        Kind("opened", "Son açılış"),
        Kind("ongoing", "Süren işler (indirme, yol tarifi, sayaç)"),
        Kind("playing", "Şimdi çalan"),
        Kind("call_missed", "Cevapsız aramalar"),
        Kind("call_in", "Gelen aramalar", usual = false),
        Kind("call_out", "Giden aramalar", usual = false),
        Kind("call_other", "Reddedilen ve engellenen aramalar", usual = false),
        Kind("track", "Dinlenenler", usual = false),
        Kind("watched", "İzlenen videolar", usual = false),
        Kind("photo", "Fotoğraflar", usual = false),
        Kind("screenshot", "Ekran görüntüleri", usual = false),
        Kind("video", "Videolar", usual = false),
        Kind("file", "Dosyalar", usual = false),
    ).associateBy { it.id }

    /** Kinds of notification that never wait for you (as the feed sorts them). */
    private val HISTORY_KINDS = setOf("like", "live", "post", "suggestion", "promo", "news", "newsletter", "update")

    private val ORDER: List<String> by lazy { OWN.keys.toList() + NotificationKinds.all.keys }

    private fun kind(id: String): Kind? =
        OWN[id] ?: NotificationKinds.all[id]?.let { Kind(it.id, it.name, usual = it.id !in HISTORY_KINDS) }

    /** The app a card is listed under: photos, screenshots and videos together as the gallery. */
    fun appOf(entry: TimelineEntry): String = if (entry.content is EntryContent.Photo) "Galeri" else entry.appName

    fun kindOf(entry: TimelineEntry): Kind {
        val c = entry.content
        val id = when {
            c is EntryContent.AiConversation -> "ai_chat"
            c is EntryContent.AiUsage -> "ai_session"
            entry.key.startsWith("webvisit-") -> "web"
            entry.key.startsWith("opened-") -> if (c is EntryContent.Web) "web" else "opened"
            c is EntryContent.Track -> if (c.video) "watched" else "track"
            c is EntryContent.Photo -> if (c.isVideo) "video" else if (c.isScreenshot) "screenshot" else "photo"
            c is EntryContent.Call -> when (c.kind) {
                CallKind.MISSED -> "call_missed"
                CallKind.INCOMING -> "call_in"
                CallKind.OUTGOING -> "call_out"
                else -> "call_other"
            }
            c is EntryContent.FileItem -> "file"
            c is EntryContent.Sms && c.otpCode != null -> "code"
            c is EntryContent.Chat -> if (c.groupName != null) "group" else "message"
            c is EntryContent.Sms -> "message"
            else -> entry.source?.kindId ?: if (c is EntryContent.AiChat) "ai_chat" else "other"
        }
        return kind(id) ?: Kind("other", "Diğer")
    }

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        runCatching { JSONArray(p.getString("apps_off", "[]")).let { a -> (0 until a.length()).forEach { appsOff += a.getString(it) } } }
        runCatching { JSONObject(p.getString("choice", "{}")!!).let { o -> o.keys().forEach { choice[it] = o.getBoolean(it) } } }
        runCatching {
            JSONObject(p.getString("seen", "{}")!!).let { o ->
                o.keys().forEach { app ->
                    val a = o.getJSONArray(app)
                    seen[app] = LinkedHashSet<String>().apply { (0 until a.length()).forEach { add(a.getString(it)) } }
                }
            }
        }
        publish()
    }

    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("apps_off", JSONArray(appsOff.toList()).toString())
            .putString("choice", JSONObject(choice as Map<*, *>).toString())
            .apply()
        version.value = version.value + 1
    }

    private fun publish() {
        val collator = java.text.Collator.getInstance(java.util.Locale("tr"))
        apps.value = seen.entries
            .map { (name, ids) ->
                val look = looks[name]
                App(name, look?.first, look?.second, look?.third ?: Color(0xFF7A7A88), ids.sortedBy { ORDER.indexOf(it) }.mapNotNull { kind(it) })
            }
            .filter { it.kinds.isNotEmpty() }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    /** The timeline as it stands (everything, before home's own choice): its apps and kinds are learnt. */
    @Synchronized
    fun note(context: Context, entries: List<TimelineEntry>) {
        load(context)
        var grew = false
        var changed = false
        entries.forEach { entry ->
            val app = appOf(entry)
            if (seen.getOrPut(app) { grew = true; LinkedHashSet() }.add(kindOf(entry).id)) grew = true
            val look = looks[app]
            if (look == null || (look.first == null && entry.appIconBitmap != null)) {
                looks[app] = Triple(entry.appIconBitmap, entry.appIcon, entry.accent)
                changed = true
            }
        }
        if (grew) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("seen", JSONObject().apply { seen.forEach { (app, ids) -> put(app, JSONArray(ids.toList())) } }.toString())
                .apply()
        }
        if (grew || changed) publish()
    }

    /** A card from outside the timeline (something going on now, what is playing): its app and kind are learnt. */
    @Synchronized
    fun noteLive(context: Context, app: String, kindId: String, icon: ImageBitmap?, accent: Color) {
        load(context)
        val grew = seen.getOrPut(app) { LinkedHashSet() }.add(kindId)
        val fresh = looks[app].let { it == null || (it.first == null && icon != null) }
        if (fresh) looks[app] = Triple(icon, null, accent)
        if (grew) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("seen", JSONObject().apply { seen.forEach { (name, ids) -> put(name, JSONArray(ids.toList())) } }.toString())
                .apply()
        }
        if (grew || fresh) publish()
    }

    /** Whether home shows this app's cards of a kind that is on unless switched off (see [noteLive]). */
    @Synchronized
    fun showsLive(app: String, kindId: String): Boolean = app !in appsOff && choice["$app|$kindId"] != false

    @Synchronized
    fun appShown(app: String): Boolean = app !in appsOff

    /** Whether the kind's switch is on: the choice made, or how home works without one. */
    @Synchronized
    fun kindShown(app: String, kind: Kind, everything: Boolean): Boolean = choice["$app|${kind.id}"] ?: (everything || kind.usual)

    /** How many apps are switched off. */
    @Synchronized
    fun appsOffCount(): Int = appsOff.size

    @Synchronized
    fun setApp(context: Context, app: String, shown: Boolean) {
        if (shown) appsOff -= app else appsOff += app
        save(context)
    }

    @Synchronized
    fun setKind(context: Context, app: String, kind: Kind, shown: Boolean, everything: Boolean) {
        val key = "$app|${kind.id}"
        // Only a choice that differs from how home works anyway is kept.
        if (shown == (everything || kind.usual)) choice -= key else choice[key] = shown
        save(context)
    }

    /**
     * Whether home shows this card. [base]: whether home would show it with no choice made (it
     * waits for you, or everything is shown); [recent]: it is from the last hours, which is how
     * long a history kind switched on by hand stays.
     */
    @Synchronized
    fun shows(entry: TimelineEntry, base: Boolean, recent: Boolean): Boolean {
        val app = appOf(entry)
        if (app in appsOff) return false
        return when (choice["$app|${kindOf(entry).id}"]) {
            false -> false
            true -> base || recent
            null -> base
        }
    }
}

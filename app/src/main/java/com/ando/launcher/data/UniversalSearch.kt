package com.ando.launcher.data

import com.ando.launcher.notifications.launch
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.util.LruCache
import android.util.Size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import com.ando.launcher.notifications.AiChatStore
import com.ando.launcher.notifications.MediaHistoryStore
import com.ando.launcher.notifications.NotificationArchive
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/** Result groups, in the order they are listed. */
enum class SearchKind(val label: String) {
    CALC("Hesap"),
    CONTACT("Kişiler"),
    SETTING("Ayarlar"),
    SHORTCUT("Uygulama kısayolları"),
    MESSAGE("Mesajlar"),
    NOTIFICATION("Bildirimler"),
    CALL("Aramalar"),
    EVENT("Takvim"),
    MUSIC("Müzik"),
    MEDIA("Fotoğraf ve video"),
    FILE("Dosyalar"),
    CONTENT("Dosya içeriği"),
}

/** One searchable thing on the phone. [title] and [body] are matched; [extra] is matched but never shown. */
class SearchDoc(
    val kind: SearchKind,
    val title: String,
    val body: String,
    val timestamp: Long,
    val icon: ImageVector,
    val accent: Color,
    val bitmap: ImageBitmap? = null,
    /** A MediaStore item whose thumbnail can stand in for the icon. */
    val thumbUri: Uri? = null,
    extra: String = "",
    val onClick: () -> Unit,
) {
    val foldedTitle = foldForSearch(title)
    val foldedBody = foldForSearch(body)
    val foldedExtra = foldForSearch(extra)
}

class SearchHit(val doc: SearchDoc, val snippet: String, val score: Int)

/** Lower-cases and strips diacritics one character at a time, so "İSTANBUL", "ıstanbul" and
 *  "istanbul" all match and positions in the folded text line up with the original. */
fun foldForSearch(text: String): String {
    val out = StringBuilder(text.length)
    for (c in text) out.append(foldChar(c))
    return out.toString()
}

private fun foldChar(c: Char): Char = when (c) {
    'İ', 'I', 'ı', 'î', 'Î' -> 'i'
    'Ş', 'ş' -> 's'
    'Ğ', 'ğ' -> 'g'
    'Ü', 'ü', 'û', 'Û' -> 'u'
    'Ö', 'ö' -> 'o'
    'Ç', 'ç' -> 'c'
    'Â', 'â' -> 'a'
    '\n', '\r', '\t' -> ' '
    else -> when {
        c.code < 128 -> c.lowercaseChar()
        c.isSurrogate() -> c
        else -> {
            val lower = c.lowercaseChar()
            val base = Normalizer.normalize(lower.toString(), Normalizer.Form.NFD)
            if (base.length > 1 && base[0].code < 128) base[0] else lower
        }
    }
}

fun searchTokens(query: String): List<String> = foldForSearch(query).split(' ').filter { it.isNotBlank() }

/**
 * Universal search over everything Ando is allowed to read: contacts, SMS, call log, every
 * notification it has seen, calendar, played tracks, every file name on shared storage, the
 * text inside small text files, phone settings and app shortcuts. An index is built in memory
 * when the search screen opens; nothing is written anywhere or leaves the device.
 */
class UniversalSearch(private val context: Context, private val repository: RealContentRepository) {

    @Volatile
    var cached: List<SearchDoc>? = null
        private set

    private val thumbCache = LruCache<Uri, ImageBitmap>(60)

    private fun has(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun start(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun buildIndex(): List<SearchDoc> {
        val docs = ArrayList<SearchDoc>(4096)
        val namesByNumber = HashMap<String, String>()
        runCatching { addContacts(docs, namesByNumber) }
        runCatching { addSettings(docs) }
        runCatching { addShortcuts(docs) }
        runCatching { addSms(docs, namesByNumber) }
        runCatching { addNotifications(docs) }
        runCatching { addAiChats(docs) }
        runCatching { addCalls(docs) }
        runCatching { addCalendar(docs) }
        runCatching { addTracks(docs) }
        runCatching { addFiles(docs) }
        cached = docs
        return docs
    }

    fun search(index: List<SearchDoc>, query: String): List<SearchHit> {
        val tokens = searchTokens(query)
        if (tokens.isEmpty()) return emptyList()
        val digits = query.filter { it.isDigit() }.takeIf { it.length >= 3 && query.all { c -> c.isDigit() || c in "+ -()" } }
        val hits = ArrayList<SearchHit>()
        calculate(query)?.let { result ->
            hits += SearchHit(
                SearchDoc(SearchKind.CALC, result, query.trim(), 0, Icons.Filled.Calculate, Color(0xFF7B5CFA)) {
                    runCatching {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Sonuç", result))
                    }
                },
                "= $result · dokun, kopyala",
                1000,
            )
        }
        for (doc in index) {
            val matches = if (digits != null && doc.foldedExtra.contains(digits)) {
                true
            } else {
                tokens.all { doc.foldedTitle.contains(it) || doc.foldedBody.contains(it) || doc.foldedExtra.contains(it) }
            }
            if (!matches) continue
            val first = tokens[0]
            val at = doc.foldedTitle.indexOf(first)
            val score = when {
                at == 0 -> 300
                at > 0 && !doc.foldedTitle[at - 1].isLetterOrDigit() -> 200
                at > 0 -> 100
                else -> 10
            }
            hits += SearchHit(doc, snippet(doc, tokens), score)
        }
        return hits
            .sortedWith(compareBy<SearchHit> { it.doc.kind.ordinal }.thenByDescending { it.score }.thenByDescending { it.doc.timestamp })
            .groupBy { it.doc.kind }
            .flatMap { it.value.take(MAX_PER_KIND) }
    }

    /** The part of the body around the first match, so a hit deep inside a long text is visible. */
    private fun snippet(doc: SearchDoc, tokens: List<String>): String {
        val body = doc.body
        if (body.length <= 90) return body.replace('\n', ' ')
        val at = tokens.map { doc.foldedBody.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: 0
        val from = (at - 28).coerceAtLeast(0)
        val to = (from + 150).coerceAtMost(body.length)
        return (if (from > 0) "…" else "") + body.substring(from, to).replace('\n', ' ').trim() + (if (to < body.length) "…" else "")
    }

    fun thumbnail(uri: Uri): ImageBitmap? {
        thumbCache.get(uri)?.let { return it }
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching { context.contentResolver.loadThumbnail(uri, Size(160, 160), null).asImageBitmap() }
            .getOrNull()?.also { thumbCache.put(uri, it) }
    }

    // ---- contacts ----

    private class ContactBuilder(val id: Long, val lookup: String?, val name: String) {
        val phones = LinkedHashSet<String>()
        val details = LinkedHashSet<String>()
    }

    private fun addContacts(docs: MutableList<SearchDoc>, namesByNumber: MutableMap<String, String>) {
        if (!has(Manifest.permission.READ_CONTACTS)) return
        val contacts = HashMap<Long, ContactBuilder>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                contacts[c.getLong(0)] = ContactBuilder(c.getLong(0), c.getString(1), name)
            }
        }
        val wanted = setOf(
            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE,
        )
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(1) ?: continue
                if (mime !in wanted) continue
                val value = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                val contact = contacts[c.getLong(0)] ?: continue
                if (mime == ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE) {
                    contact.phones += value
                    namesByNumber[numberKey(value)] = contact.name
                } else {
                    contact.details += value
                }
            }
        }
        contacts.values.forEach { contact ->
            val uri = ContactsContract.Contacts.getLookupUri(contact.id, contact.lookup)
            docs += SearchDoc(
                kind = SearchKind.CONTACT,
                title = contact.name,
                body = (contact.phones + contact.details).joinToString(" · "),
                timestamp = 0,
                icon = Icons.Filled.Person,
                accent = Color(0xFF0E9AA7),
                extra = contact.phones.joinToString(" ") { it.filter(Char::isDigit) },
                onClick = { start(Intent(Intent.ACTION_VIEW, uri)) },
            )
        }
    }

    /** Last ten digits: enough to match "+90 532 ..." against "0532 ...". */
    private fun numberKey(number: String): String = number.filter(Char::isDigit).takeLast(10)

    // ---- SMS, calls ----

    private fun addSms(docs: MutableList<SearchDoc>, namesByNumber: Map<String, String>) {
        if (!has(Manifest.permission.READ_SMS)) return
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
            null, null, "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            var count = 0
            while (c.moveToNext() && count++ < 6000) {
                val address = c.getString(0)
                val body = c.getString(1) ?: continue
                val sent = c.getInt(3) == Telephony.Sms.MESSAGE_TYPE_SENT
                val who = address?.let { namesByNumber[numberKey(it)] } ?: address ?: "Bilinmeyen"
                docs += SearchDoc(
                    kind = SearchKind.MESSAGE,
                    title = if (sent) "Sen → $who" else who,
                    body = body,
                    timestamp = c.getLong(2),
                    icon = Icons.Rounded.Sms,
                    accent = Color(0xFF2470F0),
                    extra = address.orEmpty(),
                    onClick = {
                        if (!address.isNullOrBlank()) start(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:" + Uri.encode(address))))
                    },
                )
            }
        }
    }

    private fun addCalls(docs: MutableList<SearchDoc>) {
        if (!has(Manifest.permission.READ_CALL_LOG)) return
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
            null, null, "${CallLog.Calls.DATE} DESC",
        )?.use { c ->
            var count = 0
            while (c.moveToNext() && count++ < 1500) {
                val name = c.getString(0)?.takeIf { it.isNotBlank() }
                val number = c.getString(1)?.takeIf { it.isNotBlank() }
                val type = when (c.getInt(2)) {
                    CallLog.Calls.INCOMING_TYPE -> "Gelen arama"
                    CallLog.Calls.OUTGOING_TYPE -> "Giden arama"
                    CallLog.Calls.MISSED_TYPE -> "Cevapsız arama"
                    CallLog.Calls.REJECTED_TYPE -> "Reddedilen arama"
                    else -> "Arama"
                }
                val seconds = c.getLong(4)
                val duration = if (seconds > 0) " · ${seconds / 60} dk ${seconds % 60} sn" else ""
                docs += SearchDoc(
                    kind = SearchKind.CALL,
                    title = name ?: number ?: "Gizli numara",
                    body = type + duration + (if (name != null && number != null) " · $number" else ""),
                    timestamp = c.getLong(3),
                    icon = Icons.Filled.Call,
                    accent = Color(0xFF18A058),
                    extra = number?.filter(Char::isDigit).orEmpty(),
                    onClick = { if (number != null) start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)))) },
                )
            }
        }
    }

    // ---- notifications, music ----

    private fun addNotifications(docs: MutableList<SearchDoc>) {
        NotificationArchive.all(context).forEach { item ->
            val (appName, appIcon) = repository.appIdentity(item.packageName)
            val chat = item.packageName in CHAT_PACKAGES
            val head = item.conversation ?: item.title
            val body = if (item.conversation != null && item.title.isNotBlank() && item.title != item.conversation) {
                "${item.title}: ${item.text}"
            } else {
                item.text
            }
            docs += SearchDoc(
                kind = if (chat) SearchKind.MESSAGE else SearchKind.NOTIFICATION,
                title = if (head.isBlank()) appName else "$head · $appName",
                body = body,
                timestamp = item.whenMillis,
                icon = if (chat) Icons.Rounded.Sms else Icons.Filled.Notifications,
                accent = repository.accentFor(item.packageName) ?: Color(0xFF5D5D6A),
                bitmap = appIcon,
                onClick = {
                    val opened = item.intent?.let { it.launch() } ?: false
                    if (!opened) repository.launchApp(item.packageName)
                },
            )
        }
    }

    private fun addAiChats(docs: MutableList<SearchDoc>) {
        AiChatStore.byPackage.value.forEach { (packageName, chats) ->
            val (appName, appIcon) = repository.appIdentity(packageName)
            chats.forEach { chat ->
                docs += SearchDoc(
                    kind = SearchKind.MESSAGE,
                    title = "${chat.title} · $appName",
                    body = listOf(chat.lastPrompt, chat.lastAnswer).filter { it.isNotBlank() }.joinToString(" — "),
                    timestamp = chat.updatedMillis,
                    icon = Icons.Rounded.Sms,
                    accent = repository.accentFor(packageName) ?: Color(0xFF7B5CFA),
                    bitmap = appIcon,
                    onClick = { repository.launchApp(packageName) },
                )
            }
        }
    }

    private fun addTracks(docs: MutableList<SearchDoc>) {
        MediaHistoryStore.byPackage.value.forEach { (packageName, tracks) ->
            val (appName, _) = repository.appIdentity(packageName)
            tracks.forEach { track ->
                docs += SearchDoc(
                    kind = SearchKind.MUSIC,
                    title = track.title,
                    body = listOf(track.artist, "$appName'da dinlendi").filter { it.isNotBlank() }.joinToString(" · "),
                    timestamp = track.whenMillis,
                    icon = Icons.Filled.MusicNote,
                    accent = Color(0xFF1ED760),
                    bitmap = track.art,
                    onClick = { repository.launchApp(packageName) },
                )
            }
        }
    }

    // ---- calendar ----

    private fun addCalendar(docs: MutableList<SearchDoc>) {
        if (!has(Manifest.permission.READ_CALENDAR)) return
        val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(730)
        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(
                CalendarContract.Events._ID, CalendarContract.Events.TITLE, CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.EVENT_LOCATION, CalendarContract.Events.DTSTART,
            ),
            "${CalendarContract.Events.DTSTART} > ?", arrayOf(since.toString()), "${CalendarContract.Events.DTSTART} DESC",
        )?.use { c ->
            var count = 0
            while (c.moveToNext() && count++ < 3000) {
                val id = c.getLong(0)
                val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                val startMillis = c.getLong(4)
                val date = java.text.SimpleDateFormat("d MMM yyyy HH:mm", java.util.Locale("tr")).format(java.util.Date(startMillis))
                docs += SearchDoc(
                    kind = SearchKind.EVENT,
                    title = title,
                    body = listOfNotNull(date, c.getString(3)?.takeIf { it.isNotBlank() }, c.getString(2)?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    timestamp = startMillis,
                    icon = Icons.Filled.Event,
                    accent = Color(0xFFEA4335),
                    onClick = { start(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id))) },
                )
            }
        }
    }

    // ---- files: every name on shared storage, plus the text inside small text files ----

    private fun addFiles(docs: MutableList<SearchDoc>) {
        val allFiles = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()
        val filesUri = MediaStore.Files.getContentUri("external")
        var contentFiles = 0
        @Suppress("DEPRECATION")
        context.contentResolver.query(
            filesUri,
            arrayOf(
                MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME, MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.MIME_TYPE, MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED, MediaStore.Files.FileColumns.MEDIA_TYPE,
                MediaStore.Files.FileColumns.TITLE,
            ),
            null, null, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
        )?.use { c ->
            var count = 0
            while (c.moveToNext() && count < 40000) {
                val id = c.getLong(0)
                val path = c.getString(2)
                val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: path?.substringAfterLast('/') ?: continue
                val mime = c.getString(3)
                // Folders have no type and no extension; they are not something to open.
                if (mime == null && !name.contains('.')) continue
                count++
                val size = c.getLong(4)
                val modified = c.getLong(5) * 1000
                val mediaType = c.getInt(6)
                val folder = path?.substringBeforeLast('/', "")?.removePrefix("/storage/emulated/0")?.trim('/').orEmpty()
                val uri = ContentUris.withAppendedId(filesUri, id)
                val kind = when (mediaType) {
                    MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> SearchKind.MEDIA
                    MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> SearchKind.MUSIC
                    else -> SearchKind.FILE
                }
                val open = {
                    start(
                        Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    )
                }
                docs += SearchDoc(
                    kind = kind,
                    title = name,
                    body = listOf(folder, humanSize(size)).filter { it.isNotBlank() }.joinToString(" · "),
                    timestamp = modified,
                    icon = when (kind) {
                        SearchKind.MEDIA -> Icons.Filled.Image
                        SearchKind.MUSIC -> Icons.Filled.MusicNote
                        else -> Icons.Filled.InsertDriveFile
                    },
                    accent = when (kind) {
                        SearchKind.MEDIA -> Color(0xFFF5A623)
                        SearchKind.MUSIC -> Color(0xFF1ED760)
                        else -> Color(0xFFE89A0C)
                    },
                    thumbUri = if (kind == SearchKind.MEDIA) uri else null,
                    extra = c.getString(7).orEmpty(),
                    onClick = open,
                )
                val extension = name.substringAfterLast('.', "").lowercase()
                if (allFiles && path != null && extension in TEXT_EXTENSIONS && size in 1..MAX_TEXT_BYTES && contentFiles < MAX_TEXT_FILES) {
                    val text = runCatching { File(path).readText() }.getOrNull()
                    if (!text.isNullOrBlank()) {
                        contentFiles++
                        docs += SearchDoc(
                            kind = SearchKind.CONTENT,
                            title = name,
                            body = text,
                            timestamp = modified,
                            icon = Icons.Filled.Description,
                            accent = Color(0xFF5D5D6A),
                            onClick = open,
                        )
                    }
                }
            }
        }
        // Tags of the music on the phone: artist and album are not part of the file name.
        runCatching {
            val audioUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            context.contentResolver.query(
                audioUri,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DATE_MODIFIED),
                null, null, null,
            )?.use { c ->
                var count = 0
                while (c.moveToNext() && count++ < 5000) {
                    val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val uri = ContentUris.withAppendedId(audioUri, c.getLong(0))
                    docs += SearchDoc(
                        kind = SearchKind.MUSIC,
                        title = title,
                        body = listOfNotNull(c.getString(2), c.getString(3)).filter { it.isNotBlank() && it != "<unknown>" }.joinToString(" · "),
                        timestamp = c.getLong(4) * 1000,
                        icon = Icons.Filled.MusicNote,
                        accent = Color(0xFF1ED760),
                        onClick = { start(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) },
                    )
                }
            }
        }
    }

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
        bytes > 0 -> "$bytes B"
        else -> ""
    }

    // ---- phone settings, app shortcuts ----

    private fun addSettings(docs: MutableList<SearchDoc>) {
        SETTINGS_PAGES.forEach { (title, keywords, action) ->
            docs += SearchDoc(
                kind = SearchKind.SETTING,
                title = title,
                body = "Telefon ayarı",
                timestamp = 0,
                icon = Icons.Filled.Settings,
                accent = Color(0xFF5D5D6A),
                extra = keywords,
                onClick = {
                    val opened = runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                    if (!opened) start(Intent(Settings.ACTION_SETTINGS))
                },
            )
        }
    }

    /** Long-press shortcuts of every app ("New chat", "Scan QR", ...); only readable by the default launcher. */
    private fun addShortcuts(docs: MutableList<SearchDoc>) {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return
        if (!launcherApps.hasShortcutHostPermission()) return
        val query = LauncherApps.ShortcutQuery().setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
        )
        launcherApps.getShortcuts(query, Process.myUserHandle())?.forEach { shortcut ->
            val label = shortcut.shortLabel?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
            val (appName, appIcon) = repository.appIdentity(shortcut.`package`)
            docs += SearchDoc(
                kind = SearchKind.SHORTCUT,
                title = label,
                body = listOfNotNull(appName, shortcut.longLabel?.toString()?.takeIf { it.isNotBlank() && it != label }).joinToString(" · "),
                timestamp = 0,
                icon = Icons.Filled.Bolt,
                accent = Color(0xFF7B5CFA),
                bitmap = appIcon,
                onClick = { runCatching { launcherApps.startShortcut(shortcut, null, null) } },
            )
        }
    }

    // ---- calculator ----

    /** "12*4.5", "(3+2)/4", "200 x 3": a result when the query is plain arithmetic, else null. */
    private fun calculate(query: String): String? {
        val text = query.replace('x', '*').replace('X', '*').replace('×', '*').replace('÷', '/').replace(',', '.').filterNot { it == ' ' }
        if (text.length < 3 || text.any { !(it.isDigit() || it in "+-*/().") } || text.none { it in "+-*/" } || text.none { it.isDigit() }) return null
        val value = runCatching { Arithmetic(text).parse() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return if (value == Math.floor(value) && Math.abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            "%.6f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
        }
    }

    private class Arithmetic(private val text: String) {
        private var pos = 0

        fun parse(): Double {
            val value = expression()
            require(pos == text.length)
            return value
        }

        private fun expression(): Double {
            var value = term()
            while (pos < text.length && (text[pos] == '+' || text[pos] == '-')) {
                val op = text[pos++]
                val right = term()
                value = if (op == '+') value + right else value - right
            }
            return value
        }

        private fun term(): Double {
            var value = factor()
            while (pos < text.length && (text[pos] == '*' || text[pos] == '/')) {
                val op = text[pos++]
                val right = factor()
                value = if (op == '*') value * right else value / right
            }
            return value
        }

        private fun factor(): Double {
            require(pos < text.length)
            if (text[pos] == '-') {
                pos++
                return -factor()
            }
            if (text[pos] == '(') {
                pos++
                val value = expression()
                require(pos < text.length && text[pos] == ')')
                pos++
                return value
            }
            val begin = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
            return text.substring(begin, pos).toDouble()
        }
    }

    private companion object {
        const val MAX_PER_KIND = 40
        const val MAX_TEXT_FILES = 150
        const val MAX_TEXT_BYTES = 24L * 1024

        val CHAT_PACKAGES = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging",
            "org.thoughtcrime.securesms", "com.facebook.orca", "com.instagram.android", "com.discord", "com.Slack",
        )

        val TEXT_EXTENSIONS = setOf("txt", "md", "csv", "json", "xml", "html", "htm", "log", "vcf", "ics", "srt", "yaml", "yml", "ini", "tsv")

        /** Title, extra words to match (Turkish + English), settings action. */
        val SETTINGS_PAGES: List<Triple<String, String, String>> = listOf(
            Triple("Wi-Fi", "wifi kablosuz internet ağ wlan", Settings.ACTION_WIFI_SETTINGS),
            Triple("Bluetooth", "kulaklık eşleştir cihaz bağla", Settings.ACTION_BLUETOOTH_SETTINGS),
            Triple("Mobil veri", "hücresel internet dolaşım roaming sim operatör", Settings.ACTION_DATA_ROAMING_SETTINGS),
            Triple("Uçak modu", "airplane flight uçuş", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            Triple("Hotspot ve bağlantı paylaşımı", "tethering internet paylaş erişim noktası", "android.settings.TETHER_SETTINGS"),
            Triple("NFC", "temassız ödeme", Settings.ACTION_NFC_SETTINGS),
            Triple("VPN", "özel ağ", Settings.ACTION_VPN_SETTINGS),
            Triple("Konum", "gps location yer", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            Triple("Ekran", "display parlaklık karanlık tema koyu yazı boyutu döndürme zaman aşımı", Settings.ACTION_DISPLAY_SETTINGS),
            Triple("Ses ve titreşim", "sound zil sesi ses düzeyi sessiz volume", Settings.ACTION_SOUND_SETTINGS),
            Triple("Bildirimler", "notification bildirim ayarı", "android.settings.NOTIFICATION_SETTINGS"),
            Triple("Rahatsız etmeyin", "dnd do not disturb sessiz mod odak", "android.settings.ZEN_MODE_SETTINGS"),
            Triple("Pil", "battery şarj güç tasarrufu", Intent.ACTION_POWER_USAGE_SUMMARY),
            Triple("Pil tasarrufu", "battery saver güç", Settings.ACTION_BATTERY_SAVER_SETTINGS),
            Triple("Depolama", "storage hafıza alan boş yer", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            Triple("Uygulamalar", "apps uygulama yönet kaldır sil", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS),
            Triple("Varsayılan uygulamalar", "default apps tarayıcı ana ekran başlatıcı launcher", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Triple("Ana ekran uygulaması", "launcher başlatıcı home varsayılan", Settings.ACTION_HOME_SETTINGS),
            Triple("Güvenlik", "security ekran kilidi parmak izi yüz şifre pin desen", Settings.ACTION_SECURITY_SETTINGS),
            Triple("Gizlilik", "privacy izinler izin yöneticisi", Settings.ACTION_PRIVACY_SETTINGS),
            Triple("Hesaplar", "accounts google hesap senkronizasyon sync", Settings.ACTION_SYNC_SETTINGS),
            Triple("Tarih ve saat", "date time saat dilimi zaman", Settings.ACTION_DATE_SETTINGS),
            Triple("Dil", "language locale türkçe ingilizce", Settings.ACTION_LOCALE_SETTINGS),
            Triple("Klavye", "keyboard giriş yöntemi gboard yazma", Settings.ACTION_INPUT_METHOD_SETTINGS),
            Triple("Erişilebilirlik", "accessibility talkback büyütme", Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Triple("Yayın", "cast ekran yansıtma chromecast tv", Settings.ACTION_CAST_SETTINGS),
            Triple("Yazdırma", "print yazıcı", Settings.ACTION_PRINT_SETTINGS),
            Triple("Duvar kağıdı", "wallpaper arka plan", Intent.ACTION_SET_WALLPAPER),
            Triple("Telefon hakkında", "about sürüm android güncelleme imei model", Settings.ACTION_DEVICE_INFO_SETTINGS),
            Triple("Geliştirici seçenekleri", "developer usb hata ayıklama debugging", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Triple("Tüm telefon ayarları", "settings ayarlar", Settings.ACTION_SETTINGS),
        )
    }
}

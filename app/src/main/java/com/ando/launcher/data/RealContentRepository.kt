package com.ando.launcher.data

import android.content.ComponentName
import android.provider.Settings
import com.ando.launcher.notifications.AiChatStore
import com.ando.launcher.notifications.AiChatSnapshot
import com.ando.launcher.notifications.launch
import com.ando.launcher.notifications.fireQuietly
import com.ando.launcher.notifications.ChatSentStore
import com.ando.launcher.notifications.AndoScreenReaderService
import android.Manifest
import android.app.AppOpsManager
import android.app.Notification
import android.app.RemoteInput
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.telephony.SmsManager
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SystemUpdate
import com.ando.launcher.update.Updater
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PhotoLibrary
import com.ando.launcher.model.EntryAction
import com.ando.launcher.model.PermissionItem
import com.ando.launcher.model.ReplySpec
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Telephony
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.ando.launcher.model.CallKind
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.EntryContent
import com.ando.launcher.model.FileCategory
import com.ando.launcher.model.QuickAction
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.notifications.CapturedNotification
import com.ando.launcher.notifications.MediaHistoryStore
import com.ando.launcher.notifications.NotificationStore
import com.ando.launcher.util.toImageBitmap
import java.io.File
import java.util.concurrent.TimeUnit

/** Sentinel for the notification-access special permission (it isn't a normal runtime
 *  permission, so it can't be requested the usual way). */
const val NOTIFICATION_ACCESS = "notification_access"

/** Sentinel for the "All files access" special permission the Files entries need on Android 11+. */
const val MANAGE_STORAGE_ACCESS = "manage_storage_access"

/** Sentinel for the "Usage access" special permission used for AI-app usage sessions. */
const val USAGE_ACCESS = "usage_access"

/** Sentinel rows of the permission centre that map to more than one runtime permission. */
/** Sentinel for "install unknown apps", which the self-updater needs. */
const val INSTALL_ACCESS = "install_access"

/** Accessibility service that reads the open AI conversation. */
const val SCREEN_READER_ACCESS = "screen_reader_access"

const val PERM_PHOTOS = "perm_photos"
const val PERM_SMS = "perm_sms"

private val AI_APP_IDS = setOf("chatgpt", "claude", "gemini")
private val SELF_NAMES = setOf("siz", "sen", "ben", "you", "me")
private const val YOUTUBE = "com.google.android.youtube"

private val KNOWN_BANKS = setOf(
    "com.garanti.cepsubesi", "com.ziraat.ziraatmobil", "com.ykb.android", "com.akbank.android.apps.akbank_direkt",
    "com.pozitron.iscep", "com.vakifbank.mobile", "com.finansbank.mobile.cepsube", "com.teb", "com.denizbank.mobildeniz",
    "com.tmobtech.halkbank", "com.ingbank.mobil", "finansbank.enpara", "com.kuveytturk.mobil", "tr.com.hsbc.hsbcturkey",
    "com.magiclick.odeabank", "com.fibabanka.mobile", "com.albarakaturk.mobil", "com.mobillium.papara",
)
private val APP_SELF_TITLES = listOf("WhatsApp", "Telegram", "Signal")
private val CHAT_APP_IDS = setOf("whatsapp", "telegram")
/** WhatsApp's "(3 mesaj)" / "(2 new messages)" counter after a chat's name. */
private val CHAT_COUNTER = Regex("\\s*\\((\\d+)\\s*(?:yeni\\s+)?(?:mesaj|messages?|new messages?)\\)\\s*$", RegexOption.IGNORE_CASE)
private const val CHROME = "com.android.chrome"
private val CHROME_STATUS = Regex("(?i)(görüntülenmeye hazır|görüntülemeye hazır|ready to view|ready to be viewed)")
private val SOCIAL_APP_IDS = setOf("x", "reddit")
/** Kinds of notification that are news of something, never waiting for you (see waitsForYou). */
private val NOT_WAITING_KINDS = setOf("like", "live", "post", "suggestion", "promo", "news", "newsletter", "update")
/** Kinds that wait for you while they show: a message, a code, a mention, a request, a reminder. */
private val WAITING_KINDS = setOf("message", "security", "mention", "follow", "reminder")
/** Android's own categories that ask something of you: a missed call, an event, an alarm, a reminder. */
private val WAITING_CATEGORIES = setOf("missed_call", "event", "reminder", "alarm", "call", "email")

private const val INSTAGRAM = "com.instagram.android"

/** The habit app last worked out: when, for which hour, which app. */
@Volatile private var HABIT_CACHE: Triple<Long, Int, String?> = Triple(0L, -1, null)

/** Social apps Ando has no catalog entry for: their notices are people (a follow, a like), shown with their picture. */
private val SOCIAL_PACKAGES = setOf(
    INSTAGRAM, "com.instagram.barcelona", "com.facebook.katana", "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill", "com.linkedin.android",
)

/** "kullanici.adi seni takip etmeye başladı" / "username started following you". */
private val NEW_FOLLOWER = Regex("""(?:^|\s)@?([A-Za-z0-9._]{2,30})(?:\s+adlı kullanıcı)?\s+(?:seni takip etmeye başladı|seni takip etti|started following you|followed you)""", RegexOption.IGNORE_CASE)

private val OTP_HINT = Regex("(?i)(kod|code|şifre|sifre|doğrulama|dogrulama|otp|verification|parola|pin)")
private val OTP_DIGITS = Regex("(?<!\\d)(\\d{4,8})(?!\\d)")

/**
 * Turns real, on-device signals (installed apps' notifications, AI-app usage sessions,
 * MediaStore, the call log, SMS, files, Spotify's play history) into one flat,
 * chronologically sorted [TimelineEntry] feed. Each entry carries a typed [EntryContent]
 * so the UI can draw every kind of content its own way. Nothing gathered here leaves the device.
 */
class RealContentRepository(private val context: Context) {

    private val packageManager = context.packageManager

    fun isNotificationAccessEnabled(): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun hasUsageAccess(): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun hasAnyAiAppInstalled(): Boolean =
        AppCatalog.notificationApps.filter { it.id in AI_APP_IDS }.any { e -> e.packageCandidates.any { isInstalled(it) } }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasFilesAccess(): Boolean = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()

    /** The runtime permissions behind a permission-centre row (empty for Settings-only ones). */
    fun runtimePermissionsFor(id: String): List<String> = when (id) {
        PERM_PHOTOS -> listOf(mediaPermission, videoPermission).distinct()
        PERM_SMS -> listOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)
        NOTIFICATION_ACCESS, USAGE_ACCESS, MANAGE_STORAGE_ACCESS, INSTALL_ACCESS, SCREEN_READER_ACCESS -> emptyList()
        else -> listOf(id)
    }

    /**
     * Whether a permission is offered at all: the Play version has no SMS, call log, all-files,
     * screen reading or self-update, and with "Tamamen cihazda" there is no weather to locate.
     */
    private fun offeredHere(id: String): Boolean {
        val play = Privacy.playBuild
        return when (id) {
            SCREEN_READER_ACCESS, Manifest.permission.READ_CALL_LOG, PERM_SMS, MANAGE_STORAGE_ACCESS -> !play
            // Installing a new version is offered with "Tamamen cihazda" too: a tap on the version line still updates.
            INSTALL_ACCESS -> !play
            Manifest.permission.ACCESS_COARSE_LOCATION -> !play && Privacy.networkAllowed()
            else -> true
        }
    }

    fun buildPermissionItems(): List<PermissionItem> = listOf(
        PermissionItem(NOTIFICATION_ACCESS, "Bildirimler", "Mesajlar, canlı bildirimler, müzik", Icons.Filled.NotificationsActive, Color(0xFFF2542D), isNotificationAccessEnabled()),
        PermissionItem(Manifest.permission.RECORD_AUDIO, "Mikrofon", "Sesle yanıt yazmak için", Icons.Filled.Mic, Color(0xFFE0382B), hasPermission(Manifest.permission.RECORD_AUDIO)),
        PermissionItem(USAGE_ACCESS, "Kullanım erişimi", "Claude, ChatGPT, Gemini oturumları", Icons.Filled.AutoAwesome, Color(0xFFDA7756), hasUsageAccess()),
        PermissionItem(SCREEN_READER_ACCESS, "Sohbet içeriği", screenReaderNote(), Icons.Filled.AutoAwesome, Color(0xFF7B5CFA), hasScreenReader() && !screenReaderStalled()),
        PermissionItem(PERM_PHOTOS, "Fotoğraflar", "Son çekilenler, ekran görüntüleri ve videolar", Icons.Filled.PhotoLibrary, Color(0xFFF5A623), hasPermission(mediaPermission) && hasPermission(videoPermission)),
        PermissionItem(Manifest.permission.READ_CALL_LOG, "Arama kaydı", "Gelen, giden, cevapsız aramalar", Icons.Filled.Call, Color(0xFF18A058), hasPermission(Manifest.permission.READ_CALL_LOG)),
        PermissionItem(PERM_SMS, "SMS", "Mesajlar, doğrulama kodları, SMS ile yanıt", Icons.Rounded.Sms, Color(0xFF2470F0), hasPermission(Manifest.permission.READ_SMS) && hasPermission(Manifest.permission.SEND_SMS)),
        PermissionItem(Manifest.permission.READ_CONTACTS, "Kişiler", "Aramada kişileri, numaraları, notları bulmak için", Icons.Filled.Person, Color(0xFF0E9AA7), hasPermission(Manifest.permission.READ_CONTACTS)),
        PermissionItem(Manifest.permission.ACCESS_COARSE_LOCATION, "Konum", "Hava durumu kartı için (yaklaşık konum)", Icons.Filled.LocationOn, Color(0xFF2E9BF0), hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)),
        PermissionItem(Manifest.permission.READ_CALENDAR, "Takvim", "Aramada etkinlikleri bulmak için", Icons.Filled.Event, Color(0xFFEA4335), hasPermission(Manifest.permission.READ_CALENDAR)),
        PermissionItem(MANAGE_STORAGE_ACCESS, "Dosyalar", "İndirilenler ve belgeler", Icons.Filled.FolderOpen, Color(0xFFE89A0C), hasFilesAccess()),
        PermissionItem(INSTALL_ACCESS, "Otomatik güncelleme", "Yeni sürümleri kendiliğinden kurar", Icons.Filled.SystemUpdate, Color(0xFF7B5CFA), Updater.canInstall(context)),
    ).filter { offeredHere(it.id) }

    /** Real name + icon of any installed app (used for live notification cards). */
    fun appIdentity(packageName: String): Pair<String, ImageBitmap?> = realAppIdentity(packageName, packageName)

    fun accentFor(packageName: String): Color? =
        AppCatalog.notificationApps.firstOrNull { packageName in it.packageCandidates }?.accent

    fun launchApp(packageName: String) = launchPackage(packageName)

    /** The AI app used most recently (Claude, ChatGPT, Gemini): its package, name and icon. */
    /** WhatsApp (or WhatsApp Business), for its button at the bottom left. */
    /**
     * The dock's messaging button: of the messaging apps (WhatsApp, the phone's Messages, Telegram,
     * Signal, Messenger...), the one opened last; WhatsApp until one has been used.
     */
    fun whatsAppApp(): Triple<String, String, ImageBitmap?>? {
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val candidates = (listOf("com.whatsapp", "com.whatsapp.w4b") + listOfNotNull(sms) + MESSAGING_APPS)
            .distinct().filter { isInstalled(it) && packageManager.getLaunchIntentForPackage(it) != null }
        if (candidates.isEmpty()) return null
        val used = LastUse.map(context, 14)
        val pkg = candidates.filter { (used[it] ?: 0L) > 0L }.maxByOrNull { used[it] ?: 0L }
            ?: candidates.first()
        val (name, icon) = realAppIdentity(pkg, pkg)
        return Triple(pkg, name, icon)
    }

    fun lastAiApp(): Triple<String, String, ImageBitmap?>? {
        val installed = AppCatalog.notificationApps.filter { it.id in AI_APP_IDS }
            .mapNotNull { e -> e.packageCandidates.firstOrNull { isInstalled(it) && packageManager.getLaunchIntentForPackage(it) != null } }
        if (installed.isEmpty()) return null
        val used = LastUse.map(context, 14)
        val chats = AiChatStore.byPackage.value
        fun lastUse(pkg: String): Long = maxOf(
            used[pkg] ?: 0L,
            chats[pkg].orEmpty().maxOfOrNull { it.updatedMillis } ?: 0L,
        )
        val pkg = installed.maxByOrNull { lastUse(it) } ?: return null
        val (name, icon) = realAppIdentity(pkg, pkg)
        return Triple(pkg, name, icon)
    }

    // ---- acting without opening the app ----

    private fun sendNotificationReply(action: Notification.Action, text: String): Boolean = runCatching {
        val inputs = action.remoteInputs ?: return false
        val intent = Intent()
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, text) }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        action.actionIntent.send(context, 0, intent)
        true
    }.getOrDefault(false)

    private fun sendSms(number: String, text: String): Boolean = runCatching {
        if (!hasPermission(Manifest.permission.SEND_SMS)) return false
        val manager = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        manager.sendMultipartTextMessage(number, null, manager.divideMessage(text), null, null)
        true
    }.getOrDefault(false)

    private fun smsReply(number: String?, chips: List<String> = emptyList()): ReplySpec? {
        if (number.isNullOrBlank() || number.count { it.isDigit() } < 7 || number.any { it.isLetter() }) return null
        if (!hasPermission(Manifest.permission.SEND_SMS)) return null
        return ReplySpec("SMS ile yanıtla…", chips, "SMS gönderildi") { sendSms(number, it) }
    }

    /** AI apps accept no inline reply, so the dictated question is handed to the app itself. */
    /**
     * Sends [text] inside the conversation called [title] when the screen reader is on: the app
     * is opened, the conversation found, the message typed and sent, then the phone returns home.
     * Without it (or without a title) the app gets the text as a new chat, as before.
     */
    private fun askAiInChat(packageName: String, title: String?, text: String, opener: (() -> Unit)? = null): Boolean {
        if (title.isNullOrBlank() || !AndoScreenReaderService.isRunning()) return askAi(packageName, text)
        // In the background: the app does its work under a picture of the home screen.
        com.ando.launcher.notifications.HomeSnapshot.capture { snapshot ->
            AndoScreenReaderService.sendInConversation(packageName, title, text, snapshot) {
                if (opener != null) opener() else launchPackage(packageName)
            }
        }
        return true
    }

    /** Starts an app's shortcut (e.g. one WhatsApp chat); only the default home app may. */
    private fun openShortcut(packageName: String, shortcutId: String?): Boolean {
        if (shortcutId.isNullOrBlank()) return false
        return runCatching {
            val launcherApps = context.getSystemService(android.content.pm.LauncherApps::class.java)
            if (!launcherApps.hasShortcutHostPermission()) return false
            launcherApps.startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
            true
        }.getOrDefault(false)
    }

    /** The track itself in Spotify (its search, which lists the song first), else the app. */
    private fun openTrack(packageName: String, title: String, artist: String) {
        if (packageName == YOUTUBE) {
            resumeYouTube(title)
            return
        }
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        val opened = packageName == "com.spotify.music" && runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(query)))
                    .setPackage(packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!opened) launchPackage(packageName)
    }

    /**
     * Back to the video you were watching: while YouTube still holds it (paused, in the
     * background) it simply plays on in the app; otherwise YouTube searches for it, and
     * opening it there continues where you left off.
     */
    private fun resumeYouTube(title: String) {
        val session = runCatching {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
            manager.getActiveSessions(ComponentName(context, com.ando.launcher.notifications.AndoNotificationListenerService::class.java))
                .firstOrNull { it.packageName == YOUTUBE && it.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) == title }
        }.getOrNull()
        if (session != null) {
            runCatching { session.transportControls.play() }
            launchPackage(YOUTUBE)
            return
        }
        val searched = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE)
                    .putExtra(android.app.SearchManager.QUERY, title)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess || runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(title)))
                    .setPackage(YOUTUBE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!searched) launchPackage(YOUTUBE)
    }

    /**
     * What was said into the middle button. Requests the phone can do itself are done here
     * (a ride in Uber, a place on the map, a call, an app opened, food ordered by search);
     * anything else goes to Claude as a new chat, where your account's connectors can act on it.
     * Returns what was done, for the line under the button.
     */
    fun runVoiceCommand(spoken: String): String {
        val tr = java.util.Locale("tr")
        val text = spoken.trim().replace('’', '\'')
        val low = text.lowercase(tr)
        fun strip(vararg words: String): String {
            var out = " $low "
            words.forEach { w ->
                // Short words only with an apostrophe ending ("en" must not eat "enerji"); longer ones with a few letters ("taksiyi").
                val ending = if (w.length <= 3) "('[a-zçğıöşü]*)?" else "('?[a-zçğıöşü]{0,4})?"
                out = out.replace(Regex("(?i)(?<=\\s)" + Regex.escape(w) + ending + "(?=\\s)"), " ")
            }
            return out.replace(Regex("\\s+"), " ").trim()
        }
        val launchable = runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        }.getOrDefault(emptyList()).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.distinctBy { it.first }

        // A getting-around app named (Martı, BiTaksi, Bolt, Yandex Go...): it opens. Uber goes on below,
        // where the place said becomes the destination.
        val mobility = MobilityApps.installed(context)
        mobility.firstOrNull { (pkg, label) ->
            pkg != "com.ubercab" && label.lowercase(tr).let { l -> l.length >= 3 && Regex("(?<![\\p{L}])" + Regex.escape(l)).containsMatchIn(low) }
        }?.let { (pkg, label) ->
            if (launchFirst(pkg)) return "$label açıldı"
        }
        // A ride: Uber with the place said as the destination.
        if (Regex("\\b(uber|taksi|taxi)").containsMatchIn(low) && isInstalled("com.ubercab")) {
            val place = strip("uber", "taksi", "taxi", "çağır", "cagir", "bana", "bir", "lütfen", "istiyorum", "git", "gitmek")
            val uri = if (place.isBlank()) "uber://?action=setPickup&pickup=my_location"
            else "uber://?action=setPickup&pickup=my_location&dropoff[formatted_address]=" + Uri.encode(place)
            if (runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
                return if (place.isBlank()) "Uber açıldı" else "Uber: $place"
            }
        }
        // A ride or a scooter with no app named: the ride app used last (not a map).
        if (Regex("\\b(taksi|taxi|scooter|skuter)").containsMatchIn(low)) {
            val rides = mobility.map { it.first }.filter { it !in MAP_APPS }
            val used = LastUse.map(context, 60)
            val pick = rides.maxByOrNull { used[it] ?: 0L }
            val label = mobility.firstOrNull { it.first == pick }?.second
            if (pick != null && launchFirst(pick)) return "$label açıldı"
        }
        // Directions somewhere.
        if (Regex("(yol tarifi|navigasyon|beni .*götür|nasıl giderim)").containsMatchIn(low)) {
            val place = strip("yol", "tarifi", "navigasyon", "beni", "götür", "nasıl", "giderim", "bana", "ver", "başlat")
            if (place.isNotBlank() && runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(place))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
            ) return "Yol tarifi: $place"
        }
        // A place nearby, on the map.
        if (Regex("(yakın|nerede|haritada|civar|etraf)").containsMatchIn(low)) {
            val place = strip("en", "yakın", "yakındaki", "yakınımdaki", "yakınlardaki", "bana", "göster", "bul", "nerede", "haritada", "civardaki", "etraftaki", "bir", "var", "mı", "mi")
            if (place.isNotBlank() && runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
            ) return "Haritada: $place"
        }
        // A call: "Ali'yi ara" — the dialer opens with the number, you press call.
        Regex("^(.+?)('?(yı|yi|yu|yü|ı|i|u|ü))?\\s+(ara|arar mısın|araması|telefon et)\\b").find(low)?.let { m ->
            val who = m.groupValues[1].trim()
            phoneNumberFor(who)?.let { number ->
                safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
                return "Aranacak: ${who.replaceFirstChar { it.titlecase(tr) }}"
            }
        }
        // Food or shopping in a named app: the app opens, what to look for is on the clipboard.
        val orderApps = listOf("getir" to "com.getir", "yemeksepeti" to "com.inovel.app.yemeksepeti", "trendyol" to "trendyol.com", "migros" to "com.inomera.sm")
        orderApps.firstOrNull { (word, pkg) -> word in low && isInstalled(pkg) }?.let { (word, pkg) ->
            val what = strip(word, "den", "dan", "sipariş", "siparişi", "ver", "söyle", "al", "bana", "bir", "tane", "lütfen", "ısmarla")
            if (what.isNotBlank()) runCatching {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Ando", what))
            }
            launchPackage(pkg)
            return if (what.isBlank()) "${word.replaceFirstChar { it.titlecase(tr) }} açıldı" else "${word.replaceFirstChar { it.titlecase(tr) }}: \"$what\" panoda, arama kutusuna yapıştır"
        }
        // An app by its name, alone or with "aç" ("Spotify", "Spotify'ı aç", "YouTube uygulamasını aç").
        run {
            val name = low
                .replace(Regex("\\s+(uygulamasını|uygulaması|uygulamayı)?\\s*(aç|başlat|açar mısın|açsana)\\s*$"), "")
                .replace(Regex("\\s+(uygulamasını|uygulaması)$"), "")
                .trim().trimEnd('.', '!', '?')
            if (name.length < 2 || name.split(' ').size > 4) return@run
            val bare = name.substringBefore('\'')
            fun labelOf(p: Pair<String, String>) = p.second.lowercase(tr)
            val app = launchable.firstOrNull { labelOf(it) == name || labelOf(it) == bare }
                // The recogniser glues the ending on ("spotifyı"): a label the words start with.
                ?: launchable.filter { labelOf(it).length >= 3 && (bare.startsWith(labelOf(it)) && bare.length - labelOf(it).length <= 3) }
                    .maxByOrNull { labelOf(it).length }
                ?: launchable.firstOrNull { bare.length >= 4 && labelOf(it).startsWith(bare) }
            if (app != null) {
                launchPackage(app.first)
                return "${app.second} açıldı"
            }
        }
        // "Tamamen cihazda": what the phone cannot do itself stays here, nothing is handed on.
        if (!Privacy.handoffAllowed()) return "Bunu telefonda yapamıyorum"
        // Everything else: Claude, as a new chat.
        val claude = "com.anthropic.claude".takeIf { isInstalled(it) } ?: lastAiApp()?.first
        if (claude != null) {
            askAiNewChat(claude, text)
            return if (claude == "com.anthropic.claude") "Claude'a gönderildi" else "Gönderildi"
        }
        webSearch(text)
        return "Web'de aranıyor"
    }

    /**
     * A Google search carried out, not just typed in: the results page itself, in the Google app
     * when it takes such links, else in the browser. (The system's "web search" often only opens
     * the search box with the words in it.)
     */
    fun webSearch(query: String) {
        val text = query.trim()
        if (text.isNotEmpty()) {
            val results = Uri.parse("https://www.google.com/search?q=" + Uri.encode(text))
            fun open(pkg: String?) = runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, results).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (open("com.google.android.googlequicksearchbox") || open(null)) return
        }
        safeStart(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, text))
    }

    /** Today's weather where the phone is, or a hint to allow location. */
    private fun weatherContent(): EntryContent.Generic? {
        if (!Privacy.networkAllowed()) return null
        if (!WeatherStore.hasLocation(context)) return EntryContent.Generic("Hava durumu", "Görmek için Ayarlar'dan konum izni ver", weather = true)
        val w = WeatherStore.current(context) ?: return null
        val range = if (w.high != null && w.low != null) "En yüksek ${w.high}° · en düşük ${w.low}°" else ""
        return EntryContent.Generic(w.condition, range, weather = true, temperature = w.temperature)
    }

    /** A notification button: background ones ("Okundu", "Arşivle") fire quietly, the rest open their screen. */
    private fun notificationAction(button: com.ando.launcher.notifications.NotificationButton): EntryAction {
        if (com.ando.launcher.notifications.isDismissLabel(button.label)) {
            return EntryAction(button.label, dismiss = true) { button.intent.fireQuietly() }
        }
        val done = com.ando.launcher.notifications.quietDoneLabel(button.label)
        return if (done != null) {
            EntryAction(button.label, done) { button.intent.fireQuietly() }
        } else {
            EntryAction(button.label) { button.intent.launch() }
        }
    }

    /**
     * An e-mail card's buttons: no "Yanıtla" (the card's own box answers), archive, delete and
     * read as small icon buttons, and "Abonelikten çık", done in the background in the mail app.
     */
    private fun mailActions(packageName: String, n: CapturedNotification): List<EntryAction> {
        val buttons = n.actions
        val open = n.contentIntent
        val tr = java.util.Locale("tr")
        val reply = Regex("yanıtla|cevapla|reply")
        val out = buttons.filterNot { reply.containsMatchIn(it.label.lowercase(tr)) }.map { button ->
            val l = button.label.lowercase(tr)
            val icon = when {
                Regex("arşiv|archive").containsMatchIn(l) -> Icons.Outlined.Archive
                Regex("^sil|delete|çöp|trash").containsMatchIn(l) -> Icons.Outlined.Delete
                Regex("okundu|okunmuş|read").containsMatchIn(l) -> Icons.Outlined.DoneAll
                else -> null
            }
            val action = notificationAction(button)
            if (icon != null) action.copy(icon = icon) else action
        }.toMutableList()
        val prefs = com.ando.launcher.notifications.NotificationPrefs
        val sender = n.title.trim()
        if (open != null && sender.isNotEmpty()) {
            // This sender: its own unsubscribe pressed, and its mails no longer in the feed.
            out += EntryAction("Abonelikten çık: $sender", done = "Abonelikten çıkılıyor", icon = Icons.Outlined.Block, inMenu = true) {
                prefs.setChannelMuted(context, packageName, prefs.senderId(sender), true)
                unsubscribeMail(packageName, open)
            }
        }
        // The whole smart category (campaigns, newsletters...): every sender of it now in the
        // mail app's notifications, one after another, and the category kept out of the feed.
        val kind = com.ando.launcher.notifications.NotificationKinds.classify(n)
        if (kind.id != "message" && kind.id != "security") {
            out += EntryAction("Abonelikten çık: tüm ${kind.name}", done = "Abonelikten çıkılıyor", icon = Icons.Outlined.Block, inMenu = true) {
                unsubscribeCategory(packageName, kind)
            }
        }
        return out
    }

    /** Every sender of [kind] in [packageName]'s mail notifications, unsubscribed one by one. */
    private fun unsubscribeCategory(packageName: String, kind: com.ando.launcher.notifications.NotificationKinds.Kind) {
        val toast = { text: String -> android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show() }
        val tr = java.util.Locale("tr")
        val prefs = com.ando.launcher.notifications.NotificationPrefs
        val targets = NotificationStore.byPackage.value[packageName].orEmpty()
            .filter { it.contentIntent != null && it.title.isNotBlank() && com.ando.launcher.notifications.NotificationKinds.classify(it).id == kind.id }
            .distinctBy { it.title.trim().lowercase(tr) }
        prefs.setChannelMuted(context, packageName, prefs.KIND_PREFIX + kind.id, true)
        if (!AndoScreenReaderService.isRunning()) {
            toast("${kind.name} artık akışta görünmeyecek. Abonelikten çıkmak için e-postaları tek tek açman gerekiyor.")
            return
        }
        if (targets.isEmpty()) {
            toast("${kind.name} artık akışta görünmeyecek")
            return
        }
        toast("${targets.size} göndericiden abonelikten çıkılıyor…")
        fun next(i: Int, ok: Int) {
            if (i >= targets.size) {
                toast(if (ok == targets.size) "$ok göndericiden abonelikten çıkıldı" else "$ok/${targets.size} göndericiden çıkıldı; diğerleri web sayfası istiyor")
                return
            }
            val target = targets[i]
            com.ando.launcher.notifications.HomeSnapshot.capture { snapshot ->
                val started = AndoScreenReaderService.unsubscribeMail(packageName, snapshot, { target.contentIntent?.fireQuietly() }) { done ->
                    if (done) prefs.setChannelMuted(context, packageName, prefs.senderId(target.title), true)
                    next(i + 1, ok + if (done) 1 else 0)
                }
                if (!started) next(targets.size, ok)
            }
        }
        next(0, 0)
    }

    /** "Abonelikten çık": the mail opened under home's picture, its own unsubscribe pressed, back home. */
    private fun unsubscribeMail(packageName: String, open: android.app.PendingIntent) {
        val toast = { text: String -> android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show() }
        if (!AndoScreenReaderService.isRunning()) {
            // Without the screen reader it cannot be pressed for you: the mail opens instead.
            open.launch()
            toast("E-postada \"Abonelikten çık\"a dokun")
            return
        }
        com.ando.launcher.notifications.HomeSnapshot.capture { snapshot ->
            AndoScreenReaderService.unsubscribeMail(packageName, snapshot, { open.fireQuietly() }) { ok ->
                toast(if (ok) "Abonelikten çıkıldı" else "Abonelikten çıkılamadı: e-postada bağlantı yok ya da web sayfası istiyor")
            }
        }
    }

    private fun isWeatherApp(pkg: String, name: String): Boolean {
        val l = (pkg + " " + name).lowercase(java.util.Locale("tr"))
        return "weather" in l || "hava" in l || "meteo" in l || "accuweather" in l || "forecast" in l || pkg == "com.sec.android.daemonapp"
    }

    /** A saved contact's number, by (the start of) their name. */
    private fun phoneNumberFor(name: String): String? = runCatching {
        if (name.isBlank()) return null
        context.contentResolver.query(
            android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("$name%"),
            "${android.provider.ContactsContract.CommonDataKinds.Phone.TIMES_CONTACTED} DESC",
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** [text] (said into the AI button) as a new chat in that app, sent there when the screen reader is on. */
    fun askAiNewChat(packageName: String, text: String) {
        if (!AndoScreenReaderService.isRunning()) {
            askAi(packageName, text)
            // Without screen reading Ando can put the words in the app but cannot press send.
            if (!Privacy.playBuild) runCatching {
                android.widget.Toast.makeText(context, "Kendiliğinden göndermek için İzinler'den \"Sohbet içeriği\"ni aç", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        val shared = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.isSuccess
        if (!shared) launchPackage(packageName)
        AndoScreenReaderService.sendNewChat(packageName, text, shared)
    }

    private fun askAi(packageName: String, text: String): Boolean {
        val shared = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.isSuccess
        if (shared) return true
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Ando", text))
        }
        launchPackage(packageName)
        return true
    }

    private fun shareUri(uri: Uri, mime: String) {
        safeStart(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                null,
            ),
        )
    }

    // ---- suggestions, while home has no cards ----

    /**
     * Two or three things to do next, from what you did lately ([all]: the whole timeline, home's
     * choice not applied) and your habits: the AI conversation last worked on, the app you
     * usually open at this hour, the song or page left off, the person you write to most. Apps
     * switched off for home are not offered. Where too little is known, the camera and notes.
     */
    fun suggestions(all: List<TimelineEntry>, contacts: List<ContactAvatar>): List<com.ando.launcher.model.Suggestion> {
        val now = System.currentTimeMillis()
        val out = ArrayList<com.ando.launcher.model.Suggestion>()
        val apps = HashSet<String>()
        fun add(s: com.ando.launcher.model.Suggestion?) {
            if (s == null || out.size >= 3 || s.appName in apps || !HomeCards.appShown(s.appName)) return
            apps += s.appName
            out += s
        }
        fun fromEntry(e: TimelineEntry, title: String, detail: String) = com.ando.launcher.model.Suggestion(
            key = "sg-" + e.key, title = title, detail = "${e.appName} · $detail", appName = e.appName,
            icon = e.appIconBitmap, iconRes = e.appIcon, accent = e.accent, onClick = e.onClick ?: {},
        )
        val recent = all.filter { now - it.timestampMillis < TimeUnit.DAYS.toMillis(2) && it.onClick != null }
        // The AI conversation last worked on.
        recent.firstOrNull { it.content is EntryContent.AiConversation }?.let { e ->
            add(fromEntry(e, (e.content as EntryContent.AiConversation).title, "sohbete devam et"))
        }
        // The app opened most days around this hour.
        runCatching { habitApp() }.getOrNull()?.let { pkg ->
            val (name, icon) = realAppIdentity(pkg, pkg)
            add(
                com.ando.launcher.model.Suggestion(
                    key = "sg-habit-$pkg", title = name, detail = "Bu saatlerde sık açıyorsun", appName = name,
                    icon = icon, iconRes = null, accent = accentFor(pkg) ?: Color(0xFF7A7A88),
                    onClick = { launchPackage(pkg) },
                ),
            )
        }
        // The song or video left off.
        recent.firstOrNull { it.content is EntryContent.Track }?.let { e ->
            val track = e.content as EntryContent.Track
            add(fromEntry(e, track.title, if (track.video) "izlemeye devam et" else "kaldığın yerden dinle"))
        }
        // The page left open.
        recent.firstOrNull { it.key.startsWith("webvisit-") && it.content is EntryContent.Web }?.let { e ->
            add(fromEntry(e, (e.content as EntryContent.Web).title, "okumaya devam et"))
        }
        // The person you write to most.
        contacts.firstOrNull()?.let { c ->
            add(
                com.ando.launcher.model.Suggestion(
                    key = "sg-contact-${c.name}", title = c.name, detail = "WhatsApp · en çok yazıştığın", appName = "WhatsApp",
                    icon = c.avatar, iconRes = if (c.avatar == null) AppCatalog.whatsapp.fallbackIcon else null,
                    accent = AppCatalog.whatsapp.accent, round = c.avatar != null, onClick = c.onClick,
                ),
            )
        }
        // Too little known: a photo, a note.
        if (out.size < 2) {
            add(
                com.ando.launcher.model.Suggestion(
                    key = "sg-camera", title = "Fotoğraf çek", detail = "Kamera", appName = "Kamera",
                    icon = null, iconRes = AppCatalog.camera.fallbackIcon, accent = AppCatalog.camera.accent,
                    onClick = { openCameraCapture(video = false) },
                ),
            )
        }
        if (out.size < 2) {
            appBehind("notes")?.let { pkg ->
                val (name, icon) = realAppIdentity(pkg, pkg)
                add(
                    com.ando.launcher.model.Suggestion(
                        key = "sg-notes", title = "Not al", detail = name, appName = name,
                        icon = icon, iconRes = null, accent = accentFor(pkg) ?: Color(0xFFF4B400),
                        onClick = { launchPackage(pkg) },
                    ),
                )
            }
        }
        return out
    }

    /**
     * The app opened on the most days, over the last two weeks, within an hour of now (at least
     * three days); not Ando, the phone's settings or a home screen. Worked out once an hour.
     */
    private fun habitApp(): String? {
        if (!hasUsageAccess()) return null
        val cal = java.util.Calendar.getInstance()
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val now = System.currentTimeMillis()
        HABIT_CACHE.let { (at, h, pkg) -> if (h == hour && now - at < 30 * 60_000L) return pkg }
        val homes = runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        val skip = setOf(context.packageName, "com.android.settings", "com.android.systemui") + homes
        val days = HashMap<String, HashSet<Int>>()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(now - TimeUnit.DAYS.toMillis(14), now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType != 1) continue // ACTIVITY_RESUMED
            val pkg = event.packageName ?: continue
            if (pkg in skip) continue
            cal.timeInMillis = event.timeStamp
            val d = kotlin.math.abs(cal.get(java.util.Calendar.HOUR_OF_DAY) - hour).let { minOf(it, 24 - it) }
            if (d <= 1) days.getOrPut(pkg) { HashSet() } += cal.get(java.util.Calendar.DAY_OF_YEAR)
        }
        val best = days.entries
            .filter { it.value.size >= 3 && packageManager.getLaunchIntentForPackage(it.key) != null }
            .maxByOrNull { it.value.size }?.key
        HABIT_CACHE = Triple(now, hour, best)
        return best
    }

    // ---- the unified history feed ----

    fun buildTimeline(): List<TimelineEntry> {
        val entries = mutableListOf<TimelineEntry>()
        var notifications: Map<String, List<CapturedNotification>> = emptyMap()
        if (isNotificationAccessEnabled()) {
            // What the cards' "rahatsız etme" menus left out stays out.
            com.ando.launcher.notifications.NotificationPrefs.load(context)
            notifications = NotificationStore.byPackage.value.mapValues { (pkg, list) ->
                list.filterNot { n ->
                    // Ando's own kind for it (a like, a campaign, a delivery...), learnt for the menu.
                    val kind = com.ando.launcher.notifications.NotificationKinds.classify(n).id
                    com.ando.launcher.notifications.NotificationPrefs.noteKind(context, pkg, kind)
                    com.ando.launcher.notifications.NotificationPrefs.hides(pkg, n.channelId, kind, n.title)
                }
            }
            AppCatalog.notificationApps.forEach { entries += runCatching { buildNotificationEntries(it, notifications) }.getOrDefault(emptyList()) }
            entries += runCatching { buildOtherNotificationEntries(notifications) }.getOrDefault(emptyList())
        }
        // Messages you sent inside WhatsApp are no cards of their own: a chat's card is what still waits for you.
        // The AI apps' notifications are part of their conversation cards, which outlast them.
        val aiChats = runCatching { buildAiChatEntries(notifications) }.getOrDefault(emptyList())
        entries += aiChats
        if (hasUsageAccess()) {
            // A usage session says only "the app was open"; drop it when the conversation itself is known.
            // A conversation seen during or after a session already tells what that session was
            // (its card keeps the newest time), so the bare "Sohbet oturumu" card would be a duplicate.
            entries += runCatching { buildAiUsageEntries() }.getOrDefault(emptyList()).filterNot { session ->
                val start = (session.content as? EntryContent.AiUsage)?.startMillis ?: session.timestampMillis
                aiChats.any { it.appName == session.appName && it.timestampMillis >= start - 60_000 }
            }
        }
        entries += runCatching { buildWebVisitEntries() }.getOrDefault(emptyList())
        entries += runCatching { buildPhotosEntries() }.getOrDefault(emptyList())
        entries += runCatching { buildVideoEntries() }.getOrDefault(emptyList())
        entries += runCatching { buildFilesEntries() }.getOrDefault(emptyList())
        entries += runCatching { buildCallLogEntries() }.getOrDefault(emptyList())
        // SMS come as the messages app's own notifications (one chat card each, while unread); read
        // straight from the phone's SMS box only when Ando cannot see notifications.
        if (!isNotificationAccessEnabled()) entries += runCatching { buildSmsEntries() }.getOrDefault(emptyList())
        // Every other app you opened: one card each, unless the app already has a card from that visit.
        if (hasUsageAccess()) {
            entries += runCatching { buildAppUsageEntries() }.getOrDefault(emptyList()).filterNot { opened ->
                // Weather and Chrome visits carry other content: their start is their time.
                val start = (opened.content as? EntryContent.AppOpened)?.startMillis ?: opened.timestampMillis
                entries.any { it.appName == opened.appName && it.timestampMillis >= start - 60_000 }
            }
        }
        return collapseThreads(entries.distinctBy { it.key }.sortedByDescending { it.timestampMillis })
    }

    /** Pages seen in Chrome (read off its address bar while it was open), newest first. */
    private fun buildWebVisitEntries(): List<TimelineEntry> {
        val pkg = "com.android.chrome"
        if (!isInstalled(pkg)) return emptyList()
        val entry = AppCatalog.notificationApps.firstOrNull { pkg in it.packageCandidates } ?: return emptyList()
        val (name, iconBitmap) = realAppIdentity(pkg, entry.fallbackName)
        val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(3)
        return com.ando.launcher.notifications.WebVisitStore.visits.value.filter { it.atMillis >= since }.take(30).map { visit ->
            TimelineEntry(
                key = "webvisit-${visit.url}",
                appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                meta = relativeTime(visit.atMillis), timestampMillis = visit.atMillis,
                content = webContent(visit.url, visit.title),
                onClick = { if (!openWebPage(visit.url)) launchPackage(pkg) },
            )
        }
    }

    /**
     * A page's card: the title its tab shows (read off Chrome's screen, or else fetched from the
     * page itself), the site under it, and the site's favicon beside the title.
     */
    private fun webContent(url: String, captured: String): EntryContent.Web {
        val domain = webDomain(url)
        val seen = captured.trim()
        // What Chrome's screen gave may be just the address; then the page's own title is better.
        val addressLike = seen.isEmpty() || seen.equals(domain, ignoreCase = true) || (' ' !in seen && '.' in seen)
        val title = if (!addressLike) seen else PageInfoStore.title(context, url) ?: seen.ifEmpty { domain }
        return EntryContent.Web(title, if (title.equals(domain, ignoreCase = true)) "" else domain, PageInfoStore.favicon(context, url))
    }

    private fun webDomain(url: String): String =
        url.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')

    private fun openWebPage(url: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(CHROME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    /** Apps opened in the last two days (from usage access): the last visit to each. */
    private fun buildAppUsageEntries(): List<TimelineEntry> {
        // Messaging apps (WhatsApp, Telegram, Messages) never get a bare "opened" card: opening one
        // to read is not news, and a message still waiting for an answer has its own card.
        val messaging = AppCatalog.notificationApps.filter { it.id in CHAT_APP_IDS }.flatMap { it.packageCandidates } +
            AppCatalog.messages.packageCandidates +
            listOfNotNull(runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull())
        val skip = AppCatalog.notificationApps.filter { it.id in AI_APP_IDS }.flatMap { it.packageCandidates }.toSet() + context.packageName + messaging
        val last = HashMap<String, LongArray>()
        runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - TimeUnit.DAYS.toMillis(2), now)
            val openSince = HashMap<String, Long>()
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg in skip) continue
                when (event.eventType) {
                    1 -> if (pkg !in openSince) openSince[pkg] = event.timeStamp // ACTIVITY_RESUMED
                    2 -> openSince.remove(pkg)?.let { start -> // ACTIVITY_PAUSED
                        val previous = last[pkg]
                        // Leaving for a moment and coming back is still the same visit.
                        if (previous != null && start - previous[1] < 120_000) previous[1] = event.timeStamp else last[pkg] = longArrayOf(start, event.timeStamp)
                    }
                }
            }
        }
        return last.entries
            .filter { (pkg, span) -> span[1] - span[0] >= 3_000 && packageManager.getLaunchIntentForPackage(pkg) != null }
            .sortedByDescending { it.value[1] }
            .take(40)
            .map { (pkg, span) ->
                val (name, iconBitmap) = realAppIdentity(pkg, pkg)
                // Chrome: the card names the tab that was open (the last page seen up to then), never a blank card.
                val tab = if (pkg == CHROME) com.ando.launcher.notifications.WebVisitStore.visits.value.firstOrNull { it.atMillis <= span[1] + 60_000 } else null
                TimelineEntry(
                    key = "opened-$pkg",
                    appName = name, appIcon = null, appIconBitmap = iconBitmap, accent = accentFor(pkg) ?: Color(0xFF7A7A88),
                    meta = relativeTime(span[1]), timestampMillis = span[1],
                    content = when {
                        tab != null -> webContent(tab.url, tab.title)
                        isWeatherApp(pkg, name) -> weatherContent() ?: EntryContent.AppOpened(span[0], span[1])
                        else -> EntryContent.AppOpened(span[0], span[1], com.ando.launcher.notifications.AppPageStore.pageAt(context, pkg, span[0], span[1]))
                    },
                    onClick = { if (tab == null || !openWebPage(tab.url)) launchPackage(pkg) },
                )
            }
            // A Chrome visit whose tab is not known yet says nothing: left out.
            .filterNot { it.key == "opened-$CHROME" && it.content is EntryContent.AppOpened }
    }

    /** What an entry is "about": entries that share this are one conversation, caller, track or page. */
    private fun threadKey(entry: TimelineEntry): String = when (val c = entry.content) {
        is EntryContent.Chat -> "chat|${entry.appName}|${chatName(c.groupName ?: c.sender)}"
        is EntryContent.Sms -> if (c.otpCode != null) entry.key else "sms|${c.sender}"
        is EntryContent.AiChat -> "ai|${entry.appName}|${normTitle(c.title)}"
        is EntryContent.AiConversation -> "ai|${entry.appName}|${normTitle(c.title)}"
        is EntryContent.AiUsage -> "aiusage|${entry.appName}"
        is EntryContent.AppOpened -> "opened|${entry.appName}"
        is EntryContent.Email -> "mail|${c.sender}|${c.subject}"
        is EntryContent.Call -> "call|${c.name}"
        // The same song/video is one card, whether or not its artist/channel was known each time.
        is EntryContent.Track -> "track|${entry.appName}|${normTitle(c.title)}"
        is EntryContent.Web -> "web|${entry.appName}|${c.title}"
        is EntryContent.Place -> "place|${c.title}"
        is EntryContent.Social -> "social|${entry.appName}|${c.author}|${c.text}"
        // A weather app: one card, the latest forecast.
        is EntryContent.Generic -> if (c.weather) "weather|${entry.appName}" else "generic|${entry.appName}|${c.title}"
        is EntryContent.Photo, is EntryContent.FileItem, is EntryContent.Gallery -> entry.key
    }

    /**
     * One card per thread: the newest entry stands for the whole thread, sits where its latest
     * activity was, and (for chats and SMS) carries the last few messages so nothing is lost by
     * folding them together. [sorted] is newest first.
     */
    private fun collapseThreads(sorted: List<TimelineEntry>): List<TimelineEntry> {
        // A notification may carry a shortened chat title; fold it into the conversation it starts.
        val conversations = sorted.mapNotNull { e -> (e.content as? EntryContent.AiConversation)?.let { e.appName to normTitle(it.title) } }
        fun keyOf(e: TimelineEntry): String {
            val key = threadKey(e)
            val c = e.content as? EntryContent.AiChat ?: return key
            val t = normTitle(c.title)
            val match = conversations.firstOrNull { (app, title) ->
                app == e.appName && (title == t || (minOf(title.length, t.length) >= 12 && (title.startsWith(t) || t.startsWith(title))))
            }
            return match?.let { "ai|${it.first}|${it.second}" } ?: key
        }
        return sorted.groupBy { keyOf(it) }.map { (thread, group) ->
            // For an AI chat the conversation card (title, status, summary) stands for the thread.
            val newest = group.firstOrNull { it.content is EntryContent.AiConversation }
                ?.copy(timestampMillis = group.first().timestampMillis, meta = group.first().meta)
                ?: group.first()
            // A message you sent in WhatsApp itself has no text of its own (it is in ownReplies); the
            // last message you received is what the card shows, and only what you sent after it follows.
            val received = group.filterNot { it.content is EntryContent.Chat && (it.content as EntryContent.Chat).text.isBlank() }
            val lastReceived = received.firstOrNull { it.content is EntryContent.Chat }?.timestampMillis ?: Long.MIN_VALUE
            val shown = if (newest.content is EntryContent.Chat && received.isNotEmpty()) {
                received.first().copy(timestampMillis = newest.timestampMillis, meta = newest.meta)
            } else {
                newest
            }
            val recent = received.take(4).reversed()
            val content = when (val c = shown.content) {
                is EntryContent.Chat -> if (recent.size <= 1) c else c.copy(
                    text = recent.joinToString("\n") { e ->
                        val m = e.content as EntryContent.Chat
                        if (c.groupName != null) "${m.sender}: ${m.text}" else m.text
                    },
                )
                is EntryContent.Sms -> if (group.size == 1) c else c.copy(
                    text = recent.joinToString("\n") { (it.content as EntryContent.Sms).text },
                )
                // One card per song/video, with the picture and artist from whichever copy had them.
                is EntryContent.Track -> {
                    val copies = group.mapNotNull { it.content as? EntryContent.Track }
                    c.copy(
                        art = c.art ?: copies.firstNotNullOfOrNull { it.art },
                        artist = c.artist.ifBlank { copies.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty() },
                    )
                }
                else -> c
            }
            shown.copy(
                key = thread,
                content = content,
                ownReplies = group.reversed()
                    .filter { e -> !(e.content is EntryContent.Chat && (e.content as EntryContent.Chat).text.isBlank()) || e.timestampMillis > lastReceived }
                    .flatMap { it.ownReplies },
            )
        }.sortedByDescending { it.timestampMillis }
    }

    /**
     * A chat card's content: the chat's name (the group's, or the person's without WhatsApp's
     * "(3 mesaj)" counter), its picture, and its unread messages in order, each with who wrote it
     * in a group.
     */
    private fun chatContent(n: CapturedNotification, title: String): EntryContent.Chat {
        val counter = CHAT_COUNTER.find(title)?.groupValues?.get(1)?.toIntOrNull()
        val clean = title.replace(CHAT_COUNTER, "").trim()
        val group = n.isGroup || (n.conversationTitle != null && n.conversationTitle != clean && n.messages.mapNotNull { it.sender }.distinct().size > 1)
        // In a group the notification's title is often "Grup: Kişi"; the chat is the group.
        val chatName = (if (group) n.conversationTitle?.replace(CHAT_COUNTER, "")?.trim() else null)
            ?: clean.substringBefore(": ").ifBlank { clean }
        val lines = n.messages.ifEmpty {
            // No list of messages: the one line the notification shows, its sender split off in a group.
            val who = if (group) (clean.substringAfter(": ", "").ifBlank { null } ?: n.text.substringBefore(": ", "").takeIf { it.length in 1..40 && it != n.text }) else null
            val body = if (who != null && n.text.startsWith("$who: ")) n.text.removePrefix("$who: ") else n.text
            listOf(com.ando.launcher.model.ChatLine(who, body, n.whenMillis))
        }.filter { it.text.isNotBlank() }
        val unread = lines.count { !it.fromMe }.let { if (counter != null && counter > it) counter else it }
        return EntryContent.Chat(
            sender = chatName,
            text = lines.lastOrNull()?.text ?: n.text,
            avatar = n.avatar ?: if (group) null else AvatarCache.get(context, chatName),
            groupName = if (group) chatName else null,
            messages = lines,
            unread = unread,
        )
    }

    /** A chat's name without WhatsApp's "(3 mesaj)" / "(2 messages)" counter, for matching. */
    private fun chatName(name: String): String =
        name.replace(Regex("\\s*\\(\\d+\\s*(yeni\\s+)?(mesaj|messages?|new messages?)\\)\\s*$", RegexOption.IGNORE_CASE), "")
            .trim().lowercase(java.util.Locale("tr"))

    /**
     * Messages you sent inside WhatsApp itself (read off the chat screen), as entries that join
     * that chat's card: no text of their own, just the lines you sent ("Sen: …").
     */
    private fun buildSentChatEntries(): List<TimelineEntry> {
        val since = System.currentTimeMillis() - 3 * 24 * 60 * 60_000L
        return ChatSentStore.byPackage.value.flatMap { (pkg, chats) ->
            val entry = AppCatalog.notificationApps.firstOrNull { pkg in it.packageCandidates } ?: return@flatMap emptyList<TimelineEntry>()
            if (!isInstalled(pkg)) return@flatMap emptyList<TimelineEntry>()
            val (name, iconBitmap) = realAppIdentity(pkg, entry.fallbackName)
            chats.flatMap { chat ->
                chat.sent.filter { it.atMillis >= since }.map { message ->
                    TimelineEntry(
                        key = "sent-$pkg-${chat.title}-${message.atMillis}-${message.text.hashCode()}",
                        appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                        meta = relativeTime(message.atMillis), timestampMillis = message.atMillis,
                        content = EntryContent.Chat(sender = chat.title, text = "", avatar = AvatarCache.get(context, chat.title), groupName = null),
                        onClick = { launchPackage(pkg) },
                        ownReplies = listOf(message.text),
                    )
                }
            }
        }
    }

    private fun normTitle(text: String): String =
        text.trim().trimEnd('…', '.').trim().lowercase(java.util.Locale("tr")).replace(Regex("\\s+"), " ")

    /**
     * A social app's notice (a follow, a like, a comment): the person's picture, the words, the
     * post's picture; for a new Instagram follower also their name, counts and bio, read from
     * their public profile page.
     */
    private fun socialContent(pkg: String, name: String, n: CapturedNotification): EntryContent.Social {
        val avatar = n.avatar ?: com.ando.launcher.notifications.NotificationPictures.loadAvatar(context, pkg, n.whenMillis)
        val picture = n.picture ?: com.ando.launcher.notifications.NotificationPictures.load(context, pkg, n.whenMillis)
        val follower = if (pkg == INSTAGRAM) NEW_FOLLOWER.find(n.text)?.groupValues?.get(1) ?: NEW_FOLLOWER.find("${n.title} ${n.text}")?.groupValues?.get(1) else null
        val profile = follower?.let { PageInfoStore.instagramProfile(context, it) }
        val details = profile?.let { p ->
            listOfNotNull(
                p.name.takeIf { it.isNotBlank() },
                p.followers?.let { "$it takipçi" },
                p.posts?.let { "$it gönderi" },
            ).joinToString(" · ").ifBlank { null }
        }
        return EntryContent.Social(
            author = follower ?: n.title.ifBlank { name },
            text = n.text,
            avatar = avatar ?: profile?.picture,
            picture = picture,
            details = details,
            bio = profile?.bio?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Whether a notification still waits for you: it is still showing (not read or swiped away),
     * and it is something to answer or act on (a message, a mail that is not a newsletter, a code,
     * a mention, a request, a reminder, or a notice with its own button), not just news of
     * something (a like, a campaign, a new post, a payment made).
     */
    private fun waitsForYou(n: CapturedNotification, kindId: String): Boolean {
        if (n.key == null) return false
        if (kindId in NOT_WAITING_KINDS) return false
        if (n.isMessage || n.replyAction != null) return true
        if (kindId in WAITING_KINDS) return true
        if (n.category in WAITING_CATEGORIES) return true
        // Anything else: only with a button of its own that does something (not "Kapat").
        return n.actions.any { !com.ando.launcher.notifications.isDismissLabel(it.label) }
    }

    /**
     * Opens a card as a pop view over home, read from its notification, the app left shut: a chat
     * as its bubbles, anything else as its whole text and picture, with the app's buttons and its
     * reply box. False when it is something else (a code, a song) or there is nothing more to see
     * than the card already shows: then the caller opens the app as before.
     */
    private fun showPopView(
        name: String,
        icon: ImageBitmap?,
        accent: Color,
        n: CapturedNotification,
        content: EntryContent,
        actions: List<EntryAction>,
        openInApp: () -> Unit,
    ): Boolean {
        val reply = n.replyAction?.let { a -> { text: String -> sendNotificationReply(a, text) } }
        val time = relativeTime(n.whenMillis)
        val full = n.bigText?.trim()?.takeIf { it.length > n.text.trim().length } ?: n.text.trim()
        val view = when (content) {
            is EntryContent.Chat -> com.ando.launcher.ui.PopView(
                kind = com.ando.launcher.ui.PopKind.CHAT,
                appName = name, appIcon = icon, accent = accent,
                sender = content.groupName ?: content.sender, subject = "", body = content.text, time = time,
                actions = actions.filter { a -> !Regex("(?i)^(yanıtla|cevapla|reply)$").matches(a.label.trim()) },
                offered = n.smartReplies, reply = reply, openInApp = openInApp,
                avatar = content.avatar, messages = content.messages, group = content.groupName != null,
            )
            is EntryContent.Social -> com.ando.launcher.ui.PopView(
                kind = com.ando.launcher.ui.PopKind.NOTICE,
                appName = name, appIcon = icon, accent = accent,
                sender = content.author, subject = "",
                body = listOfNotNull(content.details, full.ifBlank { content.text }.takeIf { it.isNotBlank() }, content.bio).joinToString("\n\n"),
                time = time, actions = actions, offered = n.smartReplies, reply = reply, openInApp = openInApp,
                avatar = content.avatar, picture = content.picture,
            )
            is EntryContent.Generic -> {
                // Nothing beyond the card (no more text, picture, buttons or reply): just open the app.
                val more = full.length > n.text.trim().length || n.picture != null || reply != null || actions.any { !it.inMenu }
                if (!more) return false
                com.ando.launcher.ui.PopView(
                    kind = com.ando.launcher.ui.PopKind.NOTICE,
                    appName = name, appIcon = icon, accent = accent,
                    sender = content.title, subject = "", body = full, time = time,
                    actions = actions, offered = n.smartReplies, reply = reply, openInApp = openInApp,
                    avatar = n.avatar, picture = n.picture,
                )
            }
            else -> return false
        }
        com.ando.launcher.ui.PopViewer.show(view)
        return true
    }

    /** Notifications from every other app: one plain card each, with its reply box and buttons while they still work. */
    private fun buildOtherNotificationEntries(notifications: Map<String, List<CapturedNotification>>): List<TimelineEntry> {
        val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(3)
        val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        return notifications.filterKeys { it !in AppCatalog.trackedNotificationPackages && it != context.packageName }
            .flatMap { (pkg, list) ->
                if (!isInstalled(pkg)) return@flatMap emptyList()
                val (name, iconBitmap) = realAppIdentity(pkg, pkg)
                val social = pkg in SOCIAL_PACKAGES
                list.filter { it.whenMillis >= since }
                    // A message (Instagram DM, Messenger, Signal…) only while it is unread.
                    .filterNot { it.isMessage && it.key == null }
                    .take(10).map { n ->
                    // A message from a person (an Instagram DM, Messenger, Signal…) is a chat card:
                    // their picture, the conversation, and a reply box while the app allows answering.
                    val content: EntryContent = if (n.isMessage && pkg == defaultSms) {
                        // An SMS: a code shows as a code card, anything else as a chat.
                        val otp = if (OTP_HINT.containsMatchIn(n.text)) OTP_DIGITS.find(n.text)?.groupValues?.get(1) else null
                        if (otp != null) EntryContent.Sms(n.title.ifBlank { name }, n.text, outgoing = false, otpCode = otp)
                        else chatContent(n, n.title.ifBlank { name })
                    } else if (n.isMessage) {
                        chatContent(n, n.title.ifBlank { name })
                    } else if (social) {
                        socialContent(pkg, name, n)
                    } else {
                        EntryContent.Generic(n.title.ifBlank { name }, n.text, weather = isWeatherApp(pkg, name))
                    }
                    TimelineEntry(
                        key = "notif-$pkg-${n.whenMillis}-${n.title}-${n.text.hashCode()}",
                        appName = name, appIcon = null, appIconBitmap = iconBitmap, accent = accentFor(pkg) ?: Color(0xFF7A7A88),
                        // Which of your accounts it is for (hood.turkiye, …), beside the time.
                        meta = relativeTime(n.whenMillis) + (n.subText?.takeIf { social }?.let { " · $it" } ?: ""), timestampMillis = n.whenMillis,
                        content = content,
                        onClick = {
                            val openInApp = {
                                val opened = n.contentIntent?.let { it.launch() } ?: false
                                if (!opened && !openShortcut(pkg, n.shortcutId)) launchPackage(pkg)
                            }
                            // Read in a pop view over home when there is more to it than the card shows.
                            if (!showPopView(name, iconBitmap, accentFor(pkg) ?: Color(0xFF7A7A88), n, content, n.actions.map { button -> notificationAction(button) }, openInApp)) {
                                openInApp()
                            }
                        },
                        reply = n.replyAction?.let { action ->
                            ReplySpec(
                                placeholder = "Yanıtla…",
                                chips = if (n.isMessage) listOf("Tamam 👍", "Birazdan dönerim") else emptyList(),
                                sentLabel = "$name ile gönderildi",
                            ) { text -> sendNotificationReply(action, text) }
                        },
                        actions = n.actions.map { button -> notificationAction(button) },
                        source = com.ando.launcher.model.NotificationSource(pkg, n.channelId, com.ando.launcher.notifications.NotificationKinds.classify(n).id),
                        // A code to enter waits too, whatever its kind.
                        waiting = waitsForYou(n, com.ando.launcher.notifications.NotificationKinds.classify(n).id) || (content is EntryContent.Sms && content.otpCode != null && n.key != null),
                    )
                }
            }
    }

    private fun buildNotificationEntries(entry: CatalogEntry, notifications: Map<String, List<CapturedNotification>>): List<TimelineEntry> {
        val installedPackage = entry.packageCandidates.firstOrNull { isInstalled(it) } ?: return emptyList()
        val (name, iconBitmap) = realAppIdentity(installedPackage, entry.fallbackName)
        val openApp = { launchPackage(installedPackage) }
        // An AI app's notification belongs to its conversation's card (buildAiChatEntries), which
        // stays after the notification is gone.
        if (entry.id in AI_APP_IDS) return emptyList()

        if (installedPackage in AppCatalog.trackedMediaPackages) {
            // Spotify and YouTube: one card, the song or video played last (they do not pile up).
            val history = MediaHistoryStore.byPackage.value[installedPackage].orEmpty()
            return history.take(1).map { track ->
                TimelineEntry(
                    key = "${entry.id}-${track.whenMillis}-${track.title}",
                    appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                    meta = relativeTime(track.whenMillis), timestampMillis = track.whenMillis,
                    content = EntryContent.Track(track.title, track.artist, track.art, video = installedPackage == YOUTUBE),
                    onClick = { openTrack(installedPackage, track.title, track.artist) },
                )
            }
        }

        return notifications[installedPackage].orEmpty()
            // Chrome's own "Sayfa görüntülenmeye hazır" (an offline page finished) is not something you did.
            .filterNot { entry.id == "chrome" && CHROME_STATUS.containsMatchIn(it.title + " " + it.text) }
            // A chat is a card only while it is unread: its notification still showing. Read in the
            // app (or anywhere else), the notification goes and so does the card.
            .filterNot { entry.id in CHAT_APP_IDS && it.key == null }
            .map { n ->
            val title = n.title.ifBlank { name }
            val content: EntryContent = when (entry.id) {
                in CHAT_APP_IDS -> chatContent(n, title)
                in AI_APP_IDS -> EntryContent.AiChat(title, n.text)
                "mail" -> EntryContent.Email(sender = title, subject = n.text)
                "chrome" -> EntryContent.Web(title, n.text)
                "maps" -> EntryContent.Place(title, n.text)
                in SOCIAL_APP_IDS -> EntryContent.Social(
                    author = title, text = n.text, avatar = n.avatar,
                    picture = n.picture ?: com.ando.launcher.notifications.NotificationPictures.load(context, installedPackage, n.whenMillis),
                )
                else -> EntryContent.Generic(title, n.text)
            }
            TimelineEntry(
                key = "${entry.id}-${n.whenMillis}-${n.title}-${n.text.hashCode()}",
                appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                meta = relativeTime(n.whenMillis), timestampMillis = n.whenMillis,
                content = content,
                onClick = {
                    // The exact chat/screen: the notification's own target while it is known,
                    // else the app's conversation shortcut, else just the app.
                    val openInApp = {
                        val opened = n.contentIntent?.let { it.launch() } ?: false
                        if (!opened && !openShortcut(installedPackage, n.shortcutId)) openApp()
                    }
                    if (entry.id == "mail") {
                        // A mail opens as a pop view over home, read from its notification; the app stays shut.
                        val subject = n.text.trim()
                        val body = n.bigText.orEmpty().trim().let { big ->
                            if (subject.isNotEmpty() && big.startsWith(subject)) big.removePrefix(subject).trim() else big
                        }
                        val reply = n.replyAction
                        com.ando.launcher.ui.PopViewer.show(
                            com.ando.launcher.ui.PopView(
                                kind = com.ando.launcher.ui.PopKind.MAIL,
                                appName = name, appIcon = iconBitmap, accent = entry.accent,
                                sender = title, subject = subject.ifBlank { title }, body = body,
                                time = relativeTime(n.whenMillis),
                                actions = mailActions(installedPackage, n),
                                offered = n.smartReplies,
                                reply = reply?.let { a -> { text: String -> sendNotificationReply(a, text) } },
                                openInApp = openInApp,
                            ),
                        )
                    } else if (entry.id in AI_APP_IDS || entry.id == "chrome" || entry.id == "maps") {
                        // An AI's answer, a page, a place: those are read in their apps.
                        openInApp()
                    } else if (!showPopView(name, iconBitmap, entry.accent, n, content, n.actions.map { button -> notificationAction(button) }, openInApp)) {
                        openInApp()
                    }
                },
                reply = when {
                    // The notification's own reply box answers in place, without opening the app.
                    n.replyAction != null -> ReplySpec(
                        placeholder = "Yanıtla…",
                        chips = if (entry.id in CHAT_APP_IDS) listOf("Tamam 👍", "Birazdan dönerim") else emptyList(),
                        sentLabel = "$name ile gönderildi",
                    ) { text -> sendNotificationReply(n.replyAction, text) }
                    entry.id in AI_APP_IDS -> ReplySpec("Bu sohbete yaz…", emptyList(), "$name'da bu sohbete gönderildi") {
                        askAiInChat(installedPackage, title, it) { if (n.contentIntent?.let { pi -> pi.launch() } != true) openApp() }
                    }
                    else -> null
                },
                actions = if (entry.id == "mail") {
                    mailActions(installedPackage, n)
                } else {
                    n.actions.map { button -> notificationAction(button) }
                },
                source = com.ando.launcher.model.NotificationSource(installedPackage, n.channelId, com.ando.launcher.notifications.NotificationKinds.classify(n).id),
                // An AI's finished answer still showing is waiting to be read too.
                waiting = waitsForYou(n, com.ando.launcher.notifications.NotificationKinds.classify(n).id) || (entry.id in AI_APP_IDS && n.key != null),
            )
        }
    }

    // ---- AI apps: conversations read off the screen while the app was open ----

    /**
     * Screen reading is switched on in the phone's settings but its service is not running: Android
     * stopped it (after an update or a crash) and it reads nothing until it is switched off and on
     * again. Not said in the first moments after a start, while the phone is still connecting it.
     */
    fun screenReaderStalled(): Boolean = !Privacy.playBuild && hasScreenReader() && !AndoScreenReaderService.isRunning() &&
        android.os.SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() > 20_000

    /**
     * A plain-text account of why the AI apps' cards are or are not on home, to send to whoever
     * looks into it: the permissions, what screen reading last saw, the conversations and
     * notifications known, and each AI card with whether home would show it.
     */
    fun diagnostics(): String = buildString {
        val now = System.currentTimeMillis()
        fun ago(t: Long) = if (t <= 0L) "-" else "${(now - t) / 60_000} dk önce"
        val version = runCatching { packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        appendLine("Agentic Launcher $version · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}")
        appendLine("ekran okuma: ayarda açık ${hasScreenReader()} · çalışıyor ${AndoScreenReaderService.isRunning()}")
        appendLine(
            "bildirim erişimi ${isNotificationAccessEnabled()} · kullanım erişimi ${hasUsageAccess()} · " +
                "yalnızca bekleyenler ${HomeFeed.onlyWaiting.value} · tamamen cihazda ${Privacy.onDeviceOnly.value}",
        )
        appendLine("yapay zekâ uygulamasından son olay: " + (AndoScreenReaderService.lastAiEvent?.let { "${ago(it.first)} · ${it.second}" } ?: "yok (bu açılıştan beri)"))
        appendLine("ekrana son bakış: " + (AndoScreenReaderService.lastScan?.let { "${ago(it.first)} · ${it.second}" } ?: "yok (bu açılıştan beri)"))
        AppCatalog.notificationApps.filter { it.id in AI_APP_IDS }.forEach { entry ->
            val pkg = entry.packageCandidates.firstOrNull { isInstalled(it) } ?: return@forEach
            val chats = AiChatStore.byPackage.value[pkg].orEmpty()
            val notes = NotificationStore.byPackage.value[pkg].orEmpty()
            appendLine("[$pkg] okunan sohbet ${chats.size} · bildirim ${notes.size} · son kullanım ${ago(LastUse.map(context, 14)[pkg] ?: 0L)}")
            chats.take(5).forEach { c ->
                appendLine("  sohbet “${c.title.take(30)}” · ${ago(c.updatedMillis)} · yazıyor ${c.generating} · görev ${c.runningTasks} · başlık türetilmiş ${c.titleDerived}")
            }
            notes.sortedByDescending { it.whenMillis }.take(5).forEach { n ->
                appendLine("  bildirim “${n.title.take(30)}” / “${n.text.take(30)}” · ${ago(n.whenMillis)} · duruyor ${n.key != null}")
            }
        }
        val built = runCatching { buildTimeline() }
        built.exceptionOrNull()?.let { e ->
            appendLine("KARTLAR KURULAMADI: $e")
            e.stackTrace.take(6).forEach { appendLine("  $it") }
        }
        val all = built.getOrDefault(emptyList())
        appendLine("kart ${all.size}: " + all.groupingBy { it.content::class.java.simpleName }.eachCount().entries.joinToString { "${it.key} ${it.value}" })
        val dismissed = DismissStore.state.value
        val since = now - 6 * 60 * 60_000L
        all.filter { it.content is EntryContent.AiConversation || it.content is EntryContent.AiUsage || it.content is EntryContent.AiChat }.take(14).forEach { e ->
            val c = e.content as? EntryContent.AiConversation
            appendLine(
                "  ${e.appName} “${(c?.title ?: e.content::class.java.simpleName).take(30)}” · ${c?.status ?: "-"} · ${ago(e.timestampMillis)} · " +
                    "bekliyor ${e.waiting} · canlı ${c?.live == true} · 6 saat içinde ${e.timestampMillis >= since} · kaydırılıp gizlenmiş ${DismissStore.isHidden(dismissed, e)}",
            )
        }
    }

    /** İzinler's line for screen reading: what it is for, and how it is doing (when it last read a conversation). */
    private fun screenReaderNote(): String {
        val what = "Claude, ChatGPT, Gemini: başlık, durum, özet"
        if (screenReaderStalled()) return "Açık ama çalışmıyor: erişilebilirlik ayarında kapatıp yeniden aç"
        if (!hasScreenReader()) return what
        val last = AiChatStore.byPackage.value.values.flatten().maxOfOrNull { it.updatedMillis } ?: 0L
        return what + if (last > 0L) " · son okuma ${relativeTime(last)}" else " · henüz bir sohbet okunmadı"
    }

    fun hasScreenReader(): Boolean = runCatching {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        enabled.split(':').any { ComponentName.unflattenFromString(it)?.let { c -> c.packageName == context.packageName && c.className == AndoScreenReaderService::class.java.name } == true }
    }.getOrDefault(false)

    /**
     * One AI conversation's card: what was last seen of it on screen and/or the notification
     * that brought its latest news ([note], when that is newer than anything seen); [link] is
     * any notification of the conversation, for opening it.
     */
    private class AiCard(val chat: AiChatSnapshot, val note: CapturedNotification?, val link: CapturedNotification?)

    /** Titles that name the app and not a conversation. */
    private val genericAiTitles = setOf("claude", "claude code", "chatgpt", "gemini", "google gemini")

    /** The same conversation under two spellings of its title: equal, or one cut short of the other. */
    private fun sameAiTitle(a: String, b: String): Boolean {
        val x = normTitle(a)
        val y = normTitle(b)
        return x == y || (minOf(x.length, y.length) >= 12 && (x.startsWith(y) || y.startsWith(x)))
    }

    /**
     * The AI apps' conversations, one card each: those read off the screen while the app was open
     * (where Ando may read the screen), and those their notifications told of. A notification's
     * conversation keeps its card after the notification is gone; it waits for you until you have
     * opened the app again.
     */
    private fun buildAiChatEntries(notifications: Map<String, List<CapturedNotification>>): List<TimelineEntry> {
        val now = System.currentTimeMillis()
        val usageKnown = hasUsageAccess()
        val lastUsed by lazy { LastUse.map(context, 14) }
        return AppCatalog.notificationApps.filter { it.id in AI_APP_IDS }.flatMap { entry ->
            val pkg = entry.packageCandidates.firstOrNull { isInstalled(it) } ?: return@flatMap emptyList<TimelineEntry>()
            val (name, iconBitmap) = realAppIdentity(pkg, entry.fallbackName)
            // Cards saved by an earlier version could carry a button's name as their title.
            val seen = AiChatStore.byPackage.value[pkg].orEmpty()
                .filterNot { AndoScreenReaderService.isUiLabel(it.title) || AndoScreenReaderService.isRunningTasksLine(it.title) }
                // Saved by an earlier version: the task-count line was taken for a message.
                .map { c ->
                    c.copy(
                        lastPrompt = c.lastPrompt.takeUnless { AndoScreenReaderService.isRunningTasksLine(it) }.orEmpty(),
                        lastAnswer = c.lastAnswer.takeUnless { AndoScreenReaderService.isRunningTasksLine(it) }.orEmpty(),
                    )
                }
                .distinctBy { normTitle(it.title) }
                .distinctBy { it.lastPrompt.ifBlank { it.title } }
                // A chat caught while the app hid its title (named after its question) is the
                // titled chat seen soon after it: you were still in the same conversation.
                .let { list ->
                    list.filterNot { c ->
                        c.titleDerived && list.any { t ->
                            !t.titleDerived && t.updatedMillis >= c.updatedMillis && t.updatedMillis - c.updatedMillis < 30 * 60_000
                        }
                    }
                }
            // Each conversation's newest notification. One that only names the app is named after
            // what it says.
            val threads = notifications[pkg].orEmpty().sortedByDescending { it.whenMillis }.mapNotNull { n ->
                val raw = (n.conversationTitle ?: n.title).trim()
                val generic = raw.isBlank() || raw.equals(name, ignoreCase = true) || normTitle(raw) in genericAiTitles ||
                    AndoScreenReaderService.isUiLabel(raw)
                val title = if (generic) fewWords(n.text.trim(), 8) else raw
                if (title.isBlank()) null else Triple(title, generic, n)
            }.distinctBy { normTitle(it.first) }
            val cards = seen.map { c ->
                val thread = threads.firstOrNull { sameAiTitle(c.title, it.first) }?.third
                // News after you last saw the conversation: whatever was running then has reported.
                if (thread != null && thread.whenMillis > c.updatedMillis) {
                    AiCard(
                        c.copy(
                            generating = false, runningTasks = 0, updatedMillis = thread.whenMillis,
                            lastAnswer = (thread.bigText ?: thread.text).ifBlank { c.lastAnswer },
                        ),
                        thread, thread,
                    )
                } else {
                    AiCard(c, null, thread)
                }
            } + threads.filter { t -> seen.none { sameAiTitle(it.title, t.first) } }.map { (title, derived, n) ->
                AiCard(
                    AiChatSnapshot(
                        title = title, titleDerived = derived, lastPrompt = "", lastAnswer = n.bigText ?: n.text,
                        generating = false, draft = "", updatedMillis = n.whenMillis,
                    ),
                    n, n,
                )
            }
            cards.sortedByDescending { it.chat.updatedMillis }.take(8).map { card ->
                val chat = card.chat
                val note = card.note
                val fresh = now - chat.updatedMillis < 90_000
                // Its notification is still showing, or it came after you last had the app open.
                val unread = note != null && (note.key != null || (usageKnown && note.whenMillis > (lastUsed[pkg] ?: 0L)))
                val base = when {
                    note != null -> if (unread) "Seni bekliyor" else "Hazır"
                    chat.generating && fresh -> "Çalışıyor"
                    chat.generating -> "Çalışırken çıkıldı"
                    chat.lastAnswer.isBlank() -> "Yanıt bekleniyor"
                    else -> "Hazır"
                }
                // Background tasks seen on screen; after a couple of hours they are surely done.
                val tasks = chat.runningTasks.takeIf { it > 0 && now - chat.updatedMillis < 2 * 60 * 60_000L }
                // While tasks still run the conversation is not done, so it never says "Hazır" then.
                val status = when {
                    tasks == null -> base
                    chat.generating && fresh -> "Çalışıyor · $tasks görev"
                    else -> "$tasks görev çalışıyor"
                }
                val summary = if (note != null) {
                    // What the notification said. A card named after its first words goes on from there.
                    val said = chat.lastAnswer.replace(Regex("[#*`_>]+"), " ").replace(Regex("\\s+"), " ").trim()
                    val named = chat.title.trimEnd('…').trim()
                    if (chat.titleDerived && said.startsWith(named)) fewWords(said.removePrefix(named).trim(), 26) else firstSentence(said)
                } else {
                    aiStateLine(chat, fresh, tasks)
                }
                val link = card.link
                val ownReply = (note ?: link)?.replyAction
                TimelineEntry(
                    key = "aichat-$pkg-${chat.title}",
                    appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                    meta = relativeTime(chat.updatedMillis), timestampMillis = chat.updatedMillis,
                    content = EntryContent.AiConversation(
                        title = chat.title,
                        status = status,
                        live = (chat.generating && fresh) || tasks != null,
                        summary = summary,
                        draft = fewWords(chat.draft, 10),
                        hasArtifacts = chat.hasArtifacts,
                    ),
                    onClick = {
                        // The conversation itself: its notification's own target while that is known,
                        // else the app's shortcut for it, else the app (and the chat found by its title).
                        val opened = link?.contentIntent?.let { it.launch() } ?: false
                        if (!opened && !openShortcut(pkg, link?.shortcutId)) {
                            launchPackage(pkg)
                            if (!chat.titleDerived) AndoScreenReaderService.openConversation(pkg, chat.title)
                        }
                    },
                    reply = ownReply?.let { action -> ReplySpec("Bu sohbete yaz…", emptyList(), "$name ile gönderildi") { sendNotificationReply(action, it) } }
                        ?: inPlaceReply(pkg, chat.title, name)
                        ?: ReplySpec("Bu sohbete yaz…", emptyList(), "$name'da bu sohbete gönderildi") { askAiInChat(pkg, chat.title, it) },
                    actions = note?.actions.orEmpty().map { button -> notificationAction(button) },
                    source = note?.let { com.ando.launcher.model.NotificationSource(pkg, it.channelId, com.ando.launcher.notifications.NotificationKinds.classify(it).id) },
                    waiting = unread,
                )
            }
        }
    }

    /**
     * One or two lines saying where the conversation stands now: what it is working on, what
     * waits, or what its last answer said (its first sentence).
     */
    private fun aiStateLine(chat: com.ando.launcher.notifications.AiChatSnapshot, fresh: Boolean, tasks: Int?): String {
        // Already-saved chats may hold a button's label ("Yapıtlar") as their last message.
        fun clean(text: String) = text.takeUnless { AndoScreenReaderService.isUiLabel(it) }.orEmpty()
            .replace(Regex("[#*`_>]+"), " ").replace(Regex("\\s+"), " ").trim()
        val prompt = clean(chat.lastPrompt)
        val answer = clean(chat.lastAnswer)
        val asked = if (prompt.isNotEmpty()) "“${fewWords(prompt, 10)}”" else ""
        val said = firstSentence(answer)
        return when {
            chat.generating && fresh -> if (asked.isNotEmpty()) "Şu an yanıtlıyor: $asked" else "Şu an yanıt yazıyor."
            tasks != null -> "$tasks görev arka planda sürüyor." + if (said.isNotEmpty()) " Son durum: $said" else ""
            chat.generating -> "Sen çıkarken hâlâ çalışıyordu" + if (asked.isNotEmpty()) ": $asked" else "."
            answer.isEmpty() -> if (asked.isNotEmpty()) "Yanıt bekliyor: $asked" else "Yanıt bekliyor."
            else -> said
        }
    }

    /** The first sentence of [text], at most about two lines' worth. */
    private fun firstSentence(text: String): String {
        if (text.isBlank()) return ""
        val first = text.split(Regex("(?<=[.!?…])\\s+")).firstOrNull { it.isNotBlank() }.orEmpty().trim()
        return fewWords(first, 26)
    }

    /** A still-showing notification from this conversation with its own reply box, if there is one. */
    private fun inPlaceReply(packageName: String, title: String, appName: String): ReplySpec? {
        val action = NotificationStore.byPackage.value[packageName].orEmpty()
            .firstOrNull { it.replyAction != null && (it.title == title || it.conversationTitle == title) }
            ?.replyAction ?: return null
        return ReplySpec("Bu sohbete yaz…", emptyList(), "$appName ile gönderildi") { sendNotificationReply(action, it) }
    }

    private fun fewWords(text: String, count: Int): String {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.take(count).joinToString(" ") + if (words.size > count) "…" else ""
    }

    // ---- AI apps: real usage sessions (Claude / ChatGPT / Gemini expose no chat-history API) ----

    private fun buildAiUsageEntries(): List<TimelineEntry> {
        val aiApps = AppCatalog.notificationApps.filter { it.id in AI_APP_IDS }
            .mapNotNull { e -> e.packageCandidates.firstOrNull { isInstalled(it) }?.let { it to e } }
            .toMap()
        if (aiApps.isEmpty()) return emptyList()

        val sessions = mutableMapOf<String, MutableList<LongArray>>()
        runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - TimeUnit.DAYS.toMillis(3), now)
            val openSince = mutableMapOf<String, Long>()
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg !in aiApps) continue
                when (event.eventType) {
                    1 -> if (pkg !in openSince) openSince[pkg] = event.timeStamp // ACTIVITY_RESUMED
                    2 -> openSince.remove(pkg)?.let { start -> // ACTIVITY_PAUSED
                        addSession(sessions.getOrPut(pkg) { mutableListOf() }, start, event.timeStamp)
                    }
                }
            }
            openSince.forEach { (pkg, start) -> addSession(sessions.getOrPut(pkg) { mutableListOf() }, start, now) }
        }

        return sessions.flatMap { (pkg, list) ->
            val entry = aiApps.getValue(pkg)
            val (name, iconBitmap) = realAppIdentity(pkg, entry.fallbackName)
            list.filter { it[1] - it[0] >= 5_000 }.takeLast(8).map { (start, end) ->
                TimelineEntry(
                    key = "usage-$pkg-$start",
                    appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                    meta = relativeTime(end), timestampMillis = end,
                    content = EntryContent.AiUsage(start, end),
                    onClick = { launchPackage(pkg) },
                    reply = ReplySpec("$name uygulamasına sor…", emptyList(), "$name açılıyor") { askAi(pkg, it) },
                )
            }
        }
    }

    /** Merges sessions separated by under two minutes (switching to a browser and back, ...). */
    private fun addSession(list: MutableList<LongArray>, start: Long, end: Long) {
        val last = list.lastOrNull()
        if (last != null && start - last[1] < 120_000) last[1] = maxOf(last[1], end) else list += longArrayOf(start, end)
    }

    /** "En sık yazışılanlar" — built from how often each sender has shown up in captured
     *  WhatsApp notifications, since WhatsApp exposes no contact-frequency API of its own. */
    /** "En sık yazışılanlar" — people who show up most in WhatsApp / Telegram notifications,
     *  with their profile picture (from those notifications, or else the phone's contacts). */
    fun buildWhatsAppContacts(): List<ContactAvatar> {
        // Who you talk to most, from everything the phone keeps: calls, texts, WhatsApp/Telegram
        // messages (received, and sent from the app itself) and starred contacts. Recent contact
        // weighs more than old, so the strip follows who matters now.
        val tr = java.util.Locale("tr")
        val now = System.currentTimeMillis()
        val since = now - TimeUnit.DAYS.toMillis(60)
        fun recent(at: Long): Double = 1.0 + ((at - since).coerceAtLeast(0L).toDouble() / (now - since))

        class Person(val name: String) {
            var score = 0.0
            var avatar: ImageBitmap? = null
            var open: (() -> Unit)? = null
            var openAt = 0L
            var number: String? = null
        }
        val people = LinkedHashMap<String, Person>()
        val appLabels = AppCatalog.notificationApps.filter { it.id in CHAT_APP_IDS }
            .flatMap { it.packageCandidates }.map { realAppIdentity(it, "").first.lowercase(tr) }.filter { it.isNotBlank() }.toSet()
        fun person(raw: String?): Person? {
            val name = raw?.trim().orEmpty()
            val key = name.lowercase(tr)
            if (name.isBlank() || key in SELF_NAMES || key in appLabels || APP_SELF_TITLES.any { name.startsWith(it, ignoreCase = true) }) return null
            // A bare number is not a name worth a bubble.
            if (name.none { it.isLetter() }) return null
            return people.getOrPut(key) { Person(name) }
        }

        // WhatsApp / Telegram messages that came in.
        if (isNotificationAccessEnabled()) {
            val chatApps = AppCatalog.notificationApps.filter { it.id in CHAT_APP_IDS }
                .mapNotNull { e -> e.packageCandidates.firstOrNull { isInstalled(it) } }
            for (pkg in chatApps) {
                for (n in NotificationStore.byPackage.value[pkg].orEmpty()) {
                    if (n.isGroup || n.whenMillis < since) continue
                    val p = person(n.title) ?: continue
                    p.score += recent(n.whenMillis)
                    if (p.avatar == null) p.avatar = n.avatar
                    if (n.whenMillis > p.openAt) {
                        p.openAt = n.whenMillis
                        p.open = {
                            val opened = n.contentIntent?.launch() ?: false
                            if (!opened && !openShortcut(pkg, n.shortcutId)) launchPackage(pkg)
                        }
                    }
                }
            }
        }
        // Messages you sent inside WhatsApp itself.
        for ((pkg, chats) in ChatSentStore.byPackage.value) {
            for (chat in chats) {
                val sent = chat.sent.filter { it.atMillis >= since }
                if (sent.isEmpty()) continue
                val p = person(chat.title) ?: continue
                sent.forEach { p.score += 2 * recent(it.atMillis) }
                if (p.open == null) p.open = { launchPackage(pkg) }
            }
        }
        // Calls: talking counts more than a missed ring.
        if (hasPermission(Manifest.permission.READ_CALL_LOG)) runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                "${CallLog.Calls.DATE} >= ?", arrayOf(since.toString()), "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val p = person(c.getString(0)) ?: continue
                    val talked = c.getLong(4) > 0
                    p.score += (if (talked) 3.0 else 1.0) * recent(c.getLong(3))
                    if (p.number == null) p.number = c.getString(1)
                }
            }
        }
        // Texts with people saved in the phone (codes and shops have no contact, so they drop out).
        if (hasPermission(Manifest.permission.READ_SMS) && hasPermission(Manifest.permission.READ_CONTACTS)) runCatching {
            val names = HashMap<String, String?>()
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?", arrayOf(since.toString()), "${Telephony.Sms.DATE} DESC",
            )?.use { c ->
                var rows = 0
                while (c.moveToNext() && rows++ < 400) {
                    val address = c.getString(0) ?: continue
                    val name = names.getOrPut(address) { contactNameFor(address) } ?: continue
                    val p = person(name) ?: continue
                    p.score += recent(c.getLong(1))
                    if (p.number == null) p.number = address
                }
            }
        }
        // Favourites in the phone's contacts get a head start.
        if (hasPermission(Manifest.permission.READ_CONTACTS)) runCatching {
            context.contentResolver.query(
                android.provider.ContactsContract.Contacts.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "${android.provider.ContactsContract.Contacts.STARRED} = 1", null, null,
            )?.use { c -> while (c.moveToNext()) person(c.getString(0))?.let { it.score += 4.0 } }
        }

        // WhatsApp / Telegram publish a shortcut per conversation, with the person's profile
        // picture; as the phone's home screen Ando may read them.
        val shortcuts = chatShortcuts()
        return people.values
            .filter { it.score >= 2.0 }
            .sortedByDescending { it.score }
            .take(10)
            .map { p ->
                val shortcut = shortcuts[nameKey(p.name)]
                if (p.open == null && shortcut != null) p.open = { openShortcut(shortcut.first, shortcut.second.id) }
                var source = ""
                val picture = p.avatar?.also { source = "bildirim" }
                    ?: shortcut?.let { shortcutIcon(it.second) }?.also { source = "sohbet kısayolu"; AvatarCache.save(context, p.name, it) }
                    ?: AvatarCache.get(context, p.name)?.also { source = "kayıtlı / rehber" }
                    ?: p.number?.let { AvatarCache.forNumber(context, it) }?.also { source = "rehber (numara)" }
                if (picture == null) {
                    source = "yok: " + listOf(
                        if (shortcuts.isEmpty()) "sohbet kısayolu okunamadı" else "sohbet kısayolu yok (${shortcuts.size} kısayol var)",
                        if (hasPermission(Manifest.permission.READ_CONTACTS)) "rehberde fotoğraf yok" else "rehber izni yok",
                    ).joinToString(", ")
                }
                ContactAvatar(
                    name = p.name,
                    avatar = picture,
                    pictureSource = source,
                    count = p.score.toInt(),
                    onClick = p.open ?: { openContact(p.name, p.number) },
                )
            }
    }

    /** Conversation shortcuts of the chat apps, by lowercased person name. */
    private fun chatShortcuts(): Map<String, Pair<String, android.content.pm.ShortcutInfo>> = runCatching {
        val launcherApps = context.getSystemService(android.content.pm.LauncherApps::class.java)
        if (!launcherApps.hasShortcutHostPermission()) return emptyMap()
        val tr = java.util.Locale("tr")
        var flags = android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
            android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        if (Build.VERSION.SDK_INT >= 30) flags = flags or android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_CACHED
        AppCatalog.notificationApps.filter { it.id in CHAT_APP_IDS }.flatMap { it.packageCandidates }.filter { isInstalled(it) }
            .flatMap { pkg ->
                val query = android.content.pm.LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(flags)
                launcherApps.getShortcuts(query, Process.myUserHandle()).orEmpty().mapNotNull { info ->
                    val label = (info.shortLabel ?: info.longLabel)?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                nameKey(label) to (pkg to info)
                }
            }.toMap()
    }.getOrDefault(emptyMap())

    /** A name reduced to its letters and digits, lowercased: emoji, spacing and case do not matter. */
    private fun nameKey(name: String): String = name.lowercase(java.util.Locale("tr")).filter { it.isLetterOrDigit() }

    private fun shortcutIcon(info: android.content.pm.ShortcutInfo): ImageBitmap? = runCatching {
        val launcherApps = context.getSystemService(android.content.pm.LauncherApps::class.java)
        launcherApps.getShortcutIconDrawable(info, context.resources.displayMetrics.densityDpi)?.toImageBitmap(192)
    }.getOrNull()

    /** The name saved in the phone's contacts for this number, if any. */
    private fun contactNameFor(number: String): String? = runCatching {
        val uri = Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        context.contentResolver.query(uri, arrayOf(android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** The person's page in the phone's contacts (call, message, WhatsApp from there); else the dialer. */
    private fun openContact(name: String, number: String?) {
        val id = runCatching {
            context.contentResolver.query(
                android.provider.ContactsContract.Contacts.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.Contacts._ID),
                "${android.provider.ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} = ?", arrayOf(name), null,
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        }.getOrNull()
        when {
            id != null -> safeStart(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(android.provider.ContactsContract.Contacts.CONTENT_URI, id)))
            number != null -> safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
        }
    }

    private fun isInstalled(packageName: String): Boolean = runCatching {
        packageManager.getApplicationInfo(packageName, 0)
        true
    }.getOrDefault(false)

    private fun realAppIdentity(packageName: String, fallbackName: String): Pair<String, ImageBitmap?> {
        identityCache.get(packageName)?.let { return it }
        val identity = runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            val label = packageManager.getApplicationLabel(appInfo).toString()
            val icon = packageManager.getApplicationIcon(appInfo).toImageBitmap()
            label to icon
        }.getOrNull() ?: return fallbackName to null
        identityCache.put(packageName, identity)
        return identity
    }

    /** An installed bank app: a known Turkish bank, or any app whose name says bank. */
    private fun bankApp(): String? {
        val banks = bankApps()
        if (banks.size <= 1) return banks.firstOrNull()
        val used = runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            usm.queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(30), now)
        }.getOrNull().orEmpty()
        return banks.maxByOrNull { used[it]?.totalTimeInForeground ?: 0L }
    }

    private fun bankApps(): List<String> {
        val launchable = runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        }.getOrDefault(emptyList()).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.distinctBy { it.first }
        val tr = java.util.Locale("tr")
        val banks = launchable.filter { (pkg, label) ->
            pkg in KNOWN_BANKS || label.lowercase(tr).let { l -> "bank" in l || "banka" in l || "enpara" in l || "cepte" in l || "şube" in l }
        }.map { it.first }
        return banks
    }

    /** Runs a quick action in exactly [pkg]: the action itself where it has one, else the app. */
    private fun openInApp(id: String, pkg: String): Boolean {
        val specific = when (id) {
            "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "phone_dial" -> Intent(Intent.ACTION_DIAL)
            else -> null
        }
        if (specific != null && runCatching {
                context.startActivity(specific.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        ) {
            return true
        }
        return launchFirst(pkg)
    }

    /**
     * WhatsApp's package when the last call was a WhatsApp call (newer than the last call in the
     * phone's call log, or than the dialer's last use when the call log cannot be read).
     */
    private fun lastWhatsAppCall(): String? {
        val wa = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { isInstalled(it) } ?: return null
        val waCall = context.getSharedPreferences("ando_settings", Context.MODE_PRIVATE).getLong("last_whatsapp_call", 0L)
        if (waCall <= 0L) return null
        val phoneCall = if (hasPermission(Manifest.permission.READ_CALL_LOG)) {
            runCatching {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.DATE), null, null, "${CallLog.Calls.DATE} DESC",
                )?.use { c -> if (c.moveToFirst()) c.getLong(0) else 0L } ?: 0L
            }.getOrDefault(0L)
        } else {
            val dialer = runCatching { (context.getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager).defaultDialerPackage }.getOrNull()
            dialer?.let { LastUse.map(context, 30)[it] } ?: 0L
        }
        return wa.takeIf { waCall > phoneCall }
    }

    /** Of the apps that open any web page, the one opened most recently (in the last two weeks). */
    private fun lastUsedBrowser(): String? {
        val browsers = packageManager.queryIntentActivities(
            // A neutral address: apps that only open their own sites are left out.
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.MATCH_ALL,
        ).map { it.activityInfo.packageName }.distinct().filter { it != "android" && "resolver" !in it }
        if (browsers.isEmpty()) return null
        val used = LastUse.map(context, 14)
        return browsers.filter { (used[it] ?: 0L) > 0L }.maxByOrNull { used[it] ?: 0L }
    }

    private var waCallIcon: ImageBitmap? = null

    /** WhatsApp's call icon: a white handset on WhatsApp green. */
    private fun whatsAppCallIcon(): ImageBitmap {
        waCallIcon?.let { return it }
        val px = 144
        val bitmap = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF25D366.toInt()
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, paint)
        val phone = androidx.core.graphics.PathParser.createPathFromPathData(
            "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z",
        )
        val scale = px * 0.5f / 24f
        canvas.translate(px * 0.25f, px * 0.25f)
        canvas.scale(scale, scale)
        paint.color = android.graphics.Color.WHITE
        canvas.drawPath(phone, paint)
        return bitmap.asImageBitmap().also { waCallIcon = it }
    }

    /** Which app a quick action opens: the phone's default for it where there is one. */
    private fun appBehind(id: String): String? {
        // How long each app was used this month: with no default set, the one you use wins.
        val usage by lazy {
            runCatching {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val now = System.currentTimeMillis()
                usm.queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(30), now)
            }.getOrNull().orEmpty()
        }
        fun mostUsed(candidates: List<String>): String? =
            candidates.distinct().maxWithOrNull(compareBy<String> { usage[it]?.totalTimeInForeground ?: 0L }.thenBy { -candidates.indexOf(it) })
        // The default app for this; with no default chosen, the most used app that can do it.
        fun resolve(intent: Intent, vararg known: String): String? = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.takeUnless { it == "android" || "resolver" in it }
            ?: mostUsed(packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName } + known.filter { isInstalled(it) })
        fun installed(vararg packages: String): String? = mostUsed(packages.filter { isInstalled(it) })
        // A category button: of the apps of that kind, the one opened last.
        val lastUse by lazy { LastUse.map(context, 30) }
        fun recent(candidates: List<String>): String? = candidates.distinct()
            .filter { (lastUse[it] ?: 0L) > 0L && packageManager.getLaunchIntentForPackage(it) != null }
            .maxByOrNull { lastUse[it] ?: 0L }
        fun handlers(intent: Intent): List<String> = runCatching {
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList()).filter { it != "android" && "resolver" !in it }
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
        val calendarInsert = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        val mailto = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        return when (id) {
            "camera" -> resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            // The browser used last (Chrome, Samsung Internet, Firefox...), else the default one.
            "web" -> lastUsedBrowser() ?: resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
            "calendar_add" -> recent(handlers(calendarInsert) + CALENDAR_APPS)
                ?: resolve(calendarInsert)
                ?: installed("com.google.android.calendar", "com.samsung.android.calendar")
            "phone_dial" -> resolve(Intent(Intent.ACTION_DIAL))
                ?: runCatching { (context.getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager).defaultDialerPackage }.getOrNull()
            // Messaging means WhatsApp where it is installed; plain SMS otherwise.
            // The phone's own messages app (WhatsApp has its own button at the bottom).
            "sms_new" -> Telephony.Sms.getDefaultSmsPackage(context)
            "mail" -> recent(handlers(mailto) + MAIL_APPS)
                ?: resolve(mailto)
                ?: installed("com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider")
            "youtube" -> recent(VIDEO_APPS) ?: installed(*VIDEO_APPS.toTypedArray())
            // Every music app counts, also those that do not call themselves one (Spotify).
            "music" -> resolve(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
                "com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.turkcell.gncplay",
                "deezer.android.app", "com.soundcloud.android", "com.aspiro.tidal", "com.amazon.mp3", "com.sec.android.app.music",
            )
            "bank" -> recent(bankApps()) ?: bankApp()
            // Maps share their place with every getting-around app (Uber, Martı, BiTaksi...): the one used last.
            "maps" -> recent(handlers(geo) + MAP_APPS + MobilityApps.installed(context).map { it.first })
                ?: resolve(geo, *MAP_APPS.toTypedArray())
            // Social media starts as Instagram until another one is opened.
            "social" -> recent(SOCIAL_APPS) ?: SOCIAL_APPS.firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }
            "files_browse" -> installed("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.google.android.documentsui")
            "calculator" -> recent(CALCULATOR_APPS) ?: resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR), *CALCULATOR_APPS.toTypedArray())
            "authenticator" -> recent(AUTHENTICATOR_APPS) ?: installed(*AUTHENTICATOR_APPS.toTypedArray())
            "notes" -> recent(NOTES_APPS) ?: installed(*NOTES_APPS.toTypedArray())
            "play_store" -> installed("com.android.vending")
            "gallery" -> recent(GALLERY_APPS)
                ?: resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY), *GALLERY_APPS.toTypedArray())
            // Shopping and ordering in (clothes, groceries, food): the one opened last.
            "shopping" -> recent(SHOPPING_APPS) ?: installed(*SHOPPING_APPS.toTypedArray())
            else -> null
        }
    }

    /** Opens the default app of a kind (mail, music); false when the phone has none. */
    private fun openAppCategory(category: String): Boolean = runCatching {
        context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    /** Opens the first of these apps that is installed. */
    private fun launchFirst(vararg packages: String): Boolean {
        val intent = packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) } ?: return false
        safeStart(intent)
        return true
    }

    private fun launchPackage(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let { safeStart(it) }
    }

    private fun safeStart(intent: Intent) {
        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    // ---- MediaStore: Photos ----

    private val mediaPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun buildPhotosEntries(): List<TimelineEntry> {
        if (!hasPermission(mediaPermission)) return emptyList()
        val entry = AppCatalog.photos
        val items = mutableListOf<TimelineEntry>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, null, null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                while (cursor.moveToNext() && items.size < 15) {
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(idCol))
                    val dateMillis = cursor.getLong(dateCol) * 1000
                    val fileName = cursor.getString(nameCol) ?: "Fotoğraf"
                    val album = cursor.getString(bucketCol) ?: ""
                    val isScreenshot = album.contains("screenshot", ignoreCase = true) ||
                        album.contains("ekran", ignoreCase = true) ||
                        fileName.startsWith("Screenshot", ignoreCase = true)
                    items += TimelineEntry(
                        key = "photo-$uri",
                        appName = if (isScreenshot) "Ekran görüntüsü" else entry.fallbackName,
                        appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
                        content = EntryContent.Photo(
                            image = loadImageThumbnail(uri, if (isScreenshot) 360 else 720),
                            name = fileName,
                            album = album,
                            isScreenshot = isScreenshot,
                        ),
                        onClick = {
                            safeStart(
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "image/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                            )
                        },
                        onShare = { shareUri(uri, "image/*") },
                    )
                }
            }
        }
        return items
    }

    private val videoPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

    /** Videos recorded or saved lately, as photo-like entries (a play mark and the length on the picture). */
    private fun buildVideoEntries(): List<TimelineEntry> {
        if (!hasPermission(videoPermission)) return emptyList()
        val entry = AppCatalog.photos
        val items = mutableListOf<TimelineEntry>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection, null, null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (cursor.moveToNext() && items.size < 10) {
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cursor.getLong(idCol))
                    val dateMillis = cursor.getLong(dateCol) * 1000
                    items += TimelineEntry(
                        key = "video-$uri",
                        appName = "Video",
                        appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
                        content = EntryContent.Photo(
                            image = loadImageThumbnail(uri, 720),
                            name = cursor.getString(nameCol) ?: "Video",
                            album = cursor.getString(bucketCol) ?: "",
                            isScreenshot = false,
                            isVideo = true,
                            durationMillis = cursor.getLong(durationCol),
                        ),
                        onClick = {
                            safeStart(
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "video/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                            )
                        },
                        onShare = { shareUri(uri, "video/*") },
                    )
                }
            }
        }
        return items
    }

    /** Opens the camera app pointed at a fresh MediaStore entry, so the shot is actually saved. */
    private fun openCameraCapture(video: Boolean) {
        runCatching {
            val values = ContentValues().apply {
                if (video) {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "Ando_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                } else {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Ando_${System.currentTimeMillis()}.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                }
            }
            val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val uri = context.contentResolver.insert(collection, values)
            safeStart(
                Intent(if (video) MediaStore.ACTION_VIDEO_CAPTURE else MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    if (uri != null) {
                        putExtra(MediaStore.EXTRA_OUTPUT, uri)
                        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }
                },
            )
        }
    }

    private fun loadImageThumbnail(uri: Uri, targetSize: Int): ImageBitmap? {
        val cacheKey = "$uri@$targetSize"
        thumbCache.get(cacheKey)?.let { return it }
        val bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                context.contentResolver.loadThumbnail(uri, android.util.Size(targetSize, targetSize), null).asImageBitmap()
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val sample = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / targetSize)
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                }
            }
        }.getOrNull() ?: return null
        thumbCache.put(cacheKey, bitmap)
        return bitmap
    }

    // ---- Call log ----

    private fun buildCallLogEntries(): List<TimelineEntry> {
        if (!hasPermission(Manifest.permission.READ_CALL_LOG)) return emptyList()
        val entry = AppCatalog.phone
        val items = mutableListOf<TimelineEntry>()
        // Numbers already called back, answered later, or with a newer missed call shown: newest first.
        val settled = mutableSetOf<String>()
        val dayAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                null, null, "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val numberCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                while (cursor.moveToNext() && items.size < 12) {
                    val name = cursor.getString(nameCol)
                    val number = cursor.getString(numberCol)
                    val dateMillis = cursor.getLong(dateCol)
                    val kind = when (cursor.getInt(typeCol)) {
                        CallLog.Calls.INCOMING_TYPE -> CallKind.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallKind.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallKind.MISSED
                        CallLog.Calls.REJECTED_TYPE -> CallKind.REJECTED
                        CallLog.Calls.BLOCKED_TYPE -> CallKind.BLOCKED
                        else -> CallKind.OTHER
                    }
                    val who = number?.filter { it.isDigit() }?.takeLast(10).orEmpty()
                    // A missed call waits for you until you call back (or they reach you), for a day.
                    val missedWaiting = kind == CallKind.MISSED && dateMillis >= dayAgo && who.isNotEmpty() && who !in settled
                    if (who.isNotEmpty() && (kind == CallKind.OUTGOING || kind == CallKind.MISSED || (kind == CallKind.INCOMING && cursor.getLong(durationCol) > 0))) settled += who
                    items += TimelineEntry(
                        waiting = missedWaiting,
                        key = "call-$dateMillis-$number",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
                        content = EntryContent.Call(
                            name = name?.takeIf { it.isNotBlank() } ?: number?.takeIf { it.isNotBlank() } ?: "Gizli numara",
                            kind = kind,
                            durationSeconds = cursor.getLong(durationCol),
                        ),
                        onClick = {
                            if (!number.isNullOrBlank()) {
                                safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
                            }
                        },
                        reply = if (kind == CallKind.MISSED || kind == CallKind.REJECTED) {
                            smsReply(number, listOf("Şu an konuşamıyorum", "Birazdan ararım"))
                        } else {
                            null
                        },
                    )
                }
            }
        }
        return items
    }

    // ---- SMS ----

    private fun buildSmsEntries(): List<TimelineEntry> {
        if (!hasPermission(Manifest.permission.READ_SMS)) return emptyList()
        val entry = AppCatalog.messages
        // Same name and icon as the SMS app's own notifications, so both land in one row.
        val smsPkg = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull() ?: entry.packageCandidates.first()
        val (smsName, smsIcon) = realAppIdentity(smsPkg, entry.fallbackName)
        val items = mutableListOf<TimelineEntry>()
        val pendingOwn = HashMap<String, MutableList<String>>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ),
                null, null, "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val addressCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val readCol = cursor.getColumnIndex(Telephony.Sms.READ)
                var rows = 0
                while (cursor.moveToNext() && items.size < 12 && rows++ < 300) {
                    val address = cursor.getString(addressCol)
                    val body = cursor.getString(bodyCol) ?: ""
                    val dateMillis = cursor.getLong(dateCol)
                    val outgoing = cursor.getInt(typeCol) == Telephony.Sms.MESSAGE_TYPE_SENT
                    // Newest first: what you sent waits here until the message it answers comes up.
                    if (outgoing && address != null) {
                        pendingOwn.getOrPut(address) { mutableListOf() }.add(0, body)
                        continue
                    }
                    val answered = address?.let { pendingOwn.remove(it) }.orEmpty()
                    // Only what is still unread is a card.
                    if (readCol >= 0 && cursor.getInt(readCol) != 0) continue
                    val otp = if (!outgoing && OTP_HINT.containsMatchIn(body)) OTP_DIGITS.find(body)?.groupValues?.get(1) else null
                    items += TimelineEntry(
                        key = "sms-$dateMillis-$address",
                        appName = smsName, appIcon = entry.fallbackIcon, appIconBitmap = smsIcon, accent = entry.accent,
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
                        content = EntryContent.Sms(sender = address ?: "Bilinmeyen", text = body, outgoing = outgoing, otpCode = otp),
                        onClick = {
                            if (!address.isNullOrBlank()) {
                                safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:" + Uri.encode(address))))
                            }
                        },
                        reply = if (otp == null) smsReply(address) else null,
                        ownReplies = answered,
                    )
                }
            }
        }
        return items
    }

    // ---- Files (Downloads & Documents) ----

    private fun buildFilesEntries(): List<TimelineEntry> {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) return emptyList()
        val entry = AppCatalog.files
        val items = mutableListOf<TimelineEntry>()
        runCatching {
            val roots = listOf(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            )
            roots.filter { it.isDirectory }
                .flatMap { dir -> dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: emptyList() }
                .sortedByDescending { it.lastModified() }
                .take(12)
                .forEach { file ->
                    val ext = file.extension.lowercase()
                    items += TimelineEntry(
                        key = "file-${file.absolutePath}",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        meta = relativeTime(file.lastModified()), timestampMillis = file.lastModified(),
                        content = EntryContent.FileItem(file.name, humanFileSize(file.length()), ext, fileCategory(ext)),
                        onClick = { openFile(file) },
                        onShare = {
                            runCatching {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                shareUri(uri, MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*")
                            }
                        },
                    )
                }
        }
        return items
    }

    private fun fileCategory(ext: String): FileCategory = when (ext) {
        "pdf" -> FileCategory.PDF
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "svg" -> FileCategory.IMAGE
        "mp4", "mkv", "mov", "avi", "webm", "3gp" -> FileCategory.VIDEO
        "mp3", "m4a", "wav", "ogg", "flac", "aac", "opus" -> FileCategory.AUDIO
        "zip", "rar", "7z", "tar", "gz" -> FileCategory.ARCHIVE
        "doc", "docx", "txt", "rtf", "odt", "md" -> FileCategory.DOCUMENT
        "xls", "xlsx", "csv", "ods" -> FileCategory.SPREADSHEET
        "ppt", "pptx", "key", "odp" -> FileCategory.PRESENTATION
        "apk", "apks", "xapk" -> FileCategory.APK
        else -> FileCategory.OTHER
    }

    private fun openFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            safeStart(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
            )
        }
    }

    private fun humanFileSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    // ---- pinned quick actions (things you'd do, not things that happened) ----

    fun buildQuickActions(): List<QuickAction> {
        val actions = mutableListOf<QuickAction>()
        // The camera app itself, where photo and video are one switch apart.
        actions += QuickAction("camera", "Kamera", Icons.Filled.CameraAlt, Color(0xFF7B5CFA)) {
            val opened = runCatching {
                context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (!opened) openCameraCapture(video = false)
        }
        // Whatever browser the phone has set as its default.
        actions += QuickAction("web", "Web", Icons.Filled.Public, Color(0xFFE0382B)) {
            val opened = runCatching {
                context.startActivity(
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (!opened) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
        }
        // The phone's maps app (Google Maps where there is no other).
        actions += QuickAction("maps", "Harita", Icons.Filled.Map, Color(0xFF1A73E8)) {
            if (!launchFirst("com.google.android.apps.maps")) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))
        }
        actions += QuickAction("calendar_add", "Takvim", Icons.Filled.Event, Color(0xFF0E9AA7)) {
            if (!openAppCategory(Intent.CATEGORY_APP_CALENDAR)) safeStart(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
        }
        actions += QuickAction("phone_dial", "Ara", Icons.Filled.Call, Color(0xFF18A058)) {
            safeStart(Intent(Intent.ACTION_DIAL))
        }
        actions += QuickAction("sms_new", "Mesajlar", Icons.Rounded.Sms, Color(0xFF2470F0)) {
            Telephony.Sms.getDefaultSmsPackage(context)?.let { launchPackage(it) } ?: safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:")))
        }
        // The phone's own mail and music apps, whichever they are.
        actions += QuickAction("mail", "E-posta", Icons.Filled.Public, Color(0xFF4263EB)) {
            if (!openAppCategory(Intent.CATEGORY_APP_EMAIL)) launchFirst("com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider")
        }
        actions += QuickAction("youtube", "Video", Icons.Filled.Public, Color(0xFFFF0033)) {
            if (!launchFirst("com.google.android.youtube")) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
        }
        actions += QuickAction("music", "Müzik", Icons.Filled.Public, Color(0xFFE64980)) {
            if (!openAppCategory(Intent.CATEGORY_APP_MUSIC)) launchFirst("com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music")
        }
        // The phone's bank app; with several, the one used most this month.
        bankApp()?.let { bank ->
            actions += QuickAction("bank", "Banka", Icons.Filled.Public, Color(0xFF0CA678)) { launchFirst(bank) }
        }
        actions += QuickAction("social", "Sosyal medya", Icons.Filled.Public, Color(0xFFE1306C)) {
            if (!launchFirst(*SOCIAL_APPS.toTypedArray())) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com")))
        }
        // Calculator, authenticator (sign-in codes), notes and the Play Store: each the phone's
        // own or the one used last of its kind.
        actions += QuickAction("calculator", "Hesap makinesi", Icons.Filled.Calculate, Color(0xFFFF9500)) {
            if (!openAppCategory(Intent.CATEGORY_APP_CALCULATOR)) launchFirst(*CALCULATOR_APPS.toTypedArray())
        }
        actions += QuickAction("authenticator", "Authenticator", Icons.Filled.VerifiedUser, Color(0xFF1A73E8)) {
            if (!launchFirst(*AUTHENTICATOR_APPS.toTypedArray())) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.authenticator2")))
        }
        actions += QuickAction("notes", "Notlar", Icons.Filled.EditNote, Color(0xFFF5B400)) {
            if (!launchFirst(*NOTES_APPS.toTypedArray())) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.keep")))
        }
        actions += QuickAction("play_store", "Play Store", Icons.Filled.Shop, Color(0xFF01875F)) {
            if (!launchFirst("com.android.vending")) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=")))
        }
        // The photos you took, shopping and ordering in, and the phone's own settings.
        actions += QuickAction("gallery", "Galeri", Icons.Filled.PhotoLibrary, Color(0xFF22B8CF)) {
            if (!openAppCategory(Intent.CATEGORY_APP_GALLERY)) launchFirst(*GALLERY_APPS.toTypedArray())
        }
        actions += QuickAction("shopping", "Alışveriş", Icons.Filled.Shop, Color(0xFFF4511E)) {
            if (!launchFirst(*SHOPPING_APPS.toTypedArray())) safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=alışveriş&c=apps")))
        }
        actions += QuickAction("phone_settings", "Telefon ayarları", Icons.Filled.Public, Color(0xFF607D8B)) {
            safeStart(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
        // The file manager you chose; Ando asks which one until "Hep bununla aç" is ticked.
        actions += QuickAction(
            "files_browse", "Dosyalar", Icons.Filled.FolderOpen, Color(0xFFE89A0C),
            onLongClick = { FilesApp.asking.value = true },
        ) { FilesApp.open(context) }
        // Phone sits at the start of the second row (bottom left of the 5×2 grid).
        actions.indexOfFirst { it.id == "phone_dial" }.takeIf { it >= 0 && actions.size > 5 }?.let { i ->
            val phone = actions.removeAt(i)
            actions.add(5.coerceAtMost(actions.size), phone)
        }
        // Each action opens one known app, and shows that same app's icon in the "Uygulama" set.
        return actions.map { action ->
            // The phone button follows the last call: a WhatsApp call shows WhatsApp's call icon and opens WhatsApp.
            if (action.id == "phone_dial") {
                val wa = runCatching { lastWhatsAppCall() }.getOrNull()
                if (wa != null) {
                    return@map action.copy(
                        label = "WhatsApp araması",
                        appIcon = realAppIdentity(wa, "WhatsApp").second ?: whatsAppCallIcon(),
                        onClick = { runCatching { packageManager.getLaunchIntentForPackage(wa)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } },
                    )
                }
            }
            if (action.id == "files_browse") return@map action
            val pkg = runCatching { appBehind(action.id) }.getOrNull() ?: return@map action
            val fallback = action.onClick
            action.copy(
                appIcon = realAppIdentity(pkg, "").second,
                appPicked = action.id in CATEGORY_ACTIONS,
                onClick = { if (!openInApp(action.id, pkg)) fallback() },
            )
        }
    }

    private fun relativeTime(millis: Long): String {
        if (millis <= 0) return ""
        val diff = System.currentTimeMillis() - millis
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        return when {
            diff < 0 -> "şimdi"
            minutes < 1 -> "az önce"
            minutes < 60 -> "$minutes dk"
            hours < 24 -> "$hours sa"
            days < 2 -> "dün"
            days < 7 -> "$days gün"
            else -> "${days / 7} hf"
        }
    }

    private companion object {
        val thumbCache = LruCache<String, ImageBitmap>(48)
        val identityCache = LruCache<String, Pair<String, ImageBitmap?>>(32)
    }
}

/** The second row of the top bar: one button per kind of app, showing the one opened last. */
internal val CATEGORY_ACTIONS = listOf("maps", "calendar_add", "mail", "youtube", "bank", "social")

private val CALCULATOR_APPS = listOf(
    "com.google.android.calculator", "com.nothing.calculator", "com.sec.android.app.popupcalculator",
    "com.android.calculator2", "com.miui.calculator", "com.oneplus.calculator",
)
private val AUTHENTICATOR_APPS = listOf(
    "com.google.android.apps.authenticator2", "com.azure.authenticator", "com.authy.authy", "com.twofasapp",
    "com.beemdevelopment.aegis", "org.fedorahosted.freeotp", "com.lastpass.authenticator", "proton.android.authenticator",
    "com.x8bit.bitwarden.authenticator", "com.okta.android.auth",
)
private val GALLERY_APPS = listOf(
    "com.google.android.apps.photos", "com.nothing.gallery", "com.sec.android.gallery3d", "com.miui.gallery",
    "com.oneplus.gallery", "com.coloros.gallery3d", "org.fossify.gallery", "com.simplemobiletools.gallery.pro",
)
private val SHOPPING_APPS = listOf(
    "trendyol.com", "com.pozitron.hepsiburada", "com.amazon.mShop.android.shopping", "com.getir", "com.inovel.app.yemeksepeti",
    "com.inomera.sm", "com.dmall.mfandroid", "com.ciceksepeti.ciceksepeti", "com.sahibinden", "com.dolap.android",
    "com.abtnprojects.ambatana", "com.ataexpress.tiklagelsin", "com.lcwaikiki.android", "com.inditex.zara", "com.ingka.ikea.app",
    "com.einnovation.temu", "com.alibaba.aliexpresshd", "com.zzkko", "com.ebay.mobile", "com.etsy.android",
    "com.ubercab.eats", "com.dd.doordash", "com.glovo", "com.wolt.android", "com.deliveroo.orderapp",
    "com.instacart.client", "com.walmart.android", "com.target.ui", "de.zalando.mobile", "fr.vinted",
)
private val NOTES_APPS = listOf(
    "com.google.android.keep", "com.samsung.android.app.notes", "com.microsoft.office.onenote", "notion.id",
    "com.evernote", "md.obsidian", "com.nothing.notes", "com.simplemobiletools.notes.pro", "net.cozic.joplin",
)

/** The order you put the second row's buttons in (hold one and drag it), kept across restarts. */
object CategoryOrder {
    private const val PREFS = "ando_settings"
    private const val KEY = "category_order"
    val order = androidx.compose.runtime.mutableStateOf(CATEGORY_ACTIONS)

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.split(',')?.filter { it in CATEGORY_ACTIONS }.orEmpty()
        // Buttons added in a later version join at the end.
        order.value = saved + CATEGORY_ACTIONS.filterNot { it in saved }
    }

    fun set(context: Context, ids: List<String>) {
        order.value = ids
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, ids.joinToString(",")).apply()
    }
}

private val MAP_APPS = MobilityApps.MAPS
private val CALENDAR_APPS = listOf(
    "com.google.android.calendar", "com.samsung.android.calendar", "com.nothing.calendar", "com.microsoft.office.outlook",
)
private val MAIL_APPS = listOf(
    "com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider",
    "com.yahoo.mobile.client.android.mail", "ch.protonmail.android", "com.readdle.spark",
)
private val VIDEO_APPS = listOf(
    "com.google.android.youtube", "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus",
    "com.blutv", "com.exxen.android", "tv.twitch.android.app", "com.mubi", "com.hbo.hbonow", "com.wbd.stream",
    "com.google.android.apps.youtube.kids", "com.vimeo.android.videoapp",
)
private val SOCIAL_APPS = listOf(
    "com.instagram.android", "com.instagram.barcelona", "com.twitter.android", "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill", "com.facebook.katana", "com.reddit.frontpage", "com.linkedin.android",
    "com.snapchat.android", "com.pinterest", "xyz.blueskyweb.app", "org.joinmastodon.android",
)

/** Messaging apps the dock's messaging button can be (besides WhatsApp and the phone's SMS app). */
private val MESSAGING_APPS = listOf(
    "com.google.android.apps.messaging", "com.samsung.android.messaging", "org.telegram.messenger", "org.thoughtcrime.securesms",
    "com.facebook.orca", "com.viber.voip", "jp.naver.line.android", "com.discord", "com.bip", "com.turkcell.bip",
)

package com.ando.launcher.data

import android.Manifest
import android.app.AppOpsManager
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
import androidx.compose.material.icons.filled.Sms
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

/** Every runtime permission the feed might need — requested together on first launch. */
val ALL_RUNTIME_PERMISSIONS: List<String> = buildList {
    add(Manifest.permission.READ_CALENDAR)
    add(Manifest.permission.READ_CALL_LOG)
    add(Manifest.permission.READ_SMS)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.READ_MEDIA_IMAGES) else add(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private val AI_APP_IDS = setOf("chatgpt", "claude", "gemini")
private val CHAT_APP_IDS = setOf("whatsapp", "telegram")
private val SOCIAL_APP_IDS = setOf("x", "reddit")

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

    fun appVersionLabel(): String = runCatching {
        val info = packageManager.getPackageInfo(context.packageName, 0)
        "Ando v${info.versionName}"
    }.getOrDefault("Ando")

    // ---- the unified history feed ----

    fun buildTimeline(): List<TimelineEntry> {
        val entries = mutableListOf<TimelineEntry>()
        if (isNotificationAccessEnabled()) {
            val notifications = NotificationStore.byPackage.value
            AppCatalog.notificationApps.forEach { entries += buildNotificationEntries(it, notifications) }
        }
        if (hasUsageAccess()) entries += buildAiUsageEntries()
        entries += buildPhotosEntries()
        entries += buildFilesEntries()
        entries += buildCallLogEntries()
        entries += buildSmsEntries()
        return entries.distinctBy { it.key }.sortedByDescending { it.timestampMillis }
    }

    private fun buildNotificationEntries(entry: CatalogEntry, notifications: Map<String, List<CapturedNotification>>): List<TimelineEntry> {
        val installedPackage = entry.packageCandidates.firstOrNull { isInstalled(it) } ?: return emptyList()
        val (name, iconBitmap) = realAppIdentity(installedPackage, entry.fallbackName)
        val openApp = { launchPackage(installedPackage) }

        if (installedPackage in AppCatalog.trackedMediaPackages) {
            return MediaHistoryStore.byPackage.value[installedPackage].orEmpty().map { track ->
                TimelineEntry(
                    key = "${entry.id}-${track.whenMillis}-${track.title}",
                    appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                    meta = relativeTime(track.whenMillis), timestampMillis = track.whenMillis,
                    content = EntryContent.Track(track.title, track.artist, track.art),
                    onClick = openApp,
                )
            }
        }

        return notifications[installedPackage].orEmpty().map { n ->
            val title = n.title.ifBlank { name }
            val content: EntryContent = when (entry.id) {
                in CHAT_APP_IDS -> EntryContent.Chat(
                    sender = title,
                    text = n.text,
                    avatar = n.avatar,
                    groupName = n.conversationTitle?.takeIf { n.isGroup || it != title },
                )
                in AI_APP_IDS -> EntryContent.AiChat(title, n.text)
                "mail" -> EntryContent.Email(sender = title, subject = n.text)
                "chrome" -> EntryContent.Web(title, n.text)
                "maps" -> EntryContent.Place(title, n.text)
                in SOCIAL_APP_IDS -> EntryContent.Social(author = title, text = n.text, avatar = n.avatar)
                else -> EntryContent.Generic(title, n.text)
            }
            TimelineEntry(
                key = "${entry.id}-${n.whenMillis}-${n.title}-${n.text.hashCode()}",
                appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                meta = relativeTime(n.whenMillis), timestampMillis = n.whenMillis,
                content = content,
                onClick = {
                    val opened = n.contentIntent?.let { runCatching { it.send() }.isSuccess } ?: false
                    if (!opened) openApp()
                },
            )
        }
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
    fun buildWhatsAppContacts(): List<ContactAvatar> {
        if (!isNotificationAccessEnabled()) return emptyList()
        val installedPackage = AppCatalog.whatsapp.packageCandidates.firstOrNull { isInstalled(it) } ?: return emptyList()
        val (name, _) = realAppIdentity(installedPackage, AppCatalog.whatsapp.fallbackName)
        val openApp = { launchPackage(installedPackage) }
        val captured = NotificationStore.byPackage.value[installedPackage].orEmpty().filterNot { it.isGroup }
        return captured.groupBy { it.title.ifBlank { name } }
            .map { (contactName, notificationsForContact) ->
                val latest = notificationsForContact.maxByOrNull { it.whenMillis }
                ContactAvatar(
                    name = contactName,
                    avatar = notificationsForContact.firstNotNullOfOrNull { it.avatar },
                    count = notificationsForContact.size,
                    onClick = {
                        val opened = latest?.contentIntent?.let { runCatching { it.send() }.isSuccess } ?: false
                        if (!opened) openApp()
                    },
                )
            }
            .sortedByDescending { it.count }
            .take(10)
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
                    items += TimelineEntry(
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
        val items = mutableListOf<TimelineEntry>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
                null, null, "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val addressCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                while (cursor.moveToNext() && items.size < 12) {
                    val address = cursor.getString(addressCol)
                    val body = cursor.getString(bodyCol) ?: ""
                    val dateMillis = cursor.getLong(dateCol)
                    val outgoing = cursor.getInt(typeCol) == Telephony.Sms.MESSAGE_TYPE_SENT
                    val otp = if (!outgoing && OTP_HINT.containsMatchIn(body)) OTP_DIGITS.find(body)?.groupValues?.get(1) else null
                    items += TimelineEntry(
                        key = "sms-$dateMillis-$address",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
                        content = EntryContent.Sms(sender = address ?: "Bilinmeyen", text = body, outgoing = outgoing, otpCode = otp),
                        onClick = {
                            if (!address.isNullOrBlank()) {
                                safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:" + Uri.encode(address))))
                            }
                        },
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
        actions += QuickAction("camera_photo", "Fotoğraf", Icons.Filled.CameraAlt, AppCatalog.camera.accent) {
            openCameraCapture(video = false)
        }
        actions += QuickAction("camera_video", "Video", Icons.Filled.Videocam, AppCatalog.files.accent) {
            openCameraCapture(video = true)
        }
        actions += QuickAction(
            "calendar_add", "Etkinlik", Icons.Filled.Event, AppCatalog.calendar.accent,
            missingPermission = Manifest.permission.READ_CALENDAR.takeUnless { hasPermission(it) },
        ) {
            safeStart(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
        }
        actions += QuickAction("phone_dial", "Ara", Icons.Filled.Call, AppCatalog.phone.accent) {
            safeStart(Intent(Intent.ACTION_DIAL))
        }
        actions += QuickAction("sms_new", "Mesaj", Icons.Filled.Sms, AppCatalog.messages.accent) {
            safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:")))
        }
        val hasFiles = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()
        actions += QuickAction(
            "files_browse", "Dosyalar", Icons.Filled.FolderOpen, Color(0xFF7B5CFA),
            missingPermission = if (hasFiles) null else MANAGE_STORAGE_ACCESS,
        ) {
            val downloadsUri = if (Build.VERSION.SDK_INT >= 29) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                Uri.parse("content://downloads/all_downloads")
            }
            val opened = runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, downloadsUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (!opened) safeStart(Intent("android.intent.action.VIEW_DOWNLOADS"))
        }
        return actions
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
            minutes < 60 -> "$minutes dk önce"
            hours < 24 -> "$hours sa önce"
            days < 2 -> "dün"
            days < 7 -> "$days gün önce"
            else -> "${days / 7} hf önce"
        }
    }

    private companion object {
        val thumbCache = LruCache<String, ImageBitmap>(48)
        val identityCache = LruCache<String, Pair<String, ImageBitmap?>>(32)
    }
}

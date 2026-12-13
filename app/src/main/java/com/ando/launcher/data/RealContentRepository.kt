package com.ando.launcher.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.webkit.MimeTypeMap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.DeviceStat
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

/** Sentinel for the "All files access" special permission the Files quick action needs on Android 11+. */
const val MANAGE_STORAGE_ACCESS = "manage_storage_access"

/** Every runtime permission the feed might need — requested together on first launch. */
val ALL_RUNTIME_PERMISSIONS: List<String> = buildList {
    add(Manifest.permission.READ_CALENDAR)
    add(Manifest.permission.READ_CALL_LOG)
    add(Manifest.permission.READ_SMS)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.READ_MEDIA_IMAGES) else add(Manifest.permission.READ_EXTERNAL_STORAGE)
}

/**
 * Turns real, on-device signals (installed apps' notifications, MediaStore, the call log,
 * SMS, the files you added, Spotify's play history) into one flat, chronologically sorted
 * [TimelineEntry] feed — no per-app grouping, just a real history. Nothing gathered here is
 * written anywhere but this device. A handful of things that aren't "things that already
 * happened" (taking a photo, adding a calendar event, device stats) live separately as
 * [QuickAction]s / [DeviceStat]s pinned above the feed.
 */
class RealContentRepository(private val context: Context) {

    private val packageManager = context.packageManager

    fun isNotificationAccessEnabled(): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // ---- the unified history feed ----

    fun buildTimeline(): List<TimelineEntry> {
        val entries = mutableListOf<TimelineEntry>()
        if (isNotificationAccessEnabled()) {
            val notifications = NotificationStore.byPackage.value
            AppCatalog.notificationApps.forEach { entries += buildNotificationEntries(it, notifications) }
        }
        entries += buildPhotosEntries()
        entries += buildFilesEntries()
        entries += buildCallLogEntries()
        entries += buildSmsEntries()
        return entries.sortedByDescending { it.timestampMillis }
    }

    private fun buildNotificationEntries(entry: CatalogEntry, notifications: Map<String, List<CapturedNotification>>): List<TimelineEntry> {
        val installedPackage = entry.packageCandidates.firstOrNull { isInstalled(it) } ?: return emptyList()
        val (name, iconBitmap) = realAppIdentity(installedPackage, entry.fallbackName)
        val openApp = { launchPackage(installedPackage) }

        if (entry.id == "spotify") {
            return MediaHistoryStore.byPackage.value[installedPackage].orEmpty().map { track ->
                TimelineEntry(
                    key = "spotify-${track.whenMillis}-${track.title}",
                    appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                    title = track.title, subtitle = track.artist.ifBlank { "Spotify" },
                    meta = relativeTime(track.whenMillis), timestampMillis = track.whenMillis,
                    onClick = openApp,
                )
            }
        }

        return notifications[installedPackage].orEmpty().map { notification ->
            TimelineEntry(
                key = "${entry.id}-${notification.whenMillis}-${notification.title}",
                appName = name, appIcon = entry.fallbackIcon, appIconBitmap = iconBitmap, accent = entry.accent,
                title = notification.title.ifBlank { name }, subtitle = notification.text,
                meta = relativeTime(notification.whenMillis), timestampMillis = notification.whenMillis,
                onClick = {
                    val opened = notification.contentIntent?.let { runCatching { it.send() }.isSuccess } ?: false
                    if (!opened) openApp()
                },
            )
        }
    }

    /** "En sık yazışılanlar" — built from how often each sender has shown up in captured
     *  WhatsApp notifications, since WhatsApp exposes no contact-frequency API of its own. */
    fun buildWhatsAppContacts(): List<ContactAvatar> {
        if (!isNotificationAccessEnabled()) return emptyList()
        val installedPackage = AppCatalog.whatsapp.packageCandidates.firstOrNull { isInstalled(it) } ?: return emptyList()
        val (name, _) = realAppIdentity(installedPackage, AppCatalog.whatsapp.fallbackName)
        val openApp = { launchPackage(installedPackage) }
        val captured = NotificationStore.byPackage.value[installedPackage].orEmpty()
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
            .take(8)
    }

    private fun isInstalled(packageName: String): Boolean = runCatching {
        packageManager.getApplicationInfo(packageName, 0)
        true
    }.getOrDefault(false)

    private fun realAppIdentity(packageName: String, fallbackName: String): Pair<String, ImageBitmap?> = runCatching {
        val appInfo = packageManager.getApplicationInfo(packageName, 0)
        val label = packageManager.getApplicationLabel(appInfo).toString()
        val icon = packageManager.getApplicationIcon(appInfo).toImageBitmap()
        label to icon
    }.getOrDefault(fallbackName to null)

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
                    items += TimelineEntry(
                        key = "photo-$uri",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        title = cursor.getString(nameCol) ?: "Fotoğraf",
                        subtitle = cursor.getString(bucketCol) ?: "",
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
                        thumbBitmap = loadImageThumbnail(uri),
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
            if (video) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "Ando_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                }
                val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                safeStart(
                    Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                        if (uri != null) {
                            putExtra(MediaStore.EXTRA_OUTPUT, uri)
                            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        }
                    },
                )
            } else {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "Ando_${System.currentTimeMillis()}.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                safeStart(
                    Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        if (uri != null) {
                            putExtra(MediaStore.EXTRA_OUTPUT, uri)
                            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        }
                    },
                )
            }
        }
    }

    private fun loadImageThumbnail(uri: Uri): ImageBitmap? = runCatching {
        val targetSize = 160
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
    }.getOrNull()

    // ---- Call log ----

    private fun buildCallLogEntries(): List<TimelineEntry> {
        if (!hasPermission(Manifest.permission.READ_CALL_LOG)) return emptyList()
        val entry = AppCatalog.phone
        val items = mutableListOf<TimelineEntry>()
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                null, null, "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val numberCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                while (cursor.moveToNext() && items.size < 12) {
                    val name = cursor.getString(nameCol)
                    val number = cursor.getString(numberCol)
                    val dateMillis = cursor.getLong(dateCol)
                    items += TimelineEntry(
                        key = "call-$dateMillis-$number",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        title = name?.takeIf { it.isNotBlank() } ?: number ?: "Bilinmeyen",
                        subtitle = callTypeLabel(cursor.getInt(typeCol)),
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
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

    private fun callTypeLabel(type: Int): String = when (type) {
        CallLog.Calls.INCOMING_TYPE -> "Gelen arama"
        CallLog.Calls.OUTGOING_TYPE -> "Giden arama"
        CallLog.Calls.MISSED_TYPE -> "Cevapsız arama"
        CallLog.Calls.REJECTED_TYPE -> "Reddedildi"
        CallLog.Calls.BLOCKED_TYPE -> "Engellendi"
        else -> "Arama"
    }

    // ---- SMS ----

    private fun buildSmsEntries(): List<TimelineEntry> {
        if (!hasPermission(Manifest.permission.READ_SMS)) return emptyList()
        val entry = AppCatalog.messages
        val items = mutableListOf<TimelineEntry>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                null, null, "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val addressCol = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyCol = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateCol = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                while (cursor.moveToNext() && items.size < 12) {
                    val address = cursor.getString(addressCol)
                    val dateMillis = cursor.getLong(dateCol)
                    items += TimelineEntry(
                        key = "sms-$dateMillis-$address",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        title = address ?: "Bilinmeyen",
                        subtitle = cursor.getString(bodyCol) ?: "",
                        meta = relativeTime(dateMillis), timestampMillis = dateMillis,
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
                .flatMap { dir -> dir.listFiles()?.filter { it.isFile } ?: emptyList() }
                .sortedByDescending { it.lastModified() }
                .take(12)
                .forEach { file ->
                    items += TimelineEntry(
                        key = "file-${file.absolutePath}",
                        appName = entry.fallbackName, appIcon = entry.fallbackIcon, appIconBitmap = null, accent = entry.accent,
                        title = file.name, subtitle = humanFileSize(file.length()),
                        meta = relativeTime(file.lastModified()), timestampMillis = file.lastModified(),
                        onClick = { openFile(file) },
                    )
                }
        }
        return items
    }

    private fun openFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = MimeTypeMap.getFileExtensionFromUrl(file.name)
                ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
                ?: "*/*"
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
        actions += QuickAction("camera_video", "Video", Icons.Filled.Videocam, AppCatalog.camera.accent) {
            openCameraCapture(video = true)
        }
        actions += if (hasPermission(Manifest.permission.READ_CALENDAR)) {
            QuickAction("calendar_add", "Takvime ekle", Icons.Filled.Add, AppCatalog.calendar.accent) {
                safeStart(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
            }
        } else {
            QuickAction("calendar_add", "Takvim: izin ver", Icons.Filled.Add, AppCatalog.calendar.accent, missingPermission = Manifest.permission.READ_CALENDAR) {}
        }
        actions += QuickAction("phone_dial", "Ara", Icons.Filled.Call, AppCatalog.phone.accent) {
            safeStart(Intent(Intent.ACTION_DIAL))
        }
        actions += QuickAction("sms_new", "Yeni mesaj", Icons.Filled.Edit, AppCatalog.messages.accent) {
            safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:")))
        }
        actions += if (Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()) {
            QuickAction("files_browse", "Dosyalara gözat", Icons.Filled.FolderOpen, AppCatalog.files.accent) {
                val downloadsUri = if (Build.VERSION.SDK_INT >= 29) {
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI
                } else {
                    Uri.parse("content://downloads/all_downloads")
                }
                safeStart(Intent(Intent.ACTION_VIEW, downloadsUri))
            }
        } else {
            QuickAction("files_browse", "Dosyalar: izin ver", Icons.Filled.FolderOpen, AppCatalog.files.accent, missingPermission = MANAGE_STORAGE_ACCESS) {}
        }
        return actions
    }

    // ---- pinned device status strip ----

    fun buildDeviceStats(): List<DeviceStat> {
        val items = mutableListOf<DeviceStat>()

        runCatching {
            val info = packageManager.getPackageInfo(context.packageName, 0)
            val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            items += DeviceStat(
                title = "Ando v${info.versionName} (build $versionCode)",
                value = "",
                onClick = { safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) },
            )
        }

        runCatching {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                items += DeviceStat(
                    title = "Batarya", value = "%${level * 100 / scale}",
                    onClick = { safeStart(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) },
                )
            }
        }

        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            items += DeviceStat(
                title = "Depolama", value = "${(100 * stat.availableBytes / stat.totalBytes)}%",
                onClick = { safeStart(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) },
            )
        }

        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val network = when {
                caps == null -> "Yok"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil"
                else -> "Var"
            }
            items += DeviceStat(title = "Ağ", value = network, onClick = { safeStart(Intent(Settings.ACTION_WIFI_SETTINGS)) })
        }

        return items
    }

    private fun relativeTime(millis: Long, future: Boolean = false): String {
        if (millis <= 0) return ""
        val now = System.currentTimeMillis()
        val diff = if (future) millis - now else now - millis
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        val prefix = if (future) "içinde " else ""
        val suffix = if (future) "" else " önce"
        return when {
            diff < 0 -> "şimdi"
            minutes < 1 -> "az önce"
            minutes < 60 -> "$prefix$minutes dk$suffix"
            hours < 24 -> "$prefix$hours sa$suffix"
            days < 2 -> if (future) "yarın" else "dün"
            days < 7 -> "$prefix$days gün$suffix"
            else -> "$prefix${days / 7} hf$suffix"
        }
    }
}

package com.ando.launcher.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Keeps the installed app current: reads the build manifest CI publishes for this project,
 * downloads a newer APK from the project's GitHub releases, checks its SHA-256 against the
 * manifest and hands it to the system installer. On Android 12+ an app may update itself
 * without a confirmation tap; on older versions the system shows its usual install prompt.
 */
object Updater {
    /** The API answers with the file as it is now; the raw CDN can serve a copy up to five minutes old. */
    private const val MANIFEST_API_URL = "https://api.github.com/repos/kem4lk/ando/contents/manifest.json?ref=apk-latest"
    private const val MANIFEST_URL = "https://raw.githubusercontent.com/kem4lk/ando/apk-latest/manifest.json"
    private const val PREFS = "ando_update"
    private const val CHECK_INTERVAL_MS = 5 * 60 * 1000L

    /** One short line for the footer ("" when there is nothing to say). */
    val status = MutableStateFlow("")

    /** A new version is there but Ando may not install apps yet: the version line's tap opens that permission. */
    @Volatile var needsPermission = false
        private set

    @Volatile private var running = false
    private var lastCheck = 0L

    fun canInstall(context: Context): Boolean = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    private fun currentBuild(context: Context): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(Long.MAX_VALUE)

    /** Cheap to call often: does nothing if a check ran within the last five minutes (unless [force]). */
    fun check(context: Context, force: Boolean = false) {
        // The Play version is updated by the Play Store (and has no internet). "Tamamen cihazda"
        // never looks by itself, but a tap on the version line ([force]) is your own request: it does.
        if (com.ando.launcher.data.Privacy.playBuild) return
        if (!force && !com.ando.launcher.data.Privacy.networkAllowed()) return
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        if (running || (!force && now - lastCheck < CHECK_INTERVAL_MS)) return
        running = true
        lastCheck = now
        thread(name = "ando-update") {
            try {
                run(app, force)
            } catch (e: Exception) {
                // Always say why: a silent failure looks exactly like "no update".
                status.value = "Güncelleme başarısız · " + (e.message ?: e.javaClass.simpleName).take(60)
            } finally {
                running = false
            }
        }
    }

    private fun run(context: Context, force: Boolean) {
        if (force) status.value = "Güncelleme denetleniyor…"
        val manifest = JSONObject(
            String(runCatching { fetch(MANIFEST_API_URL, "application/vnd.github.raw") }.getOrElse { fetch(MANIFEST_URL) }),
        )
        val build = manifest.optLong("run_number")
        val version = manifest.optString("version")
        val url = manifest.optString("url")
        if (build <= currentBuild(context) || url.isBlank()) {
            status.value = if (force) "Güncel" else ""
            return
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // A build that already failed to install is not retried on its own (no install loops).
        if (!force && prefs.getLong("failed_build", -1) == build) return
        if (!canInstall(context)) {
            needsPermission = true
            status.value = "v$version hazır · kurma izni için dokun"
            return
        }
        needsPermission = false

        status.value = "v$version indiriliyor…"
        val apk = File(context.cacheDir, "update.apk")
        download(url, apk)
        val digest = MessageDigest.getInstance("SHA-256").digest(apk.readBytes()).joinToString("") { "%02x".format(it) }
        if (!digest.equals(manifest.optString("sha256"), ignoreCase = true)) {
            apk.delete()
            status.value = "Güncelleme doğrulanamadı"
            return
        }

        status.value = "v$version kuruluyor…"
        prefs.edit().putLong("pending_build", build).apply()
        install(context, apk)
    }

    private fun open(url: String, accept: String? = null): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Ando-Updater")
        connection.useCaches = false
        if (accept != null) connection.setRequestProperty("Accept", accept)
        if (connection.responseCode !in 200..299) {
            connection.disconnect()
            error("HTTP ${connection.responseCode}")
        }
        return connection
    }

    private fun fetch(url: String, accept: String? = null): ByteArray {
        val connection = open(url, accept)
        try {
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, target: File) {
        val connection = open(url)
        try {
            connection.inputStream.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        } finally {
            connection.disconnect()
        }
    }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("ando", 0, apk.length()).use { output ->
                apk.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val callback = PendingIntent.getBroadcast(context, sessionId, Intent(context, UpdateReceiver::class.java), flags)
            session.commit(callback.intentSender)
        }
    }

    internal fun onInstallFailed(context: Context, message: String?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putLong("failed_build", prefs.getLong("pending_build", -1)).apply()
        status.value = "Güncelleme kurulamadı" + (message?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
    }
}

/** Receives the installer's verdict for a self-update session. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // The system wants a confirmation tap (older Android, or its own policy).
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    Updater.status.value = "Güncelleme onayını bekliyor"
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.status.value = ""
            else -> Updater.onInstallFailed(context, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}

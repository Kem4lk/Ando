package com.ando.launcher.data

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.edit
import com.ando.launcher.util.toImageBitmap
import java.util.concurrent.TimeUnit

data class LauncherApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap,
    /** Installed after Ando was set up and not opened since. */
    val isNew: Boolean = false,
)

/**
 * Every app on the device that can be launched from a home screen — backs the search screen.
 * Order: apps installed since the last look and not opened yet first (newest first), then the
 * ones you used most recently,
 * then everything else alphabetically.
 */
class AllAppsRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("ando_app_launches", Context.MODE_PRIVATE)

    /** Every package seen so far, and when each newcomer was first seen. */
    private val known = context.getSharedPreferences("ando_known_apps", Context.MODE_PRIVATE)

    fun loadAll(): List<LauncherApp> {
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val lastUsed = lastUsedByPackage(now)
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        data class Row(val app: LauncherApp, val installedAt: Long, val usedAt: Long)
        val resolved = pm.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
        val newSince = detectNewcomers(resolved.map { it.activityInfo.packageName }, now)
        val rows = resolved
            .mapNotNull { resolveInfo ->
                runCatching {
                    val pkg = resolveInfo.activityInfo.packageName
                    val installedAt = runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L)
                    val usedAt = maxOf(lastUsed[pkg] ?: 0L, prefs.getLong(pkg, 0L))
                    val seenAt = newSince[pkg]
                    // Opened at any point after installing (even from the store's "Open") ends "new".
                    val isNew = seenAt != null && usedAt <= (if (installedAt > 0) installedAt else seenAt)
                    Row(
                        LauncherApp(resolveInfo.loadLabel(pm).toString(), pkg, resolveInfo.loadIcon(pm).toImageBitmap(), isNew),
                        installedAt,
                        usedAt,
                    )
                }.getOrNull()
            }
        val (fresh, rest) = rows.partition { it.app.isNew }
        val (used, unused) = rest.partition { it.usedAt > 0 }
        // Opened since: no longer new.
        known.edit { rows.filter { newSince.containsKey(it.app.packageName) && !it.app.isNew }.forEach { remove(NEW_PREFIX + it.app.packageName) } }
        return fresh.sortedByDescending { it.installedAt }.map { it.app } +
            used.sortedByDescending { it.usedAt }.map { it.app } +
            unused.sortedBy { it.app.label.lowercase() }.map { it.app }
    }

    /** When each app was last in the foreground, from usage access (empty without it). */
    private fun lastUsedByPackage(now: Long): Map<String, Long> = runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        usm.queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(60), now)
            .mapValues { it.value.lastTimeUsed }
            .filterValues { it > 0 }
    }.getOrDefault(emptyMap())

    fun launch(app: LauncherApp) {
        // Also remembered here, so the order works without usage access.
        prefs.edit { putLong(app.packageName, System.currentTimeMillis()) }
        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * Packages not seen before are new from the moment they show up. The very first look only
     * records what is already installed, so nothing is "new" just because Ando was installed.
     */
    private fun detectNewcomers(packages: List<String>, now: Long): Map<String, Long> {
        val firstLook = !known.getBoolean(BASELINE, false)
        known.edit {
            putBoolean(BASELINE, true)
            packages.forEach { pkg ->
                if (!known.contains(KNOWN_PREFIX + pkg)) {
                    putBoolean(KNOWN_PREFIX + pkg, true)
                    if (!firstLook) putLong(NEW_PREFIX + pkg, now)
                }
            }
        }
        return packages.mapNotNull { pkg -> known.getLong(NEW_PREFIX + pkg, 0L).takeIf { it > 0 }?.let { pkg to it } }.toMap()
    }

    private companion object {
        const val BASELINE = "__baseline"
        const val KNOWN_PREFIX = "k:"
        const val NEW_PREFIX = "n:"
    }
}

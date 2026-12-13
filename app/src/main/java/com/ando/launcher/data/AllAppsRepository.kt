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
    /** Installed in the last few days and not opened since. */
    val isNew: Boolean = false,
)

/**
 * Every app on the device that can be launched from a home screen — backs the search screen.
 * Order: freshly installed apps first (newest first), then the ones you used most recently,
 * then everything else alphabetically.
 */
class AllAppsRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("ando_app_launches", Context.MODE_PRIVATE)

    fun loadAll(): List<LauncherApp> {
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val lastUsed = lastUsedByPackage(now)
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        data class Row(val app: LauncherApp, val installedAt: Long, val usedAt: Long)
        val rows = pm.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { resolveInfo ->
                runCatching {
                    val pkg = resolveInfo.activityInfo.packageName
                    val installedAt = runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrDefault(0L)
                    val usedAt = maxOf(lastUsed[pkg] ?: 0L, prefs.getLong(pkg, 0L))
                    val isNew = now - installedAt < NEW_FOR_MS && usedAt <= installedAt + 60_000
                    Row(
                        LauncherApp(resolveInfo.loadLabel(pm).toString(), pkg, resolveInfo.loadIcon(pm).toImageBitmap(), isNew),
                        installedAt,
                        usedAt,
                    )
                }.getOrNull()
            }
        val (fresh, rest) = rows.partition { it.app.isNew }
        val (used, unused) = rest.partition { it.usedAt > 0 }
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

    private companion object {
        val NEW_FOR_MS = TimeUnit.DAYS.toMillis(3)
    }
}

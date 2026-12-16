package com.ando.launcher.data

import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.concurrent.TimeUnit

/**
 * When each app was last used. With usage access, Android says so for every app; without it (the
 * Play version starts without), Ando still knows every app it opened itself — from home, the
 * dock, search, a card or a notification — so "the app of that kind used last" keeps working.
 */
object LastUse {
    private const val PREFS = "ando_app_launches"

    /** Ando just opened [pkg]. */
    fun record(context: Context, pkg: String?) {
        if (pkg.isNullOrBlank() || pkg == "android" || "resolver" in pkg || pkg == context.packageName) return
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(pkg, System.currentTimeMillis()).apply()
        }
    }

    /** Package → last use (millis) over the last [days], from both sources. */
    fun map(context: Context, days: Long): Map<String, Long> {
        val now = System.currentTimeMillis()
        val since = now - TimeUnit.DAYS.toMillis(days)
        val out = HashMap<String, Long>()
        runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            usm.queryAndAggregateUsageStats(since, now).forEach { (pkg, s) -> if (s.lastTimeUsed > 0L) out[pkg] = s.lastTimeUsed }
        }
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (pkg, v) ->
                val at = (v as? Long) ?: return@forEach
                if (at >= since && at > (out[pkg] ?: 0L)) out[pkg] = at
            }
        }
        return out
    }
}

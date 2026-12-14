package com.ando.launcher.notifications

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class AppPage(val pkg: String, val title: String, val atMillis: Long)

/** Page names seen on screen in apps like Notion (written by [AndoScreenReaderService]), newest first. */
object AppPageStore {
    private const val PREFS = "ando_app_pages"
    private const val KEY = "pages"
    private const val MAX = 60

    @Volatile var pages: List<AppPage> = emptyList(); private set
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        pages = runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { AppPage(it.optString("p"), it.optString("t"), it.optLong("a")) } }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun record(context: Context, pkg: String, title: String) {
        load(context)
        val first = pages.firstOrNull { it.pkg == pkg }
        val now = System.currentTimeMillis()
        // Same page still open: only refresh its time now and then.
        if (first != null && first.title == title && now - first.atMillis < 30_000) return
        val list = (listOf(AppPage(pkg, title, now)) + pages.filterNot { it.pkg == pkg && it.title == title }).take(MAX)
        pages = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY, JSONArray().apply { list.forEach { put(JSONObject().put("p", it.pkg).put("t", it.title).put("a", it.atMillis)) } }.toString())
        }
    }

    /** The last page seen in [pkg] up to [untilMillis] (a visit's end), if seen during that visit. */
    fun pageAt(context: Context, pkg: String, fromMillis: Long, untilMillis: Long): String? {
        load(context)
        return pages.firstOrNull { it.pkg == pkg && it.atMillis in (fromMillis - 60_000)..(untilMillis + 60_000) }?.title
    }
}

package com.ando.launcher.notifications

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class WebVisit(val url: String, val title: String, val atMillis: Long)

/**
 * Pages seen in Chrome, written by [AndoScreenReaderService] while Chrome is on screen (Chrome
 * shares neither its tabs nor its history with other apps). One entry per address, newest first.
 */
object WebVisitStore {
    private const val PREFS = "ando_web_visits"
    private const val KEY = "visits"
    private const val MAX = 80

    private val _visits = MutableStateFlow<List<WebVisit>>(emptyList())
    val visits: StateFlow<List<WebVisit>> = _visits
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        _visits.value = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                array.getJSONObject(i).let { WebVisit(it.optString("u"), it.optString("t"), it.optLong("a")) }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun record(context: Context, url: String, title: String) {
        load(context)
        val now = System.currentTimeMillis()
        val previous = _visits.value.firstOrNull { it.url == url }
        // Still on the same page: nothing new to say (and no write for every repaint).
        if (previous != null && previous === _visits.value.firstOrNull() && previous.title == title.ifBlank { previous.title }) return
        val visit = WebVisit(url, title.ifBlank { previous?.title.orEmpty() }, now)
        val list = (listOf(visit) + _visits.value.filterNot { it.url == url }).take(MAX)
        _visits.value = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY, JSONArray().apply { list.forEach { put(JSONObject().put("u", it.url).put("t", it.title).put("a", it.atMillis)) } }.toString())
        }
    }
}

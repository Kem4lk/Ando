package com.ando.launcher.notifications

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SentMessage(val text: String, val atMillis: Long)

/** One WhatsApp chat as last seen on screen: what you sent from it, and every line already known. */
data class SentChat(val title: String, val sent: List<SentMessage>, val known: List<String>)

/**
 * Messages you sent inside WhatsApp itself. Those never show up as notifications, so
 * [AndoScreenReaderService] reads them off the chat screen: a message counts as newly sent when
 * it is yours and sits below everything already seen in that chat (scrolling up to older
 * messages therefore never makes them "new"). The first look at a chat only learns what is there.
 */
object ChatSentStore {
    private const val PREFS = "ando_chat_sent"
    private const val MAX_CHATS = 60
    private const val MAX_SENT = 10
    private const val MAX_KNOWN = 300

    private val _byPackage = MutableStateFlow<Map<String, List<SentChat>>>(emptyMap())
    val byPackage: StateFlow<Map<String, List<SentChat>>> = _byPackage
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        val result = mutableMapOf<String, List<SentChat>>()
        for ((pkg, value) in context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all) {
            if (value is String) result[pkg] = runCatching { decode(value) }.getOrDefault(emptyList())
        }
        _byPackage.value = result
        loaded = true
    }

    /** [visible]: the chat's messages on screen, top to bottom, each with whether it is yours. */
    @Synchronized
    fun record(context: Context, packageName: String, title: String, visible: List<Pair<String, Boolean>>) {
        load(context)
        val chats = _byPackage.value[packageName].orEmpty()
        val previous = chats.firstOrNull { it.title == title }
        val now = System.currentTimeMillis()
        val updated = if (previous == null) {
            SentChat(title, emptyList(), visible.map { it.first }.distinct().takeLast(MAX_KNOWN))
        } else {
            val known = previous.known.toHashSet() + previous.sent.map { it.text }
            val lastKnown = visible.indexOfLast { it.first in known }
            val fresh = visible.drop(lastKnown + 1).filter { it.second }.map { SentMessage(it.first, now) }
            if (fresh.isEmpty() && visible.all { it.first in known }) return
            SentChat(
                title = title,
                sent = (previous.sent + fresh).takeLast(MAX_SENT),
                known = (previous.known + visible.map { it.first }).distinct().takeLast(MAX_KNOWN),
            )
        }
        val list = (listOf(updated) + chats.filterNot { it.title == title }).take(MAX_CHATS)
        _byPackage.value = _byPackage.value + (packageName to list)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(packageName, encode(list)) }
    }

    private fun encode(list: List<SentChat>): String = JSONArray().apply {
        list.forEach { chat ->
            put(
                JSONObject().apply {
                    put("t", chat.title)
                    put("s", JSONArray().apply { chat.sent.forEach { put(JSONObject().put("x", it.text).put("a", it.atMillis)) } })
                    put("k", JSONArray().apply { chat.known.forEach { put(it) } })
                },
            )
        }
    }.toString()

    private fun decode(value: String): List<SentChat> {
        val array = JSONArray(value)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val sent = o.optJSONArray("s") ?: JSONArray()
            val known = o.optJSONArray("k") ?: JSONArray()
            SentChat(
                title = o.optString("t"),
                sent = (0 until sent.length()).map { j -> sent.getJSONObject(j).let { SentMessage(it.optString("x"), it.optLong("a")) } },
                known = (0 until known.length()).map { known.optString(it) },
            )
        }
    }
}

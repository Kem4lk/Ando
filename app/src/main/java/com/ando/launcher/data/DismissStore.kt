package com.ando.launcher.data

import android.content.Context
import androidx.core.content.edit
import com.ando.launcher.model.EntryContent
import com.ando.launcher.model.TimelineEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Cards swiped away or cleared, and live cards minimised to the top bar. A card stays hidden
 * until it says something new (a new message in that chat, a new call, a new question to the
 * AI); a newer time alone does not bring it back, since apps re-post the same thing.
 * Nothing is deleted from the phone; this only changes what the home feed shows.
 */
object DismissStore {
    private const val PREFS = "ando_dismissed"
    private const val CLEARED_AT = "__cleared_at"
    private const val LIVE_PREFIX = "__live:"
    private const val MAX_KEYS = 500

    data class Hidden(val at: Long, val signature: Int)

    data class State(
        val byKey: Map<String, Hidden> = emptyMap(),
        val clearedAt: Long = 0,
        /** Live notification keys (and now-playing tracks) minimised to the top bar. */
        val live: Set<String> = emptySet(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val byKey = HashMap<String, Hidden>()
        val live = HashSet<String>()
        prefs.all.forEach { (k, v) ->
            when {
                k == CLEARED_AT -> Unit
                k.startsWith(LIVE_PREFIX) -> live += k.removePrefix(LIVE_PREFIX)
                v is String -> v.split('|').let { p -> byKey[k] = Hidden(p[0].toLongOrNull() ?: 0, p.getOrNull(1)?.toIntOrNull() ?: 0) }
                v is Long -> byKey[k] = Hidden(v, 0)
            }
        }
        _state.value = State(byKey, prefs.getLong(CLEARED_AT, 0), live)
    }

    /** What the card says: when this is unchanged, the card stays hidden whatever its time. */
    fun signature(entry: TimelineEntry): Int = when (val c = entry.content) {
        is EntryContent.Chat -> listOf(c.sender, c.groupName, c.text)
        is EntryContent.Sms -> listOf(c.sender, c.text)
        is EntryContent.AiChat -> listOf(c.title, c.text)
        is EntryContent.AiConversation -> listOf(c.title, c.summary)
        is EntryContent.Email -> listOf(c.sender, c.subject)
        is EntryContent.Track -> listOf(c.title, c.artist)
        is EntryContent.Web -> listOf(c.title, c.text)
        is EntryContent.Place -> listOf(c.title, c.text)
        is EntryContent.Social -> listOf(c.author, c.text)
        is EntryContent.Generic -> listOf(c.title, c.text)
        else -> listOf(entry.key, entry.timestampMillis.toString())
    }.joinToString("\u0001").hashCode()

    fun isHidden(state: State, entry: TimelineEntry): Boolean {
        val hidden = state.byKey[entry.key]
        if (hidden != null && (entry.timestampMillis <= hidden.at || signature(entry) == hidden.signature)) return true
        return hidden == null && entry.timestampMillis <= state.clearedAt
    }

    fun dismiss(context: Context, entry: TimelineEntry) =
        // A gallery card hides each photo in it; a new photo later shows up on its own.
        dismissAll(context, (entry.content as? com.ando.launcher.model.EntryContent.Gallery)?.members ?: listOf(entry), clearedAt = null)

    /** Hides everything on the feed now; anything that says something new shows up as usual. */
    fun clearAll(context: Context, entries: List<TimelineEntry>) =
        dismissAll(context, entries, clearedAt = entries.maxOfOrNull { it.timestampMillis } ?: System.currentTimeMillis())

    private fun dismissAll(context: Context, entries: List<TimelineEntry>, clearedAt: Long?) {
        val added = entries.associate { it.key to Hidden(maxOf(it.timestampMillis, 1L), signature(it)) }
        val byKey = (_state.value.byKey + added).entries.sortedByDescending { it.value.at }.take(MAX_KEYS).associate { it.key to it.value }
        _state.value = _state.value.copy(byKey = byKey, clearedAt = maxOf(clearedAt ?: 0L, _state.value.clearedAt))
        save(context)
    }

    fun hideLive(context: Context, key: String) {
        _state.value = _state.value.copy(live = _state.value.live + key)
        save(context)
    }

    fun restoreLive(context: Context, key: String) {
        _state.value = _state.value.copy(live = _state.value.live - key)
        save(context)
    }

    /** Forgets minimised live notifications that are gone (now-playing entries are kept). */
    /** Prefix of a working AI conversation folded into a round icon (see [aiLiveKey]). */
    const val AI_LIVE = "ailive|"

    fun aiLiveKey(entry: TimelineEntry): String = AI_LIVE + entry.key

    fun pruneLive(context: Context, present: Set<String>) {
        val kept = _state.value.live.filter { it.startsWith("np|") || it.startsWith(AI_LIVE) || it in present }.toSet()
        if (kept.size == _state.value.live.size) return
        _state.value = _state.value.copy(live = kept)
        save(context)
    }

    private fun save(context: Context) {
        val state = _state.value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            clear()
            state.byKey.forEach { (k, v) -> putString(k, "${v.at}|${v.signature}") }
            putLong(CLEARED_AT, state.clearedAt)
            state.live.forEach { putBoolean(LIVE_PREFIX + it, true) }
        }
    }
}

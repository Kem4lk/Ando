package com.ando.launcher.data

import android.content.Context
import androidx.core.content.edit
import com.ando.launcher.model.TimelineEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Cards swiped away or cleared. A card stays hidden only until something newer happens in it
 * (a new message in that chat, a new call from that person, ...), then it comes back.
 * Nothing is deleted from the phone; this only changes what the home feed shows.
 */
object DismissStore {
    private const val PREFS = "ando_dismissed"
    private const val CLEARED_AT = "__cleared_at"
    private const val MAX_KEYS = 500

    data class State(val byKey: Map<String, Long> = emptyMap(), val clearedAt: Long = 0)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val byKey = prefs.all.filterKeys { it != CLEARED_AT }.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()
        _state.value = State(byKey, prefs.getLong(CLEARED_AT, 0))
    }

    fun isHidden(state: State, entry: TimelineEntry): Boolean =
        entry.timestampMillis <= state.clearedAt || (state.byKey[entry.key]?.let { entry.timestampMillis <= it } ?: false)

    fun dismiss(context: Context, entry: TimelineEntry) {
        val at = maxOf(entry.timestampMillis, 1L)
        val byKey = (_state.value.byKey + (entry.key to at)).entries.sortedByDescending { it.value }.take(MAX_KEYS).associate { it.key to it.value }
        _state.value = _state.value.copy(byKey = byKey)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            clear()
            byKey.forEach { (k, v) -> putLong(k, v) }
            putLong(CLEARED_AT, _state.value.clearedAt)
        }
    }

    /** Hides everything that has happened so far; anything newer shows up as usual. */
    fun clearAll(context: Context, upTo: Long) {
        _state.value = State(emptyMap(), maxOf(upTo, _state.value.clearedAt))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            clear()
            putLong(CLEARED_AT, _state.value.clearedAt)
        }
    }
}

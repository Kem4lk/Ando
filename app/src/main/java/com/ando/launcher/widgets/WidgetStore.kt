package com.ando.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit

/** The widgets placed on Ando's widget page, in order, by their system widget id. */
object WidgetStore {
    const val HOST_ID = 0x414E

    private const val PREFS = "ando_widgets"
    private const val KEY = "ids"
    private const val SIZES = "sizes"

    val ids = mutableStateOf<List<Int>>(emptyList())

    /** Chosen sizes: part of the row's width (0.25…1) and height in dp. */
    val sizes = mutableStateOf<Map<Int, Pair<Float, Float>>>(emptyMap())

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        val manager = AppWidgetManager.getInstance(context)
        // A widget whose app was removed is dropped.
        ids.value = saved.split(',').mapNotNull { it.toIntOrNull() }.filter { manager.getAppWidgetInfo(it) != null }
        sizes.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(SIZES, "").orEmpty()
            .split(',').mapNotNull { part ->
                val bits = part.split(':')
                val id = bits.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                val w = bits.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
                val h = bits.getOrNull(2)?.toFloatOrNull() ?: return@mapNotNull null
                id to (w to h)
            }.toMap()
    }

    fun resize(context: Context, id: Int, widthFraction: Float, heightDp: Float) {
        sizes.value = sizes.value + (id to (widthFraction to heightDp))
        saveSizes(context)
    }

    private fun saveSizes(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(SIZES, sizes.value.entries.joinToString(",") { (id, s) -> "$id:${s.first}:${s.second}" })
        }
    }

    fun add(context: Context, id: Int) = save(context, (ids.value - id) + id)

    fun remove(context: Context, host: AppWidgetHost, id: Int) {
        runCatching { host.deleteAppWidgetId(id) }
        save(context, ids.value - id)
        sizes.value = sizes.value - id
        saveSizes(context)
    }

    fun move(context: Context, id: Int, by: Int) {
        val list = ids.value.toMutableList()
        val from = list.indexOf(id)
        val to = (from + by).coerceIn(0, list.lastIndex)
        if (from < 0 || from == to) return
        list.add(to, list.removeAt(from))
        save(context, list)
    }

    private fun save(context: Context, list: List<Int>) {
        ids.value = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, list.joinToString(",")) }
    }
}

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

    val ids = mutableStateOf<List<Int>>(emptyList())

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        val manager = AppWidgetManager.getInstance(context)
        // A widget whose app was removed is dropped.
        ids.value = saved.split(',').mapNotNull { it.toIntOrNull() }.filter { manager.getAppWidgetInfo(it) != null }
    }

    fun add(context: Context, id: Int) = save(context, (ids.value - id) + id)

    fun remove(context: Context, host: AppWidgetHost, id: Int) {
        runCatching { host.deleteAppWidgetId(id) }
        save(context, ids.value - id)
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

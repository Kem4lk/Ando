package com.ando.launcher.notifications

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** What was on screen the last time one AI conversation was open. */
data class AiChatSnapshot(
    val title: String,
    /** True when the app showed no title and [title] is the first words of the question. */
    val titleDerived: Boolean,
    val lastPrompt: String,
    val lastAnswer: String,
    val generating: Boolean,
    val runningTasks: Int = 0,
    val draft: String,
    val updatedMillis: Long,
    val hasArtifacts: Boolean = false,
)

/**
 * Conversations seen in Claude / ChatGPT / Gemini, written by [AndoScreenReaderService] while
 * one of those apps is on screen. Those apps expose no chat history to other apps, so reading
 * the screen is the only way to know a conversation's title and what it was about.
 */
object AiChatStore {
    private const val PREFS = "ando_ai_chats"
    private const val MAX_PER_PACKAGE = 30

    private val _byPackage = MutableStateFlow<Map<String, List<AiChatSnapshot>>>(emptyMap())
    val byPackage: StateFlow<Map<String, List<AiChatSnapshot>>> = _byPackage
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        val result = mutableMapOf<String, List<AiChatSnapshot>>()
        for ((pkg, value) in context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all) {
            if (value is String) result[pkg] = decode(value)
        }
        _byPackage.value = result
        loaded = true
    }

    @Synchronized
    fun record(context: Context, packageName: String, seen: AiChatSnapshot) {
        load(context)
        val list = _byPackage.value[packageName].orEmpty()
        val newest = list.firstOrNull()
        // Without a real title the "title" changes as the chat goes on; treat it as the same chat for a while.
        val previous = list.firstOrNull { it.title == seen.title }
            // The same chat seen first without its title (or with it): same last question.
            ?: list.firstOrNull { seen.lastPrompt.length >= 8 && it.lastPrompt == seen.lastPrompt }
            ?: newest?.takeIf { seen.titleDerived && it.titleDerived && seen.updatedMillis - it.updatedMillis < 10 * 60_000 }
        val merged = if (previous == null) {
            seen
        } else {
            seen.copy(
                title = if (seen.titleDerived && previous.titleDerived) previous.title else seen.title,
                lastPrompt = seen.lastPrompt.ifBlank { previous.lastPrompt },
                lastAnswer = seen.lastAnswer.ifBlank { previous.lastAnswer },
                hasArtifacts = seen.hasArtifacts || previous.hasArtifacts,
            )
        }
        if (previous != null && merged.copy(updatedMillis = 0) == previous.copy(updatedMillis = 0) &&
            seen.updatedMillis - previous.updatedMillis < 60_000
        ) {
            return
        }
        // A titled chat absorbs the untitled snapshots taken just before it: those were this
        // conversation while the app had its title hidden.
        val rest = list.filterNot { it === previous }.filterNot { c ->
            !merged.titleDerived && c.titleDerived && merged.updatedMillis - c.updatedMillis in 0 until 30 * 60_000
        }
        val updated = (listOf(merged) + rest).take(MAX_PER_PACKAGE)
        _byPackage.value = _byPackage.value + (packageName to updated)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(packageName, encode(updated)) }
    }

    private fun encode(items: List<AiChatSnapshot>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("t", item.title)
                    put("d", item.titleDerived)
                    put("p", item.lastPrompt)
                    put("a", item.lastAnswer)
                    put("g", item.generating)
                    put("k", item.runningTasks)
                    put("f", item.draft)
                    put("w", item.updatedMillis)
                    put("r", item.hasArtifacts)
                },
            )
        }
        return array.toString()
    }

    private fun decode(json: String): List<AiChatSnapshot> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            AiChatSnapshot(
                title = obj.optString("t"),
                titleDerived = obj.optBoolean("d"),
                lastPrompt = obj.optString("p"),
                lastAnswer = obj.optString("a"),
                generating = obj.optBoolean("g"),
                runningTasks = obj.optInt("k"),
                draft = obj.optString("f"),
                updatedMillis = obj.optLong("w"),
                hasArtifacts = obj.optBoolean("r"),
            )
        }
    }.getOrDefault(emptyList())
}

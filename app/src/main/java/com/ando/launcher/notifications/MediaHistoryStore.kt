package com.ando.launcher.notifications

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

data class PlayedTrack(
    val title: String,
    val artist: String,
    val whenMillis: Long,
    /** Album art / video thumbnail, when the media session exposed it; kept in app storage. */
    val art: ImageBitmap? = null,
)

/**
 * A real "recently played" history, built by watching MediaSession metadata changes for a
 * handful of media apps (see [com.ando.launcher.data.AppCatalog.trackedMediaPackages]) — the
 * closest thing to Spotify's play history a third-party app can legitimately observe, since
 * Spotify exposes no public API for it.
 */
object MediaHistoryStore {
    private const val PREFS = "ando_media_history"
    private const val MAX_PER_PACKAGE = 20

    private val _byPackage = MutableStateFlow<Map<String, List<PlayedTrack>>>(emptyMap())
    val byPackage: StateFlow<Map<String, List<PlayedTrack>>> = _byPackage

    @Volatile private var loaded = false

    /** Once per process: a second load would replace live entries (with their tap targets) by bare copies from disk. */
    @Synchronized
    fun loadFromDisk(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, List<PlayedTrack>>()
        for ((key, value) in prefs.all) {
            if (value !is String) continue
            result[key] = merged(decode(value)).map { it.copy(art = loadArt(context, key, it.title)) }
        }
        _byPackage.value = result + _byPackage.value
    }

    fun record(context: Context, packageName: String, title: String, artist: String, whenMillis: Long, art: ImageBitmap? = null) {
        if (title.isBlank()) return
        val existing = _byPackage.value[packageName].orEmpty()
        val current = existing.firstOrNull()
        // MediaSession fires onMetadataChanged repeatedly for the same track (seek, buffering, art
        // arriving late, ...); only log it once per play, but pick up the art if it shows up later.
        // The channel/artist and the picture often arrive a moment after the title: same title is the same play.
        if (current?.title == title && (current.artist == artist || current.artist.isBlank() || artist.isBlank())) {
            val better = current.copy(artist = current.artist.ifBlank { artist }, art = current.art ?: art)
            if (better != current) {
                if (art != null && current.art == null) saveArt(context, packageName, title, art)
                val list = listOf(better) + existing.drop(1)
                _byPackage.update { it + (packageName to list) }
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(packageName, encode(list)) }
            }
            return
        }
        if (art != null) saveArt(context, packageName, title, art)
        // Played again: it moves to the top instead of showing twice, keeping what was known of it.
        val earlier = existing.firstOrNull { it.title == title }
        val track = PlayedTrack(title, artist.ifBlank { earlier?.artist.orEmpty() }, whenMillis, art ?: earlier?.art)
        val updated = (listOf(track) + existing.filterNot { it.title == title }).take(MAX_PER_PACKAGE)
        _byPackage.update { it + (packageName to updated) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(packageName, encode(updated))
        }
    }

    /** One entry per title (the newest), with the artist from any copy that had it. */
    private fun merged(items: List<PlayedTrack>): List<PlayedTrack> = items.groupBy { it.title }.values.map { copies ->
        copies.first().copy(artist = copies.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty())
    }.sortedByDescending { it.whenMillis }

    private fun artFile(context: Context, packageName: String, title: String): java.io.File {
        val hash = java.security.MessageDigest.getInstance("SHA-1").digest("$packageName|$title".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return java.io.File(java.io.File(context.filesDir, "media_art").apply { mkdirs() }, "$hash.jpg")
    }

    private fun saveArt(context: Context, packageName: String, title: String, art: ImageBitmap) {
        runCatching {
            artFile(context, packageName, title).outputStream().use {
                art.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
            }
        }
    }

    private fun loadArt(context: Context, packageName: String, title: String): ImageBitmap? = runCatching {
        val file = artFile(context, packageName, title)
        if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
    }.getOrNull()

    private fun encode(items: List<PlayedTrack>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("artist", item.artist)
                    put("when", item.whenMillis)
                },
            )
        }
        return array.toString()
    }

    private fun decode(json: String): List<PlayedTrack> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            PlayedTrack(
                title = obj.optString("title"),
                artist = obj.optString("artist"),
                whenMillis = obj.optLong("when"),
            )
        }
    }.getOrDefault(emptyList())
}

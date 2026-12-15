package com.ando.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * What a web page says about itself, fetched from the page: its title (what a desktop browser
 * shows on the tab) and its favicon (one per site). Kept on disk; asking for one not fetched yet
 * fetches it in the background and bumps [version] when it lands, so the feed is rebuilt.
 */
object PageInfoStore {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private val worker = Executors.newSingleThreadExecutor()
    private val icons = ConcurrentHashMap<String, Any>()   // host -> ImageBitmap, or NONE
    private val titles = ConcurrentHashMap<String, String>() // url -> title ("" when none)
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val NONE = Any()
    private const val TITLES = "ando_page_titles"

    fun host(url: String): String =
        url.removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?').substringBefore('#').lowercase()

    /** The site's favicon, or null while it is fetched (or when it has none). */
    fun favicon(context: Context, url: String): ImageBitmap? {
        val host = host(url).ifEmpty { return null }
        icons[host]?.let { return it as? ImageBitmap }
        val file = iconFile(context, host)
        if (file.exists()) {
            val bitmap = if (file.length() > 0) runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() else null
            icons[host] = bitmap ?: NONE
            return bitmap
        }
        fetch(context, url)
        return null
    }

    /** The page's own title, or null while it is fetched (or when it has none). */
    fun title(context: Context, url: String): String? {
        titles[url]?.let { return it.ifEmpty { null } }
        val saved = context.getSharedPreferences(TITLES, Context.MODE_PRIVATE).getString(url, null)
        if (saved != null) {
            titles[url] = saved
            return saved.ifEmpty { null }
        }
        fetch(context, url)
        return null
    }

    private fun iconFile(context: Context, host: String) = File(File(context.cacheDir, "favicons").apply { mkdirs() }, host.replace(Regex("[^a-z0-9.-]"), "_") + ".png")

    private fun fetch(context: Context, url: String) {
        if (!asked.add(url)) return
        val app = context.applicationContext
        worker.execute {
            val host = host(url)
            val page = runCatching { get(url, 256 * 1024) }.getOrNull()
            val html = page?.let { String(it.second, Charsets.UTF_8) }
            val base = page?.first ?: url
            // The title, as on a browser tab.
            val title = html?.let { pageTitle(it) }.orEmpty()
            titles[url] = title
            app.getSharedPreferences(TITLES, Context.MODE_PRIVATE).edit().putString(url, title).apply()
            // The favicon: the page's own icon link (the largest it offers), else /favicon.ico.
            val file = iconFile(app, host)
            if (!file.exists()) {
                val candidates = (html?.let { iconLinks(it, base) }.orEmpty() + "https://$host/favicon.ico").distinct()
                var bitmap: Bitmap? = null
                for (candidate in candidates) {
                    bitmap = runCatching { get(candidate, 512 * 1024) }.getOrNull()?.second
                        ?.let { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() }
                    if (bitmap != null && bitmap.width >= 8) break
                    bitmap = null
                }
                runCatching {
                    if (bitmap != null) {
                        val scaled = if (bitmap.width > 96) Bitmap.createScaledBitmap(bitmap, 96, 96 * bitmap.height / bitmap.width.coerceAtLeast(1), true) else bitmap
                        file.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        icons[host] = scaled.asImageBitmap()
                    } else {
                        // None: remembered, so it is not asked for again.
                        file.writeBytes(ByteArray(0))
                        icons[host] = NONE
                    }
                }
            }
            _version.value = _version.value + 1
        }
    }

    /** The final address (after redirects) and up to [limit] bytes of the body. */
    private fun get(url: String, limit: Int, language: String = "tr-TR,tr;q=0.9,en;q=0.8"): Pair<String, ByteArray> {
        // "Tamamen cihazda" (and the Play version): nothing is looked up; the cards fall back to letters.
        if (!Privacy.networkAllowed()) throw java.io.IOException("on device only")
        var address = url
        repeat(5) {
            val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
                setRequestProperty("Accept-Language", language)
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val next = connection.getHeaderField("Location") ?: error("redirect without location")
                    address = URL(URL(address), next).toString()
                    return@repeat
                }
                if (code !in 200..299) error("HTTP $code")
                val bytes = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (out.size() < limit) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
                return address to bytes
            } finally {
                connection.disconnect()
            }
        }
        error("too many redirects")
    }

    // ---- Instagram profiles (a new follower's card) ----

    /** What an Instagram profile's public page says: the name, follower and post counts, the bio, the picture. */
    data class Profile(val name: String, val followers: String?, val posts: String?, val bio: String, val picture: ImageBitmap?)

    private const val PROFILES = "ando_ig_profiles"
    private val profiles = ConcurrentHashMap<String, Any>() // username -> Profile, or NONE

    /** The profile of [username], or null while it is fetched (or when Instagram would not say). */
    fun instagramProfile(context: Context, username: String): Profile? {
        val user = username.trim().trimStart('@').lowercase().ifEmpty { return null }
        profiles[user]?.let { return it as? Profile }
        val saved = context.getSharedPreferences(PROFILES, Context.MODE_PRIVATE).getString(user, null)
        if (saved != null) {
            val profile = runCatching {
                val o = org.json.JSONObject(saved)
                if (!o.optBoolean("ok")) null else Profile(
                    o.optString("name"), o.optString("followers").ifEmpty { null }, o.optString("posts").ifEmpty { null }, o.optString("bio"),
                    File(File(context.cacheDir, "ig_profiles"), "$user.jpg").takeIf { it.exists() }?.let { f -> runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull() },
                )
            }.getOrNull()
            profiles[user] = profile ?: NONE
            return profile
        }
        val key = "ig:$user"
        if (!asked.add(key)) return null
        val app = context.applicationContext
        worker.execute {
            // In English, whose page description has a known shape:
            // "1,234 Followers, 56 Following, 78 Posts - Name (@user) on Instagram: "bio""
            val html = runCatching { String(get("https://www.instagram.com/$user/", 512 * 1024, "en-US,en;q=0.9").second, Charsets.UTF_8) }.getOrNull()
            val description = html?.let { metaContent(it, "og:description") ?: metaContent(it, "description") }?.let(::unescape)
            val counts = description?.let { Regex("([\\d.,]+[KMB]?) Followers?, ([\\d.,]+[KMB]?) Following, ([\\d.,]+[KMB]?) Posts?", RegexOption.IGNORE_CASE).find(it) }
            val name = description?.let { Regex(" - (.+?) \\(@").find(it)?.groupValues?.get(1)?.trim() }.orEmpty()
            val bio = description?.substringAfter("on Instagram: ", "")?.trim()?.removeSurrounding("\"")?.trim().orEmpty()
            val ok = counts != null || bio.isNotEmpty()
            var picture: Bitmap? = null
            if (ok) {
                val image = html?.let { metaContent(it, "og:image") }?.let(::unescape)
                picture = image?.let { runCatching { get(it, 512 * 1024).second }.getOrNull() }?.let { b -> runCatching { BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
                picture?.let { bmp ->
                    runCatching {
                        val dir = File(app.cacheDir, "ig_profiles").apply { mkdirs() }
                        File(dir, "$user.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    }
                }
            }
            val profile = if (ok) Profile(name, counts?.groupValues?.get(1), counts?.groupValues?.get(3), bio, picture?.asImageBitmap()) else null
            profiles[user] = profile ?: NONE
            // A page that would not answer (Instagram asks for a login now and then) is asked again next time.
            if (html != null) {
                app.getSharedPreferences(PROFILES, Context.MODE_PRIVATE).edit().putString(
                    user,
                    org.json.JSONObject().put("ok", ok).put("name", name).put("followers", profile?.followers.orEmpty())
                        .put("posts", profile?.posts.orEmpty()).put("bio", bio).toString(),
                ).apply()
            }
            _version.value = _version.value + 1
        }
        return null
    }

    private fun unescape(text: String): String =
        android.text.Html.fromHtml(text, android.text.Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

    private fun pageTitle(html: String): String? {
        Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)
            ?.groupValues?.get(1)?.let(::unescape)?.takeIf { it.isNotBlank() }?.let { return it.take(200) }
        return metaContent(html, "og:title")?.let(::unescape)?.takeIf { it.isNotBlank() }?.take(200)
    }

    private fun metaContent(html: String, property: String): String? =
        Regex("<meta[^>]+>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }
            .firstOrNull { Regex("(property|name)\\s*=\\s*[\"']${Regex.escape(property)}[\"']", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            ?.let { attr(it, "content") }

    private fun attr(tag: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)
            ?.groupValues?.let { it[2].ifEmpty { it[3] }.ifEmpty { it[4] } }

    /** The page's icon links, the best first: apple-touch-icon, then the largest declared size. */
    private fun iconLinks(html: String, base: String): List<String> =
        Regex("<link[^>]+>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }
            .mapNotNull { tag ->
                val rel = attr(tag, "rel")?.lowercase() ?: return@mapNotNull null
                if ("icon" !in rel) return@mapNotNull null
                val href = attr(tag, "href")?.let(::unescape)?.takeIf { it.isNotBlank() && !it.startsWith("data:") } ?: return@mapNotNull null
                val size = attr(tag, "sizes")?.substringBefore('x')?.toIntOrNull() ?: if ("apple" in rel) 180 else 32
                val absolute = runCatching { URL(URL(base), href).toString() }.getOrNull() ?: return@mapNotNull null
                // SVG icons cannot be decoded here.
                if (absolute.substringBefore('?').endsWith(".svg", ignoreCase = true)) return@mapNotNull null
                absolute to size
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .toList()
}

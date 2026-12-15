package com.ando.launcher.ui

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds a video's YouTube id from its title (the media session gives the title, never the id):
 * the first result of a YouTube search for it. Network, so off the main thread only.
 */
object VideoIds {
    private val cache = ConcurrentHashMap<String, String>()
    private val VIDEO_ID = Regex("""videoId(?:\\x22|")\s*:\s*(?:\\x22|")([A-Za-z0-9_-]{11})""")

    fun cached(title: String): String? = cache[title]

    fun find(title: String, channel: String): String? {
        cache[title]?.let { return it }
        if (!com.ando.launcher.data.Privacy.networkAllowed()) return null
        return runCatching {
            val query = URLEncoder.encode(listOf(title, channel).filter { it.isNotBlank() }.joinToString(" "), "UTF-8")
            val connection = URL("https://www.youtube.com/results?search_query=$query").openConnection() as HttpURLConnection
            connection.connectTimeout = 6000
            connection.readTimeout = 8000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36")
            connection.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
            // Skips the cookie-consent page some regions get first.
            connection.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
            val html = connection.inputStream.bufferedReader().use { it.readText() }
            // The desktop page writes "videoId":"…"; the mobile one (after a redirect) escapes the quotes as \x22.
            VIDEO_ID.find(html)?.groupValues?.get(1)
        }.getOrNull()?.also { cache[title] = it }
    }
}

/** The YouTube player itself, playing [videoId] right inside the card. It stops when the card goes. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayer(videoId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val webView = remember(videoId) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            setBackgroundColor(android.graphics.Color.BLACK)
            val html = """
                <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:absolute;inset:0;width:100%;height:100%;border:0}</style>
                </head><body>
                <iframe src="https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&rel=0&modestbranding=1"
                  allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen
                  referrerpolicy="strict-origin-when-cross-origin"></iframe>
                </body></html>
            """.trimIndent()
            // A real https origin: YouTube refuses to play in a frame that has none.
            loadDataWithBaseURL("https://ando.app/", html, "text/html", "utf-8", null)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.loadUrl("about:blank")
                webView.destroy()
            }
        }
    }
    AndroidView(factory = { webView }, modifier = modifier)
}

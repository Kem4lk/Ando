package com.ando.launcher.data

import androidx.compose.ui.graphics.Color
import com.ando.launcher.R

/** Static description of one card; real content is resolved at runtime by the repository. */
data class CatalogEntry(
    val id: String,
    val fallbackName: String,
    val fallbackIcon: Int,
    val accent: Color,
    /** Real Android package name(s) to check, in preference order — first installed one wins. */
    val packageCandidates: List<String> = emptyList(),
)

object AppCatalog {

    /** Apps we only ever see through their own notifications — there is no other public API for "recent chats". */
    val notificationApps: List<CatalogEntry> = listOf(
        CatalogEntry("telegram", "Telegram", R.drawable.icon_telegram, Color(0xFF29A9EA), listOf("org.telegram.messenger")),
        CatalogEntry("whatsapp", "WhatsApp", R.drawable.icon_whatsapp, Color(0xFF25D366), listOf("com.whatsapp")),
        CatalogEntry("chrome", "Chrome", R.drawable.icon_chrome, Color(0xFF4285F4), listOf("com.android.chrome")),
        CatalogEntry("spotify", "Spotify", R.drawable.icon_spotify, Color(0xFF1ED760), listOf("com.spotify.music")),
        CatalogEntry("youtube", "YouTube", R.drawable.icon_orange, Color(0xFFE5202A), listOf("com.google.android.youtube")),
        CatalogEntry("mail", "Gmail", R.drawable.icon_mail, Color(0xFF1E88E5), listOf("com.google.android.gm")),
        CatalogEntry("maps", "Maps", R.drawable.icon_maps, Color(0xFF34A853), listOf("com.google.android.apps.maps")),
        CatalogEntry("chatgpt", "ChatGPT", R.drawable.icon_chatgpt, Color(0xFF10A37F), listOf("com.openai.chatgpt")),
        CatalogEntry("claude", "Claude", R.drawable.icon_claude, Color(0xFFDA7756), listOf("com.anthropic.claude")),
        CatalogEntry("gemini", "Gemini", R.drawable.icon_gemini, Color(0xFF1A73E8), listOf("com.google.android.apps.bard")),
        CatalogEntry("reddit", "Reddit", R.drawable.icon_reddit, Color(0xFFFF4500), listOf("com.reddit.frontpage")),
        CatalogEntry("x", "X", R.drawable.icon_x, Color(0xFF0F1419), listOf("com.twitter.android", "com.x.android")),
    )

    /** Every package name above, flattened — what the notification listener should pay attention to. */
    val trackedNotificationPackages: Set<String> =
        notificationApps.flatMap { it.packageCandidates }.toSet()

    /** Packages whose MediaSession playback we track for a real "recently played" history. */
    val trackedMediaPackages: Set<String> = setOf("com.spotify.music", "com.google.android.youtube")

    private val byId = notificationApps.associateBy { it.id }

    val whatsapp: CatalogEntry get() = byId.getValue("whatsapp")

    val photos = CatalogEntry("photos", "Google Photos", R.drawable.icon_photos, Color(0xFF4285F4))
    val camera = CatalogEntry("camera", "Camera", R.drawable.icon_camera, Color(0xFF202124), listOf("com.google.android.GoogleCamera"))
    val calendar = CatalogEntry("calendar", "Calendar", R.drawable.icon_calendar, Color(0xFFEA4335), listOf("com.google.android.calendar"))
    val phone = CatalogEntry("phone", "Phone", R.drawable.icon_phone, Color(0xFF34A853))
    val messages = CatalogEntry("messages", "Mesajlar", R.drawable.icon_messages, Color(0xFF1A73E8), listOf("com.google.android.apps.messaging"))
    val files = CatalogEntry("files", "Dosyalar", R.drawable.icon_orange, Color(0xFFFF7A1A))
}

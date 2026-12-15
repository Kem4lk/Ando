package com.ando.launcher.ui

import com.ando.launcher.notifications.launch
import android.app.Notification
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ando.launcher.notifications.LiveNotification
import com.ando.launcher.notifications.NotificationButton
import com.ando.launcher.notifications.NowPlaying
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoGreen
import com.ando.launcher.ui.theme.AndoRed
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import kotlin.math.abs
import kotlinx.coroutines.delay

/** A live notification plus the identity of the app that owns it. */
data class LiveUi(val item: LiveNotification, val appName: String, val icon: ImageBitmap?, val accent: Color)

data class NowPlayingUi(val playing: NowPlaying, val appName: String, val icon: ImageBitmap?, val accent: Color, val onOpen: () -> Unit)

private val STOP_WORDS = Regex("(?i)kapat|bitir|sonlandır|reddet|durdur|iptal|end|hang|decline|stop|cancel|dismiss")

private fun clock(seconds: Long): String {
    val s = abs(seconds)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private fun shortClock(seconds: Long): String = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun tickingNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
private fun ButtonsRow(buttons: List<NotificationButton>, onDark: Boolean) {
    if (buttons.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
        buttons.forEach { button ->
            val stop = STOP_WORDS.containsMatchIn(button.label)
            Pill(
                label = button.label,
                background = when {
                    stop && onDark -> Color.White
                    stop -> AndoRed
                    onDark -> Color.White.copy(alpha = 0.18f)
                    else -> AndoSoft
                },
                content = when {
                    stop && onDark -> AndoRed.deep(0.1f)
                    stop || onDark -> Color.White
                    else -> AndoTextPrimary
                },
                modifier = Modifier.weight(1f, fill = false),
            ) { button.intent.launch() }
        }
    }
}

/** Pinned at the top of the feed for as long as the system shows the notification. */
@Composable
fun LiveCard(ui: LiveUi) {
    val item = ui.item
    // A trip in any getting-around app (Uber, Martı, BiTaksi...) wears the navigation card too.
    val context = androidx.compose.ui.platform.LocalContext.current
    val navigation = item.category == Notification.CATEGORY_NAVIGATION ||
        com.ando.launcher.data.MobilityApps.isMobility(context, item.packageName)
    val call = item.category == Notification.CATEGORY_CALL
    val open: () -> Unit = { item.contentIntent?.launch() }
    val background: Brush = when {
        navigation -> SolidColor(Color(0xFF15704A))
        call -> SolidColor(AndoGreen.wash(0.08f))
        else -> SolidColor(AndoCard)
    }
    FeedCard(background = background, onClick = open) {
        SourceLine(ui.appName, ui.icon, null, ui.accent, "", live = true, onDark = navigation)
        Spacer(Modifier.height(14.dp))

        val chrono = item.chronometerBase?.let { base ->
            val now = tickingNow()
            clock(if (item.countDown) (base - now) / 1000 else (now - base) / 1000)
        }

        if (navigation) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.largeIcon != null) {
                        Image(bitmap = item.largeIcon, contentDescription = null, modifier = Modifier.size(44.dp))
                    } else {
                        androidx.compose.material3.Icon(Icons.Filled.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    CardText(item.text, maxLines = 3, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 3.dp))
                }
            }
            ButtonsRow(item.buttons, onDark = true)
        } else {
            LiveBody(ui, call, chrono)
        }
    }
}

@Composable
private fun LiveBody(ui: LiveUi, call: Boolean, chrono: String?) {
    val item = ui.item
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                item.largeIcon != null -> Avatar(item.largeIcon, item.title, ui.accent, size = 50.dp)
                call -> IconTile(Icons.Filled.Call, AndoGreen, round = true, size = 50.dp)
                item.progressMax > 0 || item.indeterminate -> IconTile(Icons.Filled.Downloading, ui.accent)
                chrono != null -> IconTile(Icons.Filled.Timer, ui.accent)
                else -> IconTile(Icons.Filled.Notifications, ui.accent)
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                CardTitle(item.title.ifBlank { ui.appName }, maxLines = 2, style = MaterialTheme.typography.titleMedium)
                CardText(item.text, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
            }
            if (chrono != null) {
                Text(
                    chrono,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (chrono.length > 5) 22.sp else 28.sp,
                    color = if (call) AndoGreen else AndoTextPrimary,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }

        if (item.indeterminate) {
            LinearProgressIndicator(
                modifier = Modifier.padding(top = 14.dp).fillMaxWidth().height(8.dp).clip(CircleShape),
                color = ui.accent,
                trackColor = AndoSoft,
            )
        } else if (item.progressMax > 0) {
            val fraction = (item.progress.toFloat() / item.progressMax).coerceIn(0f, 1f)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
                ProgressTrack(fraction, ui.accent, AndoSoft, Modifier.weight(1f).height(8.dp))
                Text(
                    "%${(fraction * 100).toInt()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = AndoTextPrimary,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
        ButtonsRow(item.buttons, onDark = false)
    }
}

@Composable
private fun ProgressTrack(fraction: Float, color: Color, track: Color, modifier: Modifier) {
    Box(modifier.clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

/** What's playing right now, with real transport controls — no need to open the player. */
@Composable
fun NowPlayingCard(ui: NowPlayingUi) {
    val playing = ui.playing
    val controls = playing.controller.transportControls
    FeedCard(
        background = SolidColor(ui.accent.deep(0.72f)),
        onClick = ui.onOpen,
    ) {
        SourceLine(ui.appName, ui.icon, null, ui.accent, "duraklatıldı", live = playing.isPlaying, onDark = true)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(playing.art, ui.accent, 76)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                CardTitle(playing.title, maxLines = 2, color = Color.White, style = MaterialTheme.typography.titleMedium)
                CardText(playing.artist, maxLines = 1, color = Color.White.copy(alpha = 0.72f), modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (playing.durationMs > 0) {
            tickingNow()
            val elapsed = if (playing.isPlaying) SystemClock.elapsedRealtime() - playing.positionAt else 0L
            val position = (playing.positionMs + elapsed).coerceIn(0L, playing.durationMs)
            ProgressTrack(
                position.toFloat() / playing.durationMs,
                Color.White,
                Color.White.copy(alpha = 0.22f),
                Modifier.padding(top = 16.dp).fillMaxWidth().height(4.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
                Text(shortClock(position / 1000), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f), modifier = Modifier.weight(1f))
                Text(shortClock(playing.durationMs / 1000), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            RoundButton(Icons.Filled.SkipPrevious, Color.Transparent, size = 48.dp, description = "Önceki") { runCatching { controls.skipToPrevious() } }
            RoundButton(
                if (playing.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                Color.White,
                tint = Color(0xFF16161B),
                size = 56.dp,
                description = if (playing.isPlaying) "Duraklat" else "Çal",
            ) { runCatching { if (playing.isPlaying) controls.pause() else controls.play() } }
            RoundButton(Icons.Filled.SkipNext, Color.Transparent, size = 48.dp, description = "Sonraki") { runCatching { controls.skipToNext() } }
        }
    }
}

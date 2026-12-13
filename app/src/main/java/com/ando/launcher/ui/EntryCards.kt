package com.ando.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ando.launcher.model.CallKind
import com.ando.launcher.model.EntryContent
import com.ando.launcher.model.FileCategory
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.ui.theme.AndoBlue
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoDivider
import com.ando.launcher.ui.theme.AndoGreen
import com.ando.launcher.ui.theme.AndoRed
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CardShape = RoundedCornerShape(20.dp)
private val SoftGrey = Color(0xFFF0F0F4)

/** One feed item. The outer card is shared; everything inside is drawn per content kind. */
@Composable
fun EntryCard(entry: TimelineEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(AndoCard)
            .border(1.dp, AndoDivider, CardShape)
            .clickable(enabled = entry.onClick != null) { entry.onClick?.invoke() }
            .padding(14.dp),
    ) {
        SourceLine(entry)
        Spacer(Modifier.height(10.dp))
        when (val c = entry.content) {
            is EntryContent.Chat -> ChatBody(c, entry)
            is EntryContent.Sms -> SmsBody(c, entry)
            is EntryContent.AiChat -> AiChatBody(c, entry)
            is EntryContent.AiUsage -> AiUsageBody(c, entry)
            is EntryContent.Email -> EmailBody(c, entry)
            is EntryContent.Photo -> PhotoBody(c)
            is EntryContent.Call -> CallBody(c, entry)
            is EntryContent.FileItem -> FileBody(c)
            is EntryContent.Track -> TrackBody(c, entry)
            is EntryContent.Web -> IconTitleBody(Icons.Filled.Public, entry.accent, c.title, c.text)
            is EntryContent.Place -> IconTitleBody(Icons.Filled.Directions, AndoRed, c.title, c.text)
            is EntryContent.Social -> SocialBody(c, entry)
            is EntryContent.Generic -> GenericBody(c.title, c.text)
        }
    }
}

@Composable
private fun SourceLine(entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppGlyph(entry, 18)
        Text(
            text = entry.appName,
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
        )
        Text(
            text = "  ·  ${entry.meta}",
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextTertiary,
            maxLines = 1,
        )
    }
}

@Composable
fun AppGlyph(entry: TimelineEntry, sizeDp: Int) {
    val modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape((sizeDp / 4).dp))
    when {
        entry.appIconBitmap != null -> Image(bitmap = entry.appIconBitmap, contentDescription = entry.appName, modifier = modifier)
        entry.appIcon != null -> Image(painter = painterResource(id = entry.appIcon), contentDescription = entry.appName, modifier = modifier)
        else -> Box(modifier.background(entry.accent), contentAlignment = Alignment.Center) {
            Text(entry.appName.take(1).uppercase(), color = Color.White, fontSize = (sizeDp / 2).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Avatar(image: ImageBitmap?, name: String, tint: Color, sizeDp: Int = 40) {
    Box(
        modifier = Modifier.size(sizeDp.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(bitmap = image, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(sizeDp.dp).clip(CircleShape))
        } else {
            Text(name.trim().take(1).uppercase(), color = tint, fontWeight = FontWeight.Bold, fontSize = (sizeDp * 0.42f).sp)
        }
    }
}

@Composable
private fun IconTile(icon: ImageVector, tint: Color, sizeDp: Int = 44, background: Color = tint.copy(alpha = 0.12f)) {
    Box(
        modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape((sizeDp * 0.3f).dp)).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((sizeDp * 0.55f).dp))
    }
}

@Composable
private fun Title(text: String, maxLines: Int = 1, color: Color = AndoTextPrimary) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Body(text: String, maxLines: Int = 2, color: Color = AndoTextSecondary, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun Pill(label: String, icon: ImageVector?, tint: Color, onClick: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.12f))
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).padding(end = 2.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

// ---- chats (WhatsApp / Telegram) ----

@Composable
private fun ChatBody(c: EntryContent.Chat, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.Top) {
        Avatar(c.avatar, c.groupName ?: c.sender, entry.accent)
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            if (c.groupName != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Groups, contentDescription = null, tint = entry.accent, modifier = Modifier.size(14.dp))
                    Text(
                        c.groupName,
                        style = MaterialTheme.typography.labelMedium,
                        color = entry.accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            Title(c.sender)
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp))
                    .background(entry.accent.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(c.text, style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---- SMS (incoming / outgoing / one-time code) ----

@Composable
private fun SmsBody(c: EntryContent.Sms, entry: TimelineEntry) {
    if (c.otpCode != null) {
        val clipboard = LocalClipboardManager.current
        Text("Doğrulama kodu · ${c.sender}", style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                c.otpCode,
                fontSize = 30.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 6.sp,
                color = AndoTextPrimary,
                modifier = Modifier.weight(1f),
            )
            Pill("Kopyala", Icons.Filled.ContentCopy, entry.accent) { clipboard.setText(AnnotatedString(c.otpCode)) }
        }
        Body(c.text, maxLines = 2, color = AndoTextTertiary, modifier = Modifier.padding(top = 4.dp))
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (c.outgoing) Alignment.End else Alignment.Start) {
        Text(
            if (c.outgoing) "Sen → ${c.sender}" else c.sender,
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val shape = if (c.outgoing) {
            RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        } else {
            RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        }
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(if (c.outgoing) AndoBlue else SoftGrey)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(c.text, style = MaterialTheme.typography.bodyMedium, color = if (c.outgoing) Color.White else AndoTextPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- AI apps ----

@Composable
private fun AiChatBody(c: EntryContent.AiChat, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = entry.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Title(c.title, maxLines = 2)
    }
    if (c.text.isNotBlank()) {
        Row(Modifier.padding(top = 8.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(entry.accent))
            Body(c.text, maxLines = 4, color = AndoTextPrimary, modifier = Modifier.padding(start = 10.dp))
        }
    }
}

private val clockFormat = SimpleDateFormat("HH:mm", Locale("tr"))

@Composable
private fun AiUsageBody(c: EntryContent.AiUsage, entry: TimelineEntry) {
    val minutes = ((c.endMillis - c.startMillis) / 60_000).coerceAtLeast(1)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(Icons.Filled.Forum, entry.accent)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Title("Sohbet oturumu")
            Body("${clockFormat.format(Date(c.startMillis))} – ${clockFormat.format(Date(c.endMillis))} · $minutes dk", maxLines = 1)
        }
        Pill("Devam et", null, entry.accent, entry.onClick)
    }
}

// ---- e-mail ----

@Composable
private fun EmailBody(c: EntryContent.Email, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.Top) {
        Avatar(null, c.sender, entry.accent)
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Title(c.sender) }
                Icon(Icons.Filled.Mail, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(16.dp))
            }
            Body(c.subject, maxLines = 2, color = AndoTextPrimary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

// ---- photos / screenshots ----

@Composable
private fun PhotoBody(c: EntryContent.Photo) {
    if (c.isScreenshot) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .aspectRatio(9f / 19f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1C1C1E))
                    .padding(3.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(SoftGrey),
            ) {
                if (c.image != null) {
                    Image(bitmap = c.image, contentDescription = c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().fillMaxHeight())
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Title("Ekran görüntüsü")
                Body(c.name, maxLines = 2, color = AndoTextTertiary)
            }
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(14.dp))
            .background(SoftGrey),
        contentAlignment = Alignment.Center,
    ) {
        if (c.image != null) {
            Image(bitmap = c.image, contentDescription = c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().fillMaxHeight())
        } else {
            Icon(Icons.Filled.Image, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(40.dp))
        }
        if (c.album.isNotBlank()) {
            Text(
                c.album,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

// ---- calls ----

private fun formatDuration(seconds: Long): String = when {
    seconds <= 0 -> ""
    seconds < 60 -> "$seconds sn"
    else -> "${seconds / 60} dk ${seconds % 60} sn"
}

@Composable
private fun CallBody(c: EntryContent.Call, entry: TimelineEntry) {
    val (icon, tint, label) = when (c.kind) {
        CallKind.INCOMING -> Triple(Icons.Filled.CallReceived, AndoGreen, "Gelen arama")
        CallKind.OUTGOING -> Triple(Icons.Filled.CallMade, AndoBlue, "Giden arama")
        CallKind.MISSED -> Triple(Icons.Filled.CallMissed, AndoRed, "Cevapsız arama")
        CallKind.REJECTED -> Triple(Icons.Filled.CallMissed, AndoRed, "Reddedildi")
        CallKind.BLOCKED -> Triple(Icons.Filled.Block, AndoTextTertiary, "Engellendi")
        CallKind.OTHER -> Triple(Icons.Filled.Call, AndoTextSecondary, "Arama")
    }
    val duration = formatDuration(c.durationSeconds)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint, background = tint.copy(alpha = 0.12f))
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Title(c.name, color = if (c.kind == CallKind.MISSED) AndoRed else AndoTextPrimary)
            Body(if (duration.isNotEmpty()) "$label · $duration" else label, maxLines = 1)
        }
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(AndoGreen)
                .clickable(enabled = entry.onClick != null) { entry.onClick?.invoke() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Call, contentDescription = "Ara", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

// ---- files ----

@Composable
private fun FileBody(c: EntryContent.FileItem) {
    val (icon, tint) = when (c.category) {
        FileCategory.PDF -> Icons.Filled.PictureAsPdf to Color(0xFFE53935)
        FileCategory.IMAGE -> Icons.Filled.Image to Color(0xFF8E24AA)
        FileCategory.VIDEO -> Icons.Filled.Movie to Color(0xFFD81B60)
        FileCategory.AUDIO -> Icons.Filled.AudioFile to Color(0xFFFB8C00)
        FileCategory.ARCHIVE -> Icons.Filled.FolderZip to Color(0xFF6D4C41)
        FileCategory.DOCUMENT -> Icons.Filled.Description to Color(0xFF1E88E5)
        FileCategory.SPREADSHEET -> Icons.Filled.TableChart to Color(0xFF43A047)
        FileCategory.PRESENTATION -> Icons.Filled.Slideshow to Color(0xFFF4511E)
        FileCategory.APK -> Icons.Filled.Android to Color(0xFF3DDC84)
        FileCategory.OTHER -> Icons.Filled.Attachment to AndoTextSecondary
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.size(width = 48.dp, height = 56.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.12f)),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            if (c.extension.isNotBlank()) {
                Text(c.extension.uppercase().take(4), color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Title(c.name, maxLines = 2)
            Body(c.sizeLabel, maxLines = 1, color = AndoTextTertiary)
        }
    }
}

// ---- music ----

@Composable
private fun TrackBody(c: EntryContent.Track, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(entry.accent, entry.accent.copy(alpha = 0.45f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (c.art != null) {
                Image(bitmap = c.art, contentDescription = c.title, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp))
            } else {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Title(c.title, maxLines = 2)
            Body(c.artist, maxLines = 1)
        }
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(entry.accent)
                .clickable(enabled = entry.onClick != null) { entry.onClick?.invoke() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Çal", tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

// ---- web, places, social, generic ----

@Composable
private fun IconTitleBody(icon: ImageVector, tint: Color, title: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Title(title, maxLines = 2)
            Body(text, maxLines = 2)
        }
    }
}

@Composable
private fun SocialBody(c: EntryContent.Social, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.Top) {
        Avatar(c.avatar, c.author, entry.accent, sizeDp = 36)
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Title(c.author)
            Body(c.text, maxLines = 5, color = AndoTextPrimary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun GenericBody(title: String, text: String) {
    Title(title, maxLines = 2)
    Body(text, maxLines = 3, modifier = Modifier.padding(top = 2.dp))
}

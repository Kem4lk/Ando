package com.ando.launcher.ui

import com.ando.launcher.ui.theme.AndoPalette
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ando.launcher.model.CallKind
import com.ando.launcher.model.EntryAction
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.filled.Check
import com.ando.launcher.model.EntryContent
import com.ando.launcher.model.FileCategory
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.ui.theme.AndoBlue
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoGreen
import com.ando.launcher.ui.theme.AndoRed
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One feed item. Each content kind is its own small object: ground, layout and controls differ. */
@Composable
fun EntryCard(entry: TimelineEntry, onRequestMic: () -> Unit) {
    val content = entry.content
    if (content is EntryContent.Photo && !content.isScreenshot) {
        PhotoCard(content, entry)
        return
    }
    if (content is EntryContent.Gallery) {
        GalleryCard(content, entry)
        return
    }
    val dark = content is EntryContent.Track
    val background: Brush = when {
        content is EntryContent.Track -> SolidColor(entry.accent.deep(0.72f))
        content is EntryContent.AiChat || content is EntryContent.AiUsage || content is EntryContent.AiConversation ->
            SolidColor(AndoCard)
        content is EntryContent.Call && content.kind == CallKind.MISSED ->
            SolidColor(AndoCard)
        else -> SolidColor(AndoCard)
    }
    FeedCard(
        background = background,
        onClick = entry.onClick,
    ) {
        // An AI conversation shows its status (Çalışıyor, Hazır, ...) where the time would be.
        val aiStatus = content as? EntryContent.AiConversation
        // An app visit names the page that was open (Notion), at the far right before the time.
        val page = (content as? EntryContent.AppOpened)?.page
        // Whatever button is used, the card has done its job and goes away by itself.
        val poof = com.ando.launcher.ui.LocalPoof.current
        // The icon buttons (archive, delete...) sit at the top right, after the time, then the
        // "rahatsız etme" button with this app's notification choices (and a mail's unsubscribe).
        val icons = entry.actions.filter { it.icon != null && !it.inMenu }.take(4)
        val menuActions = entry.actions.filter { it.inMenu }
        SourceLine(
            entry.appName, entry.appIconBitmap, entry.appIcon, entry.accent, entry.meta, onDark = dark,
            metaContent = aiStatus?.let { c -> @Composable { AiStatus(c) } } ?: page?.let { p ->
                @Composable {
                    Text(
                        "$p · ${entry.meta}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AndoTextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 220.dp),
                    )
                }
            },
            trailing = if (icons.isEmpty() && entry.source == null) null else {
                @Composable {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        icons.forEach { action -> IconActionButton(action, onSettled = poof) }
                        NotificationMenuButton(entry, menuActions, onSettled = poof)
                    }
                }
            },
        )
        // A card that is only its source line keeps the same space below it as above.
        val bodyless = content is EntryContent.AppOpened && entry.reply == null && entry.ownReplies.isEmpty() && pillsOf(entry).isEmpty()
        if (!bodyless) Spacer(Modifier.height(14.dp))
        when (content) {
            is EntryContent.Chat -> ChatBody(content, entry)
            is EntryContent.Sms -> SmsBody(content)
            is EntryContent.AiChat -> AiChatBody(content, entry)
            is EntryContent.AiUsage -> AiUsageBody(content, entry)
            is EntryContent.AiConversation -> AiConversationBody(content, entry)
            is EntryContent.Email -> EmailBody(content, entry)
            is EntryContent.Photo -> ScreenshotBody(content, entry)
            is EntryContent.Gallery -> Unit
            is EntryContent.Call -> CallBody(content, entry)
            is EntryContent.FileItem -> FileBody(content, entry)
            is EntryContent.Track -> TrackBody(content, entry)
            is EntryContent.Web -> WebBody(content, entry)
            is EntryContent.Place -> PlaceBody(content, entry)
            is EntryContent.Social -> SocialBody(content, entry)
            is EntryContent.Generic -> if (content.weather) WeatherBody(content) else GenericBody(content.title, content.text)
            // An opened app needs no words: its name and icon are the card.
            is EntryContent.AppOpened -> Unit
        }
        val reply = entry.reply
        if (reply != null) {
            SentBubbles(entry.key, entry.accent, reply.sentLabel, entry.ownReplies)
            ReplyBar(entry.key, reply, entry.accent, onRequestMic)
        } else {
            // A reply sent a moment ago stays visible even after its notification is gone.
            SentBubbles(entry.key, entry.accent, "Gönderildi", entry.ownReplies)
        }
        val pills = entry.actions.filter { it.icon == null && !it.inMenu }.take(3)
        if (pills.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                pills.forEach { action ->
                    if (action.dismiss) {
                        Pill(action.label, modifier = Modifier.weight(1f, fill = false), onClick = {
                            action.onClick()
                            poof()
                        })
                    } else if (action.done != null) {
                        DoneActionPill(action, Modifier.weight(1f, fill = false), onSettled = poof)
                    } else {
                        Pill(action.label, modifier = Modifier.weight(1f, fill = false), onClick = {
                            action.onClick()
                            poof()
                        })
                    }
                }
            }
        }
    }
}

/**
 * A round icon button on a card (archive, delete, unsubscribe): a tap does it, a green tick pops
 * in where the icon was, then the card puffs away.
 */
private fun pillsOf(entry: TimelineEntry) = entry.actions.filter { it.icon == null && !it.inMenu }

@Composable
private fun IconActionButton(action: EntryAction, onSettled: () -> Unit) {
    var done by remember(action.label) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(done) {
        if (done) {
            kotlinx.coroutines.delay(650)
            onSettled()
        }
    }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val background by androidx.compose.animation.animateColorAsState(
        if (done) AndoGreen.copy(alpha = 0.16f) else com.ando.launcher.ui.theme.AndoSoft,
        androidx.compose.animation.core.tween(260), label = "iconActionBg",
    )
    val tint by androidx.compose.animation.animateColorAsState(
        if (done) AndoGreen else AndoTextPrimary, androidx.compose.animation.core.tween(260), label = "iconActionTint",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = !done, onClickLabel = action.label) {
                done = true
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                action.onClick()
            },
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = done,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f), initialScale = 0.4f) +
                    androidx.compose.animation.fadeIn()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
            },
            label = "iconActionDone",
        ) { isDone ->
            Icon(
                if (isDone) Icons.Filled.Check else action.icon ?: Icons.Filled.Check,
                contentDescription = action.label,
                tint = tint,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * A button that works in the background ("Okundu olarak işaretle"): the app stays shut; the pill
 * turns green, a tick pops in and the label says what was done ("Okundu").
 */
@Composable
private fun DoneActionPill(action: EntryAction, modifier: Modifier = Modifier, onSettled: () -> Unit = {}) {
    var done by remember(action.label) { mutableStateOf(false) }
    // The green tick shows for a moment, then the card puffs away.
    androidx.compose.runtime.LaunchedEffect(done) {
        if (done) {
            kotlinx.coroutines.delay(750)
            onSettled()
        }
    }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val background by androidx.compose.animation.animateColorAsState(
        if (done) AndoGreen.copy(alpha = 0.16f) else com.ando.launcher.ui.theme.AndoSoft,
        androidx.compose.animation.core.tween(260), label = "doneBg",
    )
    val tint by androidx.compose.animation.animateColorAsState(
        if (done) AndoGreen else AndoTextPrimary, androidx.compose.animation.core.tween(260), label = "doneTint",
    )
    val tick by androidx.compose.animation.core.animateFloatAsState(
        if (done) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f), label = "tick",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = !done) {
                done = true
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                action.onClick()
            }
            .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f))
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        if (tick > 0.01f) {
            Icon(
                Icons.Filled.Check, contentDescription = null, tint = tint,
                modifier = Modifier.size(17.dp).graphicsLayer { scaleX = tick; scaleY = tick; alpha = tick.coerceIn(0f, 1f) },
            )
            Spacer(Modifier.width(5.dp))
        }
        androidx.compose.animation.AnimatedContent(
            targetState = if (done) action.done.orEmpty() else action.label,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
                    androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { it / 2 }) togetherWith
                    (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) +
                        androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(180)) { -it / 2 })
            },
            label = "doneLabel",
        ) { text ->
            Text(text, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- chats (WhatsApp / Telegram) ----

/**
 * A conversation waiting for you. On top: the chat's picture and name (the person, or the group)
 * with how many messages are unread. Below: those messages in order, oldest first, as bubbles; in
 * a group each run of messages starts with who wrote it, in that person's own colour; what you
 * wrote sits on the right. Only the last few show, with how many came before.
 */
@Composable
private fun ChatBody(c: EntryContent.Chat, entry: TimelineEntry) {
    val lines = c.messages.ifEmpty { listOf(com.ando.launcher.model.ChatLine(null, c.text, entry.timestampMillis)) }
    val shown = lines.takeLast(4)
    val earlier = lines.size - shown.size
    val group = c.groupName != null
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (c.avatar == null && group) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(entry.accent.wash(0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Groups, contentDescription = null, tint = entry.accent.deep(0.2f), modifier = Modifier.size(22.dp))
            }
        } else {
            Avatar(c.avatar, c.sender, entry.accent, size = 40.dp)
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                c.sender,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AndoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val about = listOfNotNull(
                if (group) "Grup" else null,
                when {
                    c.unread > 1 -> "${c.unread} okunmamış mesaj"
                    c.unread == 1 -> "1 okunmamış mesaj"
                    else -> null
                },
            ).joinToString(" · ")
            if (about.isNotEmpty()) {
                Text(about, style = MaterialTheme.typography.labelMedium, color = AndoTextTertiary, maxLines = 1)
            }
        }
        if (c.unread > 0) {
            Box(
                Modifier.padding(start = 8.dp).height(22.dp).widthIn(min = 22.dp).clip(CircleShape).background(entry.accent).padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (c.unread > 99) "99+" else c.unread.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (earlier > 0) {
            Text(
                "$earlier önceki mesaj daha",
                style = MaterialTheme.typography.labelSmall,
                color = AndoTextTertiary,
                modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
            )
        }
        shown.forEachIndexed { i, m ->
            val previous = shown.getOrNull(i - 1)
            // A new run: a different person (or you) than the message before.
            val runStart = previous == null || previous.fromMe != m.fromMe || previous.sender != m.sender
            val named = group && !m.fromMe && m.sender != null && runStart
            Column(
                Modifier.fillMaxWidth().padding(top = if (runStart && i > 0) 5.dp else 0.dp),
                horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start,
            ) {
                val corner = 18.dp
                val tail = if (runStart) 5.dp else corner
                Column(
                    Modifier
                        .widthIn(max = 290.dp)
                        .clip(
                            if (m.fromMe) RoundedCornerShape(topStart = corner, topEnd = tail, bottomEnd = corner, bottomStart = corner)
                            else RoundedCornerShape(topStart = tail, topEnd = corner, bottomEnd = corner, bottomStart = corner),
                        )
                        .background(if (m.fromMe) entry.accent.wash(0.28f) else entry.accent.wash(0.11f))
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                ) {
                    if (named) {
                        Text(
                            m.sender.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = senderColor(m.sender.orEmpty()),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    Text(m.text, style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Each person in a group keeps one colour, readable on both themes. */
private fun senderColor(name: String): Color {
    val palette = listOf(
        Color(0xFF1F8A70), Color(0xFFC2410C), Color(0xFF6D28D9), Color(0xFF0369A1),
        Color(0xFFB91C1C), Color(0xFFA16207), Color(0xFFBE185D), Color(0xFF4D7C0F),
    )
    return palette[Math.floorMod(name.trim().lowercase().hashCode(), palette.size)]
}

// ---- SMS (incoming / outgoing / one-time code) ----

@Composable
private fun SmsBody(c: EntryContent.Sms) {
    if (c.otpCode != null) {
        val clipboard = LocalClipboardManager.current
        var copied by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Shield, contentDescription = null, tint = AndoBlue, modifier = Modifier.size(20.dp))
            CardTitle("${c.sender} doğrulama kodu", modifier = Modifier.padding(start = 8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)) {
            c.otpCode.forEach { digit ->
                Box(
                    modifier = Modifier.weight(1f).widthIn(max = 46.dp).height(54.dp).clip(RoundedCornerShape(14.dp)).background(AndoSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(digit.toString(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 25.sp, color = AndoTextPrimary)
                }
            }
        }
        Pill(
            label = if (copied) "Kopyalandı ✓" else "Kodu kopyala",
            icon = Icons.Filled.ContentCopy,
            background = AndoBlue,
            content = Color.White,
            modifier = Modifier.fillMaxWidth(),
        ) {
            clipboard.setText(AnnotatedString(c.otpCode))
            copied = true
        }
        CardText(c.text, maxLines = 2, color = AndoTextTertiary, modifier = Modifier.padding(top = 10.dp))
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (c.outgoing) Alignment.End else Alignment.Start) {
        Text(
            if (c.outgoing) "Sen → ${c.sender}" else c.sender,
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val shape = if (c.outgoing) {
            RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
        } else {
            RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
        }
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(if (c.outgoing) AndoBlue else AndoSoft)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(c.text, style = MaterialTheme.typography.bodyMedium, color = if (c.outgoing) Color.White else AndoTextPrimary, maxLines = 9, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- AI apps ----

@Composable
private fun AiChatBody(c: EntryContent.AiChat, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CardTitle(c.title, maxLines = 2)
    }
    CardText(c.text, maxLines = 5, color = AndoTextPrimary, modifier = Modifier.padding(top = 10.dp))
}

/** "● Çalışıyor" in the card's top right corner. */
@Composable
private fun AiStatus(c: EntryContent.AiConversation) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
        // Working: dark yellow (darker on the light theme so it stays readable).
        val tint = if (c.live) (if (AndoPalette.dark) Color(0xFFE0B020) else Color(0xFFB8860B)) else AndoGreen
        // A task running: a spinning ring; done: a still dot.
        if (c.live) {
            androidx.compose.material3.CircularProgressIndicator(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(11.dp))
        } else {
            Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
        }
        Text(c.status, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = tint, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun AiConversationBody(c: EntryContent.AiConversation, entry: TimelineEntry) {
    CardTitle(c.title, maxLines = 2)
    // The summary is the last message of the chat; when that is what you just sent from this
    // card it already shows as your bubble below, so it is not written twice.
    val sent = entry.ownReplies + SentLog.byEntry[entry.key].orEmpty()
    val summaryCore = c.summary.trimEnd('…').trim()
    val repeatsSent = summaryCore.isNotEmpty() && sent.any { it.trim().startsWith(summaryCore) }
    if (!repeatsSent && c.summary.isNotBlank()) CardText(c.summary, maxLines = 2, color = AndoTextPrimary, modifier = Modifier.padding(top = 8.dp))
    if (c.draft.isNotBlank()) CardText("Taslak: ${c.draft}", maxLines = 1, modifier = Modifier.padding(top = 4.dp))
}

private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

@Composable
private fun AiUsageBody(c: EntryContent.AiUsage, entry: TimelineEntry) {
    val minutes = ((c.endMillis - c.startMillis) / 60_000).coerceAtLeast(1)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            CardTitle("Sohbet oturumu")
            CardText("${clockFormat.format(Date(c.startMillis))} – ${clockFormat.format(Date(c.endMillis))} · $minutes dk", maxLines = 1)
        }
    }
}

// ---- e-mail ----

@Composable
private fun EmailBody(c: EntryContent.Email, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.sender, style = MaterialTheme.typography.labelLarge, color = AndoTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(Modifier.size(9.dp).clip(CircleShape).background(AndoBlue))
            }
            CardTitle(c.subject, maxLines = 3, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

// ---- photos / screenshots ----

@Composable
private fun PhotoCard(c: EntryContent.Photo, entry: TimelineEntry) {
    FeedCard(padding = 0.dp, onClick = entry.onClick) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3.3f).background(AndoSoft)) {
            if (c.image != null) {
                Image(bitmap = c.image, contentDescription = c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Filled.Image, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(44.dp).align(Alignment.Center))
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .background(Color.Black.copy(alpha = 0.28f)),
            )
            if (c.isVideo) VideoMarks(c, big = true)
            SourceLine(
                entry.appName, entry.appIconBitmap, entry.appIcon, entry.accent, entry.meta,
                onDark = true, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
            if (c.album.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(c.album, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 5.dp))
                }
            }
            if (entry.onShare != null) {
                Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                    RoundButton(Icons.Filled.Share, Color.Black.copy(alpha = 0.5f), size = 40.dp, description = "Paylaş", onClick = entry.onShare)
                }
            }
        }
    }
}

/** A play mark in the middle and the length at the bottom right, over a video's picture. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.VideoMarks(c: EntryContent.Photo, big: Boolean) {
    Box(
        Modifier
            .align(Alignment.Center)
            .size(if (big) 56.dp else 34.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(if (big) 32.dp else 22.dp))
    }
    if (c.durationMillis > 0) {
        val total = c.durationMillis / 1000
        Text(
            "%d:%02d".format(total / 60, total % 60),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(if (big) Alignment.TopEnd else Alignment.BottomEnd)
                .padding(if (big) 16.dp else 6.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.5f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

/**
 * Several photos, screenshots or videos in a row: one card with a small mosaic (two side by side,
 * three as one large and two small, four or more as a 2×2 grid with "+N" on the last). Each opens on its own.
 */
@Composable
private fun GalleryCard(c: EntryContent.Gallery, entry: TimelineEntry) {
    FeedCard {
        SourceLine(entry.appName, entry.appIconBitmap, entry.appIcon, entry.accent, "${c.members.size} öğe · ${entry.meta}")
        Spacer(Modifier.height(12.dp))
        val shown = c.members.take(4)
        val extra = c.members.size - shown.size
        val gap = 4.dp
        val spaced = Arrangement.spacedBy(gap)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
            when (shown.size) {
                2 -> Row(Modifier.fillMaxWidth().aspectRatio(2f / 1.3f), horizontalArrangement = spaced) {
                    shown.forEach { GalleryTile(it, Modifier.weight(1f).fillMaxSize()) }
                }
                3 -> Row(Modifier.fillMaxWidth().aspectRatio(4f / 3f), horizontalArrangement = spaced) {
                    GalleryTile(shown[0], Modifier.weight(1f).fillMaxSize())
                    Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = spaced) {
                        GalleryTile(shown[1], Modifier.weight(1f).fillMaxSize())
                        GalleryTile(shown[2], Modifier.weight(1f).fillMaxSize())
                    }
                }
                else -> Column(Modifier.fillMaxWidth().aspectRatio(1f), verticalArrangement = spaced) {
                    shown.chunked(2).forEachIndexed { r, pair ->
                        Row(Modifier.weight(1f).fillMaxSize(), horizontalArrangement = spaced) {
                            pair.forEachIndexed { k, member ->
                                val last = r * 2 + k == shown.size - 1
                                GalleryTile(member, Modifier.weight(1f).fillMaxSize(), more = if (last) extra else 0)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryTile(member: TimelineEntry, modifier: Modifier, more: Int = 0) {
    val photo = member.content as? EntryContent.Photo ?: return
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(AndoSoft)
            .clickable { member.onClick?.invoke() },
    ) {
        if (photo.image != null) {
            Image(bitmap = photo.image, contentDescription = photo.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.Image, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(32.dp).align(Alignment.Center))
        }
        if (photo.isVideo && more == 0) VideoMarks(photo, big = false)
        if (more > 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Text("+$more", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ScreenshotBody(c: EntryContent.Photo, entry: TimelineEntry) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .padding(16.dp),
    ) {
        Box(
            modifier = Modifier
                .width(78.dp)
                .aspectRatio(9f / 19f)
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFF16161B))
                .padding(3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AndoCard),
        ) {
            if (c.image != null) {
                Image(bitmap = c.image, contentDescription = c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            CardTitle("Ekran görüntüsü")
            if (entry.onShare != null) {
                Pill("Paylaş", Icons.Filled.Share, background = AndoCard, modifier = Modifier.padding(top = 10.dp), onClick = entry.onShare)
            }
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
    val missed = c.kind == CallKind.MISSED
    val duration = formatDuration(c.durationSeconds)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            CardTitle(c.name)
            Text(
                if (duration.isNotEmpty()) "$label · $duration" else label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (missed) FontWeight.Bold else FontWeight.Medium,
                color = if (missed) AndoRed else AndoTextSecondary,
                maxLines = 1,
            )
        }
        if (c.kind != CallKind.BLOCKED) {
            RoundButton(Icons.Filled.Call, AndoGreen, description = "Ara", onClick = entry.onClick)
        }
    }
}

// ---- files ----

@Composable
private fun FileBody(c: EntryContent.FileItem, entry: TimelineEntry) {
    val (icon, tint, kind) = when (c.category) {
        FileCategory.PDF -> Triple(Icons.Filled.PictureAsPdf, Color(0xFFE53935), "PDF belgesi")
        FileCategory.IMAGE -> Triple(Icons.Filled.Image, Color(0xFF8E24AA), "Görsel")
        FileCategory.VIDEO -> Triple(Icons.Filled.Movie, Color(0xFFD81B60), "Video")
        FileCategory.AUDIO -> Triple(Icons.Filled.AudioFile, Color(0xFFFB8C00), "Ses")
        FileCategory.ARCHIVE -> Triple(Icons.Filled.FolderZip, Color(0xFF8A6A4F), "Arşiv")
        FileCategory.DOCUMENT -> Triple(Icons.Filled.Description, Color(0xFF1E88E5), "Belge")
        FileCategory.SPREADSHEET -> Triple(Icons.Filled.TableChart, Color(0xFF21A366), "Tablo")
        FileCategory.PRESENTATION -> Triple(Icons.Filled.Slideshow, Color(0xFFF4511E), "Sunum")
        FileCategory.APK -> Triple(Icons.Filled.Android, Color(0xFF2B9C5F), "Uygulama")
        FileCategory.OTHER -> Triple(Icons.Filled.Attachment, Color(0xFF7A7A88), "Dosya")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            CardTitle(c.name, maxLines = 2)
            CardText("$kind · ${c.sizeLabel}", maxLines = 1, color = AndoTextTertiary, modifier = Modifier.padding(top = 2.dp))
        }
        if (entry.onShare != null) {
            RoundButton(Icons.Filled.Share, AndoSoft, tint = AndoTextPrimary, size = 42.dp, description = "Paylaş", onClick = entry.onShare)
        }
    }
}

// ---- music (history) ----

@Composable
private fun TrackBody(c: EntryContent.Track, entry: TimelineEntry) {
    if (c.video) {
        VideoBody(c, entry)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AlbumArt(c.art, entry.accent, 72)
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            CardTitle(c.title, maxLines = 2, color = Color.White, style = MaterialTheme.typography.titleMedium)
            CardText(c.artist, maxLines = 1, color = Color.White.copy(alpha = 0.72f), modifier = Modifier.padding(top = 2.dp))
        }
        RoundButton(Icons.Filled.PlayArrow, Color.White, tint = Color(0xFF16161B), size = 50.dp, description = "Çal", onClick = entry.onClick)
    }
}

/** A video: its thumbnail across the card with a play button on it, then its name and channel. */
@Composable
private fun VideoBody(c: EntryContent.Track, entry: TimelineEntry) {
    // The play button plays the video right here, in the card; "YouTube'da aç" goes to the app.
    var playing by remember(c.title) { mutableStateOf(false) }
    var videoId by remember(c.title) { mutableStateOf(com.ando.launcher.ui.VideoIds.cached(c.title)) }
    androidx.compose.runtime.LaunchedEffect(playing) {
        if (playing && videoId == null) {
            videoId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.ando.launcher.ui.VideoIds.find(c.title, c.artist) }
            // Not found (no network, or nothing matched): the app takes over.
            if (videoId == null) {
                playing = false
                entry.onClick?.invoke()
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
            .then(if (playing) Modifier else Modifier.clickable { playing = true }),
        contentAlignment = Alignment.Center,
    ) {
        val id = videoId
        if (playing && id != null) {
            com.ando.launcher.ui.YouTubePlayer(id, Modifier.fillMaxSize())
        } else {
            c.art?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Box(
                modifier = Modifier.size(54.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                if (playing) {
                    androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Burada oynat", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
        Column(Modifier.weight(1f)) {
            CardTitle(c.title, maxLines = 2, color = Color.White, style = MaterialTheme.typography.titleMedium)
            if (c.artist.isNotBlank()) {
                CardText(c.artist, maxLines = 1, color = Color.White.copy(alpha = 0.72f), modifier = Modifier.padding(top = 2.dp))
            }
        }
        Text(
            "YouTube'da aç",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier
                .padding(start = 10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.14f))
                .clickable {
                    playing = false
                    entry.onClick?.invoke()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun AlbumArt(art: androidx.compose.ui.graphics.ImageBitmap?, accent: Color, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(accent),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(bitmap = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.45f).dp))
        }
    }
}

// ---- web, places, social, generic ----

@Composable
private fun WebBody(c: EntryContent.Web, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // The site's favicon beside the page's title, as on a browser tab.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.icon != null) {
                    androidx.compose.foundation.Image(
                        c.icon, contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp).size(18.dp).clip(RoundedCornerShape(4.dp)),
                    )
                }
                CardTitle(c.title, maxLines = 2)
            }
            if (c.text.isNotBlank()) CardText(c.text, maxLines = 1, color = AndoTextTertiary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** A scrap of map: not the real place (notifications carry no coordinates), just the cue. */
@Composable
private fun MapStrip() {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (AndoPalette.dark) Color(0xFF1E2A22) else Color(0xFFE6EFE2)),
    ) {
        val w = size.width
        val h = size.height
        drawRect(if (AndoPalette.dark) Color(0xFF1D3346) else Color(0xFFBFDCF2), topLeft = Offset(w * 0.78f, 0f), size = Size(w * 0.22f, h))
        val road = if (AndoPalette.dark) Color(0xFF3A3A42) else Color.White
        val roadWidth = 9.dp.toPx()
        drawLine(road, Offset(-10f, h * 0.3f), Offset(w * 0.8f, h * 0.56f), roadWidth, StrokeCap.Round)
        drawLine(road, Offset(w * 0.17f, -10f), Offset(w * 0.3f, h + 10f), roadWidth, StrokeCap.Round)
        drawLine(road, Offset(-10f, h * 0.85f), Offset(w * 0.66f, h * 0.67f), roadWidth, StrokeCap.Round)
        drawLine(road, Offset(w * 0.53f, -10f), Offset(w * 0.47f, h + 10f), roadWidth, StrokeCap.Round)
        val pin = Offset(w * 0.72f, h * 0.5f)
        drawLine(
            AndoBlue, Offset(w * 0.08f, h), Offset(w * 0.42f, h * 0.45f), 4.dp.toPx(), StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 9.dp.toPx())),
        )
        drawLine(
            AndoBlue, Offset(w * 0.42f, h * 0.45f), pin, 4.dp.toPx(), StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 9.dp.toPx())),
        )
        drawCircle(AndoRed, 15.dp.toPx(), pin)
        drawCircle(Color.White, 5.5.dp.toPx(), pin)
    }
}

@Composable
private fun PlaceBody(c: EntryContent.Place, entry: TimelineEntry) {
    MapStrip()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
        Column(Modifier.weight(1f)) {
            CardTitle(c.title, maxLines = 2)
            CardText(c.text, maxLines = 2)
        }
        Spacer(Modifier.width(10.dp))
        Pill("Aç", Icons.Filled.Directions, background = AndoBlue, content = Color.White, onClick = entry.onClick)
    }
}

@Composable
private fun SocialBody(c: EntryContent.Social, entry: TimelineEntry) {
    Row(verticalAlignment = Alignment.Top) {
        if (c.avatar != null) Avatar(c.avatar, c.author.trimStart('@'), entry.accent, size = 40.dp)
        Column(Modifier.padding(start = if (c.avatar != null) 12.dp else 0.dp).weight(1f)) {
            CardTitle(c.author)
            CardText(c.text, maxLines = 6, color = AndoTextPrimary, modifier = Modifier.padding(top = 3.dp))
            // A new follower: who they are (name, counts) and their bio.
            c.details?.let { CardText(it, maxLines = 1, color = AndoTextTertiary, modifier = Modifier.padding(top = 4.dp)) }
            c.bio?.let { bio ->
                Text(
                    bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = AndoTextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(com.ando.launcher.ui.theme.AndoSoft)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    // The post itself (the liked photo), as big as the card allows, never taller than wide.
    c.picture?.let { pic ->
        val ratio = (pic.width.toFloat() / pic.height.coerceAtLeast(1)).coerceIn(0.8f, 1.91f)
        androidx.compose.foundation.Image(
            bitmap = pic,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(16.dp)),
        )
    }
}

private val TEMPERATURE = Regex("""(-?\d{1,2})\s?°""")

/** The weather, simply: what it says on the left; the sky and the temperature on the right. */
@Composable
private fun WeatherBody(c: EntryContent.Generic) {
    val all = c.title + " " + c.text
    val temp = c.temperature?.toString() ?: TEMPERATURE.find(all)?.groupValues?.get(1)
    val l = all.lowercase(java.util.Locale("tr"))
    val sky = when {
        Regex("fırtına|gök gürült|thunder|storm").containsMatchIn(l) -> "⛈️"
        Regex("kar|snow|sulu kar").containsMatchIn(l) -> "❄️"
        Regex("yağmur|sağanak|rain|shower|drizzle|çisenti").containsMatchIn(l) -> "🌧️"
        Regex("sis|pus|fog|mist|haze").containsMatchIn(l) -> "🌫️"
        Regex("parçalı|az bulut|partly|few clouds").containsMatchIn(l) -> "⛅"
        Regex("bulut|kapalı|cloud|overcast").containsMatchIn(l) -> "☁️"
        Regex("güneş|açık|sunny|clear").containsMatchIn(l) -> "☀️"
        else -> "🌡️"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            CardTitle(c.title, maxLines = 2)
            if (c.text.isNotBlank()) CardText(c.text, maxLines = 2, modifier = Modifier.padding(top = 3.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            // The temperature, then the sky beside it.
            if (temp != null) {
                Text(
                    "$temp°",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = AndoTextPrimary,
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
            Text(sky, fontSize = 30.sp)
        }
    }
}

@Composable
private fun GenericBody(title: String, text: String) {
    CardTitle(title, maxLines = 2)
    CardText(text, maxLines = 3, modifier = Modifier.padding(top = 3.dp))
}


/** A card that is only an app's name and time (an app was opened): it can share a row with others. */
fun isCompactEntry(entry: TimelineEntry): Boolean =
    entry.content is EntryContent.AppOpened && (entry.content as EntryContent.AppOpened).page == null &&
        entry.reply == null && entry.ownReplies.isEmpty() && entry.actions.isEmpty()

/** A web page with nothing to answer or press: two of them can share a row. */
fun isWebEntry(entry: TimelineEntry): Boolean =
    entry.content is EntryContent.Web && entry.reply == null && entry.ownReplies.isEmpty() && entry.actions.isEmpty()

/**
 * Two web pages side by side: the site's favicon and the time, then the page's title (always two
 * lines' room, so both cards are the same height) and the site.
 */
@Composable
fun WebEntryRow(
    entries: List<TimelineEntry>,
    tile: @Composable (TimelineEntry, @Composable () -> Unit) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        entries.forEach { entry ->
            val c = entry.content as EntryContent.Web
            Box(Modifier.weight(1f)) {
                tile(entry) {
                    FeedCard(onClick = entry.onClick) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            if (c.icon != null) {
                                Image(bitmap = c.icon, contentDescription = null, modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
                            } else {
                                AppGlyph(entry.appName, entry.appIconBitmap, entry.appIcon, entry.accent)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(entry.meta, style = MaterialTheme.typography.labelMedium, color = AndoTextTertiary, maxLines = 1)
                        }
                        Text(
                            c.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = AndoTextPrimary,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Text(
                            c.text.ifBlank { " " },
                            style = MaterialTheme.typography.bodyMedium,
                            color = AndoTextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Up to three app cards side by side. Two keep the usual line (icon, name, time); three stack the
 * icon and time above the name so the name still fits.
 */
@Composable
fun CompactEntryRow(
    entries: List<TimelineEntry>,
    tile: @Composable (TimelineEntry, @Composable () -> Unit) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        entries.forEach { entry ->
            Box(Modifier.weight(1f)) {
                tile(entry) {
                    FeedCard(onClick = entry.onClick) {
                        if (entries.size < 3) {
                            SourceLine(entry.appName, entry.appIconBitmap, entry.appIcon, entry.accent, entry.meta)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                AppGlyph(entry.appName, entry.appIconBitmap, entry.appIcon, entry.accent)
                                Spacer(Modifier.weight(1f))
                                Text(entry.meta, style = MaterialTheme.typography.labelMedium, color = AndoTextTertiary, maxLines = 1)
                            }
                            Text(
                                entry.appName,
                                style = MaterialTheme.typography.labelLarge,
                                color = AndoTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

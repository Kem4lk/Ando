package com.ando.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ando.launcher.model.EntryAction
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary

/** What a pop view shows: a mail (subject and text), a chat (bubbles) or any other notice. */
enum class PopKind { MAIL, CHAT, NOTICE }

/**
 * A card opened as a "pop view": over home, read from its notification, without opening the app.
 * The same window for a mail, a chat and any other notice; only the middle part differs.
 */
data class PopView(
    val kind: PopKind,
    val appName: String,
    val appIcon: ImageBitmap?,
    val accent: Color,
    /** The mail's sender, the chat's name, the notice's title. */
    val sender: String,
    /** The mail's subject; for a notice its title again, for a chat unused. */
    val subject: String,
    /** The mail's or notice's text, as far as the notification carries it (may be empty). */
    val body: String,
    val time: String,
    /** Archive, delete, mark read, like…: the app's own buttons. */
    val actions: List<EntryAction>,
    /** The phone's own smart replies and the app's suggested answers, if any. */
    val offered: List<String>,
    /** Sends a reply right from here (the notification's reply box); null when the app has none. */
    val reply: ((String) -> Boolean)?,
    /** Opens it in its app. */
    val openInApp: () -> Unit,
    /** The person's or chat's picture. */
    val avatar: ImageBitmap? = null,
    /** The picture the notification shows big (a post, a photo). */
    val picture: ImageBitmap? = null,
    /** A chat's messages, oldest first. */
    val messages: List<com.ando.launcher.model.ChatLine> = emptyList(),
    /** A group chat: each message shows who wrote it. */
    val group: Boolean = false,
)

/** The pop view open over home, if any. */
object PopViewer {
    val open = mutableStateOf<PopView?>(null)
    fun show(view: PopView) { open.value = view }
    fun close() { open.value = null }
}

/** A suggested answer: the two words on its chip, and the reply it writes. */
data class ReplyIdea(val label: String, val text: String)

/**
 * Suggested answers to a mail, made on the phone: the phone's own smart replies when it offers
 * them, and Ando's reading of the mail (a question, a meeting, an attachment, thanks, a notice).
 * Each idea has a two-word label and writes a whole, polite reply with greeting and closing.
 */
object PopReplies {
    private val tr = java.util.Locale("tr")

    fun suggest(view: PopView): List<ReplyIdea> = when (view.kind) {
        PopKind.MAIL -> mail(view)
        PopKind.CHAT -> chat(view)
        // A notice offers only what the app or phone suggests (and only when it can be answered).
        PopKind.NOTICE -> if (view.reply == null) emptyList() else view.offered.take(4).map { ReplyIdea(it, it) }
    }

    /**
     * Short, casual answers to a chat, written as they are sent: the phone's own smart replies
     * first, then Ando's reading of the last message (a question, a greeting, thanks, a plan).
     */
    private fun chat(view: PopView): List<ReplyIdea> {
        val last = view.messages.lastOrNull { !it.fromMe }?.text ?: view.body
        val low = " " + last.lowercase(tr) + " "
        val english = Regex("\\b(the|and|you|are|what|how|when|where|thanks|hey|hi|ok)\\b", RegexOption.IGNORE_CASE).containsMatchIn(last) &&
            !Regex("[çğıöşüÇĞİÖŞÜ]").containsMatchIn(last)
        fun has(vararg words: String) = words.any { it in low }
        val out = mutableListOf<String>()
        out += view.offered.take(3)
        val question = "?" in last || has(" mi ", " mı ", " mu ", " mü ", "misin", "mısın", "musun", "müsün", " miyiz", " mıyız", "nasıl", "ne zaman", "nerede", "kaçta")
        if (english) {
            if (has("hi ", "hey", "hello")) out += "Hey! 👋"
            if (has("how are you", "how's it going")) out += "Good, you?"
            if (has("thank", "thx")) out += "Anytime 🙏"
            if (has(" when ", " what time", " where ")) out += "Let you know soon"
            if (question) { out += "Yes"; out += "No"; out += "Let me check" }
            out += "OK 👍"; out += "Talk later"; out += "😂"
        } else {
            if (has("selam", "merhaba", "slm", "mrb", "hey")) out += "Selam! 👋"
            if (has("naber", "nasılsın", "nbr", "ne yapıyorsun")) out += "İyiyim, sen?"
            if (has("teşekkür", "sağol", "sağ ol", "eyvallah", "tşk")) out += "Rica ederim 🙏"
            if (has("ne zaman", "kaçta", "nerede", "neredesin", "geliyor musun")) out += "Birazdan haber veririm"
            if (has("geldim", "vardım", "kapıdayım", "aşağıdayım")) out += "Geliyorum!"
            if (question) { out += "Evet"; out += "Hayır"; out += "Bakıp dönerim" }
            out += "Tamam 👍"; out += "Sonra yazarım"; out += "😂"
        }
        return out.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(tr) }.take(6).map { ReplyIdea(it, it) }
    }

    private fun mail(mail: PopView): List<ReplyIdea> {
        val all = "${mail.subject}\n${mail.body}"
        val low = all.lowercase(tr)
        val turkish = Regex("[çğıöşüÇĞİÖŞÜ]|\\b(ve|bir|için|merhaba|teşekkür|lütfen|rica)\\b", RegexOption.IGNORE_CASE).containsMatchIn(all) ||
            !Regex("\\b(the|and|you|please|thanks|hello|hi)\\b", RegexOption.IGNORE_CASE).containsMatchIn(all)
        val name = firstName(mail.sender)
        fun wrap(core: String): String = if (turkish) {
            (if (name != null) "Merhaba $name,\n\n" else "Merhaba,\n\n") + core + "\n\nİyi çalışmalar"
        } else {
            (if (name != null) "Hi $name,\n\n" else "Hi,\n\n") + core + "\n\nBest regards"
        }
        val ideas = mutableListOf<ReplyIdea>()
        // The phone's own replies first: short already, sent as they are.
        mail.offered.take(2).forEach { ideas += ReplyIdea(twoWords(it), it) }
        fun has(vararg words: String) = words.any { it in low }
        val question = "?" in all || has(" mi ", " mı ", " mu ", " mü ", "misin", "mısın", "musun", "müsün", "can you", "could you", "would you", "do you", "are you")
        val meeting = has("toplantı", "görüşme", "randevu", "uygun musun", "müsait", "takvim", "meeting", "call", "available", "schedule", "zoom", "meet")
        val attachment = has("ekte", "ek'te", "eki ", "ekli", "dosya", "rapor", "sunum", "attached", "attachment", "document", "report", "deck")
        val thanks = has("teşekkür", "sağol", "eline sağlık", "thank", "appreciate")
        val payment = has("fatura", "ödeme", "invoice", "payment")
        if (turkish) {
            if (meeting) {
                ideas += ReplyIdea("Uygunum", wrap("Önerdiğin zaman bana uyuyor, takvimime ekledim. Görüşmek üzere."))
                ideas += ReplyIdea("Başka saat", wrap("Bu saat bana uymuyor maalesef. Başka bir zaman önerebilir misin?"))
            }
            if (question && !meeting) {
                ideas += ReplyIdea("Evet, olur", wrap("Evet, olur. Gerekirse ayrıntıları konuşabiliriz."))
                ideas += ReplyIdea("Maalesef olmaz", wrap("Maalesef bu sefer olmayacak. Anlayışın için teşekkürler."))
            }
            if (attachment) ideas += ReplyIdea("İnceleyip döneceğim", wrap("Gönderdiklerini aldım, inceleyip en kısa sürede dönüş yapacağım."))
            if (payment) ideas += ReplyIdea("Ödemeyi yaptım", wrap("Ödemeyi yaptım, bilgine. Bir sorun olursa haber verirsen sevinirim."))
            if (thanks) ideas += ReplyIdea("Rica ederim", wrap("Rica ederim, ne zaman istersen."))
            ideas += ReplyIdea("Teşekkürler, aldım", wrap("Teşekkürler, mesajını aldım."))
            ideas += ReplyIdea("Sonra döneceğim", wrap("Mesajını aldım, en kısa sürede ayrıntılı dönüş yapacağım."))
        } else {
            if (meeting) {
                ideas += ReplyIdea("Works for me", wrap("That time works for me, I've added it to my calendar. Talk soon."))
                ideas += ReplyIdea("Another time", wrap("Unfortunately that time doesn't work for me. Could you suggest another one?"))
            }
            if (question && !meeting) {
                ideas += ReplyIdea("Yes, sure", wrap("Yes, sure. Happy to go over the details if needed."))
                ideas += ReplyIdea("Sorry, no", wrap("Unfortunately I can't this time. Thanks for understanding."))
            }
            if (attachment) ideas += ReplyIdea("Will review", wrap("Got it, thanks. I'll review it and get back to you shortly."))
            if (payment) ideas += ReplyIdea("Payment sent", wrap("I've made the payment. Let me know if anything is missing."))
            if (thanks) ideas += ReplyIdea("You're welcome", wrap("You're welcome, anytime."))
            ideas += ReplyIdea("Thanks, received", wrap("Thanks, I've received your message."))
            ideas += ReplyIdea("Reply later", wrap("Got your message, I'll get back to you with details soon."))
        }
        return ideas.distinctBy { it.label.lowercase(tr) }.take(5)
    }

    /** A person's first name from the sender ("Ayşe Yılmaz" → Ayşe); null for companies and no-reply senders. */
    private fun firstName(sender: String): String? {
        val s = sender.trim()
        if (s.isEmpty() || "@" in s || Regex("(?i)no-?reply|team|ekib|destek|support|info|bilgi|news|bülten|\\b(a\\.?ş|ltd|inc|gmbh)\\b").containsMatchIn(s)) return null
        val words = s.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size !in 2..4) return null
        val first = words.first().trim(',', '.', '"', '\'')
        return first.takeIf { it.length in 2..20 && it.first().isUpperCase() && it.drop(1).any { c -> c.isLowerCase() } }
    }

    private fun twoWords(text: String): String {
        val words = text.trim().split(Regex("\\s+"))
        return if (words.size <= 2) text.trim() else words.take(2).joinToString(" ").trimEnd(',', '.', '!') + "…"
    }
}

/**
 * The pop view: over home, the card unfolds from the top like an accordion — a mail's subject and
 * text, a chat's messages as bubbles, or a notice's text and picture — with the app's buttons,
 * suggested answers (a tap writes the reply, ready to edit) and a reply box. The clear glass ×
 * closes it, as on search; it sits just above the dock, which stays in front and usable. Home
 * behind is frosted (blurred by home itself while [PopViewer.open] is set) and dimmed a little.
 * [dockTop]: how far the dock's top is from the bottom of the screen.
 */
@Composable
fun PopViewSheet(dockTop: androidx.compose.ui.unit.Dp = 0.dp) {
    val view = PopViewer.open.value
    var shown by remember { mutableStateOf<PopView?>(null) }
    if (view != null) shown = view
    val visible = view != null
    BackHandler(enabled = visible) { PopViewer.close() }
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(AndoBackground.copy(alpha = 0.38f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { PopViewer.close() },
        )
    }
    val mail = shown ?: return
    // The × just above the dock; with the keyboard up (it covers the dock), just above the keyboard.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val ime = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val nav = with(density) { WindowInsets.systemBars.getBottom(this).toDp() }
    val closeLift = if (ime > 0.dp) ime + 14.dp else maxOf(nav + 18.dp, dockTop + 14.dp)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = 380f), expandFrom = Alignment.Top) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200), shrinkTowards = Alignment.Top) + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                // Clear of the status bar above, and of the × (over the dock or the keyboard) below.
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = closeLift + 64.dp + 14.dp),
        ) {
            PopCard(mail)
        }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = closeLift),
        ) {
            GlassCloseButton(onClick = { PopViewer.close() }, backdrop = null)
        }
    }
}

@Composable
private fun PopCard(mail: PopView) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ideas = remember(mail) { PopReplies.suggest(mail) }
    var draft by remember(mail) { mutableStateOf("") }
    var note by remember(mail) { mutableStateOf("") }
    // What you sent from here, shown as your bubbles under the chat.
    val sent = remember(mail) { androidx.compose.runtime.mutableStateListOf<String>() }
    val chat = mail.kind == PopKind.CHAT
    val answerable = mail.kind == PopKind.MAIL || mail.reply != null
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(24.dp, shape)
            .clip(shape)
            .background(AndoCard)
            // Taps inside do not reach the dimmed page (which closes).
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mail.kind != PopKind.MAIL && mail.avatar != null) {
                Box {
                    Image(mail.avatar, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(34.dp).clip(CircleShape))
                    if (mail.appIcon != null) {
                        Image(mail.appIcon, contentDescription = null, modifier = Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape))
                    }
                }
            } else if (mail.appIcon != null) {
                Image(mail.appIcon, contentDescription = null, modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
            }
            Text(
                mail.sender,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = AndoTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            Text(mail.time, style = MaterialTheme.typography.labelMedium, color = AndoTextTertiary)
        }
        // Everything the notification carries, whole: the middle grows to the free height of the
        // screen and scrolls as one when there is more (no short boxes cutting the text).
        val bodyScroll = rememberScrollState()
        if (chat) {
            // A chat opens at its newest message, and follows what you send.
            LaunchedEffect(mail, sent.size) { bodyScroll.scrollTo(bodyScroll.maxValue) }
            LaunchedEffect(bodyScroll.maxValue) { bodyScroll.scrollTo(bodyScroll.maxValue) }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(bodyScroll)) {
        when (mail.kind) {
            PopKind.MAIL -> {
                Text(
                    mail.subject,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AndoTextPrimary,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Box(Modifier.padding(top = 8.dp)) {
                    Text(
                        mail.body.ifBlank { "Bildirimde bu e-postanın yalnızca konusu var. Tamamı için uygulamada aç." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (mail.body.isBlank()) AndoTextTertiary else AndoTextPrimary,
                    )
                }
            }
            PopKind.CHAT -> ChatBubbles(mail, sent)
            PopKind.NOTICE -> {
                if (mail.subject.isNotBlank() && mail.subject != mail.sender) {
                    Text(
                        mail.subject,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AndoTextPrimary,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                Column(Modifier.padding(top = 8.dp)) {
                    if (mail.body.isNotBlank()) {
                        Text(mail.body, style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary)
                    }
                    if (mail.picture != null) {
                        Image(
                            mail.picture,
                            contentDescription = null,
                            // The whole picture, not a cropped strip.
                            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp)),
                        )
                    }
                }
            }
        }
        }
        // The mail app's own buttons (archive, delete, read) and "open in the app".
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            ) {
                mail.actions.filter { !it.inMenu }.forEach { action ->
                    val icon = action.icon
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .then(if (icon != null) Modifier.size(38.dp) else Modifier)
                            .clip(CircleShape)
                            .background(AndoSoft)
                            .clickable {
                                action.onClick()
                                PopViewer.close()
                            }
                            .then(if (icon != null) Modifier else Modifier.padding(horizontal = 14.dp, vertical = 9.dp)),
                    ) {
                        if (icon != null) Icon(icon, contentDescription = action.label, tint = AndoTextPrimary, modifier = Modifier.size(18.dp))
                        else Text(action.label, style = MaterialTheme.typography.labelLarge, color = AndoTextPrimary, maxLines = 1)
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AndoSoft)
                    .clickable {
                        PopViewer.close()
                        mail.openInApp()
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(16.dp))
                Text(if (mail.actions.any { !it.inMenu && it.icon == null }) "Aç" else "${mail.appName}'da aç", style = MaterialTheme.typography.labelLarge, color = AndoTextPrimary, modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (answerable) {
        // Suggested answers: two words each; a tap writes the whole reply into the box.
        if (ideas.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = mail.accent, modifier = Modifier.size(15.dp))
            Text("Akıllı yanıtlar", style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary, modifier = Modifier.padding(start = 6.dp))
        }
        if (ideas.isNotEmpty()) Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            ideas.forEach { idea ->
                val picked = draft == idea.text
                Text(
                    idea.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (picked) AndoBackground else AndoTextPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (picked) AndoTextPrimary else AndoSoft)
                        .border(1.dp, AndoTextTertiary.copy(alpha = if (picked) 0f else 0.18f), CircleShape)
                        .clickable {
                            draft = idea.text
                            note = ""
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
        // The reply, editable; sent from here when the mail app allows, else copied and the mail opened.
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(AndoSoft)
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                if (draft.isEmpty()) Text(if (chat) "Mesaj yaz…" else "Yanıt yaz…", style = MaterialTheme.typography.bodyMedium, color = AndoTextTertiary)
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it; note = "" },
                    textStyle = TextStyle(fontSize = 15.sp, color = AndoTextPrimary),
                    cursorBrush = SolidColor(AndoTextPrimary),
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (draft.isBlank()) AndoTextTertiary.copy(alpha = 0.3f) else AndoTextPrimary)
                    .clickable(enabled = draft.isNotBlank()) {
                        val text = draft.trim()
                        val delivered = mail.reply?.invoke(text) == true
                        if (delivered && chat) {
                            // A chat stays open: your message joins the bubbles.
                            sent += text
                            draft = ""
                        } else if (delivered) {
                            note = "✓ Gönderildi"
                            draft = ""
                        } else {
                            // No reply box in the notification: the text goes to the clipboard and the mail opens.
                            val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                            clip?.setPrimaryClip(android.content.ClipData.newPlainText("Yanıt", text))
                            android.widget.Toast.makeText(context, "Yanıt kopyalandı: yapıştırıp gönder", android.widget.Toast.LENGTH_LONG).show()
                            PopViewer.close()
                            mail.openInApp()
                        }
                    },
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "Gönder", tint = AndoBackground, modifier = Modifier.size(18.dp))
            }
        }
        }
        if (note.isNotEmpty()) {
            Text(note, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = com.ando.launcher.ui.theme.AndoGreen, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        }
        LaunchedEffect(note) {
            if (note.startsWith("✓")) {
                kotlinx.coroutines.delay(900)
                PopViewer.close()
            }
        }
    }
}

/** A chat's messages as bubbles (yours on the right), newest at the bottom. */
@Composable
private fun ChatBubbles(view: PopView, sent: List<String>) {
    val lines = view.messages.ifEmpty { listOf(com.ando.launcher.model.ChatLine(null, view.body, 0L)) }
        .filter { it.text.isNotBlank() }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth(),
    ) {
        var previous: String? = null
        lines.forEach { line ->
            val who = line.sender?.takeIf { view.group && !line.fromMe && it != previous }
            previous = if (line.fromMe) null else line.sender
            Bubble(line.text, mine = line.fromMe, who = who, accent = view.accent)
        }
        sent.forEach { Bubble(it, mine = true, who = null, accent = view.accent) }
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean, who: String?, accent: Color) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier
                .fillMaxWidth(0.82f)
                .wrapContentWidth(if (mine) Alignment.End else Alignment.Start)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp,
                        bottomStart = if (mine) 18.dp else 6.dp, bottomEnd = if (mine) 6.dp else 18.dp,
                    ),
                )
                .background(if (mine) accent.copy(alpha = 0.9f) else AndoSoft)
                .padding(horizontal = 13.dp, vertical = 8.dp),
        ) {
            if (who != null) {
                Text(who, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (mine) Color.White else AndoTextPrimary)
        }
    }
}

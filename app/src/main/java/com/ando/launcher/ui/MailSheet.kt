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

/** A mail as the card's pop-up shows it, read from its notification. */
data class MailView(
    val appName: String,
    val appIcon: ImageBitmap?,
    val accent: Color,
    val sender: String,
    val subject: String,
    /** The mail's first lines, as far as the notification carries them (may be empty). */
    val body: String,
    val time: String,
    /** Archive, delete, mark read: the mail app's own buttons. */
    val actions: List<EntryAction>,
    /** The phone's own smart replies and the app's suggested answers, if any. */
    val offered: List<String>,
    /** Sends a reply right from here (the notification's reply box); null when the app has none. */
    val reply: ((String) -> Boolean)?,
    /** Opens the mail in its app. */
    val openInApp: () -> Unit,
)

/** The mail open in the pop-up, if any. */
object MailReader {
    val open = mutableStateOf<MailView?>(null)
    fun show(view: MailView) { open.value = view }
    fun close() { open.value = null }
}

/** A suggested answer: the two words on its chip, and the reply it writes. */
data class ReplyIdea(val label: String, val text: String)

/**
 * Suggested answers to a mail, made on the phone: the phone's own smart replies when it offers
 * them, and Ando's reading of the mail (a question, a meeting, an attachment, thanks, a notice).
 * Each idea has a two-word label and writes a whole, polite reply with greeting and closing.
 */
object MailReplies {
    private val tr = java.util.Locale("tr")

    fun suggest(mail: MailView): List<ReplyIdea> {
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
 * The mail pop-up: over home, the mail unfolds from the top like an accordion — sender, subject
 * and its text — with the mail app's buttons, suggested answers (a tap writes the whole reply,
 * ready to edit) and a reply box. The clear glass × at the bottom closes it, as on search.
 */
@Composable
fun MailSheet() {
    val view = MailReader.open.value
    var shown by remember { mutableStateOf<MailView?>(null) }
    if (view != null) shown = view
    val visible = view != null
    BackHandler(enabled = visible) { MailReader.close() }
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(AndoBackground.copy(alpha = 0.72f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { MailReader.close() },
        )
    }
    val mail = shown ?: return
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = 380f), expandFrom = Alignment.Top) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200), shrinkTowards = Alignment.Top) + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 112.dp),
        ) {
            MailCard(mail)
        }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
                .padding(bottom = 18.dp),
        ) {
            GlassCloseButton(onClick = { MailReader.close() }, backdrop = null)
        }
    }
}

@Composable
private fun MailCard(mail: MailView) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ideas = remember(mail) { MailReplies.suggest(mail) }
    var draft by remember(mail) { mutableStateOf("") }
    var note by remember(mail) { mutableStateOf("") }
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
            if (mail.appIcon != null) {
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
        Text(
            mail.subject,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = AndoTextPrimary,
            modifier = Modifier.padding(top = 10.dp),
        )
        // The text, as much as the notification carries, scrolling when long.
        Box(Modifier.padding(top = 8.dp).heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            Text(
                mail.body.ifBlank { "Bildirimde bu e-postanın yalnızca konusu var. Tamamı için uygulamada aç." },
                style = MaterialTheme.typography.bodyMedium,
                color = if (mail.body.isBlank()) AndoTextTertiary else AndoTextPrimary,
            )
        }
        // The mail app's own buttons (archive, delete, read) and "open in the app".
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 14.dp),
        ) {
            mail.actions.filter { !it.inMenu }.forEach { action ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AndoSoft)
                        .clickable {
                            action.onClick()
                            MailReader.close()
                        },
                ) {
                    val icon = action.icon
                    if (icon != null) Icon(icon, contentDescription = action.label, tint = AndoTextPrimary, modifier = Modifier.size(18.dp))
                    else Text(action.label.take(2), style = MaterialTheme.typography.labelSmall, color = AndoTextPrimary)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AndoSoft)
                    .clickable {
                        MailReader.close()
                        mail.openInApp()
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(16.dp))
                Text("${mail.appName}'da aç", style = MaterialTheme.typography.labelLarge, color = AndoTextPrimary, modifier = Modifier.padding(start = 6.dp))
            }
        }
        // Suggested answers: two words each; a tap writes the whole reply into the box.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = mail.accent, modifier = Modifier.size(15.dp))
            Text("Akıllı yanıtlar", style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary, modifier = Modifier.padding(start = 6.dp))
        }
        Row(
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
                if (draft.isEmpty()) Text("Yanıt yaz…", style = MaterialTheme.typography.bodyMedium, color = AndoTextTertiary)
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
                        val sent = mail.reply?.invoke(text) == true
                        if (sent) {
                            note = "✓ Gönderildi"
                            draft = ""
                        } else {
                            // No reply box in the notification: the text goes to the clipboard and the mail opens.
                            val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                            clip?.setPrimaryClip(android.content.ClipData.newPlainText("Yanıt", text))
                            android.widget.Toast.makeText(context, "Yanıt kopyalandı: yapıştırıp gönder", android.widget.Toast.LENGTH_LONG).show()
                            MailReader.close()
                            mail.openInApp()
                        }
                    },
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "Gönder", tint = AndoBackground, modifier = Modifier.size(18.dp))
            }
        }
        if (note.isNotEmpty()) {
            Text(note, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = com.ando.launcher.ui.theme.AndoGreen, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        }
        LaunchedEffect(note) {
            if (note.startsWith("✓")) {
                kotlinx.coroutines.delay(900)
                MailReader.close()
            }
        }
    }
}

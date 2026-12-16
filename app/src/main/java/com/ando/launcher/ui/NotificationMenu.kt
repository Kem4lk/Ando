package com.ando.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ando.launcher.model.EntryAction
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.notifications.NotificationPrefs
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary

/**
 * The "rahatsız etme" button on a notification's card: a menu of what to do with this app's
 * notifications in the feed: quiet it for a while, leave out some of its kinds (its own
 * notification channels, by the names the app gives them), leave it out altogether, or open the
 * phone's own settings for this kind. [menuActions] (a mail's "Abonelikten çık") come first.
 */
@Composable
fun NotificationMenuButton(entry: TimelineEntry, menuActions: List<EntryAction>, onSettled: () -> Unit) {
    val source = entry.source ?: return
    val pkg = source.packageName
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    // Read so the ticks follow a change while the menu is open.
    val version by NotificationPrefs.version.collectAsState()
    Box {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(AndoSoft)
                .clickable {
                    NotificationPrefs.load(context)
                    open = true
                }
                .semantics { contentDescription = "${entry.appName} bildirimleri" },
        ) {
            Icon(Icons.Outlined.DoNotDisturbOn, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(17.dp))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(AndoCard).widthIn(min = 250.dp, max = 320.dp),
        ) {
            Text(
                "${entry.appName} bildirimleri",
                style = MaterialTheme.typography.labelLarge,
                color = AndoTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
            )
            menuActions.forEach { action ->
                MenuRow(action.label, action.icon) {
                    open = false
                    action.onClick()
                    onSettled()
                }
            }
            MenuRow("1 saat sessize al", Icons.Outlined.Schedule) {
                open = false
                NotificationPrefs.quietFor(context, pkg, 60 * 60_000L)
            }
            MenuRow("Yarın sabaha kadar sessize al", Icons.Outlined.Bedtime) {
                open = false
                NotificationPrefs.quietFor(context, pkg, untilTomorrowMorning())
            }
            // The app's own kinds of notification, as far as seen: ticked ones show in the feed.
            val channels = remember(version) { NotificationPrefs.channelsOf(pkg) }
            val off = remember(version) { channels.filter { NotificationPrefs.isChannelMuted(pkg, it.id) }.map { it.id }.toSet() }
            if (channels.isNotEmpty()) {
                MenuDivider()
                Text(
                    "Bildirim türleri",
                    style = MaterialTheme.typography.labelMedium,
                    color = AndoTextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                )
                channels.forEach { channel ->
                    val shown = channel.id !in off
                    val label = if (channel.id == source.channelId) "${channel.name} · bu" else channel.name
                    MenuRow(label, if (shown) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank) {
                        NotificationPrefs.setChannelMuted(context, pkg, channel.id, shown)
                    }
                }
            }
            // Smart categories: Ando's own sorting, for apps that do not name their kinds (or put all on one channel).
            val kinds = remember(version) { NotificationPrefs.kindsOf(pkg) }
            val kindsOff = remember(version) { kinds.filter { NotificationPrefs.isChannelMuted(pkg, it.id) }.map { it.id }.toSet() }
            if (kinds.isNotEmpty()) {
                MenuDivider()
                Text(
                    "Akıllı kategoriler",
                    style = MaterialTheme.typography.labelMedium,
                    color = AndoTextTertiary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
                )
                kinds.forEach { kind ->
                    val shown = kind.id !in kindsOff
                    val label = if (kind.id == NotificationPrefs.KIND_PREFIX + source.kindId) "${kind.name} · bu" else kind.name
                    MenuRow(label, if (shown) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank) {
                        NotificationPrefs.setChannelMuted(context, pkg, kind.id, shown)
                    }
                }
            }
            MenuDivider()
            MenuRow("Bu uygulamayı gösterme", Icons.Outlined.VisibilityOff) {
                open = false
                NotificationPrefs.setAppMuted(context, pkg, true)
            }
            MenuRow("Telefonun bildirim ayarları", Icons.Outlined.Settings) {
                open = false
                NotificationPrefs.openPhoneSettings(context, pkg, source.channelId)
            }
        }
    }
}

private fun untilTomorrowMorning(): Long {
    val now = java.util.Calendar.getInstance()
    val then = (now.clone() as java.util.Calendar).apply {
        add(java.util.Calendar.DAY_OF_YEAR, 1)
        set(java.util.Calendar.HOUR_OF_DAY, 8)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
    }
    return then.timeInMillis - now.timeInMillis
}

@Composable
private fun MenuRow(label: String, icon: ImageVector?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.padding(end = 12.dp).size(19.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MenuDivider() {
    Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(AndoSoft))
}

/**
 * Ayarlar: what the cards' menus left out of the feed (apps, kinds, quiet apps), each with a
 * button to bring it back. Shown only while something is left out.
 */
@Composable
fun MutedNotificationsSettings() {
    val context = LocalContext.current
    val version by NotificationPrefs.version.collectAsState()
    val (apps, channels, quiet) = remember(version) {
        NotificationPrefs.load(context)
        NotificationPrefs.muted()
    }
    if (apps.isEmpty() && channels.isEmpty() && quiet.isEmpty()) return
    val pm = context.packageManager
    fun label(pkg: String) = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    val clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
    Text(
        "Gösterilmeyen bildirimler",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AndoSoft).padding(vertical = 4.dp)) {
        quiet.forEach { (pkg, until) ->
            MutedRow(label(pkg), "${clock.format(java.util.Date(until))}'e kadar sessiz") { NotificationPrefs.quietFor(context, pkg, 0) }
        }
        apps.forEach { pkg ->
            MutedRow(label(pkg), "Hiç gösterilmiyor") { NotificationPrefs.setAppMuted(context, pkg, false) }
        }
        channels.forEach { (pkg, channel) ->
            MutedRow(label(pkg), channel.name) { NotificationPrefs.setChannelMuted(context, pkg, channel.id, false) }
        }
    }
}

@Composable
private fun MutedRow(title: String, detail: String, onShow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            "Göster",
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextPrimary,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onShow).padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

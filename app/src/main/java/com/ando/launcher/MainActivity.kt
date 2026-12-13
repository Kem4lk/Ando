package com.ando.launcher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ando.launcher.data.ALL_RUNTIME_PERMISSIONS
import com.ando.launcher.data.AllAppsRepository
import com.ando.launcher.data.LauncherApp
import com.ando.launcher.data.NOTIFICATION_ACCESS
import com.ando.launcher.data.RealContentRepository
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.DeviceStat
import com.ando.launcher.model.QuickAction
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.notifications.MediaHistoryStore
import com.ando.launcher.notifications.NotificationStore
import com.ando.launcher.ui.theme.AndoOnSurfaceMuted
import com.ando.launcher.ui.theme.AndoSurfaceVariant
import com.ando.launcher.ui.theme.AndoTheme

class MainActivity : ComponentActivity() {

    private lateinit var repository: RealContentRepository
    private lateinit var allAppsRepository: AllAppsRepository
    private val refreshTick = mutableStateOf(0)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshTick.value++
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = RealContentRepository(applicationContext)
        allAppsRepository = AllAppsRepository(applicationContext)
        NotificationStore.loadFromDisk(applicationContext)
        MediaHistoryStore.loadFromDisk(applicationContext)
        permissionLauncher.launch(ALL_RUNTIME_PERMISSIONS.toTypedArray())

        setContent {
            AndoTheme {
                val tick by refreshTick
                val notificationSnapshot by NotificationStore.byPackage.collectAsState()
                val mediaSnapshot by MediaHistoryStore.byPackage.collectAsState()
                val timeline = remember(tick, notificationSnapshot, mediaSnapshot) { repository.buildTimeline() }
                val quickActions = remember(tick) { repository.buildQuickActions() }
                val deviceStats = remember(tick) { repository.buildDeviceStats() }
                val whatsAppContacts = remember(tick, notificationSnapshot) { repository.buildWhatsAppContacts() }
                val notificationAccessEnabled = remember(tick, notificationSnapshot) {
                    repository.isNotificationAccessEnabled()
                }
                val allApps = remember(tick) { allAppsRepository.loadAll() }
                var drawerOpen by remember { mutableStateOf(false) }

                BackHandler(enabled = drawerOpen) { drawerOpen = false }

                Box(modifier = Modifier.fillMaxSize()) {
                    LauncherScreen(
                        timeline = timeline,
                        quickActions = quickActions,
                        deviceStats = deviceStats,
                        whatsAppContacts = whatsAppContacts,
                        showNotificationBanner = !notificationAccessEnabled,
                        onGrantPermission = { permission -> requestPermission(permission) },
                    )

                    // Edge-swipe zone: drag right from the left edge to reveal the all-apps drawer.
                    if (!drawerOpen) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(24.dp)
                                .pointerInput(Unit) {
                                    var totalDrag = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { totalDrag = 0f },
                                        onHorizontalDrag = { change, dragAmount ->
                                            totalDrag += dragAmount
                                            if (totalDrag > 80f) drawerOpen = true
                                            change.consume()
                                        },
                                    )
                                },
                        )
                    }

                    AnimatedVisibility(
                        visible = drawerOpen,
                        enter = slideInHorizontally(initialOffsetX = { -it }),
                        exit = slideOutHorizontally(targetOffsetX = { -it }),
                    ) {
                        AllAppsDrawer(
                            apps = allApps,
                            onLaunch = { app ->
                                allAppsRepository.launch(app)
                                drawerOpen = false
                            },
                            onClose = { drawerOpen = false },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Catches permissions or notification access toggled from Settings while we were away.
        refreshTick.value++
    }

    private fun requestPermission(permission: String) {
        if (permission == NOTIFICATION_ACCESS) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } else {
            permissionLauncher.launch(arrayOf(permission))
        }
    }
}

@Composable
fun LauncherScreen(
    timeline: List<TimelineEntry>,
    quickActions: List<QuickAction>,
    deviceStats: List<DeviceStat>,
    whatsAppContacts: List<ContactAvatar>,
    showNotificationBanner: Boolean,
    onGrantPermission: (String) -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showNotificationBanner) {
                item { NotificationAccessBanner(onEnable = { onGrantPermission(NOTIFICATION_ACCESS) }) }
            }
            if (quickActions.isNotEmpty()) {
                item { QuickActionsRow(actions = quickActions, onGrantPermission = onGrantPermission) }
            }
            if (deviceStats.isNotEmpty()) {
                item { DeviceStatsRow(stats = deviceStats) }
            }
            if (whatsAppContacts.isNotEmpty()) {
                item { WhatsAppContactsSection(contacts = whatsAppContacts) }
            }
            if (timeline.isEmpty()) {
                item {
                    Text(
                        text = "Henüz geçmiş yok — izinler verildikçe ve bildirimler geldikçe burada birikecek.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AndoOnSurfaceMuted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                items(timeline, key = { it.key }) { entry -> TimelineRow(entry) }
            }
            item { Box(Modifier.size(1.dp)) } // bottom breathing room
        }
    }
}

@Composable
private fun NotificationAccessBanner(onEnable: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEnable() },
        colors = CardDefaults.cardColors(containerColor = AndoSurfaceVariant),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Bildirim erişimi kapalı",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "WhatsApp, Telegram, Spotify gibi uygulamalardan gelen bildirimleri göstermek için dokun ve aç.",
                style = MaterialTheme.typography.bodyMedium,
                color = AndoOnSurfaceMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Pinned chips for things you'd *do* (take a photo, add an event) — not history, so not in the feed. */
@Composable
private fun QuickActionsRow(actions: List<QuickAction>, onGrantPermission: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(actions, key = { it.id }) { action ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(AndoSurfaceVariant)
                    .clickable {
                        if (action.missingPermission != null) onGrantPermission(action.missingPermission) else action.onClick()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(imageVector = action.icon, contentDescription = action.label, tint = action.accent, modifier = Modifier.size(18.dp))
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** Pinned live stats — battery, storage, network, app version. Not history either. */
@Composable
private fun DeviceStatsRow(stats: List<DeviceStat>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AndoSurfaceVariant)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        stats.forEach { stat ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (stat.onClick != null) Modifier.clickable { stat.onClick.invoke() } else Modifier)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            ) {
                if (stat.value.isNotBlank()) {
                    Text(text = stat.value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = stat.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = AndoOnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (stat.value.isNotBlank()) 2.dp else 0.dp),
                )
            }
        }
    }
}

/** WhatsApp's "en sık yazışılanlar" — pinned, since it's a frequency stat, not a timed event. */
@Composable
private fun WhatsAppContactsSection(contacts: List<ContactAvatar>) {
    Column {
        Text(
            text = "En sık yazışılanlar",
            style = MaterialTheme.typography.labelSmall,
            color = AndoOnSurfaceMuted,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(contacts, key = { it.name }) { contact ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(60.dp).clickable { contact.onClick() },
                ) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(AndoSurfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (contact.avatar != null) {
                            Image(
                                bitmap = contact.avatar,
                                contentDescription = contact.name,
                                modifier = Modifier.size(48.dp).clip(CircleShape),
                            )
                        } else {
                            Text(text = contact.name.take(1).uppercase(), color = AndoOnSurfaceMuted, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = contact.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = AndoOnSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/** One real, timestamped piece of activity — stands entirely on its own, no app grouping. */
@Composable
private fun TimelineRow(entry: TimelineEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AndoSurfaceVariant)
            .then(if (entry.onClick != null) Modifier.clickable { entry.onClick.invoke() } else Modifier)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumb: ImageBitmap? = entry.thumbBitmap
        when {
            thumb != null -> Image(
                bitmap = thumb,
                contentDescription = entry.title,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
            )
            else -> Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(entry.accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    entry.appIconBitmap != null -> Image(
                        bitmap = entry.appIconBitmap,
                        contentDescription = entry.appName,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
                    )
                    entry.appIcon != null -> Image(
                        painter = painterResource(id = entry.appIcon),
                        contentDescription = entry.appName,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
                    )
                    else -> Text(
                        text = entry.appName.take(1).uppercase(),
                        color = entry.accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(start = 10.dp).weight(1f),
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
            )
            if (entry.subtitle.isNotBlank()) {
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = AndoOnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = entry.appName,
                style = MaterialTheme.typography.labelSmall,
                color = AndoOnSurfaceMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.meta,
                style = MaterialTheme.typography.labelSmall,
                color = entry.accent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Full-screen drawer listing every launchable app on the device. Swipe left, or use back, to close it. */
@Composable
private fun AllAppsDrawer(apps: List<LauncherApp>, onLaunch: (LauncherApp) -> Unit, onClose: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        totalDrag += dragAmount
                        if (totalDrag < -80f) onClose()
                        change.consume()
                    },
                )
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) {
                Text(
                    text = "Tüm uygulamalar",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Kapat",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onClose() }.padding(8.dp),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                gridItems(apps, key = { it.packageName }) { app -> AppDrawerItem(app, onLaunch) }
            }
        }
    }
}

@Composable
private fun AppDrawerItem(app: LauncherApp, onLaunch: (LauncherApp) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onLaunch(app) }
            .padding(vertical = 8.dp),
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)),
        )
        Text(
            text = app.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

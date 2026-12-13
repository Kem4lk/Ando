package com.ando.launcher

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.NotificationsActive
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ando.launcher.data.ALL_RUNTIME_PERMISSIONS
import com.ando.launcher.data.AllAppsRepository
import com.ando.launcher.data.LauncherApp
import com.ando.launcher.data.MANAGE_STORAGE_ACCESS
import com.ando.launcher.data.NOTIFICATION_ACCESS
import com.ando.launcher.data.RealContentRepository
import com.ando.launcher.data.USAGE_ACCESS
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.QuickAction
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.notifications.MediaHistoryStore
import com.ando.launcher.notifications.NotificationStore
import com.ando.launcher.ui.EntryCard
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoDivider
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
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
                val whatsAppContacts = remember(tick, notificationSnapshot) { repository.buildWhatsAppContacts() }
                val notificationAccessEnabled = remember(tick, notificationSnapshot) { repository.isNotificationAccessEnabled() }
                val showUsageBanner = remember(tick) { repository.hasAnyAiAppInstalled() && !repository.hasUsageAccess() }
                val versionLabel = remember { repository.appVersionLabel() }
                val allApps = remember(tick) { allAppsRepository.loadAll() }
                var drawerOpen by remember { mutableStateOf(false) }

                BackHandler(enabled = drawerOpen) { drawerOpen = false }

                Box(modifier = Modifier.fillMaxSize().background(AndoBackground)) {
                    LauncherScreen(
                        timeline = timeline,
                        quickActions = quickActions,
                        whatsAppContacts = whatsAppContacts,
                        showNotificationBanner = !notificationAccessEnabled,
                        showUsageBanner = showUsageBanner,
                        versionLabel = versionLabel,
                        onGrantPermission = { permission -> requestPermission(permission) },
                    )

                    // Keeps the feed from scrolling underneath the status bar / camera cutout.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .windowInsetsTopHeight(WindowInsets.statusBars)
                            .background(AndoBackground.copy(alpha = 0.96f)),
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
        // Catches permissions or special accesses toggled from Settings while we were away.
        refreshTick.value++
    }

    private fun requestPermission(permission: String) {
        val intent = when (permission) {
            NOTIFICATION_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            MANAGE_STORAGE_ACCESS -> if (Build.VERSION.SDK_INT >= 30) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            } else {
                null
            }
            else -> null
        }
        if (intent == null) {
            if (permission != MANAGE_STORAGE_ACCESS) permissionLauncher.launch(arrayOf(permission))
            return
        }
        val opened = runCatching { startActivity(intent) }.isSuccess
        if (!opened && permission == MANAGE_STORAGE_ACCESS && Build.VERSION.SDK_INT >= 30) {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }
}

@Composable
fun LauncherScreen(
    timeline: List<TimelineEntry>,
    quickActions: List<QuickAction>,
    whatsAppContacts: List<ContactAvatar>,
    showNotificationBanner: Boolean,
    showUsageBanner: Boolean,
    versionLabel: String,
    onGrantPermission: (String) -> Unit,
) {
    val bars = WindowInsets.systemBars.asPaddingValues()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = bars.calculateTopPadding() + 12.dp,
            bottom = bars.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (quickActions.isNotEmpty()) {
            item(key = "quick-actions") { QuickActionsGrid(actions = quickActions, onGrantPermission = onGrantPermission) }
        }
        if (showNotificationBanner) {
            item(key = "banner-notifications") {
                AccessBanner(
                    icon = Icons.Filled.NotificationsActive,
                    tint = Color(0xFFD9600B),
                    title = "Bildirim erişimini aç",
                    text = "WhatsApp, Telegram, Claude, ChatGPT, Gemini, Gmail… bildirimleri akışa düşsün.",
                    onClick = { onGrantPermission(NOTIFICATION_ACCESS) },
                )
            }
        }
        if (showUsageBanner) {
            item(key = "banner-usage") {
                AccessBanner(
                    icon = Icons.Filled.AutoAwesome,
                    tint = Color(0xFFDA7756),
                    title = "Claude / ChatGPT / Gemini oturumları",
                    text = "Bu uygulamalar sohbet geçmişini dışarı açmıyor. \"Kullanım erişimi\" verirsen ne zaman kullandığın akışa eklenir; yanıt bildirimleri de görünür.",
                    onClick = { onGrantPermission(USAGE_ACCESS) },
                )
            }
        }
        if (whatsAppContacts.isNotEmpty()) {
            item(key = "contacts") { WhatsAppContactsSection(contacts = whatsAppContacts) }
        }
        if (timeline.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "Henüz geçmiş yok — izinler verildikçe ve bildirimler geldikçe burada birikecek.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AndoTextSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            items(timeline, key = { it.key }) { entry -> EntryCard(entry) }
        }
        item(key = "version") {
            Text(
                text = versionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = AndoTextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun AccessBanner(icon: ImageVector, tint: Color, title: String, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(tint.copy(alpha = 0.10f))
            .clickable { onClick() }
            .padding(14.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(tint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = AndoTextPrimary)
            Text(text, style = MaterialTheme.typography.bodySmall, color = AndoTextSecondary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Things you'd *do* (take a photo, add an event…) as a 3-column grid of icon tiles. */
@Composable
private fun QuickActionsGrid(actions: List<QuickAction>, onGrantPermission: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        actions.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { action ->
                    QuickActionTile(action, onGrantPermission, Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QuickActionTile(action: QuickAction, onGrantPermission: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(shape)
            .background(AndoCard)
            .border(1.dp, AndoDivider, shape)
            .clickable {
                val missing = action.missingPermission
                if (missing != null) onGrantPermission(missing) else action.onClick()
            }
            .padding(vertical = 14.dp, horizontal = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (action.missingPermission != null) AndoDivider else action.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = action.label,
                tint = if (action.missingPermission != null) AndoTextTertiary else Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = action.label,
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (action.missingPermission != null) {
            Text(text = "İzin gerekli", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary, maxLines = 1)
        }
    }
}

/** WhatsApp's "en sık yazışılanlar" — pinned, since it's a frequency stat, not a timed event. */
@Composable
private fun WhatsAppContactsSection(contacts: List<ContactAvatar>) {
    Column {
        Text(
            text = "En sık yazışılanlar",
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(contacts, key = { it.name }) { contact ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(64.dp).clip(RoundedCornerShape(12.dp)).clickable { contact.onClick() },
                ) {
                    Box(
                        modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF25D366).copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (contact.avatar != null) {
                            Image(
                                bitmap = contact.avatar,
                                contentDescription = contact.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(54.dp).clip(CircleShape),
                            )
                        } else {
                            Text(text = contact.name.take(1).uppercase(), color = Color(0xFF128C7E), fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = contact.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = AndoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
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
        color = AndoBackground,
    ) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) {
                Text(
                    text = "Tüm uygulamalar",
                    style = MaterialTheme.typography.titleMedium,
                    color = AndoTextPrimary,
                    fontWeight = FontWeight.SemiBold,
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
            color = AndoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

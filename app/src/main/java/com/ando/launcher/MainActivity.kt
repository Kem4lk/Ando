package com.ando.launcher

import android.Manifest
import android.content.ComponentName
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ando.launcher.data.AllAppsRepository
import com.ando.launcher.data.LauncherApp
import com.ando.launcher.data.INSTALL_ACCESS
import com.ando.launcher.data.MANAGE_STORAGE_ACCESS
import com.ando.launcher.data.NOTIFICATION_ACCESS
import com.ando.launcher.data.RealContentRepository
import com.ando.launcher.data.USAGE_ACCESS
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.PermissionItem
import com.ando.launcher.model.QuickAction
import com.ando.launcher.model.TimelineEntry
import com.ando.launcher.notifications.AndoNotificationListenerService
import com.ando.launcher.notifications.LiveStore
import com.ando.launcher.notifications.MediaHistoryStore
import com.ando.launcher.notifications.NotificationStore
import com.ando.launcher.notifications.NowPlayingStore
import com.ando.launcher.ui.ContactsStrip
import com.ando.launcher.ui.EntryCard
import com.ando.launcher.ui.LiveCard
import com.ando.launcher.ui.LiveUi
import com.ando.launcher.ui.NowPlayingCard
import com.ando.launcher.ui.NowPlayingUi
import com.ando.launcher.ui.PermissionBanner
import com.ando.launcher.ui.PermissionCenter
import com.ando.launcher.ui.QuickActionsGrid
import com.ando.launcher.ui.SettingsSheet
import com.ando.launcher.ui.SettingsShortcut
import com.ando.launcher.ui.TopBar
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import com.ando.launcher.ui.theme.AndoTheme
import com.ando.launcher.update.Updater

class MainActivity : ComponentActivity() {

    private lateinit var repository: RealContentRepository
    private lateinit var allAppsRepository: AllAppsRepository
    private val refreshTick = mutableStateOf(0)
    private val permissionCenterOpen = mutableStateOf(false)

    /** Permission ids still to walk through in "grant all in order" mode. */
    private var grantQueue: MutableList<String>? = null
    private var awaitingSettings = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            refreshTick.value++
            // Android stops showing the dialog after repeated denials; the app-info page is the way back.
            val blocked = result.isNotEmpty() && result.values.none { it } &&
                result.keys.none { shouldShowRequestPermissionRationale(it) }
            if (grantQueue == null && blocked && permissionCenterOpen.value) openAppInfo()
            advanceGrantQueue()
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

        setContent {
            AndoTheme {
                val tick by refreshTick
                val notificationSnapshot by NotificationStore.byPackage.collectAsState()
                val mediaSnapshot by MediaHistoryStore.byPackage.collectAsState()
                val liveSnapshot by LiveStore.items.collectAsState()
                val nowPlaying by NowPlayingStore.current.collectAsState()

                val timeline = remember(tick, notificationSnapshot, mediaSnapshot) { repository.buildTimeline() }
                val quickActions = remember(tick) { repository.buildQuickActions() }
                val whatsAppContacts = remember(tick, notificationSnapshot) { repository.buildWhatsAppContacts() }
                val permissions = remember(tick, notificationSnapshot) { repository.buildPermissionItems() }
                val updateStatus by Updater.status.collectAsState()
                val versionLabel = remember(updateStatus) {
                    repository.appVersionLabel() + if (updateStatus.isNotEmpty()) " · $updateStatus" else ""
                }
                val allApps = remember(tick) { allAppsRepository.loadAll() }
                val live = remember(liveSnapshot) {
                    liveSnapshot.map { item ->
                        val (name, icon) = repository.appIdentity(item.packageName)
                        LiveUi(item, name, icon, repository.accentFor(item.packageName) ?: Color(0xFF3B5BDB))
                    }
                }
                val nowPlayingUi = remember(nowPlaying) {
                    nowPlaying?.let { playing ->
                        val (name, icon) = repository.appIdentity(playing.packageName)
                        NowPlayingUi(playing, name, icon, repository.accentFor(playing.packageName) ?: Color(0xFF7B5CFA)) {
                            repository.launchApp(playing.packageName)
                        }
                    }
                }

                var drawerOpen by remember { mutableStateOf(false) }
                var settingsOpen by remember { mutableStateOf(false) }
                var permissionsOpen by permissionCenterOpen

                BackHandler(enabled = drawerOpen || settingsOpen || permissionsOpen) {
                    when {
                        permissionsOpen -> permissionsOpen = false
                        drawerOpen -> drawerOpen = false
                        else -> settingsOpen = false
                    }
                }

                Box(modifier = Modifier.fillMaxSize().background(AndoBackground)) {
                    LauncherScreen(
                        timeline = timeline,
                        live = live,
                        nowPlaying = nowPlayingUi,
                        quickActions = quickActions,
                        whatsAppContacts = whatsAppContacts,
                        missingPermissions = permissions.filterNot { it.granted },
                        versionLabel = versionLabel,
                        settingsOpen = settingsOpen,
                        onToggleSettings = { settingsOpen = !settingsOpen },
                        onSettingsShortcut = { shortcut ->
                            if (shortcut == SettingsShortcut.PERMISSIONS) permissionsOpen = true else openSettings(shortcut)
                        },
                        onOpenPermissions = { permissionsOpen = true },
                        onCheckUpdate = { Updater.check(applicationContext, force = true) },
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
                    if (!drawerOpen && !permissionsOpen) {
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

                    AnimatedVisibility(
                        visible = permissionsOpen,
                        enter = slideInVertically(initialOffsetY = { it }),
                        exit = slideOutVertically(targetOffsetY = { it }),
                    ) {
                        PermissionCenter(
                            items = permissions,
                            notificationAccessMissing = permissions.any { it.id == NOTIFICATION_ACCESS && !it.granted },
                            onGrant = { id -> requestPermission(id) },
                            onGrantAll = { startGrantQueue() },
                            onOpenAppInfo = { openAppInfo() },
                            onClose = { permissionsOpen = false },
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
        Updater.check(applicationContext)
        if (awaitingSettings) {
            awaitingSettings = false
            advanceGrantQueue()
        }
    }

    // ---- permissions ----

    private fun isGranted(id: String): Boolean = repository.buildPermissionItems().firstOrNull { it.id == id }?.granted ?: true

    /** Opens the one system dialog or Settings page that grants [id]. */
    private fun requestPermission(id: String) {
        val runtime = repository.runtimePermissionsFor(id)
        if (runtime.isNotEmpty()) {
            permissionLauncher.launch(runtime.toTypedArray())
            return
        }
        val pkg = Uri.parse("package:$packageName")
        val candidates: List<Intent> = when (id) {
            NOTIFICATION_ACCESS -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 30) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(this, AndoNotificationListenerService::class.java).flattenToString(),
                    )
                } else {
                    null
                },
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
            INSTALL_ACCESS -> listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg))
            USAGE_ACCESS -> listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkg), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            MANAGE_STORAGE_ACCESS -> if (Build.VERSION.SDK_INT >= 30) {
                listOf(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg),
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            } else {
                emptyList()
            }
            else -> emptyList()
        }
        if (candidates.any { intent -> runCatching { startActivity(intent) }.isSuccess }) {
            awaitingSettings = grantQueue != null
        } else {
            advanceGrantQueue()
        }
    }

    private fun startGrantQueue() {
        grantQueue = repository.buildPermissionItems().filterNot { it.granted }.map { it.id }.toMutableList()
        advanceGrantQueue()
    }

    /** Runtime permissions first (one system dialog after another), then each Settings page in turn. */
    private fun advanceGrantQueue() {
        val queue = grantQueue ?: return
        val runtime = queue.filter { repository.runtimePermissionsFor(it).isNotEmpty() }
        if (runtime.isNotEmpty()) {
            queue.removeAll(runtime)
            val needed = runtime.filterNot { isGranted(it) }.flatMap { repository.runtimePermissionsFor(it) }
            if (needed.isNotEmpty()) {
                permissionLauncher.launch(needed.toTypedArray())
                return
            }
        }
        while (queue.isNotEmpty()) {
            val next = queue.removeAt(0)
            if (!isGranted(next)) {
                requestPermission(next)
                return
            }
        }
        grantQueue = null
    }

    private fun openAppInfo() {
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
    }

    // ---- phone settings shortcuts ----

    private fun openSettings(shortcut: SettingsShortcut) {
        val candidates: List<String> = when (shortcut) {
            SettingsShortcut.WIFI -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else null,
                Settings.ACTION_WIFI_SETTINGS,
            )
            SettingsShortcut.BLUETOOTH -> listOf(Settings.ACTION_BLUETOOTH_SETTINGS)
            SettingsShortcut.SOUND -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_VOLUME else null,
                Settings.ACTION_SOUND_SETTINGS,
            )
            SettingsShortcut.DISPLAY -> listOf(Settings.ACTION_DISPLAY_SETTINGS)
            SettingsShortcut.BATTERY -> listOf(Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_BATTERY_SAVER_SETTINGS)
            SettingsShortcut.NOTIFICATIONS -> listOf("android.settings.NOTIFICATION_SETTINGS", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS")
            SettingsShortcut.STORAGE -> listOf(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            SettingsShortcut.PERMISSIONS -> emptyList()
            SettingsShortcut.ALL -> emptyList()
        } + Settings.ACTION_SETTINGS
        candidates.any { action -> runCatching { startActivity(Intent(action)) }.isSuccess }
    }
}

@Composable
fun LauncherScreen(
    timeline: List<TimelineEntry>,
    live: List<LiveUi>,
    nowPlaying: NowPlayingUi?,
    quickActions: List<QuickAction>,
    whatsAppContacts: List<ContactAvatar>,
    missingPermissions: List<PermissionItem>,
    versionLabel: String,
    settingsOpen: Boolean,
    onToggleSettings: () -> Unit,
    onSettingsShortcut: (SettingsShortcut) -> Unit,
    onOpenPermissions: () -> Unit,
    onCheckUpdate: () -> Unit,
    onGrantPermission: (String) -> Unit,
) {
    val bars = WindowInsets.systemBars.asPaddingValues()
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = bars.calculateTopPadding() + 10.dp,
            bottom = bars.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "top-bar") { TopBar(settingsOpen, onToggleSettings) }
        if (settingsOpen) {
            item(key = "settings") { SettingsSheet(onSettingsShortcut) }
        }
        if (missingPermissions.isNotEmpty()) {
            item(key = "banner-permissions") { PermissionBanner(missingPermissions, onOpenPermissions) }
        }
        if (nowPlaying != null) {
            item(key = "now-playing") { NowPlayingCard(nowPlaying) }
        }
        items(live, key = { "live-" + it.item.key }) { ui -> LiveCard(ui) }
        if (quickActions.isNotEmpty()) {
            item(key = "quick-actions") { QuickActionsGrid(actions = quickActions, onGrantPermission = onGrantPermission) }
        }
        if (whatsAppContacts.isNotEmpty()) {
            item(key = "contacts") { ContactsStrip(contacts = whatsAppContacts) }
        }
        if (timeline.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "Henüz geçmiş yok — izinler verildikçe ve bildirimler geldikçe burada birikecek.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AndoTextSecondary,
                    modifier = Modifier.padding(top = 8.dp, start = 6.dp),
                )
            }
        } else {
            items(timeline, key = { it.key }) { entry ->
                EntryCard(entry, onRequestMic = { onGrantPermission(Manifest.permission.RECORD_AUDIO) })
            }
        }
        item(key = "version") {
            Text(
                text = versionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = AndoTextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onCheckUpdate() }.padding(vertical = 10.dp),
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

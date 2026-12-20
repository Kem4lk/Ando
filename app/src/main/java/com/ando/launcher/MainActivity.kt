@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.ando.launcher

import com.ando.launcher.ui.backdropSource
import com.ando.launcher.ui.drawWallpaper
import com.ando.launcher.ui.drawPageVeil
import com.ando.launcher.ui.MinimizedLive
import com.ando.launcher.ui.theme.AndoCard
import androidx.compose.runtime.mutableStateListOf
import com.ando.launcher.data.DismissStore
import com.ando.launcher.ui.SwipeAway
import androidx.compose.runtime.State
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.produceState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.ando.launcher.data.SearchHit
import com.ando.launcher.data.SearchKind
import com.ando.launcher.data.UniversalSearch
import com.ando.launcher.data.foldForSearch
import com.ando.launcher.data.searchTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.withContext
import android.Manifest
import android.app.SearchManager
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.sp
import com.ando.launcher.ui.theme.Manrope
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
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
import com.ando.launcher.data.PERM_PHOTOS
import com.ando.launcher.data.SCREEN_READER_ACCESS
import com.ando.launcher.notifications.AiChatStore
import com.ando.launcher.data.PERM_SMS
import com.ando.launcher.data.RealContentRepository
import com.ando.launcher.data.USAGE_ACCESS
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.PermissionItem
import com.ando.launcher.model.QuickAction
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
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
import com.ando.launcher.widgets.WidgetStore
import com.ando.launcher.widgets.WidgetsPage
import com.ando.launcher.ui.SettingsSheet
import com.ando.launcher.ui.SettingsShortcut
import com.ando.launcher.ui.TopBar
import com.ando.launcher.ui.tuck
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import com.ando.launcher.ui.theme.AndoTheme
import com.ando.launcher.update.Updater

/** Permission-centre rows that universal search reads from. */
private val SEARCH_PERMISSION_IDS = setOf(
    NOTIFICATION_ACCESS, MANAGE_STORAGE_ACCESS, PERM_SMS, PERM_PHOTOS,
    android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.READ_CALL_LOG,
)

/**
 * Computes [compute] off the main thread whenever [keys] change, keeping the previous result
 * on screen meanwhile. Reading SMS, the call log, photos and every app icon on the main thread
 * held back the first frame when coming home, which showed as a long black screen.
 */
@Composable
private fun <T> inBackground(initial: T, vararg keys: Any?, compute: () -> T): State<T> =
    produceState(initial, *keys) {
        value = withContext(Dispatchers.IO) { runCatching(compute).getOrDefault(value) }
    }

private const val REQUEST_WIDGET_CONFIGURE = 0x5741
private const val SHOW_CONTACTS = false

class MainActivity : ComponentActivity() {
    companion object {
        /** Opens the settings page right away (the top edge pulled down in any app). */
        const val EXTRA_OPEN_SETTINGS = "ando_open_settings"
    }


    private lateinit var repository: RealContentRepository
    private lateinit var allAppsRepository: AllAppsRepository
    private lateinit var universalSearch: UniversalSearch
    private val refreshTick = mutableStateOf(0)
    private val permissionCenterOpen = mutableStateOf(false)
    private val drawerOpenState = mutableStateOf(false)
    /** Set by the home gesture so the search screen closes without its exit animation. */
    private val closeInstantly = mutableStateOf(false)
    private val settingsOpenState = mutableStateOf(false)
    private val widgetsOpenState = mutableStateOf(false)

    // ---- widgets: Ando hosts the phone's own app widgets on its widget page ----
    private lateinit var widgetHost: android.appwidget.AppWidgetHost
    private var pendingWidgetId = -1

    /** Android's "allow Ando to place widgets" prompt, asked the first time. */
    private val widgetBindLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) configureOrPlaceWidget() else discardPendingWidget()
        }

    /** A widget's own setup screen (pick a city, an account, ...), if it has one. */
    private val widgetConfigureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) placePendingWidget() else discardPendingWidget()
        }

    private fun addWidget(info: android.appwidget.AppWidgetProviderInfo) {
        val id = widgetHost.allocateAppWidgetId()
        pendingWidgetId = id
        val manager = android.appwidget.AppWidgetManager.getInstance(this)
        if (manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureOrPlaceWidget()
        } else {
            val ask = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            if (runCatching { widgetBindLauncher.launch(ask) }.isFailure) discardPendingWidget()
        }
    }

    private fun configureOrPlaceWidget() {
        val id = pendingWidgetId
        val info = android.appwidget.AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        val configure = info?.configure
        val optional = Build.VERSION.SDK_INT >= 31 &&
            (info?.widgetFeatures ?: 0) and android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (configure == null || optional) {
            placePendingWidget()
            return
        }
        val setup = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .setComponent(configure)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        val launched = runCatching { widgetConfigureLauncher.launch(setup) }.isSuccess
        // A setup screen Ando may not open directly: the system opens it on Ando's behalf.
        if (!launched) {
            val viaHost = runCatching { widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, REQUEST_WIDGET_CONFIGURE, null) }.isSuccess
            if (!viaHost) placePendingWidget()
        }
    }

    @Deprecated("Only for the widget setup screens the system opens for Ando.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_WIDGET_CONFIGURE) {
            if (resultCode == RESULT_OK) placePendingWidget() else discardPendingWidget()
        }
    }

    private fun placePendingWidget() {
        if (pendingWidgetId != -1) WidgetStore.add(applicationContext, pendingWidgetId)
        pendingWidgetId = -1
    }

    private fun discardPendingWidget() {
        if (pendingWidgetId != -1) runCatching { widgetHost.deleteAppWidgetId(pendingWidgetId) }
        pendingWidgetId = -1
    }

    /** Permission ids still to walk through in "grant all in order" mode. */
    private var grantQueue: MutableList<String>? = null
    private var awaitingSettings = false
    // A special access asked for from Settings, to see on return whether Android blocked it.
    private var askedSpecial: String? = null
    // Set when Android's "restricted settings" kept that access from being turned on.
    private val restrictedHint = mutableStateOf<String?>(null)
    // The access to open again once back from the app info page with the restriction lifted.
    private var liftingFor: String? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            refreshTick.value++
            // Android stops showing the dialog after repeated denials; the app-info page is the way back.
            val blocked = result.isNotEmpty() && result.values.none { it } &&
                result.keys.none { shouldShowRequestPermissionRationale(it) }
            if (grantQueue == null && blocked && permissionCenterOpen.value) openAppInfo()
            advanceGrantQueue()
        }

    /** Asks for the screen's highest refresh rate (90/120 Hz) at full resolution, so scrolling and animations run at it. */
    private fun useFastestRefreshRate() = runCatching {
        @Suppress("DEPRECATION")
        val screen = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return@runCatching
        val current = screen.mode
        val best = screen.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return@runCatching
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        hideStatusBar()
        useFastestRefreshRate()
        // The instant the status bar shows (a swipe from the top), it is hidden again.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { view, insets ->
            if (barsOff(insets)) view.post { hideStatusBar() }
            androidx.core.view.ViewCompat.onApplyWindowInsets(view, insets)
        }
        // Returning home shows the home screen in place: no zoom or fade of its own.
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        com.ando.launcher.notifications.HomeSnapshot.attach(window)
        com.ando.launcher.ui.LaunchMotion.attach(this)
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true) settingsOpenState.value = true
        // Everything home opens grows out of the spot that was touched.
        val launching = com.ando.launcher.ui.LaunchMotion.wrap(applicationContext)
        repository = RealContentRepository(launching)
        allAppsRepository = AllAppsRepository(launching)
        universalSearch = UniversalSearch(launching, repository)
        NotificationStore.loadFromDisk(applicationContext)
        MediaHistoryStore.loadFromDisk(applicationContext)
        DismissStore.load(applicationContext)
        AiChatStore.load(applicationContext)
        com.ando.launcher.ui.ActionIconStyleStore.load(applicationContext)
        com.ando.launcher.ui.BarIconStyleStore.load(applicationContext)
        com.ando.launcher.ui.BarFrameStore.load(applicationContext)
        com.ando.launcher.ui.Wallpaper.load(applicationContext)
        com.ando.launcher.data.Privacy.load(applicationContext)
        com.ando.launcher.data.HomeFeed.load(applicationContext)
        com.ando.launcher.data.HomeLayout.load(applicationContext)
        com.ando.launcher.data.HomeCards.load(applicationContext)
        com.ando.launcher.data.StatusBarPref.load(applicationContext)
        com.ando.launcher.ui.DockShared.load(applicationContext)
        com.ando.launcher.ui.theme.ThemeStore.load(applicationContext)
        com.ando.launcher.ui.BottomIconStyleStore.load(applicationContext)
        com.ando.launcher.notifications.StripStyle.load(applicationContext)
        com.ando.launcher.lock.LockScreenSettings.load(applicationContext)
        com.ando.launcher.notifications.ShadeBlock.load(applicationContext)
        com.ando.launcher.notifications.ChatSentStore.load(applicationContext)
        com.ando.launcher.notifications.WebVisitStore.load(applicationContext)
        widgetHost = android.appwidget.AppWidgetHost(applicationContext, WidgetStore.HOST_ID)
        WidgetStore.load(applicationContext)

        setContent {
            AndoTheme {
                // The window behind the screens follows the chosen theme too.
                val darkNow = com.ando.launcher.ui.theme.AndoPalette.dark
                androidx.compose.runtime.LaunchedEffect(darkNow) {
                    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(AndoBackground.toArgb()))
                }
                val tick by refreshTick
                // A moving gradient behind home drifts on while home is in front.
                com.ando.launcher.ui.WallpaperClock()
                val notificationSnapshot by NotificationStore.byPackage.collectAsState()
                val mediaSnapshot by MediaHistoryStore.byPackage.collectAsState()
                val liveSnapshot by LiveStore.items.collectAsState()
                val nowPlayingAll by NowPlayingStore.current.collectAsState()
                // A video playing in a picture-in-picture window is already on screen: no live card for it.
                val pipPackage by com.ando.launcher.notifications.PipWatch.pkg.collectAsState()
                val nowPlaying = nowPlayingAll?.takeIf { it.packageName != pipPackage }
                // Live cards swiped away stay hidden while that notification (or that track) lasts.
                val dismissState by DismissStore.state.collectAsState()
                val hiddenLive = dismissState.live
                var liveReports by remember { mutableStateOf(0) }
                LaunchedEffect(liveSnapshot) {
                    // Skip the empty list shown before the listener has reported anything.
                    if (liveSnapshot.isNotEmpty() || liveReports++ > 0) {
                        DismissStore.pruneLive(applicationContext, liveSnapshot.map { it.key }.toSet())
                    }
                }

                val aiChatSnapshot by AiChatStore.byPackage.collectAsState()
                val sentSnapshot by com.ando.launcher.notifications.ChatSentStore.byPackage.collectAsState()
                val webSnapshot by com.ando.launcher.notifications.WebVisitStore.visits.collectAsState()
                val weatherVersion by com.ando.launcher.data.WeatherStore.version.collectAsState()
                // Page titles and favicons arriving from the web.
                val pageInfoVersion by com.ando.launcher.data.PageInfoStore.version.collectAsState()
                // An app or a kind of notification quieted from a card's menu.
                val notificationPrefsVersion by com.ando.launcher.notifications.NotificationPrefs.version.collectAsState()
                val timelineAll by inBackground<List<TimelineEntry>?>(null, tick, notificationSnapshot, mediaSnapshot, aiChatSnapshot, sentSnapshot, webSnapshot, weatherVersion, pageInfoVersion, notificationPrefsVersion) { repository.buildTimeline() }
                val dismissed by DismissStore.state.collectAsState()
                // Home shows only what waits for you (unless "Her şeyi göster" is on); an AI still
                // writing its answer stays too, as the live story of what you asked.
                val onlyWaiting = com.ando.launcher.data.HomeFeed.onlyWaiting.value
                // The apps and kinds of card chosen for home (Ayarlar → Ana ekran → Kartlar), learnt as they come.
                val cardsVersion = com.ando.launcher.data.HomeCards.version.value
                LaunchedEffect(timelineAll) { timelineAll?.let { com.ando.launcher.data.HomeCards.note(applicationContext, it) } }
                val timeline = remember(timelineAll, dismissed, onlyWaiting, cardsVersion) {
                    // The apps you opened in the last six hours stay too, each as a card to go back by,
                    // and so do the pages you opened in Chrome.
                    // Your conversations with the AI apps (Claude, ChatGPT, Gemini) from the last six
                    // hours stay too, each of them: work in progress and answers to pick up. Where
                    // no conversation is known (the Play version has no screen reading), the app's
                    // latest session from usage access stands in.
                    val all = timelineAll.orEmpty()
                    val since = System.currentTimeMillis() - 6 * 60 * 60_000L
                    val recentAi = all.filter { it.timestampMillis >= since }
                    val chats = recentAi.filter { it.content is com.ando.launcher.model.EntryContent.AiConversation }
                    val lastAi = chats.map { it.key }.toSet() + recentAi
                        .filter { e -> e.content is com.ando.launcher.model.EntryContent.AiUsage && chats.none { it.appName == e.appName } }
                        .groupBy { it.appName }
                        .mapNotNull { (_, list) -> list.maxByOrNull { it.timestampMillis }?.key }
                    com.ando.launcher.model.groupMedia(
                        all
                            .filterNot { DismissStore.isHidden(dismissed, it) }
                            .filter {
                                val usual = !onlyWaiting || it.waiting || it.key in lastAi ||
                                    ((it.key.startsWith("opened-") || it.key.startsWith("webvisit-")) && it.timestampMillis >= since) ||
                                    (it.content as? com.ando.launcher.model.EntryContent.AiConversation)?.live == true
                                // An app or a kind switched off stays out; a history kind switched on shows its last hours.
                                com.ando.launcher.data.HomeCards.shows(it, usual, it.timestampMillis >= since)
                            },
                    )
                }
                val quickActions by inBackground(emptyList(), tick) { repository.buildQuickActions() }
                val lastAi by inBackground<Triple<String, String, androidx.compose.ui.graphics.ImageBitmap?>?>(null, tick, aiChatSnapshot) { repository.lastAiApp() }
                val whatsApp by inBackground<Triple<String, String, androidx.compose.ui.graphics.ImageBitmap?>?>(null, tick) { repository.whatsAppApp() }
                val whatsAppContacts by inBackground(emptyList(), tick, notificationSnapshot, sentSnapshot) { repository.buildWhatsAppContacts() }
                // Two or three things to do next, shown while home has no cards.
                val suggestions by inBackground(emptyList<com.ando.launcher.model.Suggestion>(), tick, timelineAll, whatsAppContacts, dismissed, cardsVersion) {
                    repository.suggestions(timelineAll.orEmpty().filterNot { DismissStore.isHidden(dismissed, it) }, whatsAppContacts)
                }
                val permissions by inBackground(emptyList(), tick, notificationSnapshot) { repository.buildPermissionItems() }
                // Screen reading switched on but stopped by the phone: home says so, as nothing else would.
                val readerStalled by inBackground(false, tick) { repository.screenReaderStalled() }
                // Home stays in the foreground for hours; keep looking while it is on screen.
                LaunchedEffect(Unit) {
                    while (true) {
                        Updater.check(applicationContext)
                        delay(5 * 60_000L)
                    }
                }
                val allApps by inBackground(emptyList(), tick) { allAppsRepository.loadAll() }
                val liveAll = remember(liveSnapshot, pipPackage) {
                    liveSnapshot.filterNot { it.packageName == pipPackage }.map { item ->
                        val (name, icon) = repository.appIdentity(item.packageName)
                        LiveUi(item, name, icon, repository.accentFor(item.packageName) ?: Color(0xFF3B5BDB))
                    }
                }
                val nowPlayingAllUi = remember(nowPlaying) {
                    nowPlaying?.let { playing ->
                        val (name, icon) = repository.appIdentity(playing.packageName)
                        NowPlayingUi(playing, name, icon, repository.accentFor(playing.packageName) ?: Color(0xFF7B5CFA)) {
                            repository.launchApp(playing.packageName)
                        }
                    }
                }
                // What goes on now and what plays are kinds of card too (Ayarlar → Ana ekran → Kartlar).
                LaunchedEffect(liveAll, nowPlayingAllUi) {
                    liveAll.forEach { com.ando.launcher.data.HomeCards.noteLive(applicationContext, it.appName, "ongoing", it.icon, it.accent) }
                    nowPlayingAllUi?.let { com.ando.launcher.data.HomeCards.noteLive(applicationContext, it.appName, "playing", it.icon, it.accent) }
                }
                val live = remember(liveAll, cardsVersion) { liveAll.filter { com.ando.launcher.data.HomeCards.showsLive(it.appName, "ongoing") } }
                val nowPlayingUi = remember(nowPlayingAllUi, cardsVersion) {
                    nowPlayingAllUi?.takeIf { com.ando.launcher.data.HomeCards.showsLive(it.appName, "playing") }
                }

                var drawerOpen by drawerOpenState
                LaunchedEffect(drawerOpen) { if (drawerOpen) closeInstantly.value = false }
                var drawerFromTop by remember { mutableStateOf(false) }
                var settingsOpen by settingsOpenState
                var permissionsOpen by permissionCenterOpen
                var widgetsOpen by widgetsOpenState
                // The widget page follows the finger: 0 is off to the left, 1 is fully in.
                val widgetsProgress = remember { androidx.compose.animation.core.Animatable(0f) }
                var widgetsDragging by remember { mutableStateOf(false) }
                val widgetsScope = androidx.compose.runtime.rememberCoroutineScope()
                val screenWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
                    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx()
                }
                LaunchedEffect(widgetsOpen, widgetsDragging) {
                    if (widgetsDragging) return@LaunchedEffect
                    if (!widgetsOpen && closeInstantly.value) {
                        widgetsProgress.snapTo(0f)
                    } else {
                        widgetsProgress.animateTo(
                            if (widgetsOpen) 1f else 0f,
                            androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f),
                        )
                    }
                }
                val onWidgetsDrag: (Float) -> Unit = { dx ->
                    widgetsDragging = true
                    widgetsScope.launch { widgetsProgress.snapTo((widgetsProgress.value + dx / screenWidthPx).coerceIn(0f, 1f)) }
                }
                val onWidgetsDragEnd: (Float) -> Unit = { velocity ->
                    // Let go past a third of the way, or flung: it opens; otherwise it slides back.
                    widgetsOpen = velocity > 900f || (velocity > -900f && widgetsProgress.value > 0.33f)
                    widgetsDragging = false
                }

                BackHandler(enabled = drawerOpen || settingsOpen || permissionsOpen || widgetsOpen) {
                    when {
                        permissionsOpen -> permissionsOpen = false
                        widgetsOpen -> widgetsOpen = false
                        drawerOpen -> drawerOpen = false
                        else -> settingsOpen = false
                    }
                }

                val shownNowPlaying = nowPlayingUi?.takeIf { "np|" + it.playing.packageName + "|" + it.playing.title !in hiddenLive }
                // The track on the live card is not repeated as a history card below it.
                // A working AI conversation swiped away becomes a round icon up top, like the track,
                // until it is done; then its card comes back (showing "Hazır").
                fun workingAi(e: TimelineEntry) = (e.content as? com.ando.launcher.model.EntryContent.AiConversation)?.live == true
                val minimizedAi = remember(timeline, hiddenLive) { timeline.filter { workingAi(it) && DismissStore.aiLiveKey(it) in hiddenLive } }
                LaunchedEffect(timelineAll, hiddenLive) {
                    val all = timelineAll ?: return@LaunchedEffect
                    hiddenLive.filter { it.startsWith(DismissStore.AI_LIVE) }
                        .filterNot { key -> all.any { workingAi(it) && DismissStore.aiLiveKey(it) == key } }
                        .forEach { DismissStore.restoreLive(applicationContext, it) }
                }
                // The song playing now is its live card, or its icon at the top once swiped away;
                // either way it is not repeated as a card in the feed.
                val shownTimeline = remember(timeline, nowPlayingUi, minimizedAi, live, hiddenLive) {
                    // An app with a live card showing has no ordinary card from the same stretch of
                    // time: the live card is that story. Not so once the live card was swiped away
                    // (then nothing of the app would be left), and never for an AI conversation:
                    // its card says which chat and how many tasks, which the app's "working" notice
                    // does not.
                    val shownLive = live.filterNot { it.item.key in hiddenLive }
                    val base = (timeline - minimizedAi.toSet()).filterNot { e ->
                        e.content !is com.ando.launcher.model.EntryContent.AiConversation &&
                            shownLive.any { l -> l.appName == e.appName && e.timestampMillis >= l.item.since - 30 * 60_000L }
                    }
                    val playing = nowPlayingUi?.playing ?: return@remember base
                    base.filterNot { e ->
                        val c = e.content as? com.ando.launcher.model.EntryContent.Track ?: return@filterNot false
                        c.title.equals(playing.title, ignoreCase = true) && (c.artist.isBlank() || playing.artist.isBlank() || c.artist.equals(playing.artist, ignoreCase = true))
                    }
                }

                // Coming home: everything settles in from a touch smaller and lower, on a soft spring.
                // Opening an app: home sinks back a little as the app grows over it.
                val arrivals by com.ando.launcher.ui.LaunchMotion.arrivals
                val homeEnter = remember { androidx.compose.animation.core.Animatable(1f) }
                LaunchedEffect(arrivals) {
                    if (arrivals > 0) {
                        homeEnter.snapTo(0f)
                        homeEnter.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 260f))
                    }
                }
                val leavingHome by com.ando.launcher.ui.LaunchMotion.leaving
                LaunchedEffect(leavingHome) {
                    // Something that never covers home (a little dialog) must not leave it sunk.
                    if (leavingHome) {
                        kotlinx.coroutines.delay(2000)
                        com.ando.launcher.ui.LaunchMotion.leaving.value = false
                    }
                }
                val sink by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (leavingHome) 1f else 0f,
                    animationSpec = androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "sink",
                )
                val riseBy = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AndoBackground)
                        .graphicsLayer {
                            val e = homeEnter.value
                            val scale = (0.92f + 0.08f * e) * (1f - 0.06f * sink)
                            scaleX = scale
                            scaleY = scale
                            translationY = (1f - e) * riseBy
                            alpha = (0.35f + 0.65f * e.coerceIn(0f, 1f)) * (1f - 0.3f * sink)
                        },
                ) {
                    com.ando.launcher.ui.FilesAppPicker()
                    LauncherScreen(
                        timeline = shownTimeline,
                        loading = timelineAll == null,
                        live = live.filterNot { it.item.key in hiddenLive },
                        nowPlaying = shownNowPlaying,
                        onHideLive = { key -> DismissStore.hideLive(applicationContext, key) },
                        minimized = live.filter { it.item.key in hiddenLive }.map {
                            val (steps, step, fraction) = com.ando.launcher.ui.liveProgress(it.item.progress, it.item.progressMax, it.item.title, it.item.text)
                            MinimizedLive(it.item.key, it.icon, it.accent, it.appName, steps, step, fraction)
                        } +
                            listOfNotNull(
                                nowPlayingUi?.let { np ->
                                    val key = "np|" + np.playing.packageName + "|" + np.playing.title
                                    if (key in hiddenLive) MinimizedLive(key, np.playing.art ?: np.icon, np.accent, np.playing.title) else null
                                },
                            ) +
                            minimizedAi.map { e ->
                                val title = (e.content as com.ando.launcher.model.EntryContent.AiConversation).title
                                MinimizedLive(DismissStore.aiLiveKey(e), e.appIconBitmap, e.accent, title)
                            },
                        onRestoreLive = { key -> DismissStore.restoreLive(applicationContext, key) },
                        quickActions = quickActions,
                        lastAi = lastAi,
                        whatsApp = whatsApp,
                        onOpenApp = { pkg -> repository.launchApp(pkg) },
                        onAskAi = { pkg, text -> repository.askAiNewChat(pkg, text) },
                        onVoiceCommand = { text -> repository.runVoiceCommand(text) },
                        whatsAppContacts = whatsAppContacts,
                        suggestions = suggestions,
                        missingPermissions = permissions.filterNot { it.granted },
                        readerStalled = readerStalled,
                        settingsOpen = settingsOpen,
                        onToggleSettings = { settingsOpen = !settingsOpen },
                        onSettingsShortcut = { shortcut ->
                            openSettings(shortcut)
                        },
                        onOpenPermissions = { permissionsOpen = true },
                        onDismiss = { entry ->
                            if (workingAi(entry)) {
                                DismissStore.hideLive(applicationContext, DismissStore.aiLiveKey(entry))
                            } else {
                                DismissStore.dismiss(applicationContext, entry)
                            }
                        },
                        onOpenWidgets = { widgetsOpen = true },
                        onWidgetsDrag = onWidgetsDrag,
                        onWidgetsDragEnd = onWidgetsDragEnd,
                        onPullDown = {
                            drawerFromTop = true
                            drawerOpen = true
                        },
                        onGrantPermission = { permission -> requestPermission(permission) },
                    )


                    // Edge-swipe zone: drag left from the right edge to reveal the all-apps drawer.
                    if (!drawerOpen && !permissionsOpen) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(24.dp)
                                .pointerInput(Unit) {
                                    var totalDrag = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { totalDrag = 0f },
                                        onHorizontalDrag = { change, dragAmount ->
                                            totalDrag += dragAmount
                                            if (totalDrag < -80f) {
                                                drawerFromTop = false
                                                drawerOpen = true
                                            }
                                            change.consume()
                                        },
                                    )
                                },
                        )
                    }

                    // Settings (the pencil): a page of its own over the whole screen, opening out of
                    // the top right corner where the pencil sits.
                    AnimatedVisibility(
                        visible = settingsOpen,
                        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) +
                            androidx.compose.animation.scaleIn(
                                androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f),
                                initialScale = 0.9f,
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.92f, 0.03f),
                            ),
                        exit = if (closeInstantly.value) {
                            androidx.compose.animation.ExitTransition.None
                        } else {
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)) +
                                androidx.compose.animation.scaleOut(
                                    androidx.compose.animation.core.tween(170),
                                    targetScale = 0.92f,
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.92f, 0.03f),
                                )
                        },
                    ) {
                        SettingsPage(onOpen = { shortcut -> openSettings(shortcut) }, onClose = { settingsOpen = false }, onOpenPermissions = { permissionsOpen = true })
                    }

                    // And from the left edge, dragged right: the widget page.
                    if (!drawerOpen && !permissionsOpen && !widgetsOpen) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(24.dp)
                                .pointerInput(Unit) {
                                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                                    detectHorizontalDragGestures(
                                        onDragStart = { tracker.resetTracking() },
                                        onDragEnd = { onWidgetsDragEnd(tracker.calculateVelocity().x) },
                                        onDragCancel = { onWidgetsDragEnd(0f) },
                                        onHorizontalDrag = { change, dragAmount ->
                                            tracker.addPosition(change.uptimeMillis, change.position)
                                            onWidgetsDrag(dragAmount)
                                            change.consume()
                                        },
                                    )
                                },
                        )
                    }

                    // The search screen rises 20dp while fading in, rather than dropping in from the top.
                    val riseOffset = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.roundToPx() }
                    AnimatedVisibility(
                        visible = drawerOpen,
                        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                            slideInVertically(androidx.compose.animation.core.tween(220)) { riseOffset },
                        exit = if (closeInstantly.value) {
                            androidx.compose.animation.ExitTransition.None
                        } else {
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) +
                                slideOutVertically(androidx.compose.animation.core.tween(160)) { riseOffset }
                        },
                    ) {
                        AllAppsDrawer(
                            apps = allApps,
                            search = universalSearch,
                            focusSearch = drawerFromTop,
                            missingSources = permissions.filter { !it.granted && it.id in SEARCH_PERMISSION_IDS }.map { it.title },
                            onOpenPermissions = {
                                drawerOpen = false
                                permissionsOpen = true
                            },
                            onWebSearch = { query ->
                                repository.webSearch(query)
                                drawerOpen = false
                            },
                            onLaunch = { app ->
                                allAppsRepository.launch(app)
                                drawerOpen = false
                            },
                            onAskAi = { pkg, text ->
                                repository.askAiNewChat(pkg, text)
                                drawerOpen = false
                            },
                            onClose = { drawerOpen = false },
                        )
                    }

                    // The widget page comes in from the left, as far as the finger has pulled it.
                    if (widgetsProgress.value > 0f) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationX = -(1f - widgetsProgress.value) * size.width },
                        ) {
                            WidgetsPage(host = widgetHost, onAdd = { info -> addWidget(info) }, onClose = { widgetsOpen = false })
                        }
                    }

                    AnimatedVisibility(
                        visible = permissionsOpen,
                        enter = slideInVertically(initialOffsetY = { it }),
                        exit = slideOutVertically(targetOffsetY = { it }),
                    ) {
                        PermissionCenter(
                            items = permissions,
                            notificationAccessMissing = permissions.any { (it.id == NOTIFICATION_ACCESS || it.id == SCREEN_READER_ACCESS) && !it.granted },
                            onGrant = { id -> requestPermission(id) },
                            onGrantAll = { startGrantQueue() },
                            onOpenAppInfo = { openAppInfo() },
                            onClose = { permissionsOpen = false },
                        )
                    }
                    // Android blocked the access because Ando was installed from a file: show the way round.
                    restrictedHint.value?.let { blocked ->
                        com.ando.launcher.ui.RestrictedSettingsHelp(
                            what = if (blocked == SCREEN_READER_ACCESS) "Erişilebilirlik" else "Bildirim erişimi",
                            onOpenAppInfo = { restrictedHint.value = null; liftingFor = blocked; openAppInfo() },
                            onDismiss = { restrictedHint.value = null },
                        )
                    }
                }
            }
        }
    }

    /** Whether the bars are not as they should be: the home bar showing, or the status bar not as set. */
    private fun barsOff(insets: WindowInsetsCompat): Boolean =
        insets.isVisible(WindowInsetsCompat.Type.navigationBars()) ||
            insets.isVisible(WindowInsetsCompat.Type.statusBars()) != com.ando.launcher.data.StatusBarPref.systemShown

    /**
     * Ando's own screens never show the home bar; the status bar shows when set to (Ayarlar →
     * Durum çubuğu, on by default), with its icons dark or light to read on home. The camera
     * cutout keeps its gap.
     */
    private fun hideStatusBar() {
        if (com.ando.launcher.data.StatusBarPref.systemShown) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.navigationBars())
                show(WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = !com.ando.launcher.ui.theme.AndoPalette.dark
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            }
            if (Build.VERSION.SDK_INT >= 29) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            return
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // Both bars are hidden, the home bar (gesture handle) too. A swipe up from the bottom
            // edge can still bring them out for a moment; the listener below puts them away again.
            hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            // A swipe down from the top always brings the status bar out (no app can stop that).
            // In this mode Ando is told the moment it appears, and puts it straight away again
            // (below), instead of it lingering for seconds as a "peek".
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
    }

    /**
     * The bars can come back on their own (after a dialog, the keyboard, another app's window, a
     * peek that did not go away): while Ando is showing, a look every two seconds hides them again.
     */
    private val barsWatch = object : Runnable {
        override fun run() {
            val insets = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)
            if (insets != null && barsOff(insets)) {
                hideStatusBar()
            } else if (com.ando.launcher.data.StatusBarPref.systemShown) {
                // The status bar's icons follow home's light or dark look as it changes.
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !com.ando.launcher.ui.theme.AndoPalette.dark
            }
            window.decorView.postDelayed(this, 1000)
        }
    }

    override fun onPause() {
        window.decorView.removeCallbacks(barsWatch)
        super.onPause()
    }

    /** The home gesture while Ando is already showing: back to the plain home feed. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pulled down from the top edge in any app: our own settings page, not the phone's shade.
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
            closeInstantly.value = false
            drawerOpenState.value = false
            widgetsOpenState.value = false
            settingsOpenState.value = true
            return
        }
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
            // Panels left open vanish at once instead of animating out over the home screen.
            closeInstantly.value = true
            drawerOpenState.value = false
            settingsOpenState.value = false
            permissionCenterOpen.value = false
            widgetsOpenState.value = false
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN || ev.actionMasked == android.view.MotionEvent.ACTION_UP) {
            com.ando.launcher.ui.LaunchMotion.touch(ev.rawX, ev.rawY)
        }
        return super.dispatchTouchEvent(ev)
    }

    /** Home's own startActivity (settings pages, web search...) grows out of the touch too. */
    override fun startActivity(intent: Intent, options: Bundle?) {
        val grown = options ?: com.ando.launcher.ui.LaunchMotion.options()?.toBundle()
        val focused = hasWindowFocus()
        super.startActivity(intent, grown)
        if (focused) com.ando.launcher.ui.LaunchMotion.leaving.value = true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideStatusBar()
    }

    /** A newly installed (or removed) app shows up in search right away. */
    private val packageReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            refreshTick.value++
        }
    }

    override fun onStart() {
        super.onStart()
        // The status bar cover turns home's colour while the last app's bar is still on its way out,
        // then steps aside: home has no status bar of its own.
        com.ando.launcher.notifications.StatusBarMask.setLauncherInFront(true, com.ando.launcher.ui.theme.AndoBackground.toArgb())
        hideStatusBar()
        // Coming back from an app, home springs in; the screen turning on behind the lock screen is
        // no arrival: home just stands there, so the lock screen fades into it without anything moving.
        val locked = runCatching { (getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked }.getOrDefault(false)
        if (locked) com.ando.launcher.ui.LaunchMotion.gone() else com.ando.launcher.ui.LaunchMotion.arrived()
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        runCatching { registerReceiver(packageReceiver, filter) }
        runCatching { widgetHost.startListening() }
    }

    override fun onStop() {
        com.ando.launcher.ui.LaunchMotion.gone()
        com.ando.launcher.notifications.StatusBarMask.setLauncherInFront(false)
        runCatching { unregisterReceiver(packageReceiver) }
        runCatching { widgetHost.stopListening() }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        com.ando.launcher.ui.theme.ThemeStore.refresh(applicationContext)
        com.ando.launcher.ui.LaunchMotion.gone()
        hideStatusBar()
        window.decorView.removeCallbacks(barsWatch)
        window.decorView.postDelayed(barsWatch, 2000)
        // Catches permissions or special accesses toggled from Settings while we were away.
        refreshTick.value++
        Updater.check(applicationContext)
        // The wallpaper behind the home gesture matches the home screen (and follows its theme).
        val themed = this
        Thread { com.ando.launcher.data.WallpaperSync.apply(themed) }.start()
        liftingFor?.let { id ->
            liftingFor = null
            if (!isGranted(id)) {
                if (restrictedBySystem()) restrictedHint.value = id else requestPermission(id)
            }
        }
        askedSpecial?.let { id ->
            askedSpecial = null
            if (!isGranted(id) && restrictedBySystem()) {
                grantQueue = null
                awaitingSettings = false
                restrictedHint.value = id
            }
        }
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
            SCREEN_READER_ACCESS -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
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
            if (id == NOTIFICATION_ACCESS || id == SCREEN_READER_ACCESS) askedSpecial = id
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

    /**
     * Android 13+ keeps notification access and accessibility from apps installed from a file
     * ("restricted settings") until the user allows them from the app's info page. Apps from the
     * Play Store are never held back this way.
     */
    private fun restrictedBySystem(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val installer = runCatching { packageManager.getInstallSourceInfo(packageName).installingPackageName }.getOrNull()
        if (installer == "com.android.vending") return false
        val mode = runCatching {
            getSystemService(android.app.AppOpsManager::class.java)
                .unsafeCheckOpNoThrow("android:access_restricted_settings", applicationInfo.uid, packageName)
        }.getOrNull()
        return mode != android.app.AppOpsManager.MODE_ALLOWED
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
            SettingsShortcut.ROTATION_LOCK -> emptyList()
            SettingsShortcut.ALL -> emptyList()
        } + Settings.ACTION_SETTINGS
        candidates.any { action -> runCatching { startActivity(Intent(action)) }.isSuccess }
    }
}

@Composable
fun LauncherScreen(
    timeline: List<TimelineEntry>,
    loading: Boolean,
    live: List<LiveUi>,
    nowPlaying: NowPlayingUi?,
    onHideLive: (String) -> Unit,
    minimized: List<MinimizedLive>,
    onRestoreLive: (String) -> Unit,
    quickActions: List<QuickAction>,
    lastAi: Triple<String, String, androidx.compose.ui.graphics.ImageBitmap?>?,
    whatsApp: Triple<String, String, androidx.compose.ui.graphics.ImageBitmap?>?,
    onOpenApp: (String) -> Unit,
    onAskAi: (String, String) -> Unit,
    onVoiceCommand: (String) -> String,
    whatsAppContacts: List<ContactAvatar>,
    suggestions: List<com.ando.launcher.model.Suggestion> = emptyList(),
    missingPermissions: List<PermissionItem>,
    readerStalled: Boolean,
    settingsOpen: Boolean,
    onToggleSettings: () -> Unit,
    onSettingsShortcut: (SettingsShortcut) -> Unit,
    onOpenPermissions: () -> Unit,
    onPullDown: () -> Unit,
    onDismiss: (TimelineEntry) -> Unit,
    onOpenWidgets: () -> Unit,
    /** The finger pulling the widget page in: px moved; then the release velocity (px/s). */
    onWidgetsDrag: (Float) -> Unit = {},
    onWidgetsDragEnd: (Float) -> Unit = {},
    onGrantPermission: (String) -> Unit,
) {
    // The see-through navigation bar is not counted: the buttons keep the place they had when it
    // was hidden (only the thin gesture line, if the phone shows it, sits under them).
    val bars = WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues()
    // Pulling down while already at the top of the feed opens search + all apps. The finger is
    // watched directly (before the list sees it), so this does not depend on how the list
    // reports overscroll.
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    val currentOnPullDown by rememberUpdatedState(onPullDown)
    val currentOnOpenWidgets by rememberUpdatedState(onOpenWidgets)
    val feed: List<Any> = remember(timeline, live, nowPlaying) {
        val rows = ArrayList<Pair<Long, Any>>()
        timeline.forEach { rows += it.timestampMillis to it }
        live.forEach { rows += it.item.postTime to it }
        nowPlaying?.let { rows += Long.MAX_VALUE to it }
        // App cards that are only a name and a time share a row, up to three, when nothing else
        // comes between them; web pages that follow one another go two to a row.
        val out = ArrayList<Any>()
        var run = ArrayList<TimelineEntry>()
        var runWeb = false
        fun flush() {
            if (run.size == 1) out += run[0] else if (run.size > 1) out += CompactRow(run, runWeb)
            run = ArrayList()
        }
        rows.sortedByDescending { it.first }.forEach { (_, row) ->
            val web = row is TimelineEntry && com.ando.launcher.ui.isWebEntry(row)
            if (row is TimelineEntry && (web || com.ando.launcher.ui.isCompactEntry(row))) {
                if (run.isNotEmpty() && runWeb != web) flush()
                runWeb = web
                run += row
                if (run.size == (if (web) 2 else 3)) flush()
            } else {
                flush()
                out += row
            }
        }
        flush()
        out
    }
    val currentOnWidgetsDrag by rememberUpdatedState(onWidgetsDrag)
    val currentOnWidgetsDragEnd by rememberUpdatedState(onWidgetsDragEnd)
    val slop = with(LocalDensity.current) { 18.dp.toPx() }
    val listState = rememberLazyListState()
    // The settings sheet opens at the top of the feed; the list keeps its place on the first card,
    // so without this the sheet would open out of sight above it.
    androidx.compose.runtime.LaunchedEffect(settingsOpen) { if (settingsOpen) listState.scrollToItem(0) }
    // The browser and the phone sit at the ends of the bottom row; the rest stay up top in one row.
    val browserAction = quickActions.firstOrNull { it.id == "web" }
    val phoneAction = quickActions.firstOrNull { it.id == "phone_dial" }
    // The top bar has two rows of five, centred. First: widgets, camera, gallery, settings, the clock
    // (messages live in the dock). Second: music, files, the authenticator, notes and the Play Store.
    val barActions = remember(quickActions) {
        listOf("camera", "gallery").mapNotNull { id -> quickActions.firstOrNull { it.id == id } }
    }
    val barEndActions = remember(quickActions) {
        listOf("music", "files_browse", "authenticator", "notes", "play_store").mapNotNull { id -> quickActions.firstOrNull { it.id == id } }
    }
    // Haritalar, takvim, e-posta, video, banka, sosyal medya: each shows the app of that kind used last.
    val context = androidx.compose.ui.platform.LocalContext.current
    remember { com.ando.launcher.data.CategoryOrder.load(context.applicationContext) }
    val categoryOrder = com.ando.launcher.data.CategoryOrder.order.value
    val topActions = remember(quickActions, categoryOrder) { categoryOrder.mapNotNull { id -> quickActions.firstOrNull { it.id == id } } }
    val pullModifier = Modifier
        .pointerInput(threshold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // A swipe to the right anywhere on the feed pulls the widget page in from the left,
            // following the finger (to the left, cards swipe away). Pulling down opens nothing.
            var following = false
            var lastX = down.position.x
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    if (following) currentOnWidgetsDragEnd(0f)
                    break
                }
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    if (following) currentOnWidgetsDragEnd(tracker.calculateVelocity().x)
                    break
                }
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (!following && dx > slop && dx > 2 * kotlin.math.abs(dy)) {
                    following = true
                    lastX = down.position.x + slop
                }
                if (following) {
                    currentOnWidgetsDrag(change.position.x - lastX)
                    lastX = change.position.x
                    change.consume()
                }
            }
        }
    }
    // The feed records itself so the glass button can bend it.
    val backdropLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val backdrop = remember(backdropLayer) { com.ando.launcher.ui.Backdrop(backdropLayer) }
    backdrop.tick = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
    // The top bar and the shortcut row stay put; only the feed scrolls.
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(110.dp) }
    // The status bar's height (hidden here, so read as if shown), for the strip on home.
    val homeStripBar = with(density) {
        WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp()
    }.let { if (it < 20.dp) 28.dp else it }
    // The top bar's two rows and the shortcut row tuck away while scrolling down the feed and come
    // back on the way up (or at the top). They follow a spring, so they settle with a little give.
    val appsReveal = remember { androidx.compose.animation.core.Animatable(1f) }
    // The three rows leave one after another, the lowest first, and come back from the top down.
    val rowReveal: (Int) -> Float = remember {
        { row: Int -> appsReveal.value.let { p -> if (p >= 1f) p else (p * 1.5f - 0.25f * row).coerceIn(0f, 1f) } }
    }
    var appsShown by remember { mutableStateOf(true) }
    val revealSlop = with(density) { 28.dp.toPx() }
    val revealConnection = remember(revealSlop) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var travel = 0f
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                val dy = available.y
                // A change of direction starts the count again, so a small wobble does nothing.
                if (dy != 0f && (dy > 0f) != (travel > 0f)) travel = 0f
                travel += dy
                if (travel < -revealSlop) appsShown = false
                if (travel > revealSlop) appsShown = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    val atTop by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40 } }
    androidx.compose.runtime.LaunchedEffect(appsShown, atTop, settingsOpen) {
        val show = appsShown || atTop || settingsOpen
        appsReveal.animateTo(
            if (show) 1f else 0f,
            if (show) androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 340f)
            // A little slower on the way out, so the rows are seen leaving one by one.
            else androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 300f),
        )
    }
    // Where the two sets of icons stand (Ayarlar → İkonların yeri): each at the top of the page or
    // right above the dock, the upper one first.
    val topSets = com.ando.launcher.data.HomeLayout.at(com.ando.launcher.data.HomeLayout.Place.TOP, topActions.isNotEmpty())
    val dockSets = com.ando.launcher.data.HomeLayout.at(com.ando.launcher.data.HomeLayout.Place.DOCK, topActions.isNotEmpty())
    // The rows above the dock: their full height (the feed's last cards clear them), and their
    // height right now as they tuck away (the ground behind the dock reaches up behind them).
    var footerFull by remember { mutableStateOf(0.dp) }
    var footerNow by remember { mutableStateOf(0) }
    val footerRoom = if (dockSets.isEmpty()) 0.dp else footerFull
    val hasDockRows = dockSets.isNotEmpty()
    // One of the two sets, at the top of the page or ([sink]) above the dock. [rank]: how many rows
    // stand between it and its edge of the screen (those nearer the feed leave first); [gap]: the
    // room before it (above it at the top, under it above the dock), which closes with it.
    val iconRows: @Composable (com.ando.launcher.data.HomeLayout.Rows, Int, androidx.compose.ui.unit.Dp, Boolean, Boolean) -> Unit = { set, rank, gap, sink, twoRows ->
        if (set == com.ando.launcher.data.HomeLayout.Rows.PLAIN) {
            TopBar(
                // Live cards swiped away are gone from view: they do not wait as icons up here.
                settingsOpen, onToggleSettings, onOpenWidgets = onOpenWidgets, minimized = emptyList(), onRestore = onRestoreLive,
                shortcuts = barActions, endShortcuts = barEndActions, onGrantPermission = onGrantPermission,
                twoRows = twoRows,
                // At the top the lower row leaves first; above the dock, the upper one.
                reveal = { row -> rowReveal(rank + if (sink) 1 - row else row) },
                gap = gap, sink = sink,
                weather = false,
            )
        } else {
            val shown: () -> Float = { rowReveal(rank) }
            // The row's space closes with it; gone, the row is neither drawn nor touched.
            Box(Modifier.tuck(shown, fromBottom = sink)) {
                Box(if (sink) Modifier.padding(bottom = gap) else Modifier.padding(top = gap)) {
                    QuickActionsGrid(
                        actions = topActions, onGrantPermission = onGrantPermission, reveal = shown,
                        onReorder = { ids -> com.ando.launcher.data.CategoryOrder.set(context.applicationContext, ids) },
                        sink = sink,
                    )
                }
            }
        }
    }
    // A card open as a pop view: home behind it frosted (blurred), the dock left sharp and usable.
    val popFrost by androidx.compose.animation.core.animateFloatAsState(
        if (com.ando.launcher.ui.PopViewer.open.value != null) 28f else 0f,
        androidx.compose.animation.core.tween(260),
        label = "popFrost",
    )
    val frost = if (popFrost > 0.5f) Modifier.blur(popFrost.dp) else Modifier
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding().nestedScroll(revealConnection).then(pullModifier).then(Modifier.backdropSource(backdrop))
            // Behind the dock, home's ground fading in, part way: the cards stay faintly seen
            // under it, for the middle glass to bend. Drawn into the feed's own recording, so
            // what the glass bends is veiled just like what lies around it.
            .drawWithContent {
                // The wallpaper, behind the cards (and so also seen through the dock's glass).
                drawWallpaper(AndoBackground)
                drawContent()
                val h = (bars.calculateBottomPadding() + 22.dp + com.ando.launcher.ui.DockShared.dockBox.value + 18.dp + HEADER_FADE).toPx()
                // Icon rows above the dock stand on the same ground: it reaches up behind them (as
                // far as they show right now) and lies thicker there, so the icons read over the cards.
                val rows = if (hasDockRows) footerNow.toFloat() else 0f
                // Veiled with the page itself (ground and wallpaper), not a flat colour.
                if (rows < 1f) {
                    drawPageVeil(AndoBackground, size.height - h, 0f to 0f, 0.25f to 0.5f, 0.55f to 0.72f, 1f to 0.8f)
                } else {
                    val all = h + rows
                    // How much of the rows shows (they come and go): the ground follows it smoothly.
                    val t = (rows / 40.dp.toPx()).coerceAtMost(1f)
                    val thick = 0.72f + 0.2f * t
                    // With the rows there, the ground is at its thickest by their upper edge.
                    val lead = (18.dp + HEADER_FADE).toPx()
                    val half = 0.25f * h + (0.5f * lead - 0.25f * h) * t
                    val full = 0.55f * h + (lead - 0.55f * h) * t
                    drawPageVeil(
                        AndoBackground, size.height - all,
                        0f to 0f, half / all to 0.5f, full / all to thick, (full + rows) / all to thick, 1f to 0.8f,
                    )
                }
            }
            .then(frost),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            // The cards start under the fixed header (top bar + shortcuts); they scroll beneath it.
            top = headerHeight - HEADER_FADE + 14.dp,
            // The last cards clear the dock, and the icon rows standing above it.
            bottom = bars.calculateBottomPadding() + 100.dp + footerRoom,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // The people you talk to most, right under the clock.
        // Hidden for now (asked for); flip to bring the people strip back.
        if (SHOW_CONTACTS && whatsAppContacts.isNotEmpty()) {
            item(key = "contacts") { ContactsStrip(contacts = whatsAppContacts) }
        }
        if (missingPermissions.any { it.id == NOTIFICATION_ACCESS }) {
            item(key = "banner-permissions") { PermissionBanner(missingPermissions, onGrantPermission, onOpenPermissions) }
        }
        if (readerStalled) {
            item(key = "banner-reader") { com.ando.launcher.ui.ReaderStalledBanner { onGrantPermission(SCREEN_READER_ACCESS) } }
        }
        val waitingOnly = com.ando.launcher.data.HomeFeed.onlyWaiting.value
        if (timeline.isEmpty() && live.isEmpty() && nowPlaying == null && !loading) {
            // With no cards, two or three things to do next; with none of those either, home is
            // simply empty (the words are for a timeline that has not begun).
            if (suggestions.isNotEmpty()) {
                item(key = "suggestions") { Box(Modifier.animateItem()) { com.ando.launcher.ui.SuggestionsCard(suggestions) } }
            } else if (!waitingOnly) item(key = "empty") {
                Text(
                    text = "Henüz geçmiş yok — izinler verildikçe ve bildirimler geldikçe burada birikecek.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AndoTextSecondary,
                    modifier = Modifier.padding(top = 8.dp, start = 6.dp),
                )
            }
        } else {
            // Live cards sit in the feed by time, among the other cards (the song playing now is newest).
            items(feed, key = { row ->
                when (row) {
                    is TimelineEntry -> row.key
                    is CompactRow -> "row-" + row.entries.first().key
                    is LiveUi -> "live-" + row.item.key
                    else -> "now-playing"
                }
            }, contentType = { row ->
                // Cards of one kind reuse each other's layout while scrolling.
                when (row) {
                    is TimelineEntry -> row.content::class.java.simpleName
                    is CompactRow -> if (row.web) "web-row" else "compact-row"
                    is LiveUi -> "live"
                    else -> "now-playing"
                }
            }) { row ->
                // Cards that leave let the rest glide into place.
                Box(Modifier.animateItem()) {
                    when (row) {
                        is TimelineEntry -> com.ando.launcher.ui.PoofAway(onGone = { onDismiss(row) }) {
                            SwipeAway(onDismissed = { onDismiss(row) }) {
                                EntryCard(row, onRequestMic = { onGrantPermission(Manifest.permission.RECORD_AUDIO) })
                            }
                        }
                        is CompactRow -> {
                            val tile: @Composable (TimelineEntry, @Composable () -> Unit) -> Unit = { entry, card ->
                                androidx.compose.runtime.key(entry.key) {
                                    com.ando.launcher.ui.PoofAway(onGone = { onDismiss(entry) }) {
                                        SwipeAway(onDismissed = { onDismiss(entry) }) { card() }
                                    }
                                }
                            }
                            if (row.web) com.ando.launcher.ui.WebEntryRow(row.entries, tile) else com.ando.launcher.ui.CompactEntryRow(row.entries, tile)
                        }
                        is LiveUi -> SwipeAway(onDismissed = { onHideLive(row.item.key) }) { LiveCard(row) }
                        is NowPlayingUi -> SwipeAway(onDismissed = { onHideLive("np|" + row.playing.packageName + "|" + row.playing.title) }) { NowPlayingCard(row) }
                    }
                }
            }
        }
    }
    // The fixed header: cards scrolling up pass beneath it and fade out under its gradient.
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            // The list's top space follows the full header only, so the cards do not jump while the
            // shortcut row tucks away; the fade simply moves up with it.
            .onSizeChanged { if (appsReveal.value >= 0.999f) headerHeight = with(density) { it.height.toDp() } }
            .then(frost)
            // Solid ground behind the two rows, then a clear fade below them that cards slip into.
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to AndoBackground,
                    0.72f to AndoBackground,
                    0.86f to AndoBackground.copy(alpha = 0.6f),
                    1f to AndoBackground.copy(alpha = 0f),
                ),
            )
            .padding(bottom = HEADER_FADE),
    ) {
        val ownBar = com.ando.launcher.data.StatusBarPref.own
        val systemBar = com.ando.launcher.data.StatusBarPref.systemShown
        // The two-tone strip across the top of home (Ayarlar → Üst şerit) holds the first set that
        // stands at the top. Thin as the strip over apps, only the plain buttons fit in it (scaled
        // down to one row); with anything else first, or nothing up here, it is a bare band.
        val stripOn = !ownBar && com.ando.launcher.notifications.StripStyle.onHome.value && !systemBar
        val slim = stripOn && com.ando.launcher.notifications.StripStyle.homeSize.value == com.ando.launcher.notifications.StripStyle.HomeSize.SLIM
        val firstTop = topSets.firstOrNull()
        val inStrip = if (stripOn && (firstTop == com.ando.launcher.data.HomeLayout.Rows.PLAIN || !slim)) firstTop else null
        val slimStrip = slim && inStrip != null
        if (ownBar) {
            // Ando's own status bar (the time, the battery) where the phone's is hidden; the top row
            // under it. With screen reading on, the strip over apps draws it on home too (one bar
            // everywhere, nothing doubling on the way home): here only its room is kept.
            if (com.ando.launcher.notifications.StatusBarMask.drawsHomeBar.value) {
                Spacer(Modifier.fillMaxWidth().height(homeStripBar))
            } else {
                com.ando.launcher.ui.OwnStatusBar()
            }
        } else if (stripOn) {
            // The slim strip is as tall as the status bar: one row there.
            if (inStrip != null) {
                HomeStripHeader(homeStripBar) { iconRows(inStrip, 0, 0.dp, false, !slimStrip) }
            } else {
                HomeStripHeader(homeStripBar, null)
            }
        } else if (systemBar) {
            // The rows sit under the status bar when it shows; else right at the top edge, where
            // the (hidden) status bar would be.
            Spacer(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars))
        }
        var above = 0
        topSets.forEachIndexed { i, set ->
            val rank = above
            above += if (set == com.ando.launcher.data.HomeLayout.Rows.PLAIN) 2 else 1
            // The first set keeps its room from what is over it; the next is as far under it as its
            // rows are from each other (and its buttons from one another), room that closes with it.
            val lead = when {
                i > 0 -> 0.dp
                ownBar -> 6.dp
                stripOn -> 12.dp
                systemBar -> 8.dp
                else -> 18.dp
            }
            val gap = when {
                i == 0 -> 0.dp
                slimStrip -> 14.dp
                else -> com.ando.launcher.ui.DockShared.rowGap.value
            }
            // (The set held by the strip is already drawn, in it.)
            if (i > 0 || inStrip == null) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = lead)) { iconRows(set, rank, gap, false, true) }
            }
        }
    }
    // The sets that stand above the dock (Ayarlar → İkonların yeri), the lower one right over it.
    // They tuck away with the top rows while the feed scrolls: the upper row first, toward the dock.
    if (hasDockRows) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(frost)
                .padding(start = 16.dp, end = 16.dp, bottom = bars.calculateBottomPadding() + 22.dp + com.ando.launcher.ui.DockShared.dockBox.value)
                .onSizeChanged {
                    footerNow = it.height
                    if (appsReveal.value >= 0.999f) footerFull = with(density) { it.height.toDp() }
                },
        ) {
            val rowGap = com.ando.launcher.ui.DockShared.rowGap.value
            var below = 0
            dockSets.forEach { set -> below += if (set == com.ando.launcher.data.HomeLayout.Rows.PLAIN) 2 else 1 }
            dockSets.forEachIndexed { i, set ->
                below -= if (set == com.ando.launcher.data.HomeLayout.Rows.PLAIN) 2 else 1
                // As far over the dock as the rows are from one another, never right against it.
                val gap = if (i == dockSets.lastIndex) rowGap.coerceAtLeast(14.dp) else rowGap
                iconRows(set, below, gap, true, true)
            }
        }
    }
    // A card opened as a pop view: over the feed and the header, under the dock (still usable).
    com.ando.launcher.ui.PopViewSheet(dockTop = bars.calculateBottomPadding() + 22.dp + com.ando.launcher.ui.DockShared.dockBox.value)
    // Holding the AI button: what is said fills the space left of it, in place of search.
    val talk = remember { com.ando.launcher.ui.TalkState() }
    // Holding the middle button: what is said shows above the buttons.
    val command = remember { com.ando.launcher.ui.TalkState() }
    if (command.active) {
        com.ando.launcher.ui.TalkPanel(
            command,
            label = "Agentic Launcher",
            listeningText = "Ne yapayım?",
            hints = "Uber çağır · yakındaki eczane · Ali'yi ara",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = bars.calculateBottomPadding() + 30.dp + 64.dp + 48.dp + footerRoom),
        )
    }
    // The dock's buttons: browser and WhatsApp left of the middle, the AI app and the phone right of it.
    fun actionItem(a: QuickAction): com.ando.launcher.ui.DockShared.Item {
        val missing = a.missingPermission
        return com.ando.launcher.ui.DockShared.Item(
            a.id, a.label, a.appIcon, a.accent, actionIcon = true, enabled = missing == null,
        ) { if (missing != null) onGrantPermission(missing) else a.onClick() }
    }
    fun dockLeft() = listOfNotNull(
        browserAction?.let { actionItem(it) },
        // Messages: the messaging app opened last (WhatsApp, Mesajlar, Telegram...).
        whatsApp?.let { (pkg, name, icon) -> com.ando.launcher.ui.DockShared.Item(pkg, name, icon, androidx.compose.ui.graphics.Color(0xFF25D366)) { onOpenApp(pkg) } },
    )
    fun dockRight(withTalk: Boolean) = listOfNotNull(
        lastAi?.let { (pkg, name, icon) ->
            com.ando.launcher.ui.DockShared.Item(
                pkg, name, icon, androidx.compose.ui.graphics.Color(0xFFD97757),
                onSpoken = { text -> onAskAi(pkg, text); null },
                talk = if (withTalk) talk else null,
            ) { onOpenApp(pkg) }
        },
        // The calling app used last (the phone's dialer, or WhatsApp after a WhatsApp call), with its own icon.
        phoneAction?.let { a ->
            if (a.appIcon != null && a.missingPermission == null) {
                com.ando.launcher.ui.DockShared.Item(a.id, a.label, a.appIcon, a.accent) { a.onClick() }
            } else {
                actionItem(a)
            }
        },
    )
    // The same buttons, for the dock over other apps (Ayarlar → Alt dock).
    androidx.compose.runtime.SideEffect {
        val dock = com.ando.launcher.ui.DockShared
        dock.left.value = dockLeft()
        dock.right.value = dockRight(withTalk = false)
        dock.voice = { text -> onVoiceCommand(text) }
    }
    if (lastAi != null && talk.active) {
        com.ando.launcher.ui.TalkPanel(
            talk,
            label = lastAi.second,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = bars.calculateBottomPadding() + 30.dp + 64.dp + 48.dp + footerRoom),
        )
    }
    // The dock: the shortcut row's size and icons. The middle button: a tap is the everything-search;
    // held, it listens, and what is said is done right on the phone when it is a known kind of
    // request, else asked of Claude. The AI app's button, held, sends what is said there as a new chat.
    com.ando.launcher.ui.DockRow(
        left = dockLeft(),
        right = dockRight(withTalk = true),
        middle = command,
        onMiddleTap = { currentOnPullDown() },
        onMiddleSpoken = { text -> onVoiceCommand(text) },
        onRequestMic = { onGrantPermission(Manifest.permission.RECORD_AUDIO) },
        backdrop = backdrop,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = bars.calculateBottomPadding() + 22.dp),
    )
    }
}

/** The search screen's bottom row: the × and the AI / Google buttons, all one size. */
private val SEARCH_BUTTON = 56.dp

/** The glass buttons beside the middle one; their middles line up with its (22dp + 40dp up). */
private val SIDE_BUTTON = 56.dp
private val SIDE_BOTTOM = 22.dp + 40.dp - 28.dp

/**
 * Home's top row inside the two-tone strip: as thin as the strip over apps (the row scaled down to
 * the status bar's height) or roomy around the row as it is, with the chosen lower corners.
 */
@Composable
internal fun HomeStripHeader(bar: androidx.compose.ui.unit.Dp, content: (@Composable () -> Unit)?) {
    val style = com.ando.launcher.notifications.StripStyle
    val corners = style.home.corners.value
    val radius = style.home.radius.value.dp.dp
    val app = AndoBackground
    val strip = androidx.compose.ui.graphics.Color(style.home.stripColor(app.toArgb()))
    // Inner corners hang below the strip over what follows, taking no room: the shortcut row
    // stays right under the strip whatever the corners and their size.
    Box(
        Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .drawBehind {
                with(com.ando.launcher.ui.StripPaint) {
                    drawStrip(strip, app, corners, radius.toPx(), size.height)
                }
            },
    ) {
        if (content == null) {
            // Nothing stands in the strip (the plain buttons are elsewhere): a bare band, as thin
            // as the strip over apps.
            Spacer(Modifier.fillMaxWidth().height(bar))
        } else if (style.homeSize.value == com.ando.launcher.notifications.StripStyle.HomeSize.SLIM) {
            // The row (42dp tall) shrunk to fit the status bar's height, touch and all.
            val scale = ((bar - 4.dp) / 42.dp).coerceIn(0.55f, 1f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(bar)
                    .padding(horizontal = 16.dp)
                    .layout { measurable, constraints ->
                        val wide = (constraints.maxWidth / scale).roundToInt()
                        val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide, minHeight = 0, maxHeight = Int.MAX_VALUE))
                        val h = (placeable.height * scale).roundToInt()
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeWithLayer(0, (constraints.maxHeight - h) / 2) {
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            }
                        }
                    },
            ) { content() }
        } else {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 12.dp)) { content() }
        }
    }
}

/** Settings as a full page: the title and a close button on top, everything below it scrolling. */
@Composable
private fun SettingsPage(onOpen: (SettingsShortcut) -> Unit, onClose: () -> Unit, onOpenPermissions: () -> Unit = {}) {
    // Ayarlar, and one level deeper, one of its parts (back goes up a level first).
    var section by remember { mutableStateOf(com.ando.launcher.ui.SettingsSection.ROOT) }
    val root = section == com.ando.launcher.ui.SettingsSection.ROOT
    val look = section == com.ando.launcher.ui.SettingsSection.LOOK
    BackHandler(enabled = !root) { section = com.ando.launcher.ui.SettingsSection.ROOT }
    // Leaving Görünüm: back to the theme of the moment (and its look).
    androidx.compose.runtime.LaunchedEffect(look) { if (!look) com.ando.launcher.ui.theme.ThemeStore.previewDark = null }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.ando.launcher.ui.theme.ThemeStore.previewDark = null } }
    Column(
        Modifier
            .fillMaxSize()
            .background(AndoBackground)
            // Taps stay on the page.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !root,
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandHorizontally(),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkHorizontally(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(AndoCard)
                        .clickable { section = com.ando.launcher.ui.SettingsSection.ROOT }
                        .semantics { contentDescription = "Geri" },
                ) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(22.dp))
                }
            }
            Text(
                section.title,
                fontFamily = com.ando.launcher.ui.theme.Manrope,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 30.sp,
                color = AndoTextPrimary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(AndoCard)
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = "Kapat" },
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(22.dp))
            }
        }
        androidx.compose.animation.AnimatedContent(
            targetState = section,
            transitionSpec = {
                val dir = if (targetState != com.ando.launcher.ui.SettingsSection.ROOT) 1 else -1
                (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 420f)) { dir * it / 3 } +
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200))) togetherWith
                    (androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)) { -dir * it / 4 } +
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)))
            },
            label = "settings",
        ) { shown ->
            val deeper = shown == com.ando.launcher.ui.SettingsSection.LOOK
            Column(Modifier.fillMaxSize()) {
            // Görünüm: the top row previewed live above the choices, staying put as they scroll.
            if (deeper) {
                // Which theme's look is being set (both are kept), then that look previewed.
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)) {
                    com.ando.launcher.ui.LookThemeTarget()
                    com.ando.launcher.ui.LookPlaceTarget()
                }
                com.ando.launcher.ui.LookPreview()
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                when (shown) {
                    com.ando.launcher.ui.SettingsSection.LOOK -> com.ando.launcher.ui.LookSettings()
                    com.ando.launcher.ui.SettingsSection.ROOT -> SettingsSheet(onOpen, onGo = { section = it })
                    else -> com.ando.launcher.ui.SettingsSectionPage(shown, onOpenPermissions)
                }
            }
            }
        }
    }
}

/** How far the fixed header's fade reaches below its two rows. */
private val HEADER_FADE = 30.dp

/** Cards shown side by side in the feed: up to three opened apps, or ([web]) two web pages. */
private class CompactRow(val entries: List<TimelineEntry>, val web: Boolean = false)

/** Universal search + every launchable app. Opened by pulling down on the home feed or swiping
 *  in from the left edge; closed with back, "Kapat", a swipe to the left, or a swipe down from the top. */
@Composable
private fun AllAppsDrawer(
    apps: List<LauncherApp>,
    search: UniversalSearch,
    focusSearch: Boolean,
    missingSources: List<String>,
    onOpenPermissions: () -> Unit,
    onWebSearch: (String) -> Unit,
    onLaunch: (LauncherApp) -> Unit,
    /** An AI app and what was typed: asked there as a new chat. */
    onAskAi: (String, String) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val tokens = remember(query) { searchTokens(query) }
    val foldedApps = remember(apps) { apps.map { it to foldForSearch(it.label + " " + it.packageName) } }
    val appResults = remember(foldedApps, tokens) {
        if (tokens.isEmpty()) {
            apps
        } else {
            foldedApps.filter { (_, folded) -> tokens.all { folded.contains(it) } }
                .sortedBy { (app, _) -> if (foldForSearch(app.label).startsWith(tokens[0])) 0 else 1 }
                .map { it.first }
        }
    }

    // The index is rebuilt every time the screen opens; the previous one answers until it is ready.
    var index by remember { mutableStateOf(search.cached) }
    var indexing by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        index = withContext(Dispatchers.IO) { search.buildIndex() }
        indexing = false
    }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    LaunchedEffect(query, index) {
        val current = index
        if (query.isBlank() || current == null) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(80)
        hits = withContext(Dispatchers.Default) { search.search(current, query) }
    }
    val groups = remember(hits) { hits.groupBy { it.doc.kind }.toList() }
    var expanded by remember(query) { mutableStateOf(emptySet<SearchKind>()) }

    // A downward swipe closes the screen when the list is already at its top (or the swipe starts
    // above it, on the search bar); further down it just scrolls the results back up.
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val closeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    val currentOnClose by rememberUpdatedState(onClose)
    val swipeDownToClose = Modifier.pointerInput(closeThreshold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startedAtTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (startedAtTop && dy > closeThreshold && dy > 2 * kotlin.math.abs(dx)) {
                    currentOnClose()
                    break
                }
            }
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusSearch) {
        if (focusSearch) runCatching { focusRequester.requestFocus() }
    }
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
            }
            .then(swipeDownToClose),
        color = AndoBackground,
    ) {
        // Closed by the glass button at the bottom, which sits just above the keyboard.
        val searchBackdropLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
        val searchBackdrop = remember(searchBackdropLayer) { com.ando.launcher.ui.Backdrop(searchBackdropLayer) }
        searchBackdrop.tick = { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
        val aiApps = remember(apps) {
            listOf("com.anthropic.claude", "com.openai.chatgpt", "com.google.android.apps.bard")
                .mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
        }
        Box(Modifier.fillMaxSize()) {
        // The apps scroll up beneath the search bar, which is glass: they show through it.
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding().padding(horizontal = 16.dp).then(Modifier.backdropSource(searchBackdrop))
                // Behind the bottom row (the × and the AI / Google buttons): the ground, full at the
                // bottom and fading to nothing above them, so the apps scrolling down slip under it.
                // Drawn into the recording, so the glass buttons bend it too; edge to edge, past
                // this box's side padding, and down under the keyboard.
                .drawWithContent {
                    drawContent()
                    val side = 16.dp.toPx()
                    val top = size.height - (14.dp + SEARCH_BUTTON + 64.dp).toPx()
                    val solid = size.height - (14.dp + SEARCH_BUTTON * 0.5f).toPx()
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to AndoBackground.copy(alpha = 0f),
                            1f to AndoBackground,
                            startY = top,
                            endY = solid,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(-side, top),
                        size = androidx.compose.ui.geometry.Size(size.width + side * 2, size.height - top + 400.dp.toPx()),
                    )
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.TopCenter).zIndex(1f).fillMaxWidth().padding(top = 10.dp, bottom = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .then(com.ando.launcher.ui.liquidGlass(RoundedCornerShape(28.dp)))
                        .padding(start = 16.dp, end = 16.dp),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(22.dp))
                    Box(Modifier.padding(start = 10.dp).weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text("Ara", style = MaterialTheme.typography.bodyLarge, color = AndoTextTertiary, maxLines = 1)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = AndoTextPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    val app = appResults.firstOrNull()
                                    val hit = hits.firstOrNull()
                                    when {
                                        query.isBlank() -> Unit
                                        app != null -> onLaunch(app)
                                        hit != null -> {
                                            hit.doc.onClick()
                                            onClose()
                                        }
                                        else -> onWebSearch(query.trim())
                                    }
                                },
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Temizle",
                            tint = AndoTextTertiary,
                            modifier = Modifier.size(22.dp).clip(CircleShape).clickable { query = "" },
                        )
                    }
                }
            }
            val searching = query.isNotBlank()
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                verticalArrangement = Arrangement.spacedBy(if (searching) 8.dp else 18.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                state = gridState,
                // Room at the bottom so the last row clears the glass close button.
                // Room at the top for the glass search bar the apps pass beneath.
                contentPadding = PaddingValues(top = 10.dp + 56.dp + 14.dp, bottom = 64.dp + 28.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItems(if (searching) appResults.take(8) else appResults, key = { "app-" + it.packageName }) { app ->
                    AppDrawerItem(app, onLaunch)
                }
                if (searching) {
                    groups.forEach { (kind, kindHits) ->
                        val open = kind in expanded
                        item(key = "head-$kind", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "${kind.label} · ${kindHits.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = AndoTextSecondary,
                                modifier = Modifier.padding(start = 6.dp, top = 10.dp),
                            )
                        }
                        val shown = if (open) kindHits else kindHits.take(SEARCH_COLLAPSED)
                        shown.forEachIndexed { i, hit ->
                            item(key = "hit-$kind-$i", span = { GridItemSpan(maxLineSpan) }) {
                                SearchHitRow(hit, tokens, search) {
                                    hit.doc.onClick()
                                    if (kind != SearchKind.CALC) onClose()
                                }
                            }
                        }
                        if (kindHits.size > SEARCH_COLLAPSED) {
                            item(key = "more-$kind", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    if (open) "Daha az göster" else "${kindHits.size - SEARCH_COLLAPSED} sonuç daha",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF2470F0),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { expanded = if (open) expanded - kind else expanded + kind }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    if (indexing) {
                        item(key = "indexing", span = { GridItemSpan(maxLineSpan) }) {
                            Text("Telefon taranıyor…", style = MaterialTheme.typography.bodyMedium, color = AndoTextSecondary, modifier = Modifier.padding(6.dp))
                        }
                    } else if (appResults.isEmpty() && hits.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            Text("Telefonda eşleşen bir şey yok", style = MaterialTheme.typography.bodyMedium, color = AndoTextSecondary, modifier = Modifier.padding(6.dp))
                        }
                    }
                    item(key = "web", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(AndoCard)
                                .clickable { onWebSearch(query.trim()) }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, tint = Color(0xFF2470F0), modifier = Modifier.size(21.dp))
                            Text(
                                "Web'de ara: ${query.trim()}",
                                style = MaterialTheme.typography.titleSmall,
                                color = AndoTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }
                    if (missingSources.isNotEmpty()) {
                        item(key = "missing", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "Aranamayanlar: ${missingSources.joinToString(", ")}. İzin vermek için dokun.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AndoTextSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenPermissions() }
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
        // Just above the keyboard, all in one row: the glass × that closes at the far left, and
        // Claude, ChatGPT, Gemini and Google at the right. A tap asks what is typed (a new chat,
        // or a Google search); with nothing typed it opens the app.
        val google = remember(apps) { apps.firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" } }
        // Each button's name and icon (null: Google not installed, a "G" stands in).
        val askers: List<Pair<String, androidx.compose.ui.graphics.ImageBitmap?>> =
            aiApps.map { it.label to it.icon } + listOf("Google" to google?.icon)
        fun ask(i: Int) {
            val text = query.trim()
            if (i < aiApps.size) {
                val app = aiApps[i]
                if (text.isBlank()) onLaunch(app) else onAskAi(app.packageName, text)
            } else if (text.isNotBlank()) {
                onWebSearch(text)
            } else if (google != null) {
                onLaunch(google)
            } else {
                onWebSearch("")
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        ) {
            // All five the same size.
            com.ando.launcher.ui.GlassCloseButton(onClick = onClose, backdrop = searchBackdrop, size = SEARCH_BUTTON)
            Spacer(Modifier.weight(1f))
            askers.forEachIndexed { i, (label, icon) ->
                com.ando.launcher.ui.GlassIconButton(
                    onClick = { ask(i) },
                    backdrop = searchBackdrop,
                    size = SEARCH_BUTTON,
                    description = if (query.isBlank()) label else "$label: sor",
                ) {
                    if (icon != null) {
                        androidx.compose.foundation.Image(
                            icon, contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.size(SEARCH_BUTTON * 0.68f).clip(CircleShape),
                        )
                    } else {
                        Text("G", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color(0xFF4285F4))
                    }
                }
            }
        }
        }
    }
}

private const val SEARCH_COLLAPSED = 4

/** Bolds every place the query matched; folding keeps positions aligned with the original text. */
private fun highlightMatches(text: String, tokens: List<String>): AnnotatedString = buildAnnotatedString {
    append(text)
    val folded = foldForSearch(text)
    tokens.forEach { token ->
        var at = folded.indexOf(token)
        while (at >= 0) {
            addStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = AndoTextPrimary), at, at + token.length)
            at = folded.indexOf(token, at + token.length)
        }
    }
}

private fun searchAge(millis: Long): String {
    if (millis <= 0) return ""
    val minutes = (System.currentTimeMillis() - millis) / 60_000
    return when {
        minutes < 0 -> java.text.SimpleDateFormat("d MMM", java.util.Locale("tr")).format(java.util.Date(millis))
        minutes < 1 -> "şimdi"
        minutes < 60 -> "$minutes dk"
        minutes < 60 * 24 -> "${minutes / 60} sa"
        minutes < 60 * 24 * 7 -> "${minutes / (60 * 24)} gün"
        else -> java.text.SimpleDateFormat("d MMM yy", java.util.Locale("tr")).format(java.util.Date(millis))
    }
}

@Composable
private fun SearchHitRow(hit: SearchHit, tokens: List<String>, search: UniversalSearch, onClick: () -> Unit) {
    val doc = hit.doc
    val thumb by produceState(initialValue = doc.bitmap, doc) {
        val uri = doc.thumbUri
        if (uri != null) value = withContext(Dispatchers.IO) { search.thumbnail(uri) } ?: doc.bitmap
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoCard)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        val image = thumb
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)),
            )
        } else {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(doc.accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(doc.icon, contentDescription = null, tint = doc.accent, modifier = Modifier.size(21.dp))
            }
        }
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                highlightMatches(doc.title, tokens),
                style = MaterialTheme.typography.titleSmall,
                color = AndoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hit.snippet.isNotBlank()) {
                Text(
                    highlightMatches(hit.snippet, tokens),
                    style = MaterialTheme.typography.bodySmall,
                    color = AndoTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val age = searchAge(doc.timestamp)
        if (age.isNotEmpty()) {
            Text(age, style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/**
 * One app on the apps screen. A tap opens it; held, a small menu offers to uninstall it (the
 * system asks to confirm) or to open its info page. Apps built into the phone cannot be removed,
 * so for them only the info page is offered.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AppDrawerItem(app: LauncherApp, onLaunch: (LauncherApp) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    Box {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = { onLaunch(app) },
                onLongClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    menu = true
                },
            )
            .padding(vertical = 8.dp),
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            if (app.isNew) {
                // Freshly installed, not opened yet.
                Box(Modifier.padding(end = 4.dp).size(6.dp).clip(CircleShape).background(Color(0xFF2470F0)))
            }
            Text(
                text = app.label,
                style = MaterialTheme.typography.labelSmall,
                color = AndoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val removable = remember(app.packageName) { isRemovable(context, app.packageName) }
    androidx.compose.material3.DropdownMenu(
        expanded = menu,
        onDismissRequest = { menu = false },
        shape = RoundedCornerShape(18.dp),
        containerColor = AndoCard,
    ) {
        if (removable) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Kaldır", color = Color(0xFFE5484D), fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color(0xFFE5484D)) },
                onClick = {
                    menu = false
                    val uri = android.net.Uri.fromParts("package", app.packageName, null)
                    runCatching { context.startActivity(Intent(Intent.ACTION_DELETE, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
            )
        }
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Uygulama bilgisi", color = AndoTextPrimary) },
            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = AndoTextPrimary) },
            onClick = {
                menu = false
                val uri = android.net.Uri.fromParts("package", app.packageName, null)
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        )
    }
    }
}

/** Whether [pkg] can be uninstalled: not part of the phone's own system image (updates aside). */
private fun isRemovable(context: android.content.Context, pkg: String): Boolean = runCatching {
    val flags = context.packageManager.getApplicationInfo(pkg, 0).flags
    flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0
}.getOrDefault(false)

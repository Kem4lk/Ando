package com.ando.launcher.lock

import androidx.compose.ui.draw.drawBehind
import com.ando.launcher.ui.drawWallpaper
import com.ando.launcher.ui.drawPageVeil
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.edit
import com.ando.launcher.notifications.NotificationStore
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import com.ando.launcher.ui.theme.Manrope
import com.ando.launcher.util.toImageBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether Agentic Launcher's own lock screen is shown (Ayarlar → Kilit ekranı). */
object LockScreenSettings {
    private const val PREFS = "ando_settings"
    private const val KEY = "lock_screen"
    val enabled = mutableStateOf(true)

    fun load(context: Context) {
        // Always ours: the phone's own lock screen is not offered.
        enabled.value = true
    }

    fun set(context: Context, value: Boolean) {
        enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, value) }
    }

    /** Is this the phone's home app? The lock screen only comes with it. */
    fun isHome(context: Context): Boolean = runCatching {
        context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
        )?.activityInfo?.packageName == context.packageName
    }.getOrDefault(false)
}

private data class LockNote(val app: String, val icon: androidx.compose.ui.graphics.ImageBitmap?, val title: String, val text: String, val whenMillis: Long)

/**
 * The lock screen is home itself: the same top bar, shortcut row, cards and dock, as they are
 * now (new notifications arrive on it), only nothing on it can be used until the phone is
 * unlocked: a tap anywhere, or a swipe up, unlocks (the fingerprint, through its clear window,
 * unlocks straight away).
 */
@Composable
internal fun LockScreen(onUnlock: () -> Unit, onCamera: () -> Unit, hole: androidx.compose.ui.geometry.Rect? = null, screenHeight: Float = 0f, appear: Float = 1f) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember {
        com.ando.launcher.data.DismissStore.load(context.applicationContext)
        com.ando.launcher.data.RealContentRepository(context.applicationContext)
    }
    val store by NotificationStore.byPackage.collectAsState()
    val dismissed by com.ando.launcher.data.DismissStore.state.collectAsState()
    val prefsVersion by com.ando.launcher.notifications.NotificationPrefs.version.collectAsState()
    val weatherVersion by com.ando.launcher.data.WeatherStore.version.collectAsState()
    var all by remember { mutableStateOf<List<com.ando.launcher.model.TimelineEntry>>(emptyList()) }
    LaunchedEffect(store, prefsVersion, weatherVersion) {
        all = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { repository.buildTimeline() }.getOrNull()
        } ?: all
    }
    var actions by remember { mutableStateOf<List<com.ando.launcher.model.QuickAction>>(emptyList()) }
    LaunchedEffect(Unit) {
        actions = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { repository.buildQuickActions() }.getOrDefault(emptyList())
        }
    }
    // What is switched off for home (Ayarlar → Ana ekran → Kartlar) stays off here too.
    val cardsVersion = com.ando.launcher.data.HomeCards.version.value
    val timeline = remember(all, dismissed, cardsVersion) {
        com.ando.launcher.data.HomeCards.load(context.applicationContext)
        com.ando.launcher.model.groupMedia(
            all.filterNot { com.ando.launcher.data.DismissStore.isHidden(dismissed, it) }
                .filter { com.ando.launcher.data.HomeCards.shows(it, true, true) },
        )
    }
    // The same buttons in the same places as on home.
    val barActions = remember(actions) { listOf("camera", "music").mapNotNull { id -> actions.firstOrNull { it.id == id } } }
    val barEndActions = remember(actions) { actions.filter { it.id == "files_browse" } }
    val categoryOrder = com.ando.launcher.data.CategoryOrder.order.value
    val topActions = remember(actions, categoryOrder) { categoryOrder.mapNotNull { id -> actions.firstOrNull { it.id == id } } }
    val middle = remember { com.ando.launcher.ui.TalkState() }
    val statusBar = with(LocalDensity.current) {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        (if (id > 0) context.resources.getDimensionPixelSize(id) else 0).toDp()
    }.let { if (it < 20.dp) 28.dp else it }

    remember { com.ando.launcher.ui.Wallpaper.load(context.applicationContext) }
    // The two sets of icons stand where they do on home (Ayarlar → İkonların yeri).
    remember { com.ando.launcher.data.HomeLayout.load(context.applicationContext) }
    val topSets = com.ando.launcher.data.HomeLayout.at(com.ando.launcher.data.HomeLayout.Place.TOP, topActions.isNotEmpty())
    val dockSets = com.ando.launcher.data.HomeLayout.at(com.ando.launcher.data.HomeLayout.Place.DOCK, topActions.isNotEmpty())
    com.ando.launcher.ui.WallpaperClock()
    val wallGround = AndoBackground
    // Swipe up: everything follows the finger; far enough, it unlocks, else it springs back.
    val lift = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 140.dp.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            // A clear window over the fingerprint sensor, ringed, so the phone's own light and
            // touch reach it: the finger unlocks straight away.
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (hole != null) {
                    val r = hole.width.coerceAtLeast(hole.height) / 2f
                    drawCircle(androidx.compose.ui.graphics.Color.Transparent, r, hole.center, blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
                    drawCircle(
                        AndoTextPrimary.copy(alpha = 0.35f), r + 7.dp.toPx(), hole.center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                    )
                }
            }
            .background(AndoBackground),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = lift.value * 0.6f + (1f - appear) * 24.dp.toPx()
                    alpha = (1f - (-lift.value / (threshold * 2.2f)).coerceIn(0f, 0.7f)) * (0.25f + 0.75f * appear.coerceIn(0f, 1f))
                    val s = 0.98f + 0.02f * appear
                    scaleX = s
                    scaleY = s
                    // Locked, all of home is frosted: seen, not read. Unlocking clears it.
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        renderEffect = androidx.compose.ui.graphics.BlurEffect(22.dp.toPx(), 22.dp.toPx())
                    }
                }
                // Home's wallpaper, as on home (frosted with the rest).
                .drawBehind { drawWallpaper(wallGround) },
        ) {
            val iconRows: @Composable (com.ando.launcher.data.HomeLayout.Rows) -> Unit = { set ->
                if (set == com.ando.launcher.data.HomeLayout.Rows.PLAIN) {
                    com.ando.launcher.ui.TopBar(
                        settingsOpen = false, onToggleSettings = {},
                        shortcuts = barActions, endShortcuts = barEndActions,
                    )
                } else {
                    com.ando.launcher.ui.QuickActionsGrid(actions = topActions, onGrantPermission = {})
                }
            }
            Column(Modifier.fillMaxSize()) {
                // The strip holds the plain buttons when they come first at the top; else it is a bare band.
                val strip = com.ando.launcher.notifications.StripStyle.onHome.value
                val inStrip = strip && topSets.firstOrNull() == com.ando.launcher.data.HomeLayout.Rows.PLAIN
                if (inStrip) {
                    com.ando.launcher.HomeStripHeader(statusBar) { iconRows(com.ando.launcher.data.HomeLayout.Rows.PLAIN) }
                } else if (strip) {
                    com.ando.launcher.HomeStripHeader(statusBar, null)
                }
                topSets.forEachIndexed { i, set ->
                    if (i > 0 || !inStrip) {
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = if (i == 0 && !strip) 18.dp else 14.dp)) { iconRows(set) }
                    }
                }
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    userScrollEnabled = false,
                ) {
                    items(timeline.size, key = { timeline[it].key }) { i ->
                        com.ando.launcher.ui.EntryCard(timeline[i], onRequestMic = {})
                    }
                }
            }
            // Home's ground fading in behind the dock, as on home.
            // The whole page's size, so the wallpaper lines up with the one behind; only the band
            // behind the dock is drawn.
            val veil = com.ando.launcher.ui.DockShared.dockBox.value + 70.dp
            Box(
                Modifier
                    .fillMaxSize()
                    // The page itself (ground and wallpaper) veils the cards, not a flat colour.
                    .drawBehind { drawPageVeil(wallGround, size.height - veil.toPx(), 0f to 0f, 0.3f to 0.6f, 1f to 0.9f) },
            )
            // The sets that stand above the dock on home, here too.
            if (dockSets.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 22.dp + com.ando.launcher.ui.DockShared.dockBox.value + 14.dp),
                ) {
                    dockSets.forEach { set -> iconRows(set) }
                }
            }
            com.ando.launcher.ui.DockRow(
                left = com.ando.launcher.ui.DockShared.left.value,
                right = com.ando.launcher.ui.DockShared.right.value,
                middle = middle,
                onMiddleTap = onUnlock,
                onMiddleSpoken = { null },
                onRequestMic = {},
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 22.dp),
            )
        }
        // The frost's tint and sheen over everything (the fingerprint's window stays clear above it).
        val frostDark = com.ando.launcher.ui.theme.AndoPalette.dark
        val blurs = android.os.Build.VERSION.SDK_INT >= 31
        Box(
            Modifier
                .fillMaxSize()
                .background(AndoBackground.copy(alpha = if (blurs) 0.32f else 0.72f))
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to androidx.compose.ui.graphics.Color.White.copy(alpha = if (frostDark) 0.05f else 0.18f),
                        0.5f to androidx.compose.ui.graphics.Color.White.copy(alpha = if (frostDark) 0.02f else 0.06f),
                        1f to androidx.compose.ui.graphics.Color.White.copy(alpha = if (frostDark) 0.04f else 0.12f),
                    ),
                ),
        )
        // Over all of it: nothing underneath can be used while locked. A tap unlocks; so does a
        // swipe up far enough.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onUnlock() })
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (-lift.value > threshold) onUnlock()
                                lift.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 300f))
                            }
                        },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            scope.launch { lift.snapTo((lift.value + dy).coerceAtMost(0f)) }
                        },
                    )
                }
                .semantics { contentDescription = "Kilitli; açmak için dokun ya da yukarı kaydır" },
        )
    }
}

@Composable
private fun CornerButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, active: Boolean = false) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(if (active) AndoTextPrimary else AndoCard)
            .clickable(onClick = onClick),
    ) {
        Icon(icon, contentDescription = label, tint = if (active) AndoBackground else AndoTextPrimary, modifier = Modifier.size(24.dp))
    }
}

/** The torch, on and off, without unlocking. */
@Composable
private fun TorchButton() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cameras = remember { context.getSystemService(CameraManager::class.java) }
    val id = remember {
        runCatching {
            cameras?.cameraIdList?.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
    }
    if (id == null) {
        Spacer(Modifier.size(54.dp))
        return
    }
    var on by remember { mutableStateOf(false) }
    CornerButton(if (on) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff, "Fener", {
        runCatching {
            cameras?.setTorchMode(id, !on)
            on = !on
        }
    }, active = on)
}

@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.ando.launcher.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.CallToAction
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ando.launcher.model.ContactAvatar
import com.ando.launcher.model.PermissionItem
import com.ando.launcher.model.QuickAction
import com.ando.launcher.util.toImageBitmap
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoGreen
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary

/** A phone-settings page reachable in one tap from the gear. */
enum class SettingsShortcut(val label: String, val icon: ImageVector) {
    WIFI("Wi-Fi", Icons.Filled.Wifi),
    BLUETOOTH("Bluetooth", Icons.Filled.Bluetooth),
    SOUND("Ses", Icons.Filled.VolumeUp),
    DISPLAY("Ekran", Icons.Filled.BrightnessMedium),
    BATTERY("Pil", Icons.Filled.BatteryStd),
    NOTIFICATIONS("Bildirimler", Icons.Filled.Notifications),
    STORAGE("Depolama", Icons.Filled.Storage),
    ROTATION_LOCK("Döndürme", Icons.Filled.ScreenLockRotation),
    ALL("Tüm telefon ayarları", Icons.Filled.Settings),
}

/** A live card that was swiped away, kept as a round icon in the top bar. */
data class MinimizedLive(
    val key: String,
    val icon: ImageBitmap?,
    val accent: Color,
    val label: String,
    /** Steps of what is going on (an order's stages, "2/5"): [step] of [steps]; 0 when none are known. */
    val steps: Int = 0,
    val step: Int = 0,
    /** Progress with no steps (a download), 0..1; null when there is none. */
    val fraction: Float? = null,
)

/** Steps or progress out of a live notification: its progress bar, or a "2/5" in its text. */
fun liveProgress(progress: Int, progressMax: Int, vararg texts: String): Triple<Int, Int, Float?> {
    if (progressMax in 2..12) return Triple(progressMax, progress.coerceIn(0, progressMax), null)
    if (progressMax > 12) return Triple(0, 0, (progress.toFloat() / progressMax).coerceIn(0f, 1f))
    val match = texts.firstNotNullOfOrNull { Regex("""(\d{1,2})\s*/\s*(\d{1,2})""").find(it) }
    if (match != null) {
        val (a, b) = match.destructured
        val step = a.toInt()
        val total = b.toInt()
        if (total in 2..12 && step in 0..total) return Triple(total, step, null)
    }
    return Triple(0, 0, null)
}

/** The phone's weather app (the first whose name says weather); a web forecast when there is none. */
private fun openWeatherApp(context: android.content.Context) {
    val pm = context.packageManager
    val launcher = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
    val app = runCatching { pm.queryIntentActivities(launcher, 0) }.getOrDefault(emptyList()).firstOrNull { info ->
        val pkg = info.activityInfo.packageName
        val text = (pkg + " " + info.loadLabel(pm)).lowercase(java.util.Locale("tr"))
        "weather" in text || "hava" in text || "meteo" in text || "forecast" in text || pkg == "com.sec.android.daemonapp"
    }
    val intent = app?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        ?: android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=hava+durumu"))
    runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** A round, monochrome shortcut in the top bar (camera, messages, music). */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun BarShortcut(
    action: QuickAction,
    onGrantPermission: (String) -> Unit,
    size: androidx.compose.ui.unit.Dp = 38.dp,
    /** The glyph's size inside the button. */
    glyph: androidx.compose.ui.unit.Dp = size * 0.55f,
    modifier: Modifier = Modifier,
) {
    val missing = action.missingPermission
    Box(
        modifier = modifier
            .size(size)
            .then(barFrame(action.accent))
            .combinedClickable(
                onLongClick = action.onLongClick,
                onClick = { if (missing != null) onGrantPermission(missing) else action.onClick() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // In the bar's own style (Ayarlar → Üst bar ikonları), whatever set the shortcuts use.
        BarGlyph(
            action.id, action.accent, BarIconStyleStore.current.value,
            Modifier.size(glyph).alpha(if (missing == null) 1f else 0.4f).semantics { contentDescription = action.label },
            tile = BarFrameStore.tile(action.accent),
        )
    }
}

/**
 * A button of a row that tucks away: as [progress] falls from 1 to 0 it fades, shrinks and lifts
 * (or, with [sink], drops: the rows above the dock leave toward it), each button starting a
 * little after the one to its left ([index] of [count]).
 */
internal fun Modifier.barWave(progress: () -> Float, index: Int, count: Int, sink: Boolean = false): Modifier = graphicsLayer {
    val p = progress()
    val wave = (p.coerceAtMost(1f) * 1.5f - 0.5f * index / (count - 1).coerceAtLeast(1)).coerceAtMost(1f)
    val local = wave + (p - 1f).coerceIn(0f, 0.15f)
    val shown = local.coerceIn(0f, 1f)
    alpha = shown * shown
    val sc = 0.55f + 0.45f * local.coerceAtLeast(0f)
    scaleX = sc
    scaleY = sc
    translationY = (if (sink) 1f else -1f) * (1f - shown) * 12.dp.toPx()
}

/**
 * A row that closes its space as [progress] falls to 0; gone, it is neither drawn nor touched.
 * [fromBottom]: the row keeps to its lower edge as it closes (the rows above the dock, which stand
 * on what is under them), not to its upper one.
 */
internal fun Modifier.tuck(progress: () -> Float, fromBottom: Boolean = false): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val p = progress().coerceIn(0f, 1f)
    val h = (placeable.height * p).toInt()
    layout(placeable.width, h) { if (p > 0.02f) placeable.placeRelative(0, if (fromBottom) h - placeable.height else 0) }
}

private val WIDGETS_ACCENT = Color(0xFF4285F4)
private val WEATHER_ACCENT = Color(0xFF3D9BE9)
private val SETTINGS_ACCENT = Color(0xFF8E8E93)
private val CLOCK_ACCENT = Color(0xFFFF8A00)

@Composable
fun TopBar(
    settingsOpen: Boolean,
    onToggleSettings: () -> Unit,
    onOpenWidgets: () -> Unit = {},
    minimized: List<MinimizedLive> = emptyList(),
    onRestore: (String) -> Unit = {},
    /** Shortcuts in the first row, between the widgets button and settings (camera, gallery, music). */
    shortcuts: List<QuickAction> = emptyList(),
    /** Shortcuts that fill the second row (calculator, notes, shopping...). */
    endShortcuts: List<QuickAction> = emptyList(),
    onGrantPermission: (String) -> Unit = {},
    /** False keeps everything in one row (where the bar must stay one row tall). */
    twoRows: Boolean = true,
    /** How far each row (0, 1) is shown: 1 shown, 0 tucked away. Read only while laying out and drawing. */
    reveal: (Int) -> Float = { 1f },
    /** False leaves the weather button out. */
    weather: Boolean = true,
    /** Room kept between the bar and what stands before it (above; with [sink], below), closing with the rows. */
    gap: androidx.compose.ui.unit.Dp = 0.dp,
    /** The bar stands above the dock: its rows leave downward, the upper one first. */
    sink: Boolean = false,
) {
    val barStyle = BarIconStyleStore.current.value
    // Two rows on one grid: the buttons are the size of the icons in the row under the bar and spread
    // across the width as they are, so all three rows line up, with one gap across and down.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val split = twoRows && endShortcuts.isNotEmpty()
    val firstRow = if (split) shortcuts else shortcuts + endShortcuts
    val secondRow = if (split) endShortcuts else emptyList()
    val shownMinimized = minimized.take(if (shortcuts.isEmpty() && endShortcuts.isEmpty()) 4 else 1)
    val weatherShown = weather && !com.ando.launcher.data.Privacy.onDeviceOnly.value
    // Widgets, the shortcuts, the minimized cards, settings and the clock; the weather counts about two.
    val squares = 3 + firstRow.size + shownMinimized.size
    val weatherShare = if (weatherShown) 1.9f else 0f
    // At least 6dp between them; any width left over spreads them further apart.
    val gaps = 6.dp * (squares - 1 + if (weatherShown) 1 else 0)
    // The grid's columns: as many as the fuller row needs; the weather is one button like the rest.
    val cols = maxOf(squares + if (weatherShown) 1 else 0, secondRow.size)
    // On the grid a button is as big as the icons of the row under the bar (maps, calendar, mail...)
    // and stands where they do: the same places across the whole width. The rows are as far from
    // each other as the buttons are from one another.
    val rowBox = DockShared.rowBox.value
    val cell = minOf(rowBox, (maxWidth - 4.dp * (cols - 1).coerceAtLeast(0)) / cols.coerceAtLeast(1))
    val bar = if (split) {
        cell.coerceAtLeast(24.dp)
    } else {
        // One row (the slim strip): the buttons share the width, at most 38dp each, spread apart.
        ((maxWidth - gaps) / (squares + weatherShare)).coerceIn(24.dp, 38.dp)
    }
    // What is drawn inside the buttons keeps the size it has in a 38dp button: on the grid the buttons
    // grow with the width, their icons do not.
    val k = if (split) (bar / 38.dp).coerceAtMost(1f) else bar / 38.dp
    val glyphSize = 38.dp * k * 0.55f
    val inset = if (split) (cell - bar) / 2 else 0.dp
    // The buttons stand as far apart as the icons of the row under the bar, the rows centred
    // (closer together only where that would not fit the width).
    val fits = if (cols > 1) ((maxWidth - inset * 2 - bar * cols) / (cols - 1)).coerceAtLeast(0.dp) else 0.dp
    val between = minOf(DockShared.rowGap.value, fits)
    val spread = if (split) Arrangement.spacedBy(between, Alignment.CenterHorizontally) else Arrangement.SpaceBetween
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = inset)) {
    // Scrolling the feed tucks the rows away one after another (see [reveal]): each row closes its
    // space, its buttons leaving in a wave from the left.
    val rowOne: () -> Float = { reveal(0) }
    val rowTwo: () -> Float = { reveal(1) }
    var place = 0
    fun wave(): Modifier = if (split) Modifier.barWave(rowOne, place++, cols, sink) else Modifier
    // The room around the rows closes with them: above each row at the top of the page, below each
    // one above the dock (there the upper row leaves first, onto the one under it).
    val firstPad = when {
        !sink -> Modifier.padding(top = gap)
        secondRow.isNotEmpty() -> Modifier.padding(bottom = between)
        else -> Modifier.padding(bottom = gap)
    }
    // From the widgets button at the left to the clock at the right.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spread, modifier = Modifier.fillMaxWidth().then(if (split) Modifier.tuck(rowOne, fromBottom = sink) else Modifier).then(firstPad)) {
        // The time, shown on the clock button's face; a tap opens the clock app.
        val context = androidx.compose.ui.platform.LocalContext.current
        var now by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(System.currentTimeMillis()) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                kotlinx.coroutines.delay(60_000 - now % 60_000 + 50)
            }
        }
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        // The widget page (it also slides in from the left edge).
        Box(
            modifier = Modifier
                    .then(wave())
                    .size(bar)
                .then(barFrame(WIDGETS_ACCENT))
                .clickable { onOpenWidgets() },
            contentAlignment = Alignment.Center,
        ) {
            // Four rounded squares, two by two: outlined, solid, or each in its own colour.
            val onTile = BarFrameStore.tile(WIDGETS_ACCENT) != null
            val tint = if (onTile) Color.White else AndoTextPrimary
            val colours = listOf(Color(0xFF4285F4), Color(0xFFEA4335), Color(0xFFFBBC05), Color(0xFF34A853))
            androidx.compose.foundation.Canvas(
                Modifier.size((if (barStyle == BarIconStyle.LINE) 16.dp else 20.dp) * k).semantics { contentDescription = "Widget'lar" },
            ) {
                // The squares close together: a narrow gap (wider for outlines, so their lines stay apart).
                val gap = (if (barStyle == BarIconStyle.LINE) 2.dp else 1.5.dp).toPx()
                val cell = (size.width - gap) / 2f
                val corner = androidx.compose.ui.geometry.CornerRadius(cell * 0.3f)
                // As thin as the other line icons (7% of their width).
                val line = 1.45.dp.toPx()
                for (r in 0..1) for (c in 0..1) {
                    if (barStyle == BarIconStyle.LINE) {
                        drawRoundRect(
                            color = tint,
                            topLeft = androidx.compose.ui.geometry.Offset(c * (cell + gap) + line / 2, r * (cell + gap) + line / 2),
                            size = androidx.compose.ui.geometry.Size(cell - line, cell - line),
                            cornerRadius = corner,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(line),
                        )
                    } else {
                        drawRoundRect(
                            color = if (barStyle == BarIconStyle.COLOR && !onTile) colours[r * 2 + c] else tint,
                            topLeft = androidx.compose.ui.geometry.Offset(c * (cell + gap), r * (cell + gap)),
                            size = androidx.compose.ui.geometry.Size(cell, cell),
                            cornerRadius = corner,
                        )
                    }
                }
            }
        }
        // Camera and messages, right next to it, the same size.
        firstRow.forEach { action -> BarShortcut(action, onGrantPermission, bar, glyphSize, wave()) }
        // Live cards swiped away wait here as small round icons; a tap brings the card back.
        // Same size as the widgets button; a ring only when there is progress to show: one
        // segment per step (the steps so far lit), or a plain arc for a percentage.
        // Fewer of them when camera and messages share the bar, so the time keeps its place.
        shownMinimized.forEach { item ->
            val ringed = item.steps > 0 || item.fraction != null
            Box(
                modifier = Modifier
                            .then(wave())
                            .size(bar)
                    .then(barFrame(AndoCard, fill = if (BarFrameStore.fill.value == BarFrameFill.TINT) BarFrameFill.PLAIN else BarFrameStore.fill.value))
                    .clickable { onRestore(item.key) },
                contentAlignment = Alignment.Center,
            ) {
                if (ringed) {
                    val track = AndoTextTertiary.copy(alpha = 0.3f)
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val stroke = 3.dp.toPx()
                        val inset = stroke / 2
                        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                        val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                        val style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        if (item.steps > 0) {
                            val gap = 14f
                            val sweep = 360f / item.steps
                            for (i in 0 until item.steps) {
                                drawArc(
                                    color = if (i < item.step) AndoTextPrimary else track,
                                    startAngle = -90f + i * sweep + gap / 2,
                                    sweepAngle = sweep - gap,
                                    useCenter = false,
                                    topLeft = topLeft, size = arcSize, style = style,
                                )
                            }
                        } else {
                            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = style)
                            drawArc(AndoTextPrimary, -90f, 360f * (item.fraction ?: 0f), false, topLeft, arcSize, style = style)
                        }
                    }
                }
                val icon = item.icon
                if (icon != null) {
                    Image(
                        icon,
                        contentDescription = item.label,
                        contentScale = ContentScale.Crop,
                        // Black and white like the rest of the bar, unless the bar is in colour.
                        colorFilter = if (barStyle == BarIconStyle.COLOR) null else androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                            androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) },
                        ),
                        modifier = Modifier.size(if (ringed) bar * 0.79f else bar).clip(BarFrameStore.outline(BarFrameStore.shape.value)),
                    )
                } else {
                    Text(item.label.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = AndoTextPrimary)
                }
            }
        }
        // Settings, first of the right group: just left of the weather, the same height.
        Box(
            modifier = Modifier
                    .then(wave())
                    .size(bar)
                .then(barFrame(SETTINGS_ACCENT, lit = settingsOpen))
                .clickable { onToggleSettings() },
            contentAlignment = Alignment.Center,
        ) {
            // A gear, in the bar's style like the shortcuts beside it. Open, the button
            // is lit: the glyph turns to the page's colour on it.
            BarGlyph(
                "settings", if (settingsOpen) AndoBackground else SETTINGS_ACCENT, barStyle,
                Modifier.size(glyphSize).semantics { contentDescription = "Ayarlar" },
                tint = if (settingsOpen) AndoBackground else AndoTextPrimary,
                tile = if (settingsOpen) null else BarFrameStore.tile(SETTINGS_ACCENT),
                ground = if (settingsOpen) AndoTextPrimary else AndoCard,
            )
        }
        // The weather, on the right just before the time: the temperature, then its icon (as inside apps); a tap
        // opens the weather app.
        // "Tamamen cihazda": no forecast is fetched, so there is no weather to show.
        if (weatherShown) {
        val weatherVersion by com.ando.launcher.data.WeatherStore.version.collectAsState()
        val weather = androidx.compose.runtime.remember(weatherVersion) { com.ando.launcher.data.WeatherStore.current(context) }
        val weatherTile = BarFrameStore.tile(WEATHER_ACCENT)
        val weatherFramed = BarFrameStore.shape.value != BarFrameShape.NONE
        Box(
            modifier = Modifier
                    // On the grid it is a button like the others: the icon, the temperature under it.
                    .then(wave())
                    .then(if (split) Modifier.width(bar) else Modifier)
                    .height(bar)
                .then(barFrame(WEATHER_ACCENT))
                .clickable { openWeatherApp(context) }
                .semantics { contentDescription = weather?.let { "Hava durumu: ${it.temperature}°, ${it.condition}" } ?: "Hava durumu" },
            contentAlignment = Alignment.Center,
        ) {
            val code = weather?.code ?: -1
            val day = weather?.isDay ?: true
            // The weather's icon in the bar's style, [m] times its size in a 38dp bar.
            val glyph: @Composable (Float) -> Unit = { m ->
                when {
                    weatherTile != null && barStyle == BarIconStyle.LINE -> WeatherGlyph(code, day, Color.White, Modifier.size(22.dp * m))
                    weatherTile != null -> WeatherIllustration(code, day, Modifier.size(26.dp * m), mono = Color.White, gap = weatherTile)
                    else -> when (barStyle) {
                        BarIconStyle.LINE -> WeatherGlyph(code, day, AndoTextPrimary, Modifier.size(22.dp * m))
                        BarIconStyle.FILL -> WeatherIllustration(code, day, Modifier.size(26.dp * m), mono = AndoTextPrimary)
                        BarIconStyle.COLOR -> WeatherIllustration(code, day, Modifier.size(28.dp * m))
                    }
                }
            }
            if (split) {
                // One button wide: the icon over the temperature (the icon alone until a forecast arrives).
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    glyph(if (weather != null) k * 0.68f else k * 0.95f)
                    if (weather != null) {
                        val small = (38f * k * 0.28f).sp
                        Text(
                            "${weather.temperature}°",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = small, lineHeight = small * 1.1f),
                            color = if (weatherTile != null) Color.White else AndoTextPrimary,
                            maxLines = 1,
                        )
                    }
                }
            } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = if (weatherFramed) 10.dp * k else 2.dp),
            ) {
                if (weather != null) {
                    Text(
                        "${weather.temperature}°",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * k),
                        color = if (weatherTile != null) Color.White else AndoTextPrimary,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }
                glyph(k)
            }
            }
        }
        }
        // The clock: a button whose face shows the time now (hands moved every minute), in the
        // bar's style and frame; a tap opens the clock app.
        val clockTile = BarFrameStore.tile(CLOCK_ACCENT)
        val timeLabel = java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(now))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(wave())
                .size(bar)
                .then(barFrame(CLOCK_ACCENT))
                .clickable {
                    val opened = runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }.isSuccess
                    // No app answers the standard request: try the usual clock apps by name.
                    if (!opened) {
                        listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock")
                            .firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
                            ?.let { runCatching { context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    }
                }
                .semantics { contentDescription = "Saat $timeLabel" },
        ) {
            // As big as the other buttons' icons look (a full disc reads larger than a line icon).
            ClockFace(now, barStyle, clockTile, Modifier.size(38.dp * k * 0.48f))
        }
    }
    // The second row: the rest of the shortcuts, on the same grid as the first.
    if (secondRow.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spread, modifier = Modifier.fillMaxWidth().then(if (split) Modifier.tuck(rowTwo, fromBottom = sink).then(if (sink) Modifier.padding(bottom = gap) else Modifier.padding(top = between)) else Modifier)) {
            secondRow.forEachIndexed { i, action -> BarShortcut(action, onGrantPermission, bar, glyphSize, if (split) Modifier.barWave(rowTwo, i, cols, sink) else Modifier) }
        }
    }
    }
    }
}

/** A clock face showing [now]: hour and minute hands, in the bar's style (or white on a coloured tile). */
@Composable
private fun ClockFace(now: Long, style: BarIconStyle, tile: Color?, modifier: Modifier) {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
    val hour = cal.get(java.util.Calendar.HOUR)
    val minute = cal.get(java.util.Calendar.MINUTE)
    // The face (filled, or null for an outline only) and the hands' colour.
    val face: Color? = when {
        tile != null -> if (style == BarIconStyle.LINE) null else Color.White
        style == BarIconStyle.LINE -> null
        style == BarIconStyle.FILL -> AndoTextPrimary
        else -> CLOCK_ACCENT
    }
    val line = if (tile != null) Color.White else AndoTextPrimary
    val hands = when {
        face == null -> line
        tile != null -> tile
        style == BarIconStyle.FILL -> AndoCard
        else -> Color.White
    }
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = center
        val w = size.width * 0.085f
        if (face != null) drawCircle(face, r, c)
        else drawCircle(line, r - w / 2f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
        fun hand(angleDeg: Double, length: Float) {
            val a = Math.toRadians(angleDeg - 90.0)
            drawLine(
                hands, c,
                androidx.compose.ui.geometry.Offset(c.x + (kotlin.math.cos(a) * length).toFloat(), c.y + (kotlin.math.sin(a) * length).toFloat()),
                strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
        hand(minute * 6.0, r * 0.62f)
        hand((hour + minute / 60.0) * 30.0, r * 0.42f)
        drawCircle(hands, w * 0.75f, c)
    }
}

/** Ayarlar's parts: the page itself, and what opens one level deeper from it. */
enum class SettingsSection(val title: String) {
    ROOT("Ayarlar"), LOOK("Görünüm"), HOME("Ana ekran"), BARS("Çubuklar"), PRIVACY("Gizlilik"), ABOUT("Hakkında")
}

/** One group of settings: a name over it (where it has one) and a card holding its rows. */
@Composable
private fun SettingsGroup(title: String? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = AndoTextSecondary, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(AndoCard)
                // The rows inside keep 8dp above them: the same room all round.
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            content = content,
        )
    }
}

/** A row that opens one part of Ayarlar: what it is, how it stands now, and an arrow. */
@Composable
private fun SettingsNavRow(icon: ImageVector, tint: Color, title: String, summary: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.18f)),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = AndoTextPrimary)
            Text(summary, style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(20.dp))
    }
}

/**
 * Ayarlar, its first page: the phone's quick switches, the theme, and Ando's own settings as a
 * short list of parts, each saying how it stands now and opening a page of its own.
 */
@Composable
fun SettingsSheet(onOpen: (SettingsShortcut) -> Unit, onGo: (SettingsSection) -> Unit = {}) {
    val shortcuts = SettingsShortcut.values().filter { it != SettingsShortcut.ALL }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Rotation lock is a switch right here: lit while the screen is locked from turning.
    var rotationLocked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(RotationLock.isLocked(context)) }
    val play = com.ando.launcher.data.Privacy.playBuild
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup("Telefon") {
            Spacer(Modifier.height(6.dp))
            shortcuts.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    row.forEach { shortcut ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable {
                                if (shortcut == SettingsShortcut.ROTATION_LOCK) {
                                    RotationLock.toggle(context)?.let { rotationLocked = it }
                                } else {
                                    onOpen(shortcut)
                                }
                            }.padding(vertical = 4.dp),
                        ) {
                            val lit = shortcut == SettingsShortcut.ROTATION_LOCK && rotationLocked
                            Box(Modifier.size(48.dp).clip(CircleShape).background(if (lit) AndoTextPrimary else AndoSoft), contentAlignment = Alignment.Center) {
                                Icon(shortcut.icon, contentDescription = null, tint = if (lit) AndoBackground else AndoTextPrimary, modifier = Modifier.size(23.dp))
                            }
                            Text(
                                shortcut.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = AndoTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AndoSoft)
                    .clickable { onOpen(SettingsShortcut.ALL) }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(21.dp))
                Text(SettingsShortcut.ALL.label, style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary, modifier = Modifier.padding(start = 10.dp).weight(1f))
                Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(20.dp))
            }
        }
        SettingsGroup { ThemePicker() }
        SettingsGroup("Agentic Launcher") {
            SettingsNavRow(Icons.Filled.Palette, Color(0xFF7B5CFA), "Görünüm", "İkonlar, üst şerit, dock, duvar kağıdı") { onGo(SettingsSection.LOOK) }
            // How home stands now: what it shows, and how many apps are switched off.
            com.ando.launcher.data.HomeCards.version.value
            val off = com.ando.launcher.data.HomeCards.appsOffCount()
            SettingsNavRow(
                Icons.Filled.Home, Color(0xFF2470F0), "Ana ekran",
                (if (com.ando.launcher.data.HomeFeed.onlyWaiting.value) "Yalnızca seni bekleyenler" else "Her şey görünüyor") +
                    (if (off > 0) " · $off uygulama kapalı" else "") + " · kartlar ve ikonların yeri",
            ) { onGo(SettingsSection.HOME) }
            SettingsNavRow(
                Icons.Filled.CallToAction, Color(0xFFFF8A00), "Çubuklar",
                "Durum çubuğu: " + com.ando.launcher.data.StatusBarPref.mode.value.label +
                    (if (play) "" else " · dock " + if (DockShared.everywhere.value) "uygulamalarda da" else "yalnızca ana ekranda"),
            ) { onGo(SettingsSection.BARS) }
            SettingsNavRow(
                Icons.Filled.Lock, Color(0xFF1FA463), "Gizlilik",
                when {
                    play -> "İzinler · bu sürüm internete bağlanmaz"
                    com.ando.launcher.data.Privacy.onDeviceOnly.value -> "İzinler · tamamen cihazda: açık"
                    else -> "İzinler · tamamen cihazda: kapalı"
                },
            ) { onGo(SettingsSection.PRIVACY) }
            SettingsNavRow(Icons.Filled.Info, Color(0xFF8E8E93), "Hakkında", if (play) "Sürüm" else "Sürüm, güncelleme ve tanılama") { onGo(SettingsSection.ABOUT) }
        }
        VersionLine()
    }
}

/** One of Ayarlar's parts, opened from its first page (Görünüm has a page of its own, LookSettings). */
@Composable
fun SettingsSectionPage(section: SettingsSection, onOpenPermissions: () -> Unit = {}) {
    val play = com.ando.launcher.data.Privacy.playBuild
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (section) {
            SettingsSection.HOME -> {
                SettingsGroup("Kartlar") {
                    HomeFeedSetting()
                    HomeCardsSetting()
                    // Apps and kinds of notification left out from the cards' menus, to bring back.
                    MutedNotificationsSettings()
                }
                SettingsGroup("Yerleşim") { HomeLayoutSetting() }
            }
            SettingsSection.BARS -> {
                SettingsGroup { StatusBarSetting() }
                // The dock over apps needs screen reading, which the Play version does not have.
                if (!play) SettingsGroup { DockEverywherePicker() }
            }
            SettingsSection.PRIVACY -> SettingsGroup { PrivacySettings(onOpenPermissions) }
            SettingsSection.ABOUT -> SettingsGroup {
                UpdateRow()
                // Not in the Play version: it has no screen reading to look into.
                if (!play) DiagnosticsLine()
            }
            else -> Unit
        }
    }
}

/**
 * Ayarlar → Ana ekran → "Kart türleri": every app that has had cards, each with a switch, and
 * under it (a tap opens it) the kinds of card seen from it, each with a switch of its own.
 */
@Composable
private fun HomeCardsSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cards = com.ando.launcher.data.HomeCards
    // Read so that a choice redraws the list.
    cards.version.value
    val apps = cards.apps.value
    val everything = !com.ando.launcher.data.HomeFeed.onlyWaiting.value
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    Column(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
    ) {
        Text("Kart türleri", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
        Text(
            "Kapattığın uygulamanın hiçbir kartı ana ekrana gelmez. Uygulamaya dokun: altındaki türleri tek tek seç. Kapattıkların aramada durur." +
                if (everything) "" else " Dinlenenler, fotoğraflar gibi geçmiş türleri kapalı gelir; açarsan son 6 saattekiler görünür.",
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
            modifier = Modifier.padding(end = 6.dp, bottom = 6.dp),
        )
        if (apps.isEmpty()) {
            Text(
                "Henüz kart gelmedi. Kartlar geldikçe uygulamaları burada listelenir.",
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextTertiary,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
        }
        apps.forEach { app ->
            val on = cards.appShown(app.name)
            val expanded = open == app.name
            val shownKinds = app.kinds.filter { cards.kindShown(app.name, it, everything) }
            val turn by animateFloatAsState(if (expanded) 90f else 0f, label = "cardsArrow")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { open = if (expanded) null else app.name }
                    .padding(vertical = 6.dp),
            ) {
                Box(Modifier.alpha(if (on) 1f else 0.4f)) { AppGlyph(app.name, app.icon, app.iconRes, app.accent, 32.dp) }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(app.name, style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            !on -> "Kapalı"
                            shownKinds.isEmpty() -> "Hiçbir türü açık değil"
                            else -> shownKinds.joinToString(", ") { it.name }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = AndoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Filled.ArrowForward, contentDescription = if (expanded) "Türleri kapat" else "Türleri aç", tint = AndoTextTertiary, modifier = Modifier.size(18.dp).rotate(turn))
                androidx.compose.material3.Switch(
                    checked = on,
                    onCheckedChange = { cards.setApp(context, app.name, it) },
                    modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = app.name },
                )
            }
            if (expanded) {
                Column(Modifier.padding(start = 44.dp, bottom = 6.dp).alpha(if (on) 1f else 0.45f)) {
                    app.kinds.forEach { kind ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(kind.name, style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary)
                                if (!kind.usual && !everything) {
                                    Text("Geçmiş: açıkken son 6 saat", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
                                }
                            }
                            androidx.compose.material3.Switch(
                                checked = on && cards.kindShown(app.name, kind, everything),
                                enabled = on,
                                onCheckedChange = { cards.setKind(context, app.name, kind, it, everything) },
                                modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = kind.name },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** What a tap on the version does: asks for the permission to install where that is what waits, else looks for a new version now. */
private fun checkForUpdate(context: android.content.Context) {
    val updater = com.ando.launcher.update.Updater
    // A version waiting only for the permission to install: the tap opens that permission
    // (the phone's "install unknown apps" for Ando); the next tap installs.
    val asked = updater.needsPermission && !updater.canInstall(context) && runCatching {
        context.startActivity(
            android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                android.net.Uri.parse("package:" + context.packageName),
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
    if (!asked) updater.check(context.applicationContext, force = true)
}

/** Ayarlar → Hakkında: the version and how its update stands; a tap looks for a new one now. */
@Composable
private fun UpdateRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val status by com.ando.launcher.update.Updater.status.collectAsState()
    val version = androidx.compose.runtime.remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .clickable { checkForUpdate(context) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Agentic Launcher" + if (version.isNotEmpty()) " v$version" else "", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
            Text(
                status.ifEmpty { "Dokun: yeni sürüm var mı bakar" },
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextSecondary,
            )
        }
        Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(20.dp))
    }
}

/**
 * Ayarlar → "Tanılama": gathers why the AI apps' cards are or are not on home (see
 * RealContentRepository.diagnostics), copies it and opens the share sheet, to send to whoever is
 * looking into it. Nothing is sent anywhere by Ando itself.
 */
@Composable
private fun DiagnosticsLine() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .clickable(enabled = !busy) {
                busy = true
                val app = context.applicationContext
                kotlin.concurrent.thread(name = "ando-diagnostics") {
                    val report = runCatching { com.ando.launcher.data.RealContentRepository(app).diagnostics() }
                        .getOrElse { "Tanılama kurulamadı: $it" }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        busy = false
                        runCatching {
                            val clipboard = app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Ando tanılama", report))
                        }
                        runCatching {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, report)
                            app.startActivity(android.content.Intent.createChooser(send, "Tanılamayı paylaş").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Tanılama", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
            Text(
                if (busy) "Hazırlanıyor…" else "Claude kartları neden yok: durumu kopyalar ve paylaşma ekranını açar. Sohbet başlıklarının ilk sözcüklerini içerir",
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextSecondary,
            )
        }
        Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(20.dp))
    }
}

/** Ayarlar's last line: which version this is and how its update stands; a tap looks for a new one now. */
@Composable
private fun VersionLine() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val status by com.ando.launcher.update.Updater.status.collectAsState()
    val version = androidx.compose.runtime.remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Text(
        text = "Agentic Launcher" + (if (version.isNotEmpty()) " v$version" else "") + (if (status.isNotEmpty()) " · $status" else ""),
        style = MaterialTheme.typography.labelSmall,
        color = AndoTextTertiary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { checkForUpdate(context) }
            .padding(vertical = 10.dp),
    )
}

/**
 * Ayarlar: what Ando may use (İzinler) and what may leave the phone. "Tamamen cihazda" stops every
 * look-up and hand-off; the Play version has no internet at all, so there it is simply stated.
 */
@Composable
private fun PrivacySettings(onOpenPermissions: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val play = com.ando.launcher.data.Privacy.playBuild
    val onDevice = com.ando.launcher.data.Privacy.onDeviceOnly.value
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .clickable(onClick = onOpenPermissions)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(21.dp))
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text("İzinler", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
            Text("Her biri isteğe bağlı; ne işe yaradığı yanında yazar", style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary)
        }
        Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(20.dp))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .then(if (play) Modifier else Modifier.clickable { com.ando.launcher.data.Privacy.set(context, !onDevice) })
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(21.dp))
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text("Tamamen cihazda", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
            Text(
                when {
                    play -> "Bu sürüm internete hiç bağlanamaz; hiçbir şey telefondan çıkmaz"
                    onDevice -> "Hiçbir şey telefondan çıkmıyor: hava durumu, site ikonları, sesle Claude'a gönderme ve kendiliğinden güncelleme kapalı. Güncellemek için en alttaki sürüme dokun"
                    else -> "Ando'nun sunucusu yok, hiçbir şey toplanmaz. Açınca hava durumu, site ikonları, sesle Claude'a gönderme ve kendiliğinden güncelleme de kapanır"
                },
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextSecondary,
            )
        }
        if (!play) {
            androidx.compose.material3.Switch(
                checked = onDevice,
                onCheckedChange = { com.ando.launcher.data.Privacy.set(context, it) },
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * Ayarlar → "Durum çubuğu": Ando's own bar (the time, the battery) everywhere, the default; the
 * phone's own; or hidden (covered over apps by the strip with the app's name).
 */
@Composable
private fun StatusBarSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mode = com.ando.launcher.data.StatusBarPref.mode.value
    val play = com.ando.launcher.data.Privacy.playBuild
    Column(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Durum çubuğu", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
        Text(
            when (mode) {
                com.ando.launcher.data.StatusBarPref.Mode.ANDO ->
                    if (play) "Ana ekranda Ando'nun çubuğu: solda saat, sağda pil" else "Her yerde Ando'nun çubuğu: solda saat, sağda pil"
                com.ando.launcher.data.StatusBarPref.Mode.SYSTEM -> "Telefonun kendi çubuğu her yerde; ana ekranın üst satırı altında"
                com.ando.launcher.data.StatusBarPref.Mode.HIDDEN -> "Ana ekranda gizli, uygulamalarda üstü uygulamanın rengiyle örtülü"
            },
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            com.ando.launcher.data.StatusBarPref.Mode.values().forEach { option ->
                val picked = option == mode
                Text(
                    option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (picked) AndoBackground else AndoTextPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (picked) AndoTextPrimary else AndoCard)
                        .clickable { com.ando.launcher.data.StatusBarPref.set(context, option) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Ayarlar → "Ana ekran": only what waits for you (the default), or the whole timeline. */
@Composable
private fun HomeFeedSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val everything = !com.ando.launcher.data.HomeFeed.onlyWaiting.value
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .clickable { com.ando.launcher.data.HomeFeed.set(context, everything) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Her şeyi göster", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
            Text(
                if (everything) "Ana ekranda geçmiş de var: dinlediklerin, gezdiğin sayfalar, fotoğraflar, okunmuşlar"
                else "Ana ekranda senden bir şey bekleyenler (okunmamış mesaj ve e-posta, kod, cevapsız arama) ve son 6 saatte açtıkların var. Gerisi aramada",
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextSecondary,
            )
        }
        androidx.compose.material3.Switch(
            checked = everything,
            onCheckedChange = { com.ando.launcher.data.HomeFeed.set(context, it) },
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * Ayarlar → "İkonların yeri": home's two sets of icons, the app icons in colour and the plain
 * buttons, each at the top of the page or right above the dock; and which of the two is the upper
 * one where they stand together.
 */
@Composable
private fun HomeLayoutSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val layout = com.ando.launcher.data.HomeLayout
    val places = com.ando.launcher.data.HomeLayout.Place.values().toList()
    val together = layout.colored.value == layout.plain.value
    Column(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AndoSoft)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("İkonların yeri", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
        Text(
            "Renkli uygulama ikonları ve renksiz butonlar ana ekranda nerede dursun",
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
        )
        @Composable
        fun <T> Line(title: String, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = AndoTextSecondary, modifier = Modifier.padding(top = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                options.forEach { option ->
                    val picked = option == selected
                    Text(
                        label(option),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (picked) AndoBackground else AndoTextPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (picked) AndoTextPrimary else AndoCard)
                            .clickable { onPick(option) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Line("Renkli ikonlar", places, layout.colored.value, { it.label }) { layout.setColored(context, it) }
        Line("Renksiz ikonlar", places, layout.plain.value, { it.label }) { layout.setPlain(context, it) }
        Line("Üstte duran", listOf(true, false), layout.coloredFirst.value, { if (it) "Renkli ikonlar" else "Renksiz ikonlar" }) { layout.setColoredFirst(context, it) }
        Text(
            if (together) "İkisi aynı yerde: üstte duranı buradan seçersin"
            else "İkisi ayrı yerlerde; aynı yere alırsan üstte bu durur",
            style = MaterialTheme.typography.labelSmall,
            color = AndoTextTertiary,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** "Üst bar ikonları": outlined, solid, or solid in colour; each shown with the camera and messages. */
@Composable
private fun BarIconStylePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selected = BarIconStyleStore.current.value
    Text(
        "Üst bar ikonları",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BarIconStyle.values().forEach { style ->
            val isSelected = style == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) AndoSoft else Color.Transparent)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .clickable { BarIconStyleStore.set(context, style) }
                    .padding(vertical = 8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(30.dp)) {
                    BarGlyph("camera", Color(0xFF7B5CFA), style, Modifier.size(24.dp))
                    BarGlyph("sms_new", Color(0xFF1FA463), style, Modifier.size(24.dp))
                }
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isSelected) AndoTextPrimary else AndoTextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * The frame behind the top bar icons: its shape (round, rounded square, none) and what it is made
 * of (card colour, glass, the icon's own colour), each choice shown as camera + messages on it.
 */
@Composable
private fun BarFramePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shape = BarFrameStore.shape.value
    val fill = BarFrameStore.fill.value
    val style = BarIconStyleStore.current.value
    @Composable
    fun Sample(s: BarFrameShape, f: BarFrameFill) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(36.dp)) {
            listOf("camera" to Color(0xFF7B5CFA), "sms_new" to Color(0xFF1FA463)).forEach { (id, accent) ->
                Box(Modifier.size(34.dp).then(barFrame(accent, shape = s, fill = f)), contentAlignment = Alignment.Center) {
                    BarGlyph(id, accent, style, Modifier.size(18.dp), tile = BarFrameStore.tile(accent, s, f))
                }
            }
        }
    }
    @Composable
    fun <T> Choices(title: String, options: List<T>, selected: T, label: (T) -> String, sample: @Composable (T) -> Unit, onPick: (T) -> Unit) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val isSelected = option == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) AndoSoft else Color.Transparent)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                        .clickable { onPick(option) }
                        .padding(vertical = 8.dp),
                ) {
                    sample(option)
                    Text(
                        label(option),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isSelected) AndoTextPrimary else AndoTextSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
    Choices("Üst bar ikon zemini", BarFrameShape.values().toList(), shape, { it.label }, { Sample(it, fill) }) {
        BarFrameStore.setShape(context, it)
    }
    if (shape != BarFrameShape.NONE) {
        Choices("Zemin dokusu", BarFrameFill.values().toList(), fill, { it.label }, { Sample(shape, it) }) {
            BarFrameStore.setFill(context, it)
        }
    }
    if (shape != BarFrameShape.NONE && fill == BarFrameFill.GLASS) {
        val dark = BarFrameStore.glassDark.value
        Choices("Cam tonu", listOf(false, true), dark, { if (it) "Koyu" else "Açık" }, { d ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(36.dp)) {
                listOf("camera" to Color(0xFF7B5CFA), "sms_new" to Color(0xFF1FA463)).forEach { (id, accent) ->
                    Box(Modifier.size(34.dp).then(barFrame(accent, shape = shape, fill = fill, glassDark = d)), contentAlignment = Alignment.Center) {
                        BarGlyph(id, accent, style, Modifier.size(18.dp))
                    }
                }
            }
        }) { BarFrameStore.setGlassDark(context, it) }
        Text(
            "Cam saydamlığı",
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
        )
        var opacity by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(BarFrameStore.glassOpacity.value) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text("Saydam", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
            androidx.compose.material3.Slider(
                value = opacity,
                onValueChange = {
                    opacity = it
                    BarFrameStore.glassOpacity.value = it
                },
                onValueChangeFinished = { BarFrameStore.setGlassOpacity(context, opacity) },
                valueRange = 0f..1f,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = AndoTextPrimary,
                    activeTrackColor = AndoTextPrimary,
                    inactiveTrackColor = AndoSoft,
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            Text("Dolu", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
        }
    }
}

/** Ayarlar → Tema: light, dark, or changing with the day (the default). */
@Composable
private fun ThemePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selected = com.ando.launcher.ui.theme.ThemeStore.mode
    Text(
        "Tema",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        com.ando.launcher.ui.theme.ThemeMode.values().forEach { mode ->
            val isSelected = mode == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) AndoSoft else Color.Transparent)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .clickable { com.ando.launcher.ui.theme.ThemeStore.set(context, mode) }
                    .padding(vertical = 10.dp),
            ) {
                // A little round picture: white, black, or half and half with a sun and moon line.
                androidx.compose.foundation.Canvas(Modifier.size(34.dp)) {
                    val r = size.minDimension / 2f
                    val light = Color(0xFFF4F4F7)
                    val dark = Color(0xFF16161B)
                    when (mode) {
                        com.ando.launcher.ui.theme.ThemeMode.LIGHT -> drawCircle(light, r)
                        com.ando.launcher.ui.theme.ThemeMode.DARK -> drawCircle(dark, r)
                        com.ando.launcher.ui.theme.ThemeMode.AUTO -> {
                            drawArc(light, 90f, 180f, true)
                            drawArc(dark, -90f, 180f, true)
                        }
                    }
                    drawCircle(Color(0x33888890), r - 0.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
                Text(
                    mode.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isSelected) AndoTextPrimary else AndoTextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** Ayarlar → Görünüm: how the icons, the strip and the colours look. */
@Composable
fun LookSettings() {
    // One part open at a time, the top icons first: less to take in at once.
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val dockTab = com.ando.launcher.notifications.StripStyle.editingDock.value
    val inApp = com.ando.launcher.notifications.StripStyle.editingApp.value && !dockTab
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (inApp) {
            Text(
                "Uygulamaların içindeki üst şerit; buradaki seçimler yalnız ona uygulanır.",
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (!inApp && !dockTab) LookSection(0, open, { open = it }, "Üst ikonlar", "Stil, zemin ve cam", Color(0xFF7B5CFA), Icons.Filled.Widgets) {
            BarIconStylePicker()
            BarFramePicker()
        }
        if (dockTab) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(AndoCard)
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 16.dp),
            ) {
                ActionIconStylePicker()
                DockStylePicker()
                Text(
                    "Dock, ana ekrandaki ikinci sıra (kısayollar) ile aynı ikon setindedir; ana ekranda ve uygulamaların içinde aynı görünür.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AndoTextTertiary,
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                )
            }
        }
        if (!dockTab) LookSection(2, open, { open = it }, "Üst şerit", "Renk, köşeler, saat", Color(0xFFFF8A00), Icons.Filled.BrightnessMedium) {
            StripStylePicker()
        }
        if (!inApp && !dockTab) LookSection(3, open, { open = it }, "Kısayollar", "Ana ekrandaki ikon seti", Color(0xFF2470F0), Icons.Filled.Bolt) {
            ActionIconStylePicker()
        }
        if (!inApp && !dockTab) LookSection(5, open, { open = it }, "Duvar kağıdı", "Resim, saydamlık ve geçiş", Color(0xFF1FA463), Icons.Filled.Wallpaper) {
            WallpaperPicker()
        }
        LookDefaults()
    }
}

/** Keep the look now chosen (both themes) as the default, go back to it, or copy it as text. */
@Composable
private fun LookDefaults() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var hasDefault by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(LookProfiles.hasDefault(context)) }
    var note by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(AndoSoft)
            .padding(14.dp),
    ) {
        Text("Varsayılan görünüm", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
        Text(
            "Açık ve koyu temadaki şu anki seçimlerin birlikte saklanır.",
            style = MaterialTheme.typography.labelMedium,
            color = AndoTextSecondary,
        )
        @Composable
        fun Action(label: String, filled: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (filled) AndoTextPrimary else Color.Transparent)
                    .border(1.dp, AndoTextPrimary.copy(alpha = if (enabled) 0.5f else 0.15f), RoundedCornerShape(14.dp))
                    .clickable(enabled = enabled, onClick = onClick)
                    .padding(vertical = 12.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        filled -> com.ando.launcher.ui.theme.AndoBackground
                        enabled -> AndoTextPrimary
                        else -> AndoTextTertiary
                    },
                )
            }
        }
        Action("Şu anki görünümü varsayılan yap", filled = true) {
            LookProfiles.saveAsDefault(context)
            hasDefault = true
            note = "Varsayılan olarak saklandı"
        }
        Action("Varsayılana dön", filled = false, enabled = hasDefault) {
            LookProfiles.resetToDefault(context)
            note = "Varsayılan görünüme dönüldü"
        }
        Action("Ayarları kopyala", filled = false) {
            val clip = context.getSystemService(android.content.ClipboardManager::class.java)
            clip?.setPrimaryClip(android.content.ClipData.newPlainText("Agentic Launcher görünüm", LookProfiles.export(context)))
            note = "Kopyalandı"
        }
        if (note.isNotEmpty()) {
            Text(note, style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/**
 * One part of Görünüm: a soft coloured badge, a title and a hint; a tap opens it (closing the
 * others) with a gentle spring, the arrow turning.
 */
@Composable
private fun LookSection(
    index: Int,
    open: Int,
    onOpen: (Int) -> Unit,
    title: String,
    hint: String,
    tint: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    val expanded = open == index
    val turn by animateFloatAsState(if (expanded) 90f else 0f, label = "lookArrow")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(AndoCard)
            .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(if (expanded) -1 else index) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.16f)),
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = AndoTextPrimary)
                Text(hint, style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary)
            }
            Icon(
                Icons.Filled.ArrowForward,
                contentDescription = null,
                tint = AndoTextTertiary,
                modifier = Modifier.size(20.dp).rotate(turn),
            )
        }
        if (expanded) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 16.dp)) { content() }
        }
    }
}

/** Görünüm: setting the look on home or the one over apps (the strip and the dock there). */
@Composable
fun LookPlaceTarget() {
    val style = com.ando.launcher.notifications.StripStyle
    val place = when {
        style.editingDock.value -> 2
        style.editingApp.value -> 1
        else -> 0
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(AndoCard)
            .padding(5.dp),
    ) {
        listOf(0 to "Ana ekran", 1 to "Uygulama içi", 2 to "Dock").forEach { (tab, label) ->
            val selected = tab == place
            val bg by androidx.compose.animation.animateColorAsState(if (selected) AndoTextPrimary else Color.Transparent, label = "lookPlace")
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .clickable {
                        style.editingApp.value = tab == 1
                        style.editingDock.value = tab == 2
                    }
                    .padding(vertical = 11.dp),
            ) {
                Icon(
                    when (tab) {
                        0 -> Icons.Filled.Home
                        1 -> Icons.Filled.Widgets
                        else -> Icons.Filled.CheckCircle
                    },
                    contentDescription = null,
                    tint = if (selected) AndoBackground else AndoTextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    label,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (selected) AndoBackground else AndoTextSecondary,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/**
 * Görünüm sets two looks at once: one for the light theme, one for the dark. This switch picks
 * which one is being set, and shows it (the whole screen turns to that theme meanwhile); the
 * theme chosen in Ayarlar then always wears the look last set for it.
 */
@Composable
fun LookThemeTarget() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val editingDark = com.ando.launcher.ui.theme.AndoPalette.dark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(AndoCard)
            .padding(5.dp),
    ) {
        listOf(false to "Açık tema", true to "Koyu tema").forEach { (dark, label) ->
            val selected = dark == editingDark
            val bg by androidx.compose.animation.animateColorAsState(if (selected) AndoTextPrimary else Color.Transparent, label = "lookTarget")
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .clickable {
                        com.ando.launcher.ui.theme.ThemeStore.previewDark = dark
                        com.ando.launcher.ui.LookProfiles.switchTo(context, dark)
                    }
                    .padding(vertical = 11.dp),
            ) {
                Icon(
                    if (dark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                    contentDescription = null,
                    tint = if (selected) AndoBackground else AndoTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (selected) AndoBackground else AndoTextSecondary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
    Text(
        "İkisini ayrı ayrı ayarla; tema değişince seçtiğin görünüm gelir.",
        style = MaterialTheme.typography.labelSmall,
        color = AndoTextTertiary,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp),
    )
}

/** Alt dock: clear crystal glass, or the same frame as the top icons. */
@Composable
private fun DockMatchPicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val match = DockShared.matchTop.value
    Text(
        "Dock butonları",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf(false to "Kristal cam", true to "Üst ikonlarla aynı").forEach { (value, label) ->
            val isSelected = value == match
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) AndoSoft else Color.Transparent)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .clickable {
                        DockShared.setMatchTop(context, value)
                        AppDockLook.setMatchTop(context, value)
                    }
                    .padding(vertical = 10.dp),
            ) {
                Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
                    if (value) {
                        Box(Modifier.size(38.dp).then(barFrame(Color(0xFF25D366))), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(20.dp).clip(CircleShape).background(Color(0xFF25D366)))
                        }
                    } else {
                        // A small crystal bead.
                        androidx.compose.foundation.Canvas(Modifier.size(38.dp)) {
                            val r = size.minDimension / 2f
                            drawCircle(Color.White.copy(alpha = if (com.ando.launcher.ui.theme.AndoPalette.dark) 0.06f else 0.4f), r)
                            drawCircle(
                                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent)),
                                r,
                            )
                            drawCircle(Color.White.copy(alpha = 0.7f), r - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
                            drawCircle(Color(0xFF25D366), r * 0.5f)
                        }
                    }
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isSelected) AndoTextPrimary else AndoTextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** A row of choices, the chosen one filled. */
@Composable
private fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) AndoTextPrimary else AndoSoft)
                    .clickable { onPick(option) }
                    .padding(vertical = 9.dp),
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) AndoBackground else AndoTextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** "Alt bar ikonları": the browser and phone at the bottom as the real apps' icons, or as line icons. */
@Composable
private fun BottomIconStylePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selected = BottomIconStyleStore.current.value
    // The phone's browser, to show what "Orijinal" looks like.
    val browserIcon = androidx.compose.runtime.remember {
        runCatching {
            val pm = context.packageManager
            val pkg = pm.resolveActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            )?.activityInfo?.packageName?.takeUnless { it == "android" } ?: return@runCatching null
            pm.getApplicationIcon(pkg).toImageBitmap()
        }.getOrNull()
    }
    Text(
        "Alt bar ikonları",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        BottomIconStyle.values().forEach { style ->
            val isSelected = style == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) AndoSoft else Color.Transparent)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .clickable {
                        BottomIconStyleStore.set(context, style)
                        AppDockLook.setBottomStyle(context, style)
                    }
                    .padding(vertical = 8.dp),
            ) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    if (style == BottomIconStyle.ORIGINAL && browserIcon != null) {
                        Image(browserIcon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(30.dp).clip(CircleShape))
                    } else {
                        ActionIcon("web", Color(0xFF1A73E8), if (style == BottomIconStyle.LINE) ActionIconStyle.LINE else ActionIconStyle.COLOR, enabled = true, contentDescription = null, box = 30.dp, glyph = 24.dp)
                    }
                }
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isSelected) AndoTextPrimary else AndoTextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** "Aksiyon ikonları": the icon sets, each shown with its camera; tap one to use it. */
@Composable
private fun ActionIconStylePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selected = ActionIconStyleStore.current.value
    // The phone's camera app, to show what the "Uygulama" set looks like.
    val cameraIcon = androidx.compose.runtime.remember {
        runCatching {
            val pm = context.packageManager
            val pkg = pm.resolveActivity(android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.takeUnless { it == "android" } ?: return@runCatching null
            pm.getApplicationIcon(pkg).toImageBitmap()
        }.getOrNull()
    }
    Text(
        "Aksiyon ikonları",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        ActionIconStyle.values().forEach { style ->
            val isSelected = style == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) AndoSoft else Color.Transparent)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .clickable { ActionIconStyleStore.set(context, style) }
                    .padding(vertical = 8.dp),
            ) {
                ActionIcon("camera", Color(0xFF7B5CFA), style, enabled = true, contentDescription = null, box = 40.dp, glyph = 34.dp, appIcon = cameraIcon)
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isSelected) AndoTextPrimary else AndoTextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** Things you'd *do* (take a photo, add an event…) as a 3-column grid of tiles. */
@Composable
fun QuickActionsGrid(
    actions: List<QuickAction>,
    onGrantPermission: (String) -> Unit,
    /** 1 = shown, 0 = tucked away; read only while drawing. The icons follow it one after another, left to right. */
    reveal: () -> Float = { 1f },
    /** Held and dragged, a button changes places; the new order (ids) when it is let go. */
    onReorder: ((List<String>) -> Unit)? = null,
    /** The row stands above the dock: tucking away, its icons drop toward it instead of lifting. */
    sink: Boolean = false,
) {
    val lift = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() } * if (sink) -1f else 1f
    val view = androidx.compose.ui.platform.LocalView.current
    // All in one row across, no frames: the icons themselves grow to fill the width, evenly spaced.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val row = actions.take(8)
        val n = row.size.coerceAtLeast(1)
        // A little smaller than the full width allows, with more room between them.
        val gap = 18.dp
        val box = minOf(56.dp, (maxWidth - gap * (n - 1)) / n)
        // The dock below takes on the same size and spacing.
        val spread = if (n > 1) (maxWidth - box * n) / (n - 1) else gap
        androidx.compose.runtime.SideEffect {
            if (DockShared.rowBox.value != box) DockShared.rowBox.value = box
            if (DockShared.rowGap.value != spread) DockShared.rowGap.value = spread
        }
        val step = with(androidx.compose.ui.platform.LocalDensity.current) { (box + spread).toPx() }
        // While one is dragged, the row follows the order as it is being changed.
        val ids = row.map { it.id }
        var working by androidx.compose.runtime.remember(ids) { androidx.compose.runtime.mutableStateOf(ids) }
        var dragging by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        var dragX by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        val byId = row.associateBy { it.id }
        Row(
            horizontalArrangement = if (n > 1) Arrangement.SpaceBetween else Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            working.mapNotNull { byId[it] }.forEachIndexed { i, action ->
                val missing = action.missingPermission
                val held = dragging == action.id
                val grow by androidx.compose.animation.core.animateFloatAsState(if (held) 1.14f else 1f, label = "hold")
                Box(
                    modifier = Modifier
                        .zIndex(if (held) 1f else 0f)
                        .graphicsLayer {
                            // A wave: each icon starts a little after the one to its left.
                            val p = reveal()
                            // Shown, every icon rests at its own size; only the spring's overshoot swells them.
                            val wave = (p.coerceAtMost(1f) * 1.5f - 0.5f * i / (n - 1).coerceAtLeast(1)).coerceAtMost(1f)
                            val local = wave + (p - 1f).coerceIn(0f, 0.15f)
                            val shown = local.coerceIn(0f, 1f)
                            alpha = shown * shown
                            val sc = (0.55f + 0.45f * local.coerceAtLeast(0f)) * grow
                            scaleX = sc
                            scaleY = sc
                            translationY = -(1f - shown) * lift
                            if (held) translationX = dragX
                        }
                        .size(box)
                        .clip(RoundedCornerShape(box * 0.28f))
                        .clickable { if (missing != null) onGrantPermission(missing) else action.onClick() }
                        .then(
                            if (onReorder == null) Modifier else Modifier.pointerInput(action.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragging = action.id
                                        dragX = 0f
                                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                    },
                                    onDrag = { change: androidx.compose.ui.input.pointer.PointerInputChange, amount: androidx.compose.ui.geometry.Offset ->
                                        change.consume()
                                        dragX += amount.x
                                        val list = working.toMutableList()
                                        val at = list.indexOf(action.id)
                                        // Past half a place: it swaps with its neighbour.
                                        if (dragX > step / 2 && at < list.lastIndex) {
                                            list[at] = list[at + 1]; list[at + 1] = action.id
                                            working = list
                                            dragX -= step
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                        } else if (dragX < -step / 2 && at > 0) {
                                            list[at] = list[at - 1]; list[at - 1] = action.id
                                            working = list
                                            dragX += step
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        Unit
                                    },
                                    onDragEnd = {
                                        dragging = null
                                        dragX = 0f
                                        if (working != ids) onReorder(working)
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        dragX = 0f
                                    },
                                )
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // Icon only: the label is kept for screen readers. A faded icon means a permission is missing.
                    // A category button shows the real icon of the app it opens, as the dock does.
                    val picked = action.appIcon
                    if (action.appPicked && picked != null) {
                        androidx.compose.foundation.Image(
                            picked,
                            contentDescription = action.label,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            // The app's icon fills its box: the top bar's buttons are this size too.
                            modifier = Modifier.size(box).clip(RoundedCornerShape(28)),
                        )
                    } else ActionIcon(
                        id = action.id,
                        accent = action.accent,
                        style = ActionIconStyleStore.current.value,
                        enabled = missing == null,
                        contentDescription = if (missing != null) "${action.label} (izin gerekli)" else action.label,
                        box = box,
                        glyph = box * 0.76f,
                        appIcon = action.appIcon,
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionBanner(missing: List<PermissionItem>, onGrant: (String) -> Unit, onMore: () -> Unit) {
    // Only the one access the home needs is asked for here; everything else is asked when a
    // feature first needs it, or from Ayarlar → İzinler.
    if (missing.none { it.id == com.ando.launcher.data.NOTIFICATION_ACCESS }) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AndoSoft)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFF2542D)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text("Bildirimler kart olsun", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
                Text(
                    "Mesajlar, müzik ve canlı etkinlikler burada toplanır. Okunanlar telefonda kalır, hiçbir yere gönderilmez.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AndoTextSecondary,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            if (missing.size > 1) {
                Text(
                    "Diğer izinler",
                    style = MaterialTheme.typography.labelLarge,
                    color = AndoTextSecondary,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onMore).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            Pill("Aç", background = AndoTextPrimary, content = AndoBackground, onClick = { onGrant(com.ando.launcher.data.NOTIFICATION_ACCESS) })
        }
    }
}

/**
 * Home's note that screen reading is switched on but not running: the AI apps' cards and sending
 * from a card stop without a word otherwise. The button opens the phone's accessibility settings.
 */
@Composable
fun ReaderStalledBanner(onOpen: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AndoSoft)
            .padding(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Sohbet içeriği çalışmıyor", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
            Text(
                "Telefon servisi durdurmuş: Claude kartları ve karttan gönderme çalışmaz. Erişilebilirlik ayarında Agentic Launcher'ı kapatıp yeniden aç.",
                style = MaterialTheme.typography.bodySmall,
                color = AndoTextSecondary,
            )
        }
        Pill("Ayarı aç", background = AndoTextPrimary, content = AndoBackground, modifier = Modifier.padding(start = 10.dp), onClick = onOpen)
    }
}

/** Full-screen list of everything Ando can use, each one grantable in a single tap. */
@Composable
fun PermissionCenter(
    items: List<PermissionItem>,
    notificationAccessMissing: Boolean,
    onGrant: (String) -> Unit,
    onGrantAll: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onClose: () -> Unit,
) {
    val granted = items.count { it.granted }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AndoBackground)
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)) {
            RoundButton(Icons.Filled.ArrowBack, AndoCard, tint = AndoTextPrimary, description = "Geri", onClick = onClose)
            Text("İzinler", style = MaterialTheme.typography.headlineSmall, color = AndoTextPrimary, modifier = Modifier.padding(start = 12.dp).weight(1f))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item {
                FeedCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (granted == items.size) "Her şey hazır" else "$granted / ${items.size} açık",
                                style = MaterialTheme.typography.titleLarge,
                                color = AndoTextPrimary,
                            )
                            Text(
                                if (granted == items.size) "Tüm izinler açık." else "Eksikleri tek tek ya da sırayla açabilirsin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AndoTextSecondary,
                            )
                        }
                        if (granted < items.size) {
                            Pill("Sırayla hepsini aç", Icons.Filled.Bolt, background = AndoTextPrimary, content = AndoBackground, onClick = onGrantAll)
                        }
                    }
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(AndoSoft)) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(if (items.isEmpty()) 0f else granted.toFloat() / items.size)
                                .clip(CircleShape)
                                .background(AndoGreen),
                        )
                    }
                }
            }
            item {
                FeedCard(padding = 6.dp) {
                    items.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(enabled = !item.granted) { onGrant(item.id) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            if (item.granted) {
                                IconTile(item.icon, AndoGreen, size = 42.dp)
                            } else {
                                IconTile(item.icon, item.accent, size = 42.dp)
                            }
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
                                Text(item.description, style = MaterialTheme.typography.bodySmall, color = AndoTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (item.granted) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Açık", tint = AndoGreen, modifier = Modifier.size(26.dp))
                            } else {
                                Pill("Aç") { onGrant(item.id) }
                            }
                        }
                    }
                }
            }
            if (notificationAccessMissing) {
                item {
                    FeedCard(onClick = onOpenAppInfo) {
                        Text("Bildirim düğmesi gri mi?", style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary)
                        Text(
                            "Agentic Launcher mağaza dışından kurulduğu için Android bunu kısıtlayabilir. Uygulama bilgisi → sağ üstteki ⋮ → \"Kısıtlanmış ayarlara izin ver\" adımından sonra tekrar dene.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AndoTextSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Pill("Uygulama bilgisini aç", Icons.Filled.ArrowForward, modifier = Modifier.padding(top = 12.dp), onClick = onOpenAppInfo)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/**
 * Shown on return from Settings when Android kept an access from being turned on because Ando was
 * installed from a file, not from a store: the three taps that lift it, one button to the first.
 */
@Composable
fun RestrictedSettingsHelp(what: String, onOpenAppInfo: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(AndoBackground)
                .padding(22.dp),
        ) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(28.dp))
            Text(
                "Android $what iznini durdurdu",
                style = MaterialTheme.typography.titleMedium,
                color = AndoTextPrimary,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                "Ando mağaza dışından kurulduğu için Android bir kez onay istiyor. Mağazadan kurulunca bu adım olmaz.",
                style = MaterialTheme.typography.bodySmall,
                color = AndoTextSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
            listOf(
                "Aşağıdaki tuşla uygulama bilgisini aç",
                "Sağ üstteki ⋮ menüsüne dokun",
                "\"Kısıtlı ayarlara izin ver\" seç",
                "Geri gel; $what bu kez açılır",
            ).forEachIndexed { i, step ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (i == 0) 16.dp else 10.dp)) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(AndoSoft), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = AndoTextPrimary)
                    }
                    Text(step, style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary, modifier = Modifier.padding(start = 12.dp))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            ) {
                Text(
                    "Sonra",
                    style = MaterialTheme.typography.labelLarge,
                    color = AndoTextSecondary,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Pill("Uygulama bilgisini aç", background = AndoTextPrimary, content = AndoBackground, onClick = onOpenAppInfo)
            }
        }
    }
}

/** WhatsApp's "en sık yazışılanlar" — pinned, since it's a frequency stat, not a timed event. */
@Composable
fun ContactsStrip(contacts: List<ContactAvatar>) {
    Column {
        val context = androidx.compose.ui.platform.LocalContext.current
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(contacts, key = { it.name }) { contact ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(76.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = { contact.onClick() },
                            // Long press: where this picture came from, or why there is none.
                            onLongClick = {
                                android.widget.Toast.makeText(context, "${contact.name}: ${contact.pictureSource}", android.widget.Toast.LENGTH_LONG).show()
                            },
                        ),
                ) {
                    Avatar(contact.avatar, contact.name, Color(0xFF1FB655), size = 68.dp)
                    Text(
                        contact.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = AndoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/** The phone's auto-rotate switch. Changing it needs Android's "modify system settings" access. */
object RotationLock {
    fun isLocked(context: android.content.Context): Boolean = runCatching {
        android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION) == 0
    }.getOrDefault(false)

    /** Flips the lock and returns the new state, or asks for the access first (and returns null). */
    fun toggle(context: android.content.Context): Boolean? {
        if (!android.provider.Settings.System.canWrite(context)) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + context.packageName))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return null
        }
        val lock = !isLocked(context)
        return runCatching {
            android.provider.Settings.System.putInt(context.contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION, if (lock) 0 else 1)
            lock
        }.getOrNull()
    }
}

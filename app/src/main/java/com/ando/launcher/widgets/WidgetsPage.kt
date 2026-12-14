package com.ando.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ando.launcher.ui.RoundButton
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoRed
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The page of widgets: the phone's own widgets, stacked; "+" adds one, the pencil edits the stack. */
@Composable
fun WidgetsPage(host: AppWidgetHost, onAdd: (AppWidgetProviderInfo) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val ids by WidgetStore.ids
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AndoBackground)
            .pointerInput(Unit) { detectTapGestures { } }
            // A sideways swipe, either way, closes the page (not while widgets are being arranged).
            .pointerInput(editing, picking) {
                if (editing || picking) return@pointerInput
                val threshold = 90.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (kotlin.math.abs(dx) > threshold && kotlin.math.abs(dx) > 2 * kotlin.math.abs(dy)) {
                            onClose()
                            break
                        }
                    }
                }
            }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)) {
            if (picking) {
                RoundButton(Icons.Filled.ArrowBack, AndoCard, tint = AndoTextPrimary, description = "Geri") { picking = false }
            }
            if (picking) {
                Text(
                    "Widget ekle",
                    style = MaterialTheme.typography.headlineSmall,
                    color = AndoTextPrimary,
                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                )
            } else {
                // In place of a title: the weather now, then the day and the date.
                val context = androidx.compose.ui.platform.LocalContext.current
                val weatherVersion by com.ando.launcher.data.WeatherStore.version.collectAsState()
                val weather = androidx.compose.runtime.remember(weatherVersion) { com.ando.launcher.data.WeatherStore.current(context) }
                val today = androidx.compose.runtime.remember {
                    java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale("tr")).format(java.util.Date())
                        .replaceFirstChar { it.titlecase(java.util.Locale("tr")) }
                }
                // A big picture of the weather left of the words.
                if (weather != null) {
                    com.ando.launcher.ui.WeatherIllustration(weather.code, weather.isDay, Modifier.size(60.dp))
                }
                androidx.compose.foundation.layout.Column(Modifier.padding(start = if (weather != null) 10.dp else 4.dp).weight(1f)) {
                    Text(
                        if (weather != null) "${weather.temperature}° · ${weather.condition}" else today,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AndoTextPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (weather != null) {
                        Text(
                            today,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AndoTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (!picking) {
                if (ids.isNotEmpty()) {
                    RoundButton(
                        if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                        if (editing) AndoTextPrimary else AndoCard,
                        tint = if (editing) AndoBackground else AndoTextPrimary,
                        description = if (editing) "Bitti" else "Düzenle",
                    ) { editing = !editing }
                    Box(Modifier.size(8.dp))
                }
                RoundButton(Icons.Filled.Add, AndoCard, tint = AndoTextPrimary, description = "Widget ekle") {
                    editing = false
                    picking = true
                }
                Box(Modifier.size(8.dp))
                RoundButton(Icons.Filled.Close, AndoCard, tint = AndoTextPrimary, description = "Kapat") { onClose() }
            }
        }
        if (picking) {
            WidgetPicker { info ->
                picking = false
                onAdd(info)
            }
        } else if (ids.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Henüz widget yok. Eklemek için sağ üstteki + düğmesine dokun.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AndoTextSecondary,
                )
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val pageWidth = maxWidth
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                    verticalArrangement = Arrangement.spacedBy(GAP),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                ) {
                    ids.forEach { id ->
                        key(id) { HostedWidget(host, id, editing, pageWidth) }
                    }
                }
            }
        }
    }
}

private val GAP = 12.dp

/** Width of a widget taking [fraction] of a row, with the gaps between widgets accounted for. */
private fun widthFor(fraction: Float, page: Dp): Dp = (page + GAP) * fraction - GAP

/**
 * One placed widget. Its width is a quarter, half, three quarters or all of the row; its height
 * is free. While editing, the corner handle resizes it (within what its app allows), the arrows
 * move it, and X removes it.
 */
@Composable
private fun HostedWidget(host: AppWidgetHost, id: Int, editing: Boolean, page: Dp) {
    val context = LocalContext.current
    val info = remember(id) { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) } ?: return
    val density = LocalDensity.current
    val saved = WidgetStore.sizes.value[id]
    val defaultHeight = with(density) { info.minHeight.toDp() }.coerceAtLeast(110.dp)
    val widthFraction = saved?.first ?: 1f
    val heightDp = saved?.second?.dp ?: defaultHeight

    val resizesH = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
    val resizesV = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
    val minW = with(density) { (if (resizesH) info.minResizeWidth else info.minWidth).toDp() }.coerceAtLeast(40.dp)
    val minH = with(density) { (if (resizesV) info.minResizeHeight else info.minHeight).toDp() }.coerceAtLeast(40.dp)

    // Live size while the handle is dragged; snapped and saved when let go.
    var dragW by remember(id) { mutableStateOf<Dp?>(null) }
    var dragH by remember(id) { mutableStateOf<Dp?>(null) }
    val width = dragW ?: widthFor(widthFraction, page)
    val height = dragH ?: heightDp

    Box(Modifier.size(width, height)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(AndoCard),
        ) {
            AndroidView(
                factory = { ctx -> host.createView(ctx, id, info).apply { setPadding(0, 0, 0, 0) } },
                update = { view ->
                    val w = width.value
                    val h = height.value
                    runCatching {
                        if (Build.VERSION.SDK_INT >= 31) {
                            view.updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
                        } else {
                            @Suppress("DEPRECATION")
                            view.updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (editing) {
            // While editing, the widget itself does not take taps.
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(AndoBackground.copy(alpha = 0.25f))
                    .pointerInput(Unit) { detectTapGestures { } },
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            ) {
                RoundButton(Icons.Filled.KeyboardArrowLeft, AndoCard, tint = AndoTextPrimary, size = 34.dp, description = "Öne al") { WidgetStore.move(context, id, -1) }
                RoundButton(Icons.Filled.KeyboardArrowRight, AndoCard, tint = AndoTextPrimary, size = 34.dp, description = "Arkaya al") { WidgetStore.move(context, id, 1) }
            }
            RoundButton(
                Icons.Filled.Close, AndoRed, size = 34.dp, description = "Kaldır",
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) { WidgetStore.remove(context, host, id) }
            if (resizesH || resizesV) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(40.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(AndoTextPrimary)
                        .pointerInput(id, page, widthFraction, heightDp) {
                            detectDragGestures(
                                onDragStart = {
                                    dragW = widthFor(widthFraction, page)
                                    dragH = heightDp
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    if (resizesH) dragW = ((dragW ?: width) + amount.x.toDp()).coerceIn(minW, page)
                                    if (resizesV) dragH = ((dragH ?: height) + amount.y.toDp()).coerceIn(minH, 900.dp)
                                },
                                onDragEnd = {
                                    val w = dragW ?: width
                                    // Snap the width to quarters of the row, never below what the widget needs.
                                    var fraction = (((w + GAP) / (page + GAP)) * 4f).let { kotlin.math.round(it) / 4f }.coerceIn(0.25f, 1f)
                                    while (fraction < 1f && widthFor(fraction, page) < minW) fraction += 0.25f
                                    val h = (dragH ?: height).value.let { kotlin.math.round(it / 8f) * 8f }
                                    WidgetStore.resize(context, id, if (resizesH) fraction else widthFraction, h)
                                    dragW = null
                                    dragH = null
                                },
                                onDragCancel = {
                                    dragW = null
                                    dragH = null
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(Icons.Filled.OpenInFull, contentDescription = "Boyutlandır", tint = AndoBackground, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private class ProviderRow(val info: AppWidgetProviderInfo, val label: String, val app: String, val preview: ImageBitmap?)

/** Every widget the phone's apps offer, by app. */
@Composable
private fun WidgetPicker(onPick: (AppWidgetProviderInfo) -> Unit) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<ProviderRow>?>(null) }
    LaunchedEffect(Unit) {
        rows = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val dpi = context.resources.displayMetrics.densityDpi
            AppWidgetManager.getInstance(context).installedProviders.mapNotNull { info ->
                // A widget whose preview or name fails to load is still listed.
                val pkg = info.provider.packageName
                val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                val label = runCatching { info.loadLabel(pm) }.getOrNull()?.takeIf { it.isNotBlank() } ?: app
                val preview = runCatching { (info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi))?.toPreview() }.getOrNull()
                ProviderRow(info, label, app, preview)
            }.sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
        }
    }
    var query by remember { mutableStateOf("") }
    // Search by widget or app name.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(50))
            .background(AndoCard)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        androidx.compose.material3.Icon(Icons.Filled.Search, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(20.dp))
        Box(Modifier.padding(start = 10.dp).weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Widget ara", style = MaterialTheme.typography.bodyLarge, color = AndoTextTertiary, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = AndoTextPrimary),
                cursorBrush = SolidColor(AndoTextPrimary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            androidx.compose.material3.Icon(
                Icons.Filled.Close,
                contentDescription = "Temizle",
                tint = AndoTextTertiary,
                modifier = Modifier.size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { query = "" },
            )
        }
    }
    val all = rows
    if (all == null) {
        Text("Yükleniyor…", style = MaterialTheme.typography.bodyMedium, color = AndoTextTertiary, modifier = Modifier.padding(top = 24.dp))
        return
    }
    val tr = java.util.Locale("tr")
    val needle = query.trim().lowercase(tr)
    val list = if (needle.isEmpty()) all else all.filter { needle in it.label.lowercase(tr) || needle in it.app.lowercase(tr) || needle in it.info.provider.packageName.lowercase() }
    if (list.isEmpty()) {
        Text("Bulunamadı", style = MaterialTheme.typography.bodyMedium, color = AndoTextTertiary, modifier = Modifier.padding(top = 12.dp, start = 6.dp))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize().imePadding()) {
        items(list, key = { it.info.provider.flattenToString() }) { row ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AndoCard)
                    .clickable { onPick(row.info) }
                    .padding(12.dp),
            ) {
                Box(Modifier.size(width = 96.dp, height = 64.dp), contentAlignment = Alignment.Center) {
                    row.preview?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(row.label, style = MaterialTheme.typography.titleSmall, color = AndoTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(row.app, style = MaterialTheme.typography.bodySmall, color = AndoTextSecondary, maxLines = 1)
                }
            }
        }
    }
}

/** A widget preview at most 320px on its long side, keeping its shape. */
private fun Drawable.toPreview(): ImageBitmap {
    val w = intrinsicWidth.takeIf { it > 0 } ?: 160
    val h = intrinsicHeight.takeIf { it > 0 } ?: 160
    val scale = minOf(1f, 320f / maxOf(w, h))
    val bw = (w * scale).toInt().coerceAtLeast(1)
    val bh = (h * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, bw, bh)
    draw(android.graphics.Canvas(bitmap))
    return bitmap.asImageBitmap()
}

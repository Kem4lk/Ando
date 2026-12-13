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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp)) {
            RoundButton(Icons.Filled.ArrowBack, AndoCard, tint = AndoTextPrimary, description = "Geri") { if (picking) picking = false else onClose() }
            Text(
                if (picking) "Widget ekle" else "Widget'lar",
                style = MaterialTheme.typography.headlineSmall,
                color = AndoTextPrimary,
                modifier = Modifier.padding(start = 12.dp).weight(1f),
            )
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
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            ) {
                ids.forEach { id ->
                    key(id) {
                        Column {
                            if (editing) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                ) {
                                    val label = remember(id) {
                                        AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.loadLabel(context.packageManager).orEmpty()
                                    }
                                    Text(label, style = MaterialTheme.typography.labelLarge, color = AndoTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    RoundButton(Icons.Filled.KeyboardArrowUp, AndoCard, tint = AndoTextPrimary, size = 36.dp, description = "Yukarı") { WidgetStore.move(context, id, -1) }
                                    RoundButton(Icons.Filled.KeyboardArrowDown, AndoCard, tint = AndoTextPrimary, size = 36.dp, description = "Aşağı") { WidgetStore.move(context, id, 1) }
                                    RoundButton(Icons.Filled.Close, AndoRed, size = 36.dp, description = "Kaldır") { WidgetStore.remove(context, host, id) }
                                }
                            }
                            HostedWidget(host, id)
                        }
                    }
                }
            }
        }
    }
}

/** One placed widget, as wide as the page and as tall as its app asks. */
@Composable
private fun HostedWidget(host: AppWidgetHost, id: Int) {
    val context = LocalContext.current
    val info = remember(id) { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) } ?: return
    val density = LocalDensity.current
    val heightDp = with(density) { info.minHeight.toDp() }.coerceAtLeast(110.dp)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AndoCard),
    ) {
        val widthDp = maxWidth
        AndroidView(
            factory = { ctx -> host.createView(ctx, id, info).apply { setPadding(0, 0, 0, 0) } },
            update = { view ->
                val w = widthDp.value
                val h = heightDp.value
                runCatching {
                    if (Build.VERSION.SDK_INT >= 31) {
                        view.updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
                    } else {
                        @Suppress("DEPRECATION")
                        view.updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = heightDp).height(heightDp),
        )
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
                runCatching {
                    val app = pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
                    val drawable = info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi)
                    ProviderRow(info, info.loadLabel(pm), app, drawable?.toPreview())
                }.getOrNull()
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
    val list = if (needle.isEmpty()) all else all.filter { needle in it.label.lowercase(tr) || needle in it.app.lowercase(tr) }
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

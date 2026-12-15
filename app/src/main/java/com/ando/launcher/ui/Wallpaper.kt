package com.ando.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import java.io.File
import kotlin.concurrent.thread

/** Where the wallpaper fades into home's ground: from the top, from the bottom, or both. */
enum class WallpaperFade(val label: String) {
    TOP("Üstten"),
    BOTTOM("Alttan"),
    BOTH("İkisi"),
}

/**
 * A picture behind home (and the lock screen, which is home): as see-through as set, fading into
 * home's ground over a band of chosen height and strength, so the cards stay easy to read. The
 * picture is kept as a copy in the app's own files.
 */
object Wallpaper {
    private const val PREFS = "ando_settings"
    private const val FILE = "wallpaper.jpg"

    val image = mutableStateOf<ImageBitmap?>(null)
    /** 0 unseen … 1 fully seen. */
    val opacity = mutableStateOf(0.75f)
    /** How strongly the fade covers the picture at the edge (0 none … 1 home's ground). */
    val fadeOpacity = mutableStateOf(0.85f)
    /** How far the fade reaches, as a share of the screen's height. */
    val fadeHeight = mutableStateOf(0.35f)
    val fade = mutableStateOf(WallpaperFade.TOP)
    /** How much bigger than just filling the screen (1 … 3), and which part shows (0…1 across, down). */
    val zoom = mutableStateOf(1f)
    val focusX = mutableStateOf(0.5f)
    val focusY = mutableStateOf(0.5f)
    /** Something is being read in (the settings show it). */
    val busy = mutableStateOf(false)

    @Volatile
    private var loaded = false
    private val main = Handler(Looper.getMainLooper())

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        opacity.value = p.getFloat("wallpaper_opacity", 0.75f)
        fadeOpacity.value = p.getFloat("wallpaper_fade_opacity", 0.85f)
        fadeHeight.value = p.getFloat("wallpaper_fade_height", 0.35f)
        fade.value = WallpaperFade.values().firstOrNull { it.name == p.getString("wallpaper_fade", null) } ?: WallpaperFade.TOP
        zoom.value = p.getFloat("wallpaper_zoom", 1f)
        focusX.value = p.getFloat("wallpaper_x", 0.5f)
        focusY.value = p.getFloat("wallpaper_y", 0.5f)
        if (loaded) return
        loaded = true
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return
        thread(name = "wallpaper") {
            val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            main.post { image.value = bmp?.asImageBitmap() }
        }
    }

    /** Takes [uri] as the wallpaper: read in at about the screen's size, kept, and shown. */
    fun set(context: Context, uri: Uri) {
        val app = context.applicationContext
        busy.value = true
        thread(name = "wallpaper") {
            val bmp = runCatching { decode(app, uri) }.getOrNull()
            if (bmp != null) {
                runCatching {
                    File(app.filesDir, FILE).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                }
            }
            main.post {
                if (bmp != null) {
                    image.value = bmp.asImageBitmap()
                    // A new picture starts whole and centred.
                    setZoom(app, 1f); setFocusX(app, 0.5f); setFocusY(app, 0.5f)
                }
                busy.value = false
            }
        }
    }

    fun clear(context: Context) {
        image.value = null
        runCatching { File(context.applicationContext.filesDir, FILE).delete() }
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val metrics = context.resources.displayMetrics
        val longest = maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1600)
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            // Turned the right way up (as the photo was taken) and no bigger than needed.
            val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
            return android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = longest.toFloat() / maxOf(w, h)
                if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longest) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun save(context: Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply(block).apply()
    }

    fun setOpacity(context: Context, v: Float) { opacity.value = v; save(context) { putFloat("wallpaper_opacity", v) } }
    fun setFadeOpacity(context: Context, v: Float) { fadeOpacity.value = v; save(context) { putFloat("wallpaper_fade_opacity", v) } }
    fun setFadeHeight(context: Context, v: Float) { fadeHeight.value = v; save(context) { putFloat("wallpaper_fade_height", v) } }
    fun setFade(context: Context, v: WallpaperFade) { fade.value = v; save(context) { putString("wallpaper_fade", v.name) } }
    fun setZoom(context: Context, v: Float) { zoom.value = v; save(context) { putFloat("wallpaper_zoom", v) } }
    fun setFocusX(context: Context, v: Float) { focusX.value = v; save(context) { putFloat("wallpaper_x", v) } }
    fun setFocusY(context: Context, v: Float) { focusY.value = v; save(context) { putFloat("wallpaper_y", v) } }
}

/**
 * Draws the wallpaper filling this area (cropped to fit, from its middle), then the fade into
 * [ground] over it. Nothing when there is no wallpaper.
 */
fun DrawScope.drawWallpaper(ground: Color) {
    val img = Wallpaper.image.value ?: return
    val alpha = Wallpaper.opacity.value.coerceIn(0f, 1f)
    if (alpha <= 0.001f || size.width <= 0f || size.height <= 0f) return
    // Filling the area, made bigger as set, showing the part chosen.
    val scale = maxOf(size.width / img.width, size.height / img.height) * Wallpaper.zoom.value.coerceIn(1f, 3f)
    val srcW = (size.width / scale).toInt().coerceIn(1, img.width)
    val srcH = (size.height / scale).toInt().coerceIn(1, img.height)
    drawImage(
        img,
        srcOffset = IntOffset(
            ((img.width - srcW) * Wallpaper.focusX.value.coerceIn(0f, 1f)).toInt(),
            ((img.height - srcH) * Wallpaper.focusY.value.coerceIn(0f, 1f)).toInt(),
        ),
        srcSize = IntSize(srcW, srcH),
        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        alpha = alpha,
    )
    val strength = Wallpaper.fadeOpacity.value.coerceIn(0f, 1f)
    val reach = size.height * Wallpaper.fadeHeight.value.coerceIn(0f, 1f)
    if (strength <= 0.001f || reach < 1f) return
    val edge = ground.copy(alpha = strength)
    val clear = ground.copy(alpha = 0f)
    val fade = Wallpaper.fade.value
    if (fade != WallpaperFade.BOTTOM) {
        drawRect(Brush.verticalGradient(0f to edge, 1f to clear, startY = 0f, endY = reach), size = androidx.compose.ui.geometry.Size(size.width, reach))
    }
    if (fade != WallpaperFade.TOP) {
        drawRect(
            Brush.verticalGradient(0f to clear, 1f to edge, startY = size.height - reach, endY = size.height),
            topLeft = Offset(0f, size.height - reach),
            size = androidx.compose.ui.geometry.Size(size.width, reach),
        )
    }
}

/** Ayarlar → Görünüm → Duvar kağıdı: the picture, how much it shows, and its fade. */
@Composable
fun WallpaperPicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Wallpaper.set(context, uri)
    }
    val img = Wallpaper.image.value
    val busy = Wallpaper.busy.value
    val ground = AndoBackground
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        // The picture as it will look, with its fade, in a small phone-shaped frame.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(72.dp)
                .height(128.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ground)
                .border(1.dp, AndoTextTertiary.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .drawBehind { drawWallpaper(ground) },
        ) {
            if (img == null) Text(if (busy) "…" else "Yok", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
        }
        Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WallpaperButton(if (img == null) "Resim seç" else "Değiştir") {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if (img != null) WallpaperButton("Kaldır") { Wallpaper.clear(context) }
        }
    }
    if (img != null) {
        WallpaperSlider("Saydamlık", "Silik", "Net", Wallpaper.opacity.value, 0f..1f) { v, done ->
            if (done) Wallpaper.setOpacity(context, v) else Wallpaper.opacity.value = v
        }
        // Bigger, then which part: to leave out a bar or an edge of the picture.
        key(img) {
            WallpaperSlider("Yakınlaştır", "Tümü", "Yakın", Wallpaper.zoom.value, 1f..3f) { v, done ->
                if (done) Wallpaper.setZoom(context, v) else Wallpaper.zoom.value = v
            }
            WallpaperSlider("Dikey konum", "Üst", "Alt", Wallpaper.focusY.value, 0f..1f) { v, done ->
                if (done) Wallpaper.setFocusY(context, v) else Wallpaper.focusY.value = v
            }
            WallpaperSlider("Yatay konum", "Sol", "Sağ", Wallpaper.focusX.value, 0f..1f) { v, done ->
                if (done) Wallpaper.setFocusX(context, v) else Wallpaper.focusX.value = v
            }
        }
        Text(
            "Geçiş",
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            WallpaperFade.values().forEach { f ->
                val selected = f == Wallpaper.fade.value
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) AndoSoft else Color.Transparent)
                        .border(if (selected) 2.dp else 1.dp, if (selected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                        .clickable { Wallpaper.setFade(context, f) }
                        .padding(vertical = 10.dp),
                ) {
                    Text(
                        f.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (selected) AndoTextPrimary else AndoTextSecondary,
                    )
                }
            }
        }
        WallpaperSlider("Geçiş saydamlığı", "Yok", "Tam", Wallpaper.fadeOpacity.value, 0f..1f) { v, done ->
            if (done) Wallpaper.setFadeOpacity(context, v) else Wallpaper.fadeOpacity.value = v
        }
        WallpaperSlider("Geçiş yüksekliği", "Kısa", "Uzun", Wallpaper.fadeHeight.value, 0.05f..1f) { v, done ->
            if (done) Wallpaper.setFadeHeight(context, v) else Wallpaper.fadeHeight.value = v
        }
    }
}

@Composable
private fun WallpaperButton(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AndoSoft)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = AndoTextPrimary)
    }
}

/** A titled slider; [onChange] gets each value while dragging, then (done = true) the last. */
@Composable
private fun WallpaperSlider(
    title: String,
    low: String,
    high: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float, Boolean) -> Unit,
) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
    )
    var now by remember { mutableStateOf(value) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(low, style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
        androidx.compose.material3.Slider(
            value = now,
            onValueChange = {
                now = it
                onChange(it, false)
            },
            onValueChangeFinished = { onChange(now, true) },
            valueRange = range,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = AndoTextPrimary,
                activeTrackColor = AndoTextPrimary,
                inactiveTrackColor = AndoSoft,
            ),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        Text(high, style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
    }
}

/**
 * Veils what is drawn from [top] down with home's empty page (its ground, and the wallpaper with
 * its fade) rather than a flat colour, fading in as [stops] say (position 0…1 down the band to
 * how much it covers). Cards running under the dock soften into the page, wallpaper and all.
 */
fun DrawScope.drawPageVeil(ground: Color, top: Float, vararg stops: Pair<Float, Float>) {
    val t = top.coerceIn(0f, size.height)
    if (size.height - t < 1f) return
    val band = androidx.compose.ui.geometry.Rect(0f, t, size.width, size.height)
    val canvas = drawContext.canvas
    canvas.saveLayer(band, androidx.compose.ui.graphics.Paint())
    clipRect(0f, t, size.width, size.height) {
        drawRect(ground)
        drawWallpaper(ground)
    }
    drawRect(
        Brush.verticalGradient(
            *stops.map { (at, cover) -> at to Color.Black.copy(alpha = cover) }.toTypedArray(),
            startY = t, endY = size.height,
        ),
        topLeft = Offset(0f, t),
        size = androidx.compose.ui.geometry.Size(size.width, size.height - t),
        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
    )
    canvas.restore()
}

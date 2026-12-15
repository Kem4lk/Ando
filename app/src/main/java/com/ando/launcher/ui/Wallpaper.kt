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
import androidx.compose.foundation.horizontalScroll
import androidx.lifecycle.repeatOnLifecycle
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
    /** A moving gradient shown instead of the picture ([GRADIENTS] id), or none. */
    val gradient = mutableStateOf<String?>(null)
    /** How fast it drifts (0 barely … 1 lively) and how much grain lies over it (0 … 1). */
    val speed = mutableStateOf(0.35f)
    val grain = mutableStateOf(0.4f)
    /** The gradient's clock, in its own units; [WallpaperClock] moves it on. */
    val time = androidx.compose.runtime.mutableFloatStateOf(0f)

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
        gradient.value = p.getString("wallpaper_gradient", null)?.takeIf { id -> GRADIENTS.any { it.id == id } }
        speed.value = p.getFloat("wallpaper_speed", 0.35f)
        grain.value = p.getFloat("wallpaper_grain", 0.4f)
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
                    setGradient(app, null)
                    // A new picture starts whole and centred.
                    setZoom(app, 1f); setFocusX(app, 0.5f); setFocusY(app, 0.5f)
                }
                busy.value = false
            }
        }
    }

    fun clear(context: Context) {
        setGradient(context, null)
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
    fun setGradient(context: Context, id: String?) { gradient.value = id; save(context) { putString("wallpaper_gradient", id) } }
    fun setSpeed(context: Context, v: Float) { speed.value = v; save(context) { putFloat("wallpaper_speed", v) } }
    fun setGrain(context: Context, v: Float) { grain.value = v; save(context) { putFloat("wallpaper_grain", v) } }

    /** Whether anything is shown behind home. */
    val shown: Boolean get() = gradient.value != null || image.value != null
}

/**
 * A slow, grainy gradient of Ando's own: a ground colour with four soft glows drifting over it on
 * long, never-repeating paths.
 */
class WallGradient(val id: String, val name: String, val ground: Color, val glows: List<Color>)

val GRADIENTS = listOf(
    WallGradient("dawn", "Şafak", Color(0xFF1B1530), listOf(Color(0xFFFF7A59), Color(0xFFFFB86B), Color(0xFF8E5CF7), Color(0xFF3A2E7A))),
    WallGradient("ocean", "Okyanus", Color(0xFF04131F), listOf(Color(0xFF0E7C9A), Color(0xFF19C3B2), Color(0xFF1D3F8F), Color(0xFF5AD1FF))),
    WallGradient("aurora", "Kutup ışığı", Color(0xFF050B14), listOf(Color(0xFF00E0A4), Color(0xFF3C7CFF), Color(0xFF8A3FFC), Color(0xFF00B3FF))),
    WallGradient("lava", "Lav", Color(0xFF1A0505), listOf(Color(0xFFFF3D2E), Color(0xFFFF8A00), Color(0xFF7A0F2B), Color(0xFFFFC15E))),
    WallGradient("rose", "Gül", Color(0xFF2A0E1A), listOf(Color(0xFFFF4F8B), Color(0xFFFF9EC0), Color(0xFF7A1E52), Color(0xFFFFB36B))),
    WallGradient("forest", "Orman", Color(0xFF06140D), listOf(Color(0xFF1F7A4D), Color(0xFF8BD17C), Color(0xFF0E3B2E), Color(0xFFC9E86B))),
    WallGradient("night", "Gece", Color(0xFF05060A), listOf(Color(0xFF1B2A6B), Color(0xFF3B1D6E), Color(0xFF0B4B6F), Color(0xFF6B5CFF))),
    WallGradient("graphite", "Grafit", Color(0xFF101114), listOf(Color(0xFF3A3D45), Color(0xFF6E737E), Color(0xFF1F2229), Color(0xFFA3A8B3))),
    WallGradient("lavender", "Lavanta", Color(0xFFF3EEFF), listOf(Color(0xFFC7B6FF), Color(0xFFFFC6E0), Color(0xFFA6D8FF), Color(0xFFE2D2FF))),
    WallGradient("peach", "Şeftali", Color(0xFFFFF1E8), listOf(Color(0xFFFFB199), Color(0xFFFFD8A8), Color(0xFFF78CA2), Color(0xFFFFE7C2))),
    WallGradient("mint", "Nane", Color(0xFFEAFBF4), listOf(Color(0xFF9BE8C9), Color(0xFFB7E3FF), Color(0xFFD6F5B0), Color(0xFF7FD8C3))),
    WallGradient("sand", "Kum", Color(0xFFEDE3D4), listOf(Color(0xFFD9B88F), Color(0xFFF2D7B6), Color(0xFFB98E6A), Color(0xFFFFF4E2))),
)

/** Each glow's path: how fast it goes across and down, and where on that path it starts. */
private val GLOW_PATHS = listOf(
    floatArrayOf(0.53f, 0.41f, 0.0f, 1.3f, 0.22f, 0.25f),
    floatArrayOf(0.37f, 0.59f, 2.1f, 0.4f, 0.78f, 0.35f),
    floatArrayOf(0.61f, 0.33f, 4.2f, 2.6f, 0.30f, 0.75f),
    floatArrayOf(0.29f, 0.47f, 1.0f, 3.7f, 0.75f, 0.70f),
)

/** Draws [g] filling this area at moment [t]. */
fun DrawScope.drawWallGradient(g: WallGradient, t: Float) {
    drawRect(g.ground)
    val span = maxOf(size.width, size.height)
    g.glows.forEachIndexed { i, c ->
        val path = GLOW_PATHS[i % GLOW_PATHS.size]
        // Around its own home spot, on a slow figure that never quite repeats.
        val x = size.width * (path[4] + 0.32f * kotlin.math.sin(t * path[0] + path[2]))
        val y = size.height * (path[5] + 0.26f * kotlin.math.cos(t * path[1] + path[3]))
        val r = span * (0.5f + 0.08f * kotlin.math.sin(t * 0.7f + i * 1.7f))
        drawCircle(
            Brush.radialGradient(
                0f to c.copy(alpha = 0.95f), 0.45f to c.copy(alpha = 0.5f), 1f to c.copy(alpha = 0f),
                center = Offset(x, y), radius = r,
            ),
            radius = r,
            center = Offset(x, y),
        )
    }
}

/** A tile of fine film grain, made once: specks of light and dark at random strength. */
private val grainTile: ImageBitmap by lazy {
    val n = 128
    val rnd = java.util.Random(7)
    val px = IntArray(n * n) {
        val a = rnd.nextInt(256)
        val v = if (rnd.nextBoolean()) 255 else 0
        (a shl 24) or (v shl 16) or (v shl 8) or v
    }
    Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Film grain over this area, as strong as [amount] (0 … 1). */
fun DrawScope.drawGrain(amount: Float) {
    if (amount <= 0.001f) return
    drawRect(
        androidx.compose.ui.graphics.ShaderBrush(
            androidx.compose.ui.graphics.ImageShader(grainTile, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated),
        ),
        alpha = 0.28f * amount.coerceIn(0f, 1f),
    )
}

/**
 * Moves the gradient on while home is in front and a gradient is chosen; it stops when the
 * screen goes off or another app opens, so it costs nothing then. About 30 frames a second.
 */
@Composable
fun WallpaperClock() {
    val id = Wallpaper.gradient.value ?: return
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(id, owner) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                androidx.compose.runtime.withFrameNanos { now ->
                    if (last == 0L) last = now
                    val dt = (now - last) / 1_000_000_000f
                    if (dt >= 0.033f) {
                        last = now
                        val rate = 0.04f + 0.5f * Wallpaper.speed.value * Wallpaper.speed.value
                        Wallpaper.time.floatValue += dt.coerceAtMost(0.1f) * rate
                    }
                }
            }
        }
    }
}

/**
 * Draws the wallpaper filling this area (cropped to fit, from its middle), then the fade into
 * [ground] over it. Nothing when there is no wallpaper.
 */
fun DrawScope.drawWallpaper(ground: Color) {
    val g = Wallpaper.gradient.value?.let { id -> GRADIENTS.firstOrNull { it.id == id } }
    val img = Wallpaper.image.value
    if (g == null && img == null) return
    val alpha = Wallpaper.opacity.value.coerceIn(0f, 1f)
    if (alpha <= 0.001f || size.width <= 0f || size.height <= 0f) return
    if (g != null) {
        // Drawn whole into a layer, then laid down as see-through as set.
        val canvas = drawContext.canvas
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { this.alpha = alpha })
        drawWallGradient(g, Wallpaper.time.floatValue)
        drawGrain(Wallpaper.grain.value)
        canvas.restore()
        drawWallpaperFade(ground)
        return
    }
    img!!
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
    drawWallpaperFade(ground)
}

/** The fade from the wallpaper into home's [ground], as set. */
private fun DrawScope.drawWallpaperFade(ground: Color) {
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
    val grad = Wallpaper.gradient.value
    val busy = Wallpaper.busy.value
    val ground = AndoBackground
    // The preview moves as home will.
    WallpaperClock()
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
            if (img == null && grad == null) Text(if (busy) "…" else "Yok", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
        }
        Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WallpaperButton(if (img == null || grad != null) "Resim seç" else "Değiştir") {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if (img != null || grad != null) WallpaperButton("Kaldır") { Wallpaper.clear(context) }
        }
    }
    // Ando's own moving gradients, each in a small frame; a tap shows it behind home.
    Text(
        "Hareketli gradient",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
    ) {
        GRADIENTS.forEach { g ->
            val selected = g.id == grad
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .width(52.dp)
                        .height(84.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(if (selected) 2.dp else 1.dp, if (selected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .clickable { Wallpaper.setGradient(context, if (selected) null else g.id) }
                        .drawBehind {
                            drawWallGradient(g, if (selected) Wallpaper.time.floatValue else 2f)
                            drawGrain(Wallpaper.grain.value)
                        },
                )
                Text(
                    g.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else null,
                    color = if (selected) AndoTextPrimary else AndoTextTertiary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
    if (grad != null) {
        WallpaperSlider("Hız", "Yavaş", "Canlı", Wallpaper.speed.value, 0f..1f) { v, done ->
            if (done) Wallpaper.setSpeed(context, v) else Wallpaper.speed.value = v
        }
        WallpaperSlider("Gren", "Yok", "Çok", Wallpaper.grain.value, 0f..1f) { v, done ->
            if (done) Wallpaper.setGrain(context, v) else Wallpaper.grain.value = v
        }
    }
    if (img != null || grad != null) {
        WallpaperSlider("Saydamlık", "Silik", "Net", Wallpaper.opacity.value, 0f..1f) { v, done ->
            if (done) Wallpaper.setOpacity(context, v) else Wallpaper.opacity.value = v
        }
        // Bigger, then which part: to leave out a bar or an edge of the picture.
        if (grad == null) key(img) {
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

package com.ando.launcher.ui

import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoTextPrimary

/** The two looks the quick-action icons can take (Ayarlar → Aksiyon ikonları). */
enum class ActionIconStyle(val label: String) {
    COLOR("Renkli"),
    LINE("Çizgi"),
    APP("Uygulama"),
}

object ActionIconStyleStore {
    private const val PREFS = "ando_settings"
    private const val KEY = "action_icon_style"

    val current = mutableStateOf(ActionIconStyle.COLOR)

    fun load(context: Context) {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        // A set that no longer exists falls back to the coloured one.
        current.value = ActionIconStyle.values().firstOrNull { it.name == name } ?: ActionIconStyle.COLOR
    }

    fun set(context: Context, style: ActionIconStyle) {
        current.value = style
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, style.name) }
    }
}

/** How the icons along the top bar look (Ayarlar → Üst bar ikonları). */
enum class BarIconStyle(val label: String) {
    LINE("Çizgi"),
    FILL("Dolgu"),
    COLOR("Renkli"),
}

object BarIconStyleStore {
    private const val PREFS = "ando_settings"
    private const val KEY = "bar_icon_style"

    val current = mutableStateOf(BarIconStyle.LINE)

    fun load(context: Context) {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        current.value = BarIconStyle.values().firstOrNull { it.name == name } ?: BarIconStyle.LINE
    }

    fun set(context: Context, style: BarIconStyle) {
        current.value = style
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, style.name) }
    }
}

/** The shape behind each top bar icon (Ayarlar → Üst bar ikonları → Zemin). */
enum class BarFrameShape(val label: String) {
    CIRCLE("Yuvarlak"),
    SQUIRCLE("Karemsi"),
    NONE("Çerçevesiz"),
}

/** What that shape is made of: the card colour, glass, or the icon's own colour. */
enum class BarFrameFill(val label: String) {
    PLAIN("Düz"),
    GLASS("Cam"),
    TINT("Renkli"),
}

object BarFrameStore {
    private const val PREFS = "ando_settings"

    val shape = mutableStateOf(BarFrameShape.CIRCLE)
    val fill = mutableStateOf(BarFrameFill.PLAIN)
    /** Glass: dark (smoked) instead of light, and how solid it is (0.15 clear … 1 solid). */
    val glassDark = mutableStateOf(false)
    val glassOpacity = mutableStateOf(0.6f)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        glassDark.value = p.getBoolean("bar_glass_dark", false)
        glassOpacity.value = p.getFloat("bar_glass_opacity", 0.6f)
        shape.value = BarFrameShape.values().firstOrNull { it.name == p.getString("bar_frame_shape", null) } ?: BarFrameShape.CIRCLE
        fill.value = BarFrameFill.values().firstOrNull { it.name == p.getString("bar_frame_fill", null) } ?: BarFrameFill.PLAIN
    }

    fun setShape(context: Context, value: BarFrameShape) {
        shape.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("bar_frame_shape", value.name) }
    }

    fun setGlassDark(context: Context, value: Boolean) {
        glassDark.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("bar_glass_dark", value) }
    }

    fun setGlassOpacity(context: Context, value: Float) {
        glassOpacity.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putFloat("bar_glass_opacity", value) }
    }

    fun setFill(context: Context, value: BarFrameFill) {
        fill.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("bar_frame_fill", value.name) }
    }

    fun outline(shape: BarFrameShape): androidx.compose.ui.graphics.Shape = when (shape) {
        BarFrameShape.SQUIRCLE -> androidx.compose.foundation.shape.RoundedCornerShape(30)
        else -> androidx.compose.foundation.shape.CircleShape
    }

    /** The icon's own colour fills the shape: the icon goes white on it. */
    fun tile(accent: Color, shape: BarFrameShape = this.shape.value, fill: BarFrameFill = this.fill.value): Color? =
        if (shape != BarFrameShape.NONE && fill == BarFrameFill.TINT) accent else null
}

/**
 * The frame behind one top bar icon, as chosen: a circle or a rounded square in the card colour,
 * in glass, or in the icon's own colour; or nothing at all. [lit] fills it solid (settings open).
 */
fun barFrame(
    accent: Color,
    lit: Boolean = false,
    shape: BarFrameShape = BarFrameStore.shape.value,
    fill: BarFrameFill = BarFrameStore.fill.value,
    glassDark: Boolean = BarFrameStore.glassDark.value,
    glassOpacity: Float = BarFrameStore.glassOpacity.value,
): Modifier {
    val outline = BarFrameStore.outline(shape)
    return when {
        lit -> Modifier.clip(outline).background(AndoTextPrimary)
        shape == BarFrameShape.NONE -> Modifier.clip(outline)
        fill == BarFrameFill.GLASS -> barGlass(outline, glassDark, glassOpacity)
        fill == BarFrameFill.TINT -> Modifier.clip(outline).background(accent)
        else -> Modifier.clip(outline).background(AndoCard)
    }
}

/**
 * Glass for the top bar icons: light (frosted white) or dark (smoked), as see-through as chosen,
 * with a bright rim along the top and a gloss across the upper half.
 */
fun barGlass(shape: androidx.compose.ui.graphics.Shape, dark: Boolean, opacity: Float): Modifier {
    // Everything follows the slider: the body, the gloss, the rim and the shadow. Near zero it is
    // barely there: a faint body and a hairline rim, no glow.
    val o = opacity.coerceIn(0f, 1f)
    val base = if (dark) Color(0xFF16161A) else Color.White
    val rim = 0.08f + 0.32f * o
    var m: Modifier = Modifier
    if (o > 0.35f) {
        m = m.shadow((o * 5f).dp, shape, ambientColor = Color.Black.copy(alpha = 0.12f * o), spotColor = Color.Black.copy(alpha = 0.12f * o))
    }
    return m
        .clip(shape)
        .background(base.copy(alpha = 0.04f + o * if (dark) 0.8f else 0.66f))
        .background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.White.copy(alpha = o * if (dark) 0.12f else 0.3f),
                0.5f to Color.White.copy(alpha = o * if (dark) 0.03f else 0.06f),
                1f to Color.White.copy(alpha = 0f),
            ),
        )
        .border(
            0.8.dp,
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = rim * if (dark) 0.6f else 1f),
                    Color.White.copy(alpha = rim * 0.2f),
                    Color.White.copy(alpha = rim * if (dark) 0.3f else 0.45f),
                ),
            ),
            shape,
        )
}

/** How the browser and phone buttons at the bottom look (Ayarlar → Alt bar ikonları). */
enum class BottomIconStyle(val label: String) {
    ORIGINAL("Orijinal"),
    LINE("Çizgi"),
}

object BottomIconStyleStore {
    private const val PREFS = "ando_settings"
    private const val KEY = "bottom_icon_style"

    val current = mutableStateOf(BottomIconStyle.ORIGINAL)

    fun load(context: Context) {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        current.value = BottomIconStyle.values().firstOrNull { it.name == name } ?: BottomIconStyle.ORIGINAL
    }

    fun set(context: Context, style: BottomIconStyle) {
        current.value = style
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, style.name) }
    }
}

/**
 * The dock over apps, set on its own (Görünüm → Uygulama içi): crystal or the top icons' frame,
 * and the browser and phone icons. Until set, it follows the dock on home.
 */
object AppDockLook {
    private const val PREFS = "ando_settings"
    val matchTop = mutableStateOf(false)
    val bottomStyle = mutableStateOf(BottomIconStyle.ORIGINAL)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        matchTop.value = if (p.contains("dock_match_top@app")) p.getBoolean("dock_match_top@app", false) else p.getBoolean("dock_match_top", false)
        val name = p.getString("bottom_icon_style@app", null) ?: p.getString("bottom_icon_style", null)
        bottomStyle.value = BottomIconStyle.values().firstOrNull { it.name == name } ?: BottomIconStyle.ORIGINAL
    }

    fun setMatchTop(context: Context, value: Boolean) {
        matchTop.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("dock_match_top@app", value) }
    }

    fun setBottomStyle(context: Context, value: BottomIconStyle) {
        bottomStyle.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("bottom_icon_style@app", value.name) }
    }
}

/** A top-bar shortcut's glyph in the bar's style: outlined, solid in one colour, or solid in its own colour. */
@Composable
fun BarGlyph(
    id: String,
    accent: Color,
    style: BarIconStyle,
    modifier: Modifier,
    tint: Color = AndoTextPrimary,
    tile: Color? = null,
    /** What a solid glyph's details are cut out in: the colour the button stands on. */
    ground: Color = AndoCard,
) {
    // On a coloured tile every style draws in white, cut out in the tile's colour.
    if (tile != null) {
        if (style == BarIconStyle.LINE) LineIcon(id, Color.White, modifier) else FilledIcon(id, Color.White, tile, modifier)
        return
    }
    // In colour, the Play Store's mark has its own four colours, as on the store's icon.
    if (id == "play_store" && style == BarIconStyle.COLOR) {
        PlayMark(modifier)
        return
    }
    when (style) {
        BarIconStyle.LINE -> LineIcon(id, tint, modifier)
        BarIconStyle.FILL -> FilledIcon(id, tint, ground, modifier)
        BarIconStyle.COLOR -> FilledIcon(id, accent, ground, modifier)
    }
}

/** A painter's palette with its thumb notch, and a brush from the top right, on the 100 grid. */
private const val PALETTE = "M43 22a33 33 0 0 0 0 66c3.06 0 5.5-2.44 5.5-5.5c0-1.43-0.55-2.71-1.43-3.7c-0.84-0.95-1.39-2.24-1.39-3.63c0-3.06 2.44-5.5 5.5-5.5H57.67c10.12 0 18.33-8.21 18.33-18.33c0-16.2-14.78-29.33-33-29.33z"
private const val PALETTE_BRUSH = "M90 6l6 6-24 26c0 9-7 14-17 13c5-5 2-14 11-19z"

/** An eight-toothed gear on the 100 grid: solid (its hole is cut after), and its outline. */
private const val GEAR_FILL = "M42.3 18.9L43.9 7.4L56.1 7.4L57.7 18.9L66.5 22.6L75.8 15.6L84.4 24.2L77.4 33.5L81.1 42.3L92.6 43.9L92.6 56.1L81.1 57.7L77.4 66.5L84.4 75.8L75.8 84.4L66.5 77.4L57.7 81.1L56.1 92.6L43.9 92.6L42.3 81.1L33.5 77.4L24.2 84.4L15.6 75.8L22.6 66.5L18.9 57.7L7.4 56.1L7.4 43.9L18.9 42.3L22.6 33.5L15.6 24.2L24.2 15.6L33.5 22.6z"
private const val GEAR_LINE = "M42.8 20.9L44.4 10.4L55.6 10.4L57.2 20.9L65.5 24.3L74.0 18.0L82.0 26.0L75.7 34.5L79.1 42.8L89.6 44.4L89.6 55.6L79.1 57.2L75.7 65.5L82.0 74.0L74.0 82.0L65.5 75.7L57.2 79.1L55.6 89.6L44.4 89.6L42.8 79.1L34.5 75.7L26.0 82.0L18.0 74.0L24.3 65.5L20.9 57.2L10.4 55.6L10.4 44.4L20.9 42.8L24.3 34.5L18.0 26.0L26.0 18.0L34.5 24.3z"

/** The Play Store's rounded triangle, pointing right, on the 100 grid. */
private const val PLAY_OUTLINE = "M28 11c-5-3-10 0-10 6v66c0 6 5 9 10 6l55-31c5-3 5-9 0-12z"

/**
 * The Play Store's mark in colour: its triangle in four parts, split by two lines that cross
 * (blue at the left, green above, red below, yellow at the tip).
 */
@Composable
private fun PlayMark(modifier: Modifier) {
    val outline = remember { parse(PLAY_OUTLINE) }
    Canvas(modifier) {
        val unit = size.width / 100f
        scale(unit, unit, pivot = Offset.Zero) {
            clipPath(outline) {
                // The two lines cross at (50.6, 50); each part runs past the outline and is clipped to it.
                drawPath(polygon(0f, -17f, 50.6f, 50f, 0f, 117f), Color(0xFF4285F4))
                drawPath(polygon(0f, -17f, 100f, -16f, 50.6f, 50f), Color(0xFF34A853))
                drawPath(polygon(0f, 117f, 50.6f, 50f, 100f, 116f), Color(0xFFEA4335))
                drawPath(polygon(50.6f, 50f, 100f, -16f, 100f, 116f), Color(0xFFFBBC04))
            }
        }
    }
}

/** A closed shape through the given x, y pairs. */
private fun polygon(vararg xy: Float): Path = Path().apply {
    moveTo(xy[0], xy[1])
    var i = 2
    while (i < xy.size) {
        lineTo(xy[i], xy[i + 1])
        i += 2
    }
    close()
}

/** A pencil leaning across the bottom right corner, its point at the lower left, on the 100 grid. */
private const val NOTES_PENCIL = "M80 44l16 16-28 28-18 2 2-18z"

/** Plus, minus, times and divide, two by two on the 100 grid. */
private val CALC_OPS = listOf(
    "M22 32H42", "M32 22V42",
    "M58 32H78",
    "M24 60l16 16", "M40 60l-16 16",
    "M58 68H78", "M68 58h.1", "M68 78h.1",
)

private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

/** The classic handset, on a 24 grid (every other shape here is on a 100 grid). */
private const val PHONE_PATH =
    "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"

/**
 * One quick-action icon, drawn [glyph] wide inside a [box] that keeps the tile's size. A faded
 * icon means the action still needs a permission.
 */
@Composable
fun ActionIcon(
    id: String,
    accent: Color,
    style: ActionIconStyle,
    enabled: Boolean,
    contentDescription: String?,
    box: Dp = 52.dp,
    glyph: Dp = 44.dp,
    appIcon: androidx.compose.ui.graphics.ImageBitmap? = null,
) {
    Box(
        modifier = Modifier
            .size(box)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        when {
            // The real app's own icon; drawn icons stand in where there is none.
            style == ActionIconStyle.APP && appIcon != null ->
                androidx.compose.foundation.Image(appIcon, contentDescription = null, modifier = Modifier.size(glyph * 1.25f))
            style == ActionIconStyle.LINE -> LineIcon(id, AndoTextPrimary, Modifier.size(glyph))
            else -> FilledIcon(id, accent, AndoCard, Modifier.size(glyph))
        }
    }
}

// ---- "Renkli": solid shapes with round corners; details are cut out in the tile's colour ----

/** [solid] shapes, then [cuts] stroked out of them in the ground's colour, then [over] shapes on top. */
private class FilledGlyph(val solid: List<String>, val cuts: List<Pair<String, Float>>, val over: List<String> = emptyList())

private fun filledGlyph(id: String): FilledGlyph? = when (id) {
    // A lens: the barrel, its glass ring, the inner element and a glint.
    "camera" -> FilledGlyph(
        listOf("M50 8a42 42 0 1 0 0.01 0z"),
        listOf("M50 24a26 26 0 1 0 0.01 0z" to 6f, "M50 39a11 11 0 1 0 0.01 0z" to 5f, "M38 36h.1" to 8f),
    )
    "web" -> FilledGlyph(
        listOf("M50 10a40 40 0 1 0 0.01 0z"),
        listOf("M50 13c-16 18-16 56 0 74c16-18 16-56 0-74z" to 5f, "M13 50H87" to 5f),
    )
    "calendar_add" -> FilledGlyph(
        listOf(
            "M24 20h52a14 14 0 0 1 14 14v42a14 14 0 0 1-14 14h-52a14 14 0 0 1-14-14v-42a14 14 0 0 1 14-14z",
            "M28 10h8v20h-8z", "M64 10h8v20h-8z",
        ),
        listOf("M10 42H90" to 6f, "M30 60h12" to 8f, "M54 60h12" to 8f),
    )
    "sms_new" -> FilledGlyph(
        listOf("M30 12h40a20 20 0 0 1 20 20v18a20 20 0 0 1-20 20h-20l-28 22l5-23a20 20 0 0 1-17-19v-18a20 20 0 0 1 20-20z"),
        listOf("M33 41h.1" to 9f, "M50 41h.1" to 9f, "M67 41h.1" to 9f),
    )
    "files_browse" -> FilledGlyph(
        listOf("M20 18h20a8 8 0 0 1 6 3l7 8h27a12 12 0 0 1 12 12v30a12 12 0 0 1-12 12h-60a12 12 0 0 1-12-12v-41a12 12 0 0 1 12-12z"),
        listOf("M8 44H92" to 5.5f),
    )
    "mail" -> FilledGlyph(
        listOf("M22 20h56a12 12 0 0 1 12 12v36a12 12 0 0 1-12 12h-56a12 12 0 0 1-12-12v-36a12 12 0 0 1 12-12z"),
        listOf("M16 33l34 24l34-24" to 6f),
    )
    // A rounded square with the four operations cut out of it.
    "calculator" -> FilledGlyph(
        listOf("M24 8h52a16 16 0 0 1 16 16v52a16 16 0 0 1-16 16h-52a16 16 0 0 1-16-16v-52a16 16 0 0 1 16-16z"),
        CALC_OPS.map { it to 7f },
    )
    "authenticator" -> FilledGlyph(
        listOf("M50 8l36 13v25c0 23-15 38-36 46c-21-8-36-23-36-46v-25z"),
        listOf("M50 40h.1" to 14f, "M50 44v14" to 7f),
    )
    // A page of writing with a pencil across its corner, the pencil set off by a gap.
    "notes" -> FilledGlyph(
        listOf("M26 8h48a12 12 0 0 1 12 12v60a12 12 0 0 1-12 12h-48a12 12 0 0 1-12-12v-60a12 12 0 0 1 12-12z"),
        listOf("M30 30H70" to 6f, "M30 46H56" to 6f, "M30 62H42" to 6f, NOTES_PENCIL to 14f),
        listOf(NOTES_PENCIL),
    )
    "play_store" -> FilledGlyph(
        listOf(PLAY_OUTLINE),
        listOf("M20 10L64 69" to 5f, "M20 90L64 31" to 5f),
    )
    // A heart: social media.
    "social" -> FilledGlyph(
        listOf("M50 84C20 62 10 46 10 32a18 18 0 0 1 40-6a18 18 0 0 1 40 6c0 14-10 30-40 52z"),
        emptyList(),
    )
    "youtube" -> FilledGlyph(
        listOf("M26 22h48a16 16 0 0 1 16 16v24a16 16 0 0 1-16 16h-48a16 16 0 0 1-16-16v-24a16 16 0 0 1 16-16z"),
        // Stroked wide enough to fill the small triangle completely.
        listOf("M45 42v16l13-8z" to 10f),
    )
    "music" -> FilledGlyph(
        listOf(
            "M30 62a12 12 0 1 0 0.01 0z", "M70 54a12 12 0 1 0 0.01 0z",
            "M38 22l44-9v14l-44 9z", "M38 28h4v46h-4z", "M78 20h4v46h-4z",
        ),
        emptyList(),
    )
    // A map pin with a round hole.
    "maps" -> FilledGlyph(
        listOf("M50 8a30 30 0 0 1 30 30c0 22-30 54-30 54s-30-32-30-54a30 30 0 0 1 30-30z"),
        listOf("M50 38h.1" to 22f),
    )
    "bank" -> FilledGlyph(
        listOf("M50 10l40 20v8h-80v-8z", "M14 80h72v10h-72z", "M20 44h12v32h-12z", "M44 44h12v32h-12z", "M68 44h12v32h-12z"),
        emptyList(),
    )
    // A picture: the sun over two hills.
    "gallery" -> FilledGlyph(
        listOf("M24 14h52a14 14 0 0 1 14 14v44a14 14 0 0 1-14 14h-52a14 14 0 0 1-14-14v-44a14 14 0 0 1 14-14z"),
        listOf("M33 36h.1" to 13f, "M22 70l15-17l14 14l11-11l17 16" to 6f),
    )
    // A shopping bag with its handle, and a smile where the handle hangs inside.
    "shopping" -> FilledGlyph(
        listOf(
            "M22 32h56a8 8 0 0 1 8 8v38a12 12 0 0 1-12 12h-48a12 12 0 0 1-12-12v-38a8 8 0 0 1 8-8z",
            "M33 34v-8a17 17 0 0 1 34 0v8h-7v-8a10 10 0 0 0-20 0v8z",
        ),
        listOf("M37 48a13 13 0 0 0 26 0" to 6f),
    )
    // Ando's own settings: a painter's palette with its dabs of paint, a brush laid across it.
    "settings" -> FilledGlyph(
        listOf(PALETTE),
        listOf("M22 54h.1" to 10f, "M32 40h.1" to 10f, "M48 36h.1" to 10f, PALETTE_BRUSH to 13f),
        listOf(PALETTE_BRUSH),
    )
    // A gear: the phone's own settings (Ando's are the palette).
    "phone_settings" -> FilledGlyph(listOf(GEAR_FILL), listOf("M50 50h.1" to 26f))
    else -> null
}

@Composable
private fun FilledIcon(id: String, color: Color, cutColor: Color, modifier: Modifier) {
    val phone = remember { parse(PHONE_PATH) }
    val glyph = remember(id) {
        filledGlyph(id)?.let { g -> Triple(g.solid.map(::parse), g.cuts.map { parse(it.first) to it.second }, g.over.map(::parse)) }
    }
    Canvas(modifier) {
        if (id == "phone_dial" || glyph == null) {
            val unit = size.width / 24f * 0.92f
            translate(size.width * 0.04f, size.width * 0.04f) {
                scale(unit, unit, pivot = Offset.Zero) {
                    drawPath(phone, color, style = Fill)
                    // A same-colour outline rounds the handset's corners.
                    drawPath(phone, color, style = Stroke(1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            return@Canvas
        }
        val unit = size.width / 100f
        scale(unit, unit, pivot = Offset.Zero) {
            glyph.first.forEach {
                drawPath(it, color, style = Fill)
                drawPath(it, color, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            glyph.second.forEach { (path, width) ->
                drawPath(path, cutColor, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            glyph.third.forEach {
                drawPath(it, color, style = Fill)
                drawPath(it, color, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

// ---- "Çizgi": thick strokes with round ends and corners ----

private fun linePaths(id: String): List<String> = when (id) {
    // A plain camera: the body with its top bump, and the lens.
    "camera" -> listOf(
        "M20 32h12l7-11h22l7 11h12a8 8 0 0 1 8 8v36a8 8 0 0 1-8 8h-60a8 8 0 0 1-8-8v-36a8 8 0 0 1 8-8z",
        "M50 43a14 14 0 1 0 0.01 0z",
    )
    "web" -> listOf("M50 12a38 38 0 1 0 0.01 0z", "M50 12c-20 20-20 56 0 76c20-20 20-56 0-76z", "M12 50H88")
    "calendar_add" -> listOf(
        "M22 22h56a10 10 0 0 1 10 10v46a10 10 0 0 1-10 10h-56a10 10 0 0 1-10-10v-46a10 10 0 0 1 10-10z",
        "M12 42H88", "M32 12v18", "M68 12v18", "M32 60h12", "M56 60h12",
    )
    "sms_new" -> listOf(
        "M28 14h44a16 16 0 0 1 16 16v22a16 16 0 0 1-16 16h-24l-24 20l4-21a16 16 0 0 1-16-15v-22a16 16 0 0 1 16-16z",
        "M34 41h.1", "M50 41h.1", "M66 41h.1",
    )
    "files_browse" -> listOf(
        "M20 20h20l9 10h31a9 9 0 0 1 9 9v34a9 9 0 0 1-9 9h-60a9 9 0 0 1-9-9v-44a9 9 0 0 1 9-9z",
        "M11 44H89",
    )
    "mail" -> listOf(
        "M21 22h58a9 9 0 0 1 9 9v38a9 9 0 0 1-9 9h-58a9 9 0 0 1-9-9v-38a9 9 0 0 1 9-9z",
        "M14 31l36 26l36-26",
    )
    "social" -> listOf("M50 84C20 62 10 46 10 32a18 18 0 0 1 40-6a18 18 0 0 1 40 6c0 14-10 30-40 52z")
    "youtube" -> listOf(
        "M24 24h52a12 12 0 0 1 12 12v28a12 12 0 0 1-12 12h-52a12 12 0 0 1-12-12v-28a12 12 0 0 1 12-12z",
        "M43 39v22l18-11z",
    )
    "music" -> listOf("M30 64a10 10 0 1 0 0.01 0z", "M70 56a10 10 0 1 0 0.01 0z", "M40 74V26l40-8v48")
    "maps" -> listOf("M50 10a28 28 0 0 1 28 28c0 20-28 50-28 50s-28-30-28-50a28 28 0 0 1 28-28z", "M50 38a9 9 0 1 0 0.01 0z")
    // Ayarlar: a painter's palette, open where the brush comes in, two dabs of paint, and the brush.
    "settings" -> listOf(
        "M62 28a33 33 0 1 0-19 60c3.06 0 5.5-2.44 5.5-5.5c0-1.43-0.55-2.71-1.43-3.7c-0.84-0.95-1.39-2.24-1.39-3.63c0-3.06 2.44-5.5 5.5-5.5H57.67c9 0 16-6 18-14",
        "M23 55h.1", "M31 41h.1",
        "M92 8L70 32", "M66 34l6 6c0 7-5 11-14 11c4-4 2-12 8-17z",
    )
    // A pencil, tip at the bottom left: the top bar's settings button.
    "edit" -> listOf(
        "M16 84l5-21l46-46a9 9 0 0 1 13 0l3 3a9 9 0 0 1 0 13l-46 46z",
        "M59 25l16 16",
        "M21 63l16 16",
    )
    "bank" -> listOf("M50 12l38 20h-76z", "M12 86H88", "M24 44v30", "M50 44v30", "M76 44v30")
    // A calculator: the four operations, two by two (+ −, × ÷).
    "calculator" -> CALC_OPS
    // A shield with a keyhole: codes for signing in.
    "authenticator" -> listOf("M50 10l34 12v24c0 22-14 36-34 44c-20-8-34-22-34-44v-24z", "M50 40a6 6 0 1 0 0.01 0z", "M50 47v12")
    // A page with lines of writing, open at the corner where a pencil writes.
    "notes" -> listOf(
        "M84 38V20a10 10 0 0 0-10-10H26a10 10 0 0 0-10 10v60a10 10 0 0 0 10 10h12",
        "M32 32H68", "M32 48H60", "M32 64H44",
        "M78 46l14 14-26 26-16 2 2-16z",
    )
    // The Play Store's mark: a rounded triangle crossed by two lines from its left corners.
    "play_store" -> listOf(PLAY_OUTLINE, "M24 16L61 65", "M24 84L61 35")
    "gallery" -> listOf(
        "M22 16h56a10 10 0 0 1 10 10v48a10 10 0 0 1-10 10h-56a10 10 0 0 1-10-10v-48a10 10 0 0 1 10-10z",
        "M34 30a7 7 0 1 0 0.01 0z",
        "M14 70l22-20l15 14l11-10l23 18",
    )
    "shopping" -> listOf(
        "M22 34h56a6 6 0 0 1 6 6v38a10 10 0 0 1-10 10h-48a10 10 0 0 1-10-10v-38a6 6 0 0 1 6-6z",
        "M36 34v-8a14 14 0 0 1 28 0v8",
    )
    "phone_settings" -> listOf(GEAR_LINE, "M50 38a12 12 0 1 0 0.01 0z")
    else -> emptyList()
}

@Composable
private fun LineIcon(id: String, color: Color, modifier: Modifier) {
    val phone = id == "phone_dial"
    val paths = remember(id) { if (phone) listOf(parse(PHONE_PATH)) else linePaths(id).map(::parse) }
    Canvas(modifier) {
        val unit = if (phone) size.width / 24f * 0.92f else size.width / 100f
        val inset = if (phone) size.width * 0.04f else 0f
        val stroke = Stroke(width = if (phone) 1.9f else 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        translate(inset, inset) {
            scale(unit, unit, pivot = Offset.Zero) {
                paths.forEach { drawPath(it, color, style = stroke) }
            }
        }
    }
}

/**
 * The weather as a line icon, in one colour: sun or moon when clear, a cloud (with the sun or moon
 * peeking out when partly cloudy), fog lines, rain drops, snow dots or a lightning bolt under it.
 */
@Composable
fun WeatherGlyph(code: Int, isDay: Boolean, color: Color, modifier: Modifier) {
    Canvas(modifier) { drawWeatherGlyph(code, isDay, color) }
}

/** [WeatherGlyph]'s drawing, also used outside Compose (the status strip draws it into a bitmap). */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWeatherGlyph(code: Int, isDay: Boolean, color: Color) {
    run {
        val u = size.width / 24f
        val stroke = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
        fun sun(cx: Float, cy: Float, r: Float, rays: Boolean) {
            drawCircle(color, r * u, Offset(cx * u, cy * u), style = stroke)
            if (rays) for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val c = kotlin.math.cos(a).toFloat()
                val s = kotlin.math.sin(a).toFloat()
                line(cx + c * (r + 2.2f), cy + s * (r + 2.2f), cx + c * (r + 4f), cy + s * (r + 4f))
            }
        }
        fun moon(cx: Float, cy: Float, r: Float) {
            val p = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(cx * u, cy * u), r * u))
            }
            val bite = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset((cx + r * 0.55f) * u, (cy - r * 0.45f) * u), r * 0.85f * u))
            }
            val crescent = androidx.compose.ui.graphics.Path().apply { op(p, bite, androidx.compose.ui.graphics.PathOperation.Difference) }
            drawPath(crescent, color, style = stroke)
        }
        fun cloud(dy: Float) {
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(7f * u, (17f + dy) * u)
                cubicTo(3.5f * u, (17f + dy) * u, 3.2f * u, (11.6f + dy) * u, 7.2f * u, (11.4f + dy) * u)
                cubicTo(7.8f * u, (7.4f + dy) * u, 13.6f * u, (6.4f + dy) * u, 15.2f * u, (10.2f + dy) * u)
                cubicTo(19.6f * u, (9.6f + dy) * u, 21.4f * u, (17f + dy) * u, 16.6f * u, (17f + dy) * u)
                close()
            }
            drawPath(p, color, style = stroke)
        }
        when (code) {
            0, 1 -> if (isDay) sun(12f, 12f, if (code == 0) 4.4f else 4f, rays = true) else moon(12f, 12f, 7f)
            2 -> {
                if (isDay) sun(8f, 8f, 3f, rays = false) else moon(8.5f, 8f, 4f)
                cloud(2.5f)
            }
            3 -> cloud(0f)
            45, 48 -> {
                line(4f, 9f, 20f, 9f); line(3f, 13f, 19f, 13f); line(5f, 17f, 21f, 17f)
            }
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
                cloud(-3f)
                line(8.5f, 17f, 7.5f, 20f); line(12.5f, 17f, 11.5f, 20f); line(16.5f, 17f, 15.5f, 20f)
            }
            71, 73, 75, 77, 85, 86 -> {
                cloud(-3f)
                listOf(8f to 18f, 12f to 20f, 16f to 18f).forEach { (x, y) -> drawCircle(color, 1.1f * u, Offset(x * u, y * u)) }
            }
            95, 96, 99 -> {
                cloud(-3f)
                val bolt = androidx.compose.ui.graphics.Path().apply {
                    moveTo(13f * u, 15f * u); lineTo(10.5f * u, 19f * u); lineTo(13.5f * u, 19f * u); lineTo(11.5f * u, 22.5f * u)
                }
                drawPath(bolt, color, style = stroke)
            }
            else -> {
                sun(8f, 8f, 3f, rays = false)
                cloud(2.5f)
            }
        }
    }
}

/**
 * The weather as a small coloured picture: a glowing sun or a pale moon, soft clouds, blue rain,
 * snow or a yellow bolt. Drawn on a 48-unit grid.
 */
@Composable
fun WeatherIllustration(code: Int, isDay: Boolean, modifier: Modifier, mono: Color? = null, gap: Color = AndoCard) {
    // In one colour ([mono]) everything is solid in it, with a thin [gap] outline keeping the
    // overlapping shapes apart.
    fun k(c: Color): Color = mono ?: c
    Canvas(modifier) {
        val u = size.width / 48f
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        fun sun(cx: Float, cy: Float, r: Float) {
            if (mono != null) {
                drawCircle(mono, r * u, o(cx, cy))
                return
            }
            drawCircle(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    listOf(Color(0x66FFC83D), Color(0x00FFC83D)), center = o(cx, cy), radius = r * 1.9f * u,
                ),
                r * 1.9f * u, o(cx, cy),
            )
            drawCircle(
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFFD84D), Color(0xFFFF9F1C)), o(cx - r, cy - r), o(cx + r, cy + r)),
                r * u, o(cx, cy),
            )
        }
        fun moon(cx: Float, cy: Float, r: Float) {
            val p = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(o(cx, cy), r * u)) }
            val bite = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(o(cx + r * 0.5f, cy - r * 0.4f), r * 0.82f * u))
            }
            val crescent = androidx.compose.ui.graphics.Path().apply { op(p, bite, androidx.compose.ui.graphics.PathOperation.Difference) }
            if (mono != null) {
                drawPath(crescent, mono)
                return
            }
            drawCircle(Color(0x33C9D4FF), r * 1.6f * u, o(cx, cy))
            drawPath(crescent, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFF4F1D0), Color(0xFFC9C2A0)), o(cx - r, cy - r), o(cx + r, cy + r)))
        }
        fun cloud(dx: Float, dy: Float, scale: Float, top: Color, bottom: Color) {
            fun c(x: Float, y: Float, r: Float) = Triple(dx + x * scale, dy + y * scale, r * scale)
            val parts = listOf(c(15f, 30f, 7f), c(23f, 24f, 9.5f), c(32f, 28f, 7.5f))
            val body = androidx.compose.ui.graphics.Path().apply {
                parts.forEach { (x, y, r) -> addOval(androidx.compose.ui.geometry.Rect(o(x, y), r * u)) }
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        (dx + 15f * scale) * u, (dy + 28f * scale) * u, (dx + 32f * scale) * u, (dy + 37f * scale) * u,
                        androidx.compose.ui.geometry.CornerRadius(4f * u),
                    ),
                )
            }
            // A soft shadow under it, then the cloud lit from above.
            if (mono != null) {
                drawPath(body, gap, style = Stroke(3.5f * u, join = StrokeJoin.Round))
                drawPath(body, mono)
                return
            }
            translate(0f, 1.5f * u) { drawPath(body, Color(0x22000000)) }
            drawPath(body, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, bottom), (dy + 14f * scale) * u, (dy + 37f * scale) * u))
        }
        val white = Color(0xFFFFFFFF) to Color(0xFFDCE3EC)
        val grey = Color(0xFFE3E7ED) to Color(0xFFA9B3C0)
        val storm = Color(0xFFB9C1CC) to Color(0xFF6E7886)
        fun drops(color: Color) {
            listOf(17f to 40f, 24f to 43f, 31f to 40f).forEach { (x, y) ->
                drawLine(k(color), o(x + 1.2f, y - 3f), o(x - 0.6f, y + 1.5f), strokeWidth = 2.6f * u, cap = StrokeCap.Round)
            }
        }
        when (code) {
            0, 1 -> if (isDay) sun(24f, 24f, if (code == 0) 11f else 10f) else moon(24f, 24f, 12f)
            2 -> {
                if (isDay) sun(30f, 16f, 8f) else moon(30f, 16f, 8f)
                cloud(-2f, 4f, 1f, white.first, white.second)
            }
            3 -> {
                cloud(6f, -6f, 0.8f, grey.first, grey.second)
                cloud(-2f, 4f, 1f, white.first, white.second)
            }
            45, 48 -> {
                cloud(0f, -4f, 1f, grey.first, grey.second)
                listOf(36f to 0f, 41f to 3f).forEach { (y, x) ->
                    drawLine(k(Color(0xFFB4BCC8)), o(9f + x, y), o(39f + x, y), strokeWidth = 2.6f * u, cap = StrokeCap.Round)
                }
            }
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
                if (code in 80..82 && isDay) sun(32f, 12f, 7f)
                cloud(0f, -4f, 1f, grey.first, grey.second)
                drops(Color(0xFF3D8BFF))
            }
            71, 73, 75, 77, 85, 86 -> {
                cloud(0f, -4f, 1f, white.first, white.second)
                listOf(17f to 40f, 24f to 44f, 31f to 40f).forEach { (x, y) -> drawCircle(k(Color(0xFF9EC9FF)), 2.2f * u, o(x, y)) }
            }
            95, 96, 99 -> {
                cloud(0f, -4f, 1f, storm.first, storm.second)
                val bolt = androidx.compose.ui.graphics.Path().apply {
                    moveTo(26f * u, 31f * u); lineTo(19f * u, 40f * u); lineTo(24f * u, 40f * u); lineTo(20f * u, 47f * u)
                    lineTo(30f * u, 37f * u); lineTo(25f * u, 37f * u); close()
                }
                drawPath(bolt, gap, style = Stroke(3f * u, join = StrokeJoin.Round))
                drawPath(bolt, k(Color(0xFFFFC21A)))
            }
            else -> cloud(-2f, 4f, 1f, white.first, white.second)
        }
    }
}

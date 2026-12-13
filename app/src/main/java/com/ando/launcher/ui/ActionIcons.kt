package com.ando.launcher.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.ando.launcher.ui.theme.AndoTextPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The looks the quick-action icons can take (Ayarlar → Aksiyon ikonları). */
enum class ActionIconStyle(val label: String) {
    COLOR("Renkli"),
    LINE("Çizgi"),
    SOLID("Dolgulu"),
    PASTEL("Pastel"),
    REAL("Gerçekçi"),
    TOY("Oyuncak"),
}

object ActionIconStyleStore {
    private const val PREFS = "ando_settings"
    private const val KEY = "action_icon_style"

    val current = mutableStateOf(ActionIconStyle.COLOR)

    fun load(context: Context) {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        current.value = ActionIconStyle.values().firstOrNull { it.name == name } ?: ActionIconStyle.COLOR
    }

    fun set(context: Context, style: ActionIconStyle) {
        current.value = style
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, style.name) }
    }
}

/** One quick-action icon in [style]; a faded icon means the action still needs a permission. */
@Composable
fun ActionIcon(
    id: String,
    icon: ImageVector,
    accent: Color,
    style: ActionIconStyle,
    enabled: Boolean,
    contentDescription: String?,
    size: Dp = 52.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        when (style) {
            ActionIconStyle.COLOR -> Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(size * 0.62f))
            ActionIconStyle.LINE -> LineIcon(id, AndoTextPrimary, Modifier.size(size))
            ActionIconStyle.SOLID -> Box(Modifier.size(size).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
            }
            ActionIconStyle.PASTEL -> Box(
                Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(accent.wash(0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent.deep(0.1f), modifier = Modifier.size(size * 0.5f))
            }
            ActionIconStyle.REAL -> SkeuoIcon(id, accent, Modifier.size(size))
            ActionIconStyle.TOY -> ToyIcon(id, Modifier.size(size))
        }
    }
}

// ---- "Çizgi": thick strokes with round ends and corners, filling the whole icon box ----

private const val PHONE_PATH =
    "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"

/** Outlines on a 100×100 grid. */
private fun linePaths(id: String): List<String> = when (id) {
    "camera" -> listOf(
        "M19 30h62a9 9 0 0 1 9 9v34a9 9 0 0 1-9 9h-62a9 9 0 0 1-9-9v-34a9 9 0 0 1 9-9z",
        "M36 30v-6a5 5 0 0 1 5-5h18a5 5 0 0 1 5 5v6",
        "M50 41a15 15 0 1 0 0.01 0z",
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
    else -> emptyList()
}

@Composable
private fun LineIcon(id: String, color: Color, modifier: Modifier) {
    val paths = remember(id) {
        if (id == "phone_dial") {
            listOf(androidx.compose.ui.graphics.vector.PathParser().parsePathString(PHONE_PATH).toPath())
        } else {
            linePaths(id).map { androidx.compose.ui.graphics.vector.PathParser().parsePathString(it).toPath() }
        }
    }
    Canvas(modifier) {
        // The handset comes on a 24 grid (drawn a little inset); everything else on a 100 grid.
        val phone = id == "phone_dial"
        val unit = if (phone) size.width / 24f * 0.92f else size.width / 100f
        val inset = if (phone) size.width * 0.04f else 0f
        val stroke = Stroke(
            width = (if (phone) 1.9f else 7f),
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        translate(inset, inset) {
            scale(unit, unit, pivot = Offset.Zero) {
                paths.forEach { drawPath(it, color, style = stroke) }
            }
        }
    }
}

// ---- "Oyuncak": chubby, shiny plastic toys ----

private val ToyPurple = Color(0xFF7B5CFA)
private val ToyRed = Color(0xFFFF4D5E)
private val ToyBlue = Color(0xFF2E9BFF)
private val ToyGreen = Color(0xFF22C55E)
private val ToyYellow = Color(0xFFFFC62E)

private fun toyPath(d: String): Path = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath()
private fun toyRect(x: Float, y: Float, w: Float, h: Float, r: Float): Path =
    Path().apply { addRoundRect(RoundRect(Rect(x, y, x + w, y + h), CornerRadius(r))) }
private fun toyCircle(cx: Float, cy: Float, r: Float): Path = Path().apply { addOval(Rect(Offset(cx, cy), r)) }
private fun toyUnion(vararg parts: Path): Path = parts.reduce { a, b -> Path.combine(PathOperation.Union, a, b) }

/**
 * One moulded plastic part on the 100-unit grid: a soft shadow under it, a body that is lighter
 * on top, a bright bevel along its upper edge and a dark one along its lower edge.
 */
private fun DrawScope.puff(path: Path, color: Color) {
    val bounds = path.getBounds()
    val body = Brush.verticalGradient(
        listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.22f), color, androidx.compose.ui.graphics.lerp(color, Color.Black, 0.12f)),
        startY = bounds.top, endY = bounds.bottom,
    )
    translate(0f, 2.5f) { drawPath(path, Color.Black.copy(alpha = 0.28f)) }
    clipPath(path) {
        drawPath(path, androidx.compose.ui.graphics.lerp(color, Color.Black, 0.32f))
        translate(0f, -3.5f) {
            clipPath(path) {
                translate(0f, 3.5f) {
                    drawPath(path, androidx.compose.ui.graphics.lerp(color, Color.White, 0.55f))
                    translate(0f, 2.2f) { drawPath(path, body) }
                }
            }
        }
    }
}

private fun DrawScope.toyGloss(cx: Float, cy: Float, rx: Float, ry: Float, degrees: Float, alpha: Float) {
    rotate(degrees, Offset(cx, cy)) {
        drawOval(Color.White.copy(alpha = alpha), topLeft = Offset(cx - rx, cy - ry), size = Size(rx * 2, ry * 2))
    }
}

private fun DrawScope.toyGround(y: Float, rx: Float) {
    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.4f), Color.Transparent), center = Offset(50f, y), radius = rx),
        topLeft = Offset(50f - rx, y - 5f), size = Size(rx * 2, 10f),
    )
}

private fun toyStar(cx: Float, cy: Float, outer: Float, inner: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val a = -Math.PI / 2 + i * Math.PI / 5
        val r = if (i % 2 == 0) outer else inner
        val x = cx + r * kotlin.math.cos(a).toFloat()
        val y = cy + r * kotlin.math.sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun ToyIcon(id: String, modifier: Modifier) {
    val text = rememberTextMeasurer()
    val day = remember { Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString() }
    Canvas(modifier) {
        val u = size.width / 100f
        scale(u, u, pivot = Offset.Zero) {
            when (id) {
                "camera" -> {
                    toyGround(92f, 40f)
                    puff(toyRect(28f, 15f, 28f, 18f, 7f), Color(0xFF5A3FD6))
                    puff(toyRect(7f, 26f, 86f, 60f, 19f), ToyPurple)
                    puff(toyCircle(78f, 25f, 8.5f), ToyRed)
                    puff(toyRect(15f, 35f, 17f, 10f, 5f), Color(0xFFFFD23F))
                    puff(toyCircle(52f, 58f, 24f), Color.White)
                    puff(toyCircle(52f, 58f, 17.5f), Color(0xFF2ED3E6))
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFF5B7CFF), Color(0xFF1B2A6B), Color(0xFF0A0F2E)), center = Offset(48f, 54f), radius = 16f),
                        radius = 12f, center = Offset(52f, 58f),
                    )
                    toyGloss(47f, 53f, 4.6f, 3f, -30f, 0.9f)
                    drawCircle(Color.White.copy(alpha = 0.6f), radius = 1.8f, center = Offset(57f, 63f))
                    toyGloss(20f, 33f, 6f, 2.2f, -20f, 0.45f)
                }
                "web" -> {
                    toyGround(95f, 26f)
                    puff(toyRect(44f, 76f, 12f, 12f, 3f), Color(0xFFE23B4C))
                    puff(toyRect(27f, 84f, 46f, 11f, 5.5f), ToyRed)
                    val ball = toyCircle(50f, 45f, 35f)
                    puff(ball, ToyBlue)
                    clipPath(ball) {
                        val land = Color(0xFF45D16A)
                        puff(toyPath("M18 30q8-14 22-12q6 6-2 12q8 4 4 12q-8 2-10 12q-10-2-12-12q-6-4-2-12z"), land)
                        puff(toyPath("M58 22q12-4 20 6q4 10-4 14q2 10-8 14q-8-2-6-12q-8-6-2-22z"), land)
                        puff(toyPath("M40 66q8-4 14 2q2 8-6 12q-8-2-8-14z"), land)
                    }
                    toyGloss(34f, 26f, 11f, 6f, -35f, 0.8f)
                    drawCircle(Color.White.copy(alpha = 0.6f), radius = 2.5f, center = Offset(24f, 40f))
                }
                "calendar_add" -> {
                    toyGround(94f, 36f)
                    puff(toyRect(11f, 20f, 78f, 70f, 17f), Color.White)
                    puff(toyPath("M11 42v-5a17 17 0 0 1 17-17h44a17 17 0 0 1 17 17v5z"), ToyRed)
                    puff(toyRect(27f, 9f, 11f, 22f, 5.5f), ToyBlue)
                    puff(toyRect(62f, 9f, 11f, 22f, 5.5f), ToyBlue)
                    toyGloss(22f, 27f, 5f, 2f, -20f, 0.5f)
                }
                "phone_dial" -> {
                    toyGround(93f, 36f)
                    rotate(-38f, Offset(50f, 50f)) {
                        puff(
                            toyUnion(
                                toyPath("M12 46Q50 10 88 46L78 54Q50 34 22 54Z"),
                                toyRect(6f, 38f, 28f, 36f, 13f),
                                toyRect(66f, 38f, 28f, 36f, 13f),
                            ),
                            ToyGreen,
                        )
                        val hole = Color(0xFF0D7A36).copy(alpha = 0.7f)
                        listOf(15f to 63f, 22f to 63f, 18.5f to 57f, 76f to 63f, 83f to 63f, 79.5f to 57f).forEach { (x, y) ->
                            drawCircle(hole, radius = 2f, center = Offset(x, y))
                        }
                        drawPath(
                            toyPath("M30 35Q50 25 70 35"), Color.White.copy(alpha = 0.6f),
                            style = Stroke(3.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        )
                    }
                }
                "sms_new" -> {
                    toyGround(94f, 32f)
                    puff(toyUnion(toyRect(7f, 12f, 86f, 58f, 27f), toyPath("M22 58L13 92L54 66Z")), ToyBlue)
                    listOf(31f, 50f, 69f).forEach { puff(toyCircle(it, 41f, 7.5f), Color.White) }
                    toyGloss(28f, 22f, 10f, 3.5f, -18f, 0.6f)
                }
                "files_browse" -> {
                    toyGround(94f, 40f)
                    puff(toyPath("M7 30a10 10 0 0 1 10-10h20l10 10h36a10 10 0 0 1 10 10v36a10 10 0 0 1-10 10h-66a10 10 0 0 1-10-10z"), Color(0xFFE08A00))
                    rotate(-5f, Offset(50f, 46f)) {
                        puff(toyRect(20f, 26f, 58f, 40f, 6f), Color.White)
                        val line = Stroke(3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawPath(toyPath("M29 36h36M29 44h26"), Color(0xFFB9C2D0), style = line)
                    }
                    puff(toyRect(5f, 46f, 90f, 44f, 13f), ToyYellow)
                    puff(toyStar(50f, 68f, 12f, 5.5f), ToyRed)
                    toyGloss(18f, 53f, 7f, 2.2f, -10f, 0.55f)
                }
                else -> puff(toyCircle(50f, 50f, 36f), ToyBlue)
            }
        }
        if (id == "calendar_add") {
            val layout = text.measure(day, TextStyle(color = Color(0xFF3B3B4A), fontWeight = FontWeight.Black, fontSize = (size.width * 0.36f).toSp()))
            drawText(layout, topLeft = Offset((size.width - layout.size.width) / 2f, size.height * 0.655f - layout.size.height / 2f))
        }
    }
}

// ---- "Gerçekçi": little objects drawn with light, shadow and gloss ----

@Composable
private fun SkeuoIcon(id: String, accent: Color, modifier: Modifier) {
    val text = rememberTextMeasurer()
    val handset = rememberVectorPainter(Icons.Filled.Call)
    val day = remember { Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString() }
    val weekday = remember { SimpleDateFormat("EEE", Locale("tr")).format(Date()).uppercase(Locale("tr")) }
    Canvas(modifier) {
        when (id) {
            "camera" -> drawCamera()
            "web" -> drawGlobe()
            "calendar_add" -> drawCalendar(text, day, weekday)
            "phone_dial" -> {
                drawPhoneButton()
                // The handset, with a soft shadow under it.
                val s = size.width * 0.4f
                val topLeft = Offset((size.width - s) / 2f, size.height * 0.46f - s / 2f)
                translate(topLeft.x + size.width * 0.015f, topLeft.y + size.width * 0.025f) {
                    with(handset) { draw(Size(s, s), alpha = 0.45f, colorFilter = ColorFilter.tint(Color(0xFF0A3D18))) }
                }
                translate(topLeft.x, topLeft.y) {
                    with(handset) { draw(Size(s, s), colorFilter = ColorFilter.tint(Color.White)) }
                }
            }
            "sms_new" -> drawBubble()
            "files_browse" -> drawFolder()
            else -> drawCircle(accent)
        }
    }
}

private fun DrawScope.groundShadow(y: Float = 0.9f, width: Float = 0.8f) {
    val w = size.width
    val h = size.height
    drawOval(
        Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.38f), Color.Transparent),
            center = Offset(w / 2f, h * y),
            radius = w * width / 2f,
        ),
        topLeft = Offset(w * (1 - width) / 2f, h * (y - 0.06f)),
        size = Size(w * width, h * 0.12f),
    )
}

private fun DrawScope.drawCamera() {
    val w = size.width
    val h = size.height
    groundShadow(0.88f, 0.86f)
    // Shutter housing and the red shutter button on top.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFF1F2F4), Color(0xFF9EA3AA)), startY = h * 0.15f, endY = h * 0.3f),
        topLeft = Offset(w * 0.3f, h * 0.15f), size = Size(w * 0.38f, h * 0.16f), cornerRadius = CornerRadius(w * 0.05f),
    )
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFF9E94), Color(0xFFD32F2F), Color(0xFF8E1B1B)), center = Offset(w * 0.77f, h * 0.2f), radius = w * 0.07f),
        radius = w * 0.06f, center = Offset(w * 0.78f, h * 0.23f),
    )
    // Brushed-metal body.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFFAFBFC), Color(0xFFC3C8CF), Color(0xFF848A93)), startY = h * 0.26f, endY = h * 0.82f),
        topLeft = Offset(w * 0.06f, h * 0.26f), size = Size(w * 0.88f, h * 0.56f), cornerRadius = CornerRadius(w * 0.1f),
    )
    // Leather band with a little grain.
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF4A3A31), Color(0xFF1F1714)), startY = h * 0.42f, endY = h * 0.7f),
        topLeft = Offset(w * 0.06f, h * 0.42f), size = Size(w * 0.88f, h * 0.28f),
    )
    var gy = h * 0.45f
    while (gy < h * 0.69f) {
        var gx = w * 0.09f
        while (gx < w * 0.92f) {
            drawCircle(Color.White.copy(alpha = 0.07f), radius = w * 0.006f, center = Offset(gx, gy))
            gx += w * 0.035f
        }
        gy += h * 0.035f
    }
    drawLine(Color.White.copy(alpha = 0.75f), Offset(w * 0.14f, h * 0.275f), Offset(w * 0.86f, h * 0.275f), strokeWidth = w * 0.012f)
    // Flash window.
    drawRoundRect(
        Brush.linearGradient(listOf(Color.White, Color(0xFFB0BEC5)), start = Offset(w * 0.13f, h * 0.31f), end = Offset(w * 0.29f, h * 0.39f)),
        topLeft = Offset(w * 0.13f, h * 0.31f), size = Size(w * 0.16f, h * 0.08f), cornerRadius = CornerRadius(w * 0.02f),
    )
    // The lens: chrome ring, black barrel, deep glass with a violet coating and two glints.
    val c = Offset(w * 0.5f, h * 0.55f)
    drawCircle(
        Brush.linearGradient(listOf(Color.White, Color(0xFF5F656C)), start = Offset(c.x - w * 0.25f, c.y - w * 0.25f), end = Offset(c.x + w * 0.25f, c.y + w * 0.25f)),
        radius = w * 0.25f, center = c,
    )
    drawCircle(Color(0xFF24282C), radius = w * 0.205f, center = c)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF4A5BC0), Color(0xFF161B38), Color(0xFF040507)), center = Offset(c.x - w * 0.04f, c.y - w * 0.04f), radius = w * 0.19f),
        radius = w * 0.18f, center = c,
    )
    drawCircle(
        Brush.radialGradient(listOf(Color(0xB39575CD), Color.Transparent), center = Offset(c.x + w * 0.06f, c.y + w * 0.06f), radius = w * 0.1f),
        radius = w * 0.1f, center = Offset(c.x + w * 0.06f, c.y + w * 0.06f),
    )
    drawOval(Color.White.copy(alpha = 0.55f), topLeft = Offset(c.x - w * 0.11f, c.y - w * 0.12f), size = Size(w * 0.09f, w * 0.06f))
    drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.018f, center = Offset(c.x + w * 0.07f, c.y - w * 0.08f))
}

/** A closed, rounded blob through [points] (relative to [c], in units of [r]). */
private fun blob(c: Offset, r: Float, points: List<Pair<Float, Float>>): Path {
    val p = points.map { Offset(c.x + it.first * r, c.y + it.second * r) }
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
    return Path().apply {
        val start = mid(p.last(), p.first())
        moveTo(start.x, start.y)
        p.forEachIndexed { i, point ->
            val next = mid(point, p[(i + 1) % p.size])
            quadraticBezierTo(point.x, point.y, next.x, next.y)
        }
        close()
    }
}

private fun DrawScope.drawGlobe() {
    val w = size.width
    val h = size.height
    val c = Offset(w * 0.5f, h * 0.42f)
    val r = w * 0.33f
    groundShadow(0.93f, 0.6f)
    // Brass stand: stem and foot.
    val brass = Brush.horizontalGradient(listOf(Color(0xFF8A6A1E), Color(0xFFF3D27A), Color(0xFF9C7624)))
    drawRect(brass, topLeft = Offset(c.x - w * 0.025f, c.y + r * 1.1f), size = Size(w * 0.05f, h * 0.12f))
    drawOval(brass, topLeft = Offset(w * 0.28f, h * 0.84f), size = Size(w * 0.44f, h * 0.09f))
    // Ocean.
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF7FD3FF), Color(0xFF1E7FD8), Color(0xFF0A2C66)), center = Offset(c.x - r * 0.35f, c.y - r * 0.35f), radius = r * 1.5f),
        radius = r, center = c,
    )
    val sphere = Path().apply { addOval(Rect(c, r)) }
    clipPath(sphere) {
        val land = Brush.linearGradient(listOf(Color(0xFF9BE07A), Color(0xFF3E9B3A), Color(0xFF256B26)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r))
        drawPath(blob(c, r, listOf(-0.55f to -0.62f, -0.15f to -0.72f, -0.05f to -0.38f, -0.3f to -0.1f, -0.18f to 0.25f, -0.35f to 0.72f, -0.55f to 0.3f, -0.78f to -0.1f)), land)
        drawPath(blob(c, r, listOf(0.15f to -0.58f, 0.55f to -0.52f, 0.72f to -0.15f, 0.45f to 0.05f, 0.52f to 0.42f, 0.25f to 0.58f, 0.1f to 0.2f, 0.22f to -0.1f)), land)
        // Latitude and longitude lines.
        val grid = Color.White.copy(alpha = 0.18f)
        drawOval(grid, topLeft = Offset(c.x - r, c.y - r * 0.18f), size = Size(r * 2, r * 0.36f), style = Stroke(w * 0.008f))
        drawOval(grid, topLeft = Offset(c.x - r * 0.45f, c.y - r), size = Size(r * 0.9f, r * 2), style = Stroke(w * 0.008f))
        // Night side.
        drawCircle(
            Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.4f)), center = Offset(c.x - r * 0.3f, c.y - r * 0.3f), radius = r * 1.6f),
            radius = r, center = c,
        )
    }
    // Brass meridian ring around the globe.
    drawArc(
        brass, startAngle = 120f, sweepAngle = 230f, useCenter = false,
        topLeft = Offset(c.x - r * 1.12f, c.y - r * 1.12f), size = Size(r * 2.24f, r * 2.24f), style = Stroke(w * 0.035f),
    )
    // Glass-like highlight.
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.8f), Color.Transparent), center = Offset(c.x - r * 0.42f, c.y - r * 0.45f), radius = r * 0.45f),
        radius = r * 0.45f, center = Offset(c.x - r * 0.42f, c.y - r * 0.45f),
    )
}

private fun DrawScope.drawCalendar(text: TextMeasurer, day: String, weekday: String) {
    val w = size.width
    val h = size.height
    groundShadow(0.92f, 0.82f)
    val left = w * 0.12f
    val top = h * 0.17f
    val pageW = w * 0.76f
    val pageH = h * 0.72f
    val corner = CornerRadius(w * 0.1f)
    // Pages stacked underneath.
    drawRoundRect(Color(0xFFC9C9CE), topLeft = Offset(left, top + h * 0.03f), size = Size(pageW, pageH), cornerRadius = corner)
    drawRoundRect(Color(0xFFE4E4E8), topLeft = Offset(left, top + h * 0.015f), size = Size(pageW, pageH), cornerRadius = corner)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White, Color(0xFFEDEDF0)), startY = top, endY = top + pageH),
        topLeft = Offset(left, top), size = Size(pageW, pageH), cornerRadius = corner,
    )
    // Red header with a gloss.
    val headerH = h * 0.22f
    val header = Path().apply {
        addRoundRect(RoundRect(Rect(left, top, left + pageW, top + headerH), topLeft = corner, topRight = corner, bottomLeft = CornerRadius.Zero, bottomRight = CornerRadius.Zero))
    }
    drawPath(header, Brush.verticalGradient(listOf(Color(0xFFFF7A6B), Color(0xFFD7322A), Color(0xFFA91E18)), startY = top, endY = top + headerH))
    drawRect(Color.White.copy(alpha = 0.22f), topLeft = Offset(left + w * 0.04f, top + h * 0.02f), size = Size(pageW - w * 0.08f, headerH * 0.32f))
    val weekdayLayout = text.measure(weekday, TextStyle(color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (w * 0.12f).toSp()))
    drawText(weekdayLayout, topLeft = Offset(left + (pageW - weekdayLayout.size.width) / 2f, top + (headerH - weekdayLayout.size.height) / 2f + h * 0.01f))
    // Binder rings.
    listOf(0.32f, 0.68f).forEach { x ->
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFF7B8087), Color(0xFFF5F6F8), Color(0xFF7B8087)), startX = w * x - w * 0.03f, endX = w * x + w * 0.03f),
            topLeft = Offset(w * x - w * 0.03f, h * 0.09f), size = Size(w * 0.06f, h * 0.14f), cornerRadius = CornerRadius(w * 0.03f),
        )
    }
    // Today's date.
    val dayLayout = text.measure(day, TextStyle(color = Color(0xFF26262B), fontWeight = FontWeight.Black, fontSize = (w * 0.34f).toSp()))
    val bodyTop = top + headerH
    drawText(dayLayout, topLeft = Offset(left + (pageW - dayLayout.size.width) / 2f, bodyTop + (pageH - headerH - dayLayout.size.height) / 2f))
}

private fun DrawScope.drawPhoneButton() {
    val w = size.width
    val h = size.height
    val c = Offset(w * 0.5f, h * 0.46f)
    groundShadow(0.9f, 0.76f)
    // Chrome bezel.
    drawCircle(
        Brush.linearGradient(listOf(Color(0xFFFDFDFD), Color(0xFF8D939B), Color(0xFF5A5F66)), start = Offset(c.x, c.y - w * 0.42f), end = Offset(c.x, c.y + w * 0.42f)),
        radius = w * 0.42f, center = c,
    )
    drawCircle(Color(0xFF0E3B1C), radius = w * 0.37f, center = c)
    // Glossy green button.
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF8BF0A3), Color(0xFF26A94B), Color(0xFF0D5A26)), center = Offset(c.x - w * 0.1f, c.y - w * 0.12f), radius = w * 0.45f),
        radius = w * 0.355f, center = c,
    )
    drawOval(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.Transparent), startY = c.y - w * 0.33f, endY = c.y),
        topLeft = Offset(c.x - w * 0.26f, c.y - w * 0.33f), size = Size(w * 0.52f, w * 0.3f),
    )
}

private fun DrawScope.drawBubble() {
    val w = size.width
    val h = size.height
    groundShadow(0.9f, 0.74f)
    val body = Path().apply {
        addRoundRect(RoundRect(Rect(w * 0.08f, h * 0.16f, w * 0.92f, h * 0.7f), CornerRadius(w * 0.24f)))
    }
    val tail = Path().apply {
        moveTo(w * 0.24f, h * 0.6f)
        quadraticBezierTo(w * 0.24f, h * 0.8f, w * 0.12f, h * 0.86f)
        quadraticBezierTo(w * 0.36f, h * 0.84f, w * 0.46f, h * 0.66f)
        close()
    }
    val bubble = Path().apply { op(body, tail, PathOperation.Union) }
    drawPath(bubble, Brush.verticalGradient(listOf(Color(0xFF8CCBFF), Color(0xFF2F86F0), Color(0xFF1350B0)), startY = h * 0.16f, endY = h * 0.86f))
    drawPath(bubble, Color(0xFF0D3C86).copy(alpha = 0.55f), style = Stroke(w * 0.014f))
    clipPath(bubble) {
        drawOval(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.05f)), startY = h * 0.12f, endY = h * 0.44f),
            topLeft = Offset(w * 0.12f, h * 0.12f), size = Size(w * 0.76f, h * 0.32f),
        )
    }
    listOf(0.33f, 0.5f, 0.67f).forEach { x ->
        drawCircle(Color(0xFF0D3C86).copy(alpha = 0.35f), radius = w * 0.055f, center = Offset(w * x, h * 0.455f))
        drawCircle(Color.White, radius = w * 0.05f, center = Offset(w * x, h * 0.44f))
    }
}

private fun DrawScope.drawFolder() {
    val w = size.width
    val h = size.height
    groundShadow(0.92f, 0.86f)
    val manilaBack = Brush.verticalGradient(listOf(Color(0xFFE6B651), Color(0xFFB98326)), startY = h * 0.2f, endY = h * 0.86f)
    // Back panel with its tab.
    drawRoundRect(manilaBack, topLeft = Offset(w * 0.08f, h * 0.22f), size = Size(w * 0.36f, h * 0.14f), cornerRadius = CornerRadius(w * 0.05f))
    drawRoundRect(manilaBack, topLeft = Offset(w * 0.08f, h * 0.3f), size = Size(w * 0.84f, h * 0.56f), cornerRadius = CornerRadius(w * 0.06f))
    // Papers sticking out.
    drawRect(Color(0xFFFFF7D6), topLeft = Offset(w * 0.2f, h * 0.26f), size = Size(w * 0.62f, h * 0.4f))
    drawRect(Color.White, topLeft = Offset(w * 0.15f, h * 0.31f), size = Size(w * 0.66f, h * 0.4f))
    listOf(0.37f, 0.42f, 0.47f).forEach { y ->
        drawLine(Color(0xFFB0BEC5), Offset(w * 0.22f, h * y), Offset(w * 0.72f, h * y), strokeWidth = w * 0.012f)
    }
    // Front panel with a gloss line and a label.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFFFDE85), Color(0xFFF2B640), Color(0xFFD38F22)), startY = h * 0.44f, endY = h * 0.86f),
        topLeft = Offset(w * 0.06f, h * 0.44f), size = Size(w * 0.88f, h * 0.42f), cornerRadius = CornerRadius(w * 0.06f),
    )
    drawLine(Color.White.copy(alpha = 0.6f), Offset(w * 0.12f, h * 0.455f), Offset(w * 0.88f, h * 0.455f), strokeWidth = w * 0.012f)
    drawRoundRect(Color.White.copy(alpha = 0.9f), topLeft = Offset(w * 0.33f, h * 0.58f), size = Size(w * 0.34f, h * 0.12f), cornerRadius = CornerRadius(w * 0.02f))
    drawLine(Color(0xFF9E9E9E), Offset(w * 0.38f, h * 0.64f), Offset(w * 0.62f, h * 0.64f), strokeWidth = w * 0.012f)
}

package com.ando.launcher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ando.launcher.notifications.StripStyle
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary

/** The strip's shape, shared by home's strip and the setting previews (the strip over apps draws the same). */
object StripPaint {
    /**
     * [b] tall in [strip]; outward corners round its lower corners off into [app]; inward ones
     * curve [r] below it at both sides.
     */
    fun DrawScope.drawStrip(strip: Color, app: Color, corners: StripStyle.Corners, r: Float, b: Float) {
        val w = size.width
        when (corners) {
            StripStyle.Corners.NONE -> drawRect(strip, size = Size(w, b))
            StripStyle.Corners.OUTER -> {
                val rr = r.coerceAtMost(b)
                drawRect(app, size = Size(w, b))
                drawPath(
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                0f, -rr, w, b,
                                topLeftCornerRadius = CornerRadius.Zero,
                                topRightCornerRadius = CornerRadius.Zero,
                                bottomRightCornerRadius = CornerRadius(rr),
                                bottomLeftCornerRadius = CornerRadius(rr),
                            ),
                        )
                    },
                    strip,
                )
            }
            StripStyle.Corners.INNER -> {
                drawRect(strip, size = Size(w, b))
                listOf(0f to r, w to w - r).forEach { (cornerX, centreX) ->
                    val square = Path().apply { addRect(Rect(minOf(cornerX, centreX), b, maxOf(cornerX, centreX), b + r)) }
                    val round = Path().apply { addOval(Rect(Offset(centreX, b + r), r)) }
                    drawPath(Path().apply { op(square, round, PathOperation.Difference) }, strip)
                }
            }
        }
    }
}

/** A colour that reads on [on]: near-black on light, near-white on dark. */
private fun ink(on: Color): Color =
    if (androidx.core.graphics.ColorUtils.calculateLuminance(on.toArgb()) > 0.5) Color(0xFF16161B) else Color(0xFFF2F2F5)

/** The sample app the previews show the strip over. */
private val PreviewApp = Color(0xFF5B7CFA)

/**
 * A phone's top, small: an app (or home) under the strip in [tone] with [corners] of [radius], the
 * app's icon and name at the left of the strip, the time at the right.
 */
private fun DrawScope.drawPhoneTop(
    tone: StripStyle.Tone,
    corners: StripStyle.Corners,
    radius: StripStyle.Radius,
    home: Boolean = false,
    homeOn: Boolean = true,
    slim: Boolean = true,
) {
    val u = size.width / 100f
    val frame = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(14 * u))) }
    val homeBg = Color(0xFFEDEEF3)
    val app = if (home) homeBg else PreviewApp
    val strip = Color(stripFor(tone, app))
    clipPath(frame) {
        drawRect(app)
        val b = when {
            home && !homeOn -> 0f
            home && !slim -> 26 * u
            else -> 15 * u
        }
        val r = radius.dp / 28f * 16 * u
        if (b > 0f) with(StripPaint) { drawStrip(strip, app, corners, r, b) }
        val stripInk = ink(strip)
        if (home) {
            // Home's top row: round buttons at the left and the right, inside the strip or below it.
            val rowY = if (b > 0f) b / 2f else 12 * u
            val dot = if (b > 0f && slim) 3.6f * u else 5f * u
            val rowInk = if (b > 0f) stripInk.copy(alpha = 0.85f) else Color(0xFFFFFFFF)
            val step = dot * 2.6f
            for (i in 0 until 3) drawCircle(rowInk, dot, Offset(10 * u + i * step, rowY))
            for (i in 0 until 2) drawCircle(rowInk, dot, Offset(size.width - 10 * u - i * step, rowY))
            if (b == 0f) for (i in 0 until 3) drawCircle(Color(0xFF16161B).copy(alpha = 0.55f), dot * 0.45f, Offset(10 * u + i * step, rowY))
            // The shortcut row and a card below.
            val top = maxOf(b, rowY + dot) + 8 * u + (if (corners == StripStyle.Corners.INNER && b > 0f) r * 0.3f else 0f)
            for (i in 0 until 5) drawCircle(Color(0xFFB9BECB), 4.2f * u, Offset(14 * u + i * 18 * u, top + 4 * u))
            drawRoundRect(Color.White, Offset(8 * u, top + 13 * u), Size(size.width - 16 * u, size.height), CornerRadius(7 * u))
        } else {
            // The app's own content below.
            val y0 = b + (if (corners == StripStyle.Corners.INNER) r * 0.6f else 0f) + 9 * u
            drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(9 * u, y0), Size(52 * u, 6 * u), CornerRadius(3 * u))
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(9 * u, y0 + 11 * u), Size(78 * u, 5 * u), CornerRadius(2.5f * u))
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(9 * u, y0 + 20 * u), Size(64 * u, 5 * u), CornerRadius(2.5f * u))
            // In the strip: the app's icon and name, the time at the right.
            val cy = b / 2f
            drawRoundRect(Color.White, Offset(9 * u, cy - 3.6f * u), Size(7.2f * u, 7.2f * u), CornerRadius(2.2f * u))
            drawRoundRect(stripInk, Offset(19 * u, cy - 1.6f * u), Size(22 * u, 3.2f * u), CornerRadius(1.6f * u))
            drawRoundRect(stripInk, Offset(size.width - 25 * u, cy - 1.6f * u), Size(16 * u, 3.2f * u), CornerRadius(1.6f * u))
        }
    }
}

private fun stripFor(tone: StripStyle.Tone, app: Color): Int {
    val a = app.toArgb()
    return when (tone) {
        StripStyle.Tone.SAME -> a
        StripStyle.Tone.LIGHTER -> androidx.core.graphics.ColorUtils.blendARGB(a, android.graphics.Color.WHITE, 0.16f)
        StripStyle.Tone.DARKER -> androidx.core.graphics.ColorUtils.blendARGB(a, android.graphics.Color.BLACK, 0.16f)
        StripStyle.Tone.INVERSE -> android.graphics.Color.rgb(255 - android.graphics.Color.red(a), 255 - android.graphics.Color.green(a), 255 - android.graphics.Color.blue(a))
    }
}

/** One choice: its picture, then its name; the chosen one is framed. */
@Composable
private fun RowScope.OptionCard(selected: Boolean, label: String, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val frame by animateColorAsState(if (selected) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.22f), label = "optionFrame")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) AndoSoft else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, frame, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(7.dp),
    ) {
        picture()
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) AndoTextPrimary else AndoTextSecondary,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = AndoTextTertiary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun OptionRow(content: @Composable RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth(), content = content)
}

/**
 * "Üst şerit": each choice shown as a small phone top with it applied, so what is picked is seen
 * before it is picked. The pictures follow the other choices (the corners in the chosen tone...).
 */
@Composable
fun StripStylePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s = StripStyle
    val tone = s.tone.value
    val corners = s.corners.value
    val radius = s.radius.value
    Text(
        "Üst şerit",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp),
    )
    SectionTitle("Renk")
    OptionRow {
        StripStyle.Tone.values().forEach { t ->
            OptionCard(t == tone, t.label, { s.setTone(context, t) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.25f)) { drawPhoneTop(t, corners, radius) }
            }
        }
    }
    SectionTitle("Köşeler")
    OptionRow {
        StripStyle.Corners.values().forEach { c ->
            OptionCard(c == corners, c.label, { s.setCorners(context, c) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.25f)) { drawPhoneTop(tone, c, radius) }
            }
        }
    }
    if (corners != StripStyle.Corners.NONE) {
        SectionTitle("Köşe boyu")
        OptionRow {
            StripStyle.Radius.values().forEach { r ->
                OptionCard(r == radius, r.label, { s.setRadius(context, r) }) {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(1.25f)) { drawPhoneTop(tone, corners, r) }
                }
            }
        }
    }
    SectionTitle("Saat")
    OptionRow {
        val samples = mapOf(
            StripStyle.Clock.TIME to "20:25",
            StripStyle.Clock.DAY to "Paz  20:25",
            StripStyle.Clock.DATE to "14 Ara  20:25",
            StripStyle.Clock.FULL to "Paz 14 Ara  20:25",
        )
        StripStyle.Clock.values().forEach { c ->
            OptionCard(c == s.clock.value, c.label, { s.setClock(context, c) }) {
                // The strip's right end, with the weather and this way of showing the time.
                val strip = Color(stripFor(tone, PreviewApp))
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2.2f).clip(RoundedCornerShape(10.dp)).background(strip).padding(horizontal = 5.dp),
                ) {
                    Text(
                        samples.getValue(c),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink(strip),
                        maxLines = 2,
                        textAlign = TextAlign.End,
                        lineHeight = 10.sp,
                    )
                }
            }
        }
    }
    SectionTitle("Ana ekran")
    OptionRow {
        listOf(false, true).forEach { on ->
            OptionCard(on == s.onHome.value, if (on) "Şerit ana ekranda da" else "Sadece uygulamalarda", { s.setOnHome(context, on) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.6f)) { drawPhoneTop(tone, corners, radius, home = true, homeOn = on, slim = s.homeSize.value == StripStyle.HomeSize.SLIM) }
            }
        }
    }
    if (s.onHome.value) {
        SectionTitle("Ana ekranda şerit boyu")
        OptionRow {
            StripStyle.HomeSize.values().forEach { size ->
                OptionCard(size == s.homeSize.value, size.label, { s.setHomeSize(context, size) }) {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(1.6f)) { drawPhoneTop(tone, corners, radius, home = true, homeOn = true, slim = size == StripStyle.HomeSize.SLIM) }
                }
            }
        }
    }
}

package com.ando.launcher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.MusicNote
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
import androidx.compose.runtime.setValue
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
private fun ink(on: Color): Color = Color(StripStyle.edit.inkOn(on.toArgb()))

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

private fun stripFor(tone: StripStyle.Tone, app: Color): Int = StripStyle.edit.stripColor(app.toArgb(), tone)

/** The fixed strip colours, five to a row; the chosen one ringed. */
@Composable
private fun StripSwatches(selected: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        StripStyle.palette.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                row.forEach { c ->
                    val on = c == selected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .border(if (on) 2.5.dp else 1.dp, if (on) AndoTextPrimary else AndoTextTertiary.copy(alpha = 0.3f), androidx.compose.foundation.shape.CircleShape)
                            .padding(if (on) 5.dp else 2.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color(c))
                            .clickable { onPick(c) },
                    ) {
                        if (on) {
                            Canvas(Modifier.size(14.dp)) {
                                val ink = Color(StripStyle.inkOn(c, StripStyle.Ink.AUTO))
                                val w = size.width
                                val p = Path().apply {
                                    moveTo(w * 0.12f, w * 0.52f)
                                    lineTo(w * 0.4f, w * 0.78f)
                                    lineTo(w * 0.9f, w * 0.24f)
                                }
                                drawPath(p, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.16f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                            }
                        }
                    }
                }
            }
        }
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
    val s = StripStyle.edit
    val inApp = StripStyle.editingApp.value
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
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.0f)) { drawPhoneTop(t, corners, radius) }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(tone == StripStyle.Tone.LIGHTER || tone == StripStyle.Tone.DARKER) {
        Column {
            SectionTitle("Ton farkı")
            var amount by androidx.compose.runtime.remember(s) { androidx.compose.runtime.mutableFloatStateOf(s.strength.value) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text("Az", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
                androidx.compose.material3.Slider(
                    value = amount,
                    onValueChange = {
                        amount = it
                        s.strength.value = it
                    },
                    onValueChangeFinished = { s.setStrength(context, amount) },
                    valueRange = 0.04f..0.6f,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = AndoTextPrimary,
                        activeTrackColor = AndoTextPrimary,
                        inactiveTrackColor = AndoSoft,
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                Text("Çok", style = MaterialTheme.typography.labelSmall, color = AndoTextTertiary)
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(tone == StripStyle.Tone.CUSTOM) {
        Column {
            SectionTitle("Şerit rengi")
            StripSwatches(selected = s.custom.value) { s.setCustom(context, it) }
        }
    }
    if (inApp) {
    SectionTitle("Yazı ve simge rengi")
    OptionRow {
        val shown = s.stripColor(PreviewApp.toArgb())
        StripStyle.Ink.values().forEach { k ->
            OptionCard(k == s.ink.value, k.label, { s.setInk(context, k) }) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.6f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(shown)),
                ) {
                    Text(
                        "Aa 20:25",
                        color = Color(s.inkOn(shown, k)),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    Text(
        "Seçilen renk şeritte yeterince okunmazsa okunan renge geçer.",
        style = MaterialTheme.typography.labelSmall,
        color = AndoTextTertiary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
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
    if (inApp) {
    SectionTitle("Saat")
    OptionRow {
        val samples = mapOf(
            StripStyle.Clock.TIME to "20:25",
            StripStyle.Clock.DAY to "Paz  20:25",
            StripStyle.Clock.DATE to "14 Ara  20:25",
            StripStyle.Clock.FULL to "Paz 14  20:25",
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
    }
    if (!inApp) {
    SectionTitle("Ana ekran")
    OptionRow {
        listOf(false, true).forEach { on ->
            OptionCard(on == StripStyle.onHome.value, if (on) "Şerit ana ekranda da" else "Sadece uygulamalarda", { StripStyle.setOnHome(context, on) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.6f)) { drawPhoneTop(tone, corners, radius, home = true, homeOn = on, slim = StripStyle.homeSize.value == StripStyle.HomeSize.SLIM) }
            }
        }
    }
    if (StripStyle.onHome.value) {
        SectionTitle("Ana ekranda şerit boyu")
        OptionRow {
            StripStyle.HomeSize.values().forEach { size ->
                OptionCard(size == StripStyle.homeSize.value, size.label, { StripStyle.setHomeSize(context, size) }) {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(1.6f)) { drawPhoneTop(tone, corners, radius, home = true, homeOn = true, slim = size == StripStyle.HomeSize.SLIM) }
                }
            }
        }
    }
    }
}


/** A phone's whole screen, small: the phone's own lock screen, or Agentic Launcher's. */
private fun DrawScope.drawLockPreview(ours: Boolean) {
    val u = size.width / 60f
    val frame = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(9 * u))) }
    clipPath(frame) {
        if (!ours) {
            // A dark wallpaper, a thin clock, the padlock.
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF2B3550), Color(0xFF151A28))))
            drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(18 * u, 22 * u), Size(24 * u, 7 * u), CornerRadius(3.5f * u))
            drawRoundRect(Color.White.copy(alpha = 0.5f), Offset(22 * u, 33 * u), Size(16 * u, 2.6f * u), CornerRadius(1.3f * u))
            drawCircle(Color.White.copy(alpha = 0.7f), 3 * u, Offset(30 * u, size.height - 12 * u))
        } else {
            // Home's ground, a bold clock, the weather, two cards and the glass button.
            drawRect(Color(0xFFEDEEF3))
            drawRoundRect(Color(0xFF16161B), Offset(13 * u, 16 * u), Size(34 * u, 10 * u), CornerRadius(4 * u))
            drawRoundRect(Color(0xFF8A8D98), Offset(19 * u, 30 * u), Size(22 * u, 2.6f * u), CornerRadius(1.3f * u))
            drawCircle(Color(0xFFFFB627), 2.6f * u, Offset(24 * u, 37 * u))
            drawRoundRect(Color(0xFF8A8D98), Offset(28.5f * u, 36 * u), Size(9 * u, 2.2f * u), CornerRadius(1.1f * u))
            for (i in 0 until 2) drawRoundRect(Color.White, Offset(6 * u, (46 + i * 12) * u), Size(48 * u, 9 * u), CornerRadius(3.5f * u))
            drawCircle(Color.White, 6 * u, Offset(30 * u, size.height - 13 * u))
            drawCircle(Color(0xFF16161B).copy(alpha = 0.18f), 6 * u, Offset(30 * u, size.height - 13 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(0.8f * u))
            drawCircle(Color.White, 4 * u, Offset(10 * u, size.height - 13 * u))
            drawCircle(Color.White, 4 * u, Offset(50 * u, size.height - 13 * u))
        }
    }
}

/** "Kilit ekranı": the phone's own, or Agentic Launcher's, each shown as a small screen. */
@Composable
fun LockScreenPicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.ando.launcher.lock.LockScreenSettings.enabled.value
    Text(
        "Kilit ekranı",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    OptionRow {
        listOf(false, true).forEach { ours ->
            OptionCard(ours == enabled, if (ours) "Agentic Launcher" else "Telefonun kendi", { com.ando.launcher.lock.LockScreenSettings.set(context, ours) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(0.62f)) { drawLockPreview(ours) }
            }
        }
    }
}


/** A phone's top half, small: the shade pulled down over home, or pulled and shut straight back. */
private fun DrawScope.drawShadePreview(blocked: Boolean) {
    val u = size.width / 60f
    val frame = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(9 * u))) }
    clipPath(frame) {
        drawRect(Color(0xFFEDEEF3))
        for (i in 0 until 3) drawRoundRect(Color.White, Offset(6 * u, (10 + i * 11) * u), Size(48 * u, 8 * u), CornerRadius(3 * u))
        if (!blocked) {
            // The shade: quick tiles and a notification, over everything.
            drawRoundRect(Color(0xFF2A2D36), Offset(0f, -8 * u), Size(size.width, size.height * 0.72f + 8 * u), CornerRadius(8 * u))
            for (r in 0 until 2) for (c in 0 until 4) {
                drawRoundRect(if (r == 0 && c < 2) Color(0xFF8AB4F8) else Color(0xFF4A4E5A), Offset((5 + c * 13) * u, (6 + r * 9) * u), Size(11 * u, 7 * u), CornerRadius(3.5f * u))
            }
            drawRoundRect(Color(0xFF3A3E49), Offset(5 * u, 25 * u), Size(50 * u, 8 * u), CornerRadius(3 * u))
        } else {
            // A pull down that goes nowhere: an arrow, struck through.
            val c = Offset(30 * u, size.height * 0.42f)
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(Color(0xFF16161B), c + Offset(0f, -9 * u), c + Offset(0f, 7 * u), 2.2f * u, androidx.compose.ui.graphics.StrokeCap.Round)
            drawPath(Path().apply { moveTo(c.x - 5 * u, c.y + 2 * u); lineTo(c.x, c.y + 7 * u); lineTo(c.x + 5 * u, c.y + 2 * u) }, Color(0xFF16161B), style = stroke)
            drawCircle(Color(0xFFE5484D), 12 * u, c, style = stroke)
            drawLine(Color(0xFFE5484D), c + Offset(-8.5f * u, -8.5f * u), c + Offset(8.5f * u, 8.5f * u), 2.2f * u, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** "Bildirim paneli": the shade can be pulled down, or never shows (shut at once). */
@Composable
fun ShadePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val blocked = com.ando.launcher.notifications.ShadeBlock.enabled.value
    Text(
        "Bildirim paneli",
        style = MaterialTheme.typography.labelLarge,
        color = AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    OptionRow {
        listOf(false, true).forEach { b ->
            OptionCard(b == blocked, if (b) "Hiç açılmasın" else "Açılabilsin", { com.ando.launcher.notifications.ShadeBlock.set(context, b) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.1f)) { drawShadePreview(b) }
            }
        }
    }
}

/**
 * Ayarlar → Görünüm, on top: the top row as it looks right now, on home and inside an app, so
 * every choice below shows at once. Taps on it do nothing.
 */
@androidx.compose.runtime.Composable
fun LookPreview() {
    if (StripStyle.editingDock.value) {
        DockPreview()
        return
    }
    val samples = androidx.compose.runtime.remember {
        listOf(
            com.ando.launcher.model.QuickAction("camera", "Kamera", androidx.compose.material.icons.Icons.Filled.CameraAlt, Color(0xFF7B5CFA), onClick = {}),
            com.ando.launcher.model.QuickAction("sms_new", "Mesaj", androidx.compose.material.icons.Icons.Filled.Sms, Color(0xFF1FA463), onClick = {}),
        )
    }
    val music = androidx.compose.runtime.remember {
        listOf(com.ando.launcher.model.QuickAction("music", "Müzik", androidx.compose.material.icons.Icons.Filled.MusicNote, Color(0xFFFF2D55), onClick = {}))
    }
    val inert = androidx.compose.ui.Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }
    val inApp = StripStyle.editingApp.value
    val look = StripStyle.edit
    val corners = look.corners.value
    val radius = look.radius.value.dp.dp
    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
    ) {
        if (!inApp) {
        PreviewLabel("Ana ekran")
        // Home: the top row, in the strip when the strip is on home too.
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                .border(1.dp, com.ando.launcher.ui.theme.AndoDivider, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                .background(com.ando.launcher.ui.theme.AndoBackground)
                .then(inert),
        ) {
            val onHome = StripStyle.onHome.value
            val app = com.ando.launcher.ui.theme.AndoBackground
            val strip = Color(look.stripColor(app.toArgb()))
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (onHome) {
                            with(StripPaint) { drawStrip(strip, app, corners, radius.toPx(), size.height) }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                TopBar(settingsOpen = false, onToggleSettings = {}, shortcuts = samples, endShortcuts = music)
            }
            androidx.compose.foundation.layout.Spacer(
                androidx.compose.ui.Modifier.padding(top = 58.dp).height(if (onHome && corners == StripStyle.Corners.INNER) radius + 6.dp else 10.dp),
            )
        }
        } else {
        PreviewLabel("Uygulama içinde")
        AppStripPreview(corners, radius)
        }
    }
}

/** The dock as it stands, at its real size, over home's background; taps on it do nothing. */
@androidx.compose.runtime.Composable
private fun DockPreview() {
    val inert = androidx.compose.ui.Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }
    val talk = androidx.compose.runtime.remember { TalkState() }
    val middleTalk = androidx.compose.runtime.remember { TalkState() }
    val left = DockShared.left.value
    val right = DockShared.right.value
    val match = DockShared.matchTop.value
    val style = BottomIconStyleStore.current.value
    val besideMiddle = 40.dp + 12.dp + 28.dp
    val outerBeside = besideMiddle + 28.dp + 12.dp + 28.dp
    val side = 56.dp
    val sideBottom = 22.dp + 40.dp - 28.dp
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        PreviewLabel("Dock")
        Box(
            Modifier
                .fillMaxWidth()
                .height(22.dp + 80.dp + 22.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, com.ando.launcher.ui.theme.AndoDivider, RoundedCornerShape(18.dp))
                .background(com.ando.launcher.ui.theme.AndoBackground)
                .then(inert),
        ) {
            fun outer(items: List<DockShared.Item>, i: Int, sign: Int, item: DockShared.Item) =
                (items.size == 2 && ((i == 0) == (sign < 0))) || (items.size == 1 && item.actionIcon)
            val placed = left.mapIndexed { i, x -> x to -(if (outer(left, i, -1, x)) outerBeside else besideMiddle) } +
                right.mapIndexed { i, x -> x to (if (outer(right, i, 1, x)) outerBeside else besideMiddle) }
            placed.forEach { (item, dx) ->
                val content: @androidx.compose.runtime.Composable () -> Unit = {
                    val icon = item.icon
                    if (item.actionIcon && !(style == BottomIconStyle.ORIGINAL && icon != null)) {
                        ActionIcon(
                            id = item.key,
                            accent = item.accent,
                            style = if (style == BottomIconStyle.LINE) ActionIconStyle.LINE else ActionIconStyle.COLOR,
                            enabled = true,
                            contentDescription = null,
                            box = side * 0.7f,
                            glyph = side * 0.5f,
                        )
                    } else if (icon != null) {
                        androidx.compose.foundation.Image(icon, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                    } else {
                        Text(item.label.take(1), style = MaterialTheme.typography.titleMedium, color = AndoTextPrimary)
                    }
                }
                val m = Modifier.align(Alignment.BottomCenter).padding(bottom = sideBottom + 12.dp).offset(x = dx)
                if (item.onSpoken != null) {
                    HoldToTalkButton(
                        state = talk, onTap = {}, onRequestMic = {}, onSpoken = { null },
                        size = side, crystal = !match, crystalIcon = true,
                        frame = if (match) barFrame(item.accent) else null,
                        modifier = m, content = content,
                    )
                } else {
                    DockSideButton(onClick = {}, backdrop = null, accent = item.accent, modifier = m, size = side, content = content)
                }
            }
            HoldToTalkButton(
                state = middleTalk, onTap = {}, onRequestMic = {}, onSpoken = { null },
                size = 80.dp, crystal = true,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp + 12.dp),
            ) {}
            if (left.isEmpty() && right.isEmpty()) {
                Text(
                    "Dock ana ekrana bir kez dönünce burada görünür.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AndoTextTertiary,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun PreviewLabel(text: String) {
    androidx.compose.material3.Text(
        text,
        style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
        color = com.ando.launcher.ui.theme.AndoTextSecondary,
        modifier = androidx.compose.ui.Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
    )
}

/** The strip over an app (a dark green chat app here), with its name, the weather and the time. */
@androidx.compose.runtime.Composable
private fun AppStripPreview(corners: StripStyle.Corners, radius: androidx.compose.ui.unit.Dp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = Color(0xFF0B5D4E)
    val strip = Color(StripStyle.app.stripColor(app.toArgb()))
    val ink = Color(StripStyle.app.inkOn(strip.toArgb()))
    val weather = androidx.compose.runtime.remember { com.ando.launcher.data.WeatherStore.current(context) }
    val hm = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val pattern = when (StripStyle.app.clock.value) {
        StripStyle.Clock.TIME -> hm
        StripStyle.Clock.DAY -> "EEE $hm"
        StripStyle.Clock.DATE -> "d MMM $hm"
        StripStyle.Clock.FULL -> "EEE d $hm"
    }
    val time = java.text.SimpleDateFormat(pattern, java.util.Locale("tr")).format(java.util.Date())
    val bar = 34.dp
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier
            .fillMaxWidth()
            .height(bar + 62.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
            .background(app)
            .drawBehind {
                with(StripPaint) { drawStrip(strip, app, corners, radius.toPx(), bar.toPx()) }
                // The app's own content, roughly: a title line and two message bubbles.
                val y = bar.toPx() + (if (corners == StripStyle.Corners.INNER) radius.toPx() else 0f) + 8.dp.toPx()
                drawRoundRect(Color.White.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(16.dp.toPx(), y), androidx.compose.ui.geometry.Size(size.width * 0.38f, 10.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
                drawRoundRect(Color.White.copy(alpha = 0.12f), androidx.compose.ui.geometry.Offset(16.dp.toPx(), y + 18.dp.toPx()), androidx.compose.ui.geometry.Size(size.width * 0.55f, 14.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(7.dp.toPx()))
            },
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(bar).padding(start = 18.dp, end = 18.dp),
        ) {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.size(16.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFF25D366)),
            )
            androidx.compose.material3.Text(
                "WhatsApp",
                fontFamily = com.ando.launcher.ui.theme.Manrope,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 13.sp,
                color = ink,
                modifier = androidx.compose.ui.Modifier.padding(start = 8.dp).weight(1f),
            )
            WeatherGlyph(weather?.code ?: 1, weather?.isDay ?: true, ink, androidx.compose.ui.Modifier.size(20.dp))
            androidx.compose.material3.Text(
                "${weather?.temperature ?: 18}°",
                fontFamily = com.ando.launcher.ui.theme.Manrope,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 13.sp,
                color = ink,
            )
            androidx.compose.material3.Text(
                time,
                fontFamily = com.ando.launcher.ui.theme.Manrope,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 13.sp,
                color = ink,
                modifier = androidx.compose.ui.Modifier.padding(start = 10.dp),
            )
        }
    }
}

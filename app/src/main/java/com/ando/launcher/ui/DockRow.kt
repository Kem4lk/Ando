package com.ando.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ando.launcher.ui.theme.AndoTextPrimary


/** The room between the dock's one frame and the buttons inside it. */
private val FRAME_PAD_H = 10.dp
private val FRAME_PAD_V = 8.dp

/** How the dock is framed: one frame round all its buttons, a frame for each, or none. */
enum class DockFrame(val label: String) {
    ONE("Tek çerçeve"),
    EACH("Her tuş ayrı"),
    NONE("Çerçevesiz"),
}

/** What the frame is made of. Crystal (clear, bent glass) is for separate buttons only. */
enum class DockFill(val label: String) {
    GLASS("Buzlu cam"),
    CRYSTAL("Kristal"),
    PLAIN("Düz"),
}

/** The glass's tone: with the theme, or always light or always smoked. */
enum class DockTone(val label: String) {
    AUTO("Temaya göre"),
    LIGHT("Açık"),
    DARK("Koyu"),
}

/** The middle button's mark: as the icon set draws (line or solid), or always solid, or always a line. */
enum class MiddleStyle(val label: String) {
    AUTO("Otomatik"),
    FILLED("Dolu"),
    LINE("Çizgi"),
    /** The clear glass of search's close button, empty: nothing in its middle. */
    CROSS("Cam"),
    /** A disc of drifting light: a warm halo leaning into a night sky, blue along its top. */
    HALO("Hale"),
}

/** The middle button's colours to pick from; 0 is black on light and white on dark. */
private val MIDDLE_COLORS = listOf(
    0, 0xFF7B5CFA.toInt(), 0xFF0A84FF.toInt(), 0xFF1FA463.toInt(), 0xFFFF8A00.toInt(), 0xFFFF3B30.toInt(), 0xFFFF2D55.toInt(),
)

/** The dock's buttons spread across the width, or together in the middle. */
enum class DockAlign(val label: String) {
    SPREAD("Yayılmış"),
    CENTER("Ortada"),
}

/** The dock's style (Görünüm → Dock), the same on home and over apps. */
object DockLook {
    private const val PREFS = "ando_settings"
    val frame = mutableStateOf(DockFrame.ONE)
    val fill = mutableStateOf(DockFill.GLASS)
    val shape = mutableStateOf(BarFrameShape.CIRCLE)
    val tone = mutableStateOf(DockTone.AUTO)
    /** 0 clear … 1 solid. */
    val opacity = mutableStateOf(0.45f)
    val middleStyle = mutableStateOf(MiddleStyle.AUTO)
    /** The icons' size: 1 is the standard (as big as the top rows' buttons), smaller below, bigger above. */
    val size = mutableStateOf(1f)
    /** The room between the icons and the dock's one frame: 1 as designed, 0 none, more above. */
    val pad = mutableStateOf(1f)
    val align = mutableStateOf(DockAlign.SPREAD)
    /** The middle button's colour (ARGB); 0 for black or white with the theme. */
    val middleColor = mutableStateOf(0)

    fun load(context: android.content.Context) {
        val p = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        frame.value = DockFrame.values().firstOrNull { it.name == p.getString("dock_frame", null) } ?: DockFrame.ONE
        fill.value = DockFill.values().firstOrNull { it.name == p.getString("dock_fill", null) } ?: DockFill.GLASS
        shape.value = listOf(BarFrameShape.CIRCLE, BarFrameShape.SQUIRCLE).firstOrNull { it.name == p.getString("dock_shape", null) } ?: BarFrameShape.CIRCLE
        tone.value = DockTone.values().firstOrNull { it.name == p.getString("dock_tone", null) } ?: DockTone.AUTO
        opacity.value = p.getFloat("dock_opacity", 0.45f)
        // The halo became the middle button's look once, when it arrived; any choice made after that stays.
        if (!p.getBoolean("dock_middle_halo_set", false)) {
            p.edit().putString("dock_middle_style", MiddleStyle.HALO.name).putBoolean("dock_middle_halo_set", true).apply()
        }
        middleStyle.value = MiddleStyle.values().firstOrNull { it.name == p.getString("dock_middle_style", null) } ?: MiddleStyle.AUTO
        middleColor.value = p.getInt("dock_middle_color", 0)
        // The standard size arrived once: the dock starts from it in both themes; the slider moves it from there.
        if (!p.getBoolean("dock_size_std", false)) {
            val e = p.edit().putFloat("dock_size", 1f).putBoolean("dock_size_std", true)
            listOf("dock_size@dark", "dock_size@light").forEach { if (p.contains(it)) e.putFloat(it, 1f) }
            e.apply()
        }
        size.value = p.getFloat("dock_size", 1f)
        pad.value = p.getFloat("dock_pad", 1f)
        align.value = DockAlign.values().firstOrNull { it.name == p.getString("dock_align", null) } ?: DockAlign.SPREAD
    }

    private fun save(context: android.content.Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().apply(block).apply()
    }

    fun setFrame(context: android.content.Context, value: DockFrame) { frame.value = value; save(context) { putString("dock_frame", value.name) } }
    fun setFill(context: android.content.Context, value: DockFill) { fill.value = value; save(context) { putString("dock_fill", value.name) } }
    fun setShape(context: android.content.Context, value: BarFrameShape) { shape.value = value; save(context) { putString("dock_shape", value.name) } }
    fun setTone(context: android.content.Context, value: DockTone) { tone.value = value; save(context) { putString("dock_tone", value.name) } }
    fun setOpacity(context: android.content.Context, value: Float) { opacity.value = value; save(context) { putFloat("dock_opacity", value) } }
    fun setAlign(context: android.content.Context, value: DockAlign) { align.value = value; save(context) { putString("dock_align", value.name) } }
    fun setSize(context: android.content.Context, value: Float) { size.value = value; save(context) { putFloat("dock_size", value) } }
    fun setPad(context: android.content.Context, value: Float) { pad.value = value; save(context) { putFloat("dock_pad", value) } }
    fun setMiddleStyle(context: android.content.Context, value: MiddleStyle) { middleStyle.value = value; save(context) { putString("dock_middle_style", value.name) } }
    fun setMiddleColor(context: android.content.Context, value: Int) { middleColor.value = value; save(context) { putInt("dock_middle_color", value) } }

    /** The fill in effect: one frame round the whole dock is never crystal (frosted glass instead). */
    fun fillFor(frame: DockFrame, fill: DockFill) = if (frame == DockFrame.ONE && fill == DockFill.CRYSTAL) DockFill.GLASS else fill

    /** Whether the glass is smoked. */
    fun dark(tone: DockTone = this.tone.value) = when (tone) {
        DockTone.AUTO -> com.ando.launcher.ui.theme.AndoPalette.dark
        DockTone.LIGHT -> false
        DockTone.DARK -> true
    }

    /** The frame's outline: round (a capsule round the whole dock) or a rounded square. */
    fun outline(shape: BarFrameShape): androidx.compose.ui.graphics.Shape =
        if (shape == BarFrameShape.SQUIRCLE) RoundedCornerShape(30) else RoundedCornerShape(50)
}

/**
 * The dock: its buttons in a row, the same icon set as the shortcut row at the top of home, framed
 * as set in Görünüm → Dock (one frame round them all, a frame each, or none). The middle one shows
 * a ring and a dot: a tap does [onMiddleTap], held it listens and hands what was said to
 * [onMiddleSpoken]. Used on home, over apps and in Görünüm's preview alike.
 */
@Composable
fun DockRow(
    left: List<DockShared.Item>,
    right: List<DockShared.Item>,
    middle: TalkState,
    onMiddleTap: () -> Unit,
    onMiddleSpoken: (String) -> String?,
    onRequestMic: () -> Unit,
    /** What lies behind (home's feed), seen through the glass; none over apps. */
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
) {
    val style = ActionIconStyleStore.current.value
    val frame = DockLook.frame.value
    val fill = DockLook.fillFor(frame, DockLook.fill.value)
    val outline = DockLook.outline(DockLook.shape.value)
    val dark = DockLook.dark()
    val opacity = DockLook.opacity.value
    val one = frame == DockFrame.ONE
    val centred = DockLook.align.value == DockAlign.CENTER
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    val n = left.size + right.size + 1
    val gap = 12.dp
    val padH = if (one) FRAME_PAD_H * DockLook.pad.value else 0.dp
    val padV = if (one) FRAME_PAD_V * DockLook.pad.value else 0.dp
    // The buttons spread across the whole width, inside the frame.
    val share = ((maxWidth - padH * 2 - gap * (n - 1)) / n).coerceAtLeast(24.dp)
    // The standard: what shows of a button is as big as the top rows' buttons on home; Görünüm →
    // Dock → İkon boyu makes it smaller or bigger. Never wider than its share of the row.
    val want = DockShared.rowBox.value * DockLook.size.value
    // Buttons with a frame or glass of their own are that size themselves; bare icons (one frame,
    // or none) are that size inside a slot a little larger.
    val bare = frame != DockFrame.EACH
    val box = if (bare) minOf(share, want / 0.78f) else minOf(share, want)
    val icon = minOf(want, box)
    // The dock's full height, frame included, for the feed and the dock's ground to make room.
    val tall = box + padV * 2
    androidx.compose.runtime.SideEffect { if (DockShared.dockBox.value != tall) DockShared.dockBox.value = tall }
    val crystal = frame == DockFrame.EACH && fill == DockFill.CRYSTAL
    // Each button's own frame (separate buttons in frosted or plain), else none.
    val each: @Composable () -> Modifier? = {
        if (frame == DockFrame.EACH && !crystal) Modifier.dockSurface(outline, fill, dark, opacity, backdrop, 6.dp) else null
    }
    // The one frame is drawn behind the buttons, not around them: a frame clips what is inside it,
    // and the middle button rises out of the dock when pulled up to cancel.
    Box(Modifier.then(if (centred) Modifier else Modifier.fillMaxWidth())) {
    if (one) Box(Modifier.matchParentSize().dockSurface(outline, fill, dark, opacity, backdrop, 14.dp))
    Row(
        // Spread edge to edge, or together in the middle (one frame then hugs them).
        horizontalArrangement = if (centred) Arrangement.spacedBy(gap) else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (centred) Modifier else Modifier.fillMaxWidth())
            .padding(horizontal = padH, vertical = padV),
    ) {
        left.forEach { DockSlot(it, box, style, onRequestMic, crystal, each(), backdrop, icon) }
        // "Cam": the very glass of search's close button, empty, on any dock.
        val crossMiddle = DockLook.middleStyle.value == MiddleStyle.CROSS
        // The halo is its own disc on any dock, a crystal one too.
        val haloMiddle = DockLook.middleStyle.value == MiddleStyle.HALO
        if ((crystal && !haloMiddle) || crossMiddle) {
            HoldToTalkButton(
                state = middle,
                onTap = onMiddleTap,
                onRequestMic = onRequestMic,
                onSpoken = onMiddleSpoken,
                // Among bare icons the glass is as big as they are.
                size = if (bare) icon else box,
                crystal = true,
                restEmpty = crossMiddle,
                backdrop = backdrop,
                modifier = Modifier.semantics { contentDescription = "Ara; basılı tut ve söyle" },
            ) {}
        } else {
            val own = each()
            HoldToTalkButton(
                state = middle,
                onTap = onMiddleTap,
                onRequestMic = onRequestMic,
                onSpoken = onMiddleSpoken,
                size = box,
                frame = own ?: Modifier,
                modifier = Modifier.semantics { contentDescription = "Ara; basılı tut ve söyle" },
            ) {
                // As big as the app icons beside it (WhatsApp, the AI app, the phone): the button's inside.
                MiddleGlyph(if (own != null) box * 0.62f else icon, style)
            }
        }
        right.forEach { DockSlot(it, box, style, onRequestMic, crystal, each(), backdrop, icon) }
    }
    }
    }
}

/**
 * The dock's frame: frosted glass (what lies behind shows through blurred on home, Android 12+;
 * over apps a tinted glass) with a bright rim along its top and a gloss across its upper half, or
 * a plain card. A soft shadow sets it off the page.
 */
@Composable
private fun Modifier.dockSurface(
    shape: androidx.compose.ui.graphics.Shape,
    fill: DockFill,
    dark: Boolean,
    opacity: Float,
    backdrop: Backdrop?,
    elevation: Dp,
): Modifier {
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val origin = remember { arrayOf(Offset.Zero) }
    val o = opacity.coerceIn(0f, 1f)
    val shadowed = this.shadow(
        elevation, shape,
        ambientColor = Color.Black.copy(alpha = if (dark) 0.4f else 0.18f),
        spotColor = Color.Black.copy(alpha = if (dark) 0.4f else 0.18f),
    )
    if (fill == DockFill.PLAIN) {
        return shadowed.clip(shape).background(if (dark) Color(0xFF1E1E24) else Color.White)
    }
    val frosted = backdrop != null && android.os.Build.VERSION.SDK_INT >= 31
    val base = if (dark) Color(0xFF1C1C22) else Color.White
    return shadowed
        .onGloballyPositioned { origin[0] = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            if (frosted && backdrop != null) {
                backdrop.tick()
                val m = 32.dp.toPx()
                val shift = origin[0] - backdrop.origin
                layer.topLeft = IntOffset(-m.toInt(), -m.toInt())
                layer.record(IntSize((size.width + 2 * m).toInt(), (size.height + 2 * m).toInt())) {
                    translate(-shift.x + m, -shift.y + m) { drawLayer(backdrop.layer) }
                }
                layer.renderEffect = androidx.compose.ui.graphics.BlurEffect(
                    20.dp.toPx(), 20.dp.toPx(), androidx.compose.ui.graphics.TileMode.Clamp,
                )
                drawLayer(layer)
            }
        }
        .background(base.copy(alpha = (if (frosted) 0.04f else 0.12f) + 0.75f * o))
        .background(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.14f else 0.45f),
                0.5f to Color.White.copy(alpha = if (dark) 0.03f else 0.1f),
                1f to Color.White.copy(alpha = 0f),
            ),
        )
        .border(
            0.8.dp,
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.32f else 0.9f),
                    Color.White.copy(alpha = if (dark) 0.06f else 0.2f),
                    Color.White.copy(alpha = if (dark) 0.14f else 0.45f),
                ),
            ),
            shape,
        )
}

/**
 * A dock button: crystal glass of its own, its own frosted or plain frame ([own]), or just its
 * icon inside the dock's one frame. It gives a little under the finger.
 */
@Composable
private fun DockSlot(
    item: DockShared.Item,
    box: Dp,
    style: ActionIconStyle,
    onRequestMic: () -> Unit,
    crystal: Boolean,
    own: Modifier?,
    backdrop: Backdrop?,
    /** A bare icon's size (no glass or frame of its own). */
    bareIcon: Dp = box * 0.78f,
) {
    // Inside crystal or a frame the icon leaves a rim; bare, it is the size the dock gives it.
    val inner = when {
        crystal -> box * 0.7f
        own != null -> box * 0.62f
        else -> bareIcon
    }
    val content: @Composable () -> Unit = {
        if (item.actionIcon) {
            ActionIcon(
                id = item.key,
                accent = item.accent,
                style = style,
                enabled = item.enabled,
                contentDescription = item.label,
                box = inner,
                glyph = inner * 0.72f,
                appIcon = item.icon,
            )
        } else {
            // An app with no drawn icon of its own (WhatsApp, the AI app): its real icon.
            val icon = item.icon
            if (icon != null) {
                Image(
                    icon,
                    contentDescription = item.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(inner).clip(CircleShape),
                )
            } else {
                Text(item.label.take(1), style = MaterialTheme.typography.titleMedium, color = AndoTextPrimary)
            }
        }
    }
    val spoken = item.onSpoken
    if (spoken != null) {
        val talk = item.talk ?: remember(item.key) { TalkState() }
        if (crystal) {
            HoldToTalkButton(
                state = talk,
                onTap = item.onClick,
                onRequestMic = onRequestMic,
                onSpoken = spoken,
                size = box,
                crystal = true,
                crystalIcon = true,
                backdrop = backdrop,
                content = content,
            )
        } else {
            HoldToTalkButton(
                state = talk,
                onTap = item.onClick,
                onRequestMic = onRequestMic,
                onSpoken = spoken,
                size = box,
                frame = own ?: Modifier,
            ) { Box(contentAlignment = Alignment.Center) { content() } }
        }
    } else if (crystal) {
        GlassIconButton(onClick = item.onClick, backdrop = backdrop, size = box, description = item.label, content = content)
    } else {
        val view = LocalView.current
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val scale by animateFloatAsState(
            if (pressed) 0.88f else 1f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "dockPress",
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(box)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .then(own ?: Modifier.clip(CircleShape))
                .clickable(interactionSource = source, indication = null) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    item.onClick()
                }
                .semantics { contentDescription = item.label },
        ) { content() }
    }
}

/** Görünüm → Dock: the frame, what it is made of, its shape and the glass's tone and clarity. */
@Composable
fun DockStylePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val frame = DockLook.frame.value
    val fill = DockLook.fill.value
    val shape = DockLook.shape.value
    val tone = DockLook.tone.value
    val shown = DockLook.fillFor(frame, fill)
    @Composable
    fun <T> Choices(title: String, options: List<T>, selected: T, label: (T) -> String, sample: @Composable (T) -> Unit, onPick: (T) -> Unit) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = com.ando.launcher.ui.theme.AndoTextSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val isSelected = option == selected
                androidx.compose.foundation.layout.Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) com.ando.launcher.ui.theme.AndoSoft else Color.Transparent)
                        .border(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) AndoTextPrimary else com.ando.launcher.ui.theme.AndoTextTertiary.copy(alpha = 0.22f),
                            RoundedCornerShape(16.dp),
                        )
                        .clickable { onPick(option) }
                        .padding(vertical = 8.dp),
                ) {
                    Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) { sample(option) }
                    Text(
                        label(option),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.Medium,
                        color = if (isSelected) AndoTextPrimary else com.ando.launcher.ui.theme.AndoTextSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
    Choices("Dock çerçevesi", DockFrame.values().toList(), frame, { it.label }, { MiniDock(it, shown, shape, DockLook.dark(tone)) }) {
        DockLook.setFrame(context, it)
    }
    if (frame != DockFrame.NONE) {
        val fills = if (frame == DockFrame.ONE) listOf(DockFill.GLASS, DockFill.PLAIN) else DockFill.values().toList()
        Choices("Doku", fills, shown, { it.label }, { MiniDock(frame, it, shape, DockLook.dark(tone)) }) {
            DockLook.setFill(context, it)
        }
        if (shown != DockFill.CRYSTAL) {
            Choices("Şekil", listOf(BarFrameShape.CIRCLE, BarFrameShape.SQUIRCLE), shape, { it.label }, { MiniDock(frame, shown, it, DockLook.dark(tone)) }) {
                DockLook.setShape(context, it)
            }
            Choices("Ton", DockTone.values().toList(), tone, { it.label }, { MiniDock(frame, shown, shape, DockLook.dark(it)) }) {
                DockLook.setTone(context, it)
            }
        }
        if (shown == DockFill.GLASS) {
            Text(
                "Cam saydamlığı",
                style = MaterialTheme.typography.labelLarge,
                color = com.ando.launcher.ui.theme.AndoTextSecondary,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
            )
            var opacity by remember { mutableStateOf(DockLook.opacity.value) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Text("Saydam", style = MaterialTheme.typography.labelSmall, color = com.ando.launcher.ui.theme.AndoTextTertiary)
                androidx.compose.material3.Slider(
                    value = opacity,
                    onValueChange = {
                        opacity = it
                        DockLook.opacity.value = it
                    },
                    onValueChangeFinished = { DockLook.setOpacity(context, opacity) },
                    valueRange = 0f..1f,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        thumbColor = AndoTextPrimary,
                        activeTrackColor = AndoTextPrimary,
                        inactiveTrackColor = com.ando.launcher.ui.theme.AndoSoft,
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                Text("Dolu", style = MaterialTheme.typography.labelSmall, color = com.ando.launcher.ui.theme.AndoTextTertiary)
            }
        }
    }
    Choices("Hizalama", DockAlign.values().toList(), DockLook.align.value, { it.label }, { a ->
        Row(
            horizontalArrangement = if (a == DockAlign.CENTER) Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally) else Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.width(64.dp),
        ) { repeat(3) { Box(Modifier.size(8.dp).clip(CircleShape).background(AndoTextPrimary)) } }
    }) { DockLook.setAlign(context, it) }
    // The buttons' size, seen at once in the preview above.
    Text(
        "İkon boyu",
        style = MaterialTheme.typography.labelLarge,
        color = com.ando.launcher.ui.theme.AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
    )
    var sizeNow by remember { mutableStateOf(DockLook.size.value) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text("Küçük", style = MaterialTheme.typography.labelSmall, color = com.ando.launcher.ui.theme.AndoTextTertiary)
        androidx.compose.material3.Slider(
            value = sizeNow,
            onValueChange = {
                sizeNow = it
                DockLook.size.value = it
            },
            onValueChangeFinished = { DockLook.setSize(context, sizeNow) },
            valueRange = 0.6f..1.4f,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = AndoTextPrimary,
                activeTrackColor = AndoTextPrimary,
                inactiveTrackColor = com.ando.launcher.ui.theme.AndoSoft,
            ),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        Text("Büyük", style = MaterialTheme.typography.labelSmall, color = com.ando.launcher.ui.theme.AndoTextTertiary)
    }
    // The room between the icons and the dock's frame (one frame around them all).
    if (frame == DockFrame.ONE) {
        Text(
            "İç boşluk",
            style = MaterialTheme.typography.labelLarge,
            color = com.ando.launcher.ui.theme.AndoTextSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
        )
        var padNow by remember { mutableStateOf(DockLook.pad.value) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text("Dar", style = MaterialTheme.typography.labelSmall, color = com.ando.launcher.ui.theme.AndoTextTertiary)
            androidx.compose.material3.Slider(
                value = padNow,
                onValueChange = {
                    padNow = it
                    DockLook.pad.value = it
                },
                onValueChangeFinished = { DockLook.setPad(context, padNow) },
                valueRange = 0f..3f,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = AndoTextPrimary,
                    activeTrackColor = AndoTextPrimary,
                    inactiveTrackColor = com.ando.launcher.ui.theme.AndoSoft,
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            Text("Geniş", style = MaterialTheme.typography.labelSmall, color = com.ando.launcher.ui.theme.AndoTextTertiary)
        }
    }
    // The middle button's mark. A crystal dock draws its own ring in the glass, or the ×.
    run {
        val crystalDock = frame == DockFrame.EACH && shown == DockFill.CRYSTAL
        val mStyle = DockLook.middleStyle.value
        val mColor = DockLook.middleColor.value
        val iconStyle = ActionIconStyleStore.current.value
        val options = if (crystalDock) listOf(MiddleStyle.AUTO, MiddleStyle.CROSS, MiddleStyle.HALO) else MiddleStyle.values().toList()
        val picked = if (crystalDock && mStyle != MiddleStyle.CROSS && mStyle != MiddleStyle.HALO) MiddleStyle.AUTO else mStyle
        Choices(
            "Orta tuş", options, picked,
            { if (crystalDock && it == MiddleStyle.AUTO) "Halka" else if (crystalDock && it == MiddleStyle.CROSS) "Boş" else it.label },
            { MiddleGlyph(26.dp, iconStyle, if (crystalDock && it == MiddleStyle.AUTO) MiddleStyle.LINE else it, mColor) },
        ) {
            DockLook.setMiddleStyle(context, it)
        }
        // Colour is for the drawn marks; the glass takes the colours behind it.
        if (!crystalDock && mStyle != MiddleStyle.CROSS && mStyle != MiddleStyle.HALO) {
        Text(
            "Orta tuş rengi",
            style = MaterialTheme.typography.labelLarge,
            color = com.ando.launcher.ui.theme.AndoTextSecondary,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            MIDDLE_COLORS.forEach { c ->
                val selected = c == mColor
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (selected) AndoTextPrimary else Color.Transparent, CircleShape)
                        .clickable { DockLook.setMiddleColor(context, c) }
                        .semantics { contentDescription = if (c == 0) "Siyah veya beyaz" else "Renk" },
                ) {
                    Canvas(Modifier.size(28.dp)) {
                        val r = size.minDimension / 2f
                        if (c == 0) {
                            // Black and white: the colour follows the theme.
                            drawArc(Color.Black, 90f, 180f, true)
                            drawArc(Color.White, 270f, 180f, true)
                            drawCircle(Color.Gray.copy(alpha = 0.5f), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                        } else {
                            drawCircle(Color(c), r)
                        }
                    }
                }
            }
        }
        }
    }
}

/** A small dock of three dots for the style choices, framed as that choice would frame it. */
@Composable
private fun MiniDock(frame: DockFrame, fill: DockFill, shape: BarFrameShape, dark: Boolean) {
    val outline = DockLook.outline(shape)
    val dot = if (dark && frame != DockFrame.NONE) Color.White.copy(alpha = 0.85f) else AndoTextPrimary
    val opacity = DockLook.opacity.value
    @Composable
    fun Dot() { Box(Modifier.size(7.dp).clip(CircleShape).background(dot)) }
    @Composable
    fun Button() {
        val mod = if (fill == DockFill.CRYSTAL) {
            Modifier.drawBehind {
                val r = size.minDimension / 2f
                drawCircle(Color.White.copy(alpha = if (dark) 0.08f else 0.4f), r)
                drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent)), r)
                drawCircle(Color.White.copy(alpha = 0.7f), r - 0.8.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
        } else {
            Modifier.dockSurface(outline, fill, dark, opacity, null, 2.dp)
        }
        Box(Modifier.size(20.dp).then(mod), contentAlignment = Alignment.Center) { Dot() }
    }
    when (frame) {
        DockFrame.ONE -> Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.dockSurface(outline, fill, dark, opacity, null, 3.dp).padding(horizontal = 9.dp, vertical = 7.dp),
        ) { repeat(3) { Dot() } }
        DockFrame.EACH -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Button() } }
        DockFrame.NONE -> Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { repeat(3) { Dot() } }
    }
}

/**
 * The halo: a night sky going from navy to plum, a wide disc of warm light leaning in from the
 * lower left (amber at its edge, cream, then a pale mist deep inside) that drifts and breathes,
 * and a blue light along the top rim. Drawn as a disc, its edge smoothed.
 */
private const val HALO_AGSL = """
uniform float2 size;
uniform float time;
half4 main(float2 p) {
    float2 uv = p / size;
    float2 c = uv - 0.5;
    float t = time;
    float2 hc = float2(-0.22 + 0.10 * sin(t * 0.50), 1.02 + 0.09 * cos(t * 0.37));
    float hr = 0.98 + 0.07 * sin(t * 0.31);
    float inside = 1.0 - smoothstep(hr - 0.60, hr, length(uv - hc));
    float3 navy = float3(0.030, 0.045, 0.150);
    float3 plum = float3(0.085, 0.060, 0.120);
    float3 col = mix(navy, plum, smoothstep(0.0, 0.75, uv.y));
    float3 amber = float3(0.70, 0.40, 0.22);
    float3 cream = float3(1.00, 0.92, 0.80);
    float3 mist = float3(0.90, 0.88, 0.97);
    float3 warm = mix(amber, cream, smoothstep(0.22, 0.62, inside));
    warm = mix(warm, mist, smoothstep(0.60, 1.0, inside));
    col = mix(col, warm, smoothstep(0.0, 0.30, inside));
    float rim = smoothstep(0.50, 1.0, length(c) * 2.0);
    float up = pow(clamp(-c.y * 2.0 + 0.10, 0.0, 1.0), 3.0);
    float sway = 0.75 + 0.25 * sin(t * 0.6 + uv.x * 3.0);
    col += float3(0.10, 0.38, 1.00) * rim * up * sway * 1.1;
    col = clamp(col, 0.0, 1.0);
    float r = min(size.x, size.y) * 0.5;
    float a = clamp(r - length(p - size * 0.5) + 0.5, 0.0, 1.0);
    return half4(half3(col) * half(a), half(a));
}
"""

/**
 * The middle button as a disc of drifting light (see [HALO_AGSL]); Android 13 and up. Below
 * that, or with the phone's animations turned off, the same colours stand still.
 */
@Composable
private fun HaloDisc(glyph: Dp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shader: Any? = remember {
        if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(HALO_AGSL) }.getOrNull() else null
    }
    val still = remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    // Read only while drawing: a new frame redraws the disc and nothing else.
    val seconds = remember { mutableStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(shader, still) {
        if (shader == null || still) return@LaunchedEffect
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { seconds.value = (it - start) / 1_000_000_000f }
            // The light moves slowly: some thirty frames a second are plenty.
            kotlinx.coroutines.delay(24)
        }
    }
    Canvas(Modifier.size(glyph)) {
        val r = size.minDimension / 2f
        val live = if (android.os.Build.VERSION.SDK_INT >= 33) shader as? android.graphics.RuntimeShader else null
        if (live != null && android.os.Build.VERSION.SDK_INT >= 33) {
            live.setFloatUniform("size", size.width, size.height)
            live.setFloatUniform("time", seconds.value)
            drawCircle(androidx.compose.ui.graphics.ShaderBrush(live), r, center)
        } else {
            // The same picture without the shader: the sky, then the warm light from the lower left.
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF142A6B), Color(0xFF080B26), Color(0xFF16101F))), r, center)
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFFE6E0F7), 0.45f to Color(0xFFFFEBCC), 0.72f to Color(0xFFB36638), 0.95f to Color.Transparent,
                    center = Offset(size.width * -0.22f, size.height * 1.02f), radius = size.minDimension * 0.98f,
                ),
                r, center,
            )
        }
    }
}

/**
 * The middle button's mark: a ring and a dot, black on light and white on dark. Drawn as a line in
 * the line set; else a solid disc with the ring and dot cut out of it.
 */
@Composable
private fun MiddleGlyph(
    glyph: Dp,
    style: ActionIconStyle,
    middle: MiddleStyle = DockLook.middleStyle.value,
    colour: Int = DockLook.middleColor.value,
) {
    if (middle == MiddleStyle.HALO) {
        HaloDisc(glyph)
        return
    }
    val line = when (middle) {
        MiddleStyle.AUTO -> style == ActionIconStyle.LINE
        MiddleStyle.LINE -> true
        MiddleStyle.FILLED, MiddleStyle.CROSS, MiddleStyle.HALO -> false
    }
    val ink = if (colour == 0) AndoTextPrimary else Color(colour)
    // What is cut out of the solid disc: the page's colour, or white or black on a chosen colour.
    val cut = when {
        colour == 0 -> com.ando.launcher.ui.theme.AndoBackground
        ink.luminance() > 0.6f -> Color.Black
        else -> Color.White
    }
    Canvas(Modifier.size(glyph)) {
        val r = size.minDimension / 2f
        if (middle == MiddleStyle.CROSS) {
            // A sketch of the glass: a faint lens, a gloss on top and its rim; nothing inside.
            val w = size.minDimension * 0.06f
            drawCircle(ink.copy(alpha = 0.07f), r, center)
            drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), startY = 0f, endY = r), r, center)
            drawCircle(ink.copy(alpha = 0.35f), r - w / 2f, center, style = Stroke(w))
        } else if (line) {
            // As thin as the other line icons.
            val w = size.minDimension * 0.06f
            drawCircle(ink, r - w / 2f, center, style = Stroke(w))
        } else {
            drawCircle(ink, r, center)
            drawCircle(cut, r * 0.46f, center, style = Stroke(r * 0.11f))
        }
    }
}

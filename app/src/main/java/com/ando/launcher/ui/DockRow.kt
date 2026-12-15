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

/** The middle button's colour in the coloured icon set. */
private val MIDDLE_ACCENT = Color(0xFF7B5CFA)

/** The room between the dock's one glass frame and the buttons inside it. */
private val FRAME_PAD_H = 10.dp
private val FRAME_PAD_V = 8.dp

/**
 * The dock: one glass frame, a capsule, with all its buttons inside it in a row, the same icon set
 * as the shortcut row at the top of home (Görünüm → Kısayollar). The buttons have no frames of
 * their own. The middle one shows a ring and a dot: a tap does [onMiddleTap], held it listens and
 * hands what was said to [onMiddleSpoken]. Used on home, over apps and in Görünüm's preview alike.
 */
@Composable
fun DockRow(
    left: List<DockShared.Item>,
    right: List<DockShared.Item>,
    middle: TalkState,
    onMiddleTap: () -> Unit,
    onMiddleSpoken: (String) -> String?,
    onRequestMic: () -> Unit,
    /** What lies behind (home's feed), seen frosted through the glass; none over apps. */
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
) {
    val style = ActionIconStyleStore.current.value
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val n = left.size + right.size + 1
    val gap = 12.dp
    // The buttons spread across the frame's inside (each at most 68dp).
    val box = minOf(76.dp, (maxWidth - FRAME_PAD_H * 2 - gap * (n - 1)) / n) - 8.dp
    // The dock's full height, frame included, for the feed and the dock's ground to make room.
    val tall = box + FRAME_PAD_V * 2
    androidx.compose.runtime.SideEffect { if (DockShared.dockBox.value != tall) DockShared.dockBox.value = tall }
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .dockFrame(backdrop)
            .padding(horizontal = FRAME_PAD_H, vertical = FRAME_PAD_V),
    ) {
        left.forEach { DockSlot(it, box, style, onRequestMic) }
        HoldToTalkButton(
            state = middle,
            onTap = onMiddleTap,
            onRequestMic = onRequestMic,
            onSpoken = onMiddleSpoken,
            size = box,
            // No frame of its own at rest: the dock's glass is the frame.
            frame = Modifier,
            modifier = Modifier.semantics { contentDescription = "Ara; basılı tut ve söyle" },
        ) { MiddleGlyph(box * 0.62f, style) }
        right.forEach { DockSlot(it, box, style, onRequestMic) }
    }
    }
}

/**
 * The dock's one glass frame: a capsule of frosted glass. On home what lies behind (the feed) shows
 * through it blurred (Android 12+); over apps it is a tinted glass. A bright rim runs along its top
 * edge, a gloss across its upper half, and a soft shadow sets it off the page. Light or smoked
 * with the theme.
 */
@Composable
private fun Modifier.dockFrame(backdrop: Backdrop?): Modifier {
    val dark = com.ando.launcher.ui.theme.AndoPalette.dark
    val shape = RoundedCornerShape(percent = 50)
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val origin = remember { arrayOf(Offset.Zero) }
    val frosted = backdrop != null && android.os.Build.VERSION.SDK_INT >= 31
    val base = if (dark) Color(0xFF1C1C22) else Color.White
    return this
        .shadow(
            14.dp, shape,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.4f else 0.18f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.4f else 0.18f),
        )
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
        .background(base.copy(alpha = if (frosted) (if (dark) 0.42f else 0.38f) else (if (dark) 0.72f else 0.66f)))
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

/** A dock button inside the frame: just its icon, which gives a little under the finger. */
@Composable
private fun DockSlot(item: DockShared.Item, box: Dp, style: ActionIconStyle, onRequestMic: () -> Unit) {
    val inner = box * 0.78f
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
        HoldToTalkButton(
            state = talk,
            onTap = item.onClick,
            onRequestMic = onRequestMic,
            onSpoken = spoken,
            size = box,
            frame = Modifier,
        ) { Box(contentAlignment = Alignment.Center) { content() } }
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
                .clip(CircleShape)
                .clickable(interactionSource = source, indication = null) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    item.onClick()
                }
                .semantics { contentDescription = item.label },
        ) { content() }
    }
}

/** The middle button's mark: a ring and a dot, in the shortcut row's icon set. */
@Composable
private fun MiddleGlyph(glyph: Dp, style: ActionIconStyle) {
    Canvas(Modifier.size(glyph)) {
        val r = size.minDimension / 2f
        if (style == ActionIconStyle.LINE) {
            // As thin as the other line icons.
            val w = size.minDimension * 0.07f
            drawCircle(AndoTextPrimary, r * 0.86f - w / 2f, center, style = Stroke(w))
            drawCircle(AndoTextPrimary, r * 0.2f, center)
        } else {
            drawCircle(MIDDLE_ACCENT, r * 0.86f, center)
            drawCircle(Color.White, r * 0.42f, center, style = Stroke(r * 0.12f))
            drawCircle(Color.White, r * 0.12f, center)
        }
    }
}

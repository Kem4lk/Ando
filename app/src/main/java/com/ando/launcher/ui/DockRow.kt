package com.ando.launcher.ui

import androidx.compose.foundation.Canvas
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

/**
 * The dock: its buttons in one row, the same size and the same icon set as the shortcut row at
 * the top of home (Görünüm → Kısayollar), no frames. The middle one is clear glass with a ring and a dot: a tap
 * does [onMiddleTap], held it listens and hands what was said to [onMiddleSpoken]. Used on home,
 * over apps and in Görünüm's preview alike.
 */
@Composable
fun DockRow(
    left: List<DockShared.Item>,
    right: List<DockShared.Item>,
    middle: TalkState,
    onMiddleTap: () -> Unit,
    onMiddleSpoken: (String) -> String?,
    onRequestMic: () -> Unit,
    /** What lies behind (home's feed), for the middle glass to bend; none over apps. */
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
) {
    val style = ActionIconStyleStore.current.value
    // The buttons spread across the whole width (each at most 68dp).
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val n = left.size + right.size + 1
    val gap = 12.dp
    // 8dp under the full width's share, the row still spread edge to edge.
    val box = minOf(76.dp, (maxWidth - gap * (n - 1)) / n) - 8.dp
    androidx.compose.runtime.SideEffect { if (DockShared.dockBox.value != box) DockShared.dockBox.value = box }
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        left.forEach { DockSlot(it, box, style, onRequestMic) }
        HoldToTalkButton(
            state = middle,
            onTap = onMiddleTap,
            onRequestMic = onRequestMic,
            onSpoken = onMiddleSpoken,
            size = box,
            // Clear glass with its own ring and dot, as before, in the row's size.
            crystal = true,
            backdrop = backdrop,
            modifier = Modifier.semantics { contentDescription = "Ara; basılı tut ve söyle" },
        ) {}
        right.forEach { DockSlot(it, box, style, onRequestMic) }
    }
    }
}

@Composable
private fun DockSlot(item: DockShared.Item, box: Dp, style: ActionIconStyle, onRequestMic: () -> Unit) {
    val content: @Composable () -> Unit = {
        if (item.actionIcon) {
            ActionIcon(
                id = item.key,
                accent = item.accent,
                style = style,
                enabled = item.enabled,
                contentDescription = item.label,
                box = box,
                glyph = box * 0.76f,
                appIcon = item.icon,
            )
        } else {
            // An app with no drawn icon of its own (WhatsApp, the AI app): its real icon, as large
            // as the app icons in the shortcut row.
            val icon = item.icon
            if (icon != null) {
                Image(
                    icon,
                    contentDescription = item.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(box * 0.76f * 1.25f).clip(RoundedCornerShape(28)),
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
            content = content,
        )
    } else {
        var pressed by remember { mutableStateOf(false) }
        val scale by androidx.compose.animation.core.animateFloatAsState(
            if (pressed) 0.9f else 1f,
            androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 420f),
            label = "dockSlot",
        )
        val view = androidx.compose.ui.platform.LocalView.current
        val onClick by androidx.compose.runtime.rememberUpdatedState(item.onClick)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(box)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        pressed = true
                        val up = waitForUpOrCancellation()
                        pressed = false
                        if (up != null) {
                            view.buzz(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            onClick()
                        }
                    }
                },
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

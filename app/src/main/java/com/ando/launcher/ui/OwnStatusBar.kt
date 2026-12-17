package com.ando.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ando.launcher.ui.theme.AndoTextPrimary

/** The battery now: its level (0–100, or -1 when unknown) and whether it is charging. */
data class BatteryNow(val level: Int, val charging: Boolean)

/** Reads the battery from the phone's sticky battery broadcast. */
fun readBattery(intent: Intent?): BatteryNow {
    if (intent == null) return BatteryNow(-1, false)
    val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return BatteryNow(
        if (raw >= 0) raw * 100 / scale else -1,
        status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
    )
}

/**
 * Ando's own status bar on home, where the phone's is hidden: the time at the left, the battery
 * (its percentage and a little battery) at the right, as tall as the phone's bar.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun OwnStatusBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val height = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }.let { if (it < 20.dp) 28.dp else it }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000 - now % 60_000 + 50)
        }
    }
    var level by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val b = readBattery(intent)
                level = b.level
                charging = b.charging
            }
        }
        val sticky = androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        readBattery(sticky).let { level = it.level; charging = it.charging }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    // Coming home, the phone's own bar is still on its way out for a moment: Ando's waits for
    // it to go and then fades in, so the two are never seen on top of each other.
    val systemBarUp = WindowInsets.statusBars.getTop(density) > 0
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (systemBarUp) 0f else 1f,
        androidx.compose.animation.core.tween(if (systemBarUp) 0 else 180),
        label = "ownBar",
    )
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val time = java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date(now))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(height).graphicsLayer { alpha = shown }.padding(horizontal = 26.dp),
    ) {
        Text(time, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = AndoTextPrimary)
        Spacer(Modifier.weight(1f))
        if (level >= 0) {
            Text("$level%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = AndoTextPrimary)
            BatteryGlyph(
                level, charging, AndoTextPrimary,
                Modifier.padding(start = 5.dp).size(width = 24.dp, height = 12.dp).semantics { contentDescription = "Pil yüzde $level" },
            )
        }
    }
}

/** A little battery: its outline, filled as far as it is charged, a bolt across it while charging. */
@Composable
fun BatteryGlyph(level: Int, charging: Boolean, ink: Color, modifier: Modifier) {
    Canvas(modifier) { drawBattery(level, charging, ink, com.ando.launcher.ui.theme.AndoBackground, size) }
}

/**
 * Draws the battery into [box] (from the top left): the outline and its nub in [ink], the charge
 * filled in, and while charging a bolt edged in [ground] so it stands out of the fill.
 */
fun DrawScope.drawBattery(level: Int, charging: Boolean, ink: Color, ground: Color, box: Size) {
    val stroke = box.height * 0.11f
    val nubW = box.width * 0.08f
    val bodyW = box.width - nubW - stroke * 0.5f
    val r = CornerRadius(box.height * 0.28f)
    drawRoundRect(ink, Offset(stroke / 2, stroke / 2), Size(bodyW - stroke, box.height - stroke), r, style = Stroke(stroke))
    drawRoundRect(ink, Offset(bodyW + stroke * 0.2f, box.height * 0.32f), Size(nubW, box.height * 0.36f), CornerRadius(nubW / 2))
    val pad = stroke * 2.1f
    val fillW = ((bodyW - pad * 2) * (level.coerceIn(0, 100) / 100f)).coerceAtLeast(0f)
    if (fillW > 0f) {
        drawRoundRect(ink, Offset(pad, pad), Size(fillW, box.height - pad * 2), CornerRadius(box.height * 0.12f))
    }
    if (charging) {
        val cx = bodyW / 2
        val h = box.height
        val bolt = Path().apply {
            moveTo(cx + h * 0.08f, h * 0.12f)
            lineTo(cx - h * 0.28f, h * 0.56f)
            lineTo(cx - h * 0.02f, h * 0.56f)
            lineTo(cx - h * 0.1f, h * 0.88f)
            lineTo(cx + h * 0.28f, h * 0.44f)
            lineTo(cx + h * 0.02f, h * 0.44f)
            close()
        }
        drawPath(bolt, ground, style = Stroke(stroke * 1.6f))
        drawPath(bolt, ink)
    }
}

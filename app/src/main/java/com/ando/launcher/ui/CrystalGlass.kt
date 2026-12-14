package com.ando.launcher.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * How the phone is tilted, smoothed: x is -1 (left) … 1 (right), y is 0 (upright) … 1 (flat).
 * The light on the crystal follows it. The sensor runs only while the home screen is on screen.
 */
@Composable
fun rememberTilt(): Offset {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var rawX by remember { mutableStateOf(0f) }
    var rawY by remember { mutableStateOf(0f) }
    DisposableEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                rawX = (-e.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                rawY = (e.values[2] / SensorManager.GRAVITY_EARTH).coerceIn(0f, 1f)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        var on = false
        fun start() { if (!on && sensor != null) { on = sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) == true } }
        fun stop() { if (on) { sm?.unregisterListener(listener); on = false } }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> start()
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }
    val soft = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessVeryLow)
    val x by animateFloatAsState(rawX, soft, label = "tiltX")
    val y by animateFloatAsState(rawY, soft, label = "tiltY")
    return Offset(x, y)
}

/**
 * A crystal of liquid glass, drawn in layers: a clear body denser at its edges, light gathered at
 * the bottom, a specular highlight and a glint that move with the phone's tilt, a rim that splits
 * light into faint colours, a sharp lit edge, and (when [mark]) a ring and a dot set inside it.
 *
 * [press] 0…1 brightens it as light gathers under the finger; [listen] 0…1 lights its core red,
 * breathing with the voice [level]; [cancel] turns that glow grey.
 */
fun Modifier.crystalGlass(
    tilt: Offset,
    press: Float,
    listen: Float,
    level: Float,
    cancel: Boolean,
    mark: Boolean,
    dark: Boolean,
    markColor: Color,
): Modifier = drawBehind {
    val r = size.minDimension / 2f
    val c = center
    val circle = Path().apply { addOval(Rect(c, r)) }

    // A halo around it while it listens.
    if (listen > 0.01f) {
        val glow = if (cancel) Color.White else Color(0xFFFF4D5E)
        val haloR = r * (1.42f + 0.28f * level)
        drawCircle(
            Brush.radialGradient(listOf(glow.copy(alpha = 0.32f * listen * (0.55f + 0.45f * level)), Color.Transparent), c, haloR),
            radius = haloR, center = c,
        )
    }

    clipPath(circle) {
        // The body: almost clear, a little denser towards its edges like thick glass.
        drawRect(if (dark) Color(0xFF14151B).copy(alpha = 0.20f) else Color.White.copy(alpha = 0.22f))
        drawRect(
            Brush.radialGradient(
                0f to Color.Transparent,
                0.6f to Color.Transparent,
                1f to (if (dark) Color.Black.copy(alpha = 0.30f) else Color(0xFF7D879A).copy(alpha = 0.24f)),
                center = c, radius = r,
            ),
        )
        // Listening: a red core that breathes with the voice.
        if (listen > 0.01f) {
            val core = if (cancel) Color(0xFF9AA0AA) else Color(0xFFFF3B4E)
            val coreR = r * (0.78f + 0.3f * level)
            drawCircle(
                Brush.radialGradient(
                    listOf(core.copy(alpha = (0.6f + 0.3f * level) * listen), core.copy(alpha = 0.18f * listen), Color.Transparent),
                    c, coreR,
                ),
                radius = r, center = c,
            )
        }
        // Caustic: light through the glass gathers at the bottom, opposite the highlight.
        val caustic = Offset(c.x - tilt.x * r * 0.35f, c.y + r * 0.8f)
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.20f + 0.22f * press), Color.Transparent), caustic, r * 0.72f),
            radius = r * 0.72f, center = caustic,
        )
        // The specular highlight: a soft oval of light near the top, moving with the tilt.
        val hl = Offset(c.x + tilt.x * r * 0.38f, c.y - r * 0.5f + tilt.y * r * 0.24f)
        withTransform({ scale(1f, 0.5f, pivot = hl) }) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.70f + 0.25f * press), Color.White.copy(alpha = 0.16f), Color.Transparent),
                    hl, r * 0.64f,
                ),
                radius = r * 0.64f, center = hl,
            )
        }
        // A tiny sharp glint at the highlight's edge.
        drawCircle(Color.White.copy(alpha = 0.75f), radius = r * 0.03f, center = hl + Offset(-r * 0.30f, r * 0.02f))
        // A crescent of light along the top, just inside the rim.
        val arcR = r * 0.84f
        val arcW = r * 0.09f
        drawArc(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.55f + 0.3f * press), Color.Transparent),
                startY = c.y - r, endY = c.y - r * 0.4f,
            ),
            startAngle = -90f + tilt.x * 34f - 57f, sweepAngle = 114f, useCenter = false,
            topLeft = Offset(c.x - arcR, c.y - arcR), size = androidx.compose.ui.geometry.Size(arcR * 2f, arcR * 2f),
            style = Stroke(arcW, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }

    // The rim splits the light into faint colours; it turns a little as the phone tilts.
    val rimW = r * 0.075f
    val tintAlpha = if (dark) 0.45f else 0.6f
    rotate(degrees = tilt.x * 45f, pivot = c) {
        drawCircle(
            Brush.sweepGradient(
                listOf(
                    Color(0xFFBFF4FF), Color.White, Color(0xFFFFD3F2), Color(0xFFE4DDFF),
                    Color(0xFFC6FFE4), Color.White, Color(0xFFBFF4FF),
                ).map { it.copy(alpha = tintAlpha) },
                c,
            ),
            radius = r - rimW / 2f, center = c, style = Stroke(rimW),
        )
    }
    // The sharp lit edge: bright on the side the light comes from, faint across from it.
    drawCircle(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.42f)),
            start = Offset(c.x + tilt.x * r, c.y - r),
            end = Offset(c.x - tilt.x * r, c.y + r),
        ),
        radius = r - 0.5.dp.toPx(), center = c, style = Stroke(1.dp.toPx()),
    )
    // A fine dark line just inside the rim gives the glass its thickness.
    drawCircle(
        Color.Black.copy(alpha = if (dark) 0.32f else 0.10f),
        radius = r - rimW - 0.4.dp.toPx(), center = c, style = Stroke(0.6.dp.toPx()),
    )

    // The ring and dot sit inside the glass: they shift a hair against the tilt, with a soft shadow.
    if (mark) {
        val stroke = 1.5.dp.toPx()
        val ringR = r * 0.53f - stroke / 2f
        val p = Offset(-tilt.x, -tilt.y) * 1.2.dp.toPx()
        val drop = Offset(0f, 0.9.dp.toPx())
        drawCircle(Color.Black.copy(alpha = if (dark) 0.45f else 0.18f), ringR, c + p + drop, style = Stroke(stroke))
        drawCircle(Color.Black.copy(alpha = if (dark) 0.45f else 0.18f), 1.1.dp.toPx(), c + p + drop)
        drawCircle(markColor, ringR, c + p, style = Stroke(stroke))
        drawCircle(markColor, 1.1.dp.toPx(), c + p)
    }
}

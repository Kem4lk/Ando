package com.ando.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * How the phone is tilted, smoothed: x is -1 (left) … 1 (right), y is 0 (upright) … 1 (flat).
 * The light on the crystal follows it. The sensor runs only while the home screen is on screen.
 */
val NO_TILT: () -> Offset = { Offset.Zero }

/** The glass button's moving parts, all read while drawing. */
class GlassMotion {
    /** 0…1: how far the hold has filled the rim. */
    val hold = androidx.compose.animation.core.Animatable(0f)
    /** 0…1: a ring of light spreading out after a tap or a send (0 or 1 when idle). */
    val ripple = androidx.compose.animation.core.Animatable(1f)
    /** px: how far it has been pulled up towards cancel. */
    val lift = androidx.compose.animation.core.Animatable(0f)
    /** Where the finger is, in the button's own coordinates. */
    val touch = mutableStateOf(Offset.Unspecified)

    suspend fun pulse() {
        ripple.snapTo(0f)
        ripple.animateTo(1f, androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
}

fun android.view.View.buzz(kind: Int) {
    performHapticFeedback(kind)
}

/** Read the returned tilt only while drawing: it then repaints without recomposing anything. */
@Composable
fun rememberTilt(): () -> Offset {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var rawX by remember { mutableStateOf(0f) }
    var rawY by remember { mutableStateOf(0f) }
    DisposableEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = (-e.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                val y = (e.values[2] / SensorManager.GRAVITY_EARTH).coerceIn(0f, 1f)
                // A hand is never still: tiny tremors are ignored, so the light only moves on purpose.
                if (kotlin.math.abs(x - rawX) > 0.03f) rawX = x
                if (kotlin.math.abs(y - rawY) > 0.03f) rawY = y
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
    val x = animateFloatAsState(rawX, soft, label = "tiltX")
    val y = animateFloatAsState(rawY, soft, label = "tiltY")
    return remember(x, y) { { Offset(x.value, y.value) } }
}

/**
 * What lies behind the glass: the feed records itself into [layer] as it draws ([backdropSource]),
 * and the glass draws that recording again, bent like a lens. [origin] is where the feed sits.
 * [tick] is read while the glass draws, so the glass redraws as the feed scrolls.
 */
class Backdrop(val layer: GraphicsLayer) {
    var origin = Offset.Zero
    var tick: () -> Any = { Unit }
}

fun Modifier.backdropSource(backdrop: Backdrop): Modifier = this
    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/** A clear lens: the middle magnifies a touch, the rim bends in what lies just past it, with a hint of colour fringing. */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 center;
uniform float radius;
uniform float strength;
uniform float frost;
half4 main(float2 p) {
    float2 d = p - center;
    float dist = length(d);
    float r = dist / radius;
    if (r > 1.02) return half4(0.0);
    float edge = smoothstep(0.58, 1.0, r);
    float s = mix(0.9, 1.0, r) + strength * 0.42 * edge * edge * edge;
    float fringe = 0.018 * edge * edge;
    float2 base = center + d * s;
    half4 g = content.eval(base);
    // Frost in the middle, fading out towards the rim so the bent edge stays sharp.
    float fr = frost * (1.0 - edge);
    if (fr > 0.5) {
        half4 acc = g;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.7853982 + 0.3926991;
            float2 o = float2(cos(a), sin(a)) * fr;
            acc += content.eval(base + o) + content.eval(base + o * 0.5);
        }
        g = acc / 17.0;
    }
    half4 col = g;
    col.r = mix(g.r, content.eval(center + d * (s + fringe)).r, edge);
    col.b = mix(g.b, content.eval(center + d * (s - fringe)).b, edge);
    float aa = clamp(radius - dist + 0.5, 0.0, 1.0);
    return col * aa;
}
"""

/** The lens shader (Android 13+ only); null elsewhere, where the glass stays clear without bending. */
class Lens private constructor(private val shader: Any?) {
    companion object {
        fun create(): Lens = Lens(if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(LENS_AGSL) }.getOrNull() else null)
    }
    val available get() = shader != null

    /** The lens with a light frost in its middle ([frost]: how far, in px, each point is softened). */
    fun effect(center: Offset, radius: Float, strength: Float, frost: Float): androidx.compose.ui.graphics.RenderEffect? {
        if (android.os.Build.VERSION.SDK_INT < 33) return null
        val sh = shader as? android.graphics.RuntimeShader ?: return null
        sh.setFloatUniform("center", center.x, center.y)
        sh.setFloatUniform("radius", radius)
        sh.setFloatUniform("strength", strength)
        sh.setFloatUniform("frost", frost)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(sh, "content").asComposeRenderEffect()
    }
}

/**
 * Clear liquid glass: almost invisible. What lies behind is drawn through it bent like a lens
 * (Android 13+), and a hairline rim catches the light at two opposite corners, turning as the
 * phone tilts. Pressing thickens the lens; listening lights it softly red with the voice.
 */
fun DrawScope.drawClearGlass(
    backdrop: Backdrop?,
    lensLayer: GraphicsLayer?,
    lens: Lens?,
    selfOrigin: Offset,
    tilt: Offset,
    press: Float,
    listen: Float,
    level: Float,
    cancel: Boolean,
    mark: Boolean,
    dark: Boolean,
    markColor: Color,
    hold: Float = 0f,
    ripple: Float = 1f,
    touch: Offset = Offset.Unspecified,
    cancelAnim: Float = 0f,
) {
    val r = size.minDimension / 2f
    val c = center
    // It floats: a soft shadow gathered in a flat pool well below its middle (never seen through the glass).
    clipPath(androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }, androidx.compose.ui.graphics.ClipOp.Difference) {
        val sc = c + Offset(0f, r * 1.32f)
        val sr = r * 1.15f
        withTransform({ scale(1f, 0.36f, pivot = sc) }) {
            // Long, even falloff: a blurred shadow with no edge.
            drawCircle(
                Brush.radialGradient(
                    0f to Color.Black.copy(alpha = if (dark) 0.32f else 0.15f),
                    0.3f to Color.Black.copy(alpha = if (dark) 0.22f else 0.10f),
                    0.6f to Color.Black.copy(alpha = if (dark) 0.09f else 0.04f),
                    0.85f to Color.Black.copy(alpha = if (dark) 0.025f else 0.01f),
                    1f to Color.Transparent,
                    center = sc, radius = sr,
                ),
                sr, sc,
            )
        }
    }
    var bent = false
    if (backdrop != null && lensLayer != null && lens != null && lens.available) {
        backdrop.tick()
        val m = (r * 0.6f).toInt()
        val w = size.width.toInt() + 2 * m
        val h = size.height.toInt() + 2 * m
        val shift = selfOrigin - backdrop.origin
        lensLayer.topLeft = IntOffset(-m, -m)
        lensLayer.record(IntSize(w, h)) {
            translate(-shift.x + m, -shift.y + m) { drawLayer(backdrop.layer) }
        }
        lensLayer.renderEffect = lens.effect(Offset(w / 2f, h / 2f), r, 1f + 0.5f * press, frost = 3.5.dp.toPx())
        drawLayer(lensLayer)
        bent = true
    }
    // Just enough body to be seen on a plain background.
    // A light frost: the blur above, plus a faint milky veil.
    // Dark theme: smoked glass, a dark tint with only a breath of white, instead of a milky one.
    if (dark) {
        drawCircle(Color(0xFF0E0E12).copy(alpha = if (bent) 0.42f else 0.55f), r, c)
        drawCircle(Color.White.copy(alpha = 0.05f), r, c)
    } else {
        drawCircle(Color.White.copy(alpha = if (bent) 0.26f else 0.36f), r, c)
    }
    // A bright sheen from the top: whiter at the top, fading by the middle, like light on a glass bead.
    drawCircle(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.16f else 0.45f),
            0.55f to Color.White.copy(alpha = if (dark) 0.02f else 0.04f),
            1f to Color.Transparent,
            startY = c.y - r, endY = c.y + r,
        ),
        r, c,
    )
    // A soft highlight at the top left.
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = if (dark) 0.18f else 0.5f), Color.Transparent), c + Offset(-r * 0.35f, -r * 0.42f), r * 0.55f),
        r * 0.55f, c + Offset(-r * 0.35f, -r * 0.42f),
    )
    // Light gathers where the finger presses (and follows it).
    if (press > 0.01f) {
        val at = if (touch.isSpecified) touch else c
        clipPath(androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.17f * press), Color.Transparent), at, r * 0.95f), r * 0.95f, at)
        }
    }
    // Listening: a soft glow that breathes with the voice.
    if (listen > 0.01f) {
        val glow = if (cancel) Color(0xFFB0B4BC) else Color(0xFFFF4458)
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = (0.22f + 0.3f * level) * listen), glow.copy(alpha = 0.06f * listen), Color.Transparent), c, r), r, c)
    }
    // The rim: a hairline that catches the light at top-left and bottom-right.
    val peak = if (dark) 0.6f else 1f
    val low = if (dark) 0.16f else 0.5f
    rotate(degrees = tilt.x * 50f, pivot = c) {
        drawCircle(
            Brush.sweepGradient(
                0f to Color.White.copy(alpha = low),
                0.125f to Color.White.copy(alpha = peak * 0.7f),
                0.25f to Color.White.copy(alpha = low),
                0.5f to Color.White.copy(alpha = low * 0.8f),
                0.625f to Color.White.copy(alpha = peak),
                0.75f to Color.White.copy(alpha = low * 2f),
                1f to Color.White.copy(alpha = low),
                center = c,
            ),
            radius = r - 0.8.dp.toPx(), center = c, style = Stroke(1.6.dp.toPx()),
        )
    }
    // A faint inner band gives the glass its thickness.
    drawCircle(Color.White.copy(alpha = if (dark) 0.10f else 0.18f), r - 2.8.dp.toPx(), c, style = Stroke(3.dp.toPx()))
    // Listening: rings around it that open with the voice.
    if (listen > 0.01f) {
        val ringColor = if (cancel) Color(0xFFB0B4BC) else Color(0xFFFF5A6B)
        drawCircle(ringColor.copy(alpha = 0.40f * listen * (0.35f + 0.65f * level)), r * (1.07f + 0.2f * level), c, style = Stroke(1.4.dp.toPx()))
        drawCircle(ringColor.copy(alpha = 0.18f * listen * level), r * (1.2f + 0.38f * level), c, style = Stroke(1.dp.toPx()))
    }
    // After a tap or a send: a ring of light spreads out and fades.
    if (ripple < 0.999f) {
        val a = (1f - ripple)
        drawCircle(Color.White.copy(alpha = (if (dark) 0.55f else 0.8f) * a), r * (1f + 0.6f * ripple), c, style = Stroke(2.dp.toPx() * a + 0.5f))
    }
    // Holding: the rim fills, clockwise from the top.
    if (hold > 0.01f && listen < 0.99f) {
        val hr = r - 3.dp.toPx()
        drawArc(
            markColor.copy(alpha = 0.9f * (1f - listen)),
            startAngle = -90f, sweepAngle = 360f * hold, useCenter = false,
            topLeft = Offset(c.x - hr, c.y - hr), size = androidx.compose.ui.geometry.Size(hr * 2f, hr * 2f),
            style = Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
    if (mark) {
        // The ring and dot become the voice: the ring opens and fades, the dot swells into an orb
        // that breathes with the voice; pulled up to cancel, the orb folds into an ×.
        val stroke = 1.5.dp.toPx()
        val ringR = (r * 0.53f - stroke / 2f) * (1f + 0.2f * listen)
        val ringA = (1f - 0.8f * listen) * (1f - cancelAnim)
        val dotR = (1.1.dp.toPx() + (5.5.dp.toPx() + 8.dp.toPx() * level - 1.1.dp.toPx()) * listen) * (1f - 0.85f * cancelAnim)
        // The mark is drawn as a negative of whatever lies behind it: white in difference mode
        // turns every colour under it into its opposite, so it reads on any wallpaper or card.
        // The middle is a second tone of glass: a softly frosted lens inside the clear one.
        val coreR = r * 0.56f
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = if (dark) 0.16f else 0.34f),
                0.7f to Color.White.copy(alpha = if (dark) 0.10f else 0.22f),
                1f to Color.White.copy(alpha = if (dark) 0.05f else 0.12f),
                center = c + Offset(-coreR * 0.2f, -coreR * 0.25f), radius = coreR * 1.2f,
            ),
            coreR, c,
        )
        drawCircle(Color.White.copy(alpha = if (dark) 0.14f else 0.3f), coreR - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        // The ring and dot, quieter: a half-strength negative of what lies behind.
        val neg = Color.White.copy(alpha = 0.5f)
        val inv = androidx.compose.ui.graphics.BlendMode.Difference
        if (ringA > 0.01f) {
            drawCircle(neg.copy(alpha = 0.5f * ringA), ringR, c, style = Stroke(stroke * 0.85f), blendMode = inv)
        }
        drawCircle(neg.copy(alpha = 0.5f + 0.5f * listen), dotR, c, blendMode = inv)
        if (cancelAnim > 0.01f) {
            val arm = 8.dp.toPx() * cancelAnim
            rotate(degrees = 90f * (1f - cancelAnim), pivot = c) {
                val w = 2.dp.toPx()
                drawLine(neg.copy(alpha = cancelAnim), c + Offset(-arm, -arm), c + Offset(arm, arm), w, androidx.compose.ui.graphics.StrokeCap.Round, blendMode = inv)
                drawLine(neg.copy(alpha = cancelAnim), c + Offset(-arm, arm), c + Offset(arm, -arm), w, androidx.compose.ui.graphics.StrokeCap.Round, blendMode = inv)
            }
        }
    }
}

/**
 * The same clear glass as the home screen's middle button, showing an ×: it closes whatever it
 * sits on. It gives under the finger, light gathers at the touch, and a ring of light spreads out
 * as it closes.
 */
@Composable
fun GlassCloseButton(onClick: () -> Unit, backdrop: Backdrop?, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val motion = remember { GlassMotion() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val currentOnClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val press = animateFloatAsState(if (pressed) 1f else 0f, androidx.compose.animation.core.tween(140), label = "closePress")
    val scale = animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "closeScale")
    val lensLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val lens = remember { Lens.create() }
    val origin = remember { arrayOf(Offset.Zero) }
    val tilt = rememberTilt()
    val dark = com.ando.launcher.ui.theme.AndoPalette.dark
    val markColor = com.ando.launcher.ui.theme.AndoTextPrimary
    androidx.compose.foundation.layout.Box(
        modifier
            .size(size)
            .onGloballyPositioned { origin[0] = it.positionInRoot() }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .drawBehind {
                drawClearGlass(
                    backdrop = backdrop, lensLayer = lensLayer, lens = lens, selfOrigin = origin[0],
                    tilt = tilt(), press = press.value, listen = 0f, level = 0f, cancel = false,
                    mark = true, dark = dark, markColor = markColor,
                    ripple = motion.ripple.value, touch = motion.touch.value, cancelAnim = 1f,
                )
            }
            .semantics { contentDescription = "Kapat" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pressed = true
                    motion.touch.value = down.position
                    view.buzz(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        motion.touch.value = change.position
                        if (!change.pressed) { up = change; break }
                    }
                    pressed = false
                    val inside = up != null && up.position.x in 0f..this.size.width.toFloat() && up.position.y in 0f..this.size.height.toFloat()
                    if (inside) {
                        view.buzz(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        scope.launch {
                            motion.pulse()
                        }
                        // Closes as the ring starts out, so it feels instant.
                        currentOnClick()
                    }
                }
            },
    )
}


/**
 * An app or action icon set in the same clear glass as the middle button: the glass makes a rim
 * around it, bends what lies behind, catches the light as the phone tilts, gives under the finger
 * and sends a ring of light out on a tap.
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 56.dp,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    val motion = remember { GlassMotion() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val currentOnClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val press = animateFloatAsState(if (pressed) 1f else 0f, androidx.compose.animation.core.tween(140), label = "iconPress")
    val scale = animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "iconScale")
    val lensLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val lens = remember { Lens.create() }
    val origin = remember { arrayOf(Offset.Zero) }
    val tilt = rememberTilt()
    val dark = com.ando.launcher.ui.theme.AndoPalette.dark
    androidx.compose.foundation.layout.Box(
        modifier
            .size(size)
            .onGloballyPositioned { origin[0] = it.positionInRoot() }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .drawBehind {
                drawClearGlass(
                    backdrop = backdrop, lensLayer = lensLayer, lens = lens, selfOrigin = origin[0],
                    tilt = tilt(), press = press.value, listen = 0f, level = 0f, cancel = false,
                    mark = false, dark = dark, markColor = com.ando.launcher.ui.theme.AndoTextPrimary,
                    ripple = motion.ripple.value, touch = motion.touch.value,
                )
            }
            .semantics { if (description != null) contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pressed = true
                    motion.touch.value = down.position
                    view.buzz(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        motion.touch.value = change.position
                        if (!change.pressed) { up = change; break }
                    }
                    pressed = false
                    val inside = up != null && up.position.x in 0f..this.size.width.toFloat() && up.position.y in 0f..this.size.height.toFloat()
                    if (inside) {
                        view.buzz(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        scope.launch { motion.pulse() }
                        currentOnClick()
                    }
                }
            },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        // The icon sits inside the glass, leaving a clear rim around it.
        androidx.compose.foundation.layout.Box(
            Modifier.size(size * 0.7f).clip(androidx.compose.foundation.shape.CircleShape),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) { content() }
    }
}


/**
 * A dock button beside the middle one: clear crystal glass, or (Ayarlar → Görünüm → Alt dock →
 * "Üst ikonlarla aynı") the same frame as the top row's buttons: round or rounded, plain, glass
 * or coloured, or none.
 */
@Composable
fun DockSideButton(
    onClick: () -> Unit,
    backdrop: Backdrop?,
    accent: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 56.dp,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    val match = if (LocalInApp.current) AppDockLook.matchTop.value else DockShared.matchTop.value
    if (!match) {
        GlassIconButton(onClick = onClick, backdrop = backdrop, modifier = modifier, size = size, description = description, content = content)
        return
    }
    val framed = BarFrameStore.shape.value != BarFrameShape.NONE
    val outline = BarFrameStore.outline(BarFrameStore.shape.value)
    var pressed by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.92f else 1f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "dockPress",
    )
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.foundation.layout.Box(
        contentAlignment = androidx.compose.ui.Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(barFrame(accent))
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
            }
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        androidx.compose.foundation.layout.Box(
            contentAlignment = androidx.compose.ui.Alignment.Center,
            modifier = Modifier.size(if (framed) size * 0.62f else size * 0.86f).clip(if (framed) outline else androidx.compose.foundation.shape.CircleShape),
        ) { content() }
    }
}

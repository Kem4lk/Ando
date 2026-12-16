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

/**
 * Liquid glass: a flat middle that magnifies a touch, and a rounded bezel that bends in what lies
 * just past the edge (more the steeper it curves), its colours parting a little there. Light
 * catches the bezel on the lit side, and faintly opposite. Runs on what lies behind already
 * frosted (see [Lens.effect]).
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 center;
uniform float radius;
uniform float strength;
uniform float2 light;
half4 main(float2 p) {
    float2 d = p - center;
    float dist = length(d);
    float r = dist / radius;
    if (r > 1.02) return half4(0.0);
    float2 n = dist > 0.001 ? d / dist : float2(0.0, 0.0);
    // 0 across the flat middle, rising to 1 at the rim.
    float t = clamp((r - 0.6) / 0.4, 0.0, 1.0);
    // The bezel is a quarter circle: its slope, and so the bend, grows fast near the edge.
    float slope = t * t / sqrt(max(1.0 - t * t, 0.05));
    float pull = radius * (0.05 + 0.10 * strength) * slope;
    float mag = mix(0.9, 1.0, smoothstep(0.0, 0.6, r));
    float2 base = center + d * mag + n * pull;
    float disp = 0.12 * pull + 0.6 * t;
    half4 g = content.eval(base);
    half4 col = half4(content.eval(base + n * disp).r, g.g, content.eval(base - n * disp).b, g.a);
    float facing = dot(n, light);
    float spec = (pow(max(facing, 0.0), 6.0) * 0.5 + pow(max(-facing, 0.0), 6.0) * 0.2) * t * t * t;
    col = col * (1.0 - spec) + half4(spec);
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

    /**
     * The lens over what lies behind frosted first: a real blur [frost] px wide, then bent.
     * [light] is the direction the light comes from (a unit vector).
     */
    fun effect(center: Offset, radius: Float, strength: Float, frost: Float, light: Offset): androidx.compose.ui.graphics.RenderEffect? {
        if (android.os.Build.VERSION.SDK_INT < 33) return null
        val sh = shader as? android.graphics.RuntimeShader ?: return null
        sh.setFloatUniform("center", center.x, center.y)
        sh.setFloatUniform("radius", radius)
        sh.setFloatUniform("strength", strength)
        sh.setFloatUniform("light", light.x, light.y)
        val bend = android.graphics.RenderEffect.createRuntimeShaderEffect(sh, "content")
        if (frost < 0.5f) return bend.asComposeRenderEffect()
        val blur = android.graphics.RenderEffect.createBlurEffect(frost, frost, android.graphics.Shader.TileMode.CLAMP)
        return android.graphics.RenderEffect.createChainEffect(bend, blur).asComposeRenderEffect()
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
    /** The ring of the mark; off, the glass is empty at rest and only the orb shows while listening. */
    ring: Boolean = true,
) {
    val r = size.minDimension / 2f
    val c = center
    val inside = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    // It sits just above the page: a soft shadow close under it (never seen through the glass).
    clipPath(inside, androidx.compose.ui.graphics.ClipOp.Difference) {
        val sc = c + Offset(0f, r * 0.2f)
        val sr = r * 1.16f
        drawCircle(
            Brush.radialGradient(
                0f to Color.Black.copy(alpha = if (dark) 0.45f else 0.13f),
                0.72f to Color.Black.copy(alpha = if (dark) 0.30f else 0.09f),
                0.86f to Color.Black.copy(alpha = if (dark) 0.10f else 0.03f),
                1f to Color.Transparent,
                center = sc, radius = sr,
            ),
            sr, sc,
        )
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
        // Light from the top left, turning as the phone tilts (as the rim's does below).
        val a = Math.toRadians(225.0 + tilt.x * 50.0)
        lensLayer.renderEffect = lens.effect(
            Offset(w / 2f, h / 2f), r, 1f + 0.5f * press,
            frost = 7.dp.toPx(), light = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat()),
        )
        drawLayer(lensLayer)
        bent = true
    }
    // The body, lit from the top left: a bead of glass rather than a flat disc. Over a bent
    // backdrop it stays thinner so what lies behind shows through.
    val thin = if (bent) 0.45f else 1f
    clipPath(inside) {
        drawCircle(
            Brush.linearGradient(
                0f to (if (dark) Color(0xFF46485A).copy(alpha = 0.72f * thin) else Color.White.copy(alpha = 0.85f * thin)),
                1f to (if (dark) Color(0xFF16161C).copy(alpha = 0.72f * thin) else Color(0xFFECEEF4).copy(alpha = 0.6f * thin)),
                start = c + Offset(-r * 0.7f, -r), end = c + Offset(r * 0.7f, r),
            ),
            r, c,
        )
        // Light gathered at the bottom, as through a lens.
        val glowAt = c + Offset(0f, r * 0.62f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = (if (dark) 0.16f else 0.7f) * (if (bent) 0.6f else 1f)), Color.Transparent), glowAt, r * 0.75f), r * 0.75f, glowAt)
        // A soft lit cap at the top, fading at its edges.
        val capAt = c + Offset(0f, -r * 0.52f)
        withTransform({ scale(1f, 0.55f, pivot = capAt) }) {
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = (if (dark) 0.22f else 0.85f) * (if (bent) 0.75f else 1f)),
                    0.6f to Color.White.copy(alpha = (if (dark) 0.12f else 0.5f) * (if (bent) 0.75f else 1f)),
                    1f to Color.Transparent,
                    center = capAt, radius = r * 0.7f,
                ),
                r * 0.7f, capAt,
            )
        }
    }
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
            radius = r - 0.6.dp.toPx(), center = c, style = Stroke(1.2.dp.toPx()),
        )
    }
    // A faint outer edge sets it off a plain background.
    drawCircle(if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.07f), r + 0.4.dp.toPx(), c, style = Stroke(0.8.dp.toPx()))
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
        // At rest only the ring. Listening, it opens and fades while an orb grows from the
        // centre and breathes with the voice; pulled up to cancel, the orb folds into an ×.
        val stroke = 1.5.dp.toPx()
        val ringR = r * 0.62f * (1f + 0.25f * listen)
        val ringA = if (ring) (1f - 0.8f * listen) * (1f - cancelAnim) else 0f
        val dotR = (5.5.dp.toPx() + 8.dp.toPx() * level) * listen * (1f - 0.85f * cancelAnim)
        // A crisp ring and dot in the text colour; over a bent backdrop, a negative of what lies
        // behind (white in difference mode), so it reads on any wallpaper or card.
        val neg = if (bent) Color.White else markColor
        val inv = if (bent) androidx.compose.ui.graphics.BlendMode.Difference else androidx.compose.ui.graphics.BlendMode.SrcOver
        if (ringA > 0.01f) {
            drawCircle(neg.copy(alpha = 0.72f * ringA), ringR, c, style = Stroke(stroke), blendMode = inv)
        }
        if (dotR > 0.3f) drawCircle(neg.copy(alpha = 0.88f), dotR, c, blendMode = inv)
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

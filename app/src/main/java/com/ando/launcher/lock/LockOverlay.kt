package com.ando.launcher.lock

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import com.ando.launcher.ui.theme.AndoTheme
import com.ando.launcher.ui.theme.Manrope
import kotlinx.coroutines.launch

/**
 * Agentic Launcher's lock screen, drawn by the accessibility service *over* the phone's own lock
 * screen instead of replacing it. The phone's lock keeps running underneath, so:
 *
 *  - the fingerprint sensor keeps working: a clear, ringed window is left over it, and the touch
 *    there goes straight to the phone's own sensor;
 *  - the PIN is typed on our own keypad and handed, key by key, to the phone's own PIN screen
 *    behind it (nothing is kept: each digit is passed on as it is pressed).
 *
 * The drawing sits in one window that takes no touches; four touch windows around the sensor pass
 * every touch on to it. A pattern or a password (no PIN keys found) falls back to the phone's own
 * screen. Calls, alarms and anything else that comes up on the lock screen make it step aside.
 */
class LockOverlay(private val service: AccessibilityService) : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private val wm = service.getSystemService(WindowManager::class.java)
    private val km = service.getSystemService(KeyguardManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var ui: ComposeView? = null
    private val catchers = mutableListOf<View>()
    private var hole: Rect? = null

    private val pinMode = mutableStateOf(false)
    private val typed = mutableIntStateOf(0)
    private val wrong = mutableIntStateOf(0)
    private val busy = mutableStateOf(false)
    private val holeState = mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    private val screenHeight = mutableStateOf(0f)
    private val exiting = mutableStateOf(false)
    private val arrivals = mutableIntStateOf(0)

    /** Digits waiting to be handed to the phone's PIN screen (only while it is coming up). */
    private val queue = ArrayDeque<Char>()

    init {
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    LockScreenSettings.load(service)
                    if (!LockScreenSettings.enabled.value || !LockScreenSettings.isHome(service)) {
                        hide()
                    } else if (ui != null) {
                        // Already there (the screen went off on it): back to its first page,
                        // unseen and letting every touch through until the screen is on again.
                        rest()
                    } else {
                        show()
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (ui == null) return
                    if (km?.isKeyguardLocked == true) reveal() else hide()
                }
                Intent.ACTION_USER_PRESENT -> leave()
            }
        }
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching { service.registerReceiver(receiver, filter) }
    }

    fun stop() {
        runCatching { service.unregisterReceiver(receiver) }
        hide()
    }

    /** Something else came up over the lock screen (a call, an alarm, the camera): step aside. */
    fun onEvent(event: AccessibilityEvent) {
        if (ui == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" || pkg == service.packageName || pkg == "android") return
        // Only a screen of its own (an activity), not a toast, a keyboard or a little popup.
        val cls = event.className?.toString().orEmpty()
        if (!cls.contains("Activity")) return
        hide()
    }

    /** Shown and the screen on. */
    private fun visible(): Boolean = ui?.visibility == View.VISIBLE

    /** Back to the first page, unseen, every touch passing through (the screen went off). */
    private fun rest() {
        handler.removeCallbacksAndMessages(null)
        queue.clear()
        pinMode.value = false
        typed.intValue = 0
        busy.value = false
        exiting.value = false
        ui?.visibility = View.INVISIBLE
        layoutCatchers(touchable = false)
    }

    /**
     * While shown: unlocked by any means (fingerprint, face, a trusted device, the phone's own PIN
     * screen) means away it goes, even if the "unlocked" message never came; the screen off means
     * back to rest. Nothing can leave it standing over home.
     */
    private val watchdog = object : Runnable {
        override fun run() {
            if (ui == null) return
            val power = service.getSystemService(android.os.PowerManager::class.java)
            when {
                power?.isInteractive == false -> rest()
                km?.isKeyguardLocked != true -> leave()
                else -> handler.postDelayed(this, 400)
            }
        }
    }

    // ---- windows ----

    private fun screen(): Rect = if (Build.VERSION.SDK_INT >= 30) {
        wm.maximumWindowMetrics.bounds
    } else {
        val p = android.graphics.Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(p)
        Rect(0, 0, p.x, p.y)
    }

    private fun params(touchable: Boolean, x: Int, y: Int, w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
        if (Build.VERSION.SDK_INT >= 30) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
    }

    /** Adds the lock screen, still invisible: it shows the moment the screen comes on. */
    private fun show() {
        if (ui != null) return
        val bounds = screen()
        screenHeight.value = bounds.height().toFloat()
        pinMode.value = false
        typed.intValue = 0
        val view = ComposeView(service).apply {
            setViewTreeLifecycleOwner(this@LockOverlay)
            setViewTreeSavedStateRegistryOwner(this@LockOverlay)
            visibility = View.INVISIBLE
            setContent {
                AndoTheme {
                    val pin by pinMode
                    // Unlocked: the whole lock screen lifts away, softening and fading, as home
                    // springs in underneath.
                    val leaving = exiting.value
                    val out = remember { Animatable(0f) }
                    LaunchedEffect(leaving) {
                        if (leaving) {
                            out.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                            handler.post { hide() }
                        } else {
                            out.snapTo(0f)
                        }
                    }
                    // Screen on: the clock and cards settle in from a touch lower.
                    val appear = remember { Animatable(1f) }
                    LaunchedEffect(arrivals.intValue) {
                        if (arrivals.intValue > 0) {
                            appear.snapTo(0f)
                            appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 220f))
                        }
                    }
                    val bg = AndoBackground
                    val holeNow = holeState.value
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = out.value
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                                alpha = 1f - p
                                translationY = -p * size.height * 0.18f
                                scaleX = 1f + 0.05f * p
                                scaleY = 1f + 0.05f * p
                                if (Build.VERSION.SDK_INT >= 31 && p > 0f) {
                                    renderEffect = androidx.compose.ui.graphics.BlurEffect(24f * p, 24f * p)
                                }
                            }
                            // One solid ground under both pages, so switching between them never
                            // shows the phone's own screen through; the sensor's window stays clear.
                            .drawWithContent {
                                drawRect(bg)
                                drawContent()
                                if (holeNow != null && !pin) {
                                    drawCircle(
                                        Color.Transparent, holeNow.width.coerceAtLeast(holeNow.height) / 2f, holeNow.center,
                                        blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
                                    )
                                }
                            },
                    ) {
                    AnimatedContent(
                        targetState = pin,
                        transitionSpec = {
                            if (targetState) {
                                (fadeIn(tween(240)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f)) { it / 7 } +
                                    androidx.compose.animation.scaleIn(tween(260), initialScale = 0.96f)) togetherWith
                                    (fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(220), targetScale = 0.94f))
                            } else {
                                (fadeIn(tween(240)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f), initialScale = 0.94f)) togetherWith
                                    (fadeOut(tween(160)) + androidx.compose.animation.slideOutVertically(tween(220)) { it / 7 })
                            }
                        },
                        label = "lock",
                    ) { showPin ->
                        if (showPin) {
                            PinPad(
                                typed = typed.intValue,
                                wrong = wrong.intValue,
                                busy = busy.value,
                                onDigit = ::digit,
                                onDelete = ::deleteDigit,
                                onEnter = ::enter,
                                onCancel = ::cancelPin,
                            )
                        } else {
                            LockScreen(
                                onUnlock = ::unlock,
                                onCamera = ::camera,
                                hole = holeState.value,
                                screenHeight = screenHeight.value,
                                appear = appear.value,
                            )
                        }
                    }
                    }
                }
            }
        }
        runCatching { wm.addView(view, params(false, 0, 0, bounds.width(), bounds.height())) }.onFailure { return }
        exiting.value = false
        busy.value = false
        queue.clear()
        ui = view
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        // Touch windows: the whole screen for now; the sensor's window is cut out once found.
        repeat(4) {
            val catcher = object : View(service) {
                @SuppressLint("ClickableViewAccessibility")
                override fun onTouchEvent(event: MotionEvent): Boolean {
                    val target = ui ?: return false
                    val here = IntArray(2).also { getLocationOnScreen(it) }
                    val there = IntArray(2).also { target.getLocationOnScreen(it) }
                    val copy = MotionEvent.obtain(event)
                    copy.offsetLocation((here[0] - there[0]).toFloat(), (here[1] - there[1]).toFloat())
                    target.dispatchTouchEvent(copy)
                    copy.recycle()
                    return true
                }
            }
            // Unseen until the screen is on: no touch is taken (the fingerprint sensor and the
            // always-on screen keep working).
            runCatching { wm.addView(catcher, params(false, 0, 0, 0, 0)) }.onSuccess { catchers += catcher }
        }
        layoutCatchers(touchable = false)
    }

    /** The screen is on: show it, and find the fingerprint sensor to leave its window clear. */
    /** Unlocked: let go of touches at once, and lift the lock screen away (then remove it). */
    private fun leave() {
        if (ui == null || exiting.value) return
        handler.removeCallbacks(watchdog)
        // Never seen (unlocked straight from the screen being off): simply gone.
        if (!visible()) return hide()
        layoutCatchers(touchable = false)
        exiting.value = true
        // In case the animation never runs (screen off again), remove it anyway.
        handler.postDelayed({ if (exiting.value) hide() }, 900)
    }

    private fun reveal() {
        if (ui == null) return
        exiting.value = false
        ui?.visibility = View.VISIBLE
        layoutCatchers()
        arrivals.intValue++
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 400)
        handler.postDelayed({ findSensor() }, 250)
        handler.postDelayed({ findSensor() }, 900)
    }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        queue.clear()
        ui?.let { runCatching { wm.removeViewImmediate(it) } }
        ui = null
        catchers.forEach { runCatching { wm.removeViewImmediate(it) } }
        catchers.clear()
        pinMode.value = false
        typed.intValue = 0
        busy.value = false
        exiting.value = false
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    /** Lays the four touch windows around the sensor (none while the keypad is up). */
    private fun layoutCatchers(touchable: Boolean = visible() && !exiting.value) {
        if (catchers.size < 4) return
        val b = screen()
        val h = hole?.takeIf { !pinMode.value }
        val rects = if (h == null) {
            listOf(Rect(b), Rect(), Rect(), Rect())
        } else {
            listOf(
                Rect(0, 0, b.width(), h.top),
                Rect(0, h.bottom, b.width(), b.height()),
                Rect(0, h.top, h.left, h.bottom),
                Rect(h.right, h.top, b.width(), h.bottom),
            )
        }
        catchers.forEachIndexed { i, v ->
            val r = rects[i]
            runCatching { wm.updateViewLayout(v, params(touchable, r.left, r.top, r.width(), r.height())) }
        }
    }

    // ---- the fingerprint sensor ----

    private val sensorIds = listOf(
        "udfps_animation_view", "udfps_animation_view_internal", "alternate_bouncer_udfps_icon_view",
        "device_entry_icon_view", "lock_icon_view", "lock_icon",
    )

    private fun findSensor() {
        if (ui == null || !hasUnderDisplaySensor()) return
        var found: Rect? = null
        runCatching {
            loop@ for (w in service.windows) {
                val root = w.root ?: continue
                for (id in sensorIds) {
                    val node = root.findAccessibilityNodeInfosByViewId("com.android.systemui:id/$id").firstOrNull() ?: continue
                    val r = Rect().also { node.getBoundsInScreen(it) }
                    if (r.width() > 0 && r.height() > 0) {
                        found = r
                        break@loop
                    }
                }
            }
        }
        val b = screen()
        // Not named on this phone: under-display sensors sit low in the middle.
        val r = found ?: run {
            val d = service.resources.displayMetrics.density
            val size = (72 * d).toInt()
            val cy = (b.height() * 0.855f).toInt()
            Rect(b.width() / 2 - size / 2, cy - size / 2, b.width() / 2 + size / 2, cy + size / 2)
        }
        // A little room around it for the finger.
        val pad = (6 * service.resources.displayMetrics.density).toInt()
        val square = maxOf(r.width(), r.height()) + 2 * pad
        val cx = r.centerX()
        val cy = r.centerY()
        hole = Rect(cx - square / 2, cy - square / 2, cx + square / 2, cy + square / 2)
        val there = IntArray(2).also { ui?.getLocationOnScreen(it) }
        holeState.value = hole?.let {
            androidx.compose.ui.geometry.Rect(
                (it.left - there[0]).toFloat(), (it.top - there[1]).toFloat(),
                (it.right - there[0]).toFloat(), (it.bottom - there[1]).toFloat(),
            )
        }
        layoutCatchers()
    }

    private fun hasUnderDisplaySensor(): Boolean {
        val fp = service.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT)
        return fp
    }

    // ---- unlocking ----

    private fun unlock() {
        val k = km
        if (k == null || !k.isKeyguardLocked) {
            hide()
            return
        }
        val secure = k.isDeviceSecure
        if (secure) {
            pinMode.value = true
            typed.intValue = 0
            layoutCatchers()
        }
        bringUpPhoneLock()
        if (secure) {
            // No PIN keys behind us (a pattern or a password): the phone's own screen takes over.
            handler.postDelayed({
                if (ui != null && pinMode.value && keys().isEmpty()) hide()
            }, 1600)
        }
    }

    /** Swipes the phone's own lock screen up (to its PIN screen, or open when there is none). */
    private fun bringUpPhoneLock() {
        if (keys().isNotEmpty()) return
        val b = screen()
        val path = android.graphics.Path().apply {
            moveTo(b.width() / 2f, b.height() * 0.62f)
            lineTo(b.width() / 2f, b.height() * 0.18f)
        }
        // Our touch windows step aside for the swipe, so it lands on the phone's lock screen.
        layoutCatchers(touchable = false)
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 220)).build()
        val done = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) {
                handler.postDelayed({ layoutCatchers() ; flush() }, 350)
            }
            override fun onCancelled(g: GestureDescription?) {
                handler.post { layoutCatchers() }
            }
        }
        if (!runCatching { service.dispatchGesture(gesture, done, handler) }.getOrDefault(false)) layoutCatchers()
    }

    private fun node(id: String): AccessibilityNodeInfo? = runCatching {
        service.windows.firstNotNullOfOrNull { w ->
            w.root?.findAccessibilityNodeInfosByViewId("com.android.systemui:id/$id")?.firstOrNull()
        }
    }.getOrNull()

    private fun keys(): List<AccessibilityNodeInfo> = listOfNotNull(node("key1"), node("key5"))

    private fun haptic() {
        ui?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun digit(d: Char) {
        haptic()
        if (busy.value) return
        typed.intValue++
        queue.addLast(d)
        flush()
    }

    /** Hands the waiting digits to the phone's PIN screen, once it is there. */
    private fun flush() {
        if (queue.isEmpty()) return
        if (keys().isEmpty()) {
            bringUpPhoneLock()
            return
        }
        while (queue.isNotEmpty()) {
            val d = queue.removeFirst()
            node("key$d")?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    private fun deleteDigit() {
        haptic()
        if (busy.value || typed.intValue == 0) return
        typed.intValue--
        if (queue.isNotEmpty()) queue.removeLast() else node("delete_button")?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun enter() {
        haptic()
        if (busy.value || typed.intValue == 0) return
        flush()
        busy.value = true
        handler.postDelayed({
            node("key_enter")?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            // Still locked a moment later: the PIN was wrong.
            handler.postDelayed({
                if (ui != null && km?.isKeyguardLocked == true) {
                    busy.value = false
                    typed.intValue = 0
                    wrong.intValue++
                    node("delete_button")?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                }
            }, 1300)
        }, 120)
    }

    private fun cancelPin() {
        haptic()
        queue.clear()
        node("delete_button")?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        typed.intValue = 0
        busy.value = false
        pinMode.value = false
        layoutCatchers()
    }

    private fun camera() {
        hide()
        runCatching {
            service.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** Our own PIN keypad: dots for what is typed, round glass keys, and the delete and OK keys. */
@Composable
private fun PinPad(
    typed: Int,
    wrong: Int,
    busy: Boolean,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onEnter: () -> Unit,
    onCancel: () -> Unit,
) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(wrong) {
        if (wrong > 0) {
            for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) shake.animateTo(x, tween(45))
        }
    }
    Box(Modifier.fillMaxSize().background(AndoBackground)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp),
        ) {
            Spacer(Modifier.height(110.dp))
            Text(
                if (wrong > 0 && typed == 0) "Yanlış PIN, tekrar dene" else "PIN'i gir",
                fontFamily = Manrope,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = if (wrong > 0 && typed == 0) Color(0xFFE5484D) else AndoTextPrimary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 26.dp)
                    .height(18.dp)
                    .graphicsLayer { translationX = shake.value.dp.toPx() },
            ) {
                val shown = maxOf(4, typed)
                repeat(shown.coerceAtMost(12)) { i ->
                    val filled = i < typed
                    Box(
                        Modifier
                            .size(if (filled) 14.dp else 12.dp)
                            .clip(CircleShape)
                            .background(if (filled) AndoTextPrimary else Color.Transparent)
                            .border(1.5.dp, if (filled) AndoTextPrimary else AndoTextTertiary, CircleShape),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            val rows = listOf("123", "456", "789")
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                        row.forEach { d -> PinKey(onClick = { onDigit(d) }) { DigitLabel(d) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    PinKey(onClick = onDelete, plain = true) {
                        Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Sil", tint = AndoTextPrimary, modifier = Modifier.size(26.dp))
                    }
                    PinKey(onClick = { onDigit('0') }) { DigitLabel('0') }
                    PinKey(onClick = onEnter, filled = true) {
                        Icon(Icons.Filled.Check, contentDescription = "Tamam", tint = AndoBackground, modifier = Modifier.size(28.dp))
                    }
                }
            }
            Text(
                if (busy) "Açılıyor…" else "Vazgeç",
                style = MaterialTheme.typography.titleSmall,
                color = AndoTextSecondary,
                modifier = Modifier
                    .padding(top = 22.dp, bottom = 40.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onCancel)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun DigitLabel(d: Char) {
    Text(d.toString(), fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, color = AndoTextPrimary)
}

@Composable
private fun PinKey(onClick: () -> Unit, plain: Boolean = false, filled: Boolean = false, content: @Composable () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(78.dp)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .then(
                when {
                    filled -> Modifier.clip(CircleShape).background(AndoTextPrimary)
                    plain -> Modifier.clip(CircleShape)
                    else -> com.ando.launcher.ui.liquidGlass(CircleShape, elevation = 4.dp).background(AndoCard.copy(alpha = 0.35f))
                },
            )
            .clickable {
                scope.launch {
                    press.animateTo(0.9f, tween(60))
                    press.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 500f))
                }
                onClick()
            },
    ) { content() }
}

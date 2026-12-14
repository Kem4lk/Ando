package com.ando.launcher.ui

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTheme

/**
 * The bottom dock, also over other apps (Ayarlar → Alt dock). Home tells it what its buttons are;
 * the accessibility service draws it as a small floating glass pill above the gesture bar of
 * whatever app is open: only the pill takes touches, everything beside it reaches the app. It
 * sinks away while the app is scrolled down and comes back on a scroll up, so nothing at the
 * bottom stays covered. A swipe down tucks it into a little handle; a tap on the handle brings it back.
 */
object DockShared {
    private const val PREFS = "ando_settings"
    private const val KEY = "dock_everywhere"

    class Item(val key: String, val label: String, val icon: ImageBitmap?, val accent: Color = Color(0xFF8E8E93), val onClick: () -> Unit)

    /** Left of the middle button (browser, WhatsApp) and right of it (AI app, phone). */
    val left = mutableStateOf<List<Item>>(emptyList())
    val right = mutableStateOf<List<Item>>(emptyList())

    val everywhere = mutableStateOf(false)
    val tucked = mutableStateOf(false)
    /** The dock's buttons in the top row's frame instead of crystal glass (Görünüm → Alt dock). */
    val matchTop = mutableStateOf(false)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        everywhere.value = p.getBoolean(KEY, false)
        matchTop.value = p.getBoolean("dock_match_top", false)
    }

    fun setMatchTop(context: Context, value: Boolean) {
        matchTop.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("dock_match_top", value) }
    }

    fun set(context: Context, value: Boolean) {
        everywhere.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, value) }
        DockOverlay.instance?.poke()
    }
}

class DockOverlay(private val service: AccessibilityService) : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private val wm = service.getSystemService(WindowManager::class.java)
    private val km = service.getSystemService(KeyguardManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: ComposeView? = null
    private var scheduled = false
    private var params: WindowManager.LayoutParams? = null
    private var frontPackage: String? = null
    private var lastScroll = ""
    private var lastScrollY = -1

    /** Sunk away while the app is being scrolled down. */
    private val away = mutableStateOf(false)

    init {
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun start() {
        instance = this
        DockShared.load(service)
        poke()
    }

    fun stop() {
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        hide()
    }

    /** Something changed on screen: look again (a moment later, once per burst). */
    fun poke() {
        if (scheduled) return
        scheduled = true
        handler.postDelayed({
            scheduled = false
            update()
        }, 150)
    }

    private fun update() {
        if (shouldShow()) show() else hide()
    }

    /** The app was scrolled: down sinks the dock out of the way, up (or back at the top) brings it back. */
    fun onScroll(event: android.view.accessibility.AccessibilityEvent) {
        if (view == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == service.packageName || pkg == "com.android.systemui") return
        var dy = if (Build.VERSION.SDK_INT >= 28) event.scrollDeltaY else 0
        val key = "$pkg|${event.className}|${event.windowId}"
        if (dy == 0 && event.scrollY >= 0) {
            if (key == lastScroll && lastScrollY >= 0) dy = event.scrollY - lastScrollY
            lastScrollY = event.scrollY
        }
        lastScroll = key
        val density = service.resources.displayMetrics.density
        when {
            event.scrollY == 0 && event.maxScrollY > 0 -> setAway(false)
            dy > 4 * density -> setAway(true)
            dy < -4 * density -> setAway(false)
        }
    }

    private fun setAway(value: Boolean) {
        if (away.value == value) return
        away.value = value
        val v = view ?: return
        val p = params ?: return
        // Sunk, it takes no touches at all.
        p.flags = if (value) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun shouldShow(): Boolean {
        if (!DockShared.everywhere.value) return false
        if (DockShared.left.value.isEmpty() && DockShared.right.value.isEmpty()) return false
        if (km?.isKeyguardLocked == true) return false
        if (!com.ando.launcher.lock.LockScreenSettings.isHome(service)) return false
        val windows = runCatching { service.windows }.getOrNull() ?: return false
        // Never over the keyboard.
        if (windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) return false
        val app = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .let { list -> list.firstOrNull { it.isActive || it.isFocused } ?: list.firstOrNull() } ?: return false
        val pkg = runCatching { app.root?.packageName?.toString() }.getOrNull() ?: return false
        if (pkg != frontPackage) {
            // Another app: the dock comes back up.
            frontPackage = pkg
            setAway(false)
        }
        return pkg != service.packageName && pkg != "com.android.systemui"
    }

    private fun navBarHeight(): Int {
        val res = service.resources
        val id = res.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) res.getDimensionPixelSize(id) else 0
    }

    private fun show() {
        if (view != null) return
        val v = ComposeView(service).apply {
            setViewTreeLifecycleOwner(this@DockOverlay)
            setViewTreeSavedStateRegistryOwner(this@DockOverlay)
            setContent { AndoTheme { Base { Dock() } } }
            clipChildren = false
            // Where the dock's fade begins, so the app's colour is read just above it.
            addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ -> reservedPx = bottom - top }
        }
        away.value = false
        val params = WindowManager.LayoutParams(
            // Only as wide as the pill: beside it, touches reach the app.
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // Just above the gesture bar, which stays free for going home and back.
            y = navBarHeight()
            flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
        }
        runCatching { wm.addView(v, params) }.onSuccess {
            view = v
            this.params = params
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    private fun hide() {
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null
        params = null
        reservedPx = 0
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    private fun goHome() {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    @Composable
    private fun Dock() {
        val tucked by DockShared.tucked
        AnimatedContent(
            targetState = tucked,
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(tween(240), initialScale = 0.85f)) togetherWith
                    (fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.85f))
            },
            contentAlignment = Alignment.BottomCenter,
            label = "dock",
        ) { small ->
            if (small) {
                // The handle: a short glass bar; a tap brings the dock back.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                        .clip(CircleShape)
                        .clickable { DockShared.tucked.value = false }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Box(
                        Modifier
                            .width(64.dp)
                            .height(8.dp)
                            .then(liquidGlass(RoundedCornerShape(4.dp), elevation = 4.dp)),
                    )
                }
            } else {
                var drag by androidx.compose.runtime.remember { mutableStateOf(0f) }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { drag = 0f },
                                onDragEnd = { if (drag > 36.dp.toPx()) DockShared.tucked.value = true },
                                onVerticalDrag = { change, dy ->
                                    drag += dy
                                    change.consume()
                                },
                            )
                        },
                ) {
                    DockShared.left.value.forEach { DockButton(it) }
                    // The middle: home.
                    GlassIconButton(onClick = ::goHome, backdrop = null, size = 62.dp, description = "Ana ekran") {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2f
                            drawCircle(AndoTextPrimary.copy(alpha = 0.45f), r * 0.42f, center, style = Stroke(1.6.dp.toPx()))
                            drawCircle(AndoTextPrimary.copy(alpha = 0.6f), r * 0.1f, center + Offset(0f, 0f))
                        }
                    }
                    DockShared.right.value.forEach { DockButton(it) }
                }
            }
        }
    }

    @Composable
    private fun DockButton(item: DockShared.Item) {
        DockSideButton(onClick = item.onClick, backdrop = null, accent = item.accent, size = 50.dp, description = item.label) {
            val icon = item.icon
            if (icon != null) {
                Image(icon, contentDescription = item.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(item.label.take(1), style = MaterialTheme.typography.titleMedium, color = AndoTextPrimary)
            }
        }
    }

    /**
     * The dock's body: a floating glass pill, nothing across the rest of the width, so the app shows
     * and works around it. While [away] it sinks and fades out.
     */
    @Composable
    private fun Base(content: @Composable () -> Unit) {
        val tucked by DockShared.tucked
        val gone by away
        val sink by androidx.compose.animation.core.animateFloatAsState(
            if (gone) 1f else 0f,
            androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "sink",
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .graphicsLayer {
                    translationY = sink * 90.dp.toPx()
                    alpha = 1f - sink
                    val s = 1f - 0.08f * sink
                    scaleX = s
                    scaleY = s
                }
                .then(if (tucked) Modifier else liquidGlass(RoundedCornerShape(40.dp), elevation = 14.dp)),
        ) { content() }
    }

    companion object {
        @Volatile
        var instance: DockOverlay? = null

        /** The dock window's height in pixels while shown (0 when hidden). */
        @Volatile
        var reservedPx = 0

        /** The app's colour just above the dock, from the latest screen reading. */
        val appBottom = mutableStateOf<Int?>(null)
    }
}

/** Ayarlar → Alt dock: only on home, or over apps too. */
@Composable
fun DockEverywherePicker() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val everywhere = DockShared.everywhere.value
    Text(
        "Alt dock",
        style = MaterialTheme.typography.labelLarge,
        color = com.ando.launcher.ui.theme.AndoTextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 2.dp)) {
        listOf(false to "Sadece ana ekranda", true to "Uygulamalarda da").forEach { (value, label) ->
            val selected = value == everywhere
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) AndoTextPrimary else com.ando.launcher.ui.theme.AndoSoft)
                    .clickable { DockShared.set(context, value) }
                    .padding(vertical = 10.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) com.ando.launcher.ui.theme.AndoBackground else AndoTextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
    if (everywhere) {
        Text(
            "Sayfa aşağı kayarken gizlenir, yukarı kayınca döner. Dock'u aşağı kaydırınca küçülür, dokununca geri gelir. Klavye açıkken gizlenir.",
            style = MaterialTheme.typography.labelSmall,
            color = com.ando.launcher.ui.theme.AndoTextTertiary,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }
}

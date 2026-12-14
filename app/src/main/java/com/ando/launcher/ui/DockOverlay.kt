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
 * the accessibility service draws it as a small glass row at the bottom of whatever app is open.
 * A swipe down tucks it into a little handle; a tap on the handle brings it back.
 */
object DockShared {
    private const val PREFS = "ando_settings"
    private const val KEY = "dock_everywhere"

    class Item(val key: String, val label: String, val icon: ImageBitmap?, val onClick: () -> Unit)

    /** Left of the middle button (browser, WhatsApp) and right of it (AI app, phone). */
    val left = mutableStateOf<List<Item>>(emptyList())
    val right = mutableStateOf<List<Item>>(emptyList())

    val everywhere = mutableStateOf(false)
    val tucked = mutableStateOf(false)

    fun load(context: Context) {
        everywhere.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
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
            setContent { AndoTheme { Dock() } }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = navBarHeight() + (6 * service.resources.displayMetrics.density).toInt()
            if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
        }
        runCatching { wm.addView(v, params) }.onSuccess {
            view = v
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    private fun hide() {
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null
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
                        .padding(horizontal = 12.dp, vertical = 8.dp)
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
        GlassIconButton(onClick = item.onClick, backdrop = null, size = 50.dp, description = item.label) {
            val icon = item.icon
            if (icon != null) {
                Image(icon, contentDescription = item.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(item.label.take(1), style = MaterialTheme.typography.titleMedium, color = AndoTextPrimary)
            }
        }
    }

    companion object {
        @Volatile
        var instance: DockOverlay? = null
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
            "Aşağı kaydırınca küçülür, dokununca geri gelir. Klavye açıkken gizlenir.",
            style = MaterialTheme.typography.labelSmall,
            color = com.ando.launcher.ui.theme.AndoTextTertiary,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }
}

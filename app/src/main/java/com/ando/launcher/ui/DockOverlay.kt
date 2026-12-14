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
import androidx.compose.foundation.layout.offset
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
/** True inside the dock drawn over other apps, so its buttons follow the in-app look. */
val LocalInApp = androidx.compose.runtime.staticCompositionLocalOf { false }

object DockShared {
    private const val PREFS = "ando_settings"
    private const val KEY = "dock_everywhere"

    /**
     * One button: [actionIcon] draws it as home does its browser and phone buttons (the icon style
     * chosen for the dock); [onSpoken], when set, makes it a hold-to-talk button as on home.
     */
    class Item(
        val key: String,
        val label: String,
        val icon: ImageBitmap?,
        val accent: Color = Color(0xFF8E8E93),
        val actionIcon: Boolean = false,
        val onSpoken: ((String) -> String?)? = null,
        val onClick: () -> Unit,
    )

    /** What the middle button does with what is said while held (home's voice command). */
    @Volatile
    var voice: ((String) -> String?)? = null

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
        AppDockLook.load(context)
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
            setContent {
                AndoTheme {
                    androidx.compose.runtime.CompositionLocalProvider(LocalInApp provides true) { Base { Dock() } }
                }
            }
            // Where the dock's fade begins, so the app's colour is read just above it.
            addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ -> reservedPx = bottom - top }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // Down to the screen's bottom edge: the dock's ground runs under the gesture bar too.
            y = 0
            flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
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
        reservedPx = 0
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    private fun goHome() {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    /**
     * The dock exactly as on home: the 80dp crystal in the middle (a tap goes home, held it listens
     * for a command), the 56dp buttons beside it at the same spots, their middles on its line.
     */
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
                val command = androidx.compose.runtime.remember { TalkState() }
                val besideMiddle = 40.dp + 12.dp + 28.dp
                val outerBeside = besideMiddle + 28.dp + 12.dp + 28.dp
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(MIDDLE_BOTTOM + MIDDLE)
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
                    val left = DockShared.left.value
                    val right = DockShared.right.value
                    // Home's order: the outer two (browser, phone) one step further out than the inner two.
                    fun offsets(items: List<DockShared.Item>, sign: Int) = items.mapIndexed { i, item ->
                        val outer = (items.size == 2 && ((i == 0) == (sign < 0))) || (items.size == 1 && item.actionIcon)
                        item to (if (outer) outerBeside else besideMiddle) * sign.toFloat()
                    }
                    (offsets(left, -1) + offsets(right, 1)).forEach { (item, dx) ->
                        DockButton(
                            item,
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = SIDE_BOTTOM)
                                .offset(x = dx),
                        )
                    }
                    HoldToTalkButton(
                        state = command,
                        onTap = ::goHome,
                        onRequestMic = {},
                        onSpoken = { text -> DockShared.voice?.invoke(text) },
                        size = MIDDLE,
                        crystal = true,
                        backdrop = null,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = MIDDLE_BOTTOM),
                    ) {}
                }
            }
        }
    }

    @Composable
    private fun DockButton(item: DockShared.Item, modifier: Modifier) {
        val content: @Composable () -> Unit = {
            val icon = item.icon
            val style = AppDockLook.bottomStyle.value
            if (item.actionIcon && !(style == BottomIconStyle.ORIGINAL && icon != null)) {
                ActionIcon(
                    id = item.key,
                    accent = item.accent,
                    style = if (style == BottomIconStyle.LINE) ActionIconStyle.LINE else ActionIconStyle.COLOR,
                    enabled = true,
                    contentDescription = item.label,
                    box = SIDE * 0.7f,
                    glyph = SIDE * 0.5f,
                )
            } else if (icon != null) {
                Image(icon, contentDescription = item.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(item.label.take(1), style = MaterialTheme.typography.titleMedium, color = AndoTextPrimary)
            }
        }
        val spoken = item.onSpoken
        if (spoken != null) {
            val talk = androidx.compose.runtime.remember(item.key) { TalkState() }
            val match = AppDockLook.matchTop.value
            HoldToTalkButton(
                state = talk,
                onTap = item.onClick,
                onRequestMic = {},
                onSpoken = spoken,
                size = SIDE,
                crystal = !match,
                crystalIcon = true,
                frame = if (match) barFrame(item.accent) else null,
                backdrop = null,
                modifier = modifier,
                content = content,
            )
        } else {
            DockSideButton(onClick = item.onClick, backdrop = null, accent = item.accent, modifier = modifier, size = SIDE, description = item.label, content = content)
        }
    }

    /**
     * The dock's ground: the app's own colour just above the dock (read from the screen), fading in
     * from clear over the top 28dp, so the app's content runs into the dock without a seam, and
     * reaching under the gesture bar to the screen's edge.
     */
    @Composable
    private fun Base(content: @Composable () -> Unit) {
        val tucked by DockShared.tucked
        val sampled by appBottom
        val ground by androidx.compose.animation.animateColorAsState(
            sampled?.let { Color(it) } ?: com.ando.launcher.ui.theme.AndoBackground,
            tween(260), label = "ground",
        )
        val nav = with(androidx.compose.ui.platform.LocalDensity.current) { navBarHeight().toDp() }
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!tucked) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground))),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (tucked) Color.Transparent else ground)
                    .padding(bottom = nav),
            ) { content() }
        }
    }

    companion object {
        @Volatile
        var instance: DockOverlay? = null

        // Home's dock measures (MainActivity's HomeDock).
        private val MIDDLE = 80.dp
        private val MIDDLE_BOTTOM = 22.dp
        private val SIDE = 56.dp
        private val SIDE_BOTTOM = 22.dp + 40.dp - 28.dp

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
            "Aşağı kaydırınca küçülür, dokununca geri gelir. Klavye açıkken gizlenir.",
            style = MaterialTheme.typography.labelSmall,
            color = com.ando.launcher.ui.theme.AndoTextTertiary,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }
}

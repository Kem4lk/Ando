package com.ando.launcher.notifications

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityWindowInfo

/**
 * While home is on screen, the phone's own pop-up notifications (heads-up, at the top) are put
 * away as soon as they appear: home's feed already shows them. They are swiped up, as a finger
 * would, so they stay in the phone's notification list; only the pop-up goes.
 */
class HeadsUpGuard(private val service: AccessibilityService) {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var lastSwipe = 0L
    private var pending = false

    private fun barHeight(): Int {
        val res = service.resources
        val id = res.getIdentifier("status_bar_height", "dimen", "android")
        val h = if (id > 0) res.getDimensionPixelSize(id) else 0
        return maxOf(h, (24 * res.displayMetrics.density).toInt())
    }

    /** Home is the app on screen (and the phone is not locked). */
    private fun homeShowing(windows: List<AccessibilityWindowInfo>): Boolean {
        val locked = service.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        if (locked) return false
        val app = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .let { list -> list.firstOrNull { it.isActive || it.isFocused } ?: list.firstOrNull() } ?: return false
        return runCatching { app.root?.packageName?.toString() }.getOrNull() == service.packageName
    }

    /** The pop-up's area: a system window along the top, taller than the status bar, far short of the full shade. */
    private fun headsUp(windows: List<AccessibilityWindowInfo>): Rect? {
        val screen = service.resources.displayMetrics.heightPixels
        val bar = barHeight()
        return windows.asSequence()
            .filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
            .map { w -> Rect().also { w.getBoundsInScreen(it) } to w }
            .firstOrNull { (r, w) ->
                r.top <= bar && r.height() > bar * 2 && r.bottom < screen * 0.45f && r.width() > service.resources.displayMetrics.widthPixels / 2 &&
                    runCatching { w.root?.packageName?.toString() }.getOrNull().let { it == null || it == "com.android.systemui" }
            }?.first
    }

    fun check() {
        if (pending || Build.VERSION.SDK_INT < 24) return
        val windows = runCatching { service.windows }.getOrNull() ?: return
        if (headsUp(windows) == null || !homeShowing(windows)) return
        pending = true
        // A moment for it to finish sliding in, then a look again before the swipe.
        handler.postDelayed({
            pending = false
            val now = System.currentTimeMillis()
            if (now - lastSwipe < 700) return@postDelayed
            val again = runCatching { service.windows }.getOrNull() ?: return@postDelayed
            val r = headsUp(again) ?: return@postDelayed
            if (!homeShowing(again)) return@postDelayed
            lastSwipe = now
            val x = r.exactCenterX()
            val path = android.graphics.Path().apply {
                moveTo(x, r.top + r.height() * 0.6f)
                lineTo(x, r.top + 2f)
            }
            runCatching {
                service.dispatchGesture(
                    GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 140)).build(),
                    null, handler,
                )
            }
        }, 220)
    }
}

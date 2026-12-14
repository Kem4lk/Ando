package com.ando.launcher.notifications

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * Keeps the phone's own notification shade (Nothing OS's pull-down) from opening at all: a clear,
 * touchable band lies over the status bar across every app, so a pull from the top edge lands on
 * it instead of on the system. Pulling it down opens Agentic Launcher's own settings page (Wi-Fi,
 * Bluetooth, brightness...) instead. On while Ayarlar → Bildirim paneli is "Hiç açılmasın" and
 * Agentic Launcher is the home app. The old after-the-fact closing stays as a backstop.
 */
class ShadeGuard(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: View? = null

    private fun barHeight(): Int {
        val res = service.resources
        val id = res.getIdentifier("status_bar_height", "dimen", "android")
        val h = if (id > 0) res.getDimensionPixelSize(id) else 0
        return maxOf(h, (24 * res.displayMetrics.density).toInt())
    }

    private var homeCheckedAt = 0L
    private var isHome = false

    fun update() {
        val now = System.currentTimeMillis()
        if (now - homeCheckedAt > 5000) {
            homeCheckedAt = now
            isHome = com.ando.launcher.lock.LockScreenSettings.isHome(service)
        }
        val want = ShadeBlock.enabled.value && isHome
        if (want) show() else hide()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (view != null) return
        val density = service.resources.displayMetrics.density
        val v = object : View(service) {
            private var startY = 0f
            private var fired = false
            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startY = event.rawY
                        fired = false
                    }
                    MotionEvent.ACTION_MOVE -> if (!fired && event.rawY - startY > 36 * density) {
                        fired = true
                        openOwnPanel()
                    }
                }
                return true
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            barHeight(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching { wm.addView(v, params) }.onSuccess { view = v }
    }

    fun hide() {
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null
    }

    private fun openOwnPanel() {
        val locked = service.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        if (locked) return
        runCatching {
            service.startActivity(
                Intent(service, com.ando.launcher.MainActivity::class.java)
                    .putExtra(com.ando.launcher.MainActivity.EXTRA_OPEN_SETTINGS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

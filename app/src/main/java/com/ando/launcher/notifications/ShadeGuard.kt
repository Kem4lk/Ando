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
    private var params: WindowManager.LayoutParams? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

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
        // Not over the lock screen: its own top edge stays as it is.
        val locked = service.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        val want = ShadeBlock.enabled.value && isHome && !locked
        if (want) show() else hide()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (view != null) return
        val density = service.resources.displayMetrics.density
        val v = object : View(service) {
            private var startX = 0f
            private var startY = 0f
            private var downAt = 0L
            private var fired = false
            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.rawX
                        startY = event.rawY
                        downAt = event.eventTime
                        fired = false
                    }
                    MotionEvent.ACTION_MOVE -> if (!fired && event.rawY - startY > 36 * density) {
                        fired = true
                        openOwnPanel()
                    }
                    MotionEvent.ACTION_UP -> {
                        val still = kotlin.math.abs(event.rawX - startX) < 16 * density && kotlin.math.abs(event.rawY - startY) < 16 * density
                        // Not a pull but a tap (home's top row, an app's own top buttons): passed on to what is under the band.
                        if (!fired && still) relayTap(startX, startY, event.eventTime - downAt > 450)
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
        runCatching { wm.addView(v, params) }.onSuccess {
            view = v
            this.params = params
        }
    }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null
        params = null
    }

    private fun setTouchable(value: Boolean) {
        val v = view ?: return
        val p = params ?: return
        p.flags = if (value) p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(v, p) }
    }

    /** The band steps aside for a moment and the same tap (or long press) is made where it landed. */
    private fun relayTap(x: Float, y: Float, long: Boolean) {
        if (Build.VERSION.SDK_INT < 24) return
        setTouchable(false)
        handler.removeCallbacksAndMessages(null)
        // A moment for the band to be out of the way before the tap arrives.
        handler.postDelayed({
            val path = android.graphics.Path().apply { moveTo(x, y) }
            val gesture = android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, if (long) 700 else 40))
                .build()
            val back = Runnable { setTouchable(true) }
            val sent = runCatching {
                service.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: android.accessibilityservice.GestureDescription?) {
                        handler.postDelayed(back, 60)
                    }
                    override fun onCancelled(gestureDescription: android.accessibilityservice.GestureDescription?) {
                        handler.postDelayed(back, 60)
                    }
                }, handler)
            }.getOrDefault(false)
            // Whatever happens, the band is back soon.
            handler.postDelayed(back, if (sent) 1200 else 0)
        }, 40)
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

package com.ando.launcher.notifications

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo

/**
 * While Agentic Launcher is the phone's home app, the status bar is never seen, in any app: other
 * apps cannot be told to hide it, so a black strip is laid exactly over it whenever the system shows
 * it. The strip lets touches through (pulling the shade down still works) and steps aside while the
 * shade is open or when an app is already full screen.
 */
class StatusBarMask(private val service: AccessibilityService) {
    private val handler = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(AccessibilityService.WINDOW_SERVICE) as WindowManager
    private var view: View? = null
    private var shownHeight = 0
    private var homeCheckedAt = 0L
    private var isHome = false
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            runCatching { update() }
            handler.postDelayed(this, 250)
        }
    }

    fun start() {
        if (running) return
        running = true
        handler.post(tick)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
        hide()
    }

    private fun update() {
        val now = System.currentTimeMillis()
        if (now - homeCheckedAt > 5_000) {
            homeCheckedAt = now
            isHome = runCatching {
                service.packageManager.resolveActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
                )?.activityInfo?.packageName == service.packageName
            }.getOrDefault(false)
        }
        if (!isHome) return hide()
        val screen = windowManager.currentWindowMetricsBounds()
        val bounds = Rect()
        var bar: Rect? = null
        var shadeOpen = false
        for (window in service.windows) {
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            window.getBoundsInScreen(bounds)
            if (bounds.height() > screen.height() / 3) shadeOpen = true
            else if (bounds.top <= 0 && bounds.height() in 1..(screen.height() / 8) && bounds.width() >= screen.width() * 0.8) bar = Rect(bounds)
        }
        val found = bar
        if (found == null || shadeOpen) hide() else show(found.bottom)
    }

    private fun show(height: Int) {
        val current = view
        if (current != null && height == shownHeight) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (current != null) {
            runCatching { windowManager.updateViewLayout(current, params) }
        } else {
            val strip = View(service).apply { setBackgroundColor(Color.BLACK) }
            if (runCatching { windowManager.addView(strip, params) }.isSuccess) view = strip
        }
        shownHeight = height
    }

    private fun hide() {
        val current = view ?: return
        runCatching { windowManager.removeView(current) }
        view = null
        shownHeight = 0
    }

    private fun WindowManager.currentWindowMetricsBounds(): Rect =
        if (Build.VERSION.SDK_INT >= 30) {
            currentWindowMetrics.bounds
        } else {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            defaultDisplay.getRealMetrics(metrics)
            Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
}

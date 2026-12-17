package com.ando.launcher.notifications

import androidx.compose.ui.graphics.asAndroidBitmap
import com.ando.launcher.ui.drawWeatherGlyph
import com.ando.launcher.ui.drawBattery
import androidx.compose.ui.graphics.drawscope.translate
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo

/**
 * While Agentic Launcher is the phone's home app, the status bar is never seen, in any app. Other
 * apps cannot be told to hide it, so a strip is laid exactly over it the moment the system shows it,
 * painted the colour of the app just under it (read from a screenshot, Android 11+), so the app
 * simply seems to run up to the top edge. The strip lets touches through (the shade still pulls
 * down) and steps aside while the shade is open or when the app is already full screen.
 */
class StatusBarMask(private val service: AccessibilityService) {
    private val handler = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(AccessibilityService.WINDOW_SERVICE) as WindowManager
    private var view: View? = null
    /** The app's icon and name at the top left, as on the cards. */
    private var labelIcon: android.widget.ImageView? = null
    private var labelText: android.widget.TextView? = null
    private var clockText: android.widget.TextView? = null
    private var weatherIcon: android.widget.ImageView? = null
    private var tempText: android.widget.TextView? = null
    /** What the right side shows now ("20:25" + weather + colour), so it is redrawn only on a change. */
    private var rightState = ""
    private var labelPackage: String? = null
    private var shownHeight = 0
    private var shadeShutAt = 0L
    private var stripBg: StripDrawable? = null
    /** The strip style the shown strip was built with; a change rebuilds it. */
    private var styleKey = ""
    private var color = Color.BLACK
    private var homeCheckedAt = 0L
    private var isHome = false
    private var running = false
    private var shotAt = 0L
    private var shooting = false
    /** The app in front, and the colour each app last had under the bar: a returning app gets its colour at once. */
    private var frontPackage: String? = null
    private val colorByPackage = HashMap<String, Int>()

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            runCatching { update() }
            handler.postDelayed(this, 200)
        }
    }

    fun start() {
        if (running) return
        running = true
        active = this
        drawsHomeBar.value = true
        // Unlocking, or the screen coming on: look at once, not at the next tick.
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                service, wakeReceiver,
                android.content.IntentFilter().apply {
                    addAction(Intent.ACTION_USER_PRESENT)
                    addAction(Intent.ACTION_SCREEN_ON)
                },
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        StripStyle.load(service)
        ShadeBlock.load(service)
        handler.post(tick)
    }

    fun stop() {
        if (active === this) active = null
        drawsHomeBar.value = false
        runCatching { service.unregisterReceiver(wakeReceiver) }
        running = false
        handler.removeCallbacks(tick)
        hide()
        dropShadeCover()
    }

    private val wakeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) = poke()
    }

    /** When the strip was last rightly up (a bar under it, or home in front with Ando's own bar). */
    private var shownAt = 0L

    /**
     * The bar missing (or a window of Ando's own in front) may be only the moment between two
     * screens: an app opening, the way home. The strip stays up through that moment, so the
     * phone's own bar is never seen first and covered after; it goes when the moment lasts (a
     * full-screen app, Ando's lock screen).
     */
    private fun hideUnlessBrief(now: Long) {
        if (view != null && now - shownAt < 600) return
        hide()
    }

    /** A window changed: look again right away instead of at the next tick. */
    fun poke() {
        if (!running) return
        handler.removeCallbacks(tick)
        handler.post(tick)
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
        // The lock screen (and its PIN screen) lives in the same full-height system window as the
        // shade: it is not the shade. No cover, no shutting it, no strip while locked.
        val locked = service.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        if (locked) {
            dropShadeCover()
            return hide()
        }
        // Coming home: the bar the last app had (the phone's own, or one drawn by a status bar app)
        // can show through the transition, before home has hidden it. For that moment home is
        // covered in its own colour (its strip's, when the strip is on home too), blank, whether or
        // not a bar is seen. Then it steps aside: home's own top row sits there.
        val homeCover = launcherInFront && now - frontSince <= 1_200
        val screen = screenBounds()
        val bounds = Rect()
        var bar: Rect? = null
        var shadeOpen = false
        for (window in service.windows) {
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            window.getBoundsInScreen(bounds)
            if (bounds.height() > screen.height() / 3) shadeOpen = true
            else if (bounds.top <= 0 && bounds.height() in 1..(screen.height() / 8) && bounds.width() >= screen.width() * 0.8) bar = Rect(bounds)
        }
        if (!shadeOpen) dropShadeCover()
        if (shadeOpen) {
            hide()
            // The shade is not to be seen at all: covered at once by the last picture of the
            // screen (so it looks as if nothing happened), and shut again right away.
            if (ShadeBlock.enabled.value) coverShade()
            if (ShadeBlock.enabled.value && now - shadeShutAt > 120) {
                shadeShutAt = now
                if (Build.VERSION.SDK_INT >= 31) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } else {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                }
            }
            return
        }
        // Ando's own status bar is one and the same everywhere: on home too it is this strip (in
        // home's colour), so coming home it never changes or doubles; home only leaves it room.
        if (com.ando.launcher.data.StatusBarPref.own && launcherInFront) {
            if (now - shotAt > 4_000) shoot("home")
            val key = StripStyle.app.signature()
            if (key != styleKey) {
                hide()
                styleKey = key
            }
            setColor(homeColor)
            show(bar?.bottom ?: statusBarHeight())
            shownAt = now
            stripBg?.plain = true
            updateOwn()
            return
        }
        if (launcherInFront && !homeCover) {
            // A fresh picture of home now and then, for covering the shade should it come down.
            if (now - shotAt > 4_000) shoot("home")
            return hide()
        }
        // The status bar is to show (Ayarlar → Durum çubuğu): no strip over it. The screen is
        // still read now and then, for the dock's ground over apps.
        if (com.ando.launcher.data.StatusBarPref.systemShown) {
            hide()
            if (bar != null && now - shotAt > 340) sampleColor(bar.bottom, screen.width())
            return
        }
        val key = StripStyle.app.signature()
        if (key != styleKey) {
            hide()
            styleKey = key
        }
        // With no bar seen and no strip on home, only the first half second (the transition), so
        // the cover does not sit over home's top row for long.
        if (homeCover && bar == null && now - frontSince > 500) return hide()
        if (homeCover) {
            setColor(homeColor)
            show(bar?.bottom ?: statusBarHeight())
            blankLabels()
            stripBg?.plain = !StripStyle.onHome.value
            return
        }
        val found = bar ?: return hideUnlessBrief(now)
        stripBg?.plain = false
        // Another app came to the front: its known colour right away, and a fresh reading as soon as allowed.
        val pkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        // Our own lock screen hides the bar itself.
        if (pkg == service.packageName) return hideUnlessBrief(now)
        if (pkg != null && pkg != frontPackage) {
            frontPackage = pkg
            colorByPackage[pkg]?.let { setColor(it) }
            shotAt = 0L
        }
        show(found.bottom)
        shownAt = now
        if (com.ando.launcher.data.StatusBarPref.own) {
            updateOwn()
        } else {
            updateLabel()
            updateRight()
        }
        // Android allows about three screenshots a second; read the colour as often as that.
        if (now - shotAt > 340) sampleColor(found.bottom, screen.width())
    }

    /** Reads the app's colour a little below the status bar and paints the strip with it. */
    private fun sampleColor(barBottom: Int, width: Int) {
        if (Build.VERSION.SDK_INT < 30 || shooting) return
        shooting = true
        shotAt = System.currentTimeMillis()
        runCatching {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        shooting = false
                        val buffer = result.hardwareBuffer
                        runCatching {
                            val full = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return@runCatching
                            val y = (barBottom + 1).coerceAtMost(full.height - 1)
                            val line = Bitmap.createBitmap(full, 0, y, minOf(width, full.width), 1)
                            val soft = line.copy(Bitmap.Config.ARGB_8888, false)
                            // Clear of the corners, where an inward-rounded strip reaches below the bar.
                            val picks = listOf(0.12f, 0.24f, 0.37f, 0.5f, 0.63f, 0.76f, 0.88f).map { soft.getPixel((it * (soft.width - 1)).toInt(), 0) or 0xFF000000.toInt() }
                            // The colour most of the row agrees on; else the middle one.
                            val chosen = picks.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key ?: picks[3]
                            soft.recycle(); line.recycle()
                            readDockGround(full)
                            keepFrame(full, frontPackage)
                            frontPackage?.let { colorByPackage[it] = chosen }
                            setColor(chosen)
                        }
                        buffer.close()
                    }

                    override fun onFailure(errorCode: Int) {
                        shooting = false
                    }
                },
            )
        }.onFailure { shooting = false }
    }

    // ---- covering the phone's own shade ----

    /** The last picture of the screen, and whose it was (an app's package, or "home"). */
    private var frame: Bitmap? = null
    private var frameKey: String? = null
    private var frameAt = 0L
    private var shadeCover: android.widget.ImageView? = null

    private fun keepFrame(bitmap: Bitmap, key: String?) {
        val old = frame
        frame = bitmap
        frameKey = key
        frameAt = System.currentTimeMillis()
        if (old != null && old !== bitmap && shadeCover?.drawable.let { it !is android.graphics.drawable.BitmapDrawable || it.bitmap !== old }) old.recycle()
    }

    /** The app's colour just above the dock over apps, so the dock's ground matches it. */
    private fun readDockGround(full: Bitmap) {
        val reserved = com.ando.launcher.ui.DockOverlay.reservedPx
        if (reserved <= 0) return
        runCatching {
            val y = (full.height - reserved - 2).coerceIn(0, full.height - 1)
            val row = Bitmap.createBitmap(full, 0, y, full.width, 1).copy(Bitmap.Config.ARGB_8888, false)
            val picks = listOf(0.1f, 0.3f, 0.5f, 0.7f, 0.9f).map { row.getPixel((it * (row.width - 1)).toInt(), 0) or 0xFF000000.toInt() }
            row.recycle()
            val chosen = picks.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key ?: picks[2]
            com.ando.launcher.ui.DockOverlay.appBottom.value = chosen
        }
    }

    /** Only keeps a picture of the screen (home's), no colour reading. */
    private fun shoot(key: String) {
        if (Build.VERSION.SDK_INT < 30 || shooting) return
        shooting = true
        shotAt = System.currentTimeMillis()
        runCatching {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        shooting = false
                        val buffer = result.hardwareBuffer
                        runCatching { Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.let { keepFrame(it, key) } }
                        buffer.close()
                    }

                    override fun onFailure(errorCode: Int) {
                        shooting = false
                    }
                },
            )
        }.onFailure { shooting = false }
    }

    private fun coverShade() {
        if (shadeCover != null) return
        val key = if (launcherInFront) "home" else frontPackage
        val picture = frame?.takeIf { frameKey == key && System.currentTimeMillis() - frameAt < 60_000 && !it.isRecycled }
        val v = android.widget.ImageView(service).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
            if (picture != null) {
                setImageBitmap(picture)
            } else {
                // No picture yet: the colour of what is underneath.
                setBackgroundColor(if (launcherInFront) homeColor else (colorByPackage[frontPackage] ?: homeColor))
            }
        }
        val b = screenBounds()
        val params = WindowManager.LayoutParams(
            b.width(), b.height(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                setFitInsetsTypes(0)
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching { windowManager.addView(v, params) }.onSuccess { shadeCover = v }
    }

    /** The shade is gone: the cover fades away, showing the very same screen underneath. */
    private fun dropShadeCover() {
        val v = shadeCover ?: return
        shadeCover = null
        v.animate().alpha(0f).setDuration(140).withEndAction {
            runCatching { windowManager.removeViewImmediate(v) }
        }.start()
    }

    private fun setColor(value: Int) {
        if (value == color) return
        color = value
        stripBg?.appColor = value
        tintLabel()
    }

    /** Light words on a dark bar, dark ones on a light bar (the card colours). */
    private fun tintLabel() {
        labelText?.setTextColor(inkColor())
        clockText?.setTextColor(inkColor())
        tempText?.setTextColor(inkColor())
        updateRight()
    }

    private fun inkColor(): Int {
        val shown = if (stripBg?.plain == true) color else StripStyle.app.stripColor(color)
        return StripStyle.app.inkOn(shown)
    }

    /** The time and the weather icon at the right, mirroring the app's name and icon at the left. */
    private fun updateRight() {
        val clock = clockText ?: return
        val icon = weatherIcon ?: return
        val hm = if (android.text.format.DateFormat.is24HourFormat(service)) "HH:mm" else "h:mm"
        val pattern = when (StripStyle.app.clock.value) {
            StripStyle.Clock.TIME -> hm
            // A wide space (an em space) keeps the day and date apart from the time.
            StripStyle.Clock.DAY -> "EEE\u2003$hm"
            StripStyle.Clock.DATE -> "d MMM\u2003$hm"
            StripStyle.Clock.FULL -> "EEE d\u2003$hm"
        }
        val time = java.text.SimpleDateFormat(pattern, java.util.Locale("tr")).format(java.util.Date())
        val weather = com.ando.launcher.data.WeatherStore.current(service)
        val ink = inkColor()
        val state = "$time|${weather?.code}|${weather?.isDay}|${weather?.temperature}|$ink"
        if (state == rightState) return
        rightState = state
        clock.text = time
        clock.visibility = View.VISIBLE
        tempText?.text = weather?.let { "${it.temperature}°" }.orEmpty()
        tempText?.visibility = if (weather != null) View.VISIBLE else View.GONE
        if (weather == null) {
            icon.visibility = View.GONE
            return
        }
        val px = icon.layoutParams?.width?.takeIf { it > 0 } ?: (20 * service.resources.displayMetrics.density).toInt()
        val bitmap = androidx.compose.ui.graphics.ImageBitmap(px, px)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            androidx.compose.ui.unit.Density(service.resources.displayMetrics.density),
            androidx.compose.ui.unit.LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(bitmap),
            androidx.compose.ui.geometry.Size(px.toFloat(), px.toFloat()),
        ) {
            drawWeatherGlyph(weather.code, weather.isDay, androidx.compose.ui.graphics.Color(ink))
        }
        icon.setImageBitmap(bitmap.asAndroidBitmap())
        icon.visibility = View.VISIBLE
    }

    /**
     * Ando's own status bar over the app: the time at the left (where the app's name would be),
     * the battery's percentage and a little battery at the right (where the weather would be).
     */
    private fun updateOwn() {
        val left = labelText ?: return
        val pct = tempText ?: return
        val icon = weatherIcon ?: return
        val hm = if (android.text.format.DateFormat.is24HourFormat(service)) "HH:mm" else "h:mm"
        val time = java.text.SimpleDateFormat(hm, java.util.Locale.getDefault()).format(java.util.Date())
        val bm = service.getSystemService(android.os.BatteryManager::class.java)
        val level = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
        val charging = bm?.isCharging == true
        val ink = inkColor()
        val ground = if (stripBg?.plain == true) color else StripStyle.app.stripColor(color)
        val state = "own|$time|$level|$charging|$ink|$ground"
        if (state == rightState) return
        rightState = state
        // Back to the app's name when the bar is set to the strip again.
        labelPackage = null
        labelIcon?.visibility = View.GONE
        left.text = time
        left.visibility = View.VISIBLE
        clockText?.visibility = View.GONE
        if (level < 0) {
            pct.visibility = View.GONE
            icon.visibility = View.GONE
            return
        }
        pct.text = "$level%"
        pct.visibility = View.VISIBLE
        val px = icon.layoutParams?.width?.takeIf { it > 0 } ?: (20 * service.resources.displayMetrics.density).toInt()
        val bitmap = androidx.compose.ui.graphics.ImageBitmap(px, px)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            androidx.compose.ui.unit.Density(service.resources.displayMetrics.density),
            androidx.compose.ui.unit.LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(bitmap),
            androidx.compose.ui.geometry.Size(px.toFloat(), px.toFloat()),
        ) {
            // As wide as the square allows, half as tall, in its middle.
            val w = size.width * 0.86f
            val h = w * 0.5f
            translate((size.width - w) / 2f, (size.height - h) / 2f) {
                drawBattery(level, charging, androidx.compose.ui.graphics.Color(ink), androidx.compose.ui.graphics.Color(ground), androidx.compose.ui.geometry.Size(w, h))
            }
        }
        icon.setImageBitmap(bitmap.asAndroidBitmap())
        icon.visibility = View.VISIBLE
    }

    private val labels = HashMap<String, Pair<CharSequence, android.graphics.drawable.Drawable?>>()

    private fun updateLabel() {
        val pkg = frontPackage
        if (pkg == labelPackage) return
        labelPackage = pkg
        val pm = service.packageManager
        val known = if (pkg == null || pkg == "com.android.systemui") null else labels.getOrPut(pkg) {
            runCatching {
                val info = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(info) to pm.getApplicationIcon(info)
            }.getOrDefault("" to null)
        }
        val name = known?.first?.toString().orEmpty()
        labelText?.text = name
        labelIcon?.setImageDrawable(known?.second)
        val visible = if (name.isNotBlank()) View.VISIBLE else View.GONE
        labelText?.visibility = visible
        labelIcon?.visibility = if (known?.second != null && name.isNotBlank()) View.VISIBLE else View.GONE
    }

    /** The strip: the bar's colour, with "icon  App name" at the left, clear of a camera hole there. */
    private fun buildStrip(height: Int): View {
        val density = service.resources.displayMetrics.density
        val hole: Rect? = if (Build.VERSION.SDK_INT >= 30) {
            windowManager.currentWindowMetrics.windowInsets.displayCutout?.boundingRectTop?.takeUnless { it.isEmpty }
        } else null
        val width = screenBounds().width()
        // The icon is 20dp, level with the camera hole where there is one; the name Manrope 14sp bold, 8dp from it.
        val maxIcon = (height - 2 * density).toInt().coerceAtLeast((12 * density).toInt())
        val iconSize = (20 * density).toInt().coerceAtMost(maxIcon)
        val iconTop = (hole?.let { it.centerY() - iconSize / 2 } ?: ((height - iconSize) / 2 + (2 * density).toInt()))
            .coerceIn(0, (height - iconSize).coerceAtLeast(0))
        // A comfortable step in from each edge, and clear of a hole in a corner.
        val inset = (20 * density).toInt()
        // A little more room at each side: the time sits as far from the right edge as the app's icon from the left.
        var start = inset + (8 * density).toInt()
        var end = start
        if (hole != null && hole.centerX() < width / 3) start = maxOf(start, hole.right + (8 * density).toInt())
        if (hole != null && hole.centerX() > width * 2 / 3) end = maxOf(end, width - hole.left + (8 * density).toInt())
        val row = android.widget.LinearLayout(service).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setPadding(start, iconTop, end, 0)
        }
        val icon = android.widget.ImageView(service).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            // Rounded like the card's app icon.
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, v.width * 0.32f)
                }
            }
            clipToOutline = true
        }
        row.addView(icon, android.widget.LinearLayout.LayoutParams(iconSize, iconSize))
        val text = android.widget.TextView(service).apply {
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            val manrope = runCatching { androidx.core.content.res.ResourcesCompat.getFont(service, com.ando.launcher.R.font.manrope) }.getOrNull()
            // Manrope is one variable font: its weight is set on the axis (a plain bold style would
            // leave it at its default, thin weight).
            if (manrope != null) {
                typeface = manrope
                fontVariationSettings = "'wght' 700"
            } else {
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
        }
        row.addView(text, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, iconSize,
        ).apply { marginStart = (8 * density).toInt() })
        // The name centred on the icon.
        text.gravity = Gravity.CENTER_VERTICAL
        // Across from them: the time, then the weather icon at the edge, in the same type and size.
        row.addView(View(service), android.widget.LinearLayout.LayoutParams(0, 1, 1f))
        // Across from them: the temperature and the weather icon, then the time (with the day or
        // date if chosen, Ayarlar → Üst şerit), in the same type and size as the name.
        val weather = android.widget.ImageView(service).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }
        // Half as large again as before (1.5 × 85% of the app icon).
        val weatherSize = (iconSize * 1.28f).toInt()
        // The icon's drawing leaves a margin of its own on each side, taken back around it.
        val weatherInset = (weatherSize * 0.12f).toInt()
        fun label() = android.widget.TextView(service).apply {
            textSize = 14f
            maxLines = 1
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
            typeface = text.typeface
            fontVariationSettings = text.fontVariationSettings
        }
        val temp = label()
        row.addView(temp, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, iconSize))
        // Snug after the temperature.
        row.addView(weather, android.widget.LinearLayout.LayoutParams(weatherSize, weatherSize).apply {
            topMargin = (iconSize - weatherSize) / 2
            marginStart = -weatherInset + (2 * density).toInt()
        })
        val clock = label()
        row.addView(clock, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, iconSize).apply {
            marginStart = (10 * density).toInt() - weatherInset
        })
        tempText = temp
        clockText = clock
        weatherIcon = weather
        rightState = ""
        labelIcon = icon
        labelText = text
        labelPackage = null
        tintLabel()
        // Under the row, the strip's paint (two-tone and rounded corners, Ayarlar → Üst şerit).
        val density2 = service.resources.displayMetrics.density
        val bg = StripDrawable(height, StripStyle.app.corners.value, StripStyle.app.radius.value.dp * density2).apply { appColor = color }
        stripBg = bg
        val frame = android.widget.FrameLayout(service).apply { background = bg }
        frame.addView(row, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, height))
        return frame
    }

    private fun show(height: Int) {
        val current = view
        if (current != null && height == shownHeight) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            // Inward corners curve down below the bar.
            height + if (StripStyle.app.corners.value == StripStyle.Corners.INNER) (StripStyle.app.radius.value.dp * service.resources.displayMetrics.density).toInt() else 0,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (current != null) {
            runCatching { windowManager.updateViewLayout(current, params) }
        } else {
            val strip = buildStrip(height)
            if (runCatching { windowManager.addView(strip, params) }.isSuccess) view = strip
        }
        shownHeight = height
    }

    /** Home's cover shows no app name, time or weather. */
    private fun blankLabels() {
        labelText?.visibility = View.GONE
        labelIcon?.visibility = View.GONE
        clockText?.visibility = View.GONE
        weatherIcon?.visibility = View.GONE
        tempText?.visibility = View.GONE
        // Whatever comes next fills them in again.
        labelPackage = "\u0000home"
        rightState = ""
        frontPackage = null
    }

    /** The status bar's usual height, for covering it before it is seen. */
    private fun statusBarHeight(): Int {
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) service.resources.getDimensionPixelSize(id) else (28 * service.resources.displayMetrics.density).toInt()
    }

    private fun hide() {
        val current = view ?: return
        runCatching { windowManager.removeView(current) }
        view = null
        stripBg = null
        labelIcon = null
        labelText = null
        clockText = null
        weatherIcon = null
        tempText = null
        labelPackage = null
        shownHeight = 0
    }

    companion object {
        @Volatile private var launcherInFront = false
        @Volatile private var active: StatusBarMask? = null
        @Volatile private var frontSince = 0L
        @Volatile private var homeColor = Color.BLACK

        /** The strip is running, and so draws Ando's own status bar on home as well (home leaves it room). */
        val drawsHomeBar = androidx.compose.runtime.mutableStateOf(false)

        /** Home is coming up (or going away): the cover follows right away, not at the next tick. */
        fun setLauncherInFront(front: Boolean, color: Int = homeColor) {
            launcherInFront = front
            if (front) {
                frontSince = System.currentTimeMillis()
                homeColor = color
            }
            val mask = active ?: return
            mask.handler.post { mask.poke() }
        }
    }

    private fun screenBounds(): Rect =
        if (Build.VERSION.SDK_INT >= 30) {
            windowManager.currentWindowMetrics.bounds
        } else {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
}

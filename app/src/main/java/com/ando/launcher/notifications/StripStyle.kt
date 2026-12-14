package com.ando.launcher.notifications

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit

/**
 * How the strip over the status bar looks (Ayarlar → Üst şerit): in the app's own colour or a
 * second tone of it (a shade lighter, darker, or its opposite), with straight, inward or outward
 * rounded corners at its lower edge, in three sizes.
 */
object StripStyle {
    enum class Tone(val label: String) { SAME("Aynı"), LIGHTER("Açık"), DARKER("Koyu"), INVERSE("Zıt") }
    enum class Corners(val label: String) { NONE("Düz"), INNER("İçe"), OUTER("Dışa") }
    enum class Radius(val label: String, val dp: Int) { S("S", 10), M("M", 18), L("L", 28) }
    /** What the time shows: the time alone, with the day, with the date, or with both. */
    enum class Clock(val label: String) { TIME("Saat"), DAY("Gün"), DATE("Tarih"), FULL("Gün + tarih") }
    /** On home: the strip as thin as in apps (the top row scaled into it), or roomy around the row as it is. */
    enum class HomeSize(val label: String) { SLIM("Uygulama boyu"), ROOMY("Geniş") }

    private const val PREFS = "ando_settings"

    val tone = mutableStateOf(Tone.SAME)
    val corners = mutableStateOf(Corners.NONE)
    val radius = mutableStateOf(Radius.M)
    val clock = mutableStateOf(Clock.TIME)
    /** The same strip, in home's colour, across the top of the home screen too. */
    val onHome = mutableStateOf(false)
    val homeSize = mutableStateOf(HomeSize.ROOMY)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        tone.value = Tone.values().firstOrNull { it.name == p.getString("strip_tone", null) } ?: Tone.SAME
        corners.value = Corners.values().firstOrNull { it.name == p.getString("strip_corners", null) } ?: Corners.NONE
        radius.value = Radius.values().firstOrNull { it.name == p.getString("strip_radius", null) } ?: Radius.M
        clock.value = Clock.values().firstOrNull { it.name == p.getString("strip_clock", null) } ?: Clock.TIME
        onHome.value = p.getBoolean("strip_on_home", false)
        homeSize.value = HomeSize.values().firstOrNull { it.name == p.getString("strip_home_size", null) } ?: HomeSize.ROOMY
    }

    fun setTone(context: Context, value: Tone) {
        tone.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("strip_tone", value.name) }
    }

    fun setCorners(context: Context, value: Corners) {
        corners.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("strip_corners", value.name) }
    }

    fun setRadius(context: Context, value: Radius) {
        radius.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("strip_radius", value.name) }
    }

    fun setClock(context: Context, value: Clock) {
        clock.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("strip_clock", value.name) }
    }

    fun setOnHome(context: Context, value: Boolean) {
        onHome.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("strip_on_home", value) }
    }

    fun setHomeSize(context: Context, value: HomeSize) {
        homeSize.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("strip_home_size", value.name) }
    }

    /** The strip's colour for an app coloured [app]. */
    fun stripColor(app: Int): Int = when (tone.value) {
        Tone.SAME -> app
        Tone.LIGHTER -> androidx.core.graphics.ColorUtils.blendARGB(app, android.graphics.Color.WHITE, 0.16f)
        Tone.DARKER -> androidx.core.graphics.ColorUtils.blendARGB(app, android.graphics.Color.BLACK, 0.16f)
        Tone.INVERSE -> android.graphics.Color.rgb(
            255 - android.graphics.Color.red(app), 255 - android.graphics.Color.green(app), 255 - android.graphics.Color.blue(app),
        )
    }
}

/**
 * Whether the notification and quick-settings shade is shut again the moment it is pulled down,
 * while Agentic Launcher is the home app (Ayarlar → Bildirim paneli).
 */
object ShadeBlock {
    private const val PREFS = "ando_settings"
    private const val KEY = "block_shade"
    val enabled = mutableStateOf(true)

    fun load(context: Context) {
        enabled.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, value) }
    }
}

/**
 * The strip's paint: the status bar's height in the strip colour. Outward corners round its lower
 * corners off into the app's colour; inward ones curve the app's top corners in below it.
 */
internal class StripDrawable(
    private val barHeight: Int,
    private val corners: StripStyle.Corners,
    private val radius: Float,
) : android.graphics.drawable.Drawable() {
    var appColor = android.graphics.Color.BLACK
        set(value) { field = value; invalidateSelf() }
    /** Plain: one flat colour, as home's cover. */
    var plain = false
        set(value) { field = value; invalidateSelf() }
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: android.graphics.Canvas) {
        val w = bounds.width().toFloat()
        val b = barHeight.toFloat()
        val strip = if (plain) appColor else StripStyle.stripColor(appColor)
        if (plain || corners == StripStyle.Corners.NONE || radius <= 0f) {
            paint.color = strip
            canvas.drawRect(0f, 0f, w, b, paint)
            return
        }
        when (corners) {
            StripStyle.Corners.OUTER -> {
                val r = radius.coerceAtMost(b)
                paint.color = appColor
                canvas.drawRect(0f, 0f, w, b, paint)
                paint.color = strip
                val path = android.graphics.Path().apply {
                    addRoundRect(android.graphics.RectF(0f, -r, w, b), floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r), android.graphics.Path.Direction.CW)
                }
                canvas.drawPath(path, paint)
            }
            else -> {
                val r = radius
                paint.color = strip
                canvas.drawRect(0f, 0f, w, b, paint)
                fun fillet(cornerX: Float, centreX: Float) {
                    val square = android.graphics.Path().apply {
                        addRect(minOf(cornerX, centreX), b, maxOf(cornerX, centreX), b + r, android.graphics.Path.Direction.CW)
                    }
                    val round = android.graphics.Path().apply { addCircle(centreX, b + r, r, android.graphics.Path.Direction.CW) }
                    square.op(round, android.graphics.Path.Op.DIFFERENCE)
                    canvas.drawPath(square, paint)
                }
                fillet(0f, r)
                fillet(w, w - r)
            }
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

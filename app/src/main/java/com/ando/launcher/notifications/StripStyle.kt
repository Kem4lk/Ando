package com.ando.launcher.notifications

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils

/**
 * How the strip over the status bar looks (Ayarlar → Üst şerit): in the app's own colour or a
 * second tone of it (a shade lighter, darker, or its opposite), with straight, inward or outward
 * rounded corners at its lower edge, in three sizes.
 */
object StripStyle {
    enum class Tone(val label: String) { SAME("Aynı"), LIGHTER("Açık"), DARKER("Koyu"), INVERSE("Zıt"), CUSTOM("Renk") }
    /** What the words and icons on the strip are drawn in; any choice too faint on the strip gives way to one that reads. */
    enum class Ink(val label: String) { AUTO("Otomatik"), TINTED("Renkli"), WHITE("Beyaz"), BLACK("Siyah") }
    /** The fixed colours offered for [Tone.CUSTOM]. */
    val palette = listOf(
        0xFF000000.toInt(), 0xFF2A2B31.toInt(), 0xFF6E7079.toInt(), 0xFFE4E5EA.toInt(), 0xFFFFFFFF.toInt(),
        0xFF1C2B4F.toInt(), 0xFF3D6BF0.toInt(), 0xFF1E9BD7.toInt(), 0xFF12867A.toInt(), 0xFF3FA34D.toInt(),
        0xFFF2B51C.toInt(), 0xFFF2702B.toInt(), 0xFFE0384B.toInt(), 0xFFE85AA0.toInt(), 0xFF7A4DE0.toInt(),
    )
    enum class Corners(val label: String) { NONE("Düz"), INNER("İçe"), OUTER("Dışa") }
    enum class Radius(val label: String, val dp: Int) { S("S", 10), M("M", 18), L("L", 28) }
    /** What the time shows: the time alone, with the day, with the date, or with both. */
    enum class Clock(val label: String) { TIME("Saat"), DAY("Gün"), DATE("Tarih"), FULL("Gün + tarih") }
    /** On home: the strip as thin as in apps (the top row scaled into it), or roomy around the row as it is. */
    enum class HomeSize(val label: String) { SLIM("Uygulama boyu"), ROOMY("Geniş") }

    private const val PREFS = "ando_settings"

    /** The strip on home and the strip over apps, each set on its own (Görünüm → Ana ekran / Uygulama içi). */
    val home = StripLook("")
    val app = StripLook("@app")
    /** Which of the two Görünüm is setting now. */
    val editingApp = mutableStateOf(false)
    /** Görünüm's third tab: the dock (one look, on home and over apps alike). */
    val editingDock = mutableStateOf(false)
    val edit: StripLook get() = if (editingApp.value) app else home

    /** The same strip, in home's colour, across the top of the home screen too. */
    val onHome = mutableStateOf(false)
    val homeSize = mutableStateOf(HomeSize.ROOMY)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        home.load(p)
        app.load(p)
        onHome.value = p.getBoolean("strip_on_home", false)
        homeSize.value = HomeSize.values().firstOrNull { it.name == p.getString("strip_home_size", null) } ?: HomeSize.ROOMY
    }

    fun setOnHome(context: Context, value: Boolean) {
        onHome.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("strip_on_home", value) }
    }

    fun setHomeSize(context: Context, value: HomeSize) {
        homeSize.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("strip_home_size", value.name) }
    }

    private const val LIGHT_INK = 0xFFFFFFFF.toInt()
    private const val DARK_INK = 0xFF111114.toInt()

    /**
     * The words' and icons' colour on a strip coloured [strip]: the chosen ink when it reads well
     * enough there (WCAG's 4.5:1 for text), otherwise whichever of white and near-black stands out more.
     */
    fun inkOn(strip: Int, choice: Ink): Int {
        val bg = strip or 0xFF000000.toInt()
        val onLight = ColorUtils.calculateContrast(DARK_INK, bg)
        val onDark = ColorUtils.calculateContrast(LIGHT_INK, bg)
        val best = if (onLight >= onDark) DARK_INK else LIGHT_INK
        return when (choice) {
            Ink.AUTO -> best
            Ink.WHITE -> if (onDark >= 4.5) LIGHT_INK else best
            Ink.BLACK -> if (onLight >= 4.5) DARK_INK else best
            Ink.TINTED -> {
                // The strip's own hue, pushed toward the far end until it reads.
                var amount = 0.6f
                var c = ColorUtils.blendARGB(bg, best, amount)
                while (ColorUtils.calculateContrast(c, bg) < 4.5 && amount < 1f) {
                    amount = (amount + 0.08f).coerceAtMost(1f)
                    c = ColorUtils.blendARGB(bg, best, amount)
                }
                c or 0xFF000000.toInt()
            }
        }
    }
}

/**
 * One strip's look: its colour (the app's own or a second tone of it, or a fixed colour), the
 * words' colour, its lower corners and what the time shows. Saved under keys ending in [suffix];
 * the strip over apps starts from home's until it is set on its own.
 */
class StripLook internal constructor(private val suffix: String) {
    private val prefs = "ando_settings"
    val tone = mutableStateOf(StripStyle.Tone.SAME)
    val corners = mutableStateOf(StripStyle.Corners.NONE)
    val radius = mutableStateOf(StripStyle.Radius.M)
    val clock = mutableStateOf(StripStyle.Clock.TIME)
    /** How far "Açık" and "Koyu" move from the app's colour (0.04–0.6). */
    val strength = mutableStateOf(0.16f)
    val custom = mutableStateOf(0xFF000000.toInt())
    val ink = mutableStateOf(StripStyle.Ink.AUTO)

    private fun key(name: String) = "$name$suffix"

    internal fun load(p: android.content.SharedPreferences) {
        fun str(name: String): String? = p.getString(key(name), null) ?: p.getString(name, null)
        tone.value = StripStyle.Tone.values().firstOrNull { it.name == str("strip_tone") } ?: StripStyle.Tone.SAME
        corners.value = StripStyle.Corners.values().firstOrNull { it.name == str("strip_corners") } ?: StripStyle.Corners.NONE
        radius.value = StripStyle.Radius.values().firstOrNull { it.name == str("strip_radius") } ?: StripStyle.Radius.M
        clock.value = StripStyle.Clock.values().firstOrNull { it.name == str("strip_clock") } ?: StripStyle.Clock.TIME
        strength.value = (if (p.contains(key("strip_strength"))) p.getFloat(key("strip_strength"), 0.16f) else p.getFloat("strip_strength", 0.16f)).coerceIn(0.04f, 0.6f)
        custom.value = if (p.contains(key("strip_custom_color"))) p.getInt(key("strip_custom_color"), 0xFF000000.toInt()) else p.getInt("strip_custom_color", 0xFF000000.toInt())
        ink.value = StripStyle.Ink.values().firstOrNull { it.name == str("strip_ink") } ?: StripStyle.Ink.AUTO
    }

    private fun save(context: Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit { block() }
    }

    fun setTone(context: Context, value: StripStyle.Tone) {
        tone.value = value
        save(context) { putString(key("strip_tone"), value.name) }
    }

    fun setCorners(context: Context, value: StripStyle.Corners) {
        corners.value = value
        save(context) { putString(key("strip_corners"), value.name) }
    }

    fun setRadius(context: Context, value: StripStyle.Radius) {
        radius.value = value
        save(context) { putString(key("strip_radius"), value.name) }
    }

    fun setClock(context: Context, value: StripStyle.Clock) {
        clock.value = value
        save(context) { putString(key("strip_clock"), value.name) }
    }

    fun setStrength(context: Context, value: Float) {
        strength.value = value.coerceIn(0.04f, 0.6f)
        save(context) { putFloat(key("strip_strength"), strength.value) }
    }

    fun setCustom(context: Context, value: Int) {
        custom.value = value
        tone.value = StripStyle.Tone.CUSTOM
        save(context) {
            putInt(key("strip_custom_color"), value)
            putString(key("strip_tone"), StripStyle.Tone.CUSTOM.name)
        }
    }

    fun setInk(context: Context, value: StripStyle.Ink) {
        ink.value = value
        save(context) { putString(key("strip_ink"), value.name) }
    }

    /** What changes the strip's paint and words (for redrawing them). */
    fun signature(): String = "${tone.value}|${corners.value}|${radius.value}|${strength.value}|${custom.value}|${ink.value}"

    /** The strip's colour for an app coloured [app] (opaque, whatever the app's colour). */
    fun stripColor(app: Int, t: StripStyle.Tone = tone.value): Int {
        val a = app or 0xFF000000.toInt()
        val c = when (t) {
            StripStyle.Tone.SAME -> a
            StripStyle.Tone.LIGHTER -> ColorUtils.blendARGB(a, android.graphics.Color.WHITE, strength.value)
            StripStyle.Tone.DARKER -> ColorUtils.blendARGB(a, android.graphics.Color.BLACK, strength.value)
            StripStyle.Tone.INVERSE -> {
                val inv = android.graphics.Color.rgb(
                    255 - android.graphics.Color.red(a), 255 - android.graphics.Color.green(a), 255 - android.graphics.Color.blue(a),
                )
                // A mid tone's opposite is the same mid tone: then the far end instead.
                if (ColorUtils.calculateContrast(inv, a) >= 1.8) inv
                else if (ColorUtils.calculateLuminance(a) > 0.2) 0xFF111114.toInt() else 0xFFF4F4F7.toInt()
            }
            StripStyle.Tone.CUSTOM -> custom.value
        }
        return c or 0xFF000000.toInt()
    }

    fun inkOn(strip: Int, choice: StripStyle.Ink = ink.value): Int = StripStyle.inkOn(strip, choice)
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
        // Always shut: the phone's own shade is not offered.
        enabled.value = true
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
        val strip = if (plain) appColor else StripStyle.app.stripColor(appColor)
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

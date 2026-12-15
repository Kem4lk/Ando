package com.ando.launcher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Current weather where the phone is (Open-Meteo, no key), for the weather app's card. */
object WeatherStore {
    data class Now(
        val temperature: Int,
        val condition: String,
        val high: Int?,
        val low: Int?,
        /** WMO weather code (0 clear … 99 storm), for the icon. */
        val code: Int = -1,
        val isDay: Boolean = true,
    )

    /** Bumped when new weather arrives, so the feed is rebuilt. */
    val version = kotlinx.coroutines.flow.MutableStateFlow(0)
    @Volatile private var cached: Now? = null
    @Volatile private var fetchedAt = 0L
    @Volatile private var triedAt = 0L

    fun hasLocation(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The weather known now; starts a refresh (at most every 30 minutes, a failure retried after 5). */
    fun current(context: Context): Now? {
        // "Tamamen cihazda" (and the Play version): the weather is never looked up.
        if (!Privacy.networkAllowed()) return null
        val now = System.currentTimeMillis()
        if (cached != null && now - fetchedAt < 30 * 60_000L) return cached
        if (now - triedAt < 5 * 60_000L) return cached
        triedAt = now
        val app = context.applicationContext
        Thread {
            val loc = runCatching { lastLocation(app) }.getOrNull() ?: return@Thread
            runCatching { fetch(loc.latitude, loc.longitude) }.getOrNull()?.let {
                cached = it
                fetchedAt = System.currentTimeMillis()
                version.value = version.value + 1
            }
        }.start()
        return cached
    }

    @Suppress("MissingPermission")
    private fun lastLocation(context: Context): Location? {
        if (!hasLocation(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    private fun fetch(lat: Double, lon: Double): Now {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f".format(java.util.Locale.US, lat, lon) +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 6000
        try {
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val cur = json.getJSONObject("current")
            val daily = json.optJSONObject("daily")
            val high = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeUnless { it.isNaN() }
            val low = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeUnless { it.isNaN() }
            return Now(
                temperature = Math.round(cur.getDouble("temperature_2m")).toInt(),
                condition = conditionOf(cur.optInt("weather_code", -1)),
                high = high?.let { Math.round(it).toInt() },
                low = low?.let { Math.round(it).toInt() },
                code = cur.optInt("weather_code", -1),
                isDay = cur.optInt("is_day", 1) == 1,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun conditionOf(code: Int): String = when (code) {
        0 -> "Açık"
        1 -> "Çoğunlukla açık"
        2 -> "Parçalı bulutlu"
        3 -> "Kapalı"
        45, 48 -> "Sisli"
        51, 53, 55, 56, 57 -> "Çisenti"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Yağmurlu"
        71, 73, 75, 77, 85, 86 -> "Karlı"
        95, 96, 99 -> "Gök gürültülü fırtına"
        else -> "Hava durumu"
    }
}

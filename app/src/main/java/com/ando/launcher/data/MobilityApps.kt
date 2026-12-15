package com.ando.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

/**
 * Getting around: maps and navigation, rides and taxis, scooters and bikes, public transport;
 * global and local alike (Google Maps, Waze, Uber, Martı, BiTaksi, Yandex Go, Bolt, Lime, Moovit...).
 * They all share the map's place: the map shortcut opens the one used last, and a live trip from
 * any of them shows as the navigation card. Known by package, by the app's own category (maps), or
 * by its name, so a new local app counts too.
 */
object MobilityApps {
    /** Maps first (they also answer a place to look up). */
    val MAPS = listOf(
        "com.google.android.apps.maps", "com.waze", "ru.yandex.yandexmaps", "com.here.app.maps", "net.osmand", "com.apple.android.maps",
    )

    private val KNOWN = MAPS + listOf(
        "com.ubercab", "ru.yandex.taxi", "com.bitaksi.musteri", "ee.mtakso.client", "com.limebike", "com.tranzmate",
        "com.citymapper.app.release", "taxi.android.client", "sinet.startup.inDriver", "com.didiglobal.passenger",
        "com.careem.acma", "me.lyft.android", "com.grabtaxi.passenger", "com.martitech.marti",
    )

    /** Names that say "getting around", whole words of the app's name (lowercased in Turkish). */
    private val NAMES = Regex(
        "(?<![\\p{L}])(martı|marti|uber|bitaksi|bi taksi|bolt|lime|hop|binbin|moovit|citymapper|yandex go|yandex harita|" +
            "yandex maps|yandex navi|waze|google maps|haritalar|harita|maps|navigasyon|navigation|taksi|taxi|scooter|" +
            "indrive|freenow|free now|didi|careem|lyft|grab|trafi|mobiett|iett|ulaşım|transit|osmand)(?![\\p{L}])",
    )

    private val tr = java.util.Locale("tr")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun isMobility(context: Context, pkg: String): Boolean = cache.getOrPut(pkg) {
        pkg in KNOWN || runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            (android.os.Build.VERSION.SDK_INT >= 26 && info.category == ApplicationInfo.CATEGORY_MAPS) ||
                NAMES.containsMatchIn(pm.getApplicationLabel(info).toString().lowercase(tr))
        }.getOrDefault(false)
    }

    /** Every getting-around app that can be opened, with its name. */
    fun installed(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        return runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        }.getOrDefault(emptyList())
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { isMobility(context, it.first) }
    }
}

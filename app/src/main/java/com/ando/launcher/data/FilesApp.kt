package com.ando.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The top bar's Dosyalar button: the file manager you chose. With none chosen yet (or after a
 * long press) Ando asks which one, and "Hep bununla aç" keeps the answer.
 */
object FilesApp {
    private const val PREFS = "ando_settings"
    private const val KEY = "files_app"
    private const val CATEGORY_APP_FILES = "android.intent.category.APP_FILES"

    /** True while the "which app?" question is showing. */
    val asking = MutableStateFlow(false)

    private val KNOWN = listOf(
        "com.google.android.apps.nbu.files", "com.google.android.documentsui", "com.android.documentsui",
        "com.nothing.filemanager", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer",
        "com.coloros.filemanager", "com.oneplus.filemanager", "com.android.fileexplorer",
        "me.zhanghai.android.files", "com.lonelycatgames.Xplore", "pl.solidexplorer2", "com.ghisler.android.TotalCommander",
        "com.alphainventor.filemanager", "com.estrongs.android.pop", "nextapp.fx", "com.marc.files", "com.cxinventor.file.explorer",
    )

    fun saved(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    fun save(context: Context, pkg: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (pkg == null) remove(KEY) else putString(KEY, pkg)
        }.apply()
    }

    private fun launchIntent(context: Context, pkg: String): Intent? {
        val pm = context.packageManager
        return pm.getLaunchIntentForPackage(pkg)
            ?: Intent(Intent.ACTION_MAIN).addCategory(CATEGORY_APP_FILES).setPackage(pkg).takeIf { pm.resolveActivity(it, 0) != null }
    }

    /** Every app on the phone that browses files. */
    fun candidates(context: Context): List<String> {
        val pm = context.packageManager
        fun handlers(intent: Intent) = runCatching { pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        val found = handlers(Intent(Intent.ACTION_MAIN).addCategory(CATEGORY_APP_FILES)) +
            handlers(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///sdcard"), "resource/folder")) +
            handlers(Intent(Intent.ACTION_VIEW).setType("resource/folder")) +
            KNOWN
        return found.distinct().filter { it != context.packageName && launchIntent(context, it) != null }
    }

    fun launch(context: Context, pkg: String): Boolean {
        val intent = launchIntent(context, pkg) ?: return false
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** The button: the chosen app, else the question (or the only file app there is). */
    fun open(context: Context) {
        saved(context)?.let { if (launch(context, it)) return }
        val apps = candidates(context)
        when {
            apps.size == 1 -> launch(context, apps[0])
            apps.isNotEmpty() -> asking.value = true
            else -> {
                val downloads = if (Build.VERSION.SDK_INT >= 29) MediaStore.Downloads.EXTERNAL_CONTENT_URI else Uri.parse("content://downloads/all_downloads")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, downloads).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { runCatching { context.startActivity(Intent("android.intent.action.VIEW_DOWNLOADS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
        }
    }
}

package com.ando.launcher.lock

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.ando.launcher.notifications.NotificationStore
import com.ando.launcher.ui.theme.AndoBackground
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import com.ando.launcher.ui.theme.Manrope
import com.ando.launcher.util.toImageBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether Agentic Launcher's own lock screen is shown (Ayarlar → Kilit ekranı). */
object LockScreenSettings {
    private const val PREFS = "ando_settings"
    private const val KEY = "lock_screen"
    val enabled = mutableStateOf(true)

    fun load(context: Context) {
        enabled.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        enabled.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, value) }
    }

    /** Is this the phone's home app? The lock screen only comes with it. */
    fun isHome(context: Context): Boolean = runCatching {
        context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
        )?.activityInfo?.packageName == context.packageName
    }.getOrDefault(false)
}

private data class LockNote(val app: String, val icon: androidx.compose.ui.graphics.ImageBitmap?, val title: String, val text: String, val whenMillis: Long)

@Composable
internal fun LockScreen(onUnlock: () -> Unit, onCamera: () -> Unit, hole: androidx.compose.ui.geometry.Rect? = null, screenHeight: Float = 0f, appear: Float = 1f) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 50)
        }
    }
    val weatherVersion by com.ando.launcher.data.WeatherStore.version.collectAsState()
    val weather = remember(weatherVersion) { com.ando.launcher.data.WeatherStore.current(context) }
    val store by NotificationStore.byPackage.collectAsState()
    val notes = remember(store) {
        val pm = context.packageManager
        store.flatMap { (pkg, list) -> list.filter { it.key != null }.map { pkg to it } }
            .sortedByDescending { it.second.whenMillis }
            .take(4)
            .map { (pkg, n) ->
                val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                LockNote(
                    app = info?.let { pm.getApplicationLabel(it).toString() } ?: pkg,
                    icon = info?.let { runCatching { pm.getApplicationIcon(it).toImageBitmap() }.getOrNull() },
                    title = n.conversationTitle ?: n.title,
                    text = n.text,
                    whenMillis = n.whenMillis,
                )
            }
    }
    // Swipe up: everything follows the finger; far enough, it unlocks, else it springs back.
    val lift = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 140.dp.toPx() }
    // The buttons sit above the fingerprint sensor, never on it.
    val holeLift = with(LocalDensity.current) {
        if (hole == null || screenHeight <= 0f) {
            0.dp
        } else {
            val below = (screenHeight - hole.top).toDp()
            if (below > 300.dp) 0.dp else (below - 30.dp).coerceAtLeast(0.dp)
        }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val tr = java.util.Locale("tr")
    Box(
        Modifier
            .fillMaxSize()
            // A clear window over the fingerprint sensor, ringed, so the phone's own light and
            // touch reach it: the finger unlocks straight away.
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (hole != null) {
                    val r = hole.width.coerceAtLeast(hole.height) / 2f
                    drawCircle(androidx.compose.ui.graphics.Color.Transparent, r, hole.center, blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
                    drawCircle(
                        AndoTextPrimary.copy(alpha = 0.35f), r + 7.dp.toPx(), hole.center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                    )
                }
            }
            .background(AndoBackground)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (-lift.value > threshold) onUnlock()
                            lift.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 300f))
                        }
                    },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch { lift.snapTo((lift.value + dy).coerceAtMost(0f)) }
                    },
                )
            },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = lift.value * 0.6f + (1f - appear) * 32.dp.toPx()
                    alpha = (1f - (-lift.value / (threshold * 2.2f)).coerceIn(0f, 0.7f)) * (0.25f + 0.75f * appear.coerceIn(0f, 1f))
                    val s = 0.97f + 0.03f * appear
                    scaleX = s
                    scaleY = s
                }
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(96.dp))
            Text(
                java.text.SimpleDateFormat(if (is24) "HH:mm" else "h:mm", tr).format(java.util.Date(now)),
                fontFamily = Manrope,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 92.sp,
                letterSpacing = (-2).sp,
                color = AndoTextPrimary,
            )
            Text(
                java.text.SimpleDateFormat("EEEE, d MMMM", tr).format(java.util.Date(now)).replaceFirstChar { it.titlecase(tr) },
                style = MaterialTheme.typography.titleMedium,
                color = AndoTextSecondary,
            )
            if (weather != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
                    com.ando.launcher.ui.WeatherIllustration(weather.code, weather.isDay, Modifier.size(40.dp))
                    Text(
                        "${weather.temperature}° · ${weather.condition}",
                        style = MaterialTheme.typography.titleSmall,
                        color = AndoTextPrimary,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(34.dp))
            // What is waiting, as on home's cards: icon, app and title, then the text.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                notes.forEach { note ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(AndoCard)
                            .clickable { onUnlock() }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (note.icon != null) {
                                Image(note.icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)))
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(note.app, style = MaterialTheme.typography.labelLarge, color = AndoTextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(
                                java.text.SimpleDateFormat(if (is24) "HH:mm" else "h:mm", tr).format(java.util.Date(note.whenMillis)),
                                style = MaterialTheme.typography.labelMedium,
                                color = AndoTextTertiary,
                            )
                        }
                        Text(
                            note.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = AndoTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (note.text.isNotBlank()) {
                            Text(note.text, style = MaterialTheme.typography.bodyMedium, color = AndoTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        // The camera and the torch at the bottom corners, the glass unlock in the middle.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, bottom = holeLift + 44.dp),
        ) {
            CornerButton(Icons.Filled.PhotoCamera, "Kamera", onCamera)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                com.ando.launcher.ui.GlassIconButton(onClick = onUnlock, backdrop = null, size = 72.dp, description = "Kilidi aç") {
                    Icon(Icons.Filled.LockOpen, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(26.dp))
                }
                Text(
                    if (hole != null) "Parmak izi ya da yukarı kaydır" else "Açmak için yukarı kaydır",
                    style = MaterialTheme.typography.labelMedium, color = AndoTextTertiary, modifier = Modifier.padding(top = 10.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            TorchButton()
        }
    }
}

@Composable
private fun CornerButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, active: Boolean = false) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(if (active) AndoTextPrimary else AndoCard)
            .clickable(onClick = onClick),
    ) {
        Icon(icon, contentDescription = label, tint = if (active) AndoBackground else AndoTextPrimary, modifier = Modifier.size(24.dp))
    }
}

/** The torch, on and off, without unlocking. */
@Composable
private fun TorchButton() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cameras = remember { context.getSystemService(CameraManager::class.java) }
    val id = remember {
        runCatching {
            cameras?.cameraIdList?.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
    }
    if (id == null) {
        Spacer(Modifier.size(54.dp))
        return
    }
    var on by remember { mutableStateOf(false) }
    CornerButton(if (on) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff, "Fener", {
        runCatching {
            cameras?.setTorchMode(id, !on)
            on = !on
        }
    }, active = on)
}

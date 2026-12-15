package com.ando.launcher.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.draggable
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ando.launcher.model.ReplySpec
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoGreen
import com.ando.launcher.ui.theme.AndoRed
import com.ando.launcher.ui.theme.AndoSoft
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary
import com.ando.launcher.ui.theme.Manrope
import java.util.Locale
import kotlinx.coroutines.delay

val CardShape = RoundedCornerShape(26.dp)

/** The colour mixed into the card colour — the soft washes used all over the cards (light or dark). */
fun Color.wash(amount: Float): Color = lerp(AndoCard, this, amount)

fun Color.deep(amount: Float): Color = lerp(this, Color.Black, amount)

/** Shared card surface: borderless, softly lifted, optionally with a gradient ground. */
@Composable
fun FeedCard(
    modifier: Modifier = Modifier,
    background: Brush = SolidColor(AndoCard),
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(3.dp, CardShape, clip = false, ambientColor = Color(0x30000000), spotColor = Color(0x30000000))
            .clip(CardShape)
            .background(background)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(padding),
        content = content,
    )
}

@Composable
fun AppGlyph(name: String, bitmap: ImageBitmap?, @DrawableRes res: Int?, accent: Color, size: Dp = 22.dp) {
    val modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.32f))
    when {
        bitmap != null -> Image(bitmap = bitmap, contentDescription = name, modifier = modifier)
        res != null -> Image(painter = painterResource(id = res), contentDescription = name, modifier = modifier)
        else -> Box(modifier.background(accent), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.55f).sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** "icon  App name ............ 3 dk" (or a pulsing "Canlı" for live cards). */
@Composable
fun SourceLine(
    name: String,
    bitmap: ImageBitmap?,
    @DrawableRes res: Int?,
    accent: Color,
    meta: String,
    live: Boolean = false,
    onDark: Boolean = false,
    modifier: Modifier = Modifier,
    /** Shown in place of [meta] (an AI conversation's status, ...). */
    metaContent: (@Composable () -> Unit)? = null,
    /** At the far right, after the time (a card's icon buttons). */
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        AppGlyph(name, bitmap, res, accent)
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = if (onDark) Color.White else AndoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).weight(1f),
        )
        if (live) {
            LiveBadge(if (onDark) Color.White else AndoRed)
        } else if (metaContent != null) {
            metaContent()
        } else {
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = if (onDark) Color.White.copy(alpha = 0.75f) else AndoTextTertiary,
                maxLines = 1,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun LiveBadge(color: Color) {
    val pulse = rememberInfiniteTransition(label = "live")
    val alpha by pulse.animateFloat(1f, 0.25f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "liveAlpha")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color.copy(alpha = alpha)))
        Text("Canlı", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = color, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
fun Avatar(image: ImageBitmap?, name: String, accent: Color, size: Dp = 46.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(accent),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(bitmap = image, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        } else {
            Text(name.trim().take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.4f).sp)
        }
    }
}

@Composable
fun IconTile(icon: ImageVector, tint: Color, background: Color = tint.wash(0.14f), size: Dp = 46.dp, round: Boolean = false) {
    Box(
        modifier = Modifier.size(size).clip(if (round) CircleShape else RoundedCornerShape(size * 0.33f)).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun GradientTile(icon: ImageVector, accent: Color, size: Dp = 46.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.33f))
            .background(accent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun CardTitle(text: String, maxLines: Int = 1, color: Color = AndoTextPrimary, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall) {
    Text(text = text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
fun CardText(text: String, maxLines: Int = 2, color: Color = AndoTextSecondary, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
fun Pill(
    label: String,
    icon: ImageVector? = null,
    background: Color = AndoSoft,
    content: Color = AndoTextPrimary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = content, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RoundButton(icon: ImageVector, background: Color, tint: Color = Color.White, size: Dp = 46.dp, description: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)?) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(background).clickable(enabled = onClick != null) { onClick?.invoke() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

// ---- answering from the card: typed, quick chips, or press-and-hold dictation ----

/** Replies sent from cards during this session, so the bubble stays visible under the message. */
object SentLog {
    val byEntry = mutableStateMapOf<String, List<String>>()

    fun add(key: String, text: String) {
        byEntry[key] = byEntry[key].orEmpty() + text
    }

    /** Takes back the last copy of [text] (it turned out not to go). */
    fun remove(key: String, text: String) {
        val list = byEntry[key].orEmpty()
        val i = list.lastIndexOf(text)
        if (i >= 0) byEntry[key] = list.filterIndexed { index, _ -> index != i }
    }
}

/** What you sent from this card, as your own chat bubbles on the right, inside the same card. */
@Composable
fun SentBubbles(entryKey: String, accent: Color, label: String, earlier: List<String> = emptyList()) {
    val sent = (earlier + SentLog.byEntry[entryKey].orEmpty()).distinct()
    if (sent.isEmpty()) return
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, start = 48.dp),
    ) {
        sent.forEach { text ->
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = AndoTextPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp))
                    .background(accent.wash(0.16f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * Thin wrapper around the phone's own speech recogniser. Main thread only.
 *
 * Prefers the on-device recogniser (no round trip, words appear as they are said) and falls back
 * to the regular one when the phone has no on-device model for the language. Listens for Turkish
 * and English together where the recogniser can switch between them mid-sentence.
 */
/** Errors meaning the on-device recogniser cannot serve this language here. */
private val ON_DEVICE_UNSUPPORTED = setOf(
    SpeechRecognizer.ERROR_SERVER_DISCONNECTED, // 11
    12, // ERROR_LANGUAGE_NOT_SUPPORTED
    13, // ERROR_LANGUAGE_UNAVAILABLE
    14, // ERROR_CANNOT_CHECK_SUPPORT
)

private class Dictation(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onEnd: (String?) -> Unit,
    /** How loud the microphone hears it, 0..1, many times a second while listening. */
    private val onLevel: (Float) -> Unit = {},
) {
    /** Bumped by every start: a delayed finish from an earlier recording must not end this one. */
    private var session = 0
    private var recognizer: SpeechRecognizer? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Finished phrases so far; the recogniser ends a phrase at every pause. */
    private var committed = ""
    private var last = ""
    private var cancelled = false

    /** The mic is still held: a pause must not end the dictation, only the finger does. */
    private var holding = false
    private var restarts = 0

    /** On-device first; set to false for good once it turns out not to work here. */
    private var onDevice = android.os.Build.VERSION.SDK_INT >= 31 &&
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    private fun joined(tail: String): String = listOf(committed, tail).filter { it.isNotBlank() }.joinToString(" ")

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {
            if (holding && !cancelled) onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank() && !cancelled) {
                last = text
                onPartial(joined(text))
            }
        }

        override fun onResults(results: Bundle?) {
            if (cancelled) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            committed = joined(text?.takeIf { it.isNotBlank() } ?: last)
            last = ""
            if (holding) {
                restarts = 0
                listenAgain()
            } else {
                finish()
            }
        }

        override fun onError(error: Int) {
            if (cancelled) return
            // No on-device model for this language (or it is still downloading): use the regular one.
            if (onDevice && error in ON_DEVICE_UNSUPPORTED) {
                onDevice = false
                runCatching { recognizer?.destroy() }
                recognizer = null
                if (holding) {
                    runCatching { create(); listen() }.onFailure { holding = false; finish() }
                    return
                }
            }
            committed = joined(last)
            last = ""
            // Silence, "nothing heard" and "busy" are not reasons to stop while the mic is held.
            val recoverable = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT
            if (holding && recoverable && restarts++ < 40) {
                listenAgain()
            } else {
                holding = false
                finish()
            }
        }
    }

    private var ended = false

    private fun finish() {
        if (ended) return
        ended = true
        onLevel(0f)
        onEnd(joined(last).takeIf { it.isNotBlank() })
    }

    private fun listenAgain() {
        handler.postDelayed({
            if (holding && !cancelled) runCatching { listen() }
        }, 30)
    }

    private fun create() {
        recognizer = (
            if (onDevice && android.os.Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
            ).also { it.setRecognitionListener(listener) }
    }

    private fun listen() {
        val primary = Locale.getDefault().toLanguageTag()
        // Turkish and English both, whichever the phone is set to.
        val other = if (primary.startsWith("tr", ignoreCase = true)) "en-US" else "tr-TR"
        val both = arrayListOf(primary, other)
        recognizer?.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, primary)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                // Google's recogniser: a second language it may hear, and long-form dictation.
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf(other))
                putExtra("android.speech.extra.DICTATION_MODE", true)
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE)
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both)
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
                }
                // A hint only; many recognisers ignore it, hence the restart-on-pause above.
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 8000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8000L)
            },
        )
    }

    fun start(): Boolean = runCatching {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        committed = ""
        last = ""
        cancelled = false
        holding = true
        restarts = 0
        ended = false
        session++
        if (recognizer == null) create()
        listen()
        true
    }.getOrDefault(false)

    fun stop() {
        holding = false
        runCatching { recognizer?.stopListening() }
        // The final words usually land within a moment; past that, send what was already heard
        // rather than keep the finger's release waiting.
        // Always ends: what was heard goes out at the latest a moment after letting go.
        val mine = session
        handler.postDelayed({ if (mine == session && !holding && !cancelled) finish() }, if (joined(last).isNotBlank()) 350L else 1000L)
    }

    fun cancel() {
        holding = false
        cancelled = true
        onLevel(0f)
        runCatching { recognizer?.cancel() }
    }

    fun destroy() {
        runCatching { recognizer?.destroy() }
        recognizer = null
    }
}

@Composable
private fun Waveform(color: Color, level: Float) {
    // The bars follow the microphone: flat in silence, tall when you speak; the middle ones most.
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp)) {
        listOf(0.55f, 0.85f, 1f, 0.75f, 0.5f).forEachIndexed { index, weight ->
            val h by androidx.compose.animation.core.animateFloatAsState(
                4f + 18f * (level * weight).coerceIn(0f, 1f),
                tween(durationMillis = 90),
                label = "bar$index",
            )
            Box(Modifier.width(3.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/**
 * Reply field + mic. Hold the mic to dictate (live transcript in the field) and let go to send
 * it. Slide up while holding and the mic turns into an X: letting go there throws it away.
 */
@Composable
fun ReplyBar(entryKey: String, spec: ReplySpec, accent: Color, onRequestMic: () -> Unit) {
    val context = LocalContext.current
    var text by remember(entryKey) { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var cancelArmed by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(0f) }
    var hint by remember { mutableStateOf("") }
    /** Released, waiting for the last words before sending. */
    var sending by remember { mutableStateOf(false) }
    /** Bumped on every successful send; shows "Gönderildi" for a moment. */
    var sentAt by remember { mutableStateOf(0) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    val currentSpec by androidx.compose.runtime.rememberUpdatedState(spec)

    val sendScope = rememberCoroutineScope()

    fun send(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        // Sent (or tried): the keyboard goes away.
        keyboard?.hide()
        focusManager.clearFocus()
        // The message shows as sent at once (your bubble, "✓ Gönderildi", a buzz); the sending
        // itself, which can take a moment (opening the app underneath), runs right after. Only if
        // it fails is the bubble taken back and the text returned to the field.
        text = ""
        SentLog.add(entryKey, trimmed)
        hint = "✓ Gönderildi"
        sentAt++
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        sendScope.launch {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            if (!currentSpec.send(trimmed)) {
                SentLog.remove(entryKey, trimmed)
                if (text.isBlank()) text = trimmed
                hint = "Gönderilemedi"
            }
        }
    }

    val dictation = remember {
        Dictation(
            context = context,
            onPartial = { live = it },
            onLevel = { level = it },
            onEnd = { result ->
                recording = false
                sending = false
                if (result != null) {
                    // Letting go of the mic sends what was said (after anything already typed).
                    send(if (text.isBlank()) result else "$text $result")
                } else {
                    hint = "Bir şey duyamadım, tekrar dene"
                }
            },
        )
    }
    DisposableEffect(Unit) { onDispose { dictation.destroy() } }
    // Safety net: if the recogniser never reports back after release, leave the listening state.
    var releases by remember { mutableStateOf(0) }
    LaunchedEffect(releases) {
        if (releases > 0) {
            delay(2500)
            recording = false
            sending = false
        }
    }
    LaunchedEffect(sentAt) {
        if (sentAt > 0) {
            delay(2500)
            if (hint == "✓ Gönderildi") hint = ""
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (spec.chips.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 14.dp)) {
                items(spec.chips) { chip ->
                    Pill(chip, background = accent.wash(0.14f)) { text = chip }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    // One line normally; grows to show long dictation or a long draft in full.
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (recording && !sending) AndoRed.wash(0.1f) else AndoSoft)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (recording) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (sending) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Waveform(AndoRed, level)
                        }
                        Text(
                            text = when {
                                cancelArmed -> "Bırak: sil"
                                sending -> live.ifBlank { "…" }
                                live.isBlank() -> "Dinliyor…"
                                else -> live
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (cancelArmed) AndoRed else AndoTextPrimary,
                            // Wraps onto more lines; past three, pinned to its end so the word
                            // just spoken is always the one in view.
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .weight(1f)
                                .heightIn(max = 66.dp)
                                .verticalScroll(androidx.compose.foundation.rememberScrollState(), enabled = false, reverseScrolling = true),
                        )
                    }
                } else {
                    if (text.isEmpty()) {
                        Text(spec.placeholder, style = MaterialTheme.typography.bodyLarge, color = AndoTextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        maxLines = 3,
                        textStyle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = AndoTextPrimary),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send(text) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            val hasText = text.isNotBlank()
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .scale(if (recording && !sending) 1.25f else 1f)
                    .clip(CircleShape)
                    .background(if (recording && !sending) AndoRed else accent)
                    .pointerInput(hasText) {
                        if (hasText) {
                            detectTapGestures(onTap = { send(text) })
                        } else {
                            val cancelDistance = 70.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    hint = "Önce mikrofon iznini ver"
                                    onRequestMic()
                                    return@awaitEachGesture
                                }
                                live = ""
                                cancelArmed = false
                                hint = ""
                                if (!dictation.start()) {
                                    hint = "Bu telefonda konuşma tanıma bulunamadı"
                                    return@awaitEachGesture
                                }
                                recording = true
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    cancelArmed = change.position.y - down.position.y < -cancelDistance
                                    change.consume()
                                }
                                if (cancelArmed) {
                                    dictation.cancel()
                                    recording = false
                                    cancelArmed = false
                                    hint = ""
                                } else {
                                    // The transcript arrives in onEnd a moment after release and is sent there;
                                    // until then the field says so, so it never looks like it is still recording.
                                    sending = true
                                    dictation.stop()
                                    releases++
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        recording && cancelArmed -> Icons.Filled.Close
                        hasText -> Icons.Filled.ArrowUpward
                        else -> Icons.Filled.Mic
                    },
                    contentDescription = when {
                        recording && cancelArmed -> "Bırak: sil"
                        hasText -> "Gönder"
                        else -> "Basılı tut ve konuş, bırakınca gider"
                    },
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        if (hint.isNotEmpty()) {
            val done = hint.startsWith("✓")
            Text(
                hint,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (done) FontWeight.Bold else null,
                color = if (done) AndoGreen else AndoTextTertiary,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp),
            )
        }
    }
}

/**
 * Drag a card to the left to throw it away: past a third of its width (or with a quick fling)
 * it slides off and [onDismissed] runs; otherwise it springs back.
 */
@Composable
fun SwipeAway(onDismissed: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableStateOf(1) }
    val currentOnDismissed by androidx.compose.runtime.rememberUpdatedState(onDismissed)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .graphicsLayer {
                translationX = offset.value
                alpha = 1f - (kotlin.math.abs(offset.value) / width).coerceIn(0f, 1f) * 0.7f
            }
            .draggable(
                orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                state = androidx.compose.foundation.gestures.rememberDraggableState { delta ->
                    scope.launch { offset.snapTo((offset.value + delta).coerceAtMost(0f)) }
                },
                onDragStopped = { velocity ->
                    if (offset.value < -width / 5f || velocity < -1000f) {
                        offset.animateTo(-width.toFloat() * 1.1f, androidx.compose.animation.core.tween(180))
                        currentOnDismissed()
                    } else {
                        offset.animateTo(0f, androidx.compose.animation.core.spring())
                    }
                },
            ),
    ) {
        content()
    }
}

/** What a [HoldToTalkButton] is doing, shared with the [TalkPanel] that shows it. */
class TalkState {
    var recording by mutableStateOf(false)
    var sending by mutableStateOf(false)
    var cancelArmed by mutableStateOf(false)
    var live by mutableStateOf("")
    var level by mutableStateOf(0f)
    var note by mutableStateOf("")
    // Cancelled: the panel goes up in a puff of smoke instead of saying so.
    var poof by mutableStateOf(false)

    /** The panel has something to show (listening, sending, a short note after, or its puff). */
    val active: Boolean get() = recording || note.isNotEmpty() || poof
}

/**
 * What a [HoldToTalkButton] hears, in a card above the buttons: a large live waveform in the middle,
 * the words as they come under it, and a hint of what can be said until then.
 */
@Composable
fun TalkPanel(state: TalkState, label: String, modifier: Modifier = Modifier, listeningText: String? = null, hints: String? = null) {
    val done = !state.recording && state.note.startsWith("✓")
    // It rises into place and settles, instead of popping in.
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f)) }
    val accent by androidx.compose.animation.animateColorAsState(
        when { state.cancelArmed -> AndoRed; done -> AndoGreen; else -> AndoTextPrimary }, tween(220), label = "talkAccent",
    )
    val shape = RoundedCornerShape(30.dp)
    // Cancelled: the card swells a little, blurs and is gone, while puffs of smoke burst from its
    // edges and drift off; nothing is written.
    val puff = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(state.poof) {
        if (state.poof) {
            puff.snapTo(0f)
            puff.animateTo(1f, tween(460, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            state.poof = false
        } else {
            puff.snapTo(0f)
        }
    }
    val smoke = AndoTextSecondary
    Box(
        propagateMinConstraints = true,
        modifier = modifier.drawBehind {
            val p = puff.value
            if (p <= 0f) return@drawBehind
            val cx = size.width / 2f
            val cy = size.height / 2f
            val reach = 34.dp.toPx() * p
            val n = 18
            for (i in 0 until n) {
                // Spread round the card's edge, each puff a little out of step with the next.
                val a = (i / n.toFloat()) * 2f * Math.PI.toFloat() + (i % 3) * 0.21f
                val ex = kotlin.math.cos(a)
                val ey = kotlin.math.sin(a)
                val start = androidx.compose.ui.geometry.Offset(cx + ex * size.width * 0.46f, cy + ey * size.height * 0.46f)
                val wobble = 0.75f + 0.5f * ((i * 37) % 11) / 10f
                val at = start + androidx.compose.ui.geometry.Offset(ex, ey) * (reach * wobble)
                val r = (5.dp.toPx() + 13.dp.toPx() * p) * (0.7f + 0.3f * wobble)
                val fade = (if (p < 0.2f) p / 0.2f else (1f - p) / 0.8f).coerceIn(0f, 1f)
                drawCircle(smoke.copy(alpha = 0.32f * fade), r, at)
                // A fleck thrown further.
                drawCircle(smoke.copy(alpha = 0.5f * fade), 2.dp.toPx() * (1f - p * 0.5f), start + androidx.compose.ui.geometry.Offset(ex, ey) * (reach * 1.9f * wobble))
            }
        },
    ) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer {
                val v = appear.value
                val p = puff.value
                alpha = v.coerceIn(0f, 1f) * (1f - p * 1.5f).coerceIn(0f, 1f)
                translationY = (1f - v) * 18.dp.toPx()
                scaleX = (0.96f + 0.04f * v) * (1f + 0.1f * p)
                scaleY = (0.96f + 0.04f * v) * (1f + 0.1f * p)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (p > 0f) 0.5f else 1f)
                if (android.os.Build.VERSION.SDK_INT >= 31 && p > 0f) {
                    renderEffect = androidx.compose.ui.graphics.BlurEffect(18.dp.toPx() * p, 18.dp.toPx() * p)
                }
            }
            .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(AndoCard.copy(alpha = 0.97f))
            .border(1.dp, AndoTextPrimary.copy(alpha = 0.07f), shape)
            .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pulse = rememberInfiniteTransition(label = "talkDot").animateFloat(
                0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "talkDotA",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .graphicsLayer { alpha = if (state.recording && !state.sending) pulse.value else 0.5f }
                    .clip(CircleShape)
                    .background(if (state.cancelArmed) AndoRed else if (done) AndoGreen else AndoTextSecondary),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = AndoTextSecondary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        if (done) {
            Box(Modifier.height(72.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(AndoGreen.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Check, contentDescription = null, tint = AndoGreen, modifier = Modifier.size(24.dp)) }
            }
        } else {
            BigWaveform(state, accent, Modifier.fillMaxWidth().height(72.dp))
        }
        Spacer(Modifier.height(12.dp))
        val words = when {
            state.poof -> state.live.ifBlank { " " }
            state.cancelArmed -> "Bırak: sil"
            state.recording -> state.live
            else -> state.note.removePrefix("✓").trim()
        }
        if (words.isNotBlank() || state.poof) {
            Text(
                text = words,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                // Long dictation wraps; past three lines the newest words stay in view.
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 84.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState(), enabled = false, reverseScrolling = true),
            )
        } else {
            Text(
                text = listeningText ?: "Dinliyorum",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = AndoTextPrimary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            val sub = hints ?: "Bırakınca yeni $label sohbeti"
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = AndoTextTertiary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    }
}

/**
 * A wide, mirrored bar waveform that scrolls with the voice: each bar is a moment of [TalkState.level],
 * the newest in the middle, older ones drifting out to both sides and fading. Quiet, it breathes;
 * while sending, a soft wave runs across it. Only the drawing repaints, never the layout.
 */
@Composable
private fun BigWaveform(state: TalkState, color: Color, modifier: Modifier = Modifier) {
    val half = 18
    val samples = remember { FloatArray(half) }
    var frame by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val stateNow = androidx.compose.runtime.rememberUpdatedState(state)
    LaunchedEffect(Unit) {
        var smooth = 0f
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val s = stateNow.value
                val target = if (s.recording && !s.sending) s.level.coerceIn(0f, 1f) else 0f
                // Rises fast with the voice, falls gently.
                smooth += (target - smooth) * (if (target > smooth) 0.45f else 0.12f)
                if (now - last > 55_000_000L) {
                    last = now
                    for (i in half - 1 downTo 1) samples[i] = samples[i - 1]
                    samples[0] = smooth
                }
                frame = now
            }
        }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val t = frame / 1_000_000_000f
        val n = half * 2 - 1
        val gap = 4.dp.toPx()
        val barW = ((size.width - gap * (n - 1)) / n).coerceIn(2.dp.toPx(), 5.dp.toPx())
        val total = barW * n + gap * (n - 1)
        val x0 = (size.width - total) / 2f
        val mid = size.height / 2f
        val minH = barW
        val s = state
        for (k in 0 until n) {
            val d = kotlin.math.abs(k - (half - 1))
            val edge = 1f - d.toFloat() / half
            val voice = samples[d]
            val idle = 0.07f + 0.05f * kotlin.math.sin(t * 2.4f + d * 0.55f)
            val wave = if (s.sending) 0.16f + 0.14f * kotlin.math.sin(t * 6f - d * 0.6f) else 0f
            val amp = maxOf(voice * (0.55f + 0.45f * edge), idle * edge, wave * edge)
            val h = (minH + (size.height - minH) * amp.coerceIn(0f, 1f))
            val x = x0 + k * (barW + gap)
            drawRoundRect(
                color = color.copy(alpha = 0.25f + 0.75f * edge * edge),
                topLeft = androidx.compose.ui.geometry.Offset(x, mid - h / 2f),
                size = androidx.compose.ui.geometry.Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f),
            )
        }
    }
}

/**
 * A round button that does two things: a tap is [onTap]; held, it listens, and letting go sends
 * what was said to [onSpoken] (slide up before letting go to throw it away). What it hears is in
 * [state], for a [TalkPanel] to show.
 */
@Composable
fun HoldToTalkButton(
    state: TalkState,
    onTap: () -> Unit,
    onRequestMic: () -> Unit,
    /** Gets what was said; returns what was done with it ("Haritada: …"), or null for "Gönderildi". */
    onSpoken: (String) -> String?,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 50.dp,
    /** At rest the button is glass ([liquidGlass]) instead of a plain card. */
    glass: Boolean = false,
    /** Drawn as clear liquid glass ([drawClearGlass]) with its own ring-and-dot mark; [content] is then unused at rest. */
    crystal: Boolean = false,
    /** What lies behind, for the glass to bend (see [Backdrop]). */
    backdrop: Backdrop? = null,
    /** With [crystal]: no ring-and-dot; [content] sits inside the glass, which makes a rim around it. */
    crystalIcon: Boolean = false,
    /** Not crystal: this frame at rest (the top row's, see [barFrame]) instead of a plain card. */
    frame: Modifier? = null,
    content: @Composable () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val listening = state.recording && !state.sending
    // Liquid: it swells under the finger, breathes with the voice, and settles back with a soft wobble.
    val jelly = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.5f, stiffness = 380f)
    val voiceNow = state.level
    // Animated values are read only while drawing, so they repaint the button without recomposing it.
    // Under the finger it gives a little (0.95), grows as the hold fills, then swells while listening.
    val crystalScale = androidx.compose.animation.core.animateFloatAsState(
        when { listening -> 1.12f + 0.05f * voiceNow; pressed -> 0.95f; else -> 1f }, jelly, label = "crystalScale",
    )
    val motion = remember { GlassMotion() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val cancelAnim = androidx.compose.animation.core.animateFloatAsState(
        if (state.cancelArmed) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), label = "cancel",
    )
    val lensLayer = if (crystal) androidx.compose.ui.graphics.rememberGraphicsLayer() else null
    val lens = remember { if (crystal) Lens.create() else null }
    val selfOrigin = remember { arrayOf(androidx.compose.ui.geometry.Offset.Zero) }
    val press = androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f, tween(140), label = "press")
    val listen = androidx.compose.animation.core.animateFloatAsState(if (listening) 1f else 0f, tween(260), label = "listen")
    val voice = androidx.compose.animation.core.animateFloatAsState(state.level, androidx.compose.animation.core.spring(stiffness = 300f), label = "voice")
    val tilt = if (crystal) rememberTilt() else NO_TILT
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val currentOnSpoken by androidx.compose.runtime.rememberUpdatedState(onSpoken)
    val currentOnTap by androidx.compose.runtime.rememberUpdatedState(onTap)
    val dictation = remember {
        Dictation(
            context = context,
            onPartial = { state.live = it },
            onLevel = { state.level = it },
            onEnd = { result ->
                state.recording = false
                state.sending = false
                if (!result.isNullOrBlank()) {
                    state.note = "✓ " + (currentOnSpoken(result) ?: "Gönderildi")
                } else {
                    state.note = "Bir şey duyamadım"
                }
            },
        )
    }
    DisposableEffect(Unit) { onDispose { dictation.destroy() } }
    var releases by remember { mutableStateOf(0) }
    LaunchedEffect(releases) {
        if (releases > 0) {
            delay(2500)
            state.recording = false
            state.sending = false
        }
    }
    LaunchedEffect(state.note) {
        if (state.note.isNotEmpty()) {
            delay(2000)
            state.note = ""
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .then(if (crystal) Modifier.onGloballyPositioned { selfOrigin[0] = it.positionInRoot() } else Modifier)
            .then(
                if (crystal) {
                    Modifier.graphicsLayer {
                        val s = crystalScale.value * (1f + 0.12f * motion.hold.value * (1f - listen.value))
                        scaleX = s
                        scaleY = s
                        translationY = motion.lift.value
                    }
                } else {
                    Modifier.scale(if (state.recording && !state.sending) 1.2f else if (pressed) 0.9f else 1f)
                },
            )
            .then(
                if (crystal) {
                    val dark = com.ando.launcher.ui.theme.AndoPalette.dark
                    Modifier.drawBehind {
                        drawClearGlass(
                            backdrop = backdrop, lensLayer = lensLayer, lens = lens, selfOrigin = selfOrigin[0],
                            tilt = tilt(), press = press.value, listen = listen.value, level = voice.value, cancel = state.cancelArmed,
                            mark = !crystalIcon, dark = dark, markColor = AndoTextPrimary,
                            hold = motion.hold.value, ripple = motion.ripple.value, touch = motion.touch.value, cancelAnim = cancelAnim.value,
                        )
                    }
                } else if (frame != null && !(state.recording && !state.sending)) {
                    frame
                } else if (glass && !(state.recording && !state.sending)) {
                    liquidGlass(CircleShape)
                } else {
                    Modifier
                        .shadow(10.dp, CircleShape)
                        .clip(CircleShape)
                        .background(if (state.recording && !state.sending) AndoRed else AndoCard)
                },
            )
            .pointerInput(Unit) {
                val cancelDistance = 70.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pressed = true
                    val holdMillis = viewConfiguration.longPressTimeoutMillis
                    if (crystal) {
                        motion.touch.value = down.position
                        view.buzz(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        // The rim fills while the finger stays: let go before it closes and it is a tap.
                        scope.launch {
                            motion.hold.snapTo(0f)
                            motion.hold.animateTo(1f, tween(holdMillis.toInt(), easing = androidx.compose.animation.core.LinearEasing))
                        }
                    }
                    try {
                    // Let go quickly: a plain tap.
                    var released = false
                    val held = withTimeoutOrNull(holdMillis) {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                released = change != null
                                break
                            }
                            motion.touch.value = change.position
                        }
                    } == null
                    if (!held) {
                        if (crystal) {
                            scope.launch { motion.hold.animateTo(0f, tween(160)) }
                            if (released) {
                                view.buzz(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                scope.launch { motion.pulse() }
                            }
                        }
                        if (released && !crystal) view.buzz(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        if (released) currentOnTap()
                        return@awaitEachGesture
                    }
                    if (crystal) scope.launch { motion.hold.animateTo(0f, tween(320)) }
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        state.note = "Önce mikrofon iznini ver"
                        onRequestMic()
                        return@awaitEachGesture
                    }
                    state.live = ""
                    state.note = ""
                    state.poof = false
                    state.cancelArmed = false
                    if (!dictation.start()) {
                        state.note = "Bu telefonda konuşma tanıma bulunamadı"
                        return@awaitEachGesture
                    }
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    state.recording = true
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dy = change.position.y - down.position.y
                        val armed = dy < -cancelDistance
                        // Crossing the line (either way) is felt.
                        if (armed != state.cancelArmed) view.buzz(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        state.cancelArmed = armed
                        if (crystal) {
                            // It follows the finger up like rubber, and barely down.
                            val lift = if (dy < 0) -(cancelDistance * 0.55f) * (1f - kotlin.math.exp(dy / cancelDistance)) else (dy * 0.08f).coerceAtMost(10f)
                            motion.touch.value = change.position
                            scope.launch { motion.lift.snapTo(lift) }
                        }
                        change.consume()
                    }
                    if (crystal) scope.launch { motion.lift.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 420f)) }
                    if (state.cancelArmed) {
                        view.buzz(if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.REJECT else android.view.HapticFeedbackConstants.LONG_PRESS)
                        dictation.cancel()
                        state.recording = false
                        state.cancelArmed = false
                        state.note = ""
                        state.poof = true
                    } else {
                        state.sending = true
                        dictation.stop()
                        releases++
                        if (crystal) {
                            view.buzz(if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.CONFIRM else android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            scope.launch { motion.pulse() }
                        }
                    }
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (state.recording && !state.sending && !crystal) {
            Icon(if (state.cancelArmed) Icons.Filled.Close else Icons.Filled.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        } else if (!crystal) {
            content()
        } else if (crystalIcon) {
            // The icon inside the glass; while listening it fades back so the glass and its rings lead.
            Box(
                Modifier
                    .size(size * 0.7f)
                    .graphicsLayer { alpha = 1f - 0.55f * listen.value }
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) { content() }
        }
    }
}

/**
 * Liquid glass: a see-through, lightly frosted surface with a bright rim along its top edge and a
 * gloss across its upper half, so the cards behind it show through.
 */
fun liquidGlass(shape: androidx.compose.ui.graphics.Shape, elevation: androidx.compose.ui.unit.Dp = 18.dp): Modifier {
    val dark = com.ando.launcher.ui.theme.AndoPalette.dark
    val base = if (dark) Color(0xFF2A2A30) else Color.White
    return Modifier
        .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
        .clip(shape)
        .background(base.copy(alpha = if (dark) 0.55f else 0.62f))
        .background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.22f else 0.55f),
                0.5f to Color.White.copy(alpha = if (dark) 0.05f else 0.12f),
                1f to Color.White.copy(alpha = 0f),
            ),
        )
        .border(
            1.dp,
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.45f else 0.95f),
                    Color.White.copy(alpha = if (dark) 0.08f else 0.25f),
                    Color.White.copy(alpha = if (dark) 0.18f else 0.5f),
                ),
            ),
            shape,
        )
}

/** Inside a card: makes the card go "puff" (see [PoofAway]). */
val LocalPoof = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Lets a card vanish in a quiet puff: it lifts a hair, shrinks a touch, softens into a blur and
 * fades, in about a third of a second; then [onGone] takes it out of the feed and the cards below
 * glide up. Started from inside the card through [LocalPoof].
 */
@Composable
fun PoofAway(onGone: () -> Unit, content: @Composable () -> Unit) {
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val currentOnGone by androidx.compose.runtime.rememberUpdatedState(onGone)
    var going by remember { mutableStateOf(false) }
    val poof: () -> Unit = {
        if (!going) {
            going = true
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            scope.launch {
                progress.animateTo(1f, tween(340, easing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
                currentOnGone()
            }
        }
    }
    Box(
        Modifier.graphicsLayer {
            val v = progress.value
            if (v > 0f) {
                alpha = (1f - v) * (1f - v)
                val s = 1f - 0.035f * v
                scaleX = s
                scaleY = s
                translationY = -5.dp.toPx() * v
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    val blur = 14.dp.toPx() * v
                    renderEffect = androidx.compose.ui.graphics.BlurEffect(blur, blur, androidx.compose.ui.graphics.TileMode.Decal)
                }
            }
        },
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPoof provides poof) { content() }
    }
}

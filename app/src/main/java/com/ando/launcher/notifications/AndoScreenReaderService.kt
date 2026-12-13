package com.ando.launcher.notifications

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads the conversation on screen while Claude, ChatGPT or Gemini is open (the manifest limits
 * it to those packages) and keeps its title, last question, last answer and whether a reply is
 * still being written in [AiChatStore]. It never clicks, types or sends anything anywhere.
 *
 * None of these apps publish their layout, so the screen is read by position: the short text in
 * the top bar is the title, text bubbles pushed to the right are the user's, full-width text is
 * the assistant's, and a "stop" button means a reply is being written.
 */
class AndoScreenReaderService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pending = false

    private class Piece(val text: String, val bounds: Rect, val heading: Boolean)

    private class Scan {
        val pieces = ArrayList<Piece>()
        var composerTop = Int.MAX_VALUE
        var hasComposer = false
        var draft = ""
        var generating = false
        var artifacts = false
        var visited = 0
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (packageName !in AI_PACKAGES || pending) return
        // Replies stream in as hundreds of content changes; one read per burst is enough.
        pending = true
        handler.postDelayed({
            pending = false
            runCatching { capture() }
        }, 700)
    }

    override fun onInterrupt() = Unit

    private fun capture() {
        val root = rootInActiveWindow ?: return
        val packageName = root.packageName?.toString() ?: return
        if (packageName !in AI_PACKAGES) return
        val screen = Rect()
        root.getBoundsInScreen(screen)
        val height = screen.height()
        val width = screen.width()
        if (height <= 0 || width <= 0) return

        val scan = Scan()
        walk(root, scan, 0)
        // No message box means this is a menu, the chat list or settings, not a conversation.
        if (!scan.hasComposer) return

        val topBarEnd = screen.top + (height * 0.15f).toInt()
        val bodyEnd = minOf(scan.composerTop, screen.top + (height * 0.92f).toInt())
        val appName = APP_NAMES[packageName].orEmpty()

        val titlePiece = scan.pieces
            .filter { it.bounds.centerY() < topBarEnd && it.text.length in 2..90 }
            .filterNot { it.text.equals(appName, ignoreCase = true) || MODEL_NAME.containsMatchIn(it.text) || isUiLabel(it.text) }
            .maxWithOrNull(compareBy<Piece> { it.heading }.thenBy { it.text.length })

        val body = scan.pieces
            .filter { it.bounds.centerY() in topBarEnd until bodyEnd }
            .sortedBy { it.bounds.top }
        val rightEdge = screen.left + (width * 0.18f).toInt()
        val lastPrompt = body.lastOrNull { it.bounds.left > rightEdge && it.text.length >= 4 }?.text.orEmpty()
        val lastAnswer = body.lastOrNull { it.bounds.left <= rightEdge && it.text.length >= 20 }?.text.orEmpty()
        if (lastPrompt.isBlank() && lastAnswer.isBlank()) return

        val title = titlePiece?.text ?: firstWords(lastPrompt.ifBlank { lastAnswer }, 6)
        AiChatStore.record(
            applicationContext,
            packageName,
            AiChatSnapshot(
                title = title,
                titleDerived = titlePiece == null,
                lastPrompt = lastPrompt.take(400),
                lastAnswer = lastAnswer.take(600),
                generating = scan.generating,
                draft = scan.draft.take(200),
                updatedMillis = System.currentTimeMillis(),
                hasArtifacts = scan.artifacts,
            ),
        )
    }

    private fun walk(node: AccessibilityNodeInfo, scan: Scan, depth: Int) {
        if (depth > 70 || scan.visited++ > 2500 || !node.isVisibleToUser) return
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        if (node.isEditable) {
            scan.hasComposer = true
            scan.composerTop = minOf(scan.composerTop, bounds.top)
            val hint = Build.VERSION.SDK_INT >= 26 && node.isShowingHintText
            if (text.isNotBlank() && !hint) scan.draft = text
        } else {
            val label = text.ifBlank { description }
            if (ARTIFACTS_LABEL.matches(label)) scan.artifacts = true
            if (node.isClickable && label.length in 3..40 && STOP_BUTTON.containsMatchIn(label)) scan.generating = true
            // Long descriptions are how some Compose screens expose a message; short ones are button names.
            val content = if (text.isNotBlank()) text else description.takeIf { it.length >= 20 && !node.isClickable }.orEmpty()
            if (content.isNotBlank()) {
                val heading = Build.VERSION.SDK_INT >= 28 && node.isHeading
                scan.pieces += Piece(content, bounds, heading)
            }
        }
        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            walk(child, scan, depth + 1)
        }
    }

    private fun firstWords(text: String, count: Int): String {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.take(count).joinToString(" ") + if (words.size > count) "…" else ""
    }

    companion object {
        /** Buttons that sit in the top bar next to (or instead of) the conversation title. */
        val ARTIFACTS_LABEL = Regex("(?i)(yapıtlar|yapıt|artifacts|artifact|artefaktlar)")
        val UI_LABELS = setOf(
            "yapıtlar", "yapıt", "artifacts", "artifact", "paylaş", "share", "yeni sohbet", "new chat", "sohbetler", "chats",
            "menü", "menu", "geri", "back", "ara", "search", "ayarlar", "settings", "projeler", "projects", "daha fazla", "more",
            "geçici sohbet", "temporary chat", "yükselt", "upgrade", "oturum aç", "sign in",
        )

        fun isUiLabel(text: String): Boolean = text.trim().lowercase(java.util.Locale("tr")) in UI_LABELS

        val APP_NAMES = mapOf(
            "com.anthropic.claude" to "Claude",
            "com.openai.chatgpt" to "ChatGPT",
            "com.google.android.apps.bard" to "Gemini",
        )
        val AI_PACKAGES = APP_NAMES.keys

        /** The top bar often holds a model picker ("Sonnet 4.5", "ChatGPT 5", "2.5 Flash") instead of a title. */
        val MODEL_NAME = Regex("(?i)^(chatgpt|gpt|claude|gemini|sonnet|opus|haiku|fable|mythos|flash|o\\d)\\b|\\b(flash|sonnet|opus|haiku|thinking|pro)\\s*$")
        val STOP_BUTTON = Regex("(?i)\\b(stop|durdur|durdurun|iptal et)")
    }
}

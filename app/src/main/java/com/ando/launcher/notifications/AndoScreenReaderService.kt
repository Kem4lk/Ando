package com.ando.launcher.notifications

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads the conversation on screen while Claude, ChatGPT or Gemini is open (the manifest limits
 * it to those packages) and keeps its title, last question, last answer and whether a reply is
 * still being written in [AiChatStore]. When you answer from an AI card it also opens that
 * conversation, types your message and sends it (see [sendInConversation]); nothing else.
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
        /** "1 tanesi hâlâ çalışıyor" / "2 still running": background tasks of this chat. */
        var runningTasks = 0
        var artifacts = false
        var visited = 0
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Any window coming or going: the status bar may have just appeared.
        if (event != null && (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED || event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)) {
            statusBarMask?.poke()
            lockTrigger?.onEvent(event)
            dock?.poke()
            shadeGuard?.update()
            PipWatch.update(this)
            headsUpGuard?.check()
        }
        val packageName = event?.packageName?.toString() ?: return
        if (packageName in AI_PACKAGES) lastAiEvent = System.currentTimeMillis() to packageName
        if ((packageName !in AI_PACKAGES && packageName !in CHAT_PACKAGES && packageName !in BROWSER_PACKAGES && packageName !in PAGE_PACKAGES) || pending) return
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
        if (root.packageName?.toString() in CHAT_PACKAGES) {
            captureSent(root)
            return
        }
        if (root.packageName?.toString() in BROWSER_PACKAGES) {
            capturePage(root)
            return
        }
        if (root.packageName?.toString() in PAGE_PACKAGES) {
            captureAppPage(root)
            return
        }
        val seen = read(root) ?: return
        AiChatStore.record(applicationContext, root.packageName.toString(), seen)
    }

    /** The conversation on screen, or null when this is not a conversation screen. */
    private fun read(root: AccessibilityNodeInfo): AiChatSnapshot? {
        val packageName = root.packageName?.toString() ?: return null
        if (packageName !in AI_PACKAGES) return null
        val screen = Rect()
        root.getBoundsInScreen(screen)
        val height = screen.height()
        val width = screen.width()
        if (height <= 0 || width <= 0) return null

        val scan = Scan()
        walk(root, scan, 0)
        // For Ayarlar's diagnostics: what this look found, with the start of each piece of text.
        fun note(result: String) {
            val sample = scan.pieces.take(14).joinToString(" ; ") { p ->
                "“" + p.text.take(22).replace('\n', ' ') + "” " + p.bounds.left + "," + p.bounds.top + "-" + p.bounds.right + "," + p.bounds.bottom + if (p.heading) " H" else ""
            }
            lastScan = System.currentTimeMillis() to
                "$packageName · ekran ${width}x$height · düğüm ${scan.visited} · parça ${scan.pieces.size} · yazı kutusu ${scan.hasComposer} · $result\n    $sample"
        }
        // No message box means this is a menu, the chat list or settings, not a conversation.
        if (!scan.hasComposer) {
            note("yazı kutusu yok: sohbet sayılmadı")
            return null
        }

        val topBarEnd = screen.top + (height * 0.15f).toInt()
        val bodyEnd = minOf(scan.composerTop, screen.top + (height * 0.92f).toInt())
        val appName = APP_NAMES[packageName].orEmpty()

        val titlePiece = scan.pieces
            .filter { it.bounds.centerY() < topBarEnd && it.text.length in 2..90 }
            .filterNot { it.text.equals(appName, ignoreCase = true) || MODEL_NAME.containsMatchIn(it.text) || isUiLabel(it.text) }
            .maxWithOrNull(compareBy<Piece> { it.heading }.thenBy { it.text.length })

        val body = scan.pieces
            .filter { it.bounds.centerY() in topBarEnd until bodyEnd }
            // Buttons ("Yapıtlar", "Paylaş", ...) are not messages.
            .filterNot { isUiLabel(it.text) }
            .sortedBy { it.bounds.top }
        val rightEdge = screen.left + (width * 0.18f).toInt()
        val lastPrompt = body.lastOrNull { it.bounds.left > rightEdge && it.text.length >= 4 }?.text.orEmpty()
        val lastAnswer = body.lastOrNull { it.bounds.left <= rightEdge && it.text.length >= 20 }?.text.orEmpty()
        if (lastPrompt.isBlank() && lastAnswer.isBlank()) {
            note("mesaj bulunamadı (gövdede ${body.size} parça)")
            return null
        }

        val title = titlePiece?.text ?: firstWords(lastPrompt.ifBlank { lastAnswer }, 6)
        note("okundu: başlık “${title.take(30)}” (bulundu ${titlePiece != null}) · soru ${lastPrompt.length} · cevap ${lastAnswer.length} · yazıyor ${scan.generating} · görev ${scan.runningTasks}")
        return AiChatSnapshot(
                title = title,
                titleDerived = titlePiece == null,
                lastPrompt = lastPrompt.take(400),
                lastAnswer = lastAnswer.take(600),
                generating = scan.generating,
                runningTasks = scan.runningTasks,
                draft = scan.draft.take(200),
                updatedMillis = System.currentTimeMillis(),
                hasArtifacts = scan.artifacts,
        )
    }

    // ---- answering inside an existing conversation ----

    /** Keeps the status bar out of sight in every app while this is the home app. */
    private var statusBarMask: StatusBarMask? = null
    /** Brings Agentic Launcher's lock screen up as the screen goes off. */
    private var lockTrigger: com.ando.launcher.lock.LockOverlay? = null
    /** The bottom dock over other apps (Ayarlar → Alt dock). */
    private var dock: com.ando.launcher.ui.DockOverlay? = null
    /** Keeps the phone's own notification shade from being pulled down. */
    private var shadeGuard: ShadeGuard? = null
    /** Puts away the phone's pop-up notifications while home is on screen. */
    private var headsUpGuard: HeadsUpGuard? = null

    override fun onServiceConnected() {
        com.ando.launcher.data.Privacy.load(applicationContext)
        com.ando.launcher.data.StatusBarPref.load(applicationContext)
        super.onServiceConnected()
        instance = this
        com.ando.launcher.ui.theme.ThemeStore.load(applicationContext)
        statusBarMask = StatusBarMask(this).also { it.start() }
        lockTrigger = com.ando.launcher.lock.LockOverlay(this).also { it.start() }
        dock = com.ando.launcher.ui.DockOverlay(this).also { it.start() }
        shadeGuard = ShadeGuard(this).also { it.update() }
        headsUpGuard = HeadsUpGuard(this)
    }

    override fun onDestroy() {
        statusBarMask?.stop()
        statusBarMask = null
        lockTrigger?.stop()
        dock?.stop()
        dock = null
        shadeGuard?.hide()
        shadeGuard = null
        headsUpGuard = null
        lockTrigger = null
        hideCover()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** [text] null: only open the conversation. */
    private class SendRequest(val packageName: String, val title: String, val text: String?, val newChat: Boolean = false) {
        /** New chat: the app was opened on an empty new chat (by sharing the text to it). */
        var newChatReady = false
        val startedAt = System.currentTimeMillis()
        var lastAction = 0L
        var textSet = false
        /** When the text went in (0: not yet): a send button that is not named is looked for only after a while. */
        var textSetAt = 0L
        var scrolls = 0
        /** When the chat list was opened (0: not yet). Once open it is scrolled, not toggled shut again. */
        var menuOpenedAt = 0L
        var showAllTapped = false
    }

    private var request: SendRequest? = null

    private fun begin(req: SendRequest) {
        request = req
        handler.removeCallbacks(sendTick)
        handler.postDelayed(sendTick, 600)
    }

    private val sendTick = object : Runnable {
        override fun run() {
            val req = request ?: return
            val done = runCatching { step(req) }.getOrDefault(false)
            if (done) {
                request = null
            } else if (System.currentTimeMillis() - req.startedAt > SEND_TIMEOUT_MS) {
                request = null
                fail(req)
            } else {
                handler.postDelayed(this, 450)
            }
        }
    }

    /** One look at the screen and at most one action. True when the message has been sent. */
    private fun step(req: SendRequest): Boolean {
        val root = targetRoot(req.packageName) ?: return false
        val now = System.currentTimeMillis()
        if (now - req.lastAction < 900) return false
        val nodes = flatten(root)
        val composer = nodes.firstOrNull { it.isEditable && it.isVisibleToUser }
        if (req.newChat) return stepNewChat(req, nodes, composer, now)
        val here = read(root)

        if (composer != null && here != null && sameTitle(here.title, req.title)) {
            if (req.text == null) return true
            if (!req.textSet) {
                composer.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, req.text) }
                req.textSet = composer.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                if (req.textSet) req.textSetAt = now
                req.lastAction = now
                return false
            }
            val send = sendButton(nodes, composer, patient = now - req.textSetAt > 2500) ?: return false
            send.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            // Sent: back to the home screen under the cover, then the cover goes, as if the app
            // had never been opened.
            handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 900)
            handler.postDelayed({ hideCover() }, 1700)
            return true
        }

        // Not in the right conversation yet: tap it if it is listed, else open the list.
        val target = nodes.firstOrNull { node ->
            !node.isEditable && node.isVisibleToUser && sameTitle(labelOf(node), req.title) &&
                (here == null || !sameTitle(here.title, labelOf(node)))
        }?.let { clickable(it) }
        if (target != null) {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            req.lastAction = now
            req.textSet = false
            req.menuOpenedAt = 0L
            return false
        }
        val screen = Rect().also { root.getBoundsInScreen(it) }
        // The list is open: look further down it (it used to be closed again by a second tap on
        // the menu, so only chats on its first screen were ever found).
        if (req.menuOpenedAt != 0L) {
            // Some apps list only recent chats until "Tümünü gör" is tapped.
            if (!req.showAllTapped) {
                val all = nodes.firstOrNull { it.isVisibleToUser && SHOW_ALL.containsMatchIn(labelOf(it)) }?.let { clickable(it) }
                if (all != null) {
                    all.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    req.showAllTapped = true
                    req.lastAction = now
                    return false
                }
            }
            if (req.scrolls < 25) {
                val list = nodes
                    .filter { it.isScrollable && it.isVisibleToUser }
                    // The chat list (in a side panel, or full screen) rather than the open conversation.
                    .sortedWith(compareBy<AccessibilityNodeInfo> { n -> Rect().also { n.getBoundsInScreen(it) }.left }.thenBy { n -> Rect().also { n.getBoundsInScreen(it) }.width() })
                    .firstOrNull()
                if (list != null && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                    req.scrolls++
                    req.lastAction = now
                    return false
                }
            }
            return false
        }
        if (composer != null) {
            // The chat list sits behind the menu button: found by its name, or else as the
            // unnamed button in the top-left corner (the usual place of the "≡" icon).
            val menu = nodes.firstOrNull { it.isVisibleToUser && MENU_BUTTON.containsMatchIn(labelOf(it)) }?.let { clickable(it) }
                ?: nodes.filter { n ->
                    n.isVisibleToUser && n.isClickable && !n.isEditable && !BACK_BUTTON.containsMatchIn(labelOf(n))
                }.filter { n ->
                    val r = Rect().also { n.getBoundsInScreen(it) }
                    r.centerX() < screen.left + screen.width() * 0.2f && r.centerY() < screen.top + screen.height() * 0.12f &&
                        r.width() < screen.width() / 4
                }.minByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.left }
            if (menu != null) {
                menu.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                req.lastAction = now
                req.menuOpenedAt = now
            }
            return false
        }
        // The list is open but the chat is further down.
        if (req.scrolls < 8) {
            val list = nodes.firstOrNull { it.isScrollable && it.isVisibleToUser }
            if (list != null && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                req.scrolls++
                req.lastAction = now
            }
        }
        return false
    }

    /** A message to a new chat: get onto a new chat, put the text in, tap send, and stay there to watch the answer. */
    private fun stepNewChat(req: SendRequest, nodes: List<AccessibilityNodeInfo>, composer: AccessibilityNodeInfo?, now: Long): Boolean {
        val text = req.text ?: return true
        if (!req.newChatReady) {
            val button = nodes.firstOrNull { it.isVisibleToUser && NEW_CHAT_BUTTON.containsMatchIn(labelOf(it)) }?.let { clickable(it) }
            if (button != null) {
                button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                req.lastAction = now
                req.newChatReady = true
                return false
            }
            // No such button in sight: most apps open on a new chat anyway.
            if (now - req.startedAt > 3500) req.newChatReady = true
            return false
        }
        composer ?: return false
        if (!req.textSet) {
            val current = composer.text?.toString().orEmpty()
            if (current.contains(text.take(24))) {
                req.textSet = true
            } else {
                composer.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
                req.textSet = composer.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
            if (req.textSet) req.textSetAt = now
            req.lastAction = now
            return false
        }
        val send = sendButton(nodes, composer, patient = now - req.textSetAt > 2500) ?: return false
        send.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return true
    }

    /**
     * The send button beside [composer]: the one that says so. Apps do not always name theirs, so
     * once [patient] (the text has been in for a while and no such button showed) it is the one
     * whose id says so, else the right-most small button on the composer's level that is not
     * named for something else (speaking, attaching, choosing a model...).
     */
    private fun sendButton(nodes: List<AccessibilityNodeInfo>, composer: AccessibilityNodeInfo, patient: Boolean): AccessibilityNodeInfo? {
        fun bounds(node: AccessibilityNodeInfo) = Rect().also { node.getBoundsInScreen(it) }
        val box = bounds(composer)
        val near = nodes.filter { it.isVisibleToUser && it.isEnabled && !it.isEditable && bounds(it).centerY() >= box.top - 250 }
        near.filter { SEND_BUTTON.containsMatchIn(labelOf(it)) }.maxByOrNull { bounds(it).right }?.let { clickable(it) }?.let { return it }
        if (!patient) return null
        near.filter { SEND_ID.containsMatchIn(it.viewIdResourceName.orEmpty()) }.maxByOrNull { bounds(it).right }?.let { clickable(it) }?.let { return it }
        val width = resources.displayMetrics.widthPixels
        return near
            .filter { it.isClickable && !NOT_SEND.containsMatchIn(labelOf(it) + " " + it.viewIdResourceName.orEmpty()) }
            .filter { node ->
                val b = bounds(node)
                b.centerY() <= box.bottom + 260 && b.centerX() > width * 0.6f && b.width() in 1..(width / 4) && b.height() in 1..(width / 4)
            }
            .maxWithOrNull(compareBy<AccessibilityNodeInfo> { bounds(it).right }.thenBy { bounds(it).bottom })
    }

    private fun fail(req: SendRequest) {
        if (req.text == null) return // the app is open anyway; just not on that conversation
        hideCover()
        runCatching {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Ando", req.text))
        }
        android.widget.Toast.makeText(
            applicationContext,
            "Sohbet bulunamadı, mesaj gönderilmedi. Metin panoya kopyalandı.",
            android.widget.Toast.LENGTH_LONG,
        ).show()
    }

    // ---- Chrome: the page in the open tab (its address bar and title) ----

    private fun capturePage(root: AccessibilityNodeInfo) {
        val pkg = root.packageName?.toString() ?: return
        val bar = root.findAccessibilityNodeInfosByViewId("$pkg:id/url_bar").firstOrNull() ?: return
        // Being typed in: that is a search in progress, not a page.
        if (bar.isFocused) return
        val address = bar.text?.toString()?.trim().orEmpty()
        if (address.isEmpty() || ' ' in address || '.' !in address) return
        var title = ""
        var incognito = false
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited++ < 500) {
            val node = queue.removeFirst()
            val viewId = node.viewIdResourceName.orEmpty()
            val label = node.contentDescription?.toString().orEmpty()
            if ("incognito" in viewId.lowercase() || label.contains("gizli", ignoreCase = true) || label.contains("incognito", ignoreCase = true)) {
                incognito = true
                break
            }
            if (node.className?.toString() == "android.webkit.WebView") {
                // The page itself: its name is the title; what is inside it is never read.
                if (title.isEmpty()) title = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
                continue
            }
            for (i in 0 until node.childCount) runCatching { node.getChild(i) }.getOrNull()?.let { queue.add(it) }
        }
        // Incognito tabs are never recorded.
        if (incognito) return
        val url = if (address.startsWith("http://") || address.startsWith("https://")) address else "https://$address"
        WebVisitStore.record(applicationContext, url, title)
    }

    // ---- Notion: the name of the page on screen ----

    private fun captureAppPage(root: AccessibilityNodeInfo) {
        val pkg = root.packageName?.toString() ?: return
        val screen = Rect()
        root.getBoundsInScreen(screen)
        if (screen.height() <= 0) return
        val topEnd = screen.top + (screen.height() * 0.4f).toInt()
        var webTitle = ""
        var heading = ""
        var firstText = ""
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var visited = 0
        val bounds = Rect()
        while (queue.isNotEmpty() && visited++ < 600) {
            val node = queue.removeFirst()
            if (node.isEditable && node.isFocused) return // typing in search, not a page
            val text = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
            if (node.className?.toString() == "android.webkit.WebView" && webTitle.isEmpty()) webTitle = text
            if (text.length in 2..120 && !isUiLabel(text)) {
                node.getBoundsInScreen(bounds)
                if (bounds.centerY() in screen.top..topEnd) {
                    if (heading.isEmpty() && android.os.Build.VERSION.SDK_INT >= 28 && node.isHeading) heading = text
                    if (firstText.isEmpty() && bounds.height() > 0) firstText = text
                }
            }
            for (i in 0 until node.childCount) runCatching { node.getChild(i) }.getOrNull()?.let { queue.add(it) }
        }
        val title = listOf(webTitle, heading, firstText)
            .map { it.replace(Regex("""\s*[|–-]\s*Notion$"""), "").trim() }
            .firstOrNull { it.length >= 2 && !it.equals("Notion", ignoreCase = true) } ?: return
        AppPageStore.record(applicationContext, pkg, title)
    }

    // ---- WhatsApp: the messages you send in the app itself (they never come as notifications) ----

    private fun captureSent(root: AccessibilityNodeInfo) {
        val pkg = root.packageName?.toString() ?: return
        val title = root.findAccessibilityNodeInfosByViewId("$pkg:id/conversation_contact_name")
            .firstOrNull()?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val screen = Rect().also { root.getBoundsInScreen(it) }
        val anyStatus = root.findAccessibilityNodeInfosByViewId("$pkg:id/status").isNotEmpty()
        val visible = root.findAccessibilityNodeInfosByViewId("$pkg:id/message_text")
            .mapNotNull { node ->
                val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val bounds = Rect().also { node.getBoundsInScreen(it) }
                // Yours carry the delivery ticks; without them on screen, yours are the right-hand bubbles.
                val mine = if (anyStatus) hasTicks(node, pkg) else bounds.centerX() > screen.centerX()
                Triple(bounds.top, text, mine)
            }
            .sortedBy { it.first }
            .map { it.second to it.third }
        ChatSentStore.record(applicationContext, pkg, title, visible)
    }

    /** Whether this message's own bubble holds the sent/delivered/read ticks. */
    private fun hasTicks(message: AccessibilityNodeInfo, pkg: String): Boolean {
        var current = message.parent
        var depth = 0
        while (current != null && depth++ < 4) {
            if (current.findAccessibilityNodeInfosByViewId("$pkg:id/message_text").size > 1) return false
            if (current.findAccessibilityNodeInfosByViewId("$pkg:id/status").isNotEmpty()) return true
            current = current.parent
        }
        return false
    }

    /** The AI app's own window, found even while the cover sits on top of it. */
    private fun targetRoot(packageName: String): AccessibilityNodeInfo? {
        rootInActiveWindow?.takeIf { it.packageName?.toString() == packageName }?.let { return it }
        return runCatching {
            windows.firstNotNullOfOrNull { w -> w.root?.takeIf { it.packageName?.toString() == packageName } }
        }.getOrNull()
    }

    // ---- the cover: the home screen's picture over the AI app while a message is sent ----

    private var cover: View? = null

    private fun showCover(snapshot: Bitmap?) {
        hideCover()
        val density = resources.displayMetrics.density
        val frame = FrameLayout(this).apply {
            setBackgroundColor(resources.getColor(com.ando.launcher.R.color.ando_background, theme))
            if (snapshot != null) {
                addView(
                    ImageView(context).apply {
                        setImageBitmap(snapshot)
                        scaleType = ImageView.ScaleType.FIT_XY
                    },
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
                )
            }
            // No "sending" label: the home screen's picture alone covers the app while it goes.
            // A tap lifts the cover (the message keeps going) so nothing can trap the screen.
            setOnClickListener { hideCover() }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.OPAQUE,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        runCatching {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(frame, params)
            cover = frame
        }
    }

    /** An e-mail being unsubscribed from in the background (see [unsubscribeMail]). */
    private class UnsubscribeJob(val packageName: String, val done: (Boolean) -> Unit) {
        val startedAt = System.currentTimeMillis()
        var linkClickedAt = 0L
    }

    private var unsubscribing: UnsubscribeJob? = null

    private val unsubscribeTick = object : Runnable {
        override fun run() {
            val job = unsubscribing ?: return
            val now = System.currentTimeMillis()
            val finished = runCatching { unsubscribeStep(job, now) }.getOrNull()
            when {
                finished != null -> endUnsubscribe(job, finished)
                now - job.startedAt > 12_000 -> endUnsubscribe(job, false)
                else -> handler.postDelayed(this, 350)
            }
        }
    }

    /**
     * One look at the open e-mail: first the mail app's own "Abonelikten çık" (Unsubscribe) next
     * to the sender, then its confirming button. True once confirmed, false when it cannot be done
     * here (no such link, or it only leads to a web page), null to look again.
     */
    private fun unsubscribeStep(job: UnsubscribeJob, now: Long): Boolean? {
        val roots = runCatching { windows.mapNotNull { it.root } }.getOrNull().orEmpty().ifEmpty { listOfNotNull(rootInActiveWindow) }
        val ours = roots.filter { it.packageName?.toString() == job.packageName }
        if (ours.isEmpty()) {
            // The link left the mail app (a browser opened): that page needs a person.
            return if (job.linkClickedAt > 0 && now - job.linkClickedAt > 1500) false else null
        }
        fun matches(node: AccessibilityNodeInfo): Boolean {
            val label = labelOf(node)
            return label.length in 4..40 && UNSUBSCRIBE.containsMatchIn(label) && node.isVisibleToUser
        }
        fun inWeb(node: AccessibilityNodeInfo): Boolean {
            var p: AccessibilityNodeInfo? = node.parent
            var depth = 0
            while (p != null && depth++ < 20) {
                if (p.className?.toString()?.contains("WebView") == true) return true
                p = p.parent
            }
            return false
        }
        val found = ours.flatMap { flatten(it) }.filter { matches(it) && !inWeb(it) }
        if (job.linkClickedAt == 0L) {
            if (now - job.startedAt < 900) return null
            val link = found.firstOrNull()?.let { clickable(it) } ?: return null
            link.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            job.linkClickedAt = now
            return null
        }
        if (now - job.linkClickedAt < 700) return null
        // The confirming dialog: its button says the same ("Abonelikten çık", "Unsubscribe").
        val confirm = found.lastOrNull { it.className?.toString()?.contains("Button") == true }
            ?: found.lastOrNull()
        if (confirm != null) {
            clickable(confirm)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: return null
            return true
        }
        // No dialog: the mail app did it right away.
        return if (now - job.linkClickedAt > 2500) true else null
    }

    private fun endUnsubscribe(job: UnsubscribeJob, ok: Boolean) {
        if (unsubscribing === job) unsubscribing = null
        // Back home under the cover, then the cover goes, as if the mail had never been opened.
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 500)
        handler.postDelayed({ hideCover() }, 1300)
        handler.postDelayed({ job.done(ok) }, 1300)
    }

    private fun hideCover() {
        val view = cover ?: return
        cover = null
        runCatching { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(view) }
    }

    private fun labelOf(node: AccessibilityNodeInfo): String =
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: node.contentDescription?.toString()?.trim().orEmpty()

    /** The node itself if it takes taps, else the nearest ancestor that does. */
    private fun clickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth++ < 8) {
            if (current.isClickable) return current
            current = current.parent
        }
        return null
    }

    private fun flatten(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        val stack = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (stack.isNotEmpty() && out.size < 3000) {
            val node = stack.removeLast()
            out += node
            for (i in node.childCount - 1 downTo 0) runCatching { node.getChild(i) }.getOrNull()?.let { stack.add(it) }
        }
        return out
    }

    private fun sameTitle(a: String, b: String): Boolean {
        val x = normTitle(a)
        val y = normTitle(b)
        if (x.isEmpty() || y.isEmpty()) return false
        // A list row may cut a long title short, and a derived title is only its first words.
        return x == y || (minOf(x.length, y.length) >= 12 && (x.startsWith(y) || y.startsWith(x)))
    }

    private fun normTitle(text: String): String =
        text.trim().trimEnd('…', '.').trim().lowercase(java.util.Locale("tr")).replace(Regex("\\s+"), " ")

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
            val running = RUNNING_TASKS.find(content)
            if (running != null && content.length < 80) {
                scan.runningTasks = maxOf(scan.runningTasks, running.groupValues[1].toIntOrNull() ?: 1)
            } else if (content.isNotBlank()) {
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
        private const val SEND_TIMEOUT_MS = 25_000L
        private val SHOW_ALL = Regex("(?i)^(tümünü gör|tümü|hepsini gör|tüm sohbetler|view all|see all|show all|all chats|show more|daha fazla)$")
        private val RUNNING_TASKS = Regex("(?i)(\\d+)\\s*(tanesi\\s+)?(hâlâ|hala|halen)?\\s*(çalışıyor|çalışan görev|still running|running|task(s)? running)")
        private val SEND_BUTTON = Regex("(?i)(gönder|send|submit)")
        private val SEND_ID = Regex("(?i)(send|submit)")
        /** Buttons near a composer that are surely not "send". */
        private val NOT_SEND = Regex(
            "(?i)(ses|voice|mikrofon|micro|\\bmic\\b|dikte|dictat|konuş|speak|ekle|attach|\\badd\\b|artı|plus|model|araç|tool|kamera|camera|dosya|file|foto|photo|resim|image|" +
                "durdur|stop|iptal|cancel|kapat|close|ayar|setting|menü|menu|canlı|live|arama|search|araştır|research|düşün|think|geri|back|kopyala|copy|paylaş|share)",
        )
        private val MENU_BUTTON = Regex("(?i)(^menü$|^menu$|open menu|menüyü aç|^sohbetler$|^chats$|recents|geçmiş|history|sidebar|kenar çubu|navigation|gezinme|drawer|çekmece)")
        private val BACK_BUTTON = Regex("(?i)(geri|back|yukarı git|navigate up)")
        private val NEW_CHAT_BUTTON = Regex("(?i)(yeni sohbet|new chat|yeni konuşma|new conversation)")

        @Volatile
        private var instance: AndoScreenReaderService? = null

        /** True when the service is on and able to answer inside a conversation. */
        fun isRunning(): Boolean = instance != null

        /** For Ayarlar's diagnostics, in memory only: when an AI app last reported anything, and what the last look at its screen found. */
        @Volatile var lastAiEvent: Pair<Long, String>? = null
        @Volatile var lastScan: Pair<Long, String>? = null

        /**
         * Opens [title] in [packageName] (already being launched by the caller), types [text] and
         * sends it there. Returns false when the service is not running.
         */
        /** Brings the conversation [title] up in [packageName] (already being launched by the caller). */
        fun openConversation(packageName: String, title: String): Boolean {
            val service = instance ?: return false
            service.handler.post { service.begin(SendRequest(packageName, title, null)) }
            return true
        }

        /**
         * Sends [text] in the conversation [title] in the background: the home screen's picture
         * ([snapshot]) covers the screen, [launch] opens the app underneath, the message is typed
         * and sent, the phone goes back home and the cover is lifted. Main thread only.
         */
        fun sendInConversation(packageName: String, title: String, text: String, snapshot: Bitmap?, launch: () -> Unit): Boolean {
            val service = instance ?: return false
            service.showCover(snapshot)
            launch()
            service.begin(SendRequest(packageName, title, text))
            return true
        }

        /**
         * Sends [text] as a new chat in [packageName], which the caller has just opened ([shared]:
         * opened by sharing the text to it, which already starts a new chat). The app stays open.
         */
        fun sendNewChat(packageName: String, text: String, shared: Boolean): Boolean {
            val service = instance ?: return false
            service.handler.post { service.begin(SendRequest(packageName, "", text, newChat = true).also { it.newChatReady = shared }) }
            return true
        }

        /**
         * Unsubscribes from the e-mail that [launch] opens in [packageName], in the background:
         * home's picture ([snapshot]) covers the screen while the mail app's own "Abonelikten çık"
         * is pressed and confirmed, then the phone goes back home. [done] says whether it worked.
         * False when the service is not running. Main thread only.
         */
        fun unsubscribeMail(packageName: String, snapshot: Bitmap?, launch: () -> Unit, done: (Boolean) -> Unit): Boolean {
            val service = instance ?: return false
            service.showCover(snapshot)
            launch()
            service.unsubscribing = UnsubscribeJob(packageName, done)
            service.handler.removeCallbacks(service.unsubscribeTick)
            service.handler.postDelayed(service.unsubscribeTick, 700)
            return true
        }

        val UNSUBSCRIBE = Regex("(?i)abonel(i|İ)kten çık|abonel(i|İ)ğ(i|İ) (iptal|sonlandır)|unsubscribe|aboneliği iptal")

        /** Buttons that sit in the top bar next to (or instead of) the conversation title. */
        val ARTIFACTS_LABEL = Regex("(?i)(yapıtlar|yapıt|artifacts|artifact|artefaktlar)")
        val UI_LABELS = setOf(
            "yapıtlar", "yapıt", "artifacts", "artifact", "paylaş", "share", "yeni sohbet", "new chat", "sohbetler", "chats",
            "menü", "menu", "geri", "back", "ara", "search", "ayarlar", "settings", "projeler", "projects", "daha fazla", "more",
            "geçici sohbet", "temporary chat", "yükselt", "upgrade", "oturum aç", "sign in",
        )

        /** The app's "1 tanesi hâlâ çalışıyor" line; it is a task count, never a message. */
        fun isRunningTasksLine(text: String): Boolean = text.length < 80 && RUNNING_TASKS.containsMatchIn(text)

        fun isUiLabel(text: String): Boolean = text.trim().lowercase(java.util.Locale("tr")) in UI_LABELS

        val APP_NAMES = mapOf(
            "com.anthropic.claude" to "Claude",
            "com.openai.chatgpt" to "ChatGPT",
            "com.google.android.apps.bard" to "Gemini",
        )
        val AI_PACKAGES = APP_NAMES.keys
        val CHAT_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
        val BROWSER_PACKAGES = setOf("com.android.chrome")
        val PAGE_PACKAGES = setOf("notion.id")

        /** The top bar often holds a model picker ("Sonnet 4.5", "ChatGPT 5", "2.5 Flash") instead of a title. */
        val MODEL_NAME = Regex("(?i)^(chatgpt|gpt|claude|gemini|sonnet|opus|haiku|fable|mythos|flash|o\\d)\\b|\\b(flash|sonnet|opus|haiku|thinking|pro)\\s*$")
        val STOP_BUTTON = Regex("(?i)\\b(stop|durdur|durdurun|iptal et)")
    }
}

/** The app playing in a picture-in-picture window right now, if any: its video needs no live card on home. */
object PipWatch {
    val pkg = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    fun update(service: android.accessibilityservice.AccessibilityService) {
        val found = runCatching {
            service.windows.firstOrNull { it.isInPictureInPictureMode }?.root?.packageName?.toString()
        }.getOrNull()
        if (pkg.value != found) pkg.value = found
    }
}

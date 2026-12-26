package com.magneto.spotyy.toolwindow

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.magneto.spotyy.lyrics.LrcParser
import com.magneto.spotyy.lyrics.LyricLine
import com.magneto.spotyy.lyrics.LyricsResult
import com.magneto.spotyy.lyrics.LyricsService
import com.magneto.spotyy.lyrics.script.LyricsScript
import com.magneto.spotyy.lyrics.script.Transliterator
import com.magneto.spotyy.nowplaying.NowPlayingService
import com.magneto.spotyy.nowplaying.TrackMeta
import com.intellij.icons.AllIcons
import com.intellij.openapi.ui.JBPopupMenu
import java.awt.BorderLayout
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.ButtonGroup
import javax.swing.JMenuItem
import javax.swing.JRadioButtonMenuItem
import java.awt.CardLayout
import java.awt.Point
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JPanel
import javax.swing.ScrollPaneConstants
import javax.swing.SwingConstants
import javax.swing.Timer
import kotlin.math.abs

/**
 * Lyrics tab of the Spotyy tool window.
 *
 * Follows the track the status bar already polls (via [NowPlayingService]), fetches lyrics from
 * LRCLIB on a pooled thread, and, where the OS reports playback position (macOS, Linux),
 * highlights and auto-scrolls to the current line. Windows, and songs with only plain lyrics,
 * show the full text without sync. Every failure ends in a readable message, never an exception.
 */
class LyricsPanel : JPanel(BorderLayout()), Disposable {

    private val titleLabel = JBLabel().apply { font = JBUI.Fonts.label().biggerOn(2f).asBold() }
    private val subtitleLabel = JBLabel().apply {
        foreground = UIUtil.getContextHelpForeground()
        font = JBUI.Fonts.smallFont()
    }

    private val lyricsView = LyricsView()
    private val scrollPane = JBScrollPane(lyricsView).apply {
        border = JBUI.Borders.empty()
        horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
        viewport.isOpaque = false
        isOpaque = false
    }
    private val messageLabel = JBLabel("", SwingConstants.CENTER).apply {
        foreground = UIUtil.getContextHelpForeground()
        border = JBUI.Borders.empty(16)
    }

    private val cards = CardLayout()
    private val body = JPanel(cards).apply {
        isOpaque = false
        add(scrollPane, CARD_LYRICS)
        add(messageLabel, CARD_MESSAGE)
    }

    // EDT-only state
    private var trackKey: String? = null
    private var syncedLines: List<LyricLine> = emptyList()
    private var syncing = false
    private var generation = 0
    private var lastUserScrollAt = 0L
    private var programmaticScroll = false
    private var failedAt = 0L
    /** The lyrics on screen, kept in their original script so a script switch can re-render them. */
    private var shownTrack: TrackMeta? = null
    private var shownResult: LyricsResult.Found? = null
    private var script = LyricsScriptPreference.get()
    private val scriptButton = ScriptButton()
    private val unsubscribeScript: () -> Unit

    private val unsubscribe: () -> Unit
    private val tickTimer: Timer

    companion object {
        private const val CARD_LYRICS = "lyrics"
        private const val CARD_MESSAGE = "message"
        /** After the user scrolls by hand, leave the view alone for this long. */
        private const val MANUAL_SCROLL_PAUSE_MS = 4_000L
        private const val RETRY_AFTER_MS = 30_000L
    }

    init {
        border = JBUI.Borders.empty()
        val titles = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            add(titleLabel)
            add(subtitleLabel)
        }
        val header = JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
            isOpaque = false
            border = BorderFactory.createCompoundBorder(
                JBUI.Borders.customLineBottom(JBUI.CurrentTheme.ToolWindow.borderColor()),
                JBUI.Borders.empty(8, 12)
            )
            add(titles, BorderLayout.CENTER)
            add(JPanel(BorderLayout()).apply { isOpaque = false; add(scriptButton, BorderLayout.NORTH) }, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)

        // A manual wheel/drag scroll pauses auto-scroll for a few seconds.
        scrollPane.verticalScrollBar.model.addChangeListener {
            if (!programmaticScroll && scrollPane.verticalScrollBar.valueIsAdjusting) lastUserScrollAt = System.currentTimeMillis()
        }
        scrollPane.addMouseWheelListener { lastUserScrollAt = System.currentTimeMillis() }
        // Padding depends on viewport height (to centre the first/last line); re-layout on resize.
        scrollPane.viewport.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                lyricsView.revalidate()
                lyricsView.repaint()
            }
        })

        showMessage("Waiting for Spotify…", null)
        setHeader(null, null)

        // Only react while the panel is on screen: no LRCLIB requests for a hidden panel.
        // tick() catches up with the latest track as soon as the panel is shown again.
        unsubscribe = NowPlayingService.addListener { snap ->
            ApplicationManager.getApplication().invokeLater { if (isShowing) onSnapshot(snap) }
        }

        // Another project window (or this one) changed the script: re-render in place.
        unsubscribeScript = LyricsScriptPreference.addListener { s ->
            if (s != script) { script = s; scriptButton.refresh(); rerenderInPlace() }
        }

        // 20 fps while visible: highlight + smooth scroll. Cheap no-op when the panel is hidden.
        tickTimer = Timer(50) { tick() }
        tickTimer.start()
    }

    private fun onSnapshot(snap: NowPlayingService.Snapshot) {
        val state = snap.state
        val track = snap.track
        val blocked = if (!state.isRunning || track == null) NowPlayingService.accessProblem() else null
        when {
            blocked != null -> resetTo(null, "Spotyy can't read Spotify", blocked)
            !state.isRunning -> resetTo(null, "Spotify isn't running", "Start the Spotify desktop app to see lyrics here.")
            track == null -> resetTo(null, "Nothing playing", "Play a song in Spotify to see its lyrics.")
            track.key != trackKey -> loadLyrics(track, state.durationMs)
            // Network error last time (offline?): retry every 30 s while the same song plays.
            failedAt > 0 && System.currentTimeMillis() - failedAt > RETRY_AFTER_MS -> loadLyrics(track, state.durationMs)
        }
    }

    private fun resetTo(header: String?, message: String, hint: String) {
        if (trackKey == null && messageLabel.text.contains(StringUtil.escapeXmlEntities(message))) return
        trackKey = null
        failedAt = 0L
        shownTrack = null
        shownResult = null
        generation++
        syncedLines = emptyList()
        syncing = false
        setHeader(header, null)
        showMessage(message, hint)
    }

    private fun loadLyrics(track: TrackMeta, durationMs: Long) {
        trackKey = track.key
        failedAt = 0L
        shownTrack = null
        shownResult = null
        syncedLines = emptyList()
        syncing = false
        val gen = ++generation
        setHeader(scripted(track.title), track.artist.ifBlank { null }?.let(::scripted))

        LyricsService.cached(track)?.let { applyResult(track, it); return }
        showMessage("Looking up lyrics…", null)
        ApplicationManager.getApplication().executeOnPooledThread {
            val result = LyricsService.fetch(track, durationMs)
            ApplicationManager.getApplication().invokeLater {
                if (gen == generation) applyResult(track, result)
            }
        }
    }

    private fun applyResult(track: TrackMeta, result: LyricsResult) {
        val artist = track.artist.ifBlank { null }
        // the mascot dances faster to songs whose words come quicker (Spotify gives apps no BPM)
        com.magneto.spotyy.mascot.MascotTempo.update(track.key,
            (result as? LyricsResult.Found)?.synced?.let { lines -> com.magneto.spotyy.mascot.MascotTempo.estimate(lines.map { it.timeMs to it.text }) })
        when (result) {
            is LyricsResult.Found -> {
                shownTrack = track
                shownResult = result
                syncing = NowPlayingService.positionSyncSupported && result.synced.isNotEmpty()
                syncedLines = if (syncing) result.synced else emptyList()
                lyricsView.setLyrics(lyricLines(result), isSynced = syncing)
                updateLyricsHeader()
                cards.show(body, CARD_LYRICS)
                scrollTo(0, animate = false)
                tick()
            }
            LyricsResult.Instrumental -> showMessage("♪ Instrumental", "This track has no lyrics.")
            LyricsResult.NotFound -> showMessage(
                "No lyrics found",
                "LRCLIB doesn't have lyrics for “${track.title}”${artist?.let { " by $it" } ?: ""} yet."
            )
            is LyricsResult.Failed -> {
                failedAt = System.currentTimeMillis()
                showMessage("Lyrics unavailable", result.reason + " Retrying shortly.")
            }
        }
    }

    /** Lines to display, in the chosen script. Line count always matches the timestamps. */
    private fun lyricLines(result: LyricsResult.Found): List<String> {
        val original = if (syncing) result.synced.map { it.text } else result.plain.lines()
        return Transliterator.convert(original, script)
    }

    private fun scripted(s: String): String = Transliterator.convert(listOf(s), script).first()

    private fun updateLyricsHeader() {
        val track = shownTrack ?: return
        val result = shownResult ?: return
        val mode = when {
            syncing -> "Synced lyrics"
            result.synced.isNotEmpty() -> "Plain lyrics (Windows doesn't report song position)"
            else -> "Plain lyrics (no synced version available)"
        }
        val scriptNote = if (script == LyricsScript.ORIGINAL) null else script.shortLabel
        setHeader(
            scripted(track.title),
            listOfNotNull(track.artist.ifBlank { null }?.let(::scripted), mode, scriptNote).joinToString("  ·  ")
        )
    }

    /**
     * Script changed: swap the text without touching playback, the highlighted line or sync, then
     * jump straight to the current line (line heights may differ between scripts).
     */
    private fun rerenderInPlace() {
        val result = shownResult
        if (result == null) {
            shownTrack?.let { setHeader(scripted(it.title), it.artist.ifBlank { null }?.let(::scripted)) }
            return
        }
        lyricsView.replaceText(lyricLines(result))
        updateLyricsHeader()
        if (syncing && System.currentTimeMillis() - lastUserScrollAt >= MANUAL_SCROLL_PAUSE_MS) {
            lyricsView.doLayout()
            scrollTo(lyricsView.lineCenterY(lyricsView.currentIndex.coerceAtLeast(0)) - scrollPane.viewport.height / 2, animate = false)
        }
    }

    private fun chooseScript(s: LyricsScript) {
        if (s == script) return
        LyricsScriptPreference.set(s) // notifies this panel (and other windows) via the listener
    }

    /**
     * Small "Aa" button next to the song title: opens a menu to pick the lyrics script.
     * Green while a non-original script is active.
     */
    private inner class ScriptButton : JBLabel("Aa") {
        private var hover = false

        init {
            icon = AllIcons.General.ArrowDown
            horizontalTextPosition = SwingConstants.LEFT
            iconTextGap = JBUI.scale(2)
            font = JBUI.Fonts.label().asBold()
            border = JBUI.Borders.empty(3, 6)
            isFocusable = true
            cursor = java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
            getAccessibleContext().accessibleName = "Lyrics script" // the getter: the bare field is null until first use
            addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) { showMenu() }
                override fun mouseEntered(e: MouseEvent) { hover = true; repaint() }
                override fun mouseExited(e: MouseEvent) { hover = false; repaint() }
            })
            addKeyListener(object : KeyAdapter() {
                override fun keyPressed(e: KeyEvent) {
                    if (e.keyCode == KeyEvent.VK_SPACE || e.keyCode == KeyEvent.VK_ENTER) showMenu()
                }
            })
            refresh()
        }

        fun refresh() {
            foreground = if (script == LyricsScript.ORIGINAL) UIUtil.getLabelForeground() else LyricsView.ACTIVE
            toolTipText = "Lyrics script: ${script.label}"
        }

        private fun showMenu() {
            val menu = JBPopupMenu()
            menu.add(JMenuItem("Show lyrics in").apply { isEnabled = false })
            val group = ButtonGroup()
            for (s in LyricsScript.entries) {
                val item = JRadioButtonMenuItem(s.label, s == script)
                item.addActionListener { chooseScript(s) }
                group.add(item)
                menu.add(item)
            }
            menu.show(this, 0, height)
        }

        override fun paintComponent(g: Graphics) {
            if (hover || isFocusOwner) {
                val g2 = g.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2.color = JBUI.CurrentTheme.ActionButton.hoverBackground()
                val arc = JBUI.scale(6)
                g2.fillRoundRect(0, 0, width, height, arc, arc)
                g2.dispose()
            }
            super.paintComponent(g)
        }
    }

    private fun tick() {
        if (!isShowing) return
        NowPlayingService.refreshIfStale()
        val snap = NowPlayingService.latest ?: return
        onSnapshot(snap)
        if (!syncing) return
        if (snap.track?.key != trackKey) return

        lyricsView.setCurrentIndex(LrcParser.indexAt(syncedLines, snap.estimatedPositionMs()))

        if (System.currentTimeMillis() - lastUserScrollAt < MANUAL_SCROLL_PAUSE_MS) return
        val idx = lyricsView.currentIndex.coerceAtLeast(0)
        val target = lyricsView.lineCenterY(idx) - scrollPane.viewport.height / 2
        scrollTo(target, animate = true)
    }

    private fun scrollTo(targetY: Int, animate: Boolean) {
        val viewport = scrollPane.viewport
        val maxY = (lyricsView.preferredSize.height - viewport.height).coerceAtLeast(0)
        val target = targetY.coerceIn(0, maxY)
        val current = viewport.viewPosition.y
        if (current == target) return
        val diff = target - current
        val next = if (!animate || abs(diff) <= 2) target else current + (diff * 0.2).toInt().let { if (it == 0) diff.coerceIn(-1, 1) else it }
        programmaticScroll = true
        try {
            viewport.viewPosition = Point(0, next)
        } finally {
            programmaticScroll = false
        }
    }

    private fun setHeader(title: String?, subtitle: String?) {
        titleLabel.text = plain(title ?: "Lyrics")
        subtitleLabel.text = plain(subtitle ?: "Powered by LRCLIB")
    }

    private fun showMessage(message: String, hint: String?) {
        val esc = StringUtil::escapeXmlEntities
        messageLabel.text = "<html><div style='text-align:center'><b>${esc(message)}</b>" +
            (hint?.let { "<br/><br/>${esc(it)}" } ?: "") + "</div></html>"
        cards.show(body, CARD_MESSAGE)
    }

    /** Song metadata is untrusted: never let a title like "<html>…" be rendered as HTML. */
    private fun plain(s: String) = if (s.trimStart().startsWith("<html", ignoreCase = true)) " $s" else s

    override fun dispose() {
        tickTimer.stop()
        unsubscribe()
        unsubscribeScript()
    }
}

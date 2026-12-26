package com.magneto.spotyy.mascot

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.util.ui.JBUI
import com.magneto.spotyy.nowplaying.NowPlayingService
import java.awt.*
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyBoundsListener
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import java.io.File
import javax.swing.ImageIcon
import javax.swing.JComponent
import javax.swing.JLayeredPane
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * The mascot, just above the status bar. It lives in the IDE frame's layered pane, not in the status bar,
 * so the status bar itself is unchanged. It never takes mouse clicks (everything passes through to what's
 * underneath). Dances while music plays, sleeps otherwise. [MascotMovement.FIXED] keeps it over the widget's
 * Spotyy logo; [MascotMovement.ROAMING] takes small steps left and right between dance moves, staying wholly
 * over the Spotyy name and the track name ([laneEnd]'s right edge): never past the widget on either side.
 * It stops wherever it is when the music stops.
 */
class MascotOverlay private constructor(
    private val anchor: JComponent,
    /** The track name label: a roaming mascot never goes past its right edge. */
    private val laneEnd: JComponent,
) : JComponent(), Disposable {

    companion object {
        /** Width/height of the overlay, before HiDPI scaling. */
        private const val W = 44
        private const val H = 50
        /** Horizontal centre over the widget's Spotyy logo and name. */
        private const val ANCHOR_X = 52

        fun attach(anchor: JComponent, laneEnd: JComponent, parent: Disposable): MascotOverlay =
            MascotOverlay(anchor, laneEnd).also { Disposer.register(parent, it) }
    }

    private var layered: JLayeredPane? = null
    private var playing = false
    private var running = false
    private var track: String? = null
    private val started = System.currentTimeMillis()
    private val director = MascotDirector()
    /** Beats danced so far, added up at the current tempo so a tempo change never makes the mascot jump. */
    private var beats = 0.0
    private var lastFrame = 0L
    private var pose: MascotPose? = null
    /** Where a roaming mascot is on its lane; null when fixed (or not placed yet). */
    private var roam: MascotRoam? = null
    private val timer = Timer(33) { tick() }
    private var image: Image? = null
    private var imageKey: String? = null

    private val unsubscribeNowPlaying = NowPlayingService.addListener { snap ->
        val p = snap.state.isRunning && snap.state.isPlaying
        val r = snap.state.isRunning
        val k = snap.track?.key
        ApplicationManager.getApplication().invokeLater { setPlaying(p, r, k) }
    }
    private val unsubscribeSettings = MascotSettings.addListener {
        ApplicationManager.getApplication().invokeLater { refresh() }
    }

    private val hierarchy = HierarchyListener { e ->
        if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L) refresh()
    }
    private val bounds = object : HierarchyBoundsListener {
        override fun ancestorMoved(e: HierarchyEvent) = reposition()
        override fun ancestorResized(e: HierarchyEvent) = reposition()
    }
    private val anchorMoves = object : ComponentAdapter() {
        override fun componentMoved(e: ComponentEvent) = reposition()
        override fun componentResized(e: ComponentEvent) = reposition()
        override fun componentShown(e: ComponentEvent) = refresh()
        override fun componentHidden(e: ComponentEvent) = refresh()
    }

    init {
        isOpaque = false
        isFocusable = false
        playing = NowPlayingService.latest?.state?.let { it.isRunning && it.isPlaying } ?: false
        running = NowPlayingService.latest?.state?.isRunning ?: false
        track = NowPlayingService.latest?.track?.key
        anchor.addHierarchyListener(hierarchy)
        anchor.addHierarchyBoundsListener(bounds)
        anchor.addComponentListener(anchorMoves)
        refresh()
    }

    /** Clicks and hovers go straight through to the editor / tool window underneath. */
    override fun contains(x: Int, y: Int) = false

    private fun state(now: Long) = director.update(now, running, playing, track, MascotSettings.preview)

    private val lively get() = state(System.currentTimeMillis()).let { it == MascotState.DANCING || it == MascotState.CELEBRATING || it == MascotState.WAITING }

    private fun setPlaying(p: Boolean, r: Boolean, k: String?) {
        if (p == playing && r == running && k == track) return
        playing = p
        running = r
        track = k
        refresh()
    }

    /** Adds/removes the overlay and starts/stops the animation to match settings and visibility. */
    private fun refresh() {
        val wanted = MascotSettings.enabled && anchor.isShowing
        val pane = if (wanted) SwingUtilities.getRootPane(anchor)?.layeredPane else null
        if (pane !== layered) {
            layered?.let { it.remove(this); it.repaint() }
            layered = pane
            pane?.add(this, JLayeredPane.PALETTE_LAYER as Any)
        }
        if (pane == null) {
            timer.stop()
            return
        }
        loadImage()
        timer.delay = if (lively) 33 else 90 // sleeping needs far fewer frames
        if (!timer.isRunning) timer.start()
        reposition()
        repaint()
    }

    private fun reposition() {
        val pane = layered ?: return
        if (!anchor.isShowing) return
        val p = SwingUtilities.convertPoint(anchor, 0, 0, pane)
        val size = MascotSettings.sizePercent
        val w = JBUI.scale(W * size / 100)
        val h = JBUI.scale(H * size / 100)
        val fixedX = (p.x + JBUI.scale(ANCHOR_X) - w / 2).coerceIn(0, maxOf(0, pane.width - w))
        val r = roam
        val x = if (MascotSettings.movement == MascotMovement.ROAMING && r != null) {
            p.x + r.x.coerceIn(0.0, laneWidth(pane, w)).toInt()
        } else {
            if (MascotSettings.movement == MascotMovement.FIXED) roam = null
            fixedX // also where a roaming mascot waits until it first starts dancing
        }
        setBounds(x, p.y - h + JBUI.scale(2), w, h)
    }

    /**
     * How far a roaming mascot of width [w] can move: from the widget's left edge (the Spotyy logo) to the right
     * edge of the track name, with the whole mascot inside. 0 (it stays put) when the two are narrower than it.
     */
    private fun laneWidth(pane: JLayeredPane, w: Int): Double {
        if (!laneEnd.isShowing) return 0.0
        val left = SwingUtilities.convertPoint(anchor, 0, 0, pane).x
        val right = minOf(SwingUtilities.convertPoint(laneEnd, laneEnd.width, 0, pane).x, left + anchor.width)
        return maxOf(0, right - left - w).toDouble()
    }

    /** One animation frame: advance the dance (and the walk, when roaming), move, repaint. */
    private fun tick() {
        val now = System.currentTimeMillis()
        val st = state(now)
        timer.delay = if (st == MascotState.SLEEPING || st == MascotState.CLOSED) 90 else 33
        val roaming = MascotSettings.movement == MascotMovement.ROAMING
        val mood = MascotTempo.moodFor(track)
        if (st == MascotState.DANCING && lastFrame > 0) {
            val bpm = MascotTempo.bpmFor(track)
            val db = (now - lastFrame).coerceIn(0, 250) / (60_000.0 / bpm)
            beats += db
            val pane = layered
            if (roaming && pane != null && anchor.isShowing) {
                // the first dance starts from its usual place over the logo, heading right along the widget
                val left = SwingUtilities.convertPoint(anchor, 0, 0, pane).x
                val lane = laneWidth(pane, width)
                val r = roam ?: MascotRoam((x - left).toDouble().coerceIn(0.0, lane), 1)
                roam = r.advance(db, MascotMotion.walkWeight(beats), MascotMotion.stepPerBeat(mood) * width, lane)
            }
        }
        lastFrame = now
        pose = MascotMotion.pose(st, beats, now - started, director.sinceMs(now), mood, if (roaming) roam?.dir ?: 1 else 0)
        if (roaming) reposition()
        repaint()
    }

    private fun loadImage() {
        val path = if (MascotSettings.character == MascotCharacter.CUSTOM_ID) MascotSettings.customImage else ""
        val f = File(path)
        val key = if (path.isBlank()) null else "$path|${f.lastModified()}|${f.length()}"
        if (key == imageKey) return
        imageKey = key
        image = if (key != null && MascotSettings.imageProblem(path) == null) {
            ImageIcon(f.absolutePath).image.takeIf { it.getWidth(null) > 0 && it.getHeight(null) > 0 }
        } else null
    }

    override fun paintComponent(g0: Graphics) {
        val g = g0 as Graphics2D
        val pose = pose ?: MascotMotion.pose(state(System.currentTimeMillis()), beats, 0, 0)
        val img = image
        if (img == null) {
            MascotPainter.paint(g, width, height, pose, MascotSettings.drawnCharacter)
        } else {
            paintCustom(g, img, pose)
        }
    }

    /** A user's own picture/GIF gets the same hop, sway, spin and squash; it dims while "asleep". */
    private fun paintCustom(g0: Graphics2D, img: Image, pose: MascotPose) {
        val g = g0.create() as Graphics2D
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val box = minOf(width, height) * 0.84
            val iw = img.getWidth(this).toDouble()
            val ih = img.getHeight(this).toDouble()
            if (iw <= 0 || ih <= 0) return
            val k = minOf(box / iw, box / ih)
            val dw = iw * k
            val dh = ih * k
            val cx = width / 2.0
            val bottom = height.toDouble()
            if (pose.alpha < 1) g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pose.alpha.toFloat())
            g.translate(pose.shiftX / 100 * width, -pose.hop * height * 0.16)
            g.translate(cx, bottom)
            g.scale(pose.squash * pose.breathe, (2 - pose.squash) * pose.breathe)
            g.rotate(Math.toRadians(pose.rotation), 0.0, -dh / 2)
            if (pose.eyesClosed && pose.zPhase >= 0) g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (0.6 * pose.alpha).toFloat())
            g.drawImage(img, (-dw / 2).toInt(), (-dh).toInt(), dw.toInt(), dh.toInt(), this)
        } finally {
            g.dispose()
        }
        if (pose.zPhase >= 0) {
            val g2 = g0.create() as Graphics2D
            try {
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                g2.color = Color(0x9FB4C8)
                g2.font = Font(Font.SANS_SERIF, Font.BOLD, JBUI.scale(9 + (5 * pose.zPhase).toInt()))
                g2.drawString("z", (width * (0.72 + 0.12 * pose.zPhase)).toFloat(), (height * (0.4 - 0.3 * pose.zPhase)).toFloat())
            } finally {
                g2.dispose()
            }
        }
    }

    override fun dispose() {
        timer.stop()
        unsubscribeNowPlaying()
        unsubscribeSettings()
        anchor.removeHierarchyListener(hierarchy)
        anchor.removeHierarchyBoundsListener(bounds)
        anchor.removeComponentListener(anchorMoves)
        layered?.let { it.remove(this); it.repaint() }
        layered = null
    }
}

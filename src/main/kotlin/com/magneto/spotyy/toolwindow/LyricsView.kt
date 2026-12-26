package com.magneto.spotyy.toolwindow

import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import javax.swing.JComponent
import javax.swing.Scrollable
import javax.swing.SwingConstants

/**
 * Renders lyrics centred, one block per line, word-wrapped to the panel width.
 *
 * In synced mode the current line is drawn bold in green and the others dimmed; extra padding
 * above and below lets the first and last lines scroll to the vertical centre (karaoke style).
 * In plain mode every line is drawn in the normal text colour with no highlight.
 */
class LyricsView : JComponent(), Scrollable {

    companion object {
        val ACTIVE: Color = JBColor(Color(0x15803D), Color(0x1ED760))   // Spotify-style green, darker on light themes
        val INACTIVE: Color = JBColor(Color(0x8A8F98), Color(0x6F737A))
        private const val INSTRUMENTAL_MARK = "♪"
    }

    private var lines: List<String> = emptyList()
    private var synced = false
    var currentIndex = -1
        private set

    // Layout cache: wrapped rows per line and each line's top y, rebuilt when width/content changes.
    private var layoutWidth = -1
    private var wrapped: List<List<String>> = emptyList()
    private var lineTops: IntArray = IntArray(0)
    private var contentHeight = 0
    private var padding = 0

    private val lineFont: Font get() = JBUI.Fonts.label().biggerOn(3f)
    private val activeFont: Font get() = lineFont.deriveFont(Font.BOLD)
    private val lineGap get() = JBUI.scale(10)

    init {
        isOpaque = false
    }

    fun setLyrics(newLines: List<String>, isSynced: Boolean) {
        lines = newLines.map { it.ifBlank { INSTRUMENTAL_MARK } }
        synced = isSynced
        currentIndex = -1
        invalidateLayout()
    }

    /**
     * Swaps the text of every line (same count, e.g. after a script change) while keeping the
     * synced mode and the highlighted line, so playback and karaoke continue uninterrupted.
     */
    fun replaceText(newLines: List<String>) {
        if (newLines.size != lines.size) {
            setLyrics(newLines, synced)
            return
        }
        lines = newLines.map { it.ifBlank { INSTRUMENTAL_MARK } }
        invalidateLayout()
    }

    /** Returns true if the highlighted line changed. */
    fun setCurrentIndex(index: Int): Boolean {
        if (!synced || index == currentIndex) return false
        currentIndex = index
        repaint()
        return true
    }

    /** Vertical centre of line [index] in this component's coordinates. */
    fun lineCenterY(index: Int): Int {
        ensureLayout()
        if (index !in lines.indices) return padding
        val rows = wrapped[index].size.coerceAtLeast(1)
        return lineTops[index] + rows * rowHeight(activeFont) / 2
    }

    private fun invalidateLayout() {
        layoutWidth = -1
        revalidate()
        repaint()
    }

    private fun rowHeight(font: Font) = getFontMetrics(font).height

    private fun viewportHeight(): Int = (parent?.height ?: 0)

    private fun ensureLayout() {
        val w = width.takeIf { it > 0 } ?: (parent?.width ?: 0)
        val wantPad = if (synced) (viewportHeight() / 2).coerceAtLeast(JBUI.scale(40)) else JBUI.scale(16)
        if (w == layoutWidth && wantPad == padding) return
        layoutWidth = w
        padding = wantPad

        // Wrap with the bold font so a line never re-wraps when it becomes the active one.
        val fm = getFontMetrics(activeFont)
        val maxW = (w - JBUI.scale(32)).coerceAtLeast(JBUI.scale(80))
        val rh = rowHeight(activeFont)
        wrapped = lines.map { wrap(it, fm, maxW) }
        lineTops = IntArray(lines.size)
        var y = padding
        wrapped.forEachIndexed { i, rows ->
            lineTops[i] = y
            y += rows.size.coerceAtLeast(1) * rh + lineGap
        }
        contentHeight = y + padding
    }

    private fun wrap(text: String, fm: FontMetrics, maxW: Int): List<String> {
        if (fm.stringWidth(text) <= maxW) return listOf(text)
        val rows = mutableListOf<String>()
        var row = StringBuilder()
        for (word in text.split(' ')) {
            val candidate = if (row.isEmpty()) word else "$row $word"
            if (fm.stringWidth(candidate) <= maxW || row.isEmpty()) {
                row = StringBuilder(candidate)
            } else {
                rows += row.toString()
                row = StringBuilder(word)
            }
        }
        if (row.isNotEmpty()) rows += row.toString()
        return rows
    }

    override fun getPreferredSize(): Dimension {
        ensureLayout()
        return Dimension(layoutWidth.coerceAtLeast(0), contentHeight)
    }

    override fun doLayout() {
        layoutWidth = -1
        super.doLayout()
    }

    override fun paintComponent(g: Graphics) {
        ensureLayout()
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val clip = g2.clipBounds ?: Rectangle(0, 0, width, height)
            val rh = rowHeight(activeFont)
            for (i in lines.indices) {
                val top = lineTops[i]
                val rows = wrapped[i]
                if (top > clip.y + clip.height || top + rows.size * rh < clip.y) continue
                val active = synced && i == currentIndex
                val font = if (active) activeFont else lineFont
                g2.font = font
                g2.color = when {
                    active -> ACTIVE
                    synced -> INACTIVE
                    else -> UIUtil.getLabelForeground()
                }
                val fm = g2.fontMetrics
                rows.forEachIndexed { r, text ->
                    val x = (width - fm.stringWidth(text)) / 2
                    g2.drawString(text, x, top + r * rh + fm.ascent)
                }
            }
        } finally {
            g2.dispose()
        }
    }

    // ── Scrollable: always fill the viewport width so lines wrap instead of scrolling sideways ──
    override fun getPreferredScrollableViewportSize(): Dimension = preferredSize
    override fun getScrollableUnitIncrement(r: Rectangle, o: Int, d: Int) = JBUI.scale(24)
    override fun getScrollableBlockIncrement(r: Rectangle, o: Int, d: Int) =
        if (o == SwingConstants.VERTICAL) r.height - JBUI.scale(24) else r.width
    override fun getScrollableTracksViewportWidth() = true
    override fun getScrollableTracksViewportHeight() = false
}

package com.magneto.spotyy.mascot

import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import javax.swing.JComponent
import javax.swing.JSlider
import javax.swing.plaf.basic.BasicSliderUI

/**
 * The mascot size slider: a thick rounded track filled in Spotyy green up to the value (the same green as the
 * picked character tile), the rest in the theme's own control colours, a round thumb that grows a little on
 * hover and while dragging, and small dots at the [marks] (the Small/Medium/Large presets).
 * Survives theme switches: [updateUI] puts the custom UI back.
 */
class SleekSlider(min: Int, max: Int, value: Int, marks: List<Int>) : JSlider(min, max, value) {

    // nullable: JSlider's constructor calls updateUI before this is set
    private val presetMarks: List<Int>? = marks

    init {
        isOpaque = false
        isFocusable = true
    }

    override fun updateUI() {
        setUI(SleekSliderUI(this))
        isOpaque = false
    }

    internal fun marks(): List<Int> = presetMarks ?: emptyList()

    private class SleekSliderUI(slider: JSlider) : BasicSliderUI(slider) {
        private var hover = false
        private val hoverListener = object : MouseAdapter() {
            override fun mouseEntered(e: MouseEvent) { hover = true; slider.repaint() }
            override fun mouseExited(e: MouseEvent) { hover = false; slider.repaint() }
        }

        override fun installListeners(slider: JSlider) {
            super.installListeners(slider)
            slider.addMouseListener(hoverListener)
        }

        override fun uninstallListeners(slider: JSlider) {
            super.uninstallListeners(slider)
            slider.removeMouseListener(hoverListener)
        }

        override fun getThumbSize() = Dimension(JBUI.scale(22), JBUI.scale(22))

        // the base UI paints a dotted focus box; focus is shown as a ring around the thumb instead
        override fun paintFocus(g: Graphics) = Unit
        override fun paintTicks(g: Graphics) = Unit

        override fun paint(g: Graphics, c: JComponent) {
            (g as Graphics2D).setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            super.paint(g, c)
        }

        override fun paintTrack(g0: Graphics) {
            val g = g0.create() as Graphics2D
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                val h = JBUI.scale(8).toFloat()
                val x = trackRect.x.toFloat()
                val w = trackRect.width.toFloat()
                val cy = trackRect.y + trackRect.height / 2f
                val track = RoundRectangle2D.Float(x, cy - h / 2, w, h, h, h)
                g.color = TRACK
                g.fill(track)
                val fillTo = xPositionForValue(slider.value).toFloat()
                g.color = if (slider.isEnabled) GREEN else DISABLED
                g.fill(RoundRectangle2D.Float(x, cy - h / 2, (fillTo - x).coerceAtLeast(h), h, h, h))
                // preset dots on the track: white on the green part, theme grey on the rest
                val r = JBUI.scale(2).toFloat() * 1.1f
                for (m in (slider as? SleekSlider)?.marks().orEmpty()) {
                    val mx = xPositionForValue(m).toFloat()
                    g.color = if (mx <= fillTo) Color(255, 255, 255, 200) else MARK
                    g.fill(Ellipse2D.Float(mx - r, cy - r, 2 * r, 2 * r))
                }
            } finally {
                g.dispose()
            }
        }

        override fun paintThumb(g0: Graphics) {
            val g = g0.create() as Graphics2D
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                val big = slider.isEnabled && (hover || isDragging)
                val d = JBUI.scale(if (big) 20 else 18).toFloat()
                val cx = thumbRect.x + thumbRect.width / 2f
                val cy = trackRect.y + trackRect.height / 2f
                if (slider.hasFocus()) {
                    val f = d + JBUI.scale(6)
                    g.color = JBUI.CurrentTheme.Focus.focusColor()
                    g.fill(Ellipse2D.Float(cx - f / 2, cy - f / 2, f, f))
                }
                g.color = Color(0, 0, 0, 50) // soft drop shadow
                g.fill(Ellipse2D.Float(cx - d / 2, cy - d / 2 + JBUI.scale(1), d, d))
                g.color = KNOB
                g.fill(Ellipse2D.Float(cx - d / 2, cy - d / 2, d, d))
                g.color = if (slider.isEnabled) GREEN else DISABLED
                g.stroke = BasicStroke(JBUI.scale(2).toFloat())
                val i = JBUI.scale(1).toFloat()
                g.draw(Ellipse2D.Float(cx - d / 2 + i, cy - d / 2 + i, d - 2 * i, d - 2 * i))
            } finally {
                g.dispose()
            }
        }
    }

    private companion object {
        val GREEN = Color(0x1ED760)
        val TRACK = JBColor(Color(0xDFE1E5), Color(0x43454A))
        val MARK = JBColor(Color(0x9DA0A8), Color(0x6F737A))
        val DISABLED = JBColor(Color(0xC9CCD6), Color(0x5A5D63))
        val KNOB = JBColor(Color.WHITE, Color(0xF0F1F2))
    }
}

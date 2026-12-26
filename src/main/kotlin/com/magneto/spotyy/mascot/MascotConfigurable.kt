package com.magneto.spotyy.mascot

import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptor
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.geom.RoundRectangle2D
import java.io.File
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/**
 * Settings → Tools → Spotyy Mascot: pick a character (Toffee the bear by default, Miso, Mochi, Bao, Biscuit, Jalebi, Laddoo, Kulfi) or your own
 * picture/GIF, or turn the mascot off. The picked tile dances, so you can see what you're choosing.
 */
class MascotConfigurable : SearchableConfigurable {

    private val enabledBox = JBCheckBox("Show a dancing mascot above the Spotyy status bar widget")
    private val imageField = JBTextField()
    private val browse = JButton("Browse…")
    private val problem = JBLabel().apply { foreground = UIUtil.getErrorForeground() }
    private val tiles = mutableListOf<Tile>()
    private val sizeSlider = SleekSlider(MascotSettings.MIN_SIZE, MascotSettings.MAX_SIZE, MascotSettings.DEFAULT_SIZE,
        MascotSettings.SIZE_PRESETS.map { it.second })
    /** The size as a small rounded badge, wide enough for "200%" so the slider doesn't shift while dragging. */
    private val sizeValue = object : JBLabel() {
        init {
            font = font.deriveFont(Font.BOLD)
            horizontalAlignment = CENTER
        }
        override fun getPreferredSize(): Dimension {
            val fm = getFontMetrics(font)
            return Dimension(fm.stringWidth("200%") + JBUI.scale(16), fm.height + JBUI.scale(6))
        }
        override fun paintComponent(g0: Graphics) {
            val g = g0.create() as Graphics2D
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = if (isEnabled) JBColor(Color(0xE6F8EC), Color(0x23382B)) else JBColor(Color(0xF0F0F2), Color(0x2B2D30))
            g.fillRoundRect(0, 0, width, height, height, height)
            g.dispose()
            super.paintComponent(g0)
        }
    }
    private val roamingButton = com.intellij.ui.components.JBRadioButton("Roaming: walks left and right over the Spotyy widget while it dances")
    private val fixedButton = com.intellij.ui.components.JBRadioButton("Fixed: dances in one place, above the Spotyy widget")
    private val moodLabel = JBLabel().apply { foreground = UIUtil.getContextHelpForeground() }
    private var moodTick = 0
    private val sizeGroup = ButtonGroup()
    private val sizeButtons = MascotSettings.SIZE_PRESETS.map { (name, pct) -> com.intellij.ui.components.JBRadioButton("$name ($pct%)") to pct }
    private var selected: String = MascotCharacter.DEFAULT.id
    private var timer: Timer? = null
    private var previewButton: JButton? = null
    private var panel: JPanel? = null
    private val started = System.currentTimeMillis()

    override fun getId() = "spotyy.mascot"
    override fun getDisplayName() = "Spotyy Mascot"

    override fun createComponent(): JComponent {
        browse.addActionListener {
            val descriptor = FileChooserDescriptor(true, false, false, false, false, false)
                .withFileFilter { it.extension?.lowercase() in MascotSettings.IMAGE_EXTENSIONS }
                .withTitle("Choose a Mascot Image or GIF")
            FileChooser.chooseFile(descriptor, null, null) {
                imageField.text = it.path
                select(MascotCharacter.CUSTOM_ID)
            }
        }
        val preview = JButton("Preview Dance").apply {
            previewButton = this
            text = if (MascotSettings.preview) "Stop Preview" else "Preview Dance"
            addActionListener {
                MascotSettings.preview = !MascotSettings.preview
                text = if (MascotSettings.preview) "Stop Preview" else "Preview Dance"
            }
        }
        imageField.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent) = imageChanged()
            override fun removeUpdate(e: DocumentEvent) = imageChanged()
            override fun changedUpdate(e: DocumentEvent) = imageChanged()
        })
        imageField.emptyText.text = "Path to a PNG, GIF or JPG"
        imageField.preferredSize = Dimension(JBUI.scale(320), imageField.preferredSize.height)
        enabledBox.addActionListener { updateEnabled() }

        tiles.clear()
        MascotCharacter.entries.forEach { tiles += Tile(it.id, it.displayName, it.animal, it) }
        tiles += Tile(MascotCharacter.CUSTOM_ID, "Your image", "PNG / GIF / JPG", null)
        // five tiles per row, so all the characters fit a normal Settings window
        val tileGrid = JPanel(GridLayout(0, 5, JBUI.scale(8), JBUI.scale(8))).apply {
            isOpaque = false
            tiles.forEach { add(it) }
        }
        val tileRow = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            add(tileGrid)
            getAccessibleContext().accessibleName = "Mascot character"
        }
        sizeButtons.forEach { (b, pct) -> sizeGroup.add(b); b.addActionListener { sizeSlider.value = pct } }
        sizeSlider.apply {
            paintTicks = false
            preferredSize = Dimension(JBUI.scale(280), JBUI.scale(30))
            getAccessibleContext().accessibleName = "Mascot size"
            addChangeListener { sizeChanged() }
        }
        // presets on one line, the slider with its value under them, so it fits a narrow Settings window
        val sizeRow = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(6), 0)).apply {
                border = JBUI.Borders.emptyLeft(-JBUI.scale(6))
                sizeButtons.forEach { add(it.first) }
                alignmentX = 0f
            })
            add(JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(6), 0)).apply {
                border = JBUI.Borders.emptyLeft(-JBUI.scale(6))
                add(sizeSlider)
                add(sizeValue)
                alignmentX = 0f
            })
        }
        ButtonGroup().apply { add(roamingButton); add(fixedButton) }
        val movementRow = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            roamingButton.alignmentX = 0f
            fixedButton.alignmentX = 0f
            add(roamingButton)
            add(fixedButton)
            getAccessibleContext().accessibleName = "Mascot movement"
        }
        val imageRow = JPanel(BorderLayout(JBUI.scale(6), 0)).apply {
            add(imageField, BorderLayout.CENTER)
            add(browse, BorderLayout.EAST)
        }

        val built = FormBuilder.createFormBuilder()
            .addComponent(enabledBox)
            .addVerticalGap(JBUI.scale(10))
            .addComponent(JBLabel("Character:"))
            .addVerticalGap(JBUI.scale(4))
            .addComponent(tileRow)
            .addVerticalGap(JBUI.scale(12))
            .addLabeledComponent("Size:", sizeRow)
            .addComponentToRightColumn(JBLabel("<html>Small, medium or large, or drag the slider (50% to 200%).<br>It grows upwards from the status bar.</html>")
                .apply { foreground = UIUtil.getContextHelpForeground() })
            .addVerticalGap(JBUI.scale(10))
            .addLabeledComponent("Movement:", movementRow)
            .addVerticalGap(JBUI.scale(10))
            .addLabeledComponent("Your image or GIF:", imageRow)
            .addComponentToRightColumn(problem)
            .addComponentToRightColumn(JBLabel(
                "<html>Up to 8 MB. It hops, sways and spins while music plays and dims when paused.<br>" +
                    "Animated GIFs keep their own animation.</html>").apply { foreground = UIUtil.getContextHelpForeground() })
            .addVerticalGap(JBUI.scale(8))
            .addComponent(JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply { add(preview) })
            .addVerticalGap(JBUI.scale(6))
            .addComponent(JBLabel("<html>The dance follows the song: party, rap and EDM tracks get faster, bigger moves;<br>" +
                "sufi, romantic and lofi ones a slow sway. Guessed from the title, artist and lyrics' pace.</html>")
                .apply { foreground = UIUtil.getContextHelpForeground() })
            .addComponent(moodLabel)
            .addComponentFillVertically(JPanel(), 0)
            .panel
        panel = built
        reset()
        // only the picked tile dances; ~30 fps while the page is open
        timer = Timer(33) {
            tiles.firstOrNull { it.id == selected }?.repaint()
            if (moodTick++ % 30 == 0) updateMood()
            // the preview stops by itself after a few seconds
            previewButton?.text = if (MascotSettings.preview) "Stop Preview" else "Preview Dance"
        }.apply { start() }
        updateMood()
        return built
    }

    /** "Now: Haseen by Talwiinder → groove, 120 BPM", so you can see what the mascot makes of the song. */
    private fun updateMood() {
        val track = com.magneto.spotyy.nowplaying.NowPlayingService.latest?.track
        moodLabel.text = if (track == null) "Now: nothing playing" else {
            val mood = MascotTempo.moodFor(track.key)
            val style = when (mood) {
                MascotMood.CHILL -> "slow sway"
                MascotMood.GROOVE -> "groove"
                MascotMood.HYPE -> "hype, big moves"
            }
            val by = if (track.artist.isNotBlank()) " by ${track.artist}" else ""
            "Now: ${track.title}$by → $style, ${MascotTempo.bpmFor(track.key).toInt()} BPM"
        }
    }

    private fun sizeChanged() {
        val v = sizeSlider.value
        sizeValue.text = "$v%"
        val preset = sizeButtons.firstOrNull { it.second == v }?.first
        if (preset != null) preset.isSelected = true else sizeGroup.clearSelection() // a slider size between presets
    }

    private fun select(id: String) {
        selected = id
        tiles.forEach { it.repaint() }
        updateEnabled()
        imageChanged()
    }

    private fun updateEnabled() {
        val on = enabledBox.isSelected
        tiles.forEach { it.isEnabled = on }
        sizeSlider.isEnabled = on
        sizeValue.isEnabled = on
        roamingButton.isEnabled = on
        fixedButton.isEnabled = on
        sizeButtons.forEach { it.first.isEnabled = on }
        val custom = on && selected == MascotCharacter.CUSTOM_ID
        imageField.isEnabled = custom
        browse.isEnabled = custom
    }

    private var thumbKey: String? = null
    private var thumb: Image? = null

    private fun imageChanged() {
        val path = imageField.text.trim()
        problem.text = if (selected == MascotCharacter.CUSTOM_ID) {
            if (path.isBlank()) "Choose an image, or pick a character" else MascotSettings.imageProblem(path) ?: ""
        } else ""
        val key = if (path.isNotBlank() && MascotSettings.imageProblem(path) == null) path else null
        if (key != thumbKey) {
            thumbKey = key
            thumb = key?.let { ImageIcon(File(it).absolutePath).image.takeIf { img -> img.getWidth(null) > 0 } }
            tiles.lastOrNull()?.repaint()
        }
    }

    private fun chosenMovement() = if (fixedButton.isSelected) MascotMovement.FIXED else MascotMovement.ROAMING

    private fun customUsable() = imageField.text.isNotBlank() && MascotSettings.imageProblem(imageField.text) == null

    /** What would actually be saved: "Your image" without a usable file keeps the previous choice. */
    private fun effectiveCharacter(): String =
        if (selected == MascotCharacter.CUSTOM_ID && !customUsable()) MascotSettings.character else selected

    override fun isModified(): Boolean =
        enabledBox.isSelected != MascotSettings.enabled ||
            effectiveCharacter() != MascotSettings.character ||
            sizeSlider.value != MascotSettings.sizePercent ||
            chosenMovement() != MascotSettings.movement ||
            (customUsable() && imageField.text.trim() != MascotSettings.customImage)

    override fun apply() {
        if (customUsable()) MascotSettings.customImage = imageField.text.trim()
        MascotSettings.character = effectiveCharacter()
        MascotSettings.sizePercent = sizeSlider.value
        MascotSettings.movement = chosenMovement()
        MascotSettings.enabled = enabledBox.isSelected
    }

    override fun reset() {
        enabledBox.isSelected = MascotSettings.enabled
        imageField.text = MascotSettings.customImage
        sizeSlider.value = MascotSettings.sizePercent
        (if (MascotSettings.movement == MascotMovement.FIXED) fixedButton else roamingButton).isSelected = true
        sizeChanged()
        select(MascotSettings.character.takeIf { id -> tiles.any { it.id == id } } ?: MascotCharacter.DEFAULT.id)
    }

    override fun disposeUIResources() {
        timer?.stop()
        timer = null
        panel = null
    }

    /** A clickable picture card: the character (or your image), its name and what animal it is. */
    private inner class Tile(val id: String, val title: String, val subtitle: String, val character: MascotCharacter?) : JComponent() {
        init {
            isFocusable = true
            toolTipText = if (character != null) "${character.displayName}, the $subtitle" else "Use your own picture or GIF"
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) { if (isEnabled) { requestFocusInWindow(); select(id) } }
            })
            addKeyListener(object : KeyAdapter() {
                override fun keyPressed(e: KeyEvent) {
                    if (!isEnabled) return
                    when (e.keyCode) {
                        KeyEvent.VK_SPACE, KeyEvent.VK_ENTER -> select(id)
                        KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT -> {
                            val i = tiles.indexOf(this@Tile) + if (e.keyCode == KeyEvent.VK_LEFT) -1 else 1
                            tiles.getOrNull(i)?.let { it.requestFocusInWindow(); select(it.id) }
                        }
                    }
                }
            })
            addFocusListener(object : java.awt.event.FocusAdapter() {
                override fun focusGained(e: java.awt.event.FocusEvent) = repaint()
                override fun focusLost(e: java.awt.event.FocusEvent) = repaint()
            })
        }

        // a bare JComponent has no AccessibleContext; give the tile one so screen readers see a radio choice
        private var a11y: javax.accessibility.AccessibleContext? = null
        override fun getAccessibleContext(): javax.accessibility.AccessibleContext =
            a11y ?: object : AccessibleJComponent() {
                override fun getAccessibleRole() = javax.accessibility.AccessibleRole.RADIO_BUTTON
                override fun getAccessibleStateSet() = super.getAccessibleStateSet().apply {
                    if (id == selected) add(javax.accessibility.AccessibleState.CHECKED)
                }
            }.also { a11y = it }

        init { getAccessibleContext().accessibleName = title }

        override fun getPreferredSize() = Dimension(JBUI.scale(86), JBUI.scale(112))
        override fun getMinimumSize() = preferredSize

        override fun paintComponent(g0: Graphics) {
            val g = g0.create() as Graphics2D
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                val on = id == selected
                val arc = JBUI.scale(12).toFloat()
                val card = RoundRectangle2D.Float(1f, 1f, width - 2f, height - 2f, arc, arc)
                g.color = if (on) JBColor(Color(0xE6F8EC), Color(0x23382B)) else JBColor(Color(0xF4F4F6), Color(0x2B2D30))
                g.fill(card)
                g.color = when {
                    on -> Color(0x1ED760)
                    isFocusOwner -> JBUI.CurrentTheme.Focus.focusColor()
                    else -> JBColor(Color(0xDADBDF), Color(0x3E4045))
                }
                g.stroke = BasicStroke(JBUI.scale(if (on) 2 else 1).toFloat())
                g.draw(card)
                if (!isEnabled) g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.4f)

                val art = JBUI.scale(66)
                val ax = (width - art) / 2
                val ay = JBUI.scale(6)
                if (character != null) {
                    val t = System.currentTimeMillis() - started
                    val pose = if (on && isEnabled) MascotMotion.pose(true, t) else MascotMotion.pose(true, 0)
                    val ga = g.create(ax, ay, art, art) as Graphics2D
                    MascotPainter.paint(ga, art, art, pose, character)
                    ga.dispose()
                } else {
                    val img = thumb
                    if (img != null) {
                        val iw = img.getWidth(this).toDouble()
                        val ih = img.getHeight(this).toDouble()
                        val k = minOf(art * 0.86 / iw, art * 0.86 / ih)
                        val dw = (iw * k).toInt()
                        val dh = (ih * k).toInt()
                        g.drawImage(img, (width - dw) / 2, ay + (art - dh) / 2, dw, dh, this)
                    } else {
                        g.color = UIUtil.getContextHelpForeground()
                        g.stroke = BasicStroke(JBUI.scale(2).toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                            1f, floatArrayOf(JBUI.scale(4).toFloat(), JBUI.scale(4).toFloat()), 0f)
                        val b = JBUI.scale(44)
                        g.drawRoundRect((width - b) / 2, ay + (art - b) / 2, b, b, JBUI.scale(10), JBUI.scale(10))
                        g.stroke = BasicStroke(JBUI.scale(2).toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        val c = width / 2
                        val m = ay + art / 2
                        val r = JBUI.scale(8)
                        g.drawLine(c - r, m, c + r, m)
                        g.drawLine(c, m - r, c, m + r)
                    }
                }

                g.font = UIUtil.getLabelFont().deriveFont(Font.BOLD)
                g.color = UIUtil.getLabelForeground()
                centered(g, title, ay + art + JBUI.scale(14))
                g.font = UIUtil.getLabelFont().deriveFont(UIUtil.getLabelFont().size2D - 1.5f)
                g.color = UIUtil.getContextHelpForeground()
                centered(g, subtitle, ay + art + JBUI.scale(29))
            } finally {
                g.dispose()
            }
        }

        private fun centered(g: Graphics2D, s: String, baseline: Int) {
            val fm = g.fontMetrics
            g.drawString(s, (width - fm.stringWidth(s)) / 2, baseline)
        }
    }
}

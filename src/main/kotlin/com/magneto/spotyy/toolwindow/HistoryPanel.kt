package com.magneto.spotyy.toolwindow

import com.intellij.openapi.Disposable
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.ui.MessageDialogBuilder
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.magneto.spotyy.history.HistoryEntry
import com.magneto.spotyy.history.SongHistory
import com.magneto.spotyy.history.SongHistoryService
import java.awt.BorderLayout
import java.awt.Component
import java.awt.datatransfer.StringSelection
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.swing.BorderFactory
import javax.swing.DefaultListModel
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.ListCellRenderer
import javax.swing.ListSelectionModel
import javax.swing.Timer

/**
 * History tab: the last 50 songs heard in the past 7 days, newest first, grouped by day.
 * Double-click a song to copy "Artist - Title". Entries older than 7 days drop off automatically.
 */
class HistoryPanel : JPanel(BorderLayout()), Disposable {

    private sealed interface Row
    private data class DayHeader(val label: String) : Row
    private data class Song(val entry: HistoryEntry) : Row

    private val service = SongHistoryService.getInstance()
    private val model = DefaultListModel<Row>()
    private val list = JBList(model)
    private val summary = JBLabel().apply { foreground = UIUtil.getContextHelpForeground() }
    private val clearLink = ActionLink("Clear") { confirmClear() }

    private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE, d MMM")

    private val unsubscribe: () -> Unit
    // Once a minute: rolls "Today"/"Yesterday" over at midnight and drops entries past 7 days.
    private val refreshTimer = Timer(60_000) { reload() }

    init {
        val header = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = BorderFactory.createCompoundBorder(
                JBUI.Borders.customLineBottom(JBUI.CurrentTheme.ToolWindow.borderColor()),
                JBUI.Borders.empty(8, 12)
            )
            add(JPanel(BorderLayout()).apply {
                isOpaque = false
                add(JBLabel("Recently played").apply { font = JBUI.Fonts.label().asBold() }, BorderLayout.NORTH)
                add(JBLabel("Keeps your last ${SongHistory.MAX_ENTRIES} songs from the past 7 days").apply {
                    font = JBUI.Fonts.smallFont()
                    foreground = UIUtil.getContextHelpForeground()
                }, BorderLayout.SOUTH)
            }, BorderLayout.WEST)
            add(JPanel(BorderLayout(JBUI.scale(12), 0)).apply {
                isOpaque = false
                add(summary, BorderLayout.WEST)
                add(clearLink, BorderLayout.EAST)
            }, BorderLayout.EAST)
        }

        list.selectionMode = ListSelectionModel.SINGLE_SELECTION
        list.cellRenderer = Renderer()
        list.emptyText.text = "No songs yet"
        list.emptyText.appendSecondaryText("Songs you play in Spotify show up here", UIUtil.getContextHelpForeground().let {
            com.intellij.ui.SimpleTextAttributes(com.intellij.ui.SimpleTextAttributes.STYLE_PLAIN, it)
        }, null)
        list.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount != 2) return
                val row = list.locationToIndex(e.point).takeIf { it >= 0 }?.let { model[it] } as? Song ?: return
                val text = listOf(row.entry.artist, row.entry.title).filter { it.isNotBlank() }.joinToString(" - ")
                CopyPasteManager.getInstance().setContents(StringSelection(text))
            }
        })
        list.toolTipText = "Double-click a song to copy “Artist - Title”"

        add(header, BorderLayout.NORTH)
        add(JBScrollPane(list).apply { border = JBUI.Borders.empty() }, BorderLayout.CENTER)

        unsubscribe = service.addListener { reload() }
        reload()
        refreshTimer.start()
    }

    private fun reload() {
        val entries = service.entries()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        model.clear()
        var lastDay: LocalDate? = null
        for (e in entries) {
            val day = Instant.ofEpochMilli(e.playedAt).atZone(zone).toLocalDate()
            if (day != lastDay) {
                model.addElement(DayHeader(when (day) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    else -> day.format(dayFmt)
                }))
                lastDay = day
            }
            model.addElement(Song(e))
        }
        summary.text = if (entries.isEmpty()) "" else "${entries.size} / ${SongHistory.MAX_ENTRIES}"
        summary.toolTipText = "${entries.size} of the last ${SongHistory.MAX_ENTRIES} songs kept"
        clearLink.isVisible = entries.isNotEmpty()
    }

    private fun confirmClear() {
        val ok = MessageDialogBuilder.yesNo("Clear Song History", "Delete your Spotyy song history from the last 7 days?")
            .yesText("Clear")
            .noText("Cancel")
            .ask(this)
        if (ok) service.clear()
    }

    private inner class Renderer : ListCellRenderer<Row> {
        private val songPanel = JPanel(BorderLayout(JBUI.scale(8), 0))
        private val text = JPanel(BorderLayout())
        private val title = JBLabel()
        private val artist = JBLabel().apply { font = JBUI.Fonts.smallFont() }
        private val time = JBLabel().apply { font = JBUI.Fonts.smallFont() }
        private val dayLabel = JBLabel().apply {
            font = JBUI.Fonts.smallFont().asBold()
            border = JBUI.Borders.empty(10, 12, 4, 12)
        }

        init {
            text.isOpaque = false
            text.add(title, BorderLayout.NORTH)
            text.add(artist, BorderLayout.SOUTH)
            songPanel.border = JBUI.Borders.empty(4, 12)
            songPanel.add(text, BorderLayout.CENTER)
            songPanel.add(time, BorderLayout.EAST)
        }

        override fun getListCellRendererComponent(
            list: JList<out Row>, value: Row, index: Int, isSelected: Boolean, cellHasFocus: Boolean
        ): Component = when (value) {
            is DayHeader -> dayLabel.apply {
                text = value.label
                foreground = UIUtil.getContextHelpForeground()
            }
            is Song -> {
                val fg = UIUtil.getListForeground(isSelected, cellHasFocus)
                val dim = if (isSelected) fg else UIUtil.getContextHelpForeground()
                songPanel.background = UIUtil.getListBackground(isSelected, cellHasFocus)
                songPanel.isOpaque = true
                title.text = plain(value.entry.title)
                title.foreground = fg
                artist.text = plain(value.entry.artist.ifBlank { "Unknown artist" })
                artist.foreground = dim
                time.text = Instant.ofEpochMilli(value.entry.playedAt).atZone(ZoneId.systemDefault()).format(timeFmt)
                time.foreground = dim
                songPanel
            }
        }
    }

    /** Song metadata is untrusted: never let a title like "<html>…" be rendered as HTML. */
    private fun plain(s: String) = if (s.trimStart().startsWith("<html", ignoreCase = true)) " $s" else s

    override fun dispose() {
        refreshTimer.stop()
        unsubscribe()
    }
}

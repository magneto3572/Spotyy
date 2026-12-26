package com.magneto.spotyy.toolwindow

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.ContentFactory

/**
 * The "Spotyy" side panel (right edge). One click on its stripe button opens or closes it.
 * Tabs: Lyrics (synced where the OS reports position) and History (last 7 days).
 * The status bar widget is untouched; this panel only reads the state it already polls.
 */
class SpotyyToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val factory = ContentFactory.getInstance()
        // ⓘ in the panel's title bar opens the "How to use Spotyy" guide
        ActionManager.getInstance().getAction("Spotyy.ShowGuide")?.let { toolWindow.setTitleActions(listOf(it)) }

        val lyrics = LyricsPanel()
        factory.createContent(lyrics, LYRICS_TAB, false).also {
            it.isCloseable = false
            Disposer.register(it, lyrics)
            toolWindow.contentManager.addContent(it)
        }

        val history = HistoryPanel()
        factory.createContent(history, HISTORY_TAB, false).also {
            it.isCloseable = false
            Disposer.register(it, history)
            toolWindow.contentManager.addContent(it)
        }
    }

    companion object {
        const val TOOL_WINDOW_ID = "Spotyy"
        const val LYRICS_TAB = "Lyrics"
        const val HISTORY_TAB = "History"

        /** Opens the side panel on the Lyrics tab (Tools menu action and the What's New popup). */
        fun showLyrics(project: Project) {
            val tw = ToolWindowManager.getInstance(project).getToolWindow(TOOL_WINDOW_ID) ?: return
            tw.show {
                tw.contentManager.findContent(LYRICS_TAB)?.let { tw.contentManager.setSelectedContent(it) }
            }
        }
    }
}

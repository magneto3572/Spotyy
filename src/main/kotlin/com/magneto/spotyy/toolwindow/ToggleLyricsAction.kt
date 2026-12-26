package com.magneto.spotyy.toolwindow

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.wm.ToolWindowManager

/** Tools → Spotyy: Toggle Lyrics Panel. Opens the side panel on the Lyrics tab, or closes it. */
class ToggleLyricsAction : AnAction(), DumbAware {

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = e.project != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val tw = ToolWindowManager.getInstance(project).getToolWindow(SpotyyToolWindowFactory.TOOL_WINDOW_ID) ?: return
        if (tw.isVisible) tw.hide() else SpotyyToolWindowFactory.showLyrics(project)
    }
}

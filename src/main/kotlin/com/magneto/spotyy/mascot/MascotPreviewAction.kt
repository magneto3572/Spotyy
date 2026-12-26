package com.magneto.spotyy.mascot

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.ToggleAction
import com.intellij.openapi.project.DumbAware

/** Tools → Spotyy: Preview Mascot Dance. Makes the mascot (or your image) dance without music for 15 s (or until switched off), then it follows Spotify again. */
class MascotPreviewAction : ToggleAction(), DumbAware {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun isSelected(e: AnActionEvent) = MascotSettings.preview
    override fun setSelected(e: AnActionEvent, state: Boolean) { MascotSettings.preview = state }
    override fun update(e: AnActionEvent) {
        super.update(e)
        e.presentation.isEnabled = MascotSettings.enabled
    }
}

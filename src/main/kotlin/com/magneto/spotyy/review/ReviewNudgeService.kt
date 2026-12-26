package com.magneto.spotyy.review

import com.intellij.ide.BrowserUtil
import com.intellij.ide.util.PropertiesComponent
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.Project
import com.magneto.spotyy.history.SongHistoryService
import java.util.concurrent.TimeUnit

/**
 * Asks for a JetBrains Marketplace review exactly once, about a week after the user started
 * using Spotyy, and only if they've actually played music through it recently.
 */
object ReviewNudgeService {

    // Kept as-is from earlier versions so existing users' first-use dates are preserved.
    private const val INSTALL_DATE_KEY = "spotyy.install.date"
    private const val REVIEW_SHOWN_KEY = "spotyy.review.shown"
    const val DAYS_BEFORE_NUDGE = 7L

    /** Spotyy's Marketplace page (plugin id 27332), reviews tab. */
    const val MARKETPLACE_REVIEW_URL = "https://plugins.jetbrains.com/plugin/27332-spotyy/reviews"

    /** Pure decision, unit-tested. [hasListened]: Spotyy saw music playing in the last 7 days. */
    fun shouldShow(firstUseMs: Long?, nowMs: Long, alreadyShown: Boolean, hasListened: Boolean): Boolean {
        if (alreadyShown || firstUseMs == null || !hasListened) return false
        return TimeUnit.MILLISECONDS.toDays(nowMs - firstUseMs) >= DAYS_BEFORE_NUDGE
    }

    fun maybeShowReviewNudge(project: Project) {
        val props = PropertiesComponent.getInstance()
        val now = System.currentTimeMillis()

        // Synchronized + flag set before notifying: opening several projects at once must not
        // show the prompt twice.
        val show = synchronized(this) {
            if (props.getValue(INSTALL_DATE_KEY) == null) props.setValue(INSTALL_DATE_KEY, now.toString())
            val firstUse = props.getValue(INSTALL_DATE_KEY)?.toLongOrNull()
            val alreadyShown = props.getBoolean(REVIEW_SHOWN_KEY, false)
            if (alreadyShown) return
            val hasListened = try {
                SongHistoryService.getInstance().entries().isNotEmpty()
            } catch (_: Exception) {
                true // history unavailable: don't block the prompt on it
            }
            shouldShow(firstUse, now, alreadyShown, hasListened).also { if (it) props.setValue(REVIEW_SHOWN_KEY, true) }
        }
        if (show) showReviewNotification(project)
    }

    private fun showReviewNotification(project: Project) {
        val notification = Notification(
            "Spotyy",
            "Enjoying Spotyy?",
            "If Spotyy is keeping you in the zone, a quick review on the JetBrains Marketplace would mean a lot!",
            NotificationType.INFORMATION
        )

        notification.addAction(object : NotificationAction("Leave a Review") {
            override fun actionPerformed(e: AnActionEvent, n: Notification) {
                BrowserUtil.browse(MARKETPLACE_REVIEW_URL)
                n.expire()
            }
        })

        // The prompt is already recorded as shown, so this (like closing the balloon) is permanent.
        notification.addAction(object : NotificationAction("Don't Show Again") {
            override fun actionPerformed(e: AnActionEvent, n: Notification) {
                PropertiesComponent.getInstance().setValue(REVIEW_SHOWN_KEY, true)
                n.expire()
            }
        })

        notification.notify(project)
    }
}

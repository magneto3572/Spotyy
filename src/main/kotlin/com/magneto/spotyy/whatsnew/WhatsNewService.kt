package com.magneto.spotyy.whatsnew

import com.intellij.ide.util.PropertiesComponent
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.magneto.spotyy.toolwindow.SpotyyToolWindowFactory

/**
 * "Spotyy updated" popup: shown once per plugin version, the first time an updated Spotyy runs.
 * Fresh installs don't see it (they get the onboarding dialog); the version is only recorded.
 *
 * Update [NOTES] for each release that should announce something. Leave it blank to stay quiet.
 */
object WhatsNewService {

    const val LAST_SEEN_KEY = "spotyy.whatsnew.version"
    /** Separate sticky group so the popup stays until the user closes it. */
    const val GROUP_ID = "Spotyy Updates"

    const val TITLE = "Spotyy updated"
    const val NOTES = "New: synced lyrics in 11 scripts, dancing mascots, song history and a How to Use guide."

    /** Keys earlier Spotyy versions always wrote: their presence means this is an update, not a fresh install. */
    private val EXISTING_USER_KEYS = listOf("spotyy.install.date", "spotyy.onboarding.shown", "spotyy.onboarding.shown.windows")

    /** Pure decision, unit-tested. */
    fun shouldShow(lastSeenVersion: String?, currentVersion: String?, existingUser: Boolean, notes: String = NOTES): Boolean =
        !currentVersion.isNullOrBlank() && notes.isNotBlank() && lastSeenVersion != currentVersion && existingUser

    /**
     * Must run before anything that writes the existing-user keys for the first time
     * (ReviewNudgeService records the install date). Returns true if the popup was shown.
     */
    /**
     * This plugin's version, from the `<version>` the build writes into our own META-INF/plugin.xml.
     * Read from the jar rather than through PluginManager, whose lookups are internal API in 2026.2.
     */
    internal fun installedVersion(): String? = runCatching {
        // several jars on the class path can carry a plugin.xml: take the one with our id
        WhatsNewService::class.java.classLoader.getResources("META-INF/plugin.xml").asSequence()
            .map { url -> url.openStream().use { it.reader(Charsets.UTF_8).readText() } }
            .firstOrNull { it.contains("<id>$PLUGIN_ID</id>") }
            ?.let { VERSION_TAG.find(it)?.groupValues?.get(1)?.trim() }
    }.getOrNull()

    private const val PLUGIN_ID = "com.github.magneto3572.spotyy"
    private val VERSION_TAG = Regex("<version>([^<]+)</version>")

    fun maybeShow(project: Project): Boolean {
        val props = PropertiesComponent.getInstance()
        val current = installedVersion() ?: return false
        // Synchronized + recorded before notifying: several projects opening at once show it once.
        val show = synchronized(this) {
            val lastSeen = props.getValue(LAST_SEEN_KEY)
            if (lastSeen == current) return false
            val existingUser = EXISTING_USER_KEYS.any { props.getValue(it) != null }
            props.setValue(LAST_SEEN_KEY, current)
            shouldShow(lastSeen, current, existingUser)
        }
        if (show) ApplicationManager.getApplication().invokeLater { if (!project.isDisposed) notify(project) }
        return show
    }

    fun notify(project: Project) {
        Notification(GROUP_ID, TITLE, NOTES, NotificationType.INFORMATION).apply {
            addAction(object : NotificationAction("Open Lyrics Panel") {
                override fun actionPerformed(e: AnActionEvent, n: Notification) {
                    SpotyyToolWindowFactory.showLyrics(project)
                    n.expire()
                }
            })
            addAction(object : NotificationAction("How to Use") {
                override fun actionPerformed(e: AnActionEvent, n: Notification) {
                    com.magneto.spotyy.help.SpotyyGuide.show(project)
                    n.expire()
                }
            })
        }.notify(project)
    }
}

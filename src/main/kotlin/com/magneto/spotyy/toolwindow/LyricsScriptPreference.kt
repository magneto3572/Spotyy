package com.magneto.spotyy.toolwindow

import com.intellij.ide.util.PropertiesComponent
import com.magneto.spotyy.lyrics.script.LyricsScript
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The lyrics script the user picked, saved application-wide so it survives IDE restarts and
 * applies to every open project window at once.
 */
object LyricsScriptPreference {

    private const val KEY = "spotyy.lyrics.script"
    private val listeners = CopyOnWriteArrayList<(LyricsScript) -> Unit>()

    fun get(): LyricsScript = LyricsScript.fromName(PropertiesComponent.getInstance().getValue(KEY))

    /** Saves the choice and notifies every lyrics panel. Call on the EDT. */
    fun set(script: LyricsScript) {
        PropertiesComponent.getInstance().setValue(KEY, script.name, LyricsScript.ORIGINAL.name)
        listeners.forEach { it(script) }
    }

    /** Listener runs on the EDT. Returns an unregister function. */
    fun addListener(listener: (LyricsScript) -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }
}

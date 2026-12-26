package com.magneto.spotyy.history

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.RoamingType
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.annotations.XCollection
import com.magneto.spotyy.nowplaying.TrackMeta
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Application-wide 7-day song history, saved to `spotyy-history.xml` in the IDE config folder.
 * Roaming is disabled: listening history stays on this machine and is never synced.
 */
@Service(Service.Level.APP)
@State(name = "SpotyySongHistory", storages = [Storage("spotyy-history.xml", roamingType = RoamingType.DISABLED)])
class SongHistoryService : PersistentStateComponent<SongHistoryService.PersistedState> {

    class PersistedState {
        @get:XCollection
        var entries: MutableList<HistoryEntry> = mutableListOf()
    }

    private val lock = Any()
    private var history = SongHistory()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    override fun getState(): PersistedState = synchronized(lock) {
        history.prune(System.currentTimeMillis())
        PersistedState().also { it.entries = history.snapshot().toMutableList() }
    }

    override fun loadState(state: PersistedState) = synchronized(lock) {
        history = SongHistory(state.entries.filter { it.title.isNotBlank() && it.playedAt > 0 })
        history.prune(System.currentTimeMillis())
        Unit
    }

    /** Called from the playback poll (background thread). */
    fun observe(track: TrackMeta?, isPlaying: Boolean) {
        val changed = synchronized(lock) { history.observe(track, isPlaying, System.currentTimeMillis()) }
        if (changed) fireChanged()
    }

    /** Newest first, with anything older than 7 days already removed. */
    fun entries(): List<HistoryEntry> = synchronized(lock) {
        history.prune(System.currentTimeMillis())
        history.newestFirst()
    }

    fun clear() {
        synchronized(lock) { history.clear() }
        fireChanged()
    }

    /** Listener runs on the EDT. Returns a function that unregisters it. */
    fun addListener(listener: () -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }

    private fun fireChanged() {
        ApplicationManager.getApplication().invokeLater { listeners.forEach { it() } }
    }

    companion object {
        fun getInstance(): SongHistoryService =
            ApplicationManager.getApplication().getService(SongHistoryService::class.java)
    }
}

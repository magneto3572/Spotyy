package com.magneto.spotyy.history

import com.intellij.util.xmlb.annotations.Tag
import com.intellij.util.xmlb.annotations.Transient
import com.magneto.spotyy.nowplaying.TrackMeta
import java.util.concurrent.TimeUnit

/** One played song. Mutable vars + no-arg constructor so IntelliJ's XmlSerializer can persist it. */
@Tag("song")
class HistoryEntry() {
    var title: String = ""
    var artist: String = ""
    /** Epoch millis when the song started being heard. */
    var playedAt: Long = 0L

    constructor(title: String, artist: String, playedAt: Long) : this() {
        this.title = title
        this.artist = artist
        this.playedAt = playedAt
    }

    @get:Transient
    val key: String get() = TrackMeta(artist, title).key
}

/**
 * The song log: the last [MAX_ENTRIES] songs from the past 7 days, independent of persistence and the IDE so it can be unit-tested.
 * Entries are kept oldest-first. Not thread-safe by itself; [SongHistoryService] synchronizes.
 */
class SongHistory(initial: List<HistoryEntry> = emptyList()) {

    companion object {
        val RETENTION_MS: Long = TimeUnit.DAYS.toMillis(7)
        /** A restart while the same song keeps playing shouldn't log it twice. */
        val SAME_SONG_WINDOW_MS: Long = TimeUnit.MINUTES.toMillis(15)
        /** Only the most recent songs are kept; older ones drop off as new ones are played. Same in VS Code. */
        const val MAX_ENTRIES = 50
    }

    private val entries = initial.sortedBy { it.playedAt }.takeLast(MAX_ENTRIES).toMutableList()

    /** Key of the last song seen playing in this session, so pause/resume isn't a new entry. */
    private var lastSeenKey: String? = null

    /**
     * Feed one playback observation. Records a new entry when a different song starts playing.
     * Returns true if the history changed (an entry was added or old ones were pruned).
     */
    fun observe(track: TrackMeta?, isPlaying: Boolean, now: Long): Boolean {
        var changed = prune(now)
        if (track == null || !isPlaying || track.title.isBlank()) return changed

        val key = track.key
        if (key == lastSeenKey) return changed
        lastSeenKey = key

        val last = entries.lastOrNull()
        if (last != null && last.key == key && now - last.playedAt < SAME_SONG_WINDOW_MS) return changed

        entries += HistoryEntry(track.title, track.artist, now)
        if (entries.size > MAX_ENTRIES) entries.subList(0, entries.size - MAX_ENTRIES).clear()
        changed = true
        return changed
    }

    /** Drops entries older than 7 days. Returns true if anything was removed. */
    fun prune(now: Long): Boolean {
        val cutoff = now - RETENTION_MS
        return entries.removeAll { it.playedAt < cutoff }
    }

    fun clear() {
        entries.clear()
        lastSeenKey = null
    }

    /** Newest first. */
    fun newestFirst(): List<HistoryEntry> = entries.asReversed().toList()

    fun snapshot(): List<HistoryEntry> = entries.toList()
}

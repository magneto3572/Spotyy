package com.magneto.spotyy.nowplaying

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.magneto.spotyy.history.SongHistoryService
import com.magneto.spotyy.spotify.SpotifyLinuxService
import com.magneto.spotyy.spotify.SpotifyMacService
import com.magneto.spotyy.spotify.SpotifyServiceFactory
import com.magneto.spotyy.spotify.SpotifyState
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shares the playback state the status bar widget already polls every 3 s with the side panel
 * (lyrics) and the song history, so they add no extra AppleScript / D-Bus / PowerShell calls.
 *
 * If nothing has published recently (e.g. the user hid the status bar widget) and the side panel
 * is open, [refreshIfStale] polls the platform service itself on a pooled thread.
 */
object NowPlayingService {

    private val logger = Logger.getInstance(NowPlayingService::class.java)

    /** A playback sample and the wall-clock time it was taken, for position interpolation. */
    data class Snapshot(val state: SpotifyState, val track: TrackMeta?, val sampledAt: Long) {
        /** Best estimate of the current playback position, advancing between 3 s samples while playing. */
        fun estimatedPositionMs(now: Long = System.currentTimeMillis()): Long {
            val base = state.positionMs
            if (!state.isPlaying) return base
            val est = base + (now - sampledAt)
            return if (state.durationMs > 0) est.coerceAtMost(state.durationMs) else est
        }
    }

    /**
     * Whether the OS reports a playback position we can sync lyrics to. Windows SMTC only refreshes
     * Spotify's timeline sporadically, so Windows gets plain (unsynced) lyrics.
     */
    val positionSyncSupported: Boolean by lazy {
        !System.getProperty("os.name").lowercase().contains("windows")
    }

    /**
     * Why Spotyy can't read Spotify even though it may be running, or null if nothing is blocking it.
     * Lets the side panel show the real fix instead of "Spotify isn't running".
     */
    fun accessProblem(): String? = when (val s = SpotifyServiceFactory.instance) {
        is SpotifyMacService -> if (s.automationPermissionBlocked)
            "macOS is blocking the IDE from reading Spotify. Allow it in System Settings → Privacy & Security → Automation, then restart the IDE." else null
        is SpotifyLinuxService -> if (s.snapPermissionBlocked)
            "The Snap version of Spotify blocks access from the IDE. Install Spotify from the official package (the Spotyy notification has the commands)." else null
        else -> null
    }

    @Volatile var latest: Snapshot? = null
        private set

    private val listeners = CopyOnWriteArrayList<(Snapshot) -> Unit>()
    private val polling = AtomicBoolean(false)

    /** Called from a background thread with every fresh poll result. */
    fun publish(state: SpotifyState) {
        val track = if (state.isRunning) TrackMeta.parse(state.trackInfo) else null
        val snap = Snapshot(state, track, System.currentTimeMillis())
        latest = snap
        try {
            SongHistoryService.getInstance().observe(track, state.isRunning && state.isPlaying)
        } catch (e: Exception) {
            logger.warn("Spotyy: failed to record song history", e)
        }
        listeners.forEach { l ->
            try { l(snap) } catch (e: Exception) { logger.warn("Spotyy: now-playing listener failed", e) }
        }
    }

    /** Listener is called on the publishing (background) thread. Returns an unregister function. */
    fun addListener(listener: (Snapshot) -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }

    /** Polls Spotify on a pooled thread if the last sample is older than [maxAgeMs]. Never blocks the caller. */
    fun refreshIfStale(maxAgeMs: Long = 4_500) {
        val last = latest
        if (last != null && System.currentTimeMillis() - last.sampledAt < maxAgeMs) return
        if (!polling.compareAndSet(false, true)) return
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                publish(SpotifyServiceFactory.instance.getCurrentTrack())
            } catch (e: Exception) {
                logger.warn("Spotyy: now-playing poll failed", e)
            } finally {
                polling.set(false)
            }
        }
    }
}

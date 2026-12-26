package com.magneto.spotyy.history

import com.magneto.spotyy.nowplaying.TrackMeta
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class SongHistoryTest {

    private val day = TimeUnit.DAYS.toMillis(1)
    private val min = TimeUnit.MINUTES.toMillis(1)
    private val t0 = 1_800_000_000_000L
    private val a = TrackMeta("Coldplay", "Yellow")
    private val b = TrackMeta("Daft Punk", "One More Time")

    @Test
    fun `records each song change once, newest first`() {
        val h = SongHistory()
        assertTrue(h.observe(a, true, t0))
        assertFalse(h.observe(a, true, t0 + 3_000))   // same song, next poll
        assertTrue(h.observe(b, true, t0 + 4 * min))
        assertEquals(listOf("One More Time", "Yellow"), h.newestFirst().map { it.title })
        assertEquals(t0, h.newestFirst()[1].playedAt)
        assertEquals("Coldplay", h.newestFirst()[1].artist)
    }

    @Test
    fun `pause and resume of the same song is not a new entry`() {
        val h = SongHistory()
        h.observe(a, true, t0)
        h.observe(a, false, t0 + min)
        h.observe(a, true, t0 + 2 * min)
        assertEquals(1, h.newestFirst().size)
    }

    @Test
    fun `paused, stopped or blank tracks are not recorded`() {
        val h = SongHistory()
        assertFalse(h.observe(a, false, t0))
        assertFalse(h.observe(null, true, t0))
        assertFalse(h.observe(TrackMeta("x", " "), true, t0))
        assertTrue(h.newestFirst().isEmpty())
    }

    @Test
    fun `same song again after another song is recorded again`() {
        val h = SongHistory()
        h.observe(a, true, t0)
        h.observe(b, true, t0 + 4 * min)
        h.observe(a, true, t0 + 8 * min)
        assertEquals(3, h.newestFirst().size)
    }

    @Test
    fun `IDE restart mid-song does not duplicate, but the next day does record`() {
        val persisted = listOf(HistoryEntry("Yellow", "Coldplay", t0))
        val restarted = SongHistory(persisted)
        assertFalse(restarted.observe(a, true, t0 + 2 * min))
        val nextDay = SongHistory(persisted)
        assertTrue(nextDay.observe(a, true, t0 + day))
    }

    @Test
    fun `entries older than 7 days are removed automatically`() {
        val h = SongHistory(listOf(HistoryEntry("Old", "X", t0 - 8 * day), HistoryEntry("Recent", "Y", t0 - 6 * day)))
        assertTrue(h.prune(t0))
        assertEquals(listOf("Recent"), h.newestFirst().map { it.title })
        // observe() prunes too, even when it doesn't record anything
        assertTrue(h.observe(null, false, t0 + 2 * day))
        assertTrue(h.newestFirst().isEmpty())
    }

    @Test
    fun `clear empties history and allows recording the current song again`() {
        val h = SongHistory()
        h.observe(a, true, t0)
        h.clear()
        assertTrue(h.newestFirst().isEmpty())
        assertTrue(h.observe(a, true, t0 + 20 * min))
    }

    @Test
    fun `only the last 50 songs are kept`() {
        val h = SongHistory()
        val t0 = 1_700_000_000_000L
        for (i in 0 until 60) h.observe(TrackMeta("Artist", "Song $i"), true, t0 + i * 60_000L)
        val list = h.newestFirst()
        assertEquals(SongHistory.MAX_ENTRIES, list.size)
        assertEquals(50, list.size)
        assertEquals("Song 59", list.first().title)
        assertEquals("Song 10", list.last().title)
        // an older, larger saved history is trimmed when loaded
        val loaded = SongHistory((0 until 80).map { HistoryEntry("S$it", "", t0 + it) })
        assertEquals(50, loaded.snapshot().size)
        assertEquals("S79", loaded.newestFirst().first().title)
    }
}

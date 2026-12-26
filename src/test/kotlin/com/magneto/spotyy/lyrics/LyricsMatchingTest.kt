package com.magneto.spotyy.lyrics

import org.junit.Assert.*
import org.junit.Test

class LyricsMatchingTest {

    private fun rec(title: String, artist: String, dur: Double, synced: Boolean = true, plain: Boolean = true, instrumental: Boolean = false) =
        LrcRecord(title, artist, dur, instrumental, if (synced) "[00:01.00]x" else null, if (plain) "x" else null)

    @Test
    fun `cleanTitle strips remaster, live and feat decorations`() {
        assertEquals("Here Comes the Sun", LyricsMatching.cleanTitle("Here Comes the Sun - Remastered 2019"))
        assertEquals("Song", LyricsMatching.cleanTitle("Song (feat. Someone)"))
        assertEquals("Song", LyricsMatching.cleanTitle("Song [Live at Wembley]"))
        assertEquals("Song (Interlude)", LyricsMatching.cleanTitle("Song (Interlude)"))
    }

    @Test
    fun `primaryArtist takes the first credited artist`() {
        assertEquals("Daft Punk", LyricsMatching.primaryArtist("Daft Punk, Pharrell Williams"))
        assertEquals("Simon", LyricsMatching.primaryArtist("Simon & Garfunkel"))
        assertEquals("Coldplay", LyricsMatching.primaryArtist("Coldplay"))
    }

    @Test
    fun `prefers synced lyrics with the closest duration`() {
        val best = LyricsMatching.pickBest(
            listOf(rec("Yellow", "Coldplay", 280.0), rec("Yellow", "Coldplay", 268.0, synced = false), rec("Yellow", "Coldplay", 271.0)),
            "Yellow", "Coldplay", 269.0
        )
        assertEquals(271.0, best!!.durationSec, 0.0)
    }

    @Test
    fun `rejects wrong song, wrong artist and far-off duration`() {
        assertNull(LyricsMatching.pickBest(listOf(rec("Fix You", "Coldplay", 269.0)), "Yellow", "Coldplay", 269.0))
        assertNull(LyricsMatching.pickBest(listOf(rec("Yellow", "Someone Else", 269.0)), "Yellow", "Coldplay", 269.0))
        assertNull(LyricsMatching.pickBest(listOf(rec("Yellow", "Coldplay", 400.0)), "Yellow", "Coldplay", 269.0))
        assertNull(LyricsMatching.pickBest(emptyList(), "Yellow", "Coldplay", 269.0))
    }

    @Test
    fun `unknown duration still matches by title and artist`() {
        assertNotNull(LyricsMatching.pickBest(listOf(rec("Yellow", "Coldplay", 400.0)), "Yellow - Remastered", "Coldplay", 0.0))
    }
}

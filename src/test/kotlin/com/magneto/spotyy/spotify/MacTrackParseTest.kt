package com.magneto.spotyy.spotify

import org.junit.Assert.*
import org.junit.Test

/** Parsing of the macOS AppleScript poll result (no osascript needed). */
class MacTrackParseTest {

    @Test
    fun `parses a normal result`() {
        val s = SpotifyMacService.parseCurrentTrack("1|playing|65|Faheem Abdullah - Ishq|83.5|229000")
        assertTrue(s.isRunning)
        assertTrue(s.isPlaying)
        assertEquals(65, s.volume)
        assertEquals("Faheem Abdullah - Ishq", s.trackInfo)
        assertEquals(83_500L, s.positionMs)
        assertEquals(229_000L, s.durationMs)
    }

    @Test
    fun `accepts a decimal comma from European region settings`() {
        // Without this the position was 0 on such Macs and the karaoke highlight never moved.
        assertEquals(83_500L, SpotifyMacService.parseCurrentTrack("1|playing|65|A - B|83,5|229000").positionMs)
    }

    @Test
    fun `keeps non-latin track names intact`() {
        assertEquals("فہیم عبداللہ - عشق", SpotifyMacService.parseCurrentTrack("1|paused|50|فہیم عبداللہ - عشق|0|0").trackInfo)
    }

    @Test
    fun `not running and garbage results are safe`() {
        assertFalse(SpotifyMacService.parseCurrentTrack("0|stopped|50||0|0").isRunning)
        assertFalse(SpotifyMacService.parseCurrentTrack("garbage").isRunning)
        assertEquals(0L, SpotifyMacService.parseCurrentTrack("1|playing|50|A - B|abc|xyz").positionMs)
    }
}

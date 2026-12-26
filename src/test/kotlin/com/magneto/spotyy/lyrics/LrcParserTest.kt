package com.magneto.spotyy.lyrics

import org.junit.Assert.*
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses standard LRCLIB synced lyrics`() {
        val lines = LrcParser.parse("[00:33.44] Look at the stars\n[00:36.18] Look how they shine for you\n[01:02.5] x\n[02:03] y")
        assertEquals(4, lines.size)
        assertEquals(LyricLine(33_440, "Look at the stars"), lines[0])
        assertEquals(36_180, lines[1].timeMs)
        assertEquals(62_500, lines[2].timeMs)
        assertEquals(123_000, lines[3].timeMs)
    }

    @Test
    fun `handles three-digit fractions, multiple stamps, metadata and blank lines`() {
        val lines = LrcParser.parse("[ar:Artist]\n[ti:Song]\n\n[00:10.123]one\n[00:20.00][00:05.00]chorus\n[00:30.00]")
        assertEquals(listOf(5_000L, 10_123L, 20_000L, 30_000L), lines.map { it.timeMs })
        assertEquals("chorus", lines[0].text)
        assertEquals("", lines[3].text) // instrumental break keeps its slot
    }

    @Test
    fun `applies offset tag`() {
        val lines = LrcParser.parse("[offset:+500]\n[00:10.00]a")
        assertEquals(9_500, lines.single().timeMs)
    }

    @Test
    fun `null, blank and garbage input give empty list`() {
        assertTrue(LrcParser.parse(null).isEmpty())
        assertTrue(LrcParser.parse("   ").isEmpty())
        assertTrue(LrcParser.parse("just plain text\nno stamps").isEmpty())
    }

    @Test
    fun `indexAt finds the line currently being sung`() {
        val lines = LrcParser.parse("[00:10.00]a\n[00:20.00]b\n[00:30.00]c")
        assertEquals(-1, LrcParser.indexAt(lines, 5_000))
        assertEquals(0, LrcParser.indexAt(lines, 10_000))
        assertEquals(0, LrcParser.indexAt(lines, 19_999))
        assertEquals(1, LrcParser.indexAt(lines, 20_000))
        assertEquals(2, LrcParser.indexAt(lines, 999_999))
        assertEquals(-1, LrcParser.indexAt(emptyList(), 1_000))
    }

    @Test
    fun `toPlain strips timestamps`() {
        assertEquals("a\nb", LrcParser.toPlain(LrcParser.parse("[00:01.00]a\n[00:02.00]b")))
    }
}

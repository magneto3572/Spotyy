package com.magneto.spotyy.nowplaying

import org.junit.Assert.*
import org.junit.Test

class TrackMetaTest {

    @Test
    fun `splits on the first separator so titles keep their dashes`() {
        assertEquals(TrackMeta("The Beatles", "Let It Be - Remastered 2009"), TrackMeta.parse("The Beatles - Let It Be - Remastered 2009"))
    }

    @Test
    fun `title only when there is no artist`() {
        assertEquals(TrackMeta("", "Podcast Episode"), TrackMeta.parse("Podcast Episode"))
        assertEquals(TrackMeta("", "Artist"), TrackMeta.parse("Artist - "))
    }

    @Test
    fun `blank gives null`() {
        assertNull(TrackMeta.parse(null))
        assertNull(TrackMeta.parse("  "))
    }

    @Test
    fun `key ignores case and surrounding spaces`() {
        assertEquals(TrackMeta.parse("Coldplay - Yellow")!!.key, TrackMeta.parse(" coldplay - YELLOW ")!!.key)
    }
}

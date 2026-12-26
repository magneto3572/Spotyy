package com.magneto.spotyy.help

import com.magneto.spotyy.lyrics.script.LyricsScript
import com.magneto.spotyy.mascot.MascotCharacter
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotyyGuideTest {
    @Test
    fun `guide lists every script, every character and the history limit`() {
        val html = SpotyyGuide.html()
        LyricsScript.entries.filter { it != LyricsScript.ORIGINAL }.forEach { assertTrue(it.label, html.contains(it.label)) }
        MascotCharacter.entries.forEach { assertTrue(it.displayName, html.contains(it.displayName)) }
        assertTrue(html.contains("last 50 songs"))
    }
}

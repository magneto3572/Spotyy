package com.magneto.spotyy.lyrics.script

import org.junit.Assert.assertEquals
import org.junit.Test

class IndicScriptsTest {

    private fun conv(line: String, target: LyricsScript) = Transliterator.convert(listOf(line), target).single()

    @Test
    fun `hindi lyrics in every indian script`() {
        val line = "तुम ही हो"
        assertEquals("তুম হী হো", conv(line, LyricsScript.BENGALI))
        assertEquals("ਤੁਮ ਹੀ ਹੋ", conv(line, LyricsScript.GURMUKHI))
        assertEquals("તુમ હી હો", conv(line, LyricsScript.GUJARATI))
        assertEquals("ତୁମ ହୀ ହୋ", conv(line, LyricsScript.ODIA))
        // Dravidian scripts mark the silent final consonant with a virama (or a Malayalam chillu / anusvara)
        assertEquals("தும் ஹீ ஹோ", conv(line, LyricsScript.TAMIL))
        assertEquals("తుమ్ హీ హో", conv(line, LyricsScript.TELUGU))
        assertEquals("ತುಮ್ ಹೀ ಹೋ", conv(line, LyricsScript.KANNADA))
        assertEquals("തും ഹീ ഹോ", conv(line, LyricsScript.MALAYALAM))
        assertEquals("ദിൽ", conv("दिल", LyricsScript.MALAYALAM))
    }

    @Test
    fun `urdu and roman hindi reach the other scripts too`() {
        assertEquals("தில்", conv("دل", LyricsScript.TAMIL))
        val roman = listOf("Main tujhko dil de baitha", "Tere bina kya wajood mera", "Hum tere bin ab reh nahi sakte")
        assertEquals("ਮੈਂ ਤੁਝਕੋ ਦਿਲ ਦੇ ਬੈਠਾ", Transliterator.convert(roman, LyricsScript.GURMUKHI).first())
        // English songs are never touched
        assertEquals("I don't wanna live forever", conv("I don't wanna live forever", LyricsScript.TELUGU))
    }

    @Test
    fun `indian scripts in roman`() {
        assertEquals("Main tainoon piaar karda haan", conv("ਮੈਂ ਤੈਨੂੰ ਪਿਆਰ ਕਰਦਾ ਹਾਂ", LyricsScript.ROMAN))
        assertEquals("Pakka yaar", conv("ਪੱਕਾ ਯਾਰ", LyricsScript.ROMAN))
        assertEquals("Prema nenu ninnu", conv("ప్రేమ నేను నిన్ను", LyricsScript.ROMAN)) // Telugu keeps its final vowels
        assertEquals("Naan unnai kaatalikkiren", conv("நான் உன்னை காதலிக்கிறேன்", LyricsScript.ROMAN))
        assertEquals("Ente", conv("എന്റെ", LyricsScript.ROMAN))
        assertEquals("Hun tane prem karun chhun", conv("હું તને પ્રેમ કરું છું", LyricsScript.ROMAN))
        assertEquals("Aami tomaake bhaalobaasi", conv("আমি তোমাকে ভালোবাসি", LyricsScript.ROMAN))
        assertEquals("Tumi 3", conv("তুমি ৩", LyricsScript.ROMAN)) // Indian digits become 0-9 in Roman
    }

    @Test
    fun `script spelling rules`() {
        assertEquals("ਰੰਗ ਪੱਕਾ ਇਸ਼ਕ", conv("रंग पक्का इश्क़", LyricsScript.GURMUKHI)) // tippi, addak, no stray virama/nukta
        assertEquals("পিয়া", conv("पिया", LyricsScript.BENGALI)) // y sound as য়
        assertEquals("ପିୟା", conv("पिया", LyricsScript.ODIA))
        assertEquals("ক্যা", conv("क्या", LyricsScript.BENGALI)) // ya-phala stays য
        assertEquals("கானா", conv("गाना", LyricsScript.TAMIL)) // Tamil has one letter for k/kh/g/gh
    }

    @Test
    fun `same script is left as it is and line count never changes`() {
        val lines = listOf("ਮੈਂ ਤੈਨੂੰ", "", "♪", "তুমি")
        assertEquals(lines.take(3) + "ਤੁਮਿ", Transliterator.convert(lines, LyricsScript.GURMUKHI))
        assertEquals(4, Transliterator.convert(lines, LyricsScript.TAMIL).size)
    }
}

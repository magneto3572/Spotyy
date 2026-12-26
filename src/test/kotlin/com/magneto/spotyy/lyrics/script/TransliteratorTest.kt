package com.magneto.spotyy.lyrics.script

import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer
import kotlin.random.Random

/** Fixture lines are real LRCLIB lyrics (Ishq / Tum Hi Ho / Kesariya / Tajdar-e-Haram). */
class TransliteratorTest {

    private fun roman(vararg l: String) = Transliterator.convert(l.toList(), LyricsScript.ROMAN)
    private fun deva(vararg l: String) = Transliterator.convert(l.toList(), LyricsScript.DEVANAGARI).map { nfc(it) }
    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    // ── Urdu ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `urdu to roman hindi keeps the same words`() {
        assertEquals(
            listOf(
                "Main \"dil\" likhoon, tu dil thaame",
                "Main \"neend\" kahoon, tu so jaaye",
                "Mere shaane par sar rakhe tu",
                "Tujhe chain zara sa ho jaaye",
                "Phir sheen likhoon, teri neend ude"
            ),
            roman(
                "میں \"دل\" لکھوں، تُو دل تھامے",
                "میں \"نیند\" کہوں، تُو سو جائے",
                "میرے شانے پر سر رکھے تُو",
                "تجھے چین زرا سا ہو جائے",
                "پھر شین لکھوں، تیری نیند اُڑے"
            )
        )
    }

    @Test
    fun `urdu to devanagari`() {
        assertEquals(
            listOf(nfc("मैं \"दिल\" लिखूँ, तू दिल थामे"), nfc("जब क़ाफ़ लिखूँ, तुझे कुछ कुछ हो")),
            deva("میں \"دل\" لکھوں، تُو دل تھامے", "جب قاف لکھوں، تجھے کچھ کچھ ہو")
        )
    }

    @Test
    fun `urdu main vs mein is decided by context`() {
        assertEquals("Main dil likhoon", roman("میں دل لکھوں").single())          // start of line: "I"
        assertEquals("Qismat mein meri", roman("قسمت میں مری").single())          // after a noun: "in"
        assertEquals("Jo main kahoon", roman("جو میں کہوں").single())             // after "jo": "I"
    }

    @Test
    fun `urdu izafat and words outside the lexicon`() {
        assertEquals("Taajdaar-e haram", roman("تاجدارِ حرم").single())
        // Not in the lexicon: rules give a readable guess and never crash.
        val guess = roman("ساحلوں پرندوں").single()
        assertTrue(guess, guess.isNotBlank() && guess.all { it.isLetter() || it == ' ' })
    }

    // ── Devanagari ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `devanagari to roman hindi follows common lyric spelling`() {
        assertEquals(
            listOf(
                "Hum tere bin ab reh nahi sakte",
                "Tere bina kya wajood mera?",
                "Toh khud se hi ho jaayenge juda",
                "Rang jaaun jo main haath lagaaun",
                "Din beete saara teri fikr mein"
            ),
            roman(
                "हम तेरे बिन अब रह नहीं सकते",
                "तेरे बिना क्या वजूद मेरा?",
                "तो ख़ुद से ही हो जाएँगे जुदा",
                "रंग जाऊँ जो मैं हाथ लगाऊँ",
                "दिन बीते सारा तेरी फ़िक्र में"
            )
        )
    }

    @Test
    fun `schwa deletion`() {
        assertEquals(listOf("Kamal", "Dekhna", "Samajhna", "Zindagi", "Dhadkan"), roman("कमल", "देखना", "समझना", "ज़िंदगी", "धड़कन"))
    }

    @Test
    fun `mixed devanagari and english line keeps the english`() {
        assertEquals("Jaane kitnon ki love storiyaan", roman("जाने कितनों की love storiyaan").single())
    }

    // ── Roman ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `roman hindi song to devanagari`() {
        val song = listOf("Hum tere bin ab reh nahi sakte", "Tere bina kya wajood mera", "Tujhse juda agar ho jaayenge", "Toh khud se hi ho jaayenge juda")
        assertEquals(
            listOf("हम तेरे बिन अब रह नहीं सकते", "तेरे बिना क्या वजूद मेरा", "तुझसे जुदा अगर हो जाएँगे", "तो ख़ुद से ही हो जाएँगे जुदा").map(::nfc),
            deva(*song.toTypedArray())
        )
    }

    @Test
    fun `english words inside a roman hindi song stay english`() {
        val out = deva("Kar di hain husn ki khaali tijoriyaan", "Jaane kitnon ki love storiyan", "Mera dil, oh baby, tera hai")
        assertEquals(nfc("कर दी हैं हुस्न की ख़ाली तिजोरियाँ"), out[0])
        assertTrue(out[1], out[1].contains("love"))
        assertTrue(out[2], out[2].contains("oh baby"))
    }

    @Test
    fun `english lyrics are never changed`() {
        val english = listOf("Look at the stars", "Look how they shine for you", "And everything you do", "Yeah, they were all yellow")
        for (s in LyricsScript.entries) assertEquals(s.name, english, Transliterator.convert(english, s))
        assertFalse(Transliterator.isRomanHindi(english))
    }

    @Test
    fun `roman stays roman and devanagari stays devanagari`() {
        assertEquals(listOf("Tum hi ho"), Transliterator.convert(listOf("Tum hi ho"), LyricsScript.ROMAN))
        assertEquals(listOf("तुम ही हो"), Transliterator.convert(listOf("तुम ही हो"), LyricsScript.DEVANAGARI))
    }

    // ── Invariants ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `original returns lyrics untouched`() {
        val l = listOf("میں دل لکھوں", "हम तेरे", "Tum hi ho", "")
        assertSame(l, Transliterator.convert(l, LyricsScript.ORIGINAL))
    }

    @Test
    fun `line count, blank lines and punctuation are preserved`() {
        val src = listOf("میں \"آ\" لکھوں، تُو آ جائے", "", "♪", "चैन भी, मेरा दर्द भी।", "(اوہ)")
        for (s in LyricsScript.entries) assertEquals(src.size, Transliterator.convert(src, s).size)
        val r = roman(*src.toTypedArray())
        assertEquals("Main \"aa\" likhoon, tu aa jaaye", r[0])
        assertEquals("", r[1])
        assertEquals("♪", r[2])
        assertEquals("Chain bhi, mera dard bhi.", r[3])
        assertEquals(nfc("मैं \"आ\" लिखूँ, तू आ जाये"), deva(src[0]).single())
    }

    @Test
    fun `random text in any script never crashes and keeps line count`() {
        val rnd = Random(42)
        val ranges = listOf('؀'..'ۿ', 'ऀ'..'ॿ', 'a'..'z', ' '..'@')
        repeat(300) {
            val lines = List(rnd.nextInt(1, 6)) {
                String(CharArray(rnd.nextInt(0, 30)) { ranges[rnd.nextInt(ranges.size)].let { r -> r.first + rnd.nextInt(r.last - r.first + 1) } })
            }
            for (s in LyricsScript.entries) assertEquals(lines.size, Transliterator.convert(lines, s).size)
        }
    }

    @Test
    fun `unknown saved preference falls back to original`() {
        assertEquals(LyricsScript.ORIGINAL, LyricsScript.fromName(null))
        assertEquals(LyricsScript.ORIGINAL, LyricsScript.fromName("KLINGON"))
        assertEquals(LyricsScript.ROMAN, LyricsScript.fromName("ROMAN"))
    }
}

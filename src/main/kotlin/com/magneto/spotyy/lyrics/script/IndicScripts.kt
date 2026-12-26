package com.magneto.spotyy.lyrics.script

import java.text.Normalizer

/**
 * The other Indian (Brahmic) scripts. Unicode lays them all out like Devanagari, so most letters convert by
 * a fixed offset from the Devanagari block. [MASK] says which offsets mean the same letter in each script
 * (generated from the Unicode character names). Letters a script lacks get the nearest one it has:
 * Tamil writes ग/घ/ख all as க, Bengali writes व as ব, Gurmukhi writes ष as ਸ਼, and so on.
 *
 * Ported 1:1 to vscode/src/lyrics/script/indic.ts (checked by the shared parity fixture).
 */
internal enum class Indic(
    val base: Int,
    /** Bit per offset 0x00..0x63: '1' = same letter as Devanagari at that offset. */
    private val mask: String,
    /** The inherent vowel is said at the end of a word (Telugu ప్రేమ → "prema"), so Roman keeps it. */
    val keepsFinalVowel: Boolean,
    /** Uses the danda (।) as its full stop; the others use ".". */
    val usesDanda: Boolean,
    /** A silent final consonant needs a virama, or readers say a vowel after it: Hindi तुम → Tamil தும். */
    val writesFinalVirama: Boolean,
) {
    BENGALI(0x0980, "0111011111111001100111111111111111111111101111111010001111001111111110011001110000000000000001011111", false, true, false),
    GURMUKHI(0x0A00, "0011011111100001100111111111111111111111101111111011011011001011111000011001110000000000011100100000", false, true, false),
    GUJARATI(0x0A80, "0111011111111101110111111111111111111111101111111011011111001111111111011101110010000000000000001111", false, false, false),
    ODIA(0x0B00, "0111011111111001100111111111111111111111101111111011011111001111111110011001110000000000000001011111", true, true, false),
    TAMIL(0x0B80, "0001011111100011101111000110101100011000111000111111111111000011111000111011110010000000000000000000", true, false, true),
    TELUGU(0x0C00, "0111011111111011101111111111111111111111101111111111111111000111111110111011110000000000000000001111", true, false, true),
    KANNADA(0x0C80, "0111011111111011101111111111111111111111101111111111011111001111111110111011110000000000000000101111", true, false, true),
    MALAYALAM(0x0D00, "0111011111111011101111111111111111111111111111111111111111000111111110111011110000000000000000001111", true, false, true);

    fun same(offset: Int) = offset in 0 until 0x64 && mask[offset] == '1'

    companion object {
        fun of(c: Char): Indic? = entries.firstOrNull { c.code in it.base until it.base + 0x80 }
    }
}

internal object IndicScripts {

    private const val DEVA = 0x0900
    private const val VIRAMA = '्'

    /** Letters that aren't words' letters: digits and symbols at the end of each block. */
    private val EXTRA_LETTERS = mapOf(
        Indic.GURMUKHI to setOf(0x70, 0x71, 0x72, 0x73, 0x75),
        Indic.BENGALI to setOf(0x70, 0x71),
        Indic.ODIA to setOf(0x71),
        Indic.MALAYALAM to (0x7A..0x7F).toSet(),
    )

    /** True for a letter or sign of [script] that belongs inside a word (not a digit or symbol). */
    fun isLetter(c: Char, script: Indic): Boolean {
        val o = c.code - script.base
        return o in 0x01 until 0x64 || o in (EXTRA_LETTERS[script] ?: emptySet())
    }

    // ── Devanagari → other script ──────────────────────────────────────────────────────────────

    /** The nearest Devanagari spelling for a letter the target script doesn't have. Applied again until it fits. */
    private val SUBSTITUTE = mapOf(
        'ँ' to "ं", 'ऍ' to "ए", 'ऎ' to "ए", 'ऑ' to "ओ", 'ऒ' to "ओ", 'ॅ' to "े", 'ॆ' to "े", 'ॉ' to "ो", 'ॊ' to "ो",
        'ऩ' to "न", 'ऱ' to "र", 'ऴ' to "ळ", 'ळ' to "ल", 'व' to "ब", 'ष' to "श",
        'ऋ' to "रि", 'ृ' to "्रि", 'ॠ' to "री", 'ॄ' to "्री", 'ऌ' to "लि", 'ॢ' to "्लि", 'ॡ' to "ली", 'ॣ' to "्ली",
        'ॐ' to "ओम्", 'ऽ' to "", '़' to "",
        // Tamil has one letter per sound group, and writes a final nasal as ன்
        'ख' to "क", 'ग' to "क", 'घ' to "क", 'छ' to "च", 'झ' to "ज", 'ठ' to "ट", 'ड' to "ट", 'ढ' to "ट",
        'थ' to "त", 'द' to "त", 'ध' to "त", 'फ' to "प", 'ब' to "प", 'भ' to "प", 'ं' to "ऩ्",
    )

    /** Letters written with a script's own character rather than a Devanagari look-alike. */
    private val OWN_LETTER = mapOf(
        Indic.ODIA to mapOf('व' to "\u0B71"), // ୱ, the usual Odia wa
    )

    private fun isDevaConsonant(c: Char) = c in 'क'..'ह'

    /**
     * Rewrites a Devanagari word in [to]. Letters with no equivalent are left out.
     * [hindiSpelling]: the word is spelled the Hindi way, where a final consonant is silent (तुम = "tum").
     */
    fun fromDevanagari(word: String, to: Indic, hindiSpelling: Boolean = true): String {
        var w = Normalizer.normalize(word, Normalizer.Form.NFD)
        // Gurmukhi has its own letter for ड़ (and ढ़, which Punjabi says the same way)
        if (to == Indic.GURMUKHI) w = w.replace("ड़", "\u0A5C").replace("ढ़", "\u0A5C")
        if (hindiSpelling && to.writesFinalVirama) {
            val core = w.trimEnd('़')
            val syllables = w.count { isDevaConsonant(it) || it in 'अ'..'औ' }
            if (core.isNotEmpty() && isDevaConsonant(core.last()) && syllables >= 2) w += VIRAMA
        }
        val sb = StringBuilder()
        for (c in w) append(sb, c, to, 0)
        val out = when (to) {
            Indic.GURMUKHI -> gurmukhiSpelling(sb.toString())
            Indic.BENGALI -> yaSound(sb.toString(), '\u09AF', "\u09AF\u09BC", '\u09CD')
            Indic.ODIA -> yaSound(sb.toString(), '\u0B2F', "\u0B5F", '\u0B4D')
            Indic.MALAYALAM -> malayalamChillu(sb.toString())
            Indic.TAMIL -> tamilNa(sb.toString())
            else -> sb.toString()
        }
        return Normalizer.normalize(out, Normalizer.Form.NFC)
    }

    /** Bengali and Odia write the "y" sound as য় / ୟ; the plain letter is only used under a virama (য-phala). */
    private fun yaSound(s: String, ya: Char, y: String, virama: Char): String {
        val sb = StringBuilder()
        for ((i, c) in s.withIndex()) sb.append(if (c == ya && s.getOrNull(i - 1) != virama) y else c.toString())
        return sb.toString()
    }

    private fun isGurmukhiConsonant(c: Char) = c in '\u0A15'..'\u0A39' || c in '\u0A59'..'\u0A5E'

    /**
     * Punjabi spelling: tippi (ੰ) after a short vowel and bindi (ਂ) after a long one, addak (ੱ) for a
     * doubled consonant, a virama only under ਰ/ਹ/ਵ, and a nukta only where Gurmukhi has one (ਸ਼ ਖ਼ ਗ਼ ਜ਼ ਫ਼ ਲ਼).
     */
    private fun gurmukhiSpelling(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when (c) {
                '\u0A02' -> {
                    val p = sb.lastOrNull()
                    sb.append(if (p != null && (isGurmukhiConsonant(p) || p == '\u0A3F' || p == '\u0A41' || p == '\u0A42')) '\u0A70' else c)
                }
                '\u0A3C' -> if (sb.lastOrNull() in setOf('\u0A38', '\u0A16', '\u0A17', '\u0A1C', '\u0A2B', '\u0A32')) sb.append(c)
                '\u0A4D' -> {
                    val next = s.getOrNull(i + 1)
                    val prev = sb.lastOrNull()
                    when {
                        next != null && next == prev && isGurmukhiConsonant(next) -> { sb.setLength(sb.length - 1); sb.append('\u0A71').append(prev) ; i++ }
                        next == '\u0A30' || next == '\u0A39' || next == '\u0A35' -> sb.append(c)
                        else -> {}
                    }
                }
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    /** Tamil writes n as ந only at the start of a word or before த (ந்த); elsewhere it is ன: கானா, நின்னு. */
    private fun tamilNa(s: String): String {
        val sb = StringBuilder()
        for ((i, c) in s.withIndex()) {
            val keep = c != 'ந' || i == 0 || (s.getOrNull(i + 1) == '்' && s.getOrNull(i + 2) == 'த')
            sb.append(if (keep) c else 'ன')
        }
        return sb.toString()
    }

    /** Malayalam ends a word with a chillu (ൻ ർ ൽ ൺ ൾ ൿ) or ം instead of a consonant and virama. */
    private val CHILLU = mapOf('ണ' to "ൺ", 'ന' to "ൻ", 'ര' to "ർ", 'ല' to "ൽ", 'ള' to "ൾ", 'ക' to "ൿ", 'മ' to "ം")

    private fun malayalamChillu(s: String): String {
        if (s.length < 2 || s.last() != '്') return s
        val chillu = CHILLU[s[s.length - 2]] ?: return s
        return s.dropLast(2) + chillu
    }

    private fun append(sb: StringBuilder, c: Char, to: Indic, depth: Int) {
        val o = c.code - DEVA
        if (o !in 0 until 0x80) { sb.append(c); return }
        OWN_LETTER[to]?.get(c)?.let { sb.append(it); return }
        if (to.same(o)) { sb.append((to.base + o).toChar()); return }
        val sub = SUBSTITUTE[c]
        if (sub != null && depth < 3) for (s in sub) append(sb, s, to, depth + 1)
        // anything else (stress marks, rare Vedic signs) has no equivalent and is dropped
    }

    // ── Other script → Devanagari ──────────────────────────────────────────────────────────────

    /** Letters a script has that Devanagari writes differently, by offset in the script's block. */
    private val TO_DEVANAGARI = mapOf(
        Indic.GURMUKHI to mapOf(0x01 to "ँ", 0x70 to "ं", 0x5C to "ड़", 0x75 to "्य"),
        Indic.BENGALI to mapOf(0x4E to "त्", 0x70 to "र", 0x71 to "व", 0x5C to "ड़"),
        Indic.ODIA to mapOf(0x71 to "व", 0x5F to "य", 0x5C to "ड़"),
        Indic.TAMIL to mapOf(0x02 to "ं"),
        Indic.TELUGU to mapOf(0x00 to "ँ", 0x04 to "ं", 0x3C to "", 0x58 to "च", 0x59 to "ज", 0x5A to "र", 0x5D to "न्"),
        Indic.KANNADA to mapOf(0x00 to "ँ", 0x5D to "न्"),
        Indic.MALAYALAM to mapOf(
            0x00 to "ं", 0x3A to "ट", 0x3B to "्", 0x3C to "्", 0x4E to "र्", 0x54 to "म्", 0x55 to "य्", 0x56 to "ऴ्",
            0x7A to "ण्", 0x7B to "न्", 0x7C to "र्", 0x7D to "ल्", 0x7E to "ळ्", 0x7F to "क्",
        ),
    )

    /** A Gurmukhi vowel sign after the carrier ੲ / ੳ is really a vowel letter: ੲਿ → इ. */
    private val CARRIED = mapOf(0x3F to "इ", 0x40 to "ई", 0x41 to "उ", 0x42 to "ऊ", 0x47 to "ए", 0x48 to "ऐ", 0x4B to "ओ", 0x4C to "औ")

    /** Rewrites a word in [from] as Devanagari, so the Devanagari reader can spell it in Roman. */
    fun toDevanagari(word: String, from: Indic): String {
        var w = Normalizer.normalize(word, Normalizer.Form.NFC)
        // Malayalam ന്റ is "nt" and റ്റ is "tt": എന്റെ → "ente"
        if (from == Indic.MALAYALAM) w = w.replace("ന്റ", "ന്ട").replace("റ്റ", "ട്ട")
        val own = TO_DEVANAGARI[from] ?: emptyMap()
        val sb = StringBuilder()
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val o = c.code - from.base
            when {
                c == '\u200C' || c == '\u200D' -> {}
                o !in 0 until 0x80 -> sb.append(c)
                // Gurmukhi addak doubles the next consonant: ਪੱਕਾ → पक्का
                from == Indic.GURMUKHI && o == 0x71 -> {
                    val next = w.getOrNull(i + 1)
                    val n = if (next != null) next.code - from.base else -1
                    if (n in 0x15..0x39 && from.same(n)) sb.append((DEVA + n).toChar()).append(VIRAMA)
                }
                from == Indic.GURMUKHI && (o == 0x72 || o == 0x73) -> {
                    val next = w.getOrNull(i + 1)
                    val carried = if (next != null) CARRIED[next.code - from.base] else null
                    if (carried != null) { sb.append(carried); i++ } else sb.append(if (o == 0x72) "इ" else "उ")
                }
                own.containsKey(o) -> sb.append(own.getValue(o))
                from.same(o) -> sb.append((DEVA + o).toChar())
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }
}

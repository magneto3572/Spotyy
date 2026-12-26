package com.magneto.spotyy.lyrics.script

/** The script the lyrics panel shows lyrics in. Persisted by name, so don't rename the constants. */
enum class LyricsScript(val label: String, val shortLabel: String, internal val indic: Indic? = null) {
    ORIGINAL("Original script", "Original"),
    ROMAN("Roman (English letters)", "Roman"),
    DEVANAGARI("Devanagari (हिन्दी)", "Devanagari"),
    BENGALI("Bengali (বাংলা)", "Bengali", Indic.BENGALI),
    GURMUKHI("Gurmukhi / Punjabi (ਗੁਰਮੁਖੀ)", "Gurmukhi", Indic.GURMUKHI),
    GUJARATI("Gujarati (ગુજરાતી)", "Gujarati", Indic.GUJARATI),
    ODIA("Odia (ଓଡ଼ିଆ)", "Odia", Indic.ODIA),
    TAMIL("Tamil (தமிழ்)", "Tamil", Indic.TAMIL),
    TELUGU("Telugu (తెలుగు)", "Telugu", Indic.TELUGU),
    KANNADA("Kannada (ಕನ್ನಡ)", "Kannada", Indic.KANNADA),
    MALAYALAM("Malayalam (മലയാളം)", "Malayalam", Indic.MALAYALAM);

    /** Every Indian-script target (Devanagari included) is reached through Devanagari. */
    internal val viaDevanagari get() = this == DEVANAGARI || indic != null

    companion object {
        fun fromName(name: String?): LyricsScript = entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}

/**
 * Transliterates lyrics between Urdu, Devanagari, Roman and the other Indian scripts ([Indic]) entirely offline.
 * Devanagari is the pivot: every script is read into Devanagari, then written out in the target.
 * It changes letters, never words: "میں دل لکھوں" becomes "main dil likhoon" / "मैं दिल लिखूँ".
 *
 * - Devanagari → Roman is rule-based and reliable.
 * - Urdu → Roman/Devanagari uses a lexicon of common lyric words, then rules; Urdu omits short
 *   vowels, so uncommon words are a best guess.
 * - Roman → Devanagari only applies when the song is detected as Roman Hindi; English songs and
 *   English words inside Hindi songs ("love", "baby") are left untouched.
 * Line count and order never change, so synced timestamps stay aligned.
 */
object Transliterator {

    private enum class Kind { DEVANAGARI, URDU, LATIN, INDIC, OTHER }

    private data class Run(val kind: Kind, val text: String, val indic: Indic? = null)

    private val urduLexicon: Map<String, String> by lazy {
        Lexicon.URDU.entries.associate { UrduReader.key(it.key) to it.value }
    }
    private val beforeMain: Set<String> by lazy { Lexicon.URDU_BEFORE_MAIN.map(UrduReader::key).toSet() }
    private val romanLexicon: Map<String, String> by lazy { Lexicon.romanToDevanagari(::devanagariWordToRoman) }

    fun convert(lines: List<String>, target: LyricsScript): List<String> {
        if (target == LyricsScript.ORIGINAL) return lines
        val romanHindiSong = target.viaDevanagari && isRomanHindi(lines)
        return lines.map { convertLine(it, target, romanHindiSong) }
    }

    /** True if Latin-script lyrics look like Roman Hindi/Urdu rather than English. */
    fun isRomanHindi(lines: List<String>): Boolean {
        var hindi = 0
        var english = 0
        for (line in lines) for (w in Regex("[A-Za-z']+").findAll(line)) {
            val word = w.value.lowercase()
            if (word in Lexicon.HINDI_MARKERS) hindi++
            else if (word in Lexicon.ENGLISH) english++
        }
        return hindi >= 3 && hindi >= english
    }

    private fun convertLine(line: String, target: LyricsScript, romanHindiSong: Boolean): String {
        val runs = split(line)
        if (runs.none { it.kind == Kind.DEVANAGARI || it.kind == Kind.URDU || it.kind == Kind.INDIC || (romanHindiSong && it.kind == Kind.LATIN) }) return line

        val sb = StringBuilder()
        var prevUrduWord: String? = null
        for (run in runs) {
            when (run.kind) {
                Kind.DEVANAGARI -> {
                    sb.append(if (target == LyricsScript.ROMAN) devanagariWordToRoman(run.text) else fromDevanagari(run.text, target))
                    prevUrduWord = null
                }
                Kind.INDIC -> {
                    val from = run.indic!!
                    sb.append(
                        when {
                            target.indic == from -> run.text
                            target == LyricsScript.ROMAN -> devanagariWordToRoman(IndicScripts.toDevanagari(run.text, from), from.keepsFinalVowel)
                            else -> fromDevanagari(IndicScripts.toDevanagari(run.text, from), target, hindiSpelling = !from.keepsFinalVowel)
                        }
                    )
                    prevUrduWord = null
                }
                Kind.URDU -> {
                    // A zer on the last letter is the izafat: تاجدارِ حرم → taajdaar-e haram
                    val izafat = run.text.length > 1 && run.text.last() == IZAFAT_ZER
                    val word = if (izafat) run.text.dropLast(1) else run.text
                    val deva = urduWordToDevanagari(word, prevUrduWord)
                    sb.append(if (target == LyricsScript.ROMAN) devanagariWordToRoman(deva) else fromDevanagari(deva, target))
                    if (izafat) sb.append(if (target == LyricsScript.ROMAN) "-e" else "-" + fromDevanagari("ए", target))
                    prevUrduWord = UrduReader.key(word)
                }
                Kind.LATIN -> {
                    val lower = run.text.lowercase()
                    val keepEnglish = lower in Lexicon.ENGLISH && lower !in Lexicon.HINDI_ALSO_ENGLISH
                    sb.append(
                        if (target.viaDevanagari && romanHindiSong && !keepEnglish) fromDevanagari(romanWordToDevanagari(run.text), target)
                        else run.text
                    )
                    prevUrduWord = null
                }
                Kind.OTHER -> {
                    sb.append(punctuation(run.text, target))
                    // A clause break (comma, quote) means the next میں starts a clause: "main".
                    if (run.text.any { !it.isWhitespace() }) prevUrduWord = null
                }
            }
        }
        val out = sb.toString()
        // Capitalise like lyrics sites do, but only when the line starts with a word we wrote.
        val firstWord = runs.firstOrNull { it.kind != Kind.OTHER }?.kind
        return if (target == LyricsScript.ROMAN && (firstWord == Kind.DEVANAGARI || firstWord == Kind.URDU || firstWord == Kind.INDIC)) capitalizeFirstLetter(out) else out
    }

    // ── Word converters ──────────────────────────────────────────────────────────────────────

    /** [keepVowels]: the source language says every written vowel (Tamil, Telugu…), so no Hindi schwa deletion. */
    internal fun devanagariWordToRoman(word: String, keepVowels: Boolean = false): String {
        val w = Lexicon.nfc(word)
        if (!keepVowels) Lexicon.DEVANAGARI_TO_ROMAN[w]?.let { return it }
        return RomanWriter.write(DevanagariReader.read(w), keepVowels)
    }

    /** Devanagari text in [target]'s script (unchanged for Devanagari itself). */
    private fun fromDevanagari(deva: String, target: LyricsScript, hindiSpelling: Boolean = true): String =
        target.indic?.let { IndicScripts.fromDevanagari(deva, it, hindiSpelling) } ?: deva

    internal fun urduWordToDevanagari(word: String, prevWordKey: String? = null): String {
        val key = UrduReader.key(word)
        if (key == "میں") return if (prevWordKey == null || prevWordKey in beforeMain) "मैं" else "में"
        urduLexicon[key]?.let { return it }
        // Compound written without a space: بےچین → बे + चैन
        if (key.startsWith("بے") && key.length > 2) urduLexicon[key.substring(2)]?.let { return "बे$it" }
        return Lexicon.nfc(DevanagariWriter.write(UrduReader.read(word)))
    }

    internal fun romanWordToDevanagari(word: String): String {
        val lower = word.lowercase()
        romanLexicon[lower]?.let { return it }
        return Lexicon.nfc(DevanagariWriter.write(RomanReader.read(lower)))
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────────────────

    private fun kindOf(c: Char): Kind = when {
        c in 'ऀ'..'ॿ' && c !in '।'..'९' -> Kind.DEVANAGARI // excluding danda and digits
        (c in '؀'..'ۿ' || c in 'ݐ'..'ݿ' || c in 'ﭐ'..'﷿' || c in 'ﹰ'..'﻿') &&
            c !in PUNCT_URDU && c !in '٠'..'٩' && c !in '۰'..'۹' && c != '۔' -> Kind.URDU
        c == '‌' || c == '‍' -> Kind.OTHER
        c in 'A'..'Z' || c in 'a'..'z' -> Kind.LATIN
        else -> Indic.of(c)?.let { if (IndicScripts.isLetter(c, it)) Kind.INDIC else null } ?: Kind.OTHER
    }

    private const val IZAFAT_ZER = '\u0650'

    private val PUNCT_URDU = setOf('،', '؛', '؟', '٪', '٫', '٬')

    private fun split(line: String): List<Run> {
        val runs = mutableListOf<Run>()
        var start = 0
        while (start < line.length) {
            val kind = kindOf(line[start])
            val indic = if (kind == Kind.INDIC) Indic.of(line[start]) else null
            var end = start + 1
            while (end < line.length) {
                val k = kindOf(line[end])
                // Keep apostrophes inside Latin words ("don't") and ZWNJ/ZWJ inside Urdu and Indian-script words.
                val glue = (kind == Kind.LATIN && line[end] == '\'' && end + 1 < line.length && kindOf(line[end + 1]) == Kind.LATIN) ||
                    ((kind == Kind.URDU || kind == Kind.INDIC) && (line[end] == '‌' || line[end] == '‍'))
                if ((k != kind || (k == Kind.INDIC && Indic.of(line[end]) != indic)) && !glue) break
                end++
            }
            runs += Run(kind, line.substring(start, end), indic)
            start = end
        }
        return runs
    }

    private fun punctuation(s: String, target: LyricsScript): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(
            when (c) {
                '،' -> ','
                '؛' -> ';'
                '؟' -> '?'
                '۔' -> if (usesDanda(target)) '।' else '.'
                '।', '॥' -> if (usesDanda(target)) c else '.'
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                in '०'..'९' -> if (target == LyricsScript.ROMAN) '0' + (c - '०') else c
                else -> {
                    // digits of the other Indian scripts sit at the same place in every block
                    val script = Indic.of(c)
                    if (target == LyricsScript.ROMAN && script != null && c.code - script.base in 0x66..0x6F) '0' + (c.code - script.base - 0x66) else c
                }
            }
        )
        return sb.toString()
    }

    private fun usesDanda(target: LyricsScript) = target == LyricsScript.DEVANAGARI || target.indic?.usesDanda == true

    private fun capitalizeFirstLetter(s: String): String {
        val i = s.indexOfFirst { it.isLetter() }
        return if (i < 0) s else s.substring(0, i) + s[i].uppercaseChar() + s.substring(i + 1)
    }
}

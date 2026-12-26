package com.magneto.spotyy.lyrics.script

/**
 * Script-neutral sound units. Every reader (Devanagari, Urdu, Roman) turns a word into these,
 * and every writer renders them, so the scripts only need to agree on this small vocabulary.
 *
 * Consonant ids: k kh g gh ng ch chh j jh ny T Th D Dh N t th d dh n p ph b bh m y r l v sh Sh s h
 * plus the nukta/Perso-Arabic sounds q x(ख़) Gh(ग़) z f R(ड़) Rh(ढ़) rh.
 * Vowel ids: a aa i ii u uu e ai o au ri. [Vow.inherent] marks the implicit "a" of a bare
 * consonant (Devanagari) or a guessed short vowel (Urdu); Roman output may drop it (schwa deletion).
 */
internal sealed interface Ph
internal data class Cons(val id: String) : Ph
internal data class Vow(val id: String, val inherent: Boolean = false) : Ph
internal object Nasal : Ph { override fun toString() = "Nasal" }

/** Writes phonemes as Devanagari, following modern Hindi spelling. */
internal object DevanagariWriter {

    private const val VIRAMA = "्"
    private const val ANUSVARA = "ं"
    private const val CHANDRABINDU = "ँ"
    private const val NUKTA = "़"

    val CONS: Map<String, String> = mapOf(
        "k" to "क", "kh" to "ख", "g" to "ग", "gh" to "घ", "ng" to "ङ",
        "ch" to "च", "chh" to "छ", "j" to "ज", "jh" to "झ", "ny" to "ञ",
        "T" to "ट", "Th" to "ठ", "D" to "ड", "Dh" to "ढ", "N" to "ण",
        "t" to "त", "th" to "थ", "d" to "द", "dh" to "ध", "n" to "न",
        "p" to "प", "ph" to "फ", "b" to "ब", "bh" to "भ", "m" to "म",
        "y" to "य", "r" to "र", "l" to "ल", "v" to "व",
        "sh" to "श", "Sh" to "ष", "s" to "स", "h" to "ह",
        "q" to "क$NUKTA", "x" to "ख$NUKTA", "Gh" to "ग$NUKTA", "z" to "ज$NUKTA", "f" to "फ$NUKTA",
        "R" to "ड$NUKTA", "Rh" to "ढ$NUKTA", "rh" to "र${VIRAMA}ह"
    )
    private val INDEPENDENT = mapOf(
        "a" to "अ", "aa" to "आ", "i" to "इ", "ii" to "ई", "u" to "उ", "uu" to "ऊ",
        "e" to "ए", "ai" to "ऐ", "o" to "ओ", "au" to "औ", "ri" to "ऋ"
    )
    private val MATRA = mapOf(
        "a" to "", "aa" to "ा", "i" to "ि", "ii" to "ी", "u" to "ु", "uu" to "ू",
        "e" to "े", "ai" to "ै", "o" to "ो", "au" to "ौ", "ri" to "ृ"
    )
    /** Vowels with nothing above the headline take chandrabindu (हाँ, हूँ); the rest anusvara (मैं, नहीं). */
    private val CHANDRABINDU_VOWELS = setOf("a", "aa", "u", "uu")

    fun write(w: List<Ph>): String {
        val sb = StringBuilder()
        for ((i, t) in w.withIndex()) {
            when (t) {
                is Cons -> {
                    sb.append(CONS[t.id] ?: "")
                    if (w.getOrNull(i + 1) is Cons) sb.append(VIRAMA)
                }
                is Vow -> sb.append(if (w.getOrNull(i - 1) is Cons) MATRA[t.id] ?: "" else INDEPENDENT[t.id] ?: "")
                Nasal -> {
                    val next = w.getOrNull(i + 1)
                    val prev = w.getOrNull(i - 1)
                    val vowel = when (prev) { is Vow -> prev.id; is Cons -> "a"; else -> "a" }
                    sb.append(if (next is Cons || vowel !in CHANDRABINDU_VOWELS) ANUSVARA else CHANDRABINDU)
                }
            }
        }
        return sb.toString()
    }
}

/**
 * Writes phonemes as everyday Roman Hindi, the way lyrics sites spell it:
 * "likhoon", "jaaye", "teri", "deewaana", "mein", "zindagi".
 */
internal object RomanWriter {

    private val CONS = mapOf(
        "k" to "k", "kh" to "kh", "g" to "g", "gh" to "gh", "ng" to "n",
        "ch" to "ch", "chh" to "chh", "j" to "j", "jh" to "jh", "ny" to "n",
        "T" to "t", "Th" to "th", "D" to "d", "Dh" to "dh", "N" to "n",
        "t" to "t", "th" to "th", "d" to "d", "dh" to "dh", "n" to "n",
        "p" to "p", "ph" to "ph", "b" to "b", "bh" to "bh", "m" to "m",
        "y" to "y", "r" to "r", "l" to "l", "sh" to "sh", "Sh" to "sh", "s" to "s", "h" to "h",
        "q" to "q", "x" to "kh", "Gh" to "gh", "z" to "z", "f" to "f", "R" to "d", "Rh" to "dh", "rh" to "rh"
    )
    private val LABIALS = setOf("p", "ph", "b", "bh", "m")

    /** [keepVowels]: say every inherent "a", for languages without Hindi's schwa deletion. */
    fun write(w: List<Ph>, keepVowels: Boolean = false): String {
        val deleted = if (keepVowels) BooleanArray(w.size) else schwaDeletions(w)
        val sb = StringBuilder()
        for ((i, t) in w.withIndex()) {
            when (t) {
                is Cons -> sb.append(
                    if (t.id == "v") {
                        // "veena", "vishwaas" but "wo", "deewaana", "wafa"
                        val nv = w.getOrNull(i + 1)
                        if (nv is Vow && nv.id in setOf("i", "ii", "e")) "v" else "w"
                    } else CONS[t.id] ?: ""
                )
                is Vow -> {
                    if (deleted[i]) continue
                    val final = (i + 1 until w.size).all { w[it] == Nasal }
                    val nasal = w.getOrNull(i + 1) == Nasal
                    val prev = w.getOrNull(i - 1)
                    // जाए → "jaaye", गए → "gaye": a glide between two vowels
                    if (prev is Vow && !deleted[i - 1] && t.id in setOf("e", "ai")) sb.append('y')
                    sb.append(
                        when (t.id) {
                            "aa" -> if (final && !nasal && i > 0) "a" else "aa"
                            "ii" -> if (final) "i" else "ee"
                            // after another vowel ऊ is "u": जाऊँ → jaaun, लगाऊँ → lagaaun
                            "uu" -> if ((final && !nasal && i > 0) || (prev is Vow && !deleted[i - 1])) "u" else "oo"
                            "e" -> if (final && nasal) "ei" else "e"
                            else -> t.id
                        }
                    )
                }
                Nasal -> sb.append(if ((w.getOrNull(i + 1) as? Cons)?.id in LABIALS) "m" else "n")
            }
        }
        return sb.toString()
    }

    /**
     * Hindi drops the inherent "a" in speech: कमल → kamal, देखना → dekhna, समझना → samajhna.
     * Scanning right to left: drop it word-finally (unless it's the word's only vowel) and in a
     * vowel-consonant _ consonant-vowel context.
     */
    private fun schwaDeletions(w: List<Ph>): BooleanArray {
        val deleted = BooleanArray(w.size)
        val vowels = w.count { it is Vow }
        for (p in w.indices.reversed()) {
            val t = w[p] as? Vow ?: continue
            if (!t.inherent || p == 0) continue
            val next = w.getOrNull(p + 1)
            if (next == null) {
                if (vowels > 1) deleted[p] = true
                continue
            }
            val before = w.getOrNull(p - 2)
            val after = w.getOrNull(p + 2)
            if (before is Vow && !deleted[p - 2] && next is Cons && after is Vow && !deleted[p + 2]) deleted[p] = true
        }
        return deleted
    }
}

package com.magneto.spotyy.lyrics.script

/** Devanagari is phonemic, so this reader is exact (apart from where Hindi drops the inherent "a"). */
internal object DevanagariReader {

    private const val NUKTA = '़'
    private const val VIRAMA = '्'

    private val CONS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "T", 'ठ' to "Th", 'ड' to "D", 'ढ' to "Dh", 'ण' to "N",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'ऩ' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ऱ' to "r", 'ल' to "l", 'ळ' to "l", 'ऴ' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "Sh", 'स' to "s", 'ह' to "h",
        'क़' to "q", 'ख़' to "x", 'ग़' to "Gh", 'ज़' to "z",
        'ड़' to "R", 'ढ़' to "Rh", 'फ़' to "f", 'य़' to "y"
    )
    private val WITH_NUKTA = mapOf("k" to "q", "kh" to "x", "g" to "Gh", "j" to "z", "D" to "R", "Dh" to "Rh", "ph" to "f")
    private val INDEPENDENT = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ii", 'उ' to "u", 'ऊ' to "uu", 'ऋ' to "ri",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऍ' to "e", 'ऑ' to "o", 'ऎ' to "e", 'ऒ' to "o"
    )
    private val MATRA = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ii", 'ु' to "u", 'ू' to "uu", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॅ' to "e", 'ॉ' to "o", 'ॆ' to "e", 'ॊ' to "o"
    )

    fun read(word: String): List<Ph> {
        val out = mutableListOf<Ph>()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            val cons = CONS[c]
            when {
                cons != null -> {
                    var id = cons
                    i++
                    if (i < word.length && word[i] == NUKTA) { id = WITH_NUKTA[id] ?: id; i++ }
                    out += Cons(id)
                    val m = word.getOrNull(i)
                    when {
                        m != null && MATRA.containsKey(m) -> { out += Vow(MATRA.getValue(m)); i++ }
                        m == VIRAMA -> i++
                        else -> out += Vow("a", inherent = true)
                    }
                    continue
                }
                INDEPENDENT.containsKey(c) -> out += Vow(INDEPENDENT.getValue(c))
                c == 'ं' || c == 'ँ' -> out += Nasal
                c == 'ः' -> out += Cons("h")
                // anything else (ZWJ/ZWNJ, avagraha, stray marks) is ignored
            }
            i++
        }
        return out
    }
}

/**
 * Reads Urdu (Perso-Arabic script). Urdu usually omits short vowels, so this is a best guess:
 * diacritics (zer/zabar/pesh/shadda) are honoured when present, otherwise a short "a" is assumed
 * between consonants. Common words are looked up in [Lexicon.URDU] before this reader is used.
 */
internal object UrduReader {

    private const val ZABAR = 'َ'
    private const val ZER = 'ِ'
    private const val PESH = 'ُ'
    private const val SHADDA = 'ّ'
    private const val SUKUN = 'ْ'
    private const val KHARI_ZABAR = 'ٰ'
    private const val TANWEEN = 'ً'

    private val CONS = mapOf(
        'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "T", 'ث' to "s", 'ج' to "j", 'چ' to "ch",
        'ح' to "h", 'خ' to "x", 'د' to "d", 'ڈ' to "D", 'ذ' to "z", 'ر' to "r", 'ڑ' to "R",
        'ز' to "z", 'ژ' to "z", 'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "z", 'ط' to "t",
        'ظ' to "z", 'غ' to "Gh", 'ف' to "f", 'ق' to "q", 'ک' to "k", 'گ' to "g", 'ل' to "l",
        'م' to "m", 'ن' to "n", 'ݨ' to "N", 'ڻ' to "N", 'ݙ' to "D", 'ٻ' to "b", 'ڄ' to "j", 'ڳ' to "g"
    )
    private val ASPIRATED = mapOf(
        "b" to "bh", "p" to "ph", "t" to "th", "T" to "Th", "j" to "jh", "ch" to "chh",
        "d" to "dh", "D" to "Dh", "k" to "kh", "g" to "gh", "R" to "Rh", "r" to "rh"
    )
    private val VOWEL_LETTERS = setOf('ا', 'آ', 'و', 'ی', 'ے', 'ؤ', 'ئ')
    private val GLIDE_NEXT = setOf('ا', 'و', 'ی', 'ے')
    /** ن before these is a nasal (رنگ → rang), not a full "n" with a vowel after it. */
    private val NASAL_BEFORE = setOf(
        "k", "kh", "g", "gh", "ch", "chh", "j", "jh", "t", "th", "T", "Th", "d", "dh", "D", "Dh",
        "s", "sh", "z", "f", "q", "x", "Gh", "p", "ph", "b", "bh"
    )
    private val SHORT_MARKS = setOf(ZABAR, ZER, PESH)

    /** Arabic-script variants → Urdu letters; drops tatweel and zero-width joiners. */
    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) when (c) {
            'ي', 'ى' -> sb.append('ی')
            'ك' -> sb.append('ک')
            'ه', 'ۀ', 'ة' -> sb.append('ہ')
            'ـ', '‌', '‍', '‎', '‏' -> {}
            else -> sb.append(c)
        }
        return sb.toString()
    }

    fun isMark(c: Char) = c in 'ً'..'ٟ' || c == 'ٰ' || c in 'ۖ'..'ۭ'

    /** Lexicon key: normalized letters, no diacritics. */
    fun key(word: String) = normalize(word).filterNot(::isMark)

    fun read(raw: String): List<Ph> {
        // Group each base letter with the diacritics that follow it.
        val letters = mutableListOf<Pair<Char, List<Char>>>()
        for (c in normalize(raw)) {
            if (isMark(c)) {
                if (letters.isNotEmpty()) letters[letters.lastIndex] = letters.last().let { it.first to it.second + c }
            } else letters += c to emptyList()
        }

        val out = mutableListOf<Ph>()
        val noVowel = mutableSetOf<Int>()
        var carrier = false // a word-initial alif/ain waiting to carry the vowel letter after it

        fun lastIs(id: String) = (out.lastOrNull() as? Vow)?.let { it.id == id && !it.inherent } == true
        fun replaceLast(p: Ph) { out[out.lastIndex] = p }

        for ((li, l) in letters.withIndex()) {
            val c = l.first
            val marks = l.second.sortedBy { if (it == SHADDA) 0 else 1 } // shadda before vowel marks
            val next = letters.getOrNull(li + 1)?.first
            val isLast = li == letters.lastIndex
            val prev = out.lastOrNull()

            when {
                c == 'ا' || c == 'ع' -> when {
                    out.isEmpty() && !carrier -> {
                        if (next == 'و' || next == 'ی' || next == 'ے' || (c == 'ع' && next == 'ا')) carrier = true
                        else if (marks.none { it in SHORT_MARKS }) out += Vow("a")
                    }
                    c == 'ع' -> {} // medial ain is silent in Hindustani
                    lastIs("a") -> replaceLast(Vow("aa"))
                    else -> out += Vow("aa")
                }
                c == 'آ' -> out += Vow("aa")
                c == 'ن' && out.isNotEmpty() && next != null && CONS[next] in NASAL_BEFORE && marks.none { it in SHORT_MARKS } ->
                    out += Nasal
                CONS.containsKey(c) -> out += Cons(CONS.getValue(c))
                c == 'ھ' -> {
                    val asp = (prev as? Cons)?.let { ASPIRATED[it.id] }
                    if (asp != null) replaceLast(Cons(asp)) else out += Cons("h")
                }
                // Word-final ہ after a consonant is Hindi "ā": سفینہ → सफ़ीना, لمحہ → लम्हा
                c == 'ہ' -> out += if (out.isNotEmpty() && isLast && prev is Cons) Vow("aa") else Cons("h")
                c == 'و' -> when {
                    carrier -> { out += Vow("o"); carrier = false }
                    out.isEmpty() -> out += Cons("v")
                    lastIs("u") -> replaceLast(Vow("uu"))
                    lastIs("a") -> replaceLast(Vow("au"))
                    next != null && next in GLIDE_NEXT -> out += Cons("v")
                    // final و after a consonant is usually "ū" (جادو → jaadu, خوشبو → khushboo);
                    // short "o" words (ho, jo, ko, so) come from the lexicon
                    isLast && prev is Cons -> out += Vow("uu")
                    else -> out += Vow("o")
                }
                c == 'ؤ' -> out += Vow("o")
                c == 'ی' -> when {
                    carrier -> { out += Vow(if (isLast) "ii" else "ai"); carrier = false }
                    out.isEmpty() -> out += Cons("y")
                    lastIs("i") -> replaceLast(Vow("ii"))
                    lastIs("a") -> replaceLast(Vow("ai"))
                    // ـیں at the end is the plural/verb "-ein": جائیں → jaayein, نگاہیں → nigaahein
                    next == 'ں' && li + 1 == letters.lastIndex -> out += Vow("e")
                    next != null && next in GLIDE_NEXT -> out += Cons("y")
                    prev is Cons -> out += Vow(if (isLast) "ii" else "e")
                    else -> out += if (isLast) Vow("ii") else Cons("y")
                }
                c == 'ے' -> when {
                    carrier -> { out += Vow("e"); carrier = false }
                    lastIs("a") -> replaceLast(Vow("ai"))
                    else -> out += Vow("e")
                }
                c == 'ئ' -> if (prev is Cons) out += Vow("a")
                c == 'ں' -> out += Nasal
                // ء and anything unknown: silent
            }

            for (m in marks) when (m) {
                ZABAR -> out += Vow("a")
                ZER -> out += Vow("i")
                PESH -> out += Vow("u")
                KHARI_ZABAR -> out += Vow("aa")
                SHADDA -> (out.lastOrNull() as? Cons)?.let { out += Cons(it.id) }
                SUKUN -> noVowel += out.lastIndex
                TANWEEN -> { out += Vow("a"); out += Cons("n") }
            }
        }

        // Unwritten short vowels: assume "a" after a consonant that has no vowel, except before a
        // y-glide (پیار → pyaar, کیا → kya). Roman output drops it again where Hindi would.
        val res = mutableListOf<Ph>()
        for ((i, t) in out.withIndex()) {
            res += t
            if (t is Cons && i !in noVowel) {
                val nx = out.getOrNull(i + 1)
                if (nx !is Vow && !(nx is Cons && nx.id == "y")) res += Vow("a", inherent = true)
            }
        }
        return res
    }

    fun isVowelLetter(c: Char) = c in VOWEL_LETTERS
}

/**
 * Reads everyday Roman Hindi ("tera dil", "jaayenge", "zindagi") for conversion to Devanagari.
 * Casual spelling is ambiguous, so common words come from [Lexicon.romanToDevanagari] first.
 */
internal object RomanReader {

    private val CONSONANTS = listOf(
        "chh" to "chh", "kh" to "kh", "gh" to "gh", "ch" to "ch", "jh" to "jh", "th" to "th",
        "dh" to "dh", "ph" to "ph", "bh" to "bh", "sh" to "sh",
        "k" to "k", "g" to "g", "j" to "j", "t" to "t", "d" to "d", "n" to "n", "p" to "p", "f" to "f",
        "b" to "b", "m" to "m", "y" to "y", "r" to "r", "l" to "l", "v" to "v", "w" to "v", "s" to "s",
        "h" to "h", "q" to "q", "z" to "z", "c" to "k", "x" to "x"
    )
    private val VOWELS = listOf(
        "aa" to "aa", "ai" to "ai", "au" to "au", "ee" to "ii", "ei" to "e", "ii" to "ii", "oo" to "uu",
        "ou" to "au", "a" to "a", "i" to "i", "u" to "u", "e" to "e", "o" to "o"
    )
    /** n/m before these consonants is written as anusvara: rang → रंग, zindagi → ज़िंदगी, sambhal → संभल. */
    private val NASAL_BEFORE = setOf(
        "k", "kh", "g", "gh", "ch", "chh", "j", "jh", "t", "th", "d", "dh", "s", "sh", "z", "f", "q",
        "p", "ph", "b", "bh"
    )
    /** Word-final "n" after these vowels is nasalisation: mein → में, likhoon → लिखूँ, logon → लोगों. */
    private val NASAL_FINAL_AFTER = setOf("e", "uu", "o")
    /** Clusters before these keep a virama (प्यार, तन्हा, विश्वास); others are schwa-deleted (तुझको). */
    private val GLIDES = setOf("y", "r", "v", "h")

    private fun matchAt(w: String, i: Int, table: List<Pair<String, String>>) =
        table.firstOrNull { w.startsWith(it.first, i) }

    fun read(word: String): List<Ph> {
        val w = word.lowercase()
        val out = mutableListOf<Ph>()
        var i = 0
        while (i < w.length) {
            val v = matchAt(w, i, VOWELS)
            if (v != null) {
                i += v.first.length
                val afterCons = out.lastOrNull() is Cons
                val final = i >= w.length
                // Word-final short vowels are long in casual spelling: tera → तेरा, teri → तेरी, tu → तू
                val id = if (final && afterCons) when (v.second) { "a" -> "aa"; "i" -> "ii"; "u" -> "uu"; else -> v.second } else v.second
                out += Vow(id)
                continue
            }
            val c = matchAt(w, i, CONSONANTS)
            if (c == null) { i++; continue } // apostrophes, digits, stray symbols
            i += c.first.length
            val nextCons = if (matchAt(w, i, VOWELS) != null) null else matchAt(w, i, CONSONANTS)?.second
            val prevVowel = out.lastOrNull() as? Vow
            when {
                c.second == "x" -> { out += Cons("k"); out += Cons("s") }
                (c.second == "n" || c.second == "m") && prevVowel != null && nextCons != null && nextCons in NASAL_BEFORE &&
                    (c.second == "n" || nextCons in setOf("p", "ph", "b", "bh")) -> out += Nasal
                c.second == "n" && prevVowel != null && i >= w.length && out.size > 1 &&
                    (prevVowel.id in NASAL_FINAL_AFTER || (prevVowel.id == "aa" && (out.getOrNull(out.size - 2) as? Cons)?.id == "y")) ->
                    out += Nasal // ...and plural "-iyaan": tijoriyaan → तिजोरियाँ
                else -> out += Cons(c.second)
            }
        }
        return withClusterVowels(out)
    }

    /**
     * Between two consonants, decide virama vs. silent inherent vowel: keep the virama for word-final
     * clusters (dard, ishq), word-initial ones (pyaar, kya), doubled letters (rabba) and glides
     * (tanha, vishwas); otherwise the first consonant keeps its silent "a" (tujhko → तुझको).
     */
    private fun withClusterVowels(w: List<Ph>): List<Ph> {
        val res = mutableListOf<Ph>()
        for ((i, t) in w.withIndex()) {
            res += t
            if (t !is Cons) continue
            val next = w.getOrNull(i + 1) as? Cons ?: continue
            val afterNext = w.getOrNull(i + 2)
            val wordInitial = i == 0
            val finalCluster = afterNext == null || afterNext is Cons
            val keepVirama = wordInitial || finalCluster || next.id == t.id || next.id in GLIDES
            if (!keepVirama) res += Vow("a", inherent = true)
        }
        return res
    }
}

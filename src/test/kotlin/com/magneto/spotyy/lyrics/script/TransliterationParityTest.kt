package com.magneto.spotyy.lyrics.script

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * The VS Code extension has a TypeScript port of the transliterator. Both sides check themselves
 * against the same fixture (vscode/src/test/fixtures/translit-parity.json), so a change on one side
 * fails until the other matches. After an intended Kotlin change, regenerate the fixture:
 *   SPOTYY_REGEN_PARITY=1 ./gradlew test --tests '*TransliterationParityTest*'
 * then run `npm test` in vscode/ and port the change until it passes.
 */
class TransliterationParityTest {

    private val fixture = File("vscode/src/test/fixtures/translit-parity.json")

    @Test
    fun `kotlin output matches the shared parity fixture`() {
        if (System.getenv("SPOTYY_REGEN_PARITY") == "1" || !fixture.exists()) {
            fixture.parentFile.mkdirs()
            fixture.writeText(GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(generate()) + "\n")
        }
        val cases = JsonParser.parseString(fixture.readText()).asJsonObject.getAsJsonArray("cases")
        var checked = 0
        for (c in cases) {
            val o = c.asJsonObject
            val target = LyricsScript.valueOf(o.get("target").asString)
            val lines = o.getAsJsonArray("lines").map { it.asString }
            val expected = o.getAsJsonArray("out").map { it.asString }
            assertEquals("case ${o.get("name").asString} → $target", expected, Transliterator.convert(lines, target))
            checked += lines.size
        }
        check(checked > 1000) { "fixture unexpectedly small: $checked lines" }
    }

    private fun generate(): JsonObject {
        val songs = mutableListOf<Pair<String, List<String>>>()

        songs += "urdu-real" to listOf(
            "میں \"دل\" لکھوں، تُو دل تھامے", "میں \"نیند\" کہوں، تُو سو جائے", "میرے شانے پر سر رکھے تُو",
            "تجھے چین زرا سا ہو جائے", "پھر شین لکھوں، تیری نیند اُڑے", "جب قاف لکھوں، تجھے کچھ کچھ ہو",
            "قسمت میں مری", "جو میں کہوں", "تاجدارِ حرم", "بےچین لکھوں، بے چین ہو تُو", "ساحلوں پرندوں۔"
        )
        songs += "devanagari-real" to listOf(
            "हम तेरे बिन अब रह नहीं सकते", "तेरे बिना क्या वजूद मेरा", "तुझसे जुदा गर हो जाएँगे",
            "तो ख़ुद से ही हो जाएँगे जुदा", "क्योंकि तुम ही हो", "अब तुम ही हो", "ज़िन्दगी अब तुम ही हो।",
            "मैं जाऊँ कहाँ, तू आये", "सौ २०० ३०० बार", "love तुझसे है baby"
        )
        songs += "roman-real" to listOf(
            "Hum tere bin ab reh nahi sakte", "Tere bina kya wajood mera", "Tujhse juda agar ho jaayenge",
            "Toh khud se hi ho jaayenge judaa", "Kyunki tum hi ho", "Main tujhko dil de baitha baby",
            "Kesariya tera ishq hai piya", "Love storiyan, don't stop the party", "Zindagi tijoriyaan"
        )
        songs += "indic-real" to listOf(
            "ਮੈਂ ਤੈਨੂੰ ਪਿਆਰ ਕਰਦਾ ਹਾਂ", "ਪੱਕਾ ਯਾਰ ਤੂੰ ਮੇਰਾ", "ੲਿਹ ੳੁਹ", "আমি তোমাকে ভালোবাসি", "নৎ ড় ৰ ৱ", "ప్రేమ నేను నిన్ను",
            "நான் உன்னை காதலிக்கிறேன்", "ನಿನ್ನ ಪ್ರೀತಿ", "എന്റെ ഖൽബിലെ നീ", "ഒറ്റ ൻ ർ ൽ ൾ ൺ ൿ", "હું તને પ્રેમ કરું છું", "ମୁଁ ତୁମକୁ ଭଲ ପାଏ ୱ ୟ",
            "తెలుగు ౘ ౙ ౚ", "৩ ௫ ౭ ੨ १ hello তুমি ਤੂੰ"
        )
        songs += "english" to listOf(
            "I don't wanna live forever", "Cause I know I'll be living in vain", "Main street is where we met",
            "Hey there Delilah, what's it like in New York City?", "Tum is not a word"
        )

        fun chunks(words: List<String>, perLine: Int, perSong: Int, name: String) {
            words.chunked(perLine).map { it.joinToString(" ") }.chunked(perSong)
                .forEachIndexed { i, lines -> songs += "$name-$i" to lines }
        }
        chunks(Lexicon.URDU.keys.toList(), 6, 10, "urdu-lexicon")
        chunks(Lexicon.URDU.keys.toList().reversed(), 5, 10, "urdu-lexicon-rev") // میں after every word
        chunks(Lexicon.URDU.values.toList(), 6, 10, "devanagari-lexicon")
        val roman = Lexicon.romanToDevanagari(Transliterator::devanagariWordToRoman).keys.toList()
        chunks(roman, 6, 10, "roman-lexicon")
        chunks(roman.zip(Lexicon.ENGLISH.toList() + Lexicon.ENGLISH.toList() + Lexicon.ENGLISH.toList()) { a, b -> "$a $b" }, 4, 10, "roman-mixed")

        // Seeded random text: words built from each script's letters and marks, plus punctuation,
        // digits, joiners and emoji between them.
        val rnd = Random(42)
        val urdu = "ابپتٹثجچحخدڈذرڑزژسشصضطظعغفقکگلمنںوہھءیےآؤئۓ".toList() + listOf('َ', 'ِ', 'ُ', 'ّ', 'ْ', 'ٰ', 'ً', 'ي', 'ك', 'ه', 'ة', 'ـ', 'ݨ', 'ڻ')
        val deva = (0x0900..0x097F).map { it.toChar() }
        val indic = Indic.entries.flatMap { sc -> (0x00..0x7F).map { (sc.base + it).toChar() } }
        val latin = ('a'..'z').toList() + ('A'..'Z').toList() + listOf('\'')
        val syll = listOf("ka", "kha", "ga", "cha", "ja", "ta", "da", "na", "pa", "ba", "ma", "ya", "ra", "la", "wa", "sa", "sha",
            "ha", "aa", "ee", "oo", "ai", "au", "ei", "n", "m", "r", "i", "u", "e", "o", "yaan", "ein", "oon", "chh", "dh", "bh", "x", "q", "z", "f")
        val between = listOf(" ", " ", " ", ", ", "، ", "۔ ", "। ", "\"", " - ", "‌", "‍", "😀", "٣", "۴", "२", "7", "؟", "?", "\t", "﻿")
        fun word(pool: List<Char>) = (1..rnd.nextInt(1, 8)).map { pool[rnd.nextInt(pool.size)] }.joinToString("")
        fun romanWord() = (1..rnd.nextInt(1, 4)).joinToString("") { syll[rnd.nextInt(syll.size)] }
        repeat(60) { s ->
            songs += "random-$s" to (1..10).map {
                (1..rnd.nextInt(1, 9)).joinToString("") {
                    val w = when (rnd.nextInt(5)) { 0 -> word(urdu); 1 -> word(deva); 2 -> word(latin); 3 -> word(indic); else -> romanWord() }
                    w + between[rnd.nextInt(between.size)]
                }
            }
        }
        repeat(30) { s ->
            // Roman Hindi songs (enough markers to be detected) with made-up words in them
            songs += "random-roman-$s" to (1..8).map {
                (1..rnd.nextInt(2, 7)).joinToString(" ") { if (rnd.nextInt(3) == 0) Lexicon.HINDI_MARKERS.random(rnd) else romanWord() }
            }
        }

        val cases = JsonArray()
        // Roman and Devanagari for every song; the other Indian scripts for every third song plus the real ones,
        // which covers every code path without making the fixture huge.
        val indicTargets = LyricsScript.entries.filter { it.indic != null }
        for ((i, pair) in songs.withIndex()) for (target in listOf(LyricsScript.ROMAN, LyricsScript.DEVANAGARI) +
            (if (i % 3 == 0 || pair.first.endsWith("-real")) indicTargets else emptyList())) {
            val (name, lines) = pair
            cases.add(JsonObject().apply {
                addProperty("name", name)
                addProperty("target", target.name)
                add("lines", JsonArray().apply { lines.forEach(::add) })
                add("out", JsonArray().apply { Transliterator.convert(lines, target).forEach(::add) })
            })
        }
        return JsonObject().apply {
            addProperty("about", "Generated by TransliterationParityTest.kt; checked by Kotlin and by vscode/src/test/translitParity.test.ts")
            add("cases", cases)
        }
    }
}

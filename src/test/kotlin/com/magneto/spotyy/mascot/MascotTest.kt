package com.magneto.spotyy.mascot

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class MascotTest {

    private val beatMs = 60_000.0 / MascotMotion.DEFAULT_BPM

    @Test
    fun `dancing bounces on the beat and runs the 24-beat routine`() {
        val ground = MascotMotion.pose(true, 0)
        val top = MascotMotion.pose(true, (beatMs / 2).toLong())
        assertEquals(0.0, ground.hop, 1e-9)
        assertTrue(top.hop > 0.7)
        assertFalse(top.eyesClosed)
        fun at(beat: Double) = MascotMotion.pose(true, beat, 0)
        // head bob: tilts and looks to the side
        assertTrue(at(0.5).headTilt > 10 && at(0.5).lookX > 3)
        // wave: left paw high over the head, then a spin on beat 7
        assertTrue(at(5.5).pawLeft > 1.2)
        assertTrue(at(7.5).rotation > 150)
        // side steps, then both paws up
        assertTrue(at(9.0).shiftX > 7 && at(11.0).shiftX < -7)
        assertTrue(at(10.75).pawLeft > 1.0 && at(10.75).pawRight > 1.0)
        // the big jump, then a reverse spin
        assertTrue(at(14.5).hop > 1.3)
        assertTrue(at(15.5).rotation < -150)
        // clapping and twist
        assertTrue(at(16.25).pawLeft > 1.0 && at(16.25).pawRight > 1.0)
        assertTrue(abs(at(20.75).rotation) > 10)
        // the routine loops
        val p1 = at(2.3)
        val p2 = at(2.3 + MascotMotion.ROUTINE_BEATS)
        assertEquals(p1.hop, p2.hop, 1e-9)
        assertEquals(p1.headTilt, p2.headTilt, 1e-9)
        assertEquals(p1.pawLeft, p2.pawLeft, 1e-9)
        // ears and tail move while dancing
        assertNotEquals(at(0.2).earLeft, at(0.6).earLeft)
        assertNotEquals(at(0.2).tail, at(0.6).tail)
    }

    @Test
    fun `asleep on the ground`() {
        for (t in longArrayOf(0, 777, 5_000)) {
            val p = MascotMotion.pose(false, t)
            assertTrue(p.eyesClosed)
            assertEquals(0.0, p.hop, 0.0)
            assertTrue(p.zPhase in 0.0..1.0)
        }
    }

    @Test
    fun `every state has its own look`() {
        val waiting = (0L..6000L step 50).map { MascotMotion.pose(MascotState.WAITING, 0.0, it, it) }
        assertTrue(waiting.all { it.hop == 0.0 && it.zPhase < 0 }) // sitting, awake
        assertTrue(waiting.any { it.eyesClosed } && waiting.any { !it.eyesClosed }) // blinks
        assertTrue(waiting.maxOf { it.lookX } > 3 && waiting.minOf { it.lookX } < -3) // looks around
        val party = MascotMotion.pose(MascotState.CELEBRATING, 0.0, 0, MascotMotion.CELEBRATE_MS / 4)
        assertTrue(party.happy && party.sparkle >= 0 && party.hop > 1 && party.pawLeft > 1)
        val closed = MascotMotion.pose(MascotState.CLOSED, 0.0, 1000, 1000)
        assertTrue(closed.eyesClosed && closed.alpha < 1)
        assertEquals(1.0, MascotMotion.pose(MascotState.SLEEPING, 0.0, 1000, 1000).alpha, 0.0)
    }

    @Test
    fun `director follows Spotify`() {
        val d = MascotDirector()
        assertEquals(MascotState.CLOSED, d.update(0, running = false, playing = false, track = null))
        // opening on a playing song dances straight away, no celebration
        assertEquals(MascotState.DANCING, d.update(1000, true, true, "a"))
        // a new song: celebrate, then back to dancing
        assertEquals(MascotState.CELEBRATING, d.update(2000, true, true, "b"))
        assertEquals(MascotState.CELEBRATING, d.update(2000 + MascotMotion.CELEBRATE_MS - 1, true, true, "b"))
        assertEquals(MascotState.DANCING, d.update(2000 + MascotMotion.CELEBRATE_MS, true, true, "b"))
        // pause: wait, then nap
        assertEquals(MascotState.WAITING, d.update(10_000, true, false, "b"))
        assertEquals(MascotState.WAITING, d.update(10_000 + MascotMotion.NAP_AFTER_MS - 1, true, false, "b"))
        assertEquals(MascotState.SLEEPING, d.update(10_000 + MascotMotion.NAP_AFTER_MS, true, false, "b"))
        // resume, pause again: the nap timer starts over
        assertEquals(MascotState.DANCING, d.update(40_000, true, true, "b"))
        assertEquals(MascotState.WAITING, d.update(41_000, true, false, "b"))
        // one missed reading (a slow call) changes nothing and keeps the nap timer going
        assertEquals(MascotState.WAITING, d.update(42_000, false, false, null))
        assertEquals(MascotState.SLEEPING, d.update(41_000 + MascotMotion.NAP_AFTER_MS, true, false, "b"))
        // Spotify quits for real, comes back with the same song: no celebration
        val quit = 41_000 + MascotMotion.NAP_AFTER_MS
        assertEquals(MascotState.SLEEPING, d.update(quit + 1000, false, false, null))
        assertEquals(MascotState.CLOSED, d.update(quit + MascotMotion.CLOSE_GRACE_MS, false, false, null))
        assertEquals(MascotState.DANCING, d.update(quit + 7000, true, true, "b"))
        // preview dances whatever Spotify does
        assertEquals(MascotState.DANCING, d.update(quit + 8000, false, false, null, preview = true))
    }

    @Test
    fun `tempo comes from how fast the lyrics go`() {
        fun song(wordsPerLine: Int, lineMs: Long) = (0 until 30).map { i -> i * lineMs to List(wordsPerLine) { "la" }.joinToString(" ") }
        val ballad = MascotTempo.estimate(song(4, 4000))!!   // 1 word/s
        val pop = MascotTempo.estimate(song(6, 3000))!!      // 2 words/s
        val rap = MascotTempo.estimate(song(14, 3000))!!     // ~4.7 words/s
        assertTrue("$ballad < $pop < $rap", ballad < pop && pop < rap)
        assertEquals(MascotTempo.MAX_BPM, rap, 0.0)
        assertEquals(90.0, ballad, 0.0) // the VS Code test checks the same numbers
        assertEquals(115.0, pop, 0.0)
        assertEquals(0.0, pop % 5, 0.0)
        assertNull(MascotTempo.estimate(song(1, 1000).take(5))) // too little to tell
        assertNull(MascotTempo.estimate(emptyList()))
        // only the playing song's tempo counts
        MascotTempo.update("song-a", 140.0)
        assertEquals(140.0, MascotTempo.bpmFor("song-a"), 0.0)
        assertEquals(MascotMotion.DEFAULT_BPM, MascotTempo.bpmFor("song-b"), 0.0)
        MascotTempo.update("song-a", null)
        assertEquals(MascotMotion.DEFAULT_BPM, MascotTempo.bpmFor("song-a"), 0.0)
    }

    /**
     * The VS Code port (vscode/media/mascotMotion.js) must move exactly like this. Regenerate the shared
     * fixture after changing the motion: SPOTYY_REGEN_MASCOT=1 ./gradlew test --tests '*MascotTest*'
     */
    @Test
    fun `motion parity fixture`() {
        val file = File("vscode/src/test/fixtures/mascot-motion.json")
        data class Case(val st: MascotState, val beats: Double, val t: Long, val mood: MascotMood, val walk: Int)
        val cases = buildList {
            for (st in MascotState.entries) for (mood in MascotMood.entries) for (walk in intArrayOf(0, -1, 1)) {
                // mood and walking only change the dance
                if (st != MascotState.DANCING && (mood != MascotMood.GROOVE || walk != 0)) continue
                var k = 0
                while (k < 24 * 8 + 3) {
                    val beats = k / 8.0 + 0.0137
                    val t = (k * 173L) % 9000
                    add(Case(st, beats, t, mood, walk))
                    k += if (st != MascotState.DANCING) 7 else if (walk == 0) 1 else 3
                }
            }
        }
        fun num(d: Double) = "%.9f".format(java.util.Locale.ROOT, d).trimEnd('0').trimEnd('.').let { if (it == "-0") "0" else it }
        val json = cases.joinToString(",\n", "[\n", "\n]\n") { (st, beats, t, mood, walk) ->
            val since = (t * 7) % 20_000 / 10
            val p = MascotMotion.pose(st, beats, t, since, mood, walk)
            "{\"state\":\"${st.name}\",\"mood\":\"${mood.id}\",\"walk\":$walk,\"beats\":${num(beats)},\"t\":$t,\"since\":$since,\"pose\":{" +
                listOf("hop" to p.hop, "rotation" to p.rotation, "squash" to p.squash, "earLeft" to p.earLeft,
                    "earRight" to p.earRight, "tail" to p.tail, "pawLeft" to p.pawLeft, "pawRight" to p.pawRight,
                    "breathe" to p.breathe, "zPhase" to p.zPhase, "headTilt" to p.headTilt, "lookX" to p.lookX,
                    "shiftX" to p.shiftX, "sparkle" to p.sparkle, "alpha" to p.alpha,
                    "footLeft" to p.footLeft, "footRight" to p.footRight)
                    .joinToString(",") { (n, v) -> "\"$n\":${num(v)}" } +
                ",\"eyesClosed\":${p.eyesClosed},\"happy\":${p.happy}}}"
        }
        if (System.getenv("SPOTYY_REGEN_MASCOT") == "1" || !file.exists()) file.writeText(json)
        assertEquals("mascot-motion.json is stale: SPOTYY_REGEN_MASCOT=1 ./gradlew test --tests '*MascotTest*'", file.readText(), json)
    }

    @Test
    fun `after the preview stops, a paused mascot waits and then naps`() {
        val d = MascotDirector()
        var now = 0L
        while (now < 10_000) { d.update(now, true, false, "a|b", preview = true); now += 33 }
        assertEquals(MascotState.DANCING, d.state)
        val off = now
        while (now < off + MascotMotion.NAP_AFTER_MS - 100) {
            assertEquals(MascotState.WAITING, d.update(now, true, false, "a|b"))
            now += 33
        }
        now = off + MascotMotion.NAP_AFTER_MS
        assertEquals(MascotState.SLEEPING, d.update(now, true, false, "a|b"))
    }

    @Test
    fun `roaming walks between dance moves and turns round at the ends`() {
        // walks during routine beats 0-4 and 16-20 (no spins there), dances in place otherwise
        assertEquals(1.0, MascotMotion.walkWeight(2.0), 0.0)
        assertEquals(1.0, MascotMotion.walkWeight(18.0), 0.0)
        assertEquals(0.0, MascotMotion.walkWeight(10.0), 0.0)
        assertEquals(0.0, MascotMotion.walkWeight(7.5), 0.0) // the spin
        assertEquals(0.5, MascotMotion.walkWeight(16.25), 1e-9) // eases in
        // while walking, feet step in turn and it leans the way it goes
        val left = MascotMotion.pose(MascotState.DANCING, 2.5, 0, 0, MascotMood.GROOVE, -1)
        val right = MascotMotion.pose(MascotState.DANCING, 2.5, 0, 0, MascotMood.GROOVE, 1)
        assertTrue(left.lookX < 0 && right.lookX > 0)
        assertTrue(left.footLeft > 0.9 && left.footRight == 0.0)
        assertEquals(MascotMotion.pose(MascotState.DANCING, 10.0, 0, 0), MascotMotion.pose(MascotState.DANCING, 10.0, 0, 0, MascotMood.GROOVE, 1))
        // asleep, it doesn't walk
        assertEquals(MascotMotion.pose(MascotState.SLEEPING, 2.0, 500, 0), MascotMotion.pose(MascotState.SLEEPING, 2.0, 500, 0, MascotMood.GROOVE, 1))
        // bounces off both ends of the lane
        var r = MascotRoam(10.0, -1)
        r = r.advance(1.0, 1.0, 30.0, 100.0)
        assertEquals(MascotRoam(20.0, 1), r)
        r = r.advance(3.0, 1.0, 30.0, 100.0)
        assertEquals(MascotRoam(90.0, -1), r)
        assertEquals(MascotRoam(90.0, -1), r.advance(2.0, 0.0, 30.0, 100.0)) // not walking: stays
        assertEquals(MascotRoam(0.0, 1), MascotRoam(50.0, 1).advance(1.0, 1.0, 30.0, 0.0))
        assertTrue(MascotMotion.stepPerBeat(MascotMood.CHILL) < MascotMotion.stepPerBeat(MascotMood.HYPE))
        assertEquals(MascotMovement.ROAMING, MascotMovement.fromId(null))
        assertEquals(MascotMovement.FIXED, MascotMovement.fromId("fixed"))
        assertEquals(listOf("roaming", "fixed"), MascotMovement.entries.map { it.id }) // same ids as VS Code

        // the same walk as VS Code's, step by step (vscode/src/test/fixtures/mascot-roam.json)
        val file = File("vscode/src/test/fixtures/mascot-roam.json")
        var roam = MascotRoam(120.0, -1)
        var beats = 0.0
        val steps = buildList {
            for (i in 0 until 400) {
                val db = 0.05 + (i % 7) * 0.013
                beats += db
                roam = roam.advance(db, MascotMotion.walkWeight(beats), 27.0, 300.0)
                add("{\"beats\":${"%.9f".format(java.util.Locale.ROOT, beats)},\"db\":${"%.9f".format(java.util.Locale.ROOT, db)},\"x\":${"%.9f".format(java.util.Locale.ROOT, roam.x)},\"dir\":${roam.dir}}")
            }
        }
        assertTrue(steps.joinToString().contains("\"dir\":1") && steps.joinToString().contains("\"dir\":-1"))
        val json = steps.joinToString(",\n", "[\n", "\n]\n")
        if (System.getenv("SPOTYY_REGEN_MASCOT") == "1" || !file.exists()) file.writeText(json)
        assertEquals("mascot-roam.json is stale: SPOTYY_REGEN_MASCOT=1 ./gradlew test --tests '*MascotTest*'", file.readText(), json)
    }

    /** Song → mood guesses; VS Code (src/mascot.ts) must give the same answers (fixture regenerated as above). */
    @Test
    fun `mood comes from the song title and artist`() {
        val songs = listOf(
            "Badshah" to "Paani Paani", "Yo Yo Honey Singh" to "Blue Eyes", "Eminem" to "Lose Yourself",
            "Arijit Singh" to "Tum Hi Ho", "Nusrat Fateh Ali Khan" to "Afreen Afreen", "Faheem Abdullah" to "Ishq",
            "Arijit Singh" to "Kesariya - Dance Mix", "Badshah" to "Genda Phool (Slowed + Reverb)",
            "Talwiinder" to "Haseen", "Unknown" to "Sufi Night", "Someone" to "Party All Night",
            "Lo-Fi Beats" to "Late Night Lofi", "KR\$NA" to "Machayenge", "Coldplay" to "Yellow",
            "Lil Nas X" to "Industry Baby", "Someone" to "Dil Diyan Gallan", "Someone" to "Bass Boosted Bangers",
            "" to "", "Vishal-Shekhar" to "Dil Dhadakne Do", "The Weeknd" to "Blinding Lights",
        )
        val g = { a: String, t: String -> MascotTempo.guessMood(a, t) }
        assertEquals(MascotMood.HYPE, g("Badshah", "Paani Paani"))
        assertEquals(MascotMood.CHILL, g("Arijit Singh", "Tum Hi Ho"))
        assertEquals(MascotMood.CHILL, g("Faheem Abdullah", "Ishq"))
        assertEquals(MascotMood.HYPE, g("Arijit Singh", "Kesariya - Dance Mix")) // the title wins
        assertEquals(MascotMood.CHILL, g("Badshah", "Genda Phool (Slowed + Reverb)"))
        assertEquals(MascotMood.CHILL, g("Unknown", "Sufi Night"))
        assertEquals(MascotMood.HYPE, g("Someone", "Party All Night"))
        assertEquals(null, g("Coldplay", "Yellow"))
        assertEquals(null, g("", ""))
        assertEquals(MascotMood.HYPE, g("KR\$NA", "Machayenge"))
        // no clue in the name: the lyrics' pace decides; the style then keeps the tempo in its range
        assertEquals(MascotMood.HYPE, MascotTempo.mood(null, 140.0))
        assertEquals(MascotMood.CHILL, MascotTempo.mood(null, 90.0))
        assertEquals(MascotMood.GROOVE, MascotTempo.mood(null, null))
        assertEquals(MascotMood.CHILL, MascotTempo.mood(MascotMood.CHILL, 140.0))
        assertEquals(100.0, MascotTempo.bpm(MascotMood.CHILL, 140.0), 0.0)
        assertEquals(84.0, MascotTempo.bpm(MascotMood.CHILL, null), 0.0)
        assertEquals(130.0, MascotTempo.bpm(MascotMood.HYPE, 110.0), 0.0)
        assertEquals(140.0, MascotTempo.bpm(MascotMood.HYPE, null), 0.0)
        assertEquals("arijit singh|tum hi ho", com.magneto.spotyy.nowplaying.TrackMeta("Arijit Singh", "Tum Hi Ho").key)
        assertEquals(MascotMood.CHILL, MascotTempo.moodFor("arijit singh|tum hi ho"))
        assertEquals(84.0, MascotTempo.bpmFor("arijit singh|tum hi ho"), 0.0)

        val file = File("vscode/src/test/fixtures/mascot-mood.json")
        val json = songs.joinToString(",\n", "[\n", "\n]\n") { (a, t) ->
            fun q(x: String) = "\"" + x.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            "{\"artist\":${q(a)},\"title\":${q(t)},\"mood\":${g(a, t)?.let { q(it.id) } ?: "null"}}"
        }
        if (System.getenv("SPOTYY_REGEN_MASCOT") == "1" || !file.exists()) file.writeText(json)
        assertEquals("mascot-mood.json is stale: SPOTYY_REGEN_MASCOT=1 ./gradlew test --tests '*MascotTest*'", file.readText(), json)
    }

    @Test
    fun `slow songs sway gently and fast songs dance bigger`() {
        var chillHop = 0.0; var grooveHop = 0.0; var hypeHop = 0.0; var chillSpin = 0.0
        var k = 0.0
        while (k < 24) {
            chillHop = maxOf(chillHop, MascotMotion.dance(k, 0, MascotMood.CHILL).hop)
            grooveHop = maxOf(grooveHop, MascotMotion.dance(k, 0, MascotMood.GROOVE).hop)
            hypeHop = maxOf(hypeHop, MascotMotion.dance(k, 0, MascotMood.HYPE).hop)
            chillSpin = maxOf(chillSpin, kotlin.math.abs(MascotMotion.dance(k, 0, MascotMood.CHILL).rotation))
            k += 0.05
        }
        assertTrue("chill barely leaves the ground: $chillHop", chillHop < 0.2)
        assertTrue("chill never spins: $chillSpin", chillSpin < 10)
        assertTrue("hype jumps higher: $hypeHop vs $grooveHop", hypeHop > grooveHop)
        assertTrue(hypeHop <= 1.4)
        assertTrue((0 until 80).any { MascotMotion.dance(it / 10.0, 0, MascotMood.CHILL).happy }) // ^^ in bliss
    }

    @Test
    fun `characters have unique saved ids and the default is the bear`() {
        val ids = MascotCharacter.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(MascotCharacter.CUSTOM_ID !in ids)
        assertEquals(listOf("bear", "cat", "bunny", "panda", "dog", "fox", "hamster", "koala"), ids) // VS Code uses the same ids
        assertEquals(MascotCharacter.TOFFEE, MascotCharacter.DEFAULT)
        assertEquals(null, MascotCharacter.fromId("bop")) // pre-release id falls back to the bear
        assertEquals(MascotCharacter.MOCHI, MascotCharacter.fromId("bunny"))
        assertEquals(null, MascotCharacter.fromId("custom"))
    }

    @Test
    fun `every character paints visible pixels at status bar size and at large size`() {
        for (c in MascotCharacter.entries) for (size in intArrayOf(40, 200)) {
            val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            MascotPainter.paint(g, size, size, MascotMotion.pose(true, 250), c)
            g.dispose()
            var opaque = 0
            for (y in 0 until size) for (x in 0 until size) if ((img.getRGB(x, y) ushr 24) > 0) opaque++
            assertTrue("${c.displayName} drew $opaque pixels at $size px", opaque > size * size / 6)
        }
        // Optional sprite sheet for eyeballing the design: SPOTYY_MASCOT_SHEET=/path/sheet.png
        System.getenv("SPOTYY_MASCOT_SHEET")?.let { path ->
            val cell = 160
            val times = longArrayOf(0, 125, 250, 375, 500, 625, 3625, 3750, 3875)
            val rows = MascotCharacter.entries
            val sheet = BufferedImage(cell * (times.size + 2), cell * rows.size, BufferedImage.TYPE_INT_ARGB)
            val g = sheet.createGraphics()
            rows.forEachIndexed { r, c ->
                val y0 = r * cell
                g.color = java.awt.Color(0x2B2D30); g.fillRect(0, y0, sheet.width, cell / 2)
                g.color = java.awt.Color(0xF7F8FA); g.fillRect(0, y0 + cell / 2, sheet.width, cell / 2)
                times.forEachIndexed { i, t ->
                    val gi = g.create(i * cell, y0, cell, cell) as java.awt.Graphics2D
                    MascotPainter.paint(gi, cell, cell, MascotMotion.pose(true, t), c); gi.dispose()
                }
                for (k in 0..1) {
                    val gi = g.create((times.size + k) * cell, y0, cell, cell) as java.awt.Graphics2D
                    MascotPainter.paint(gi, cell, cell, MascotMotion.pose(false, 600L + k * 900), c); gi.dispose()
                }
            }
            g.dispose()
            ImageIO.write(sheet, "png", File(path))
        }
    }

    /**
     * Optional frames for the preview GIF, every state one by one:
     * SPOTYY_MASCOT_FRAMES=/dir writes 0000.png… plus frames.tsv (file, name, animal, label, kind, bpm).
     */
    @Test
    fun `writes animation frames on request`() {
        val dir = System.getenv("SPOTYY_MASCOT_FRAMES") ?: return
        File(dir).mkdirs()
        val size = 200
        val fps = 15
        val rows = StringBuilder()
        var n = 0
        fun segment(c: MascotCharacter, label: String, kind: String, st: MascotState, ms: Long, bpm: Double = 120.0, fromBeat: Double = 0.0) {
            val frames = (ms * fps / 1000).toInt()
            for (i in 0 until frames) {
                val t = i * 1000L / fps
                val beats = fromBeat + t / (60_000.0 / bpm)
                val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
                val g = img.createGraphics()
                MascotPainter.paint(g, size, size, MascotMotion.pose(st, beats, t, t), c)
                g.dispose()
                val name = "%04d.png".format(n++)
                ImageIO.write(img, "png", File(dir, name))
                rows.append("$name\t${c.displayName}\t${c.animal}\t$label\t$kind\t${bpm.toInt()}\n")
            }
        }
        val bear = MascotCharacter.DEFAULT
        val beat = 60_000.0 / 120
        segment(bear, "Music playing", "play", MascotState.DANCING, (24 * beat).toLong())
        segment(bear, "New song!", "new", MascotState.CELEBRATING, MascotMotion.CELEBRATE_MS)
        segment(bear, "Fast song", "play", MascotState.DANCING, (8 * 60_000.0 / 150).toLong(), bpm = 150.0, fromBeat = 4.0)
        segment(bear, "Paused: waiting", "pause", MascotState.WAITING, 4000)
        segment(bear, "Paused a while: asleep", "pause", MascotState.SLEEPING, 3000)
        segment(bear, "Spotify closed", "closed", MascotState.CLOSED, 2500)
        for (c in MascotCharacter.entries.filter { it != bear }) {
            segment(c, "Music playing", "play", MascotState.DANCING, (8 * beat).toLong(), fromBeat = 12.0)
            segment(c, "New song!", "new", MascotState.CELEBRATING, MascotMotion.CELEBRATE_MS)
            segment(c, "Paused: asleep", "pause", MascotState.SLEEPING, 2000)
        }
        File(dir, "frames.tsv").writeText(rows.toString())
    }

    @Test
    fun `size is kept in range and presets are in order`() {
        assertEquals(50, MascotSettings.clampSize(10))
        assertEquals(200, MascotSettings.clampSize(999))
        assertEquals(130, MascotSettings.clampSize(130))
        val pcts = MascotSettings.SIZE_PRESETS.map { it.second }
        assertEquals(listOf(75, 100, 140), pcts) // VS Code offers the same
        assertTrue(MascotSettings.DEFAULT_SIZE in pcts)
    }

    @Test
    fun `custom image validation`() {
        val dir = java.nio.file.Files.createTempDirectory("mascot").toFile()
        val gif = File(dir, "cat.GIF").apply { writeBytes(ByteArray(10)) }
        val txt = File(dir, "notes.txt").apply { writeText("x") }
        val big = File(dir, "big.png").apply { java.io.RandomAccessFile(this, "rw").use { it.setLength(MascotSettings.MAX_IMAGE_BYTES + 1) } }
        assertNull(MascotSettings.imageProblem(""))
        assertNull(MascotSettings.imageProblem(gif.path))
        assertEquals("File not found", MascotSettings.imageProblem(File(dir, "missing.png").path))
        assertEquals("Use a PNG, GIF or JPG image", MascotSettings.imageProblem(txt.path))
        assertEquals("Image is larger than 8 MB", MascotSettings.imageProblem(big.path))
        dir.deleteRecursively()
    }
}

package com.magneto.spotyy.mascot

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * One animation frame of Spotyy's mascot. Pure maths, ported 1:1 to the VS Code extension
 * (vscode/media/mascotMotion.js); both are checked against vscode/src/test/fixtures/mascot-motion.json.
 *
 * States ([MascotState], picked by [MascotDirector]):
 *  - DANCING: music plays. Spotify gives us no beat information, so it dances to a tempo ([MascotTempo])
 *    and runs a 24-beat routine, then starts over:
 *     - beats 0–3   head bob: bounces, tilts its head side to side and looks left and right
 *     - beats 4–7   wave: waves one paw high over its head, then a full spin
 *     - beats 8–11  side steps: steps left and right, then both paws up
 *     - beats 12–15 quick little hops, a big jump, then a spin the other way
 *     - beats 16–19 clapping: paws clap together twice a beat, ears flapping
 *     - beats 20–23 twist: hips swing side to side, double time
 *    Ears flap and the tail wags all the way through.
 *  - CELEBRATING: a new song started: happy jumps with paws up, ^^ eyes and sparkles.
 *  - WAITING: paused: sits and waits, blinking, looking around and tapping a paw.
 *  - SLEEPING: paused for a while: falls asleep, "z z".
 *  - CLOSED: Spotify isn't running: fast asleep and faded.
 */
enum class MascotState { DANCING, CELEBRATING, WAITING, SLEEPING, CLOSED }

/**
 * How a song feels, guessed by [MascotTempo]: it changes the dance's style, not only its speed.
 *  - CHILL (sufi, romantic, lofi…): a gentle sway, paws slowly up, eyes closed in bliss; no jumps or spins.
 *  - GROOVE: the 24-beat routine.
 *  - HYPE (party, rap, EDM…): the routine with higher hops, bigger moves and wilder ears and tail.
 * [bpm] is the tempo used when the lyrics don't tell us better. Ids are shared with VS Code.
 */
enum class MascotMood(val id: String, val bpm: Double) {
    CHILL("chill", 84.0), GROOVE("groove", 120.0), HYPE("hype", 140.0);

    companion object {
        fun fromId(id: String?): MascotMood = entries.firstOrNull { it.id == id } ?: GROOVE
    }
}

data class MascotPose(
    /** 0 = on the ground, 1 = a normal hop, up to ~1.35 for the big jump. */
    val hop: Double,
    /** Whole-body tilt in degrees (sway + spins). */
    val rotation: Double,
    /** Squash on landing: x scale; y scale is the inverse change. */
    val squash: Double,
    val earLeft: Double,
    val earRight: Double,
    val tail: Double,
    /** How far each paw is raised: 0 = resting, 1 = up, ~1.6 = high over the head (waving). */
    val pawLeft: Double,
    val pawRight: Double,
    val eyesClosed: Boolean,
    /** Sleep breathing scale, 1.0 while dancing. */
    val breathe: Double,
    /** 0..1 progress of the floating "z", or -1 when awake. */
    val zPhase: Double,
    /** Head tilt in degrees (ears, face and headphones tip over together). */
    val headTilt: Double = 0.0,
    /** Face turned left (-) or right (+), in design-grid units. */
    val lookX: Double = 0.0,
    /** Side step: the whole mascot moves left (-) or right (+), in design-grid units. */
    val shiftX: Double = 0.0,
    /** Happy ^^ eyes (celebrating). */
    val happy: Boolean = false,
    /** 0..1 progress of the sparkles around a celebrating mascot, or -1. */
    val sparkle: Double = -1.0,
    /** Opacity: faded while Spotify is closed. */
    val alpha: Double = 1.0,
    /** How far each foot is lifted while walking (0 = on the ground, 1 = a full step). */
    val footLeft: Double = 0.0,
    val footRight: Double = 0.0,
)

/**
 * Where the mascot dances: FIXED above the Spotyy logo, or ROAMING, walking left and right over the Spotyy
 * widget between dance moves ([MascotRoam]). Ids are the saved setting values, the same in VS Code.
 */
enum class MascotMovement(val id: String) {
    ROAMING("roaming"), FIXED("fixed");

    companion object {
        val DEFAULT = ROAMING
        fun fromId(id: String?): MascotMovement = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * A roaming mascot's place along its lane: [x] in pixels from the lane's left end, walking in [dir]
 * (+1 right, -1 left). It only moves while walking ([MascotMotion.walkWeight]) and turns around at both
 * ends. Pure; the same maths runs in vscode/media/mascotMotion.js.
 */
data class MascotRoam(val x: Double, val dir: Int) {
    /** After [dBeats] more beats at walking weight [weight], [step] px a beat, on a lane [lane] px wide. */
    fun advance(dBeats: Double, weight: Double, step: Double, lane: Double): MascotRoam {
        if (lane <= 0) return MascotRoam(0.0, dir)
        var nx = x + dir * step * weight * dBeats
        var nd = dir
        if (nx > lane) { nx = 2 * lane - nx; nd = -1 }
        if (nx < 0) { nx = -nx; nd = 1 }
        return MascotRoam(nx.coerceIn(0.0, lane), nd)
    }
}

object MascotMotion {
    const val DEFAULT_BPM = 120.0
    const val ROUTINE_BEATS = 24
    const val CELEBRATE_MS = 1600L
    /** After this long paused, waiting turns into sleeping. */
    const val NAP_AFTER_MS = 15_000L
    /**
     * Spotify counts as closed only after it has been gone this long. A single missed reading (a slow
     * playerctl/AppleScript/PowerShell call under load) then changes nothing, and doesn't restart the nap timer.
     */
    const val CLOSE_GRACE_MS = 5_000L

    /** Convenience for a steady [DEFAULT_BPM], as in previews and tests: dancing, or asleep. */
    fun pose(dancing: Boolean, tMs: Long): MascotPose = pose(dancing, tMs / (60_000.0 / DEFAULT_BPM), tMs)

    /** Pose for any [state]; [sinceMs] is how long the mascot has been in it, [beats] as in the dancing pose. */
    fun pose(state: MascotState, beats: Double, tMs: Long, sinceMs: Long, mood: MascotMood = MascotMood.GROOVE,
             walkDir: Int = 0): MascotPose = when (state) {
        MascotState.DANCING -> if (walkDir == 0) dance(beats, tMs, mood) else roaming(beats, tMs, mood, walkDir)
        MascotState.SLEEPING -> pose(false, beats, tMs)
        MascotState.CLOSED -> pose(false, beats, tMs).copy(alpha = 0.5, headTilt = -10.0, earLeft = -18.0, earRight = 18.0)
        MascotState.WAITING -> waiting(tMs, sinceMs)
        MascotState.CELEBRATING -> celebrating(sinceMs)
    }

    /** Routine beats where a roaming mascot walks instead of dancing in place: no spins happen there. */
    private val WALK_STARTS = doubleArrayOf(0.0, 16.0)
    private const val WALK_BEATS = 4.0
    private const val WALK_EASE = 0.5

    /** 0 = dancing in place, 1 = walking; eases over half a beat at each end of a walk. Pure. */
    fun walkWeight(beats: Double): Double {
        val ph = beats.mod(ROUTINE_BEATS.toDouble())
        for (start in WALK_STARTS) {
            val u = ph - start
            if (u >= 0 && u <= WALK_BEATS) return min(1.0, min(u, WALK_BEATS - u) / WALK_EASE)
        }
        return 0.0
    }

    /** How far a roaming mascot steps per beat, as a fraction of its own width: small steps, slower for slow songs. */
    fun stepPerBeat(mood: MascotMood): Double = when (mood) {
        MascotMood.CHILL -> 0.08
        MascotMood.GROOVE -> 0.14
        MascotMood.HYPE -> 0.2
    }

    /** Dancing while roaming: the dance, blended into a walk in [dir] during the walking beats. */
    private fun roaming(beats: Double, tMs: Long, mood: MascotMood, dir: Int): MascotPose {
        val d = dance(beats, tMs, mood)
        val w = walkWeight(beats)
        if (w <= 0) return d
        return mix(d, walk(beats, mood, dir), w)
    }

    /**
     * A bouncy little walk in [dir]: one step a beat, feet lifting in turn, paws swinging, leaning and
     * looking where it's going. Hype songs bounce higher, chill ones barely leave the ground.
     */
    fun walk(beats: Double, mood: MascotMood, dir: Int): MascotPose {
        val s = sin(PI * beats)
        val bounce = abs(s)
        val k = when (mood) {
            MascotMood.CHILL -> 0.4
            MascotMood.GROOVE -> 1.0
            MascotMood.HYPE -> 1.5
        }
        return MascotPose(
            hop = 0.22 * k * bounce, rotation = 5.0 * dir + 5 * s,
            squash = 1 + 0.05 * (1 - bounce),
            earLeft = 10 * k * sin(2 * PI * beats), earRight = -10 * k * sin(2 * PI * beats + 0.6),
            tail = 28 * sin(2 * PI * beats),
            pawLeft = 0.3 + 0.3 * s, pawRight = 0.3 - 0.3 * s,
            eyesClosed = false, breathe = 1.0, zPhase = -1.0,
            headTilt = 6 * sin(PI * beats), lookX = 3.0 * dir,
            footLeft = max(0.0, s), footRight = max(0.0, -s),
        )
    }

    private fun mix(a: MascotPose, b: MascotPose, w: Double): MascotPose {
        fun m(x: Double, y: Double) = x + (y - x) * w
        return MascotPose(
            hop = m(a.hop, b.hop), rotation = m(a.rotation, b.rotation), squash = m(a.squash, b.squash),
            earLeft = m(a.earLeft, b.earLeft), earRight = m(a.earRight, b.earRight), tail = m(a.tail, b.tail),
            pawLeft = m(a.pawLeft, b.pawLeft), pawRight = m(a.pawRight, b.pawRight),
            eyesClosed = false, breathe = m(a.breathe, b.breathe), zPhase = -1.0,
            headTilt = m(a.headTilt, b.headTilt), lookX = m(a.lookX, b.lookX), shiftX = m(a.shiftX, b.shiftX),
            happy = if (w < 0.5) a.happy else b.happy,
            footLeft = m(a.footLeft, b.footLeft), footRight = m(a.footRight, b.footRight),
        )
    }

    /** The dancing pose in the style of [mood]. */
    fun dance(beats: Double, tMs: Long, mood: MascotMood): MascotPose = when (mood) {
        MascotMood.CHILL -> chill(beats)
        MascotMood.GROOVE -> pose(true, beats, tMs)
        MascotMood.HYPE -> hype(pose(true, beats, tMs))
    }

    /**
     * A slow song: swaying side to side over 4 beats, the head following a little late; in the second half of
     * each 8-beat phrase the paws slowly rise, as if holding up a light at a concert, with blissful ^^ eyes.
     */
    private fun chill(beats: Double): MascotPose {
        val ph = beats.mod(8.0)
        val sway = sin(PI * ph / 2)
        val bounce = abs(sin(PI * ph))
        val up = bump(ph, 4.0, 8.0)
        return MascotPose(
            hop = 0.12 * bounce, rotation = 7 * sway,
            squash = 1 + 0.03 * (1 - bounce),
            earLeft = 7 * sin(PI * ph / 2 + 0.4), earRight = -7 * sin(PI * ph / 2 + 0.9),
            tail = 14 * sway,
            pawLeft = 0.15 + 0.85 * up + 0.1 * sway * up, pawRight = 0.15 + 0.85 * up - 0.1 * sway * up,
            eyesClosed = false, breathe = 1.0, zPhase = -1.0,
            headTilt = 11 * sin(PI * ph / 2 - 0.5), lookX = 2 * sway, shiftX = 3 * sway,
            happy = up > 0.7,
        )
    }

    /** A fast song: the same routine, bigger. Spins stay whole turns; hops are capped so it stays in its box. */
    private fun hype(p: MascotPose) = p.copy(
        hop = min(1.4, p.hop * 1.3),
        squash = 1 + (p.squash - 1) * 1.5,
        earLeft = p.earLeft * 1.35, earRight = p.earRight * 1.35, tail = p.tail * 1.35,
        pawLeft = min(1.7, p.pawLeft * 1.15), pawRight = min(1.7, p.pawRight * 1.15),
        headTilt = p.headTilt * 1.25, shiftX = p.shiftX * 1.25,
    )

    /** Sitting and waiting: a slow blink every few seconds, looking around, tapping one paw. */
    private fun waiting(tMs: Long, sinceMs: Long): MascotPose {
        val t = tMs.toDouble()
        val blink = (t % 3300.0) < 160
        val look = sin(2 * PI * t / 5200)
        val tap = max(0.0, sin(2 * PI * t / 900))
        return MascotPose(
            hop = 0.0, rotation = 0.0,
            squash = 1.06 + 0.015 * sin(2 * PI * t / 2600), // settled down, gently breathing
            earLeft = -4 + 5 * sin(2 * PI * t / 2100), earRight = 4 - 5 * sin(2 * PI * t / 2300 + 1),
            tail = 14 * sin(2 * PI * t / 1800),
            pawLeft = 0.1, pawRight = 0.1 + 0.35 * tap,
            eyesClosed = blink, breathe = 1.0, zPhase = -1.0,
            headTilt = 8 * look, lookX = 3.5 * look,
        )
    }

    /** A happy little dance for a new song: two jumps with paws up and sparkles. */
    private fun celebrating(sinceMs: Long): MascotPose {
        val u = (sinceMs.coerceIn(0, CELEBRATE_MS)).toDouble() / CELEBRATE_MS
        val jumps = 2.0
        val ju = (u * jumps) % 1.0
        val hop = 1.2 * sin(PI * ju)
        return MascotPose(
            hop = hop, rotation = 10 * sin(2 * PI * u * jumps),
            squash = if (hop < 0.15) 1.15 else 0.92,
            earLeft = -20 * sin(PI * ju), earRight = 20 * sin(PI * ju),
            tail = 40 * sin(6 * PI * u),
            pawLeft = 0.6 + 0.9 * sin(PI * ju), pawRight = 0.6 + 0.9 * sin(PI * ju),
            eyesClosed = false, breathe = 1.0, zPhase = -1.0,
            happy = true, sparkle = u,
        )
    }

    /**
     * [beats] is how many beats have passed while dancing (the caller adds them up at the current tempo, so
     * a tempo change never makes the mascot jump); [tMs] drives the slow sleeping animation.
     */
    fun pose(dancing: Boolean, beats: Double, tMs: Long): MascotPose {
        val t = tMs.toDouble()
        if (!dancing) {
            return MascotPose(
                hop = 0.0, rotation = 0.0, squash = 1.0,
                earLeft = -12.0, earRight = 12.0, // drooping outwards
                tail = 6 * sin(2 * PI * t / 4000),
                pawLeft = 0.0, pawRight = 0.0,
                eyesClosed = true,
                breathe = 1 + 0.03 * sin(2 * PI * t / 3200),
                zPhase = (t % 2400.0) / 2400.0,
                headTilt = -6.0, // dozing with its head to one side
            )
        }
        val ph = beats.mod(ROUTINE_BEATS.toDouble())
        val beat = floor(ph).toInt()
        val frac = ph - beat
        val bounce = abs(sin(PI * ph))
        val step = max(0.0, sin(PI * frac)) // 0 → 1 → 0 within each beat

        var hop = bounce
        var rotation = 4 * sin(PI * ph)
        var squash = 1 + 0.09 * (1 - bounce) * (1 - bounce)
        var headTilt = 0.0
        var lookX = 0.0
        var shiftX = 0.0
        var pawLeft = if (beat % 2 == 0) step * 0.8 else 0.15
        var pawRight = if (beat % 2 == 0) 0.15 else step * 0.8
        var earLeft = 16 * sin(2 * PI * ph)
        var earRight = -16 * sin(2 * PI * ph + 0.6)
        var tail = 30 * sin(3 * PI * ph)

        when (beat / 4) {
            0 -> { // head bob
                hop = bounce * 0.8
                headTilt = 13 * sin(PI * ph)
                lookX = 3.5 * sin(PI * ph)
            }
            1 -> { // wave, then spin
                val u = (ph - 4) / 4
                val env = min(1.0, 3 * sin(PI * u)) // eases in and out of the wave
                hop = bounce * 0.6
                pawLeft = env * (1.3 + 0.3 * sin(4 * PI * ph)) + (1 - env) * 0.15
                pawRight = 0.2 + 0.25 * step
                headTilt = -9 * sin(PI * u)
                lookX = -2.5 * sin(PI * u)
                rotation = 7 * sin(PI * ph / 2) * env
                earLeft = 20 * sin(4 * PI * ph) // excited flapping
                if (beat == 7) rotation += 360 * easeInOut(frac)
            }
            2 -> { // side steps, then hands up
                val u = (ph - 8) / 4
                shiftX = 8 * sin(2 * PI * u)
                headTilt = -10 * sin(2 * PI * u)
                lookX = 3 * sin(2 * PI * u)
                rotation = 6 * sin(2 * PI * u)
                hop = bounce * 0.7
                val up = min(1.0, 2 * bump(ph, 9.5, 12.0))
                pawLeft = up * (1.25 + 0.2 * sin(2 * PI * ph)) + (1 - up) * pawLeft
                pawRight = up * (1.25 - 0.2 * sin(2 * PI * ph)) + (1 - up) * pawRight
                tail = 38 * sin(4 * PI * ph)
            }
            4 -> { // clapping
                val clap = abs(sin(2 * PI * ph)) // two claps a beat
                hop = bounce * 0.5
                pawLeft = 0.6 + 0.5 * clap
                pawRight = 0.6 + 0.5 * clap
                headTilt = 6 * sin(PI * ph)
                earLeft = 22 * sin(4 * PI * ph)
                earRight = -22 * sin(4 * PI * ph)
                tail = 35 * sin(4 * PI * ph)
            }
            5 -> { // twist
                val u = (ph - 20) / 4
                val env = min(1.0, 3 * sin(PI * u))
                val twist = sin(2 * PI * ph) // double time
                hop = bounce * 0.35
                rotation = 16 * twist * env
                shiftX = 4 * twist * env
                squash = 1 + 0.06 * abs(twist)
                lookX = -3 * twist * env
                headTilt = -8 * twist * env
                pawLeft = 0.5 + 0.4 * max(0.0, twist)
                pawRight = 0.5 + 0.4 * max(0.0, -twist)
                tail = 45 * twist
            }
            3 -> { // little hops, a big jump, a reverse spin
                when (beat) {
                    12, 13 -> {
                        hop = 0.5 * abs(sin(2 * PI * ph)) // double time
                        squash = 1 + 0.12 * (1 - hop / 0.5) * (1 - hop / 0.5)
                        if (beat == 13 && frac > 0.5) squash = 1.18 // crouch before the jump
                        tail = 40 * sin(4 * PI * ph)
                    }
                    14 -> {
                        hop = 1.35 * sin(PI * frac)
                        squash = 0.9 // stretched mid-air
                        pawLeft = 1.1 * step
                        pawRight = 1.1 * step
                        earLeft = -22 * step
                        earRight = 22 * step
                        headTilt = 0.0
                    }
                    else -> {
                        hop = bounce * 0.6
                        rotation = -360 * easeInOut(frac)
                    }
                }
            }
            else -> Unit
        }
        return MascotPose(
            hop = hop, rotation = rotation, squash = squash,
            earLeft = earLeft, earRight = earRight, tail = tail,
            pawLeft = pawLeft, pawRight = pawRight,
            eyesClosed = false, breathe = 1.0, zPhase = -1.0,
            headTilt = headTilt, lookX = lookX, shiftX = shiftX,
        )
    }

    /** sin-shaped bump: 0 outside [a, b], 1 in the middle. */
    private fun bump(x: Double, a: Double, b: Double) = if (x <= a || x >= b) 0.0 else sin(PI * (x - a) / (b - a))

    private fun easeInOut(x: Double) = if (x < 0.5) 2 * x * x else 1 - (-2 * x + 2) * (-2 * x + 2) / 2
}

/**
 * Picks the mascot's [MascotState] from what Spotify is doing, and remembers when each state began.
 * Pure (time is passed in); the same logic runs in vscode/media/mascotMotion.js.
 */
class MascotDirector {
    var state: MascotState = MascotState.CLOSED
        private set
    private var since = 0L
    private var lastTrack: String? = null
    private var pausedAt = -1L
    private var started = false
    private var lastRunningAt = -1L

    /** How long the current state has lasted at [now]. */
    fun sinceMs(now: Long): Long = (now - since).coerceAtLeast(0)

    /** [preview] dances regardless of Spotify. Returns the state for [now]. */
    fun update(now: Long, running: Boolean, playing: Boolean, track: String?, preview: Boolean = false): MascotState {
        if (running) lastRunningAt = now
        // briefly unreadable: keep doing what it was doing
        if (!running && !preview && started && lastRunningAt >= 0 && now - lastRunningAt < MascotMotion.CLOSE_GRACE_MS) return state
        val changed = running && track != null && lastTrack != null && track != lastTrack
        if (running && track != null) lastTrack = track
        val next = when {
            preview -> if (state == MascotState.CELEBRATING && sinceMs(now) < MascotMotion.CELEBRATE_MS) state else MascotState.DANCING
            !running -> MascotState.CLOSED
            changed && started -> MascotState.CELEBRATING
            state == MascotState.CELEBRATING && sinceMs(now) < MascotMotion.CELEBRATE_MS -> MascotState.CELEBRATING
            playing -> MascotState.DANCING
            else -> {
                if (pausedAt < 0) pausedAt = now
                if (now - pausedAt >= MascotMotion.NAP_AFTER_MS) MascotState.SLEEPING else MascotState.WAITING
            }
        }
        if (next != MascotState.WAITING && next != MascotState.SLEEPING) pausedAt = -1
        if (next != state || changed && next == MascotState.CELEBRATING) since = now
        state = next
        started = true
        return next
    }
}

/**
 * The dance's tempo and [MascotMood]. Spotify doesn't tell apps a song's BPM or genre, so both are guessed:
 *  1. from the song's title and artist ([guessMood]): "party", "remix", rap artists → HYPE; "sufi",
 *     "romantic", "lofi", ghazal singers → CHILL. Words like "slowed" or "remix" in the title win over the artist.
 *  2. from the synced lyrics (how quickly words come, [estimate]): a slow ballad ~90 BPM, a fast rap up to 150.
 *     Also picks the mood when the title and artist give no clue (fast → HYPE, slow → CHILL).
 *  3. otherwise GROOVE at [MascotMotion.DEFAULT_BPM].
 * The same rules and word lists are in vscode/src/mascot.ts (checked by the shared fixture).
 */
object MascotTempo {
    const val MIN_BPM = 90.0
    const val MAX_BPM = 150.0

    @Volatile private var known: Pair<String, Double>? = null
    @Volatile private var guessed: Pair<String, MascotMood?>? = null

    /** Called by the Lyrics panel when synced lyrics for [trackKey] are loaded (null bpm = unknown). */
    fun update(trackKey: String, bpm: Double?) {
        known = if (bpm == null) null else trackKey to bpm
    }

    private fun lyricsBpm(trackKey: String?) = known?.takeIf { it.first == trackKey }?.second

    /** [trackKey] is [com.magneto.spotyy.nowplaying.TrackMeta.key]: "artist|title", lower case. */
    private fun guessFor(trackKey: String?): MascotMood? {
        if (trackKey == null) return null
        guessed?.let { (k, m) -> if (k == trackKey) return m }
        val artist = trackKey.substringBefore('|', "")
        val title = trackKey.substringAfter('|')
        return guessMood(artist, title).also { guessed = trackKey to it }
    }

    fun moodFor(trackKey: String?): MascotMood = mood(guessFor(trackKey), lyricsBpm(trackKey))

    fun bpmFor(trackKey: String?): Double = bpm(moodFor(trackKey), lyricsBpm(trackKey))

    /** The mood from the title/artist guess, else from the lyrics' tempo. Pure. */
    fun mood(guess: MascotMood?, lyricsBpm: Double?): MascotMood = guess ?: when {
        lyricsBpm == null -> MascotMood.GROOVE
        lyricsBpm >= 135 -> MascotMood.HYPE
        lyricsBpm <= 95 -> MascotMood.CHILL
        else -> MascotMood.GROOVE
    }

    /** The lyrics' tempo when known, kept slow for a chill song and quick for a hype one. Pure. */
    fun bpm(mood: MascotMood, lyricsBpm: Double?): Double = when (mood) {
        MascotMood.CHILL -> min(lyricsBpm ?: mood.bpm, 100.0)
        MascotMood.HYPE -> max(lyricsBpm ?: mood.bpm, 130.0)
        MascotMood.GROOVE -> lyricsBpm ?: mood.bpm
    }

    // Whole words or phrases, matched on lower-case text with punctuation turned into spaces.
    /** In the title, these decide on their own ("Tum Hi Ho (Slowed + Reverb)", "Kesariya Remix"). */
    private val TITLE_CHILL = listOf("slowed", "reverb", "lofi", "lo fi", "acoustic", "unplugged", "lullaby", "piano", "sleep")
    private val TITLE_HYPE = listOf("remix", "party", "club", "dj", "edm", "bass boosted", "workout", "gym", "dance",
        "naach", "nach", "thumka", "bhangra", "rap", "drill", "trap", "phonk")
    private val ARTIST_HYPE = listOf("badshah", "honey singh", "raftaar", "divine", "emiway", "krsna", "kr na", "mc stan",
        "seedhe maut", "ikka", "bohemia", "karan aujla", "sidhu moose wala", "eminem", "drake", "travis scott",
        "kendrick lamar", "kanye west", "lil", "nicki minaj", "cardi b", "50 cent", "snoop dogg", "pitbull",
        "david guetta", "calvin harris", "martin garrix", "avicii", "marshmello", "skrillex", "daft punk", "tiesto",
        "alan walker", "dua lipa", "linkin park", "imagine dragons", "metallica")
    private val ARTIST_CHILL = listOf("arijit singh", "nusrat fateh ali khan", "rahat fateh ali khan", "abida parveen",
        "jagjit singh", "ghulam ali", "mehdi hassan", "atif aslam", "faheem abdullah", "prateek kuhad", "anuv jain",
        "lata mangeshkar", "shreya ghoshal", "mohit chauhan", "javed ali", "kailash kher", "papon", "jubin nautiyal",
        "adele", "lewis capaldi", "norah jones", "lana del rey", "sam smith", "billie eilish", "frank ocean",
        "cigarettes after sex", "lofi girl")
    /** Weaker hints, used only when the artist gives none. */
    private val TITLE_CHILL_HINT = listOf("sufi", "romantic", "love", "ishq", "pyaar", "pyar", "mohabbat", "dil", "sad",
        "ghazal", "yaad", "judaai", "sukoon", "maula", "khuda", "rabba", "chill", "rain", "baarish", "barish", "ballad", "slow")
    private val TITLE_HYPE_HINT = listOf("fire", "lit", "turn up", "jump", "rock", "metal", "boom", "beat", "high", "wild")

    /** HYPE, CHILL, or null when the title and artist give no clue. Pure; unit-tested. */
    fun guessMood(artist: String, title: String): MascotMood? {
        fun norm(s: String) = " " + s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim() + " "
        val a = norm(artist)
        val t = norm(title)
        fun List<String>.hit(text: String) = any { text.contains(" $it ") }
        return when {
            TITLE_CHILL.hit(t) -> MascotMood.CHILL
            TITLE_HYPE.hit(t) -> MascotMood.HYPE
            ARTIST_HYPE.hit(a) -> MascotMood.HYPE
            ARTIST_CHILL.hit(a) -> MascotMood.CHILL
            TITLE_CHILL_HINT.hit(t) -> MascotMood.CHILL
            TITLE_HYPE_HINT.hit(t) -> MascotMood.HYPE
            else -> null
        }
    }

    /**
     * Words per second across the sung lines → BPM, rounded to 5 so it doesn't jitter.
     * [lines] are (start ms, text) in order. Needs a few lines of real lyrics, else null. Pure; unit-tested.
     */
    fun estimate(lines: List<Pair<Long, String>>): Double? {
        var words = 0
        var ms = 0L
        for (i in 0 until lines.size - 1) {
            val n = lines[i].second.split(Regex("\\s+")).count { w -> w.any { it.isLetter() } }
            val gap = lines[i + 1].first - lines[i].first
            if (n == 0 || gap <= 0 || gap > 10_000) continue // skip instrumental breaks
            words += n
            ms += gap
        }
        if (words < 20 || ms < 15_000) return null
        val wps = words * 1000.0 / ms
        val bpm = 70 + 22 * wps
        return (Math.round(bpm / 5) * 5.0).coerceIn(MIN_BPM, MAX_BPM)
    }
}

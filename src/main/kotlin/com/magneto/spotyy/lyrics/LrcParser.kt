package com.magneto.spotyy.lyrics

/** One timed lyric line. [timeMs] is the offset from the start of the song. */
data class LyricLine(val timeMs: Long, val text: String)

/**
 * Parses LRC-format synced lyrics (as returned by LRCLIB's `syncedLyrics`).
 *
 * Handles `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`, multiple timestamps on one line
 * (`[00:12.00][01:30.00]chorus`), metadata tags (`[ar:...]`, `[offset:+250]`) and blank lines.
 * Pure Kotlin, no IntelliJ dependencies, so it is unit-tested directly.
 */
object LrcParser {

    private val TIMESTAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET = Regex("""^\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    fun parse(lrc: String?): List<LyricLine> {
        if (lrc.isNullOrBlank()) return emptyList()
        var offsetMs = 0L
        val lines = mutableListOf<LyricLine>()

        for (raw in lrc.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val offset = OFFSET.find(line)
            if (offset != null) {
                offsetMs = offset.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            // Collect every leading timestamp; the remainder is the lyric text.
            var rest = line
            val times = mutableListOf<Long>()
            while (true) {
                val m = TIMESTAMP.find(rest)?.takeIf { it.range.first == 0 } ?: break
                times += toMillis(m)
                rest = rest.substring(m.range.last + 1)
            }
            if (times.isEmpty()) continue // metadata tag or junk
            val text = rest.trim()
            // LRC offset: positive value means lyrics should appear sooner.
            times.forEach { lines += LyricLine((it - offsetMs).coerceAtLeast(0L), text) }
        }
        return lines.sortedBy { it.timeMs }
    }

    /** Index of the line that should be highlighted at [positionMs], or -1 before the first line. */
    fun indexAt(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines[0].timeMs) return -1
        var lo = 0
        var hi = lines.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (lines[mid].timeMs <= positionMs) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** Synced lyrics without timestamps, for platforms where playback position isn't available. */
    fun toPlain(lines: List<LyricLine>): String = lines.joinToString("\n") { it.text }

    private fun toMillis(m: MatchResult): Long {
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val frac = m.groupValues[3]
        val fracMs = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return min * 60_000 + sec * 1000 + fracMs
    }
}

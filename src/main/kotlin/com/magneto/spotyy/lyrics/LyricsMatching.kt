package com.magneto.spotyy.lyrics

import kotlin.math.abs

/** One LRCLIB record, reduced to the fields Spotyy uses. */
data class LrcRecord(
    val trackName: String,
    val artistName: String,
    val durationSec: Double,
    val instrumental: Boolean,
    val syncedLyrics: String?,
    val plainLyrics: String?
) {
    val hasLyrics: Boolean get() = !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()
}

/** Pure helpers for turning media-control metadata into a good LRCLIB match. Unit-tested. */
object LyricsMatching {

    private val DECORATION = Regex(
        """\s*[(\[][^)\]]*\b(feat\.?|ft\.?|with|remaster(ed)?|version|edit|live|mono|stereo|deluxe|bonus|explicit)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE
    )

    /** "Song - Remastered 2011 (feat. X)" -> "Song". */
    fun cleanTitle(title: String): String {
        var t = title
        val dash = t.indexOf(" - ")
        if (dash > 0) t = t.substring(0, dash)
        t = DECORATION.replace(t, "")
        return t.trim().ifEmpty { title.trim() }
    }

    /** "A, B & C" -> "A". Media controls often join every credited artist into one string. */
    fun primaryArtist(artist: String): String =
        artist.split(", ", " & ", " feat. ", " ft. ", " x ", ";").first().trim().ifEmpty { artist.trim() }

    private fun norm(s: String) = s.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    /**
     * Picks the best search result for [title] / [artist] lasting [durationSec] (0 if unknown).
     * Rejects anything whose title doesn't match, or whose length is more than 10 s off,
     * so we never show lyrics for the wrong song. Prefers synced lyrics and the closest length.
     */
    fun pickBest(records: List<LrcRecord>, title: String, artist: String, durationSec: Double): LrcRecord? {
        val wantTitle = norm(cleanTitle(title))
        val wantArtist = norm(primaryArtist(artist))
        val candidates = records.filter { r ->
            (r.hasLyrics || r.instrumental) &&
                norm(cleanTitle(r.trackName)).let { it == wantTitle || it.contains(wantTitle) || wantTitle.contains(it) } &&
                (wantArtist.isEmpty() || norm(r.artistName).contains(wantArtist)) &&
                (durationSec <= 0 || abs(r.durationSec - durationSec) <= 10)
        }
        return candidates.minWithOrNull(
            compareBy<LrcRecord>(
                { if (it.syncedLyrics.isNullOrBlank()) 1 else 0 },
                { if (durationSec > 0) abs(it.durationSec - durationSec) else 0.0 }
            )
        )
    }
}

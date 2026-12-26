package com.magneto.spotyy.nowplaying

/**
 * Artist and title split out of the `"Artist - Track Name"` string every platform service
 * produces in `SpotifyState.trackInfo`.
 *
 * Splits on the FIRST `" - "`: artist names almost never contain it, while track titles often do
 * (`"Song - Remastered 2011"`, `"Song - Live"`). If there is no separator the whole string is the title.
 */
data class TrackMeta(val artist: String, val title: String) {

    /** Stable identity used to detect a song change (case/space-insensitive). */
    val key: String get() = "${artist.trim().lowercase()}|${title.trim().lowercase()}"

    companion object {
        fun parse(trackInfo: String?): TrackMeta? {
            // "Artist - " (title missing) trims to "Artist -": drop the dangling separator.
            val s = trackInfo?.trim().orEmpty().removeSuffix(" -").trim()
            if (s.isEmpty()) return null
            val i = s.indexOf(" - ")
            if (i <= 0) return TrackMeta("", s)
            val artist = s.substring(0, i).trim()
            val title = s.substring(i + 3).trim()
            return if (title.isEmpty()) TrackMeta("", artist) else TrackMeta(artist, title)
        }
    }
}

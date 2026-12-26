package com.magneto.spotyy.lyrics

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.openapi.diagnostic.Logger
import com.intellij.util.io.HttpRequests
import com.magneto.spotyy.nowplaying.TrackMeta
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface LyricsResult {
    /** [synced] is empty when only plain lyrics exist. */
    data class Found(val synced: List<LyricLine>, val plain: String) : LyricsResult
    object Instrumental : LyricsResult
    object NotFound : LyricsResult
    data class Failed(val reason: String) : LyricsResult
}

/**
 * Fetches lyrics from LRCLIB (https://lrclib.net): free, no login, no API key.
 * Blocking; call it from a background thread only. Results (including "not found") are cached
 * in memory so replaying or switching back to a song doesn't hit the network again.
 */
object LyricsService {

    private val logger = Logger.getInstance(LyricsService::class.java)
    private const val BASE = "https://lrclib.net/api"
    // LRCLIB asks clients to identify themselves.
    private const val USER_AGENT = "Spotyy (https://github.com/magneto3572/Spotyy)"

    private val cache = object : LinkedHashMap<String, LyricsResult>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsResult>) = size > 100
    }

    fun cached(track: TrackMeta): LyricsResult? = synchronized(cache) { cache[track.key] }

    fun fetch(track: TrackMeta, durationMs: Long): LyricsResult {
        cached(track)?.let { return it }
        val result = try {
            lookup(track, durationMs / 1000.0)
        } catch (e: Exception) {
            logger.info("Spotyy: lyrics lookup failed for ${track.key}: ${e.message}")
            return LyricsResult.Failed("Couldn't reach LRCLIB. Check your internet connection.")
        }
        synchronized(cache) { cache[track.key] = result }
        return result
    }

    private fun lookup(track: TrackMeta, durationSec: Double): LyricsResult {
        // 1. Exact match (artist + title + length).
        if (track.artist.isNotBlank()) {
            val params = buildList {
                add("artist_name" to track.artist)
                add("track_name" to track.title)
                if (durationSec > 0) add("duration" to durationSec.toLong().toString())
            }
            getJson("$BASE/get?${query(params)}")?.let { json ->
                if (json.isJsonObject) toRecord(json.asJsonObject)?.let { return toResult(it) }
            }
        }

        // 2. Search with a cleaned title ("Song - Remastered 2011" -> "Song") and primary artist.
        val title = LyricsMatching.cleanTitle(track.title)
        val artist = LyricsMatching.primaryArtist(track.artist)
        val params = buildList {
            add("track_name" to title)
            if (artist.isNotBlank()) add("artist_name" to artist)
        }
        val records = (getJson("$BASE/search?${query(params)}") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.let(::toRecord) }
            .orEmpty()
        val best = LyricsMatching.pickBest(records, track.title, track.artist, durationSec)
            ?: return LyricsResult.NotFound
        return toResult(best)
    }

    internal fun toResult(r: LrcRecord): LyricsResult {
        if (r.instrumental && !r.hasLyrics) return LyricsResult.Instrumental
        val synced = LrcParser.parse(r.syncedLyrics)
        val plain = r.plainLyrics?.takeIf { it.isNotBlank() } ?: LrcParser.toPlain(synced)
        if (synced.isEmpty() && plain.isBlank()) return LyricsResult.NotFound
        return LyricsResult.Found(synced, plain.trim())
    }

    /** Returns null on HTTP 404 (LRCLIB's "not found"); throws on network errors. */
    private fun getJson(url: String): JsonElement? {
        return try {
            val body = HttpRequests.request(url)
                .userAgent(USER_AGENT)
                .accept("application/json")
                .connectTimeout(5_000)
                .readTimeout(10_000)
                .readString()
            JsonParser.parseString(body)
        } catch (e: HttpRequests.HttpStatusException) {
            if (e.statusCode == 404) null else throw e
        }
    }

    internal fun toRecord(o: JsonObject): LrcRecord? {
        fun str(k: String) = o.get(k)?.takeIf { !it.isJsonNull }?.asString
        return LrcRecord(
            trackName = str("trackName") ?: str("name") ?: return null,
            artistName = str("artistName").orEmpty(),
            durationSec = o.get("duration")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
            instrumental = o.get("instrumental")?.takeIf { !it.isJsonNull }?.asBoolean ?: false,
            syncedLyrics = str("syncedLyrics"),
            plainLyrics = str("plainLyrics")
        )
    }

    private fun query(params: List<Pair<String, String>>) =
        params.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, StandardCharsets.UTF_8) }
}

package jukebox.music.data.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.models.LyricsResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * BiniLyrics: Apple Music TTML from a third host, matched by recording.
 * Ported from Laya's BiniLyrics (GPL-3.0): one key-less search returning a
 * lyricsUrl (TTML document, same catalogue as lrc.red), second fetch for
 * the document itself, parsed with Unison's TTML parser. The ISRC the
 * search reports is not plumbed through Jukebox's fetch interface (no ISRC
 * is carried per track), so this asks by name only. Null on any miss.
 */
object BiniLyrics {

    private const val BASE = "https://lyrics-api.binimum.org/"

    private val http = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                readTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 8_000
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** One search hit: the document URL plus the ISRC it reports. */
    data class Hit(
        val isrc: String?,
        val lyricsUrl: String?,
        val trackName: String?,
        val artistName: String?,
        val durationSec: Long?,
    )

    /**
     * Which recording this is, without fetching its words (Laya's identify):
     * the small search whose ISRC [LyricsRepository] hands to lrc.red and
     * Bini itself, so both can ask for the recording instead of the name.
     * Best-match scoring kept from Jukebox: title-only queries rank
     * soundalikes first.
     */
    suspend fun identify(title: String, artist: String, durationMs: Long): Hit? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                val body = http.get(BASE) {
                    header("User-Agent", "Jukebox/2.5")
                    header("Accept", "application/json")
                    parameter("track", title)
                    parameter("artist", artist)
                    val seconds = durationMs / 1000
                    if (seconds > 0) parameter("duration", seconds.toString())
                }.bodyAsText()
                val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
                    ?: run {
                        jukebox.music.data.PlaybackDiagnostics.log(
                            "bini non-json body=${body.take(120)}"
                        )
                        return@withContext null
                    }
                val results = root["results"] as? JsonArray ?: return@withContext null
                // Best match, not first hit: title-only queries return
                // soundalikes first (another artist's same-duration track
                // won the retry race and served the wrong lyrics).
                val wantedTitle = title.trim().lowercase()
                val wantedArtist = artist.trim().lowercase()
                val wantedSec = durationMs / 1000
                val hit = results.mapNotNull { it as? JsonObject }.maxByOrNull { o ->
                    var score = 0.0
                    val name = o["track_name"]?.jsonPrimitive?.contentOrNull
                        ?.trim()?.lowercase().orEmpty()
                    val art = o["artist_name"]?.jsonPrimitive?.contentOrNull
                        ?.trim()?.lowercase().orEmpty()
                    if (name == wantedTitle) score += 80
                    else if (name.contains(wantedTitle) || wantedTitle.contains(name)) score += 40
                    if (wantedArtist.isNotBlank() && art.contains(wantedArtist)) score += 30
                    val dur = o["duration"]?.jsonPrimitive?.longOrNull ?: 0L
                    if (wantedSec > 0 && dur > 0) {
                        val diff = kotlin.math.abs(dur - wantedSec)
                        score += when {
                            diff <= 2 -> 100.0
                            diff <= 5 -> 50.0
                            diff <= 10 -> 10.0
                            else -> -50.0
                        }
                    }
                    score
                }?.takeIf { o ->
                    val name = o["track_name"]?.jsonPrimitive?.contentOrNull
                        ?.trim()?.lowercase().orEmpty()
                    name == wantedTitle || name.contains(wantedTitle) || wantedTitle.contains(name)
                } ?: return@withContext null
                Hit(
                    isrc = hit["isrc"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() },
                    lyricsUrl = hit["lyricsUrl"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() },
                    trackName = hit["track_name"]?.jsonPrimitive?.contentOrNull,
                    artistName = hit["artist_name"]?.jsonPrimitive?.contentOrNull,
                    durationSec = hit["duration"]?.jsonPrimitive?.longOrNull,
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                jukebox.music.data.PlaybackDiagnostics.log(
                    "bini identify failed: ${e.javaClass.simpleName}: ${e.message?.take(120)}"
                )
                null
            }
        }

    /** The document an [identify] already found, fetched and parsed (Laya). */
    suspend fun fetchByHit(hit: Hit): LyricsResponse? = withContext(Dispatchers.IO) {
        try {
            val url = hit.lyricsUrl ?: return@withContext null
            val ttml = http.get(url) {
                header("User-Agent", "Jukebox/2.5")
                header("Accept", "application/json")
            }.bodyAsText()
            UnisonLyrics.parseTtml(ttml)?.takeIf { it.isNotEmpty() }?.let { LyricsResponse(it) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            jukebox.music.data.PlaybackDiagnostics.log(
                "bini doc failed: ${e.javaClass.simpleName}: ${e.message?.take(120)}"
            )
            null
        }
    }

    suspend fun fetch(title: String, artist: String, durationMs: Long): LyricsResponse? =
        identify(title, artist, durationMs)?.let { fetchByHit(it) }
}

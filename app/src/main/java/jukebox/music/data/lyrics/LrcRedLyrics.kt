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
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import kotlin.math.abs

/**
 * lrc.red — Apple Music TTML (per-syllable), filed by ISRC. Ported from
 * Laya's LrcRed (GPL-3.0), search path only (Jukebox tracks carry no ISRC):
 * GET /search.json?q=, then a strict best() match — same core title, same
 * version words (live/remix/…), a shared credited artist, length within
 * 3s — before the document at /s/{ISRC}.ttml is trusted. Null on any miss.
 */
object LrcRedLyrics {

    private const val BASE = "https://lrc.red/"
    private const val DURATION_TOLERANCE_SECONDS = 3.0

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
    private val ISRC = Regex("""[A-Z]{2}[A-Z0-9]{3}\d{7}""")
    private val BRACKETED = Regex("""[(\[][^)\]]*[)\]]""")
    private val COMBINING_MARKS = Regex("""\p{Mn}+""")
    private val WHITESPACE = Regex("""\s+""")
    private val ARTIST_SEPARATORS = Regex(
        """\s*(?:,|&|;|/|\s+and\s+|\s+x\s+|\s+with\s+|\s+feat\.?\s+|\s+ft\.?\s+)\s*""",
        RegexOption.IGNORE_CASE,
    )
    private val VERSION_WORDS = setOf(
        "live", "remix", "remixed", "mix", "acoustic", "unplugged", "instrumental",
        "karaoke", "cappella", "acapella", "demo", "edit", "version", "cover",
        "sped", "slowed", "reverb", "nightcore", "lofi", "orchestral", "extended",
    )

    private data class Hit(val isrc: String?, val title: String?, val artist: String?, val duration: Double?)

    /** The document for a known recording ISRC, or null (Laya's fast path). */
    private suspend fun fetchByIsrc(isrc: String): LyricsResponse? {
        val code = isrc.trim().uppercase().takeIf { ISRC.matches(it) } ?: return null
        val ttml = http.get("${BASE}s/$code.ttml") {
            header("User-Agent", "Jukebox/2.5")
            header("Accept", "application/json")
        }.bodyAsText()
        return UnisonLyrics.parseTtml(ttml)?.takeIf { it.isNotEmpty() }
            ?.let { LyricsResponse(it) }
    }

    suspend fun fetch(
        title: String,
        artist: String,
        durationMs: Long,
        isrc: String? = null,
    ): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                // A known recording (from Bini identify) costs one request
                // and cannot come back as the wrong edit.
                if (isrc != null) fetchByIsrc(isrc)?.let { return@withContext it }
                // The catalogue search is near-exact: "Title WrongArtist"
                // returns zero hits where the title alone returns the right
                // recording. Try the full query first (strict match), then
                // title-only with the artist check relaxed to title+version+
                // duration — a same-title hit within 3s of the right length
                // is this recording even if our artist string is off.
                val queries = listOf("$title $artist".trim(), title).distinct()
                for ((index, query) in queries.withIndex()) {
                    val body = http.get(BASE + "search.json") {
                        header("User-Agent", "Jukebox/2.5")
                        header("Accept", "application/json")
                        parameter("q", query)
                    }.bodyAsText()
                    val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
                        ?: run {
                            jukebox.music.data.PlaybackDiagnostics.log(
                                "lrc_red q$index non-json body=${body.take(120)}"
                            )
                            continue
                        }
                    val hits = (root["hits"] as? JsonArray).orEmpty().mapNotNull { el ->
                        val o = el as? JsonObject ?: return@mapNotNull null
                        Hit(
                            isrc = o["isrc"]?.jsonPrimitive?.contentOrNull,
                            title = o["title"]?.jsonPrimitive?.contentOrNull,
                            artist = o["artist"]?.jsonPrimitive?.contentOrNull,
                            duration = o["duration"]?.jsonPrimitive?.doubleOrNull
                        )
                    }
                    val hit = best(hits, title, artist, durationMs, ignoreArtist = index > 0)
                    jukebox.music.data.PlaybackDiagnostics.log(
                        "lrc_red q$index hits=${hits.size} best=${hit != null} dur=$durationMs"
                    )
                    hit ?: continue
                    val isrc = hit.isrc?.trim()?.uppercase()?.takeIf { ISRC.matches(it) }
                        ?: continue
                    val ttml = http.get("${BASE}s/$isrc.ttml") {
                        header("User-Agent", "Jukebox/2.5")
                        header("Accept", "application/json")
                    }.bodyAsText()
                    UnisonLyrics.parseTtml(ttml)?.takeIf { it.isNotEmpty() }?.let {
                        return@withContext LyricsResponse(it)
                    }
                }
                null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                jukebox.music.data.PlaybackDiagnostics.log(
                    "lrc_red failed: ${e.javaClass.simpleName}: ${e.message?.take(120)}"
                )
                null
            }
        }

    /** The hit that is this recording, or null if none is sure — Laya's rules. */
    private fun best(
        hits: List<Hit>,
        title: String,
        artist: String,
        durationMs: Long,
        ignoreArtist: Boolean = false
    ): Hit? {
        val wantedTitle = coreOf(title)
        val wantedVersion = versionOf(title)
        val wantedArtists = artistsOf(artist)
        val seconds = durationMs / 1000.0

        fun distance(hit: Hit): Double =
            if (durationMs > 0 && hit.duration != null) abs(hit.duration - seconds) else 0.0

        return hits
            .filter { hit ->
                val name = hit.title ?: return@filter false
                hit.isrc?.trim()?.uppercase()?.let { ISRC.matches(it) } == true &&
                    coreOf(name) == wantedTitle &&
                    versionOf(name) == wantedVersion &&
                    (ignoreArtist || wantedArtists.isEmpty() ||
                        artistsOf(hit.artist.orEmpty()).any { it in wantedArtists }) &&
                    distance(hit) <= DURATION_TOLERANCE_SECONDS
            }
            .minByOrNull(::distance)
    }

    private fun coreOf(title: String): String =
        normalized(title.replace(BRACKETED, " ").substringBefore(" - "))
            .ifEmpty { normalized(title) }

    private fun versionOf(title: String): Set<String> {
        val extras = BRACKETED.findAll(title).joinToString(" ") { it.value } +
            " " + title.substringAfter(" - ", "")
        return normalized(extras).split(' ').filter { it in VERSION_WORDS }.toSet()
    }

    private fun artistsOf(artist: String): Set<String> =
        artist.split(ARTIST_SEPARATORS).map(::normalized).filter { it.isNotEmpty() }.toSet()

    private fun normalized(value: String): String {
        val nfd = Normalizer.normalize(value, Normalizer.Form.NFD)
        return nfd.replace(COMBINING_MARKS, "")
            .lowercase()
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .replace(WHITESPACE, " ")
            .trim()
    }
}

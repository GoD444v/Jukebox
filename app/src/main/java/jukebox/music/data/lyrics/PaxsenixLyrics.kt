package jukebox.music.data.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import jukebox.music.data.models.LyricsResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/**
 * Paxsenix lyrics (free, no key): Apple Music catalogue search + lyrics.
 *
 * GET /apple-music/search?q= → candidates; GET /apple-music/lyrics?id= →
 * TTML (preferred, word-timed), enhanced LRC, plain text, or syllable
 * segments. Own client following that public API shape; parsing reuses
 * Unison's TTML/LRC parsers. Null on any miss.
 */
object PaxsenixLyrics {

    private const val BASE = "https://lyrics.paxsenix.org"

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

    private data class Candidate(
        val id: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val score: Double
    )

    suspend fun fetch(title: String, artist: String, durationMs: Long): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                val queries = listOf(
                    "$title $artist".trim(),
                    title.trim()
                ).distinct()
                var candidates: List<Candidate> = emptyList()
                for (query in queries) {
                    candidates = search(query, title, artist, durationMs)
                    if (candidates.isNotEmpty()) break
                }
                var plainFallback: LyricsResponse? = null
                for (candidate in candidates.take(3)) {
                    val response = fetchTrack(candidate.id) ?: continue
                    if (response.lines.any { it.words.isNotEmpty() }) return@withContext response
                    if (plainFallback == null) plainFallback = response
                }
                plainFallback
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    private suspend fun search(
        query: String,
        title: String,
        artist: String,
        durationMs: Long
    ): List<Candidate> {
        // Paxsenix retired its search endpoint (it answers its homepage
        // HTML now); the lyrics endpoint by track id still works, so search
        // goes through the public iTunes Search API instead — the same
        // route other clients took when the search died.
        val text = http.get("https://itunes.apple.com/search") {
            header("User-Agent", "Jukebox/2.1")
            parameter("term", query)
            parameter("entity", "song")
            parameter("limit", "25")
            parameter("country", "US")
        }.bodyAsText()
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull()?.jsonObject
            ?.get("results") as? JsonArray
            ?: return emptyList()
        val wantedTitle = normalize(title)
        val wantedArtist = artist.lowercase().trim()
        return root.mapNotNull { el ->
            val o = el.jsonObject
            val id = o["trackId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = o["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val artistName = o["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val duration = o["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 0L
            var score = 0.0
            val cleanName = normalize(name)
            when {
                cleanName == wantedTitle -> score += 80
                cleanName.contains(wantedTitle) || wantedTitle.contains(cleanName) -> score += 40
            }
            if (wantedArtist.isNotBlank() && artistName.lowercase().contains(wantedArtist)) {
                score += 30
            }
            if (durationMs > 0 && duration > 0) {
                val diff = abs(duration - durationMs)
                score += when {
                    diff <= 2_000 -> 100.0
                    diff <= 5_000 -> 50.0
                    diff <= 10_000 -> 10.0
                    else -> -50.0
                }
            }
            Candidate(id, name, artistName, duration, score)
        }.filter { it.score > 0 }.sortedByDescending { it.score }
    }

    private fun normalize(value: String): String =
        value.replace(Regex("""\s*\(.*?\)|\s*\[.*?]"""), "")
            .lowercase().trim().replace(Regex("\\s+"), " ")

    private suspend fun fetchTrack(trackId: String): LyricsResponse? {
        val text = http.get("$BASE/apple-music/lyrics") {
            header("User-Agent", "Jukebox/2.1")
            parameter("id", trackId)
        }.bodyAsText()
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull()?.jsonObject
            ?: return null
        return parseLyricsBody(root)
    }

    /**
     * Paxsenix Spotify variant (Laya lists it separately): search → lyrics.
     * The search endpoint is currently restricted/dead upstream, so this
     * resolves null today and starts working if it comes back.
     */
    suspend fun fetchSpotify(title: String, artist: String): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                val text = http.get("$BASE/spotify/search") {
                    header("User-Agent", "Jukebox/2.1")
                    parameter("q", "$title $artist".trim())
                }.bodyAsText()
                val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray
                    ?: return@withContext null
                val id = (root.firstOrNull() as? kotlinx.serialization.json.JsonObject)
                    ?.let { o ->
                        o["id"]?.jsonPrimitive?.contentOrNull
                            ?: o["trackId"]?.jsonPrimitive?.contentOrNull
                            ?: o["uri"]?.jsonPrimitive?.contentOrNull
                    }?.takeIf { it.isNotBlank() } ?: return@withContext null
                val lyricsText = http.get("$BASE/spotify/lyrics") {
                    header("User-Agent", "Jukebox/2.1")
                    parameter("id", id)
                }.bodyAsText()
                val lyricsRoot = runCatching { json.parseToJsonElement(lyricsText) }
                    .getOrNull()?.jsonObject ?: return@withContext null
                parseLyricsBody(lyricsRoot)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    /** Paxsenix Musixmatch variant (Laya lists it separately); upstream restricted today. */
    suspend fun fetchMusixmatch(title: String, artist: String): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                val text = http.get("$BASE/musixmatch/lyrics") {
                    header("User-Agent", "Jukebox/2.1")
                    parameter("title", title)
                    parameter("artist", artist)
                }.bodyAsText()
                val root = runCatching { json.parseToJsonElement(text) }.getOrNull()?.jsonObject
                    ?: return@withContext null
                parseLyricsBody(root)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    private fun parseLyricsBody(root: kotlinx.serialization.json.JsonObject): LyricsResponse? {
        fun str(key: String) =
            root[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

        // TTML first: real word timings.
        str("ttmlContent")?.let { ttml ->
            UnisonLyrics.parseTtml(ttml)?.takeIf { it.isNotEmpty() }
                ?.let { return LyricsResponse(it) }
        }
        // Enhanced LRC (word-tagged), multi-person first.
        (str("elrcMultiPerson") ?: str("elrc"))?.let { elrc ->
            parseEnhancedLrc(elrc)?.takeIf { it.isNotEmpty() }
                ?.let { return LyricsResponse(it) }
        }
        str("plain")?.let { return LyricsResponse(emptyList(), it) }
        // Syllable segments: line-level join is all we can honestly build.
        val content = root["content"]?.jsonArray
        if (content != null && content.isNotEmpty()) {
            val lines = content.mapNotNull { el ->
                val o = el.jsonObject
                val time = o["timestamp"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val text = o["text"]?.jsonArray?.joinToString(" ") { seg ->
                    seg.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                }?.trim().orEmpty()
                if (text.isBlank()) null else LyricLine(time, text)
            }.sortedBy { it.timeMs }
            if (lines.isNotEmpty()) return LyricsResponse(lines)
        }
        return null
    }

    /**
     * Enhanced LRC: `[mm:ss.xx]<mm:ss.xx>word <mm:ss.xx>word` per line.
     * Word tags carry their own times; words without tags fall back to the
     * line-level parse. Own parser — the format is a public convention.
     */
    internal fun parseEnhancedLrc(raw: String): List<LyricLine>? {
        val lineTag = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
        val wordTag = Regex("""<(\d+):(\d+)(?:[.:](\d+))?>""")
        fun timeOf(groups: List<String?>): Long {
            val min = groups.getOrNull(0)?.toLongOrNull() ?: 0L
            val sec = groups.getOrNull(1)?.toLongOrNull() ?: 0L
            val frac = groups.getOrNull(2).orEmpty()
            val ms = frac.take(3).padEnd(3, '0').toLongOrNull()?.takeIf { frac.isNotEmpty() } ?: 0L
            return min * 60_000 + sec * 1_000 + ms
        }
        val offsetMs = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val out = ArrayList<LyricLine>()
        for (line in raw.lineSequence()) {
            val m = lineTag.find(line) ?: continue
            val lineTime = (timeOf(m.groupValues.drop(1)) - offsetMs).coerceAtLeast(0L)
            val rest = line.substring(m.range.last + 1)
            val tags = wordTag.findAll(rest).toList()
            if (tags.isEmpty()) {
                val text = rest.trim()
                if (text.isNotBlank()) out.add(LyricLine(lineTime, text))
                continue
            }
            val words = tags.mapIndexedNotNull { i, tag ->
                val from = tag.range.last + 1
                val to = tags.getOrNull(i + 1)?.range?.first ?: rest.length
                val text = rest.substring(from, to).trim()
                if (text.isEmpty()) return@mapIndexedNotNull null
                val start = (timeOf(tag.groupValues.drop(1)) - offsetMs).coerceAtLeast(0L)
                val end = tags.getOrNull(i + 1)?.let { (timeOf(it.groupValues.drop(1)) - offsetMs).coerceAtLeast(0L) } ?: start
                LyricWord(text, start, end.coerceAtLeast(start))
            }
            if (words.isEmpty()) continue
            val lineText = rest.replace(wordTag, "").trim().replace(Regex("\\s+"), " ")
            out.add(LyricLine(lineTime, lineText.ifBlank { words.joinToString(" ") { it.text } }, words))
        }
        if (out.isEmpty()) return null
        out.sortBy { it.timeMs }
        return out
    }
}

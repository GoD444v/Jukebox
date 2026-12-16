package jukebox.music.data

import android.util.Log
import jukebox.music.data.lyrics.KpoeLyrics
import jukebox.music.data.lyrics.KugouLyrics
import jukebox.music.data.lyrics.LyricsProviderRegistry
import jukebox.music.data.lyrics.PaxsenixLyrics
import jukebox.music.data.lyrics.SimpMusicLyrics
import jukebox.music.data.lyrics.UnisonLyrics
import jukebox.music.data.lyrics.WordTiming
import jukebox.music.data.lyrics.YouTubeMusicLyrics
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import jukebox.music.data.models.LyricsResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.URLEncoder
import kotlin.math.abs

/** Plain holder — deliberately NOT @Serializable (see search() comment). */
data class LyricsSearchHit(
    val trackName: String? = null,
    val artistName: String? = null,
    val duration: Double? = null,
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null
)

/**
 * Free synced lyrics via LRCLIB (lrclib.net, no key needed).
 *
 * Why search-only (no /api/get): the exact endpoint needs title + artist +
 * album + duration, but at fetch time we know neither album nor duration
 * (the player hasn't reported it yet), so it could only miss. Search with a
 * cleaned title plus fallbacks is what actually finds YouTube-sourced songs.
 */
/**
 * @param cacheDirProvider where the on-disk lyrics cache lives. A provider
 * rather than a File because the player ViewModel is built before its context
 * is handed over, and the download listener works through the application
 * context it already holds. Null (previews, unit tests without a dir) simply
 * disables the disk tier.
 */
class LyricsRepository(
    private val cacheDirProvider: () -> File? = { null }
) {

    /**
     * Lyrics already fetched, keyed on the provider's own lookup input.
     *
     * All providers are network APIs. Without a cache, a downloaded song is
     * unplayable *and* un-lyricable offline even when its lyrics were fetched a minute
     * ago, which reads as a bug rather than as an absent connection. The reference
     * implementation solves this at download time by writing a lyrics row while the
     * download runs (Echo stores one beside the song); Jukebox does the same thing
     * with files: memory first (this session), then one JSON file per song under
     * the cache dir, written by [remember] — which the download-completion hook in
     * JukeboxDownloads now calls, and which every successful fetch already called.
     * A downloaded mp4a opened offline therefore finds its lyrics on disk instead of
     * asking for a connection.
     *
     * Case- and whitespace-insensitive, because providers match on title/artist text and
     * the same song can arrive with different capitalisation from different screens.
     */
    private val cache = mutableMapOf<String, LyricsResponse>()
    private val diskScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The key every provider lookup agrees on. */
    private fun cacheKey(title: String, artist: String) =
        "${title.trim().lowercase()}|${artist.trim().lowercase()}"

    /**
     * Call after a successful fetch so the next play of this song needs no network:
     * memory immediately, disk on the IO scope so a process death an hour later (or
     * the next cold start offline) still finds it.
     */
    fun remember(title: String, artist: String, lyrics: LyricsResponse) {
        if (title.isBlank()) return
        cache[cacheKey(title, artist)] = lyrics
        diskScope.launch { runCatching { saveToDisk(title, artist, lyrics) } }
    }

    /** One JSON file per song under the cache dir; null when no dir was supplied. */
    private fun diskFile(title: String, artist: String): File? {
        val dir = cacheDirProvider() ?: return null
        val encoded = runCatching {
            URLEncoder.encode(cacheKey(title, artist), "UTF-8")
        }.getOrNull() ?: return null
        val safe = if (encoded.length <= 120) encoded
        else encoded.take(100) + "_" + cacheKey(title, artist).hashCode().toString(16)
        // _v2 orphans caches written before syllable joining (spaceAfter):
        // those files render "gold en brown" forever if kept.
        return File(dir, "$safe.v2.json")
    }

    /** Synchronous disk write. Internal so the round-trip test can pin the format. */
    internal fun saveToDisk(title: String, artist: String, lyrics: LyricsResponse) {
        if (lyrics.lines.isEmpty() && lyrics.plainText.isBlank()) return
        val file = diskFile(title, artist) ?: return
        file.parentFile?.mkdirs()
        file.writeText(lyrics.toJsonText())
    }

    /** Synchronous disk read; null when never saved, unreadable, or empty. */
    internal fun loadFromDisk(title: String, artist: String): LyricsResponse? {
        val file = diskFile(title, artist) ?: return null
        if (!file.isFile) return null
        return runCatching { parseLyricsJson(file.readText()) }.getOrNull()
            ?.takeIf { it.lines.isNotEmpty() || it.plainText.isNotBlank() }
    }

    private fun LyricsResponse.toJsonText(): String = buildJsonObject {
        put("plainText", plainText)
        put("provider", provider)
        put("lines", buildJsonArray {
            lines.forEach { line ->
                add(buildJsonObject {
                    put("timeMs", line.timeMs)
                    put("text", line.text)
                    put("translation", line.translation)
                    put("romanized", line.romanized)
                    put("words", buildJsonArray {
                        line.words.forEach { word ->
                            add(buildJsonObject {
                                put("text", word.text)
                                put("startMs", word.startMs)
                                put("endMs", word.endMs)
                                put("spaceAfter", word.spaceAfter)
                            })
                        }
                    })
                })
            }
        })
    }.toString()

    private fun parseLyricsJson(text: String): LyricsResponse {
        val root = json.parseToJsonElement(text).jsonObject
        val lines = root["lines"]?.jsonArray.orEmpty().map { el ->
            val o = el.jsonObject
            fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull.orEmpty()
            fun l(k: String) = o[k]?.jsonPrimitive?.longOrNull ?: 0L
            LyricLine(
                timeMs = l("timeMs"),
                text = s("text"),
                words = o["words"]?.jsonArray.orEmpty().map { w ->
                    val wo = w.jsonObject
                    LyricWord(
                        text = wo["text"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        startMs = wo["startMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                        endMs = wo["endMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                        spaceAfter = wo["spaceAfter"]?.jsonPrimitive?.booleanOrNull ?: true
                    )
                },
                translation = s("translation"),
                romanized = s("romanized")
            )
        }
        return LyricsResponse(
            lines,
            root["plainText"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            root["provider"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
    }

    /** Stored lyrics for this song, or null if never fetched this session. */
    fun cached(title: String, artist: String): LyricsResponse? {
        if (title.isBlank()) return null
        return cache[cacheKey(title, artist)]
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 8_000
        }
        install(ContentNegotiation) { json(json) }
    }

    /**
     * Fan-out: all providers race in parallel (Echo's concept, original code).
     * Selection is by tier, then by provider priority: synced+words, then
     * synced without words, then plain text, then null when nobody has it.
     * Providers never throw except on cancellation, so no per-provider
     * try/catch here.
     */
    suspend fun getSyncedLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String = ""
    ): LyricsResponse? {
        // Cache first, and never for the blank-title case below it — a cached miss must
        // not short-circuit into returning null without trying the network once.
        cached(title, artist)?.let { return it }
        // Disk tier: lyrics saved at download time (or any earlier successful fetch)
        // survive process death, so an offline cold start still finds them.
        val fromDisk = withContext(Dispatchers.IO) { loadFromDisk(title, artist) }
        if (fromDisk != null) {
            cache[cacheKey(title, artist)] = fromDisk
            return fromDisk
        }
        return fetchFromProviders(title, artist, durationMs, videoId)
    }

    private suspend fun fetchFromProviders(
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String = ""
    ): LyricsResponse? =
        withContext(Dispatchers.IO) {
            if (title.isBlank()) return@withContext null
            // The registry owns which providers run and in what
            // order; the order only breaks ties inside a tier.
            val providers = LyricsProviderRegistry.orderedEnabled()
            val results = coroutineScope {
                providers.map { provider ->
                    async {
                        fetchOne(provider.id, title, artist, durationMs, videoId)
                    }
                }.awaitAll()
            }
            val names = providers.map { it.id }
            // A "synced" result whose lines all sit at 0ms has no timing info —
            // offering it as synced makes every tap seek(0) = restart. Demote.
            val sane = results.map { r ->
                if (r != null && r.isSynced && r.lines.all { it.timeMs <= 0 }) {
                    val text = r.plainText.ifBlank { r.lines.joinToString("\n") { it.text } }.trim()
                    if (text.isNotBlank()) LyricsResponse(emptyList(), text) else null
                } else r
            }
            // Ranked in three tiers, provider priority (names order) kept inside
            // each: a word-timed result beats a wordless synced one, which beats
            // plain text. isSynced alone is not enough — plain LRC satisfies it
            // while carrying no words, and every word-level highlight style
            // degrades to the same whole-line look without them, which is the
            // "all styles look same" bug.
            sane.forEachIndexed { i, r ->
                if (r != null && r.isSynced && r.hasWordTimings) {
                    diag("${names[i]} won synced+words (${r.lines.size} lines)")
                    return@withContext pick(title, artist, r, providers[i].label)
                }
            }
            sane.forEachIndexed { i, r ->
                if (r != null && r.isSynced) {
                    diag("${names[i]} won synced (wordless, ${r.lines.size} lines)")
                    return@withContext pick(title, artist, r, providers[i].label)
                }
            }
            sane.forEachIndexed { i, r ->
                if (r != null && r.plainText.isNotBlank()) {
                    diag("${names[i]} won plain")
                    return@withContext pick(
                        title, artist,
                        LyricsResponse(emptyList(), r.plainText),
                        providers[i].label
                    )
                }
            }
            diag("no lyrics for '$title'")
            null
        }

    /**
     * One provider's fetch, by registry id. Null = no result. The
     * YouTube Music provider returns raw LRC text (Echo's provider
     * contract); this repository owns parsing, so it turns the
     * text into lines here.
     */
    private suspend fun fetchOne(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String
    ): LyricsResponse? = when (id) {
        "youtubemusic" -> YouTubeMusicLyrics.fetch(videoId)?.let { raw ->
            parseLrc(raw)?.let { LyricsResponse(it) } ?: LyricsResponse(emptyList(), raw)
        }
        "unison" -> UnisonLyrics.fetch(title, artist, durationMs)
        // Same LyricsPlus backend as Kpoe, raced across all mirrors; kept as
        // its own entry so the provider label reads YouLyPlus when it wins.
        "youlyplus" -> KpoeLyrics.fetch(title, artist, durationMs)
        "kpoe" -> KpoeLyrics.fetch(title, artist, durationMs)
        "paxsenix" -> PaxsenixLyrics.fetch(title, artist, durationMs)
        "simpmusic" -> SimpMusicLyrics.fetch(videoId, durationMs)
        "kugou" -> KugouLyrics.fetch(title, artist, durationMs)
        "lrclib" -> fetchLrclib(title, artist, durationMs)
        else -> null
    }

    /**
     * Stores a winner so the next play of this song needs no network. A wordless
     * line-level winner gets approximate word timings on the way out — the only
     * way the animated styles can work on songs no provider had word timings for.
     *
     * This must stay AFTER the tier ranking above: [LyricsResponse.hasWordTimings]
     * is what that ranking sorts on, so filling before it would make every synced
     * candidate look word-timed and hand the win to provider order instead.
     */
    private fun pick(
        title: String,
        artist: String,
        lyrics: LyricsResponse,
        providerLabel: String = ""
    ): LyricsResponse {
        val filled = WordTiming.fill(lyrics)
        val labelled = if (providerLabel.isNotBlank()) filled.copy(provider = providerLabel) else filled
        remember(title, artist, labelled)
        return labelled
    }

    /**
     * Returns null only when nothing was found. Callers must distinguish
     * loading from not-found with their own flag — null alone can't do both.
     */
    private suspend fun fetchLrclib(title: String, artist: String, durationMs: Long): LyricsResponse? =
        withContext(Dispatchers.IO) {
            if (title.isBlank()) return@withContext null
            val ct = cleanTitle(title)
            val ca = cleanArtist(artist)
            val targetSec = durationMs / 1000

            // Strategy chain: precise first, looser on each miss. Each step is
            // one cheap search; the first non-empty hit list wins.
            val hits = search(trackName = ct, artistName = ca)
                .ifEmpty { search(trackName = ct) }
                .ifEmpty { search(query = "$ca $ct".trim()) }
                .ifEmpty { search(query = ct) }
                .ifEmpty {
                    if (ct != title.trim()) search(trackName = title.trim(), artistName = artist.trim())
                    else emptyList()
                }
            diag("title='$title' artist='$artist' → '$ct' / '$ca' hits=${hits.size}")
            if (hits.isEmpty()) return@withContext null

            // Prefer synced lines whose recording length is near what's playing
            // (covers music-video vs album length drift); else closest synced;
            // else closest plain text. Duration 0 = unknown → skip the window.
            val synced = hits.filter { !it.syncedLyrics.isNullOrBlank() }
            val picked = if (targetSec > 0) {
                synced.filter { it.duration?.let { d -> abs(d - targetSec) <= 10 } ?: false }
                    .minByOrNull { abs((it.duration ?: 0.0) - targetSec) }
                    ?: synced.minByOrNull { abs((it.duration ?: 0.0) - targetSec) }
            } else {
                synced.firstOrNull()
            }
            if (picked != null) {
                parseLrc(picked.syncedLyrics)?.let {
                    diag("synced from '${picked.trackName}'")
                    return@withContext LyricsResponse(it)
                }
            }
            hits.minByOrNull { abs((it.duration ?: 0.0) - targetSec) }
                ?.plainLyrics?.takeIf { it.isNotBlank() }
                ?.let { return@withContext LyricsResponse(emptyList(), it.trim()) }

            null
        }

    /**
     * Hand-parsed DOM instead of @Serializable: this module doesn't apply the
     * kotlinx-serialization compiler plugin (only the runtime), so no
     * serializer is generated for app classes — body<List<…>>() always throws.
     * Same hand-rolled style SearchRepository already uses for browse JSON.
     */
    private suspend fun search(
        trackName: String? = null,
        artistName: String? = null,
        query: String? = null
    ): List<LyricsSearchHit> = try {
        val text = http.get("https://lrclib.net/api/search") {
            if (trackName != null) parameter("track_name", trackName)
            if (artistName != null) parameter("artist_name", artistName)
            if (query != null) parameter("q", query)
        }.bodyAsText()
        // as? JsonArray, not .jsonArray: LRCLIB answers rate-limits and
        // bad requests with a single error OBJECT, and .jsonArray throws
        // on that shape. The strategy chain below recovers either way,
        // but only after a wasted request and a stack trace.
        (Json.parseToJsonElement(text) as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val synced = o["syncedLyrics"]?.jsonPrimitive?.contentOrNull
            val plain = o["plainLyrics"]?.jsonPrimitive?.contentOrNull
            if (synced.isNullOrBlank() && plain.isNullOrBlank()) return@mapNotNull null
            LyricsSearchHit(
                trackName = o["trackName"]?.jsonPrimitive?.contentOrNull,
                artistName = o["artistName"]?.jsonPrimitive?.contentOrNull,
                duration = o["duration"]?.jsonPrimitive?.doubleOrNull,
                syncedLyrics = synced,
                plainLyrics = plain
            )
        } ?: emptyList()
    } catch (e: Exception) {
        diag("search(t=$trackName a=$artistName q=$query) failed: ${e::class.simpleName} ${e.message}")
        emptyList()
    }

    /**
     * JVM-safe diagnostics: println reaches unit-test output; Log reaches
     * logcat on device. android.util.Log throws on plain JVM tests.
     */
    private fun diag(msg: String) {
        println("JukeboxLyrics: $msg")
        runCatching { Log.d("JukeboxLyrics", msg) }
    }

    /** Strips YouTube junk: "(Official Video)", "[Remastered]", "| Channel", "feat. X". */
    internal fun cleanTitle(title: String): String {
        var out = title.trim()
        out = out.replace(Regex("""\s*[\(\[].*?(official|video|audio|lyric|visualizer|remaster|live|version|edit|radio|clean|explicit|hd|hq|4k).*?[\)\]]""", RegexOption.IGNORE_CASE), "")
        out = out.replace(Regex("""\s*\|.*$"""), "")
        out = out.replace(Regex("""\s*[\(\[].*?(feat|ft)\..*?[\)\]]""", RegexOption.IGNORE_CASE), "")
        out = out.replace(Regex("""\s+(feat|ft)\..*$""", RegexOption.IGNORE_CASE), "")
        return out.trim().ifBlank { title.trim() }
    }

    /** "A & B", "A, B", "A feat. B" → "A". */
    internal fun cleanArtist(artist: String): String {
        var out = artist.trim()
        for (sep in listOf(" & ", ", ", " feat. ", " feat ", " ft. ", " ft ", " x ", " with ")) {
            val i = out.indexOf(sep, ignoreCase = true)
            if (i > 0) {
                out = out.substring(0, i)
                break
            }
        }
        return out.trim().ifBlank { artist.trim() }
    }

    /** Parses `[mm:ss.xx] words` lines. Null when there is nothing usable. */
    private fun parseLrc(raw: String?): List<LyricLine>? {
        if (raw.isNullOrBlank()) return null
        val tag = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
        val out = ArrayList<LyricLine>(64)
        for (line in raw.lineSequence()) {
            val match = tag.find(line) ?: continue
            val text = line.substring(match.range.last + 1).trim()
            if (text.isBlank()) continue
            val min = match.groupValues[1].toLongOrNull() ?: continue
            val sec = match.groupValues[2].toLongOrNull() ?: continue
            val frac = match.groupValues[3]
            val ms = min * 60_000 + sec * 1_000 + when (frac.length) {
                0 -> 0L
                2 -> frac.toLongOrNull()?.times(10) ?: 0L // centiseconds
                else -> frac.take(3).toLongOrNull() ?: 0L // milliseconds
            }
            out.add(LyricLine(ms, text))
        }
        if (out.isEmpty()) return null
        out.sortBy { it.timeMs }
        return out
    }
}

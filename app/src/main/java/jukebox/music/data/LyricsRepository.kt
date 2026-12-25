package jukebox.music.data

import android.util.Log
import jukebox.music.data.lyrics.BetterLyricsLyrics
import jukebox.music.data.lyrics.BiniLyrics
import jukebox.music.data.lyrics.artistForLyricsSearch
import jukebox.music.data.lyrics.forLyricsSearch
import jukebox.music.data.lyrics.KpoeLyrics
import jukebox.music.data.lyrics.KugouLyrics
import jukebox.music.data.lyrics.LrcRedLyrics
import jukebox.music.data.lyrics.MegalobizLyrics
import jukebox.music.data.lyrics.MusixmatchLyrics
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
    private val cacheDirProvider: () -> File? = { null },
    // User-edited lyrics (Echo's Custom Lyrics) keyed by videoId. Injected
    // rather than read here because this holder has no Android context; the
    // player ViewModel owns both the context and the prefs-backed store.
    private val customLyricsProvider: ((String, Long) -> LyricsResponse?)? = null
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

    // Recording identity per video (Laya): the automatic race's Bini
    // identify hands an ISRC to lrc.red/Bini so they ask for the recording
    // instead of the name. In-memory LRU, bounded — losing one costs one
    // fuzzy match, keeping a wrong one on disk would cost more.
    private val isrcLock = Any()
    private val rememberedIsrcs = LinkedHashMap<String, String>()

    private fun rememberedIsrc(videoId: String): String? {
        if (videoId.isBlank()) return null
        return synchronized(isrcLock) {
            rememberedIsrcs.remove(videoId)?.also { rememberedIsrcs[videoId] = it }
        }
    }

    private fun rememberIsrc(videoId: String, isrc: String?) {
        if (videoId.isBlank() || isrc.isNullOrBlank()) return
        synchronized(isrcLock) {
            rememberedIsrcs.remove(videoId)
            rememberedIsrcs[videoId] = isrc
            if (rememberedIsrcs.size > 100) rememberedIsrcs.remove(rememberedIsrcs.keys.first())
        }
    }

    // Every provider result from the automatic race, by videoId then
    // provider id (Laya's providerHits): tapping a FOUND row in the picker
    // serves its already-fetched lyrics with no second request.
    private val providerHits = mutableMapOf<String, MutableMap<String, LyricsResponse>>()

    fun providerHit(videoId: String, providerId: String): LyricsResponse? =
        synchronized(providerHits) { providerHits[videoId]?.get(providerId) }

    private fun recordProviderHit(videoId: String, providerId: String, result: LyricsResponse) {
        if (videoId.isBlank()) return
        synchronized(providerHits) {
            providerHits.getOrPut(videoId) { mutableMapOf() }[providerId] = result
        }
    }

    /** The key every provider lookup agrees on. Video id when known (Echo
     *  keys by media id): title|artist alone merges different recordings
     *  that share a name and poisons both with the first fetch's timing. */
    private fun cacheKey(title: String, artist: String, videoId: String = ""): String {
        // A local/exported file's id is "local:<path>", not a recording identity:
        // keying on it meant exported .m4a copies never found the lyrics cached
        // under the original videoId (or its title|artist alias below), so they
        // showed no lyrics offline. Local copies resolve by title|artist.
        val effective = videoId.takeIf { it.isNotBlank() && !it.startsWith("local:") }
        return if (effective != null) "v:$effective"
        else "${title.trim().lowercase()}|${artist.trim().lowercase()}"
    }

    private fun fitsDuration(lyrics: LyricsResponse, durationMs: Long): Boolean =
        durationMs <= 0 || lyrics.lines.isEmpty() ||
            lyrics.lines.maxOf { it.timeMs } <= durationMs + 5_000L

    /**
     * Call after a successful fetch so the next play of this song needs no network:
     * memory immediately, disk on the IO scope so a process death an hour later (or
     * the next cold start offline) still finds it.
     */
    fun remember(title: String, artist: String, lyrics: LyricsResponse, videoId: String = "") {
        if (title.isBlank()) return
        cache[cacheKey(title, artist, videoId)] = lyrics
        diskScope.launch { runCatching { saveToDisk(title, artist, lyrics, videoId) } }
        // Title|artist alias beside the videoId entry: an exported/local copy of
        // this recording is keyed by its tags, not the videoId, and Echo's
        // offline-lyrics behaviour (DB row by media id, found at download time)
        // only reaches those copies through this alias.
        if (videoId.isNotBlank() && !videoId.startsWith("local:")) {
            val aliasKey = cacheKey(title, artist, "")
            if (aliasKey != cacheKey(title, artist, videoId)) {
                cache[aliasKey] = lyrics
                diskScope.launch { runCatching { saveToDisk(title, artist, lyrics, "") } }
            }
        }
    }

    /** One JSON file per song under the cache dir; null when no dir was supplied. */
    private fun diskFile(title: String, artist: String, videoId: String = ""): File? {
        val dir = cacheDirProvider() ?: return null
        val key = cacheKey(title, artist, videoId)
        val encoded = runCatching {
            URLEncoder.encode(key, "UTF-8")
        }.getOrNull() ?: return null
        val safe = if (encoded.length <= 120) encoded
        else encoded.take(100) + "_" + key.hashCode().toString(16)
        // _v2 orphans caches written before syllable joining (spaceAfter):
        // those files render "gold en brown" forever if kept.
        // _v3 orphans duration-blind fetches (durationMs was always passed as
        // 0, so providers picked wrong-cut lyrics whose timestamps drift
        // against the audio): those files stay shifted forever if kept.
        // _v4 orphans fetches made before the duration-fit guard: a provider
        // can still return a longer cut's lyrics (Unison matched a 2:46 cut
        // for a 2:24 track), and those files are loaded before any refetch.
        // _v5: keys now include videoId; title-keyed files orphaned.
        return File(dir, "$safe.v5.json")
    }

    /** Synchronous disk write. Internal so the round-trip test can pin the format. */
    internal fun saveToDisk(title: String, artist: String, lyrics: LyricsResponse, videoId: String = "") {
        if (lyrics.lines.isEmpty() && lyrics.plainText.isBlank()) return
        val file = diskFile(title, artist, videoId) ?: return
        file.parentFile?.mkdirs()
        file.writeText(lyrics.toJsonText())
    }

    /** Synchronous disk read; null when never saved, unreadable, or empty. */
    internal fun loadFromDisk(title: String, artist: String, videoId: String = ""): LyricsResponse? {
        val file = diskFile(title, artist, videoId) ?: return null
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
    fun cached(title: String, artist: String, videoId: String = ""): LyricsResponse? {
        if (title.isBlank()) return null
        return cache[cacheKey(title, artist, videoId)]
    }

    /**
     * Cache-only probe (memory, then disk): lets the player publish lyrics
     * instantly for a song fetched or downloaded before, instead of holding
     * the "Finding lyrics…" state behind its duration-aware network fetch.
     * Null = never fetched, so the caller falls through to a real fetch.
     */
    suspend fun cachedLyrics(title: String, artist: String, videoId: String = ""): LyricsResponse? {
        cached(title, artist, videoId)?.let { return it }
        val fromDisk = withContext(Dispatchers.IO) { loadFromDisk(title, artist, videoId) }
            ?: return null
        cache[cacheKey(title, artist, videoId)] = fromDisk
        return fromDisk
    }

    /**
     * Which providers actually have lyrics for this song (Laya-style picker
     * probing): every registry provider raced once, winners only. Null
     * results and timeouts are simply absent from the returned list.
     */
    suspend fun availableProviders(
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String = ""
    ): List<LyricsProviderRegistry.ProviderInfo> = withContext(Dispatchers.IO) {
        // Same cleaned name every other lookup uses (see getSyncedLyrics).
        val cleanTitle = title.forLyricsSearch()
        val cleanArtist = artist.artistForLyricsSearch()
        val providers = LyricsProviderRegistry.orderedAll()
        // Chunked probing: 17 providers at once on mobile data starved each
        // other's timeouts and everything read as not-found. Waves of five
        // with a 10s budget each keeps the picker honest and bounded.
        val found = mutableListOf<LyricsProviderRegistry.ProviderInfo>()
        for (chunk in providers.chunked(5)) {
            val results = kotlinx.coroutines.coroutineScope {
                chunk.map { provider ->
                    async {
                        val started = System.currentTimeMillis()
                        val result = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                            fetchOne(provider.id, cleanTitle, cleanArtist, durationMs, videoId)
                        }
                        PlaybackDiagnostics.log(
                            "probe ${provider.id} ${if (result != null) "found" else "miss"} " +
                                "${System.currentTimeMillis() - started}ms artist='$cleanArtist'"
                        )
                        provider to result
                    }
                }.awaitAll()
            }
            results.mapNotNullTo(found) { (provider, result) ->
                provider.takeIf { result != null }
            }
        }
        found
    }

    /**
     * The catalogue's own artist name for a title (LRCLIB title search,
     * closest length wins). Fallback for when the queue carried no usable
     * artist at all (view counts, channel handles): "The Stranglers" is
     * what Bini/lrc.red/BetterLyrics actually filed the recording under,
     * and none of them answer to the handle a video channel goes by.
     */
    suspend fun canonicalArtist(title: String, durationMs: Long): String? =
        withContext(Dispatchers.IO) {
            val clean = title.forLyricsSearch()
            if (clean.isBlank()) return@withContext null
            val hits = search(trackName = cleanTitle(clean))
                .ifEmpty { search(trackName = clean) }
            val targetSec = durationMs / 1000
            val best = if (targetSec > 0) {
                hits.filter { !it.artistName.isNullOrBlank() }
                    .minByOrNull { abs((it.duration ?: 0.0) - targetSec) }
                    ?.takeIf { abs((it.duration ?: 0.0) - targetSec) <= 5.0 }
            } else {
                hits.firstOrNull { !it.artistName.isNullOrBlank() }
            }
            best?.artistName?.let { cleanArtist(it) }
                ?.takeIf { it.isNotBlank() && it != "Unknown artist" }
        }

    /** Drops memory+disk cache for one song (player provider reset). */
    fun forget(title: String, artist: String, videoId: String) = evict(title, artist, videoId)

    /** Evicts a cached entry (duration-fit failure) from memory and disk. */
    private fun evict(title: String, artist: String, videoId: String) {
        cache.remove(cacheKey(title, artist, videoId))
        diskScope.launch { runCatching { diskFile(title, artist, videoId)?.delete() } }
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Providers that must never be retried title-only (see fetchOne). */
    private val APPLE_PROVIDERS = setOf("lrc_red", "bini", "betterlyrics", "betterlyrics_portato")

    /** Providers whose chains legitimately outlast the flat 6s race budget. */
    private val LONG_PROVIDERS = setOf("youlyplus", "kpoe", "genius", "youtube_transcript")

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
        videoId: String = "",
        forceProviderId: String? = null,
        onProviderStarted: ((String) -> Unit)? = null,
        onProviderResult: ((String, Boolean) -> Unit)? = null,
    ): LyricsResponse? {
        // Custom lyrics (Edit lyrics in the player menu) beat every provider,
        // the forced-provider switch, and both cache tiers: the user wrote
        // them for this exact videoId.
        if (videoId.isNotBlank()) {
            customLyricsProvider?.invoke(videoId, durationMs)?.let { return it }
        }
        // Laya cleans the name once, here, rather than per provider:
        // YouTube titles carry credits/packaging no catalogue filed the
        // recording under, and "- Topic" channels are not artist names.
        val searchTitle = title.forLyricsSearch()
        val searchArtist = artist.artistForLyricsSearch()
        // Player provider switch (Laya-style): one forced provider only,
        // bypassing the cache tiers so the pick actually takes effect.
        if (forceProviderId != null) {
            return withContext(Dispatchers.IO) {
                val label = LyricsProviderRegistry.all
                    .firstOrNull { it.id == forceProviderId }?.label.orEmpty()
                // FOUND in the picker: the automatic race already fetched
                // this provider — serve it without another request.
                providerHit(videoId, forceProviderId)?.let { hit ->
                    val labelled = pick(searchTitle, searchArtist, hit, label, videoId)
                    cache[cacheKey(searchTitle, searchArtist, videoId)] = labelled
                    return@withContext labelled
                }
                onProviderStarted?.invoke(forceProviderId)
                // Apple providers ask for the recording when one is known:
                // remembered ISRC first, else one capped Bini identify.
                var isrc = rememberedIsrc(videoId)
                var biniHit: BiniLyrics.Hit? = null
                if (forceProviderId == "lrc_red" || forceProviderId == "bini") {
                    if (isrc == null) {
                        biniHit = kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                            BiniLyrics.identify(searchTitle, searchArtist, durationMs)
                        }
                        isrc = biniHit?.isrc
                        rememberIsrc(videoId, isrc)
                    }
                }
                val result = kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    fetchOne(forceProviderId, searchTitle, searchArtist, durationMs, videoId, isrc, biniHit)
                }
                onProviderResult?.invoke(forceProviderId, result != null)
                result ?: return@withContext null
                recordProviderHit(videoId, forceProviderId, result)
                // Stamp the provider label (the fan-out path does this via
                // pick(); a forced result bypassing it showed no provider).
                val labelled = pick(searchTitle, searchArtist, result, label, videoId)
                cache[cacheKey(searchTitle, searchArtist, videoId)] = labelled
                labelled
            }
        }
        // Cache first, and never for the blank-title case below it — a cached miss must
        // not short-circuit into returning null without trying the network once.
        cached(searchTitle, searchArtist, videoId)?.let { hit ->
            if (fitsDuration(hit, durationMs)) return hit
            evict(searchTitle, searchArtist, videoId)
        }
        // Disk tier: lyrics saved at download time (or any earlier successful fetch)
        // survive process death, so an offline cold start still finds them.
        val fromDisk = withContext(Dispatchers.IO) { loadFromDisk(searchTitle, searchArtist, videoId) }
        if (fromDisk != null) {
            if (fitsDuration(fromDisk, durationMs)) {
                cache[cacheKey(searchTitle, searchArtist, videoId)] = fromDisk
                return fromDisk
            }
            evict(searchTitle, searchArtist, videoId)
        }
        return fetchFromProviders(
            searchTitle, searchArtist, durationMs, videoId, onProviderStarted, onProviderResult
        )
    }

    private suspend fun fetchFromProviders(
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String = "",
        onProviderStarted: ((String) -> Unit)? = null,
        onProviderResult: ((String, Boolean) -> Unit)? = null,
    ): LyricsResponse? =
        withContext(Dispatchers.IO) {
            if (title.isBlank()) return@withContext null
            // The registry owns which providers run and in what
            // order; the order only breaks ties inside a tier.
            val providers = LyricsProviderRegistry.orderedEnabled()
            val names0 = providers.map { it.id }
            // Laya settles the recording before anyone asks for words: one
            // capped Bini identify whose ISRC lrc.red/Bini then ask for
            // directly. Skipped when Bini is off — a source the user turned
            // off is not contacted at all, even to help the others.
            var isrc = rememberedIsrc(videoId)
            var biniHit: BiniLyrics.Hit? = null
            if (isrc == null && "bini" in names0) {
                biniHit = kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                    BiniLyrics.identify(title, artist, durationMs)
                }
                isrc = biniHit?.isrc
                rememberIsrc(videoId, isrc)
            }
            val results = coroutineScope {
                // Bound each provider: a dead/slow endpoint must not hold the
                // lyrics spinner hostage when a winner already answered.
                providers.map { provider ->
                    async {
                        onProviderStarted?.invoke(provider.id)
                        // LyricsPlus mirrors answer sequentially and Genius
                        // makes two requests; a flat 6s cap starved both
                        // into false NOT_FOUNDs while slower mirror chains
                        // were still answering.
                        val budgetMs = if (provider.id in LONG_PROVIDERS) 10_000L else 6_000L
                        val found = kotlinx.coroutines.withTimeoutOrNull(budgetMs) {
                            fetchOne(provider.id, title, artist, durationMs, videoId, isrc, biniHit)
                        }
                        onProviderResult?.invoke(provider.id, found != null)
                        found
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
            // Duration-fit guard: synced lyrics that run past the end of the
            // track being played are timed for a longer cut (a provider matched
            // the wrong recording — e.g. Unison returned a 2:46 cut's TTML for
            // a 2:24 track, last line at 166s). Their timestamps drift against
            // this audio the whole song, which is exactly the reported
            // "lyrics lag the audio" mismatch. Demote to plain text so another
            // provider's correctly-fitting synced lyrics win instead.
            val fitted = if (durationMs > 0) sane.mapIndexed { i, r ->
                if (r != null && r.isSynced && r.lines.isNotEmpty() &&
                    r.lines.maxOf { it.timeMs } > durationMs + 5_000L
                ) {
                    diag("${names[i]} demoted: lyrics end ${r.lines.maxOf { it.timeMs }}ms past track duration ${durationMs}ms (wrong cut?)")
                    val text = r.plainText.ifBlank { r.lines.joinToString("\n") { it.text } }.trim()
                    if (text.isNotBlank()) LyricsResponse(emptyList(), text) else null
                } else r
            } else sane
            // Remember every provider's (sanity/fit-checked) answer for
            // this song: the picker serves FOUND rows from here with no
            // second request (Laya's providerHits).
            fitted.forEachIndexed { i, r ->
                if (r != null) recordProviderHit(videoId, names[i], r)
            }
            // Ranked in three tiers, provider priority (names order) kept inside
            // each: a word-timed result beats a wordless synced one, which beats
            // plain text. isSynced alone is not enough — plain LRC satisfies it
            // while carrying no words, and every word-level highlight style
            // degrades to the same whole-line look without them, which is the
            // "all styles look same" bug.
            fitted.forEachIndexed { i, r ->
                if (r != null && r.isSynced && r.hasWordTimings) {
                    diag("${names[i]} won synced+words (${r.lines.size} lines)")
                    return@withContext pick(title, artist, r, providers[i].label, videoId)
                }
            }
            fitted.forEachIndexed { i, r ->
                if (r != null && r.isSynced) {
                    diag("${names[i]} won synced (wordless, ${r.lines.size} lines)")
                    return@withContext pick(title, artist, r, providers[i].label, videoId)
                }
            }
            fitted.forEachIndexed { i, r ->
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
    /**
     * One provider attempt, with a title-only retry: queue metadata for
     * video results often carries a view count ("189M plays") where the
     * artist belongs, and every artist-filtered search then misses a song
     * that is plainly in the catalogue under its title. Providers that
     * ignore the artist (video-id based) just repeat a cheap null.
     */
    private suspend fun fetchOne(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String,
        isrc: String? = null,
        biniHit: BiniLyrics.Hit? = null,
    ): LyricsResponse? {
        val first = fetchOneOnce(id, title, artist, durationMs, videoId, isrc, biniHit)
        if (first != null || artist.isBlank()) return first
        // Title-only retry helps fuzzy title+duration providers survive a
        // junk queue artist — but never the Apple/TTML three: BetterLyrics
        // only answers cached exact-artist queries, and a title-only Bini
        // or lrc.red search can return a different artist's same-title,
        // same-length recording (wrong words, confidently in sync).
        if (id in APPLE_PROVIDERS) return null
        return fetchOneOnce(id, title, "", durationMs, videoId, isrc, biniHit)
    }

    private suspend fun fetchOneOnce(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        videoId: String,
        isrc: String? = null,
        biniHit: BiniLyrics.Hit? = null,
    ): LyricsResponse? = when (id) {
        "youtube_transcript" -> SearchRepository().captionsFor(videoId)
            ?.let { LyricsResponse(it) }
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
        "lrc_red" -> LrcRedLyrics.fetch(title, artist, durationMs, isrc)
        "bini" -> biniHit?.let { BiniLyrics.fetchByHit(it) }
            ?: BiniLyrics.fetch(title, artist, durationMs)
        "betterlyrics" -> BetterLyricsLyrics.fetch(title, artist, durationMs)
        "betterlyrics_portato" -> BetterLyricsLyrics.fetch(
            title, artist, durationMs, BetterLyricsLyrics.PORTATO_BASE
        )
        "paxsenix_spotify" -> PaxsenixLyrics.fetchSpotify(title, artist)
        "paxsenix_musixmatch" -> PaxsenixLyrics.fetchMusixmatch(title, artist)
        "megalobiz" -> MegalobizLyrics.fetch(title, artist)
        "musixmatch" -> MusixmatchLyrics.fetch(title, artist, durationMs)
        "genius" -> Genius.fetchLyrics(title, artist)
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
        providerLabel: String = "",
        videoId: String = ""
    ): LyricsResponse {
        val filled = WordTiming.fill(lyrics)
        val labelled = if (providerLabel.isNotBlank()) filled.copy(provider = providerLabel) else filled
        remember(title, artist, labelled, videoId)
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
        val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
        // Kate convention: timestamps shift by -offset.
        val offsetMs = offsetTag.find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val out = ArrayList<LyricLine>(64)
        for (line in raw.lineSequence()) {
            // All leading timestamps (repeated-chorus lines carry several).
            var cursor = 0
            val times = mutableListOf<Long>()
            while (true) {
                val m = tag.find(line, cursor) ?: break
                if (m.range.first != cursor) break
                val min = m.groupValues[1].toLongOrNull() ?: break
                val sec = m.groupValues[2].toLongOrNull() ?: break
                val frac = m.groupValues[3]
                val fracMs = frac.take(3).padEnd(3, '0').toLongOrNull()?.takeIf { frac.isNotEmpty() } ?: 0L
                val ms = min * 60_000 + sec * 1_000 + fracMs
                times.add((ms - offsetMs).coerceAtLeast(0L))
                cursor = m.range.last + 1
            }
            if (times.isEmpty()) continue
            val text = line.substring(cursor).trim()
            if (text.isBlank()) continue
            times.forEach { out.add(LyricLine(it, text)) }
        }
        if (out.isEmpty()) return null
        out.sortBy { it.timeMs }
        return out
    }
}

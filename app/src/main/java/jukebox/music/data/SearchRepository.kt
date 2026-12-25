package jukebox.music.data

import android.net.Uri
import android.util.Log
import android.os.SystemClock
import android.content.SharedPreferences
import android.content.Context
import jukebox.music.data.models.HomeCard
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.HomeChip
import jukebox.music.data.models.HomeFeed
import jukebox.music.data.models.HomeSection
import jukebox.music.data.models.SearchResult
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import jukebox.music.data.potoken.PoTokenGenerator
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.models.response.CreatePlaylistResponse
import com.metrolist.innertubex.models.response.NextResponse
import com.metrolist.innertubex.models.response.SearchResponse
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import jukebox.music.data.auth.YtCookieStore
import jukebox.music.data.auth.YtSession
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

data class SearchResponseResult(
    val items: List<SearchResult>,
    val continuationToken: String?,
    /** First musicCardShelf (Top result) item of an unfiltered search, after track promotion. */
    val topResult: SearchResult? = null
)

private const val PODCAST_HOME_PARAMS =
    "ggNCSgQIDBADSgQIDRABSgQICBABSgQIDhABSgQIBxABSgQICRABSgQIAxABSgQIBBABSgQIChABSgQIBhABSgQIBRAB"

/** One album or playlist page: header + tracklist. */
data class DetailPage(
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String = "",
    val tracks: List<SearchResult> = emptyList(),
    /** Header `playlistId` (OLAK... for albums) — the id album-like writes to. */
    val playlistId: String = ""
)

/** A selectable genre from the YouTube Music moods & genres grid. */
data class GenreItem(
    val title: String,
    val browseId: String,
    val params: String,
    /** `solid.leftStripeColor` ARGB from the same button renderer; 0 when absent. */
    val stripeColor: Long = 0L
)

/** One titled group of the moods & genres page, in YouTube's own order. */
data class GenreSection(val title: String?, val items: List<GenreItem>)

/** A pasted YouTube link resolved at search-submit time (Echo's link handling, submit only). */
data class ParsedYouTubeLink(val videoId: String = "", val channelId: String = "")

/**
 * Parses a pasted music.youtube.com / youtu.be link. Video links (`watch?v=`,
 * `youtu.be/`, `shorts/`, `embed/`) and channel links (`/channel/UC...`) only;
 * `@handle` links return null and fall back to a text search. Pure — tested.
 */
internal fun parseYouTubeLink(text: String): ParsedYouTubeLink? {
    val t = text.trim()
    val video = Regex("(?:watch\\?v=|youtu\\.be/|shorts/|embed/)([A-Za-z0-9_-]{11})")
        .find(t)?.groupValues?.getOrNull(1)
    if (!video.isNullOrBlank()) return ParsedYouTubeLink(videoId = video)
    val channel = Regex("youtube\\.com/channel/(UC[A-Za-z0-9_-]+)")
        .find(t)?.groupValues?.getOrNull(1)
    if (!channel.isNullOrBlank()) return ParsedYouTubeLink(channelId = channel)
    return null
}

/** One playlist row from the signed-in account's library. */
data class YtPlaylistRow(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String
)

class SearchRepository {

    object SearchFilter {
        val ALL: String? = null
        // Songs filter = the one both Metrolist (innertubex's author) and Echo ship.
        // The old string decoded to a different category in the same family -> small page, no ticket.
        const val SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        // Old value was EgYKABgC = the youtube.com WEB filter (decodes malformed, only 4 of 6 bytes).
        // This is Echo's music-client filter (its YouTube.kt:2075).
        const val VIDEOS = "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D"
        const val ALBUMS = "EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D"
        const val ARTISTS = "EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D"
        const val PLAYLISTS = "EgeKAQwIABABGAEoAEoKEAkQExgJ"
        // The two playlist chips Echo actually shows (verified against its YouTube.kt:2078-2079)
        const val COMMUNITY_PLAYLISTS = "EgeKAQQoAEABagoQAxAEEAoQCRAF"
        const val FEATURED_PLAYLISTS = "EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D"
        /** YouTube Music's Podcasts filter (shows + episodes). */
        const val PODCASTS = "EgWKAQJQAWoKEAkQBRAKEAMQBA%3D%3D"
    }

    // Session client, tube and extractor live in the companion: every
    // SearchRepository shares one OkHttp connection pool/pool of sockets and
    // one warmed extractor instead of rebuilding a Ktor client per screen.
    private fun JsonObject.obj(key: String) = get(key) as? JsonObject
    private fun JsonObject.arr(key: String) = get(key) as? JsonArray
    private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

    /** One logcat tag for every repository verdict: `adb logcat -s JukeboxRepo`. */
    private fun diag(msg: String) {
        Log.d("JukeboxRepo", msg)
    }

    private fun runsText(container: JsonObject?): String {
        val runs = container?.arr("runs") ?: return ""
        return runs.joinToString("") { ((it as? JsonObject)?.str("text")) ?: "" }
    }

    private fun textOf(container: JsonObject?): String {
        if (container == null) return ""
        val runs = runsText(container)
        if (runs.isNotBlank()) return runs
        return container.str("simpleText") ?: ""
    }

    private fun flexRuns(item: JsonObject, col: Int): List<JsonObject> {
        val cols = item.arr("flexColumns") ?: return emptyList()
        val flex = (cols.getOrNull(col) as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?: return emptyList()
        return (flex.obj("text")?.arr("runs") ?: emptyList()).mapNotNull { it as? JsonObject }
    }

    private val typeWords = setOf("song", "video", "album", "playlist", "artist", "single", "ep", "explicit")

    private fun cleanArtist(raw: String) = raw.split("•").map { it.trim() }.firstOrNull {
        val lower = it.lowercase()
        it.isNotBlank() && lower !in typeWords && !lower.contains("view") &&
            !lower.contains("plays") && !lower.contains("listeners") &&
            !lower.contains("streams") && !lower.contains(":")
    } ?: "Unknown artist"

    private fun artistFromRuns(item: JsonObject): String {
        for (col in 1..2) {
            val runs = flexRuns(item, col)
            runs.firstOrNull { run ->
                val text = (run["text"] as? JsonPrimitive)?.contentOrNull ?: ""
                run.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId") != null &&
                    text.lowercase() !in typeWords
            }?.let { return ((it["text"] as? JsonPrimitive)?.contentOrNull) ?: "" }
            val joined = runs.joinToString("") { ((it["text"] as? JsonPrimitive)?.contentOrNull) ?: "" }
            val cleaned = cleanArtist(joined)
            if (cleaned != "Unknown artist") return cleaned
        }
        return "Unknown artist"
    }

    private fun mapCardShelf(card: JsonObject): SearchResult? {
        // WEB_REMIX card shelves carry the title/subtitle/thumbnail/onTap under
        // header.musicCardShelfHeaderBasicRenderer (Echo's typed model reads the
        // same fields as onTap/title/subtitle). The older Renderer key is kept as
        // a fallback; reading only it dropped the Top result item entirely.
        val header = card.obj("header")
        val basic = header?.obj("musicCardShelfHeaderBasicRenderer")
        val legacy = header?.obj("musicCardShelfHeaderRenderer")
        val host = basic ?: legacy ?: card
        val onTap = host.obj("onTap") ?: host.obj("navigationEndpoint") ?: card.obj("onTap")
        val videoId = onTap?.obj("watchEndpoint")?.str("videoId")
            ?: onTap?.obj("watchPlaylistEndpoint")?.str("videoId")
            ?: return null
        if (videoId.isBlank()) return null
        val title = textOf(host.obj("title")).ifBlank { textOf(card.obj("title")) }
        if (title.isBlank()) return null
        val subtitleRuns = host.obj("subtitle")?.arr("runs").orEmpty()
            .mapNotNull { it as? JsonObject }
        val artist = cleanArtist(
            subtitleRuns.joinToString("") { it.str("text") ?: "" }
        )
        val thumb = host.obj("thumbnail")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.lastOrNull()
            .let { it as? JsonObject }
            ?.str("url")
            ?.takeIf { it.isNotBlank() }
            ?: card.obj("thumbnail")
                ?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")
                ?.arr("thumbnails")
                ?.lastOrNull()
                .let { it as? JsonObject }
                ?.str("url")
                ?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val musicVideoType = onTap?.obj("watchEndpoint")
            ?.obj("watchEndpointMusicSupportedConfigs")
            ?.obj("watchEndpointMusicConfig")?.str("musicVideoType")
        val browseRuns = subtitleRuns.mapNotNull { run ->
            run.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
        }
        diag(
            "cardShelf title=$title subtitle=" +
                subtitleRuns.joinToString("") { it.str("text") ?: "" } +
                " artist=$artist type=$musicVideoType"
        )
        return SearchResult(
            videoId, title, artist, thumb,
            isVideoSong = musicVideoType != null && musicVideoType != "MUSIC_VIDEO_TYPE_ATV",
            artistBrowseId = browseRuns.firstOrNull { it.startsWith("UC") }.orEmpty(),
            albumBrowseId = browseRuns.firstOrNull { it.startsWith("MPREb_") }.orEmpty()
        )
    }

    // Internal so the playlist-row regression test can feed it a captured row
    // without going near the network; the JVM network path is not exercised there.
    internal fun mapSearchItem(item: JsonObject): SearchResult? {
        val titleRuns = flexRuns(item, 0)
        val videoId = item.obj("overlay")
            ?.obj("musicItemThumbnailOverlayRenderer")
            ?.obj("content")
            ?.obj("musicPlayButtonRenderer")
            ?.obj("playNavigationEndpoint")
            ?.obj("watchEndpoint")
            ?.str("videoId")
            ?: item.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: titleRuns.firstOrNull()?.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: titleRuns.firstOrNull()?.obj("navigationEndpoint")?.obj("watchPlaylistEndpoint")?.str("videoId")
            // Regular YouTube uploads inside a playlist (non-music videos) carry no
            // watchEndpoint on the row — their navigation is an addToToastAction —
            // so the id exists only in playlistItemData. Without this fallback
            // every such row was dropped and a 63-track video playlist showed one.
            ?: item.obj("playlistItemData")?.str("videoId")
        val title = runsText(item.obj("title")).ifBlank {
            titleRuns.joinToString("") { ((it["text"] as? JsonPrimitive)?.contentOrNull) ?: "" }
        }
        if (title.isBlank()) return null
        val artist = artistFromRuns(item)
        // Same rule as related-song filtering below: only ATV tracks are songs.
        val musicVideoType = item.str("musicVideoType")
        val isVideoSong = musicVideoType != null && musicVideoType != "MUSIC_VIDEO_TYPE_ATV"
        val thumb = item.obj("thumbnail")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.lastOrNull()
            .let { it as? JsonObject }
            ?.str("url")
            ?.takeIf { it.isNotBlank() }
        if (!videoId.isNullOrBlank()) {
            // Artist/album browse ids ride along in the flex columns as separate
            // runs with browseEndpoints (Echo's secondaryLine layout). Capture
            // them positionally: first browse-endpoint run = artist, second = album.
            var artistBid = ""
            var albumBid = ""
            val browseRuns = (flexRuns(item, 1) + flexRuns(item, 2))
                .mapNotNull { run ->
                    run.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")?.let { bid -> bid to run }
                }
            // Classify by id shape first (robust to column order), fall back to position.
            artistBid = browseRuns.firstOrNull { it.first.startsWith("UC") }?.first
                ?: browseRuns.getOrNull(0)?.first.orEmpty()
            albumBid = browseRuns.firstOrNull { it.first.startsWith("MPREb_") }?.first
                ?: browseRuns.getOrNull(1)?.first.orEmpty()
            // Avoid assigning the same id to both.
            if (albumBid == artistBid) albumBid = ""
            return SearchResult(
                videoId, title, artist,
                thumb ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                isVideoSong = isVideoSong,
                artistBrowseId = artistBid, albumBrowseId = albumBid,
                setVideoId = item.obj("playlistItemData")?.str("playlistSetVideoId").orEmpty()
            )
        }
        // Playlist / album / artist card: nothing playable, but a browse target.
        // Previously these fell through and were dropped, so search showed songs only.
        val navEndpoint = titleRuns.firstOrNull()?.obj("navigationEndpoint")
            ?: item.obj("navigationEndpoint")
        val browseEndpoint = navEndpoint?.obj("browseEndpoint") ?: return null
        val browseId = browseEndpoint.str("browseId") ?: return null
        val playlistId = navEndpoint.obj("watchPlaylistEndpoint")?.str("playlistId").orEmpty()
        val pageType = browseEndpoint.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")?.str("pageType").orEmpty()
        val artistBid = if (pageType.contains("ARTIST")) browseId else ""
        val albumBid = if (pageType.contains("ALBUM")) browseId else ""
        return SearchResult(
            "", title, artist, thumb.orEmpty(),
            playlistId = playlistId, browseId = browseId, pageType = pageType,
            artistBrowseId = artistBid, albumBrowseId = albumBid
        )
    }

    private fun continuationToken(host: JsonObject): String? =
        host.arr("continuations")?.firstOrNull().let { it as? JsonObject }
            ?.let {
                it.obj("nextContinuationData")?.str("continuation")
                    ?: it.obj("nextRadioContinuationData")?.str("continuation")
            }

    private fun queuePanel(response: NextResponse): JsonArray? {
        val tabs = response.contents?.singleColumnMusicWatchNextResultsRenderer
            ?.get("tabbedRenderer") as? JsonObject ?: return null
        return tabs.obj("watchNextTabbedResultsRenderer")
            ?.arr("tabs")?.firstOrNull().let { (it as? JsonObject) }
            ?.obj("tabRenderer")?.obj("content")
            ?.obj("musicQueueRenderer")?.obj("content")
            ?.obj("playlistPanelRenderer")?.arr("contents")
    }

    /**
     * Parses one sectionList `contents` array (an initial search page or a
     * sectionListContinuation page) into [out], returning the first
     * continuation token found on any section/shelf host, or null.
     */
    private fun parseSearchSections(
        sections: JsonArray,
        out: MutableList<SearchResult>
    ): Pair<String?, SearchResult?> {
        var token: String? = null
        var topResult: SearchResult? = null
        for (section in sections) {
            val s = section as? JsonObject ?: continue
            s.obj("musicCardShelfRenderer")?.let { card ->
                mapCardShelf(card)?.let { hit ->
                    out.add(hit)
                    if (topResult == null) topResult = hit
                }
                // The card also lists a few rows under its header (Echo adds
                // them to the Top-result shelf); keep them in server order.
                card.arr("contents").orEmpty().forEach { inner ->
                    val obj = inner as? JsonObject ?: return@forEach
                    obj.obj("musicResponsiveListItemRenderer")?.let {
                        mapSearchItem(it)?.let { hit -> out.add(hit) }
                    }
                }
            }
            // Carousel shelves carry the album/playlist/artist cards in an
            // unfiltered search (two-row items). Skipping them is why search
            // showed songs only — the flat sections below hold songs alone.
            s.obj("musicCarouselShelfRenderer")?.let { carousel ->
                carousel.arr("contents").orEmpty().forEach { card ->
                    val obj = card as? JsonObject ?: return@forEach
                    obj.obj("musicResponsiveListItemRenderer")?.let {
                        mapSearchItem(it)?.let { hit -> out.add(hit) }
                    } ?: obj.obj("musicTwoRowItemRenderer")?.let {
                        mapTwoRow(it)?.toSearchResult()?.let { hit -> out.add(hit) }
                    }
                }
            }
            val shelfList = ArrayList<JsonObject>(2)
            s.obj("musicShelfRenderer")?.let { shelfList.add(it) }
            if (token == null) token = continuationToken(s)

            val itemSection = s.obj("itemSectionRenderer")
            if (token == null && itemSection != null) token = continuationToken(itemSection)
            itemSection?.arr("contents")?.forEach { inner ->
                val innerObj = inner as? JsonObject ?: return@forEach
                innerObj.obj("musicResponsiveListItemRenderer")?.let {
                    mapSearchItem(it)?.let { hit -> out.add(hit) }
                }
                innerObj.obj("musicShelfRenderer")?.let { shelfList.add(it) }
            }

            for (shelf in shelfList) {
                if (token == null) token = continuationToken(shelf)
                val entries = shelf.arr("contents") ?: continue
                for (entry in entries) {
                    val renderer = (entry as? JsonObject)?.obj("musicResponsiveListItemRenderer")
                        ?: continue
                    mapSearchItem(renderer)?.let { out.add(it) }
                }
            }
        }
        return token to topResult
    }

    /**
     * STEP 1 & 2: Initial search with optional filter parameter.
     * Parses musicShelfRenderer / sections to extract items AND continuation token.
     */
    suspend fun search(query: String, filter: String? = SearchFilter.SONGS): SearchResponseResult =
        withContext(Dispatchers.IO) {
            try {
                val out = ArrayList<SearchResult>()
                var token: String? = null
                val response = tube.search(YouTubeClient.WEB_REMIX, query = query, params = filter)
                    .body<SearchResponse>()
                val tabs = response.contents?.tabbedSearchResultsRenderer?.get("tabs") as? JsonArray
                    ?: return@withContext SearchResponseResult(emptyList(), null)
                val tab = (tabs.firstOrNull() as? JsonObject)?.obj("tabRenderer")?.obj("content")
                    ?: return@withContext SearchResponseResult(emptyList(), null)
                val sections = tab.obj("sectionListRenderer")?.arr("contents")
                    ?: return@withContext SearchResponseResult(emptyList(), null)

                val (parsedToken, topResult) = parseSearchSections(sections, out)
                token = parsedToken
                    ?: tab.obj("sectionListRenderer")?.let { continuationToken(it) }
                diag("search filter=${filter ?: "ALL"} items=${out.size} token=${token != null}")
                SearchResponseResult(out.distinctBy(::distinctKey), token, topResult)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                SearchResponseResult(emptyList(), null)
            }
        }

    /**
     * STEP 3: Fetch next page of results using continuation token.
     *
     * Parses the raw response text because innertubex's SearchResponse model
     * only exposes musicShelfContinuation (the filtered-tab format); the All
     * tab continues as sectionListContinuation, which the typed model drops.
     * Either format feeds the same item mappers, and an empty page ends
     * pagination (null token) so the list cannot loop on a dead token.
     */
    suspend fun searchContinuation(continuation: String): SearchResponseResult =
        withContext(Dispatchers.IO) {
            try {
                val out = ArrayList<SearchResult>()
                var token: String? = null
                val text = tube.search(YouTubeClient.WEB_REMIX, continuation = continuation)
                    .bodyAsText()
                val cc = Json.parseToJsonElement(text).jsonObject.obj("continuationContents")
                val shelf = cc?.obj("musicShelfContinuation")
                if (shelf != null) {
                    val entries = shelf.arr("contents").orEmpty()
                    for (entry in entries) {
                        val obj = entry as? JsonObject ?: continue
                        obj.obj("musicResponsiveListItemRenderer")?.let {
                            mapSearchItem(it)?.let { hit -> out.add(hit) }
                        } ?: obj.obj("musicTwoRowItemRenderer")?.let {
                            mapTwoRow(it)?.toSearchResult()?.let { hit -> out.add(hit) }
                        }
                    }
                    token = continuationToken(shelf)
                } else {
                    val sectionList = cc?.obj("sectionListContinuation")
                    if (sectionList != null) {
                        val contents = sectionList.arr("contents")
                        if (contents != null) {
                            token = parseSearchSections(contents, out).first
                        }
                        if (token == null) token = continuationToken(sectionList)
                    }
                }
                diag("searchContinuation items=${out.size} token=${token != null}")
                SearchResponseResult(
                    out.distinctBy(::distinctKey),
                    if (out.isEmpty()) null else token
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                SearchResponseResult(emptyList(), null)
            }
        }

    /** Echo's comparableText: diacritic/ punctuation-insensitive comparison key. */
    private fun comparableText(text: String): String =
        java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /** The album track of the same song as [video] and by the same artist, if there is one. */
    private fun trackOf(video: SearchResult, items: List<SearchResult>): SearchResult? {
        val title = comparableText(video.title)
        val artists = video.artist.split('•', ',', '&')
            .map { comparableText(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        return items.firstOrNull { track ->
            track.videoId.isNotBlank() &&
                !track.isVideoSong &&
                !track.isPodcastEpisode &&
                comparableText(track.title) == title &&
                comparableText(track.artist) in artists
        }
    }

    /**
     * YouTube often ranks a song's video first: its album track, when there is
     * one further down, comes first (Echo's tracksBeforeVideos).
     */
    private fun tracksBeforeVideos(items: List<SearchResult>): List<SearchResult> {
        val ordered = items.toMutableList()
        var index = 0
        while (index < ordered.size) {
            val item = ordered[index]
            if (item.videoId.isNotBlank() && item.isVideoSong && !item.isPodcastEpisode) {
                val track = trackOf(item, ordered.drop(index + 1))
                if (track != null) {
                    ordered.remove(track)
                    ordered.add(index, track)
                    index++
                }
            }
            index++
        }
        return ordered
    }

    /**
     * Helper to perform initial search and automatically fill 50+ results (up to targetCount / maxPages).
     */
    suspend fun searchInitialAndFill(
        query: String,
        filter: String? = SearchFilter.SONGS,
        targetCount: Int = 50,
        maxPages: Int = 3
    ): SearchResponseResult = withContext(Dispatchers.IO) {
        val initial = search(query, filter)
        val accumulated = ArrayList<SearchResult>(initial.items)
        var currentToken = initial.continuationToken
        var pageCount = 0

        while (accumulated.size < targetCount && currentToken != null && pageCount < maxPages) {
            pageCount++
            val next = searchContinuation(currentToken)
            if (next.items.isEmpty()) {
                currentToken = null
                break
            }
            accumulated.addAll(next.items)
            currentToken = next.continuationToken
            diag("searchFill page=$pageCount added=${next.items.size} total=${accumulated.size} token=${currentToken != null}")
        }

        val ranked = tracksBeforeVideos(accumulated.distinctBy(::distinctKey))
        // Echo's withTrackOnTop: a video top result shows its album track instead.
        val top = initial.topResult?.let { t ->
            if (t.isVideoSong && !t.isPodcastEpisode) trackOf(t, ranked) ?: t else t
        }
        SearchResponseResult(ranked, currentToken, top)
    }

    suspend fun searchYouTube(query: String, params: String? = SearchFilter.SONGS): List<SearchResult> {
        return searchInitialAndFill(query, params).items
    }

    /**
     * The home feed. Echo asks YouTube Music for its own home + explore pages, which is
     * why it is never empty on a fresh install — we do the same here.
     */
    suspend fun home(params: String? = null): HomeFeed = withContext(Dispatchers.IO) {
        // Explore only fattens the default feed; a chip filters the home page alone.
        // Fetch both pages together: they are independent, and awaiting them one
        // after the other put explore's whole cold-start latency after home's.
        // Own try/catch on explore: a failure must not throw away a good home page.
        val exploreDeferred = if (params == null) {
            async {
                try {
                    sectionsOf(
                        tube.browse(YouTubeClient.WEB_REMIX, browseId = "FEmusic_explore")
                            .body<JsonObject>()
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
        } else {
            null
        }
        try {
            val home = tube.browse(YouTubeClient.WEB_REMIX, browseId = "FEmusic_home", params = params)
                .body<JsonObject>()
            val exploreSections = exploreDeferred?.await().orEmpty()
            HomeFeed(
                chips = chipsOf(home),
                sections = sectionsOf(home) + exploreSections,
                continuation = continuationOf(home)
            )
        } catch (e: CancellationException) {
            exploreDeferred?.cancel()
            throw e
        } catch (_: Exception) {
            exploreDeferred?.cancel()
            HomeFeed(emptyList(), emptyList())
        }
    }

    /**
     * Next page of the home feed, fetched via a continuation token YouTube
     * returns on the first browse. Chips are not re-sent on continuation pages,
     * so callers keep the original feed's chips.
     */
    suspend fun homeContinuation(token: String): HomeFeed = withContext(Dispatchers.IO) {
        try {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = "FEmusic_home", continuation = token)
                .body<JsonObject>()
            HomeFeed(
                chips = emptyList(),
                sections = sectionsOf(page),
                continuation = continuationOf(page)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            HomeFeed(emptyList(), emptyList(), null)
        }
    }

    /** YouTube Music's Podcasts home: shelves of shows and episodes. */
    suspend fun podcastHome(): HomeFeed = withContext(Dispatchers.IO) {
        try {
            val page = tube.browse(
                YouTubeClient.WEB_REMIX,
                browseId = "FEmusic_home",
                params = PODCAST_HOME_PARAMS
            ).body<JsonObject>()
            HomeFeed(
                chips = emptyList(),
                sections = sectionsOf(page),
                continuation = continuationOf(page)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            HomeFeed(emptyList(), emptyList())
        }
    }

    /** YouTube Music Charts (region picked by the service from the request IP). */
    suspend fun charts(): HomeFeed = withContext(Dispatchers.IO) {
        try {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = "FEmusic_charts")
                .body<JsonObject>()
            HomeFeed(
                chips = emptyList(),
                sections = sectionsOf(page)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            HomeFeed(emptyList(), emptyList())
        }
    }

    /**
     * Genres pinned first so the picker's top row matches the promise —
     * everything else keeps YouTube's own grid order.
     */
    private val pinnedGenres = listOf(
        "funk", "english", "tamil", "hindi", "j-pop", "k-pop",
        "pop", "rock", "hip-hop", "jazz", "classical", "country",
        "reggae", "latin", "edm", "disco", "soul", "punk", "metal",
        "r&b", "blues", "folk", "indie", "lo-fi", "house", "techno"
    )

    /**
     * The genre/mood grid from YouTube Music. Browse FEmusic_moods_and_genres,
     * parse musicNavigationButtonRenderer items — each carries its own browseId
     * + params for fetching that genre's track listing.
     */
    suspend fun moodAndGenres(): List<GenreItem> {
        val out = moodAndGenresSections().flatMap { it.items }
        val pinned = pinnedGenres.mapNotNull { want ->
            out.firstOrNull { it.title.equals(want, ignoreCase = true) }
        }
        return pinned + out.filter { g -> pinned.none { it.title == g.title } }
    }

    /**
     * The moods & genres page as ordered sections (Echo's MoodAndGenres
     * groups): section title from the grid header, items in API order.
     * The Search discover grid uses this verbatim; [moodAndGenres] above
     * keeps the pinned-first flat list the pickers were built on.
     */
    suspend fun moodAndGenresSections(): List<GenreSection> = withContext(Dispatchers.IO) {
        try {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = "FEmusic_moods_and_genres")
                .body<JsonObject>()
            val contents = page.obj("contents")
                ?.obj("singleColumnBrowseResultsRenderer")
                ?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
                ?.obj("tabRenderer")?.obj("content")
                ?.obj("sectionListRenderer")?.arr("contents") ?: return@withContext emptyList()

            val out = ArrayList<GenreSection>()
            for (entry in contents) {
                val grid = (entry as? JsonObject)?.obj("gridRenderer") ?: continue
                // Grid renderers carry items, not contents (cf. Echo's GridRenderer model)
                val items = ArrayList<GenreItem>()
                for (item in grid.arr("items").orEmpty()) {
                    val nav = (item as? JsonObject)?.obj("musicNavigationButtonRenderer") ?: continue
                    // Echo's MoodAndGenres: title lives in buttonText, endpoint in
                    // clickCommand — not text / navigationEndpoint.
                    val title = runsText(nav.obj("buttonText")).ifBlank { continue }
                    val endpoint = nav.obj("clickCommand")?.obj("browseEndpoint") ?: continue
                    val browseId = endpoint.str("browseId") ?: continue
                    val params = endpoint.str("params") ?: continue
                    // Echo's MoodAndGenres.Item.stripeColor: solid.leftStripeColor (ARGB).
                    val stripe = (nav.obj("solid")?.get("leftStripeColor") as? JsonPrimitive)
                        ?.contentOrNull?.toLongOrNull() ?: 0L
                    items.add(GenreItem(title, browseId, params, stripe))
                }
                if (items.isEmpty()) continue
                val sectionTitle = runsText(
                    grid.obj("header")?.obj("gridHeaderRenderer")?.obj("title")
                ).ifBlank { null }
                out.add(GenreSection(sectionTitle, items))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Fetch a genre's track listing. Browse the genre's browseId + params,
     * parse musicCarouselShelfRenderer sections into a single HomeSection.
     */
    suspend fun genreTracks(browseId: String, params: String): HomeSection = withContext(Dispatchers.IO) {
        try {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = browseId, params = params)
                .body<JsonObject>()
            val sections = sectionsOf(page)
            val title = sections.firstOrNull()?.title ?: "Genre"
            val cards = sections.flatMap { it.cards }
            HomeSection(title, cards)
        } catch (_: Exception) {
            HomeSection("Genre", emptyList())
        }
    }

    /**
     * "Top result" items for the active search state: the second section of
     * the GetSearchSuggestions response (Echo's recommendedItems). Text
     * suggestions (first section) are deliberately not shown while typing —
     * Echo dropped them for the same reason ("as in Spotify").
     */
    suspend fun searchSuggestions(query: String): List<SearchResult> =
        withContext(Dispatchers.IO) {
            try {
                val page = tube.getSearchSuggestions(YouTubeClient.WEB_REMIX, query)
                    .body<JsonObject>()
                parseTopResults(page)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }

    /**
     * Text suggestions for the query (Laya-style typeahead): the first
     * section's searchSuggestionRenderer rows, plain text only. Tapping one
     * commits a full search for that text.
     */
    suspend fun searchTextSuggestions(query: String): List<String> =
        withContext(Dispatchers.IO) {
            try {
                val page = tube.getSearchSuggestions(YouTubeClient.WEB_REMIX, query)
                    .body<JsonObject>()
                parseTextSuggestions(page)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }

    /** Pure half of [searchTextSuggestions]: section 0 suggestion texts. */
    internal fun parseTextSuggestions(page: JsonObject): List<String> {
        val section = (page.arr("contents")?.getOrNull(0) as? JsonObject)
            ?.obj("searchSuggestionsSectionRenderer")
            ?.arr("contents").orEmpty()
        return section.mapNotNull { entry ->
            val renderer = (entry as? JsonObject)?.obj("searchSuggestionRenderer")
                ?: return@mapNotNull null
            val runs = renderer.obj("suggestion")?.arr("runs").orEmpty()
            runs.mapNotNull { (it as? JsonObject)?.str("text") }.joinToString("")
                .takeIf { it.isNotBlank() }
        }.distinct().take(12)
    }

    /** Pure half of [searchSuggestions]: section 1 rows through the search parsers. */
    internal fun parseTopResults(page: JsonObject): List<SearchResult> {
        val section = (page.arr("contents")?.getOrNull(1) as? JsonObject)
            ?.obj("searchSuggestionsSectionRenderer")
            ?.arr("contents").orEmpty()
        return section.mapNotNull { entry ->
            val item = (entry as? JsonObject)?.obj("musicResponsiveListItemRenderer")
                ?: return@mapNotNull null
            mapSearchItem(item) ?: mapTwoRow(item)?.toSearchResult()
        }.distinctBy { it.videoId.ifBlank { it.browseId + it.playlistId + it.title } }
    }

    /**
     * Artist detail page: header + top songs + album/singles carousels.
     */
    data class ArtistDetailPage(
        val title: String,
        val subtitle: String = "",
        val thumbnailUrl: String = "",
        val topSongs: List<SearchResult> = emptyList(),
        val albums: List<SearchResult> = emptyList(),
        /** About-text shelf when the artist page carries one (Song DNA bio). */
        val description: String = "",
        /** "12.3M monthly listeners"-style subtitle line, when present. */
        val monthlyListeners: String = "",
        /** "12.3M subscribers"-style header run, when present (artist-page chip). */
        val subscriberCount: String = "",
        /**
         * Every shelf/carousel on the page in page order (Songs, Albums,
         * Singles, Related artists, …) with its see-all browse endpoint.
         * topSongs/albums above are derived from the first matching sections
         * for existing callers; the artist page renders these directly.
         */
        val sections: List<ArtistSection> = emptyList()
    )

    /** One titled shelf on an artist page, with its see-all endpoint when present. */
    data class ArtistSection(
        val title: String,
        val browseId: String = "",
        val params: String = "",
        val items: List<SearchResult> = emptyList()
    )

    /**
     * Artist detail page. browseId is an artist browse id ("UC...").
     */
    suspend fun getArtistDetail(browseId: String): ArtistDetailPage = withContext(Dispatchers.IO) {
        try {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = browseId).body<JsonObject>()
            val twoCol = page.obj("contents")?.obj("twoColumnBrowseResultsRenderer")
            val singleCol = page.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
            val tab = (twoCol?.arr("tabs") ?: singleCol?.arr("tabs"))?.firstOrNull().let { it as? JsonObject }
            val sections = tab?.obj("tabRenderer")?.obj("content")?.obj("sectionListRenderer")?.arr("contents")
                ?: singleCol?.obj("tabRenderer")?.obj("content")?.obj("sectionListRenderer")?.arr("contents")
                ?: page.obj("sectionListRenderer")?.arr("contents")
                ?: twoCol?.obj("secondaryContents")?.obj("sectionListRenderer")?.arr("contents")
            // Artist pages put the header at the top level (musicImmersiveHeaderRenderer etc.),
            // not in the section list. Try all known header renderers.
            val hdr = page.obj("header")
            val imm = hdr?.obj("musicImmersiveHeaderRenderer")
            val vis = hdr?.obj("musicVisualHeaderRenderer")
            val det = hdr?.obj("musicDetailHeaderRenderer")
            val resp = hdr?.obj("musicResponsiveHeaderRenderer")
            val simple = hdr?.obj("musicHeaderRenderer")
            val header = imm ?: vis ?: det ?: resp ?: simple
            val titleObj = imm?.obj("title") ?: vis?.obj("title") ?: det?.obj("title") ?: resp?.obj("title") ?: simple?.obj("title")
            val thumbObj = imm?.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
                ?: vis?.obj("foregroundThumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
                ?: det?.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
                ?: resp?.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("thumbnail")
            val thumbEl = thumbObj?.arr("thumbnails")?.lastOrNull()
            // Every shelf/carousel in page order, titled, with see-all
            // endpoints — the artist page renders these (Songs, Albums,
            // Singles, Related artists, …) instead of two hardcoded buckets.
            val artistSections = ArrayList<ArtistSection>()
            sections?.forEach { s ->
                val obj = s as? JsonObject ?: return@forEach
                obj.obj("musicShelfRenderer")?.let { shelf ->
                    val items = shelf.arr("contents").orEmpty().mapNotNull { e ->
                        (e as? JsonObject)?.obj("musicResponsiveListItemRenderer")?.let { mapSearchItem(it) }
                    }
                    val title = runsText(shelf.obj("header")?.obj("musicShelfBasicHeaderRenderer")?.obj("title"))
                        .ifBlank { runsText(shelf.obj("title")) }
                    val (seeAllId, seeAllParams) = shelfSeeAllEndpoint(shelf.obj("header"))
                    if (items.isNotEmpty()) {
                        artistSections.add(ArtistSection(title, seeAllId, seeAllParams, items))
                    }
                }
                obj.obj("musicCarouselShelfRenderer")?.let { carousel ->
                    val items = carousel.arr("contents").orEmpty().mapNotNull { c ->
                        val o = c as? JsonObject ?: return@mapNotNull null
                        o.obj("musicTwoRowItemRenderer")?.let { mapTwoRow(it)?.toSearchResult() }
                            ?: o.obj("musicResponsiveListItemRenderer")?.let { mapSearchItem(it) }
                    }
                    val title = runsText(
                        carousel.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")?.obj("title")
                    )
                    val (seeAllId, seeAllParams) = shelfSeeAllEndpoint(carousel.obj("header"))
                    if (items.isNotEmpty()) {
                        artistSections.add(ArtistSection(title, seeAllId, seeAllParams, items))
                    }
                }
            }
            val topSongs = artistSections.firstOrNull { sec ->
                sec.items.any { it.videoId.isNotBlank() }
            }?.items.orEmpty()
            val albums = artistSections.filter { sec ->
                sec.title.contains("album", true) || sec.title.contains("single", true)
            }.flatMap { it.items }.distinctBy { it.browseId.ifBlank { it.title } }
            // Bio + listener line for Song DNA: the About shelf lives in the
            // section list; listeners ride in the header subtitle runs.
            var artistDescription = ""
            sections?.forEach { s ->
                if (artistDescription.isNotBlank()) return@forEach
                val obj = s as? JsonObject ?: return@forEach
                obj.obj("musicDescriptionShelfRenderer")?.obj("description")
                    ?.arr("runs")?.let { runs ->
                        artistDescription = runs.joinToString("") {
                            ((it as? JsonObject)?.str("text")).orEmpty()
                        }.trim()
                    }
            }
            val subtitleObj = imm?.obj("subtitle") ?: vis?.obj("subtitle")
                ?: det?.obj("subtitle") ?: resp?.obj("subtitle")
            val subtitleText = runsText(subtitleObj)
            // Counts ride as individual subtitle runs ("12.3M subscribers",
            // "45M monthly listeners") — split them per run for the chips.
            // Counts hide in different header fields per header renderer
            // (subtitle runs, subscriberCountText, …) — walk every header
            // tree collecting run texts, then pick the subscriber/listener
            // lines out of the pile.
            val headerRuns = ArrayList<String>()
            fun collectRuns(el: JsonElement, depth: Int) {
                if (depth > 6) return
                if (el is JsonObject) {
                    el.arr("runs")?.forEach { run ->
                        ((run as? JsonObject)?.str("text"))?.trim()
                            ?.takeIf { it.isNotBlank() }?.let { headerRuns.add(it) }
                    }
                    el.str("subscriberCountText")?.trim()?.takeIf { it.isNotBlank() }?.let { headerRuns.add(it) }
                    el.obj("subscriberCountText")?.let { node ->
                        runsText(node).takeIf { it.isNotBlank() }?.let { headerRuns.add(it) }
                    }
                    for ((_, v) in el) collectRuns(v, depth + 1)
                } else if (el is JsonArray) {
                    for (item in el) collectRuns(item, depth + 1)
                }
            }
            listOfNotNull(imm, vis, det, resp, simple).forEach { collectRuns(it, 0) }
            val subscriberRun = headerRuns.firstOrNull { it.contains("subscriber", true) }.orEmpty()
            val listenerRun = headerRuns.firstOrNull { it.contains("listener", true) }.orEmpty()
            ArtistDetailPage(
                title = runsText(titleObj),
                subtitle = subtitleText,
                thumbnailUrl = (thumbEl as? JsonObject)?.str("url").orEmpty(),
                topSongs = topSongs.distinctBy { it.videoId.ifBlank { it.browseId } },
                albums = albums,
                description = artistDescription,
                monthlyListeners = listenerRun.ifBlank {
                    subtitleText.takeIf { it.contains("listener", true) }
                        ?: subscriberRun.ifBlank {
                            subtitleText.takeIf { it.contains("subscriber", true) }.orEmpty()
                        }
                },
                subscriberCount = subscriberRun.ifBlank {
                    subtitleText.takeIf { it.contains("subscriber", true) }.orEmpty()
                },
                sections = artistSections
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("JukeboxRepo", "getArtistDetail($browseId) failed", e)
            ArtistDetailPage(title = "")
        }
    }

    /**
     * First browseEndpoint (browseId + params) anywhere inside a shelf
     * header — the "See all" target. Defensive tree walk: header shapes
     * moved between musicShelfHeaderRenderer and the *BasicHeaderRenderer
     * variants across API revisions, but the endpoint key stays put.
     */
    private fun shelfSeeAllEndpoint(header: JsonObject?): Pair<String, String> {
        fun walk(el: JsonElement, depth: Int): Pair<String, String>? {
            if (depth > 7) return null
            if (el is JsonObject) {
                el.obj("browseEndpoint")?.let { be ->
                    val id = be.str("browseId").orEmpty()
                    if (id.isNotBlank()) return id to be.str("params").orEmpty()
                }
                for ((_, v) in el) walk(v, depth + 1)?.let { return it }
            } else if (el is JsonArray) {
                for (item in el) walk(item, depth + 1)?.let { return it }
            }
            return null
        }
        if (header == null) return "" to ""
        return walk(header, 0) ?: ("" to "")
    }

    /**
     * Full item list behind an artist-page shelf's "See all" endpoint:
     * browse with the header's browseId + params and flatten every
     * shelf/carousel in the response (songs, albums, artists alike).
     */
    suspend fun getArtistSectionItems(browseId: String, params: String): List<SearchResult> =
        withContext(Dispatchers.IO) {
            try {
                if (browseId.isBlank()) return@withContext emptyList()
                val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = browseId, params = params)
                    .body<JsonObject>()
                // See-all pages wrap shelves in the same tab/section shapes as
                // artist pages; fall back to the home section walker shape.
                val entries = sectionEntriesOf(page)
                    ?: page.obj("contents")?.obj("twoColumnBrowseResultsRenderer")
                        ?.obj("secondaryContents")?.obj("sectionListRenderer")?.arr("contents")
                    ?: page.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
                        ?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
                        ?.obj("tabRenderer")?.obj("content")
                        ?.obj("sectionListRenderer")?.arr("contents")
                    ?: return@withContext emptyList()
                val out = ArrayList<SearchResult>()
                entries.forEach { e ->
                    val o = e as? JsonObject ?: return@forEach
                    o.obj("musicShelfRenderer")?.arr("contents").orEmpty().forEach { item ->
                        (item as? JsonObject)?.obj("musicResponsiveListItemRenderer")
                            ?.let { mapSearchItem(it) }?.let { out.add(it) }
                    }
                    o.obj("musicCarouselShelfRenderer")?.arr("contents").orEmpty().forEach { item ->
                        val io = item as? JsonObject ?: return@forEach
                        io.obj("musicResponsiveListItemRenderer")?.let { mapSearchItem(it) }
                            ?.let { out.add(it) }
                            ?: io.obj("musicTwoRowItemRenderer")?.let { mapTwoRow(it)?.toSearchResult() }
                                ?.let { out.add(it) }
                    }
                }
                out.distinctBy { it.videoId.ifBlank { it.browseId + it.playlistId + it.title } }
            } catch (_: Exception) {
                emptyList()
            }
        }

    /**
     * Album / playlist / library detail page. browseId comes from a feed card
     * ("MPREb_..." albums, "VL..." playlists) or is a library page
     * ("FEmusic_liked_videos").
     *
     * YouTube Music uses TWO page shapes here:
     *  - two-column (albums, playlists): tracklist in `secondaryContents`.
     *  - single-column (library): tracklist sits directly in the tab content.
     * Reading only the two-column path returned an empty page for library
     * browse ids — shelf never found, so silently no tracks.
     */
    /**
     * Rich media info for a video. Stream facts come from the player
     * endpoint; description/author/upload facts from the watch page
     * (`next()`, Echo's getMediaInfo shape); likes/dislikes from the
     * ReturnYouTubeDislike API (best effort — null when it refuses).
     * Null overall only when the player endpoint itself fails.
     */
    data class MediaInfo(
        val viewCount: String? = null,
        val itag: Int? = null,
        val mimeType: String? = null,
        val bitrate: Int? = null,
        val contentLength: Long? = null,
        val sampleRate: Int? = null,
        val loudnessDb: Double? = null,
        val codecs: String? = null,
        val title: String? = null,
        val author: String? = null,
        val authorId: String? = null,
        val authorThumbnail: String? = null,
        val description: String? = null,
        val uploadDate: String? = null,
        val subscribers: String? = null,
        val lengthSeconds: Long? = null,
        val likeCount: Long? = null,
        val dislikeCount: Long? = null
    )

    suspend fun getMediaInfo(videoId: String): MediaInfo? = withContext(Dispatchers.IO) {
        try {
            val pr = tube.player(com.metrolist.innertubex.models.YouTubeClient.WEB_REMIX, videoId = videoId)
                .body<com.metrolist.innertubex.models.response.PlayerResponse>()
            val fmt = (pr.streamingData?.adaptiveFormats ?: pr.streamingData?.formats)
                ?.filter { it.mimeType?.startsWith("audio") == true }
                ?.maxByOrNull { it.bitrate }
            val watch = watchPageInfo(videoId)
            val votes = dislikeVotes(videoId)
            MediaInfo(
                viewCount = pr.videoDetails?.viewCount,
                itag = fmt?.itag,
                mimeType = fmt?.mimeType?.substringBefore(";"),
                bitrate = fmt?.bitrate,
                contentLength = fmt?.contentLength,
                sampleRate = fmt?.audioSampleRate,
                loudnessDb = fmt?.loudnessDb,
                codecs = fmt?.mimeType?.substringAfter("codecs=", "")?.trim('"')?.takeIf { it.isNotBlank() && it != fmt.mimeType },
                title = pr.videoDetails?.title ?: watch?.title,
                author = pr.videoDetails?.author?.takeIf { it.isNotBlank() } ?: watch?.author,
                authorId = watch?.authorId,
                authorThumbnail = watch?.authorThumbnail,
                description = watch?.description,
                uploadDate = watch?.uploadDate,
                subscribers = watch?.subscribers,
                lengthSeconds = pr.videoDetails?.lengthSeconds?.toString()?.toLongOrNull(),
                likeCount = votes?.first,
                dislikeCount = votes?.second
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Watch-page facts for [getMediaInfo]; every field best-effort. */
    private data class WatchPageInfo(
        val title: String? = null,
        val author: String? = null,
        val authorId: String? = null,
        val authorThumbnail: String? = null,
        val description: String? = null,
        val uploadDate: String? = null,
        val subscribers: String? = null
    )

    /**
     * Channel/artist name for a video, for lyrics lookups whose queue item
     * carries junk instead of an artist (feed cards put the view count
     * there). Null when the watch page has no author.
     */
    suspend fun resolveArtist(videoId: String): String? =
        watchPageInfo(videoId)?.author?.takeIf { it.isNotBlank() }

    /**
     * Timed captions for the exact playing video (Laya's YouTube captions
     * provider): the player response's caption tracklist, English manual
     * tracks first, fetched as json3 events. Null when the video carries
     * no captions at all.
     */
    suspend fun captionsFor(videoId: String): List<LyricLine>? = withContext(Dispatchers.IO) {
        runCatching {
            val text = tube.player(YouTubeClient.WEB_REMIX, videoId = videoId).bodyAsText()
            val root = Json.parseToJsonElement(text).jsonObject
            val tracks = root.obj("captions")?.obj("playerCaptionsTracklistRenderer")
                ?.arr("captionTracks")?.mapNotNull { it as? JsonObject }.orEmpty()
            fun rank(t: JsonObject): Int {
                val lang = t.str("languageCode").orEmpty()
                val auto = t.str("kind") == "asr"
                return when {
                    lang.startsWith("en") && !auto -> 0
                    lang.startsWith("en") -> 1
                    !auto -> 2
                    else -> 3
                }
            }
            val track = tracks.minByOrNull { rank(it) } ?: return@runCatching null
            val baseUrl = track.str("baseUrl") ?: return@runCatching null
            val body = httpClient.get(baseUrl + "&fmt=json3").bodyAsText()
            val events = Json.parseToJsonElement(body).jsonObject["events"] as? JsonArray
                ?: return@runCatching null
            events.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val start = (o["tStartMs"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
                    ?: return@mapNotNull null
                val text = (o["segs"] as? JsonArray)?.joinToString("") { seg ->
                    ((seg as? JsonObject)?.get("utf8") as? JsonPrimitive)?.contentOrNull.orEmpty()
                }?.trim(' ', '\n', '♪')?.trim().orEmpty()
                text.takeIf { it.isNotEmpty() }?.let { LyricLine(start, it) }
            }.sortedBy { it.timeMs }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private suspend fun watchPageInfo(videoId: String): WatchPageInfo? {
        // Echo reads these off the WEB client's next() page; WEB_REMIX answers
        // a music-shaped page where the same renderers may be absent, so try
        // WEB first and fall back to the remix page (description shelf).
        for (client in listOf(
            com.metrolist.innertubex.models.YouTubeClient.WEB,
            com.metrolist.innertubex.models.YouTubeClient.WEB_REMIX
        )) {
            val info = runCatching {
                val text = tube.next(client, videoId = videoId).bodyAsText()
                parseWatchPageInfo(Json.parseToJsonElement(text).jsonObject)
            }.getOrNull()
            if (info != null && (info.description != null || info.author != null)) return info
        }
        return null
    }

    private fun parseWatchPageInfo(root: JsonObject): WatchPageInfo? {
        val results = root.obj("contents")?.obj("twoColumnWatchNextResults")
            ?.obj("results")?.obj("results")?.arr("contents")
            ?: root.obj("contents")?.obj("singleColumnMusicWatchNextResultsRenderer")
                ?.obj("tabbedRenderer")?.obj("watchNextTabbedResultsRenderer")
                ?.arr("tabs")?.mapNotNull { (it as? JsonObject)?.obj("tabRenderer") }
            ?: return null
        var primary: JsonObject? = null
        var secondary: JsonObject? = null
        for (entry in results) {
            val obj = entry as? JsonObject ?: continue
            if (primary == null) primary = obj.obj("videoPrimaryInfoRenderer")
            if (secondary == null) secondary = obj.obj("videoSecondaryInfoRenderer")
            // Remix pages carry the description as a shelf in the tab content.
            if (secondary == null) {
                val shelf = obj.obj("tabRenderer")?.obj("content")
                    ?.obj("sectionListRenderer")?.arr("contents")
                    ?.mapNotNull { (it as? JsonObject)?.obj("musicDescriptionShelfRenderer") }
                    ?.firstOrNull()
                if (shelf != null) {
                    secondary = JsonObject(
                        mapOf(
                            "attributedDescription" to JsonObject(
                                mapOf(
                                    "content" to JsonPrimitive(
                                        shelf.obj("description")?.arr("runs")
                                            ?.joinToString("") {
                                                ((it as? JsonObject)?.str("text")).orEmpty()
                                            }
                                    )
                                )
                            )
                        )
                    )
                }
            }
        }
        if (primary == null && secondary == null) return null
        val owner = secondary?.obj("owner")?.obj("videoOwnerRenderer")
        val thumbs = owner?.obj("thumbnail")?.arr("thumbnails")
            ?.mapNotNull { (it as? JsonObject)?.str("url") }
        return WatchPageInfo(
            title = primary?.obj("title")?.arr("runs")
                ?.mapNotNull { (it as? JsonObject)?.str("text") }?.firstOrNull(),
            author = owner?.obj("title")?.arr("runs")
                ?.mapNotNull { (it as? JsonObject)?.str("text") }?.firstOrNull(),
            authorId = owner?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId"),
            authorThumbnail = thumbs?.firstOrNull()?.replace("s48", "s960"),
            description = secondary?.obj("attributedDescription")?.str("content")
                ?.takeIf { it.isNotBlank() },
            uploadDate = primary?.obj("dateText")?.str("simpleText"),
            subscribers = owner?.obj("subscriberCountText")?.str("simpleText")
                ?.substringBefore(" ")?.takeIf { it.isNotBlank() }
            // Length comes from the player endpoint in getMediaInfo.
        )
    }

    /** Likes/dislikes from ReturnYouTubeDislike; null when the API refuses. */
    private suspend fun dislikeVotes(videoId: String): Pair<Long, Long>? = runCatching {
        val body = httpClient.get(
            "https://returnyoutubedislikeapi.com/votes?videoId=$videoId"
        ).bodyAsText()
        val obj = Json.parseToJsonElement(body).jsonObject
        val likes = (obj["likes"] as? JsonPrimitive)?.content?.toLongOrNull()
        val dislikes = (obj["dislikes"] as? JsonPrimitive)?.content?.toLongOrNull()
        if (likes != null && dislikes != null) likes to dislikes else null
    }.getOrNull()

    /** View count for a video, via the player endpoint. Null on failure. */
    suspend fun getVideoViewCount(videoId: String): String? = getMediaInfo(videoId)?.viewCount

    /**
     * Header renderer names in use across YouTube Music browse pages. Album and
     * playlist pages answer `musicResponsiveHeaderRenderer`; library pages and
     * the older surfaces use the others, and a page with none of them has no
     * header at all (which is why the thumbnail went missing on Liked songs —
     * one hard-coded name returned null and nothing was ever read).
     */
    private val headerRenderers = listOf(
        "musicResponsiveHeaderRenderer",
        "musicHeaderRenderer",
        "musicDetailHeaderRenderer",
        "musicImmersiveHeaderRenderer",
        "musicVisualHeaderRenderer",
        "musicEditablePlaylistDetailHeaderRenderer"
    )

    /**
     * Peel wrapper renderers off until we reach the node carrying the title and
     * artwork. A node that has either is already the real header; anything else
     * with an inner `header` (or a single known header renderer) is a wrapper.
     * Bounded so a self-referential payload cannot spin.
     */
    private fun unwrapHeader(node: JsonObject, depth: Int = 0): JsonObject {
        if (depth >= 3) return node
        if (node.obj("title") != null || node.obj("thumbnail") != null) return node
        val inner = node.obj("header")
            ?: headerRenderers.firstNotNullOfOrNull { name -> node.obj(name) }
        return if (inner != null && inner !== node) unwrapHeader(inner, depth + 1) else node
    }

    private fun headerOf(sections: JsonArray?): JsonObject? {
        sections?.forEach { entry ->
            val o = entry as? JsonObject ?: return@forEach
            headerRenderers.forEach { name ->
                val renderer = o.obj(name) ?: return@forEach
                // Account playlists nest the real header TWICE: the section holds
                // musicEditablePlaylistDetailHeaderRenderer, whose `header` key holds
                // a musicResponsiveHeaderRenderer with the title/thumb. Reading at the
                // top level returned blanks, so the title fell back to the raw
                // browseId and the art box stayed blank. Unwrap until we reach the
                // node that actually carries title/thumbnail.
                return unwrapHeader(renderer)
            }
        }
        return null
    }

    /**
     * Thumbnail URL from whichever wrapper this page uses. Reading only
     * `thumbnail.musicThumbnailRenderer.thumbnail.thumbnails` returned null on
     * library headers, which is the other half of the missing artwork.
     */
    private fun thumbUrlOf(container: JsonObject?): String? {
        container ?: return null
        val lists = listOfNotNull(
            container.obj("thumbnail")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.arr("thumbnails"),
            // Two-row grid rows key the wrapper `thumbnailRenderer`, not `thumbnail`.
            container.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer")
                ?.obj("thumbnail")?.arr("thumbnails"),
            container.obj("thumbnail")?.obj("croppedSquareThumbnailRenderer")
                ?.obj("thumbnail")?.arr("thumbnails"),
            container.obj("thumbnail")?.arr("thumbnails"),
            container.obj("musicThumbnailRenderer")?.obj("thumbnail")?.arr("thumbnails"),
            container.obj("thumbnails")?.arr("thumbnails")
        )
        return lists
            .firstNotNullOfOrNull { arr -> arr.mapNotNull { (it as? JsonObject)?.str("url") }.lastOrNull() }
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun getDetail(browseId: String): DetailPage = withContext(Dispatchers.IO) {
        if (browseId == "jukebox_disliked") {
            return@withContext DetailPage(title = "", tracks = LikeStore.dislikedSongs())
        }
        if (browseId.startsWith("MPSP")) {
            return@withContext getPodcastDetail(browseId)
        }
        try {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = browseId).body<JsonObject>()
            val contents = page.obj("contents")
            val twoCol = contents?.obj("twoColumnBrowseResultsRenderer")
            val singleCol = contents?.obj("singleColumnBrowseResultsRenderer")
            val tab = (twoCol ?: singleCol)?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
            val tabSections = tab?.obj("tabRenderer")?.obj("content")
                ?.obj("sectionListRenderer")?.arr("contents")
            val secondarySections = twoCol?.obj("secondaryContents")
                ?.obj("sectionListRenderer")?.arr("contents")
            // Scan every section, not just the first: a library page can lead
            // with a shelf before its header.
            val header = headerOf(tabSections) ?: headerOf(secondarySections)


            // Both shelves, in document order: album/playlist pages hang theirs
            // off secondaryContents, library pages put it in the tab content.
            val shelfHosts = listOfNotNull(secondarySections, tabSections)
            var tracks = shelfHosts.asSequence()
                .flatMap { it.asSequence() }
                .mapNotNull { it as? JsonObject }
                .mapNotNull { it.obj("musicShelfRenderer") ?: it.obj("musicPlaylistShelfRenderer") }
                .flatMap { it.arr("contents").orEmpty().asSequence() }
                .mapNotNull { (it as? JsonObject)?.obj("musicResponsiveListItemRenderer") }
                .mapNotNull { mapSearchItem(it) }
                .toList()
            // Seed the local like mirror from the account page so hearts on
            // songs liked in YouTube Music itself render correctly, and keep
            // their metadata so they still render when the page is offline.
            if (browseId == "FEmusic_liked_videos") {
                // A cached page can still list songs unliked on this device;
                // hiding them keeps the row list and the hearts consistent.
                val tombstones = LikeStore.unlikedIds()
                if (tombstones.isNotEmpty()) {
                    tracks = tracks.filterNot { it.videoId in tombstones }
                }
                LikeStore.mergeLiked(tracks.map { it.videoId })
                LikeStore.rememberAll(tracks)
                // Locally liked songs the account page does not contain (signed
                // out, sync pending, or rejected) would otherwise flip a heart
                // and never appear in this list. Prepending them makes the local
                // like and the list agree, which is the whole feature.
                val pageIds = tracks.mapTo(HashSet()) { it.videoId }
                val localOnly = LikeStore.likedSongs().filter { it.videoId !in pageIds }
                tracks = localOnly + tracks
            }
            val detailPage = DetailPage(
                // Blank, NOT the browseId, when there is no header: library pages
                // (FEmusic_liked_videos) have no header renderer at all, and handing
                // back the raw id made the Liked songs screen render "FEmusic_lik…
                // as its name and a BigLetter "F" as its artwork. Callers all pass
                // their own real name as the fallback, so blank is what they want.
                title = textOf(header?.obj("title")),
                subtitle = textOf(header?.obj("subtitle")),
                thumbnailUrl = thumbUrlOf(header).orEmpty(),
                tracks = tracks,
                playlistId = header?.str("playlistId").orEmpty()
            )
            // Snapshot for offline: the next cold start with no connection lists
            // these tracks from disk instead of an empty page (Echo caches its
            // playlist songs the same way). Liked videos are excluded — that page
            // is rebuilt from LikeStore every time, cache and all.
            if (browseId != "FEmusic_liked_videos") {
                PlaylistDetailCache.put(browseId, detailPage)
            }
            detailPage
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline still shows what was liked on this device, rather than an
            // empty screen that reads as "the like button does nothing".
            if (browseId == "FEmusic_liked_videos") {
                DetailPage(title = "", tracks = LikeStore.likedSongs())
            } else {
                // Last online snapshot of this playlist, or truly nothing.
                PlaylistDetailCache.get(browseId)
                    ?: DetailPage(title = "", tracks = emptyList())
            }
        }
    }

    /**
     * A podcast show page. Shows are playlists with a "MPSP" browse id; episodes
     * arrive as musicMultiRowListItemRenderer rows (normal videos under the
     * hood), so they become ordinary SearchResult queue entries.
     */
    suspend fun getPodcastDetail(browseIdOrShowId: String): DetailPage = withContext(Dispatchers.IO) {
        try {
            val showId = browseIdOrShowId.removePrefix("MPSP")
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = "MPSP$showId")
                .body<JsonObject>()
            val contents = page.obj("contents")
            val twoCol = contents?.obj("twoColumnBrowseResultsRenderer")
            val singleCol = contents?.obj("singleColumnBrowseResultsRenderer")
            val tab = (twoCol ?: singleCol)?.arr("tabs")?.firstOrNull()?.let { it as? JsonObject }
            val tabSections = tab?.obj("tabRenderer")?.obj("content")
                ?.obj("sectionListRenderer")?.arr("contents")
            val secondarySections = twoCol?.obj("secondaryContents")
                ?.obj("sectionListRenderer")?.arr("contents")
            val header = headerOf(tabSections) ?: headerOf(secondarySections)
            val title = textOf(header?.obj("title"))
            val subtitle = textOf(header?.obj("subtitle")).ifBlank {
                textOf(header?.obj("straplineTextOne"))
            }
            val thumb = thumbUrlOf(header).orEmpty()

            val episodes = ArrayList<SearchResult>()
            fun collectEpisodes(sections: JsonArray?) {
                sections?.forEach { entry ->
                    val obj = entry as? JsonObject ?: return@forEach
                    obj.obj("musicShelfRenderer")?.let { shelf ->
                        shelf.arr("contents").orEmpty().forEach { c ->
                            val r = (c as? JsonObject)?.obj("musicMultiRowListItemRenderer") ?: return@forEach
                            val videoId = r.obj("onTap")?.obj("watchEndpoint")?.str("videoId")
                                ?: r.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")
                                    ?.obj("content")?.obj("musicPlayButtonRenderer")
                                    ?.obj("playNavigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
                                ?: r.obj("title")?.arr("runs")?.firstOrNull().let { it as? JsonObject }
                                    ?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
                                    ?.removePrefix("MPED")?.takeIf { it.isNotBlank() }
                                ?: return@forEach
                            val epTitle = textOf(r.obj("title")).ifBlank { return@forEach }
                            val epThumb = r.obj("thumbnail")?.obj("musicThumbnailRenderer")
                                ?.obj("thumbnail")?.arr("thumbnails")?.lastOrNull()
                                .let { it as? JsonObject }?.str("url")
                                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                            episodes.add(
                                SearchResult(
                                    videoId = videoId,
                                    title = epTitle,
                                    artist = title.ifBlank { "Podcast" },
                                    thumbnailUrl = epThumb,
                                    isPodcastEpisode = true
                                )
                            )
                        }
                    }
                }
            }
            collectEpisodes(secondarySections)
            if (episodes.isEmpty()) collectEpisodes(tabSections)
            DetailPage(title = title, subtitle = subtitle, thumbnailUrl = thumb, tracks = episodes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DetailPage(title = "")
        }
    }

    /**
     * Renames a playlist inside the signed-in YouTube account.
     *
     * This is a WRITE to the user's real YouTube library, so it is deliberately narrow:
     * playlists only (a "VL…" browse id), and it returns whether YouTube accepted it
     * rather than throwing, so the caller can tell the user the truth.
     */
    suspend fun renameYtPlaylist(browseId: String, newTitle: String): Boolean =
        withContext(Dispatchers.IO) {
            val playlistId = browseId.removePrefix("VL")
            if (playlistId.isBlank() || newTitle.isBlank()) return@withContext false
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                val response = tube.renamePlaylist(
                    YouTubeClient.WEB_REMIX,
                    playlistId,
                    newTitle
                )
                response.status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Deletes a playlist from the signed-in YouTube account. Irreversible from the
     * app's side; YouTube keeps the songs in the library, only the playlist goes.
     * Same narrow contract as renameYtPlaylist: VL... browse id only, Boolean result.
     */
    suspend fun deleteYtPlaylist(browseId: String): Boolean =
        withContext(Dispatchers.IO) {
            val playlistId = browseId.removePrefix("VL")
            if (playlistId.isBlank()) return@withContext false
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                tube.deletePlaylist(YouTubeClient.WEB_REMIX, playlistId)
                    .status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Adds one song to a YouTube playlist owned by the signed-in account.
     */
    suspend fun addSongToYtPlaylist(browseId: String, videoId: String): Boolean =
        withContext(Dispatchers.IO) {
            val playlistId = browseId.removePrefix("VL")
            if (playlistId.isBlank() || videoId.isBlank()) return@withContext false
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                tube.addToPlaylist(YouTubeClient.WEB_REMIX, playlistId, videoId)
                    .status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Removes one song from a YouTube playlist. Needs the row's setVideoId, which
     * only the playlist page carries — pass it through from the loaded track.
     */
    suspend fun removeSongFromYtPlaylist(browseId: String, videoId: String, setVideoId: String): Boolean =
        withContext(Dispatchers.IO) {
            val playlistId = browseId.removePrefix("VL")
            if (playlistId.isBlank() || videoId.isBlank() || setVideoId.isBlank()) return@withContext false
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                tube.removePlaylistSong(YouTubeClient.WEB_REMIX, playlistId, setVideoId, videoId)
                    .status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Creates a playlist in the signed-in YouTube account and returns its raw
     * playlist id (no VL prefix), or null when signed out / rejected / offline.
     * Used to link a freshly created local playlist so later edits mirror.
     */
    suspend fun createYtPlaylist(title: String): String? =
        withContext(Dispatchers.IO) {
            if (title.isBlank()) return@withContext null
            if (!AppSettings.youtubeSync.value) return@withContext null
            try {
                val response = tube.createPlaylist(YouTubeClient.WEB_REMIX, title)
                if (!response.status.isSuccess()) {
                    null
                } else {
                    response.body<CreatePlaylistResponse>().playlistId.takeIf { it.isNotBlank() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    /**
     * Sets or clears this account's like on one video (`like/like` /
     * `like/removelike`). Signed-out calls are the caller's problem: the
     * unsigned tube would 401, so callers gate on hasSapisid() first and
     * keep the local heart regardless of the result.
     */
    suspend fun setVideoLike(videoId: String, liked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext false
            // Account sync is a master switch, not a hint: with it off nothing
            // about this account leaves the device. The local heart is still
            // the truth, so returning false here is not a failure.
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                val snapshot = tube.sessionSnapshot()
                val response = if (liked) {
                    tube.likeVideo(YouTubeClient.WEB_REMIX, videoId, snapshot)
                } else {
                    tube.unlikeVideo(YouTubeClient.WEB_REMIX, videoId, snapshot)
                }
                response.status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Sets or clears this account's dislike on one video. Clearing a dislike
     * goes through removelike, which removes whichever reaction is set.
     */
    suspend fun setVideoDislike(videoId: String, disliked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext false
            // Account sync is a master switch, not a hint: with it off nothing
            // about this account leaves the device. The local heart is still
            // the truth, so returning false here is not a failure.
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                val snapshot = tube.sessionSnapshot()
                val response = if (disliked) {
                    tube.dislikeVideo(YouTubeClient.WEB_REMIX, videoId, snapshot)
                } else {
                    tube.unlikeVideo(YouTubeClient.WEB_REMIX, videoId, snapshot)
                }
                response.status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * The signed-in account's own playlists (library page `FEmusic_liked_playlists`).
     *
     * Rows are `musicResponsiveListItemRenderer` items, but playlist rows cannot
     * go through [mapSearchItem]: that deliberately drops anything that is not an
     * ATV track, and a playlist row has no `videoId` — only a playlist browseId,
     * a song count and cover art. Tapping one opens getDetail on its browseId.
     */
    suspend fun accountPlaylists(): List<YtPlaylistRow> {
        // Failures propagate (no empty-list catch): AccountLibrary treats an
        // empty success as a genuine empty account and caches it, which is
        // how one transient empty page blanked the Playlists tab for the
        // whole 30-minute sync cooldown.
        val rows = libraryPageRows("FEmusic_liked_playlists")
        diag("accountPlaylists: parsed=${rows.size}")
        return rows
    }

    /**
     * Maps any library page's rows (playlists, liked albums, subscriptions)
     * to [YtPlaylistRow]: browse id from the play overlay or the row's own
     * navigation endpoint, title from `title`/flex column 0, subtitle from
     * the last subtitle run or flex column 1. Internal for the parser test.
     */
    internal fun parseLibraryRows(rows: List<JsonObject>): List<YtPlaylistRow> =
        rows.mapNotNull { item ->
            val id = item.obj("overlay")
                ?.obj("musicItemThumbnailOverlayRenderer")?.obj("content")
                ?.obj("musicPlayButtonRenderer")?.obj("playNavigationEndpoint")
                ?.obj("watchPlaylistEndpoint")?.str("playlistId")
                ?: item.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            if (id.isNullOrBlank()) return@mapNotNull null
            // flexRuns returns the runs THEMSELVES, so their text is joined
            // directly. Passing them to runsText() — which wants a container
            // holding a "runs" key — always returned "".
            val flexTitle = flexRuns(item, 0).joinToString("") { it.str("text") ?: "" }
            val title = textOf(item.obj("title")).ifBlank {
                // Two-row grid rows carry a plain string `title`.
                item.str("title")?.takeIf { it.isNotBlank() }
                    // ...and its text can also sit in title.runs[0].
                    ?: (item.obj("title")?.arr("runs")?.firstOrNull() as? JsonObject)?.str("text").orEmpty()
            }.ifBlank { flexTitle }
            if (title.isBlank()) return@mapNotNull null
            // Two-row rows put "N songs" in the LAST subtitle run; shelf rows
            // put it in the second flex column.
            val subRuns = item.obj("subtitle")?.arr("runs")
                ?.mapNotNull { (it as? JsonObject)?.str("text") }.orEmpty()
            YtPlaylistRow(
                browseId = id,
                title = title,
                subtitle = subRuns.lastOrNull()?.takeIf { subRuns.size > 1 }
                    ?: flexRuns(item, 1).joinToString("") { it.str("text") ?: "" },
                thumbnailUrl = thumbUrlOf(item).orEmpty()
            )
        }

    /** Rows of one signed-in library page (`FEmusic_...`); throws on failure
     *  so the sync caller can tell a failed fetch from a genuinely empty page. */
    private suspend fun libraryPageRows(pageBrowseId: String): List<YtPlaylistRow> =
        withContext(Dispatchers.IO) {
            val page = tube.browse(YouTubeClient.WEB_REMIX, browseId = pageBrowseId)
                .body<JsonObject>()
            val tab = (page.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
                ?: page.obj("contents")?.obj("twoColumnBrowseResultsRenderer"))
                ?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
            val sections = tab?.obj("tabRenderer")?.obj("content")
                ?.obj("sectionListRenderer")?.arr("contents")
                ?: throw IllegalStateException("library page $pageBrowseId has no tab/section structure")
            return@withContext parseLibraryRows(libraryItems(sections.filterIsInstance<JsonObject>()))
        }

    /** The account's liked albums (`FEmusic_liked_albums`, Echo's sync source). */
    suspend fun likedAlbums(): List<YtPlaylistRow> = libraryPageRows("FEmusic_liked_albums")

    /** Artists this account subscribes to (`FEmusic_library_corpus_artists`). */
    suspend fun subscriptions(): List<YtPlaylistRow> =
        libraryPageRows("FEmusic_library_corpus_artists")

    /**
     * Subscribes/unsubscribes the account to a channel (`subscription/subscribe`).
     * shortcut: the UC browse id is passed as the channel id — Echo resolves a
     * separate channelId from the artist header; switch to that only if
     * YouTube starts rejecting UC ids here.
     */
    suspend fun setSubscription(channelId: String, subscribe: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (channelId.isBlank()) return@withContext false
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                val response = if (subscribe) {
                    tube.subscribeChannel(YouTubeClient.WEB_REMIX, channelId)
                } else {
                    tube.unsubscribeChannel(YouTubeClient.WEB_REMIX, channelId)
                }
                response.status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /** Likes/unlikes an album in the account (`like/like` on its playlistId). */
    suspend fun setAlbumLiked(playlistId: String, liked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (playlistId.isBlank()) return@withContext false
            if (!AppSettings.youtubeSync.value) return@withContext false
            try {
                val response = if (liked) {
                    tube.likePlaylist(YouTubeClient.WEB_REMIX, playlistId)
                } else {
                    tube.unlikePlaylist(YouTubeClient.WEB_REMIX, playlistId)
                }
                response.status.isSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /**
     * Rows from a library page's section list, whichever renderer holds them.
     *
     * A library page is not always a list: playlists arrive as a two-column
     * `gridRenderer` of `musicTwoRowItemRenderer`, while liked tracks arrive as
     * a `musicShelfRenderer` of `musicResponsiveListItemRenderer`. Reading only
     * `contents` found the shelf and missed the grid outright — which is why the
     * playlists list was always empty. Sections can also sit inside an
     * `itemSectionRenderer`, hence the walk.
     */
    private fun libraryItems(sections: List<JsonObject>): List<JsonObject> {
        val out = ArrayList<JsonObject>()
        fun walk(list: List<JsonObject>) {
            for (s in list) {
                s.obj("musicShelfRenderer")?.arr("contents")?.forEach { c ->
                    (c as? JsonObject)?.obj("musicResponsiveListItemRenderer")?.let { out.add(it) }
                }
                s.obj("musicPlaylistShelfRenderer")?.arr("contents")?.forEach { c ->
                    (c as? JsonObject)?.obj("musicResponsiveListItemRenderer")?.let { out.add(it) }
                }
                s.obj("gridRenderer")?.arr("items")?.forEach { i ->
                    (i as? JsonObject)?.obj("musicTwoRowItemRenderer")?.let { out.add(it) }
                }
                // Library pages increasingly render their grids as carousel
                // shelves of two-row cards; without this branch they parse to
                // zero rows even though the account has playlists.
                s.obj("musicCarouselShelfRenderer")?.arr("contents")?.forEach { c ->
                    val obj = c as? JsonObject ?: return@forEach
                    obj.obj("musicTwoRowItemRenderer")?.let { out.add(it) }
                        ?: obj.obj("musicResponsiveListItemRenderer")?.let { out.add(it) }
                }
                s.obj("itemSectionRenderer")?.arr("contents")
                    ?.filterIsInstance<JsonObject>()
                    ?.let { walk(it) }
            }
        }
        walk(sections)
        return out
    }

    /** Chips live in the section list header, not in the tab content. */
    private fun chipsOf(page: JsonObject): List<HomeChip> {
        val chips = page.obj("contents")
            ?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
            ?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")?.obj("header")
            ?.obj("chipCloudRenderer")?.arr("chips") ?: return emptyList()

        return chips.mapNotNull { entry ->
            val chip = (entry as? JsonObject)?.obj("chipCloudChipRenderer") ?: return@mapNotNull null
            val label = runsText(chip.obj("text"))
            val params = chip.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("params")
            // Podcasts and Uploaded are not music — Echo hides them too
            if (label.isBlank() || params.isNullOrBlank() || label in ignoredChips) null
            else HomeChip(label, params)
        }
    }

    /** Section entries for either a home page or a continuation page. */
    private fun sectionEntriesOf(page: JsonObject): JsonArray? {
        page.obj("contents")
            ?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
            ?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")?.arr("contents")?.let { return it }
        page.obj("continuationContents")
            ?.obj("sectionListContinuation")?.arr("contents")?.let { return it }
        page.obj("sectionListRenderer")?.arr("contents")?.let { return it }
        return null
    }

    private fun continuationOf(page: JsonObject): String? {
        val homeSlr = page.obj("contents")
            ?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull().let { it as? JsonObject }
            ?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")
        homeSlr?.let { continuationToken(it)?.let { t -> return t } }
        page.obj("continuationContents")
            ?.obj("sectionListContinuation")?.let { continuationToken(it)?.let { t -> return t } }
        page.obj("sectionListRenderer")?.let { continuationToken(it)?.let { t -> return t } }
        return null
    }

    private fun sectionsOf(page: JsonObject): List<HomeSection> {
        val contents = sectionEntriesOf(page) ?: return emptyList()

        val out = ArrayList<HomeSection>()
        for (entry in contents) {
            val shelf = entry as? JsonObject ?: continue
            shelf.obj("musicCarouselShelfRenderer")?.let { carousel ->
                val title = runsText(
                    carousel.obj("header")
                        ?.obj("musicCarouselShelfBasicHeaderRenderer")
                        ?.obj("title")
                )
                val cards = carousel.arr("contents").orEmpty().mapNotNull { card ->
                    val obj = card as? JsonObject ?: return@mapNotNull null
                    // Songs reuse the search mapper; albums/playlists/artists are two-row cards;
                    // podcast carousels carry multi-row episode rows.
                    obj.obj("musicResponsiveListItemRenderer")?.let { mapSearchItem(it) }
                        ?.let {
                            HomeCard(
                                it.title, it.artist, it.thumbnailUrl,
                                videoId = it.videoId, browseId = it.browseId, pageType = it.pageType,
                                isPodcastEpisode = it.isPodcastEpisode,
                                isVideoSong = it.isVideoSong
                            )
                        }
                        ?: obj.obj("musicTwoRowItemRenderer")?.let { mapTwoRow(it) }
                        ?: obj.obj("musicMultiRowListItemRenderer")?.let { mapMultiRow(it) }
                }
                if (title.isNotBlank() && cards.isNotEmpty()) out.add(HomeSection(title, cards))
            }
            shelf.obj("musicShelfRenderer")?.let { shelfRenderer ->
                val title = runsText(shelfRenderer.obj("header")?.obj("musicShelfBasicHeaderRenderer")?.obj("title"))
                    .ifBlank { runsText(shelfRenderer.obj("title")) }
                val cards = shelfRenderer.arr("contents").orEmpty().mapNotNull { row ->
                    val obj = row as? JsonObject ?: return@mapNotNull null
                    obj.obj("musicResponsiveListItemRenderer")?.let { mapSearchItem(it) }
                        ?.let {
                            HomeCard(
                                it.title, it.artist, it.thumbnailUrl,
                                videoId = it.videoId, browseId = it.browseId, pageType = it.pageType,
                                isPodcastEpisode = it.isPodcastEpisode,
                                isVideoSong = it.isVideoSong
                            )
                        }
                        ?: obj.obj("musicMultiRowListItemRenderer")?.let { mapMultiRow(it) }
                }
                if (cards.isNotEmpty()) out.add(HomeSection(title.ifBlank { "Charts" }, cards))
            }
        }
        return out
    }

    /** A podcast / multi-row episode card (musicMultiRowListItemRenderer). */
    private fun mapMultiRow(item: JsonObject): HomeCard? {
        val title = runsText(item.obj("title")).ifBlank { return null }
        val subtitle = runsText(item.obj("secondTitle")).ifBlank { runsText(item.obj("subtitle")) }
        val videoId = item.obj("onTap")?.obj("watchEndpoint")?.str("videoId")
            ?: item.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")
                ?.obj("content")?.obj("musicPlayButtonRenderer")
                ?.obj("playNavigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: ""
        val watchType = item.obj("onTap")?.obj("watchEndpoint")
            ?.obj("watchEndpointMusicSupportedConfigs")
            ?.obj("watchEndpointMusicConfig")?.str("musicVideoType")
        val isPodcast = watchType == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE" ||
            item.obj("subtitle")?.let { runsText(it).contains("views") } == true
        val thumb = item.obj("thumbnail")?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")?.arr("thumbnails")?.lastOrNull() as? JsonObject
        return HomeCard(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumb?.str("url").orEmpty(),
            videoId = videoId,
            isPodcastEpisode = isPodcast,
            isVideoSong = watchType != null && watchType != "MUSIC_VIDEO_TYPE_ATV"
        )
    }

    /** Album / playlist / artist card: no videoId, so it opens a page instead of playing. */
    private fun mapTwoRow(item: JsonObject): HomeCard? {
        val title = runsText(item.obj("title")).ifBlank { return null }
        val subtitle = runsText(item.obj("subtitle"))
        val thumb = item.obj("thumbnailRenderer")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.lastOrNull() as? JsonObject
        val endpoint = item.obj("navigationEndpoint")
        val browseEndpoint = endpoint?.obj("browseEndpoint")
        // Two-row cards can be videos too (watchEndpoint + musicVideoType),
        // which is how podcast/video shows landed in the song hero.
        val watchType = endpoint?.obj("watchEndpoint")
            ?.obj("watchEndpointMusicSupportedConfigs")
            ?.obj("watchEndpointMusicConfig")?.str("musicVideoType")
        return HomeCard(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumb?.str("url").orEmpty(),
            videoId = endpoint?.obj("watchEndpoint")?.str("videoId").orEmpty(),
            browseId = browseEndpoint?.str("browseId").orEmpty(),
            params = browseEndpoint?.str("params").orEmpty(),
            pageType = browseEndpoint?.obj("browseEndpointContextSupportedConfigs")
                ?.obj("browseEndpointContextMusicConfig")?.str("pageType").orEmpty(),
            isPodcastEpisode = watchType == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE",
            isVideoSong = watchType != null && watchType != "MUSIC_VIDEO_TYPE_ATV"
        )
    }

    /**
     * Two-row card as a search result. videoId is deliberately dropped: two-row
     * renderers are album/playlist/artist cards, and a stray videoId would file
     * them under Songs.
     */
    private fun HomeCard.toSearchResult() = SearchResult(
        "", title, subtitle, thumbnailUrl, browseId = browseId, pageType = pageType,
        artistBrowseId = if (pageType.contains("ARTIST")) browseId else "",
        albumBrowseId = if (pageType.contains("ALBUM")) browseId else ""
    )

    /**
     * Dedup key for search results. Songs dedup by videoId; browse rows
     * (playlists/albums/artists) carry no videoId, so keying on it alone
     * collapsed every one of them into a single survivor.
     */
    private fun distinctKey(r: SearchResult): String =
        r.videoId.ifBlank { r.browseId + r.playlistId + r.title }

    private val ignoredChips = setOf("Podcasts", "Uploaded")

    private data class CachedStreamUrl(
        val url: String,
        val headers: Map<String, String>,
        val expiresAtMs: Long
    )

    companion object {

        /** Prefs for the enabled player-config repository; set from
         *  JukeboxApplication.onCreate via [initPlayerConfig]. */
        @Volatile
        private var configPrefs: SharedPreferences? = null

        @Volatile
        private var appContextRef: Context? = null

        fun initPlayerConfig(context: Context) {
            appContextRef = context.applicationContext
            configPrefs = context.applicationContext
                .getSharedPreferences("innertubex_player_config", Context.MODE_PRIVATE)
        }

        // Session tube: cookie/visitorData from the stored login (Echo architecture).
        // innertubex signs SAPISIDHASH itself. The app restarts on login/logout,
        // so this shared instance always matches the stored session.
        private val httpClient by lazy { YtSession.httpClient() }

        private val tube by lazy { YtSession.tubeOn(httpClient) }

        private var remoteConfigStore: RemotePlayerConfigStore? = null

        private val extractorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        // Echo passes its logger into every innertubex component; without it the
        // extractor fails silently in logcat and a broken resolve is undiagnosable.
        private val itxLogger = InnerTubeLogger { event ->
            Log.w("ITX", "${event.tag}: ${event.message} ${event.details}")
            // Per-client status/reason is what distinguishes a YouTube-side
            // UNPLAYABLE from a stale cipher config — mirror it (minus any
            // token/cookie details) into the persistent diagnostics file.
            if (event.level != InnerTubeLogLevel.DEBUG) {
                val details = event.details.entries
                    .filter { (k, _) ->
                        !k.contains("token", ignoreCase = true) &&
                            !k.contains("cookie", ignoreCase = true)
                    }
                    .joinToString(prefix = " [", postfix = "]") { (k, v) ->
                        "$k=${v.toString().take(120)}"
                    }
                PlaybackDiagnostics.log("ITX ${event.level} ${event.tag}: ${event.message}$details")
            }
        }

        // BotGuard PoTokens for WEB_REMIX (Echo's provider): minted in a hidden
        // WebView on demand, cached session token inside the generator.
        private val poTokenGenerator by lazy { appContextRef?.let { PoTokenGenerator(it) } }
        private val tokenProvider = object : TokenProvider {
            override val capabilities = TokenProviderCapabilities(
                providers = setOf(PoTokenProviderKind.WEB_BOTGUARD),
                usesWebView = true
            )

            override suspend fun getPoToken(
                videoId: String,
                visitorData: String,
                cookie: String?
            ): PoTokenResult? {
                // A PoToken failure must degrade to "no token" (the nopo
                // clients still mint), never abort the whole extract:
                // getWebClientPoToken rethrows PoTokenException, which used
                // to kill every resolve in the process after one bad mint.
                val minted = try {
                    poTokenGenerator?.getWebClientPoToken(videoId, visitorData)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    PlaybackDiagnostics.log(
                        "potoken failed video=$videoId err=${e.javaClass.simpleName}: ${e.message}"
                    )
                    null
                } ?: run {
                    PlaybackDiagnostics.log("potoken null video=$videoId")
                    return null
                }
                return PoTokenResult(
                    playerRequestToken = minted.playerRequestPoToken,
                    streamingDataToken = minted.streamingDataPoToken,
                    visitorData = visitorData
                )
            }
        }

        private val configStore: RemotePlayerConfigStore by lazy {
            RemotePlayerConfigStore(httpClient, playerConfigRepository, itxLogger)
        }

        private val cipher: YouTubeCipherService by lazy {
            YouTubeCipherService(httpClient, configStore, itxLogger)
        }

        private val extractor: InnerTubeExtractor by lazy {
            // Echo's InnerTubeXResolver configuration: an ENABLED, prefs-backed
            // player-config repository fed by the ZemerTeam cipher config, so
            // n-parameter solving uses current player transforms instead of
            // stale hardcoded ones (the disabled repo was the "No playable
            // stream found" failure on challenged tracks).
            remoteConfigStore = configStore
            // Echo refreshes the cipher config after a media URL is refused; the
            // refresh is rate-limited inside innertubex, so hooking it here is safe.
            cipherRefresher = {
                extractorScope.launch {
                    runCatching { cipher.refreshAfterStreamRejection() }
                        .onSuccess {
                            Log.d("JukeboxRepo", "cipher refresh after refusal=$it")
                            PlaybackDiagnostics.log("cipher refresh result=$it")
                        }
                        .onFailure {
                            Log.w("JukeboxRepo", "cipher refresh failed", it)
                            PlaybackDiagnostics.log("cipher refresh FAILED err=${it.message}")
                        }
                }
            }
            val created = InnerTubeExtractor(
                YtConfigParserImpl(httpClient, tube, configStore, itxLogger),
                cipher,
                tube,
                tokenProvider = tokenProvider,
                logger = itxLogger,
            )
            // Pay cold costs off the play path (Echo prewarms after ~2s).
            extractorScope.launch {
                delay(2_000)
                runCatching { created.prewarm() }
            }
            created
        }

        /** Builds the lazy session components and starts their warm-up off main. */
        fun prewarm() {
            extractorScope.launch {
                runCatching { extractor }
                    .onFailure { Log.w("JukeboxRepo", "extractor warm-up failed", it) }
                // Pay the BotGuard WebView cold cost now, not inside the
                // first play tap: initialize() was defined for exactly this
                // and never called, so every cold process minted its first
                // PoToken on the play path (8s timeout budget included).
                runCatching { poTokenGenerator?.initialize() }
                    .onFailure { Log.w("JukeboxRepo", "potoken warm-up failed", it) }
                // A missing visitorData draws bot-classed player responses;
                // fetch a fresh one off the play path (Echo refreshes too).
                if (YtCookieStore.visitorData.isNullOrBlank()) {
                    runCatching { YtCookieStore.refreshVisitorData() }
                        .onFailure { Log.w("JukeboxRepo", "visitorData refresh failed", it) }
                }
            }
        }

        /** Echo's repository: enabled once prefs exist, config fetched from
         *  the ZemerTeam cipher repo and cached with etag/timestamp. */
        private val playerConfigRepository = object : PlayerConfigRepository {
            override val enabled: Boolean
                get() = configPrefs != null

            override val sourceUrl: String = PLAYER_CONFIG_URL
            override val defaultSourceUrl: String = PLAYER_CONFIG_URL

            override var cachedJson: String
                get() = configPrefs?.getString("json", "").orEmpty()
                set(value) {
                    configPrefs?.edit()?.putString("json", value)?.apply()
                }

            override var cachedAtMs: Long
                get() = configPrefs?.getLong("cached_at_ms", 0L) ?: 0L
                set(value) {
                    configPrefs?.edit()?.putLong("cached_at_ms", value)?.apply()
                }

            override var cachedSourceUrl: String
                get() = configPrefs?.getString("source_url", "").orEmpty()
                set(value) {
                    configPrefs?.edit()?.putString("source_url", value)?.apply()
                }

            override var cachedEtag: String
                get() = configPrefs?.getString("etag", "").orEmpty()
                set(value) {
                    configPrefs?.edit()?.putString("etag", value)?.apply()
                }
        }

        private const val PLAYER_CONFIG_URL =
            "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json"
        /** 3 hours. InnerTube audio URLs are typically valid ~6h; refresh early. */
        private const val STREAM_URL_TTL_MS = 3L * 60 * 60 * 1000

        /** Re-resolve this long before the URL's own expire= timestamp. */
        private const val EXPIRY_MARGIN_MS = 60_000L

        /**
         * Shared across every SearchRepository instance, because the player and
         * the downloader each construct their own. Two separate caches would
         * hand out different URLs for the same video and break cache lookup.
         *
         * Keyed by quality AND videoId: streaming at High while downloading at
         * Low is now a supported combination, and one entry per video would let
         * whichever caller ran second silently overwrite the other's rendition.
         */
        private data class MintedStream(val videoId: String, val profileId: String)

        /** URLs this process minted, so a refused fetch can be traced to its
         *  video/client (Echo's InnerTubeXResolver.minted). */
        private val mintedStreams = ConcurrentHashMap<String, MintedStream>()

        /** Per-track client exclusions after a googlevideo refusal, 10 min (Echo). */
        private val excludedByVideo = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()

        @Volatile
        private var cipherRefresher: (() -> Unit)? = null

        private const val STREAM_EXCLUDE_MS = 10 * 60 * 1000L
        private const val MAX_MINTED_STREAMS = 128

        private fun excludedProfilesFor(videoId: String): Set<String> {
            val entries = excludedByVideo[videoId] ?: return emptySet()
            val now = SystemClock.elapsedRealtime()
            entries.entries.removeAll { it.value <= now }
            return entries.keys.toSet()
        }

        private fun excludeProfile(videoId: String, profileId: String) {
            Log.w("JukeboxRepo", "stream client $profileId excluded for $videoId (10m)")
            PlaybackDiagnostics.log("client excluded video=$videoId profile=$profileId")
            excludedByVideo.getOrPut(videoId) { ConcurrentHashMap() }[profileId] =
                SystemClock.elapsedRealtime() + STREAM_EXCLUDE_MS
        }

        private fun rememberMinted(url: String, videoId: String, profileId: String) {
            if (mintedStreams.size >= MAX_MINTED_STREAMS) mintedStreams.clear()
            mintedStreams[url] = MintedStream(videoId, profileId)
        }

        /**
         * googlevideo refused [url] mid-fetch (Echo's InnerTubeXResolver.onRefused):
         * exclude the client that minted it for this track, drop cached copies of
         * the URL so the next resolve mints a fresh one, and refresh the remote
         * cipher config.
         */
        fun onStreamRefused(url: String, videoIdHint: String? = null): String? {
            var refused = mintedStreams.remove(url)
            if (refused == null && !videoIdHint.isNullOrBlank()) {
                // The hint can be a stale URL from the loader retrying after a fresh
                // URL was minted for the same video: only attribute it when the
                // refused URL names the same client family as the minted profile.
                val refusedClient = Uri.parse(url).getQueryParameter("c")
                val match = mintedStreams.entries.firstOrNull {
                    it.value.videoId == videoIdHint &&
                        (refusedClient == null || it.value.profileId.startsWith(refusedClient))
                }
                if (match != null) {
                    mintedStreams.remove(match.key)
                    refused = match.value
                }
            }
            if (refused == null) return null
            excludeProfile(refused.videoId, refused.profileId)
            streamUrlCache.entries
                .filter { it.value.url == url }
                .forEach { streamUrlCache.remove(it.key) }
            // Headers stay keyed by this URL: the player can retry the same URL
            // while a fresh one is being resolved, and dropping them turns that
            // retry into a header-mismatch 403.
            cipherRefresher?.invoke()
            return refused.videoId
        }

        private val streamUrlCache = ConcurrentHashMap<String, CachedStreamUrl>()

        /**
         * Headers the winning client minted alongside a stream URL, keyed by the
         * resolved URL itself.
         *
         * URL-keyed, not videoId-keyed, for the same reason the URL cache is
         * quality-keyed: two renditions of one video are minted by different
         * clients, and googlevideo 403s a request whose headers do not match the
         * client baked into the URL (its `c=` param).
         */
        private val headersByUrl = ConcurrentHashMap<String, Map<String, String>>()

        private fun cacheKey(videoId: String, quality: AudioQuality) = "${quality.name}|$videoId"

        /** Headers for a resolved URL, or empty when it was not minted by us. */
        fun headersForUri(uri: String): Map<String, String> =
            headersByUrl[uri] ?: fallbackMediaHeaders(uri)

        /**
         * Echo's PlayerClient.forStreamUrl fallback: when minted headers are
         * gone (process restart), dress the fetch as the client named in the
         * URL's `c=`/`cver=` params — googlevideo compares request headers
         * against the minting client. googlevideo URLs only; anything else
         * (addon/CDN) gets no invented headers.
         */
        private fun fallbackMediaHeaders(url: String): Map<String, String> {
            if (!url.contains("googlevideo.com")) return emptyMap()
            val name = runCatching { Uri.parse(url).getQueryParameter("c") }
                .getOrNull()?.uppercase()
            val version = runCatching { Uri.parse(url).getQueryParameter("cver") }.getOrNull()
            val webUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
            val iosUa = "com.google.ios.youtube/21.26.4 " +
                "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            val (ua, origin) = when {
                name?.startsWith("IOS") == true ->
                    if (version == "21.29.1") {
                        "com.google.ios.youtube/21.29.1 " +
                            "(iPhone16,2; U; CPU iOS 18_5 like Mac OS X;)" to null
                    } else iosUa to null
                name == "ANDROID_VR" ->
                    if (version == "1.43.32") {
                        "com.google.android.apps.youtube.vr.oculus/1.43.32 " +
                            "(Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)" to null
                    } else {
                        "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
                            "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip" to null
                    }
                name == "ANDROID_MUSIC" ->
                    "com.google.android.apps.youtube.music/8.39.42 " +
                        "(Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip" to null
                name?.startsWith("ANDROID") == true ->
                    "com.google.android.youtube/21.26.364 " +
                        "(Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002; Cronet/132.0.6834.79) gzip" to null
                name?.startsWith("TVHTML5") == true ->
                    "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 " +
                        "(KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15" to
                        "https://www.youtube.com"
                name == "WEB_REMIX" -> webUa to "https://music.youtube.com"
                name?.startsWith("WEB") == true || name == "MWEB" ->
                    webUa to "https://www.youtube.com"
                name == "VISIONOS" ->
                    "com.google.ios.youtube/1.02 (Macintosh; Intel Mac OS X 10_15_4) " +
                        "AppleWebKit/605.1.15 (KHTML, like Gecko)" to null
                else -> iosUa to null
            }
            return buildMap {
                put("User-Agent", ua)
                origin?.let {
                    put("Origin", it)
                    put("Referer", "$it/")
                }
            }
        }

        /**
         * Headers for a videoId regardless of rendition. Kept for callers that
         * only know the id; playback pairs headers by URL (see [headersForUri]).
         */
        fun headersFor(cacheKey: String): Map<String, String> =
            streamUrlCache.entries
                .firstOrNull { it.key.endsWith("|$cacheKey") }
                ?.value?.headers.orEmpty()

        /**
         * Drops the cached URL for a video so the next resolve mints a fresh one
         * — Echo's expired-url eviction on playback errors. All renditions go,
         * since the failure is the video's, not the quality's.
         *
         * The minted headers stay: they are keyed by the URL itself, and the
         * URL that is playing right now may still be requested by the data
         * source for buffered ranges. Dropping them would 403 that song.
         */
        fun invalidateStream(videoId: String) {
            streamUrlCache.keys
                .filter { it.endsWith("|$videoId") }
                .forEach { streamUrlCache.remove(it) }
        }

        /**
         * Quality changed: every memoised URL is now the wrong rendition.
         *
         * Headers are deliberately NOT cleared for the same reason as above —
         * the song in the middle of playing keeps its old URL until it finishes.
         */
        fun invalidateAllStreams() {
            streamUrlCache.clear()
        }
    }

    /**
     * The playable URL for a videoId, memoised until shortly before it expires.
     *
     * This cache is load-bearing for offline playback, not just a speed-up.
     * A Media3 CacheDataSource keys its cache on the resolved URL, so the
     * player and the downloader must independently arrive at the SAME string or
     * the playback lookup misses the download entirely and silently re-streams.
     * InnerTube returns a stable baseUrl for a given video within that URL's
     * validity window, so a short shared TTL is what keeps the two in step.
     * Re-resolving on every call would also burn a player request per tick.
     */
    suspend fun getAudioStreamUrl(
        videoId: String,
        quality: AudioQuality? = null
    ): String? = withContext(Dispatchers.IO) {
        // Null keeps the historical High behaviour for callers that never picked
        // a quality; the player and the downloader always pass one.
        val chosen = quality ?: AudioQuality.HIGH
        val key = cacheKey(videoId, chosen)
        streamUrlCache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
            ?.let { return@withContext it.url }
        var resolved: String? = null
        val excludedProfiles = excludedProfilesFor(videoId).toMutableSet()
        // Echo parity: sync the session onto the extractor tube per resolve
        // (it may have been refreshed since the tube was built), and fetch a
        // fresh visitorData when there is none — a missing/stale visitor id
        // draws UNPLAYABLE from every client.
        if (YtCookieStore.visitorData.isNullOrBlank()) {
            runCatching { YtCookieStore.refreshVisitorData() }
        }
        tube.cookie = YtCookieStore.cookie.takeIf { it.isNotEmpty() }
        tube.visitorData = YtCookieStore.visitorData
        PlaybackDiagnostics.log(
            "resolve start video=$videoId quality=$chosen excluded=$excludedProfiles " +
                "vd=${YtCookieStore.visitorData?.length ?: -1} " +
                "sapisid=${YtCookieStore.hasSapisid()}"
        )
        // Echo resolves ONCE per play: the extractor walks its client
        // catalog internally, exclusions carry refused clients (10 min), and
        // the player-level resolve-on-error (PlayerViewModel, max 3 with
        // exponential delay) handles a failed resolve. Repeated extracts
        // here only hammer YouTube and deepen throttle windows.
        repeat(1) { attempt ->
            if (resolved != null) return@repeat
            try {
                val stream = extractor.extract(
                    videoId = videoId,
                    // InnerTubeX defaults allow Hls and Sabr. Both come back through
                    // `audioUrl` as something ExoPlayer cannot open here — an .m3u8
                    // manifest (no HLS module on the classpath) or the placeholder
                    // "sabr://<videoId>" — and the player went silently to 0:00.
                    // Disabling both makes the client fallback return a direct
                    // progressive googlevideo URL or fail loudly. Echo ships this
                    // exact configuration.
                    hints = ContentHints()
                        .withStreamCapabilities(
                            allowHls = false,
                            allowSabr = false,
                            allowBoundedRange = true
                        ),
                    excludedClients = excludedProfiles,
                    audioQuality = chosen,
                    clientPlaybackNonce = generateClientPlaybackNonce(),
                )
                // Belt and braces: anything that is not a direct http(s) URL would
                // die inside the player as another silent 0:00 — fail here instead.
                val url = stream?.audioUrl?.takeIf { it.startsWith("http") }
                // Echo's guard: a SABR bootstrap is not a playable direct URL
                // for this engine — reject the mint (and client) outright.
                if (stream != null && stream.sabrBootstrap != null) {
                    excludedProfiles += stream.profileId
                    excludeProfile(videoId, stream.profileId)
                    PlaybackDiagnostics.log(
                        "sabr rejected video=$videoId client=${stream.clientName} " +
                            "profile=${stream.profileId}"
                    )
                } else if (stream != null && url == null) {
                    excludedProfiles += stream.profileId
                    excludeProfile(videoId, stream.profileId)
                    Log.w(
                        "SearchRepository",
                        "non-progressive stream for $videoId (client=${stream.clientName}) attempt=$attempt"
                    )
                } else if (url != null) {
                    // No mint-time probe: Echo's validateStatus is dead code
                    // on its playback path (InnerTubeXResolver never probes;
                    // catalog ordering + bounded-range carry whole-file
                    // clients, and refusals are handled mid-playback via
                    // onStreamRefused instead of burning clients at mint).
                    // The extractor reports the URL's real lifetime; the old
                    // fixed 3h assumption outlived some URLs, which then 403'd.
                    val expiresAtMs =
                        (stream.expiresAt?.toEpochMilliseconds()
                            ?: System.currentTimeMillis() + STREAM_URL_TTL_MS) - EXPIRY_MARGIN_MS
                    streamUrlCache[key] = CachedStreamUrl(
                        url = url,
                        headers = stream.headers,
                        expiresAtMs = expiresAtMs
                    )
                    headersByUrl[url] = stream.headers
                    rememberMinted(url, videoId, stream.profileId)
                    PlaybackDiagnostics.log(
                        "mint ok video=$videoId client=${stream.clientName} " +
                            "profile=${stream.profileId} attempt=$attempt"
                    )
                    resolved = url
                } else {
                    PlaybackDiagnostics.log(
                        "extract null video=$videoId attempt=$attempt (all clients refused/unavailable)"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Swallowing to null is fine (callers decide), but silently doing it
                // made download failures undiagnosable — log the real reason.
                Log.w("SearchRepository", "getAudioStreamUrl failed for $videoId (attempt=$attempt)", e)
                PlaybackDiagnostics.log(
                    "extract failed video=$videoId attempt=$attempt " +
                        "err=${e.javaClass.simpleName}: ${e.message}"
                )
            }
        }
        if (resolved == null) {
            // Whole resolve failed (cold process, stale cipher config, dead
            // catalog): refresh the remote cipher config so the caller's
            // retry mints against current player transforms instead of
            // failing identically (Echo forceRefreshForVideo equivalent).
            PlaybackDiagnostics.log("resolve FAILED video=$videoId -> cipher refresh + visitor rotate")
            cipherRefresher?.invoke()
            // Echo's BotDetectionMitigator design: a whole-resolve failure
            // rotates the guest visitorData once, so the player-level retry
            // mints under a fresh identity instead of the flagged one.
            runCatching { YtCookieStore.refreshVisitorData() }
                .onSuccess { PlaybackDiagnostics.log("visitor rotated: chars=${it?.length ?: -1}") }
                .onFailure { PlaybackDiagnostics.log("visitor rotate failed: ${it.message}") }
        }
        resolved
    }

    /** Headers captured when [getAudioStreamUrl] minted [url]; empty if none. */
    fun streamHeadersFor(url: String): Map<String, String> = headersByUrl[url].orEmpty()

    suspend fun getRelatedSongs(videoId: String): List<SearchResult> = withContext(Dispatchers.IO) {
        try {
            val plain = tube.next(YouTubeClient.WEB_REMIX, videoId = videoId).body<NextResponse>()
            val response = try {
                val withPlaylist = tube.next(
                    YouTubeClient.WEB_REMIX,
                    videoId = videoId,
                    playlistId = "RDAMVM$videoId",
                ).body<NextResponse>()
                if ((queuePanel(withPlaylist)?.size ?: 0) > 2) withPlaylist else plain
            } catch (_: Exception) {
                plain
            }
            val panel = queuePanel(response) ?: return@withContext emptyList()
            val out = ArrayList<SearchResult>(15)
            for (entry in panel) {
                val r = (entry as? JsonObject)?.obj("playlistPanelVideoRenderer") ?: continue
                val id = r.str("videoId")
                if (id.isNullOrBlank() || id == videoId) continue
                // Echo's filterExplicit: skip songs with an EXPLICIT_BADGE
                val isExplicit = r.arr("badges")?.any { badge ->
                    (badge as? JsonObject)?.obj("musicInlineBadgeRenderer")
                        ?.obj("icon")?.str("iconType") == "EXPLICIT_BADGE"
                } ?: false
                // Echo's filterVideoSongs: skip non-audio tracks (UGC/OMV videos)
                val musicVideoType = r.str("musicVideoType")
                val isVideoSong = musicVideoType != null && musicVideoType != "MUSIC_VIDEO_TYPE_ATV"
                if (isExplicit || isVideoSong) continue
                val title = textOf(r.obj("title")).ifBlank { continue }
                val artist = cleanArtist(textOf(r.obj("longBylineText")))
                val thumb = r.obj("thumbnail")
                    ?.arr("thumbnails")
                    ?.lastOrNull()
                    .let { it as? JsonObject }
                    ?.str("url")
                    ?.takeIf { it.isNotBlank() }
                    ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                out.add(SearchResult(id, title, artist, thumb))
                if (out.size >= 15) break
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }
}

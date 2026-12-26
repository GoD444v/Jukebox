package jukebox.music.data

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Animated canvas for the player, ported from Echo Music's canvas providers
 * (GPL-3.0, © Chartreux Westia / Echo Music contributors): a real looping
 * clip per song from Apple Music motion artwork or Tidal video covers,
 * validated by artist, cached in memory and on disk. Transport here is
 * HttpURLConnection instead of Echo's Ktor client; the search/scoring
 * logic is Echo's.
 */

@Serializable
data class CanvasArtwork(
    val name: String? = null,
    val artist: String? = null,
    @SerialName("albumId") val albumId: String? = null,
    val albumName: String? = null,
    val static: String? = null,
    val animated: String? = null,
    val videoUrl: String? = null,
    val clipStartMs: Long? = null,
    val clipEndMs: Long? = null
) {
    val preferredAnimationUrl: String?
        get() = animated ?: videoUrl

    val isYouTubeSnippet: Boolean
        get() =
            clipStartMs != null ||
                clipEndMs != null ||
                (videoUrl?.contains("googlevideo.com", ignoreCase = true) == true) ||
                (videoUrl?.contains("youtube.com", ignoreCase = true) == true) ||
                (animated?.contains("googlevideo.com", ignoreCase = true) == true) ||
                (animated?.contains("youtube.com", ignoreCase = true) == true)
}

private val canvasJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
}

private const val CANVAS_TAG = "JukeboxCanvas"

/** GET with identity encoding (no gzip to decode), body as text. Null on transport failure. */
private fun canvasHttpGet(url: String, headers: Map<String, String> = emptyMap()): Pair<Int, String>? =
    runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Accept-Encoding", "identity")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        code to body
    }.getOrNull()

private fun canvasQuery(params: List<Pair<String, String>>): String =
    params.joinToString("&") { (k, v) ->
        "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
    }

/** Echo's AppleMusicTokenProvider: scrape the web-player JWT from Apple's JS bundle. */
private object AppleMusicTokenProvider {
    private var cachedToken: String? = null
    private var tokenExpiry: Long = 0L
    private val mutex = Mutex()

    // Public web-player JWT (Echo ships the same fallback).
    private const val FALLBACK_TOKEN =
        "eyJ0eXAiOiJKV1QiLCJhbGciOiJFUzI1NiIsImtpZCI6IldlYlBsYXlLaWQifQ.eyJpc3MiOiJBTVBXZWJQbGF5IiwiaWF0IjoxNzkzOTAwNzA4LCJleHAiOjE3OTk5NDg3MDgsInJvb3RfaHR0cHNfb3JpZ2luIjpbImFwcGxlLmNvbSJdfQ.7L-PYJHjO8PpFdhKS-OSkf_snyFvg5cq-JDERUs_N_UcUX9Vk0kf1WLatgDeEvhB_Arg1b5Tl-99G1v6hUwH0A"

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    suspend fun clearToken() {
        mutex.withLock {
            cachedToken = null
            tokenExpiry = 0L
        }
    }

    suspend fun getToken(): String = mutex.withLock {
        val now = System.currentTimeMillis()
        if (cachedToken != null && tokenExpiry > now + 300_000L) {
            return@withLock cachedToken!!
        }
        try {
            val token = fetchLiveToken()
            if (!token.isNullOrBlank()) {
                cachedToken = token
                return@withLock token
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Fall back to known good token
        }
        cachedToken = FALLBACK_TOKEN
        tokenExpiry = now + 86_400_000L
        FALLBACK_TOKEN
    }

    private fun fetchLiveToken(): String? {
        val candidateUrls = listOf("https://music.apple.com/us/browse", "https://beta.music.apple.com")
        val bundleRegex = Regex("""/assets/index[^"'\s]*\.js""")
        for (pageUrl in candidateUrls) {
            try {
                val (_, htmlBody) = canvasHttpGet(
                    pageUrl,
                    mapOf("User-Agent" to USER_AGENT, "Accept" to "text/html")
                ) ?: continue
                val bundleMatch = bundleRegex.find(htmlBody)?.value ?: continue
                val jsUrl =
                    if (bundleMatch.startsWith("http")) bundleMatch else "https://music.apple.com$bundleMatch"
                val (_, jsBody) = canvasHttpGet(jsUrl, mapOf("User-Agent" to USER_AGENT)) ?: continue
                val tokenRegex = Regex("""eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
                val now = System.currentTimeMillis()
                val validToken = tokenRegex.findAll(jsBody).mapNotNull { match ->
                    val candidate = match.value
                    runCatching {
                        val parts = candidate.split('.')
                        if (parts.size != 3) return@runCatching null
                        val payloadJson = String(Base64.getUrlDecoder().decode(parts[1]))
                        val obj = canvasJson.parseToJsonElement(payloadJson).jsonObject
                        val iss = obj["iss"]?.jsonPrimitive?.content
                        val exp = obj["exp"]?.jsonPrimitive?.content?.toLongOrNull()?.times(1000L) ?: 0L
                        if (iss == "AMPWebPlay" && exp > now + 300_000L) candidate to exp else null
                    }.getOrNull()
                }.maxByOrNull { it.second }
                if (validToken != null) {
                    tokenExpiry = validToken.second
                    return validToken.first
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                continue
            }
        }
        return null
    }
}

/**
 * Echo's AppleMusicCanvasProvider (album motion artwork via editorialVideo),
 * transport swapped to HttpURLConnection. Scoring/blacklist logic is Echo's.
 */
private object AppleMusicCanvasProvider {
    private const val AMP_BASE_URL = "https://amp-api.music.apple.com"

    private data class CacheEntry(val value: CanvasArtwork?, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private const val CACHE_TTL_MS = 1000L * 60 * 60 * 24

    private fun cacheKey(prefix: String, vararg parts: String): String =
        "$prefix|" + parts.joinToString("|") { it.trim().lowercase(Locale.ROOT) }

    private fun ampHeaders(token: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $token",
        "Origin" to "https://music.apple.com",
        "Referer" to "https://music.apple.com/",
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
    )

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        album: String? = null,
        storefront: String = "us"
    ): CanvasArtwork? {
        val key = cacheKey("song", song, artist, album ?: "", storefront)
        cache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.value }
        val result = searchAndFetchMotion(song, artist, album, storefront, "songs")
        if (result != null) {
            cache[key] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        }
        return result
    }

    private suspend fun searchAndFetchMotion(
        term: String,
        artist: String,
        album: String?,
        storefront: String,
        type: String
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        runCatching {
            var query = if (term.contains(artist, ignoreCase = true)) term else "$artist $term"
            if (!album.isNullOrBlank() && !query.contains(album, ignoreCase = true)) {
                query = "$query $album"
            }
            val token = AppleMusicTokenProvider.getToken()
            val url = "$AMP_BASE_URL/v1/catalog/$storefront/search?" + canvasQuery(
                listOf(
                    "term" to query,
                    "types" to type,
                    "limit" to "10",
                    "extend" to "editorialVideo",
                    "include" to "albums"
                )
            )
            val (status, body) = canvasHttpGet(url, ampHeaders(token)) ?: return@runCatching null
            if (status == 401) {
                AppleMusicTokenProvider.clearToken()
                return@runCatching null
            }
            if (status != 200) {
                Log.w(CANVAS_TAG, "Apple search failed: $status")
                return@runCatching null
            }
            val root = canvasJson.parseToJsonElement(body).jsonObject
            val results = root["results"]?.jsonObject?.get(type)?.jsonObject?.get("data")?.jsonArray
                ?: return@runCatching null

            val scoredResults = results.mapNotNull { item ->
                val obj = item.jsonObject
                val attributes = obj["attributes"]?.jsonObject ?: return@mapNotNull null
                val resultArtistName = attributes["artistName"]?.jsonPrimitive?.contentOrNull ?: ""
                val resultName = attributes["name"]?.jsonPrimitive?.contentOrNull ?: ""
                val resultCollectionName = attributes["collectionName"]?.jsonPrimitive?.contentOrNull ?: ""
                val nameLower = resultName.lowercase(Locale.ROOT)
                val collectionLower = resultCollectionName.lowercase(Locale.ROOT)
                val isBlacklisted =
                    nameLower.contains("playlist") || nameLower.contains("set list") ||
                        collectionLower.contains("playlist") || collectionLower.contains("set list") ||
                        nameLower.contains("essentials") || collectionLower.contains("essentials") ||
                        nameLower.contains("dj mix") || collectionLower.contains("mixed") ||
                        collectionLower.contains("apple music") || collectionLower.contains("today's hits") ||
                        nameLower.contains("session") || collectionLower.contains("session")
                if (isBlacklisted) return@mapNotNull null
                val artistMatch = resultArtistName.equals(artist, ignoreCase = true)
                val artistFuzzy =
                    resultArtistName.contains(artist, ignoreCase = true) ||
                        artist.contains(resultArtistName, ignoreCase = true)
                if (!artistFuzzy) return@mapNotNull null
                var score = if (artistMatch) 10 else 5
                val nameMatch = resultName.equals(term, ignoreCase = true)
                val nameFuzzy =
                    resultName.contains(term, ignoreCase = true) ||
                        term.contains(resultName, ignoreCase = true)
                if (nameMatch) score += 15 else if (nameFuzzy) score += 7 else score -= 10
                val editionWords =
                    listOf("deluxe", "expanded", "remastered", "remix", "version", "edit", "mix", "bonus")
                for (word in editionWords) {
                    val inTerm = term.contains(word, ignoreCase = true)
                    val inResult = resultName.contains(word, ignoreCase = true)
                    if (inTerm && inResult) score += 5
                    else if (inTerm != inResult && inResult) score -= 3
                }
                if (!album.isNullOrBlank() && resultCollectionName.isNotBlank()) {
                    val albumMatch = resultCollectionName.equals(album, ignoreCase = true)
                    val albumFuzzy =
                        resultCollectionName.contains(album, ignoreCase = true) ||
                            album.contains(resultCollectionName, ignoreCase = true)
                    if (albumMatch) score += 20 else if (albumFuzzy) score += 10
                }
                score to item
            }.sortedByDescending { it.first }

            for ((score, item) in scoredResults) {
                if (score < 12) continue
                val obj = item.jsonObject
                val attributes = obj["attributes"]?.jsonObject ?: continue
                val resultName = attributes["name"]?.jsonPrimitive?.contentOrNull ?: ""
                val resultArtistName = attributes["artistName"]?.jsonPrimitive?.contentOrNull ?: ""
                var targetAlbumId: String? = null
                val itemType = obj["type"]?.jsonPrimitive?.contentOrNull
                if (itemType == "songs") {
                    val relationships = obj["relationships"]?.jsonObject
                    targetAlbumId =
                        relationships?.get("albums")?.jsonObject?.get("data")?.jsonArray
                            ?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                            ?: attributes["collectionId"]?.jsonPrimitive?.contentOrNull
                    if (targetAlbumId == null) {
                        val songUrl = attributes["url"]?.jsonPrimitive?.contentOrNull
                        if (songUrl != null) {
                            val albumPart = songUrl.substringAfter("/album/", "").substringBefore("?")
                            val id = albumPart.substringAfterLast("/", "")
                            if (id.isNotBlank() && id.all { it.isDigit() }) targetAlbumId = id
                        }
                    }
                } else if (itemType == "albums") {
                    targetAlbumId = obj["id"]?.jsonPrimitive?.contentOrNull
                }
                if (targetAlbumId == null || targetAlbumId.startsWith("pl.")) continue

                val ev = attributes["editorialVideo"]?.jsonObject
                if (ev != null) {
                    val hlsUrl = extractEditorialVideoUrl(ev)
                    if (!hlsUrl.isNullOrBlank()) {
                        val name = attributes["name"]?.jsonPrimitive?.contentOrNull
                        val collName = attributes["collectionName"]?.jsonPrimitive?.contentOrNull
                        val resolvedAlbumName = if (itemType == "songs") collName else name
                        return@runCatching CanvasArtwork(
                            name, resultArtistName, targetAlbumId,
                            albumName = resolvedAlbumName, animated = hlsUrl
                        )
                    }
                }
                val fetched = fetchMotionArtwork(
                    albumId = targetAlbumId,
                    storefront = storefront,
                    fallbackArtist = resultArtistName,
                    titleOverride = if (itemType == "songs") attributes["name"]?.jsonPrimitive?.contentOrNull else null,
                    artistOverride = if (itemType == "songs") resultArtistName else null
                )
                if (fetched != null) return@runCatching fetched
            }
            null
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(CANVAS_TAG, "Apple searchAndFetchMotion failed: ${it.message}")
        }.getOrNull()
    }

    private suspend fun fetchMotionArtwork(
        albumId: String,
        storefront: String,
        fallbackArtist: String?,
        titleOverride: String? = null,
        artistOverride: String? = null
    ): CanvasArtwork? {
        if (albumId.startsWith("pl.")) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val token = AppleMusicTokenProvider.getToken()
                val url = "$AMP_BASE_URL/v1/catalog/$storefront/albums/$albumId?" + canvasQuery(
                    listOf(
                        "extend" to "editorialVideo",
                        "include" to "tracks",
                        "platform" to "web"
                    )
                )
                val (status, body) = canvasHttpGet(url, ampHeaders(token)) ?: return@runCatching null
                if (status == 401) {
                    AppleMusicTokenProvider.clearToken()
                    return@runCatching null
                }
                if (status != 200) {
                    Log.w(CANVAS_TAG, "Apple album fetch failed: $status")
                    return@runCatching null
                }
                val root = canvasJson.parseToJsonElement(body).jsonObject
                val data = root["data"]?.jsonArray ?: return@runCatching null
                val albumObj = data.firstOrNull()?.jsonObject ?: return@runCatching null
                val attributes = albumObj["attributes"]?.jsonObject
                val albumName = attributes?.get("name")?.jsonPrimitive?.contentOrNull ?: ""
                val artistName = attributes?.get("artistName")?.jsonPrimitive?.contentOrNull ?: fallbackArtist
                val nameLower = albumName.lowercase(Locale.ROOT)
                val isBlacklisted =
                    nameLower.contains("playlist") || nameLower.contains("set list") ||
                        nameLower.contains("essentials") || nameLower.contains("dj mix") ||
                        nameLower.contains("mixed") || nameLower.contains("apple music") ||
                        nameLower.contains("today's hits") || nameLower.contains("session")
                if (isBlacklisted) return@runCatching null
                val finalTitle = titleOverride ?: albumName
                val finalArtist = artistOverride ?: artistName
                val ev = attributes?.get("editorialVideo")?.jsonObject
                if (ev != null) {
                    val url = extractEditorialVideoUrl(ev)
                    if (!url.isNullOrBlank()) {
                        return@runCatching CanvasArtwork(
                            finalTitle, finalArtist, albumId,
                            albumName = albumName, animated = url
                        )
                    }
                }
                null
            }.onFailure {
                if (it is CancellationException) throw it
                Log.w(CANVAS_TAG, "Apple fetchMotionArtwork failed: ${it.message}")
            }.getOrNull()
        }
    }

    private fun extractEditorialVideoUrl(ev: JsonObject): String? {
        val preferredKeys = listOf(
            "motionSquareVideo1x1", "motionDetailSquare", "motionTallVideo3x4",
            "motionDetailTall", "motionDetailRaw", "motionDetailStatic"
        )
        val assets = preferredKeys.mapNotNull { ev[it]?.jsonObject }
        for (asset in assets) {
            val video = asset["video"]?.jsonPrimitive?.contentOrNull
                ?: asset["videoUrl"]?.jsonPrimitive?.contentOrNull
                ?: asset["hlsUrl"]?.jsonPrimitive?.contentOrNull
                ?: asset["url"]?.jsonPrimitive?.contentOrNull
            if (!video.isNullOrBlank()) return video
        }
        for ((_, value) in ev) {
            val asset = value as? JsonObject ?: continue
            val video = asset["video"]?.jsonPrimitive?.contentOrNull
                ?: asset["videoUrl"]?.jsonPrimitive?.contentOrNull
                ?: asset["hlsUrl"]?.jsonPrimitive?.contentOrNull
                ?: asset["url"]?.jsonPrimitive?.contentOrNull
            if (!video.isNullOrBlank()) return video
        }
        return null
    }
}

/** Echo's TidalCanvasProvider: public embed token, album videoCover -> resources URL. */
private object TidalCanvasProvider {
    private const val BASE_URL = "https://api.tidal.com/v1/"
    private const val TIDAL_TOKEN = "vNVdglQOjFJJGG2U"

    private data class CacheEntry(val value: CanvasArtwork?, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private const val CACHE_TTL_MS = 1000L * 60 * 60 * 24

    private val countryCode: String by lazy {
        val country = Locale.getDefault().country
        if (country.length == 2) country.uppercase(Locale.ROOT) else "US"
    }

    private fun cacheKey(prefix: String, vararg parts: String): String =
        "$prefix|" + parts.joinToString("|") { it.trim().lowercase(Locale.ROOT) }

    suspend fun getBySongArtist(song: String, artist: String, album: String? = null): CanvasArtwork? {
        val key = cacheKey("search_song", song, artist, album ?: "")
        cache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.value }
        val query = if (!album.isNullOrBlank()) "$album $artist $song" else "$artist $song"
        val result = searchOnTidal(query, "TRACKS", songValidation = song, artistValidation = artist)
        if (result != null) {
            cache[key] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        }
        return result
    }

    private suspend fun searchOnTidal(
        query: String,
        types: String,
        songValidation: String? = null,
        artistValidation: String? = null,
        albumValidation: String? = null
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${BASE_URL}search?" + canvasQuery(
                listOf(
                    "query" to query,
                    "limit" to "10",
                    "types" to types,
                    "countryCode" to countryCode
                )
            )
            val (status, body) = canvasHttpGet(url, mapOf("X-Tidal-Token" to TIDAL_TOKEN))
                ?: return@runCatching null
            if (status != 200) return@runCatching null
            val root = canvasJson.parseToJsonElement(body)
            val key = types.lowercase(Locale.ROOT)
            val section = findSearchSection(root, key) ?: return@runCatching null
            val items = section.jsonObject["items"]?.jsonArray ?: return@runCatching null
            for (item in items) {
                val obj = item.jsonObject
                val resultTitle = obj["title"]?.jsonPrimitive?.contentOrNull
                if (songValidation != null && resultTitle != null &&
                    !resultTitle.contains(songValidation, ignoreCase = true)
                ) continue
                if (albumValidation != null && resultTitle != null &&
                    !resultTitle.contains(albumValidation, ignoreCase = true) &&
                    !albumValidation.contains(resultTitle, ignoreCase = true)
                ) continue
                val artists = obj["artists"]?.jsonArray
                val primaryArtist =
                    obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                        ?: artists?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                if (artistValidation != null && primaryArtist != null) {
                    val splitDelimiters = Regex(
                        "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                        RegexOption.IGNORE_CASE
                    )
                    val requestedList = artistValidation
                        .split(splitDelimiters)
                        .map { it.replace(Regex("\\s+"), " ").trim().lowercase(Locale.ROOT) }
                        .filter { it.isNotBlank() }
                    val returnedList = primaryArtist
                        .split(splitDelimiters)
                        .map { it.replace(Regex("\\s+"), " ").trim().lowercase(Locale.ROOT) }
                        .filter { it.isNotBlank() }
                    val artistMatches = requestedList.any { req ->
                        returnedList.any { res -> res.contains(req) || req.contains(res) }
                    }
                    if (!artistMatches) continue
                }
                val albumObj = if (types == "TRACKS") obj["album"]?.jsonObject else obj
                val videoCover = albumObj?.get("videoCover")?.jsonPrimitive?.contentOrNull
                if (!videoCover.isNullOrBlank()) {
                    val videoUrl = formatVideoUrl(videoCover)
                    if (videoUrl != null) {
                        return@runCatching CanvasArtwork(
                            name = resultTitle ?: songValidation ?: albumValidation ?: "",
                            artist = primaryArtist ?: artistValidation ?: "",
                            videoUrl = videoUrl,
                            albumName = if (types == "TRACKS") {
                                albumObj?.get("title")?.jsonPrimitive?.contentOrNull
                            } else {
                                resultTitle
                            }
                        )
                    }
                }
            }
            null
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(CANVAS_TAG, "Tidal search failed: ${it.message}")
        }.getOrNull()
    }

    private fun findSearchSection(source: JsonElement, key: String): JsonElement? {
        if (source is JsonObject) {
            if (source.containsKey("items") && source["items"] is JsonArray) return source
            if (source.containsKey(key)) {
                val found = findSearchSection(source[key]!!, key)
                if (found != null) return found
            }
            for (value in source.values) {
                val found = findSearchSection(value, key)
                if (found != null) return found
            }
        } else if (source is JsonArray) {
            for (element in source) {
                val found = findSearchSection(element, key)
                if (found != null) return found
            }
        }
        return null
    }

    private fun formatVideoUrl(id: String): String? {
        val parts = id.split("-")
        if (parts.size != 5) return null
        return "https://resources.tidal.com/videos/${parts[0]}/${parts[1]}/${parts[2]}/${parts[3]}/${parts[4]}/1280x1280.mp4"
    }
}

// Echo's Thumbnail.kt normalization helpers (verbatim logic).
private fun normalizeCanvasSongTitle(raw: String): String {
    val stripped = raw
        .replace(Regex("\\s*\\[[^]]*]"), "")
        .replace(
            Regex("\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)", RegexOption.IGNORE_CASE),
            ""
        )
        .replace(
            Regex(
                "\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)",
                RegexOption.IGNORE_CASE
            ),
            ""
        )
        .replace(
            Regex(
                "\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$",
                RegexOption.IGNORE_CASE
            ),
            ""
        )
        .replace(Regex("\\s+"), " ")
        .trim()
    return stripped.trim('-').replace(Regex("\\s+"), " ").trim()
}

private fun normalizeCanvasArtistName(raw: String): String {
    val first = raw
        .split(
            Regex(
                "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                RegexOption.IGNORE_CASE
            ),
            limit = 2
        )
        .firstOrNull()
        .orEmpty()
    return first.replace(Regex("\\s+"), " ").trim()
}

private fun splitAndNormalizeArtists(raw: String): List<String> {
    return raw
        .split(
            Regex(
                "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                RegexOption.IGNORE_CASE
            )
        )
        .map { it.replace(Regex("\\s+"), " ").trim() }
        .filter { it.isNotEmpty() }
}

/**
 * Player canvas lookup: Echo's chain (Apple by song, then Tidal — Spotify is
 * skipped here as it needs a Spotify web login cookie; Jukebox has no such
 * session), artist-validated, cached in memory + canvas_&lt;videoId&gt;.json.
 */
object CanvasStore {
    private val memoryCache = ConcurrentHashMap<String, CanvasArtwork>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    suspend fun fetch(
        context: Context,
        videoId: String,
        title: String,
        artist: String
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || title.isBlank() || artist.isBlank()) return@withContext null
        Log.d(CANVAS_TAG, "canvas fetch start for $videoId ($title / $artist)")
        memoryCache[videoId]?.let { return@withContext it }
        runCatching {
            val file = File(context.filesDir, "canvas_$videoId.json")
            if (file.exists()) {
                val cached = canvasJson.decodeFromString<CanvasArtwork>(file.readText())
                memoryCache[videoId] = cached
                Log.d(CANVAS_TAG, "canvas hit (disk) for $videoId: ${cached.preferredAnimationUrl}")
                return@withContext cached
            }
        }
        if (!inFlight.add(videoId)) return@withContext null
        try {
            val s = normalizeCanvasSongTitle(title)
            val a = normalizeCanvasArtistName(artist)
            val genuine = linkedSetOf(s to a, title to a, s to artist, title to artist)
                .filter { (song, art) -> song.isNotBlank() && art.isNotBlank() }
                .firstNotNullOfOrNull { (song, art) ->
                    AppleMusicCanvasProvider.getBySongArtist(song, art, null)
                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                        ?: TidalCanvasProvider.getBySongArtist(song, art, null)
                            ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                }
            val validated = genuine?.let { artwork ->
                if (artwork.isYouTubeSnippet) return@let artwork
                val localArtists = splitAndNormalizeArtists(artist)
                val returnedArtists = splitAndNormalizeArtists(artwork.artist.orEmpty())
                val artistMatches = localArtists.isNotEmpty() && returnedArtists.isNotEmpty() &&
                    localArtists.any { local ->
                        returnedArtists.any { it.equals(local, ignoreCase = true) }
                    }
                if (artistMatches) artwork else null
            }
            Log.d(CANVAS_TAG, "canvas for $videoId (${title} / ${artist}): ${validated?.preferredAnimationUrl}")
            if (validated != null) {
                memoryCache[videoId] = validated
                runCatching {
                    File(context.filesDir, "canvas_$videoId.json")
                        .writeText(canvasJson.encodeToString(validated))
                }
            }
            validated
        } finally {
            inFlight.remove(videoId)
        }
    }
}

// Referenced so the JsonElement overload stays available for future parity ports.
@Suppress("unused")
private fun JsonElement.asCanvasArtwork(): CanvasArtwork = canvasJson.decodeFromJsonElement(this)

package jukebox.music.data.lyrics

import android.util.Base64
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Musixmatch web API: rich word-synced lyrics with a line-synced subtitle
 * fallback. Ported from Laya's Musixmatch (GPL-3.0): token bootstrap by
 * scraping the rotating signing secret from the web client's JS bundle,
 * HMAC-SHA256 request signing, track.search → best match → richsync (or
 * subtitle mxm → LRC). Null on any miss.
 */
object MusixmatchLyrics {

    private const val BASE = "https://apic.musixmatch.com/ws/1.1"
    private const val APP_ID = "mobile-app-v1.0"
    private const val SEARCH_PAGE = "https://www.musixmatch.com/search"
    private const val BROWSER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val FALLBACK_SIGNING_SECRET = "f09016176ba43a1cfd1031fbd6b3d26c"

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
    private val tokenMutex = Mutex()
    @Volatile private var cachedSecret: String? = null
    @Volatile private var cachedToken: String? = null
    private val processGuid = UUID.randomUUID().toString()

    private fun JsonObject.obj(key: String) = get(key) as? JsonObject
    private fun JsonObject.arr(key: String) = get(key) as? JsonArray
    private fun JsonObject.str(key: String) = (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String) = (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
    private fun JsonObject.dbl(key: String) = (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull

    private data class Track(
        val trackId: Long,
        val trackName: String,
        val artistName: String = "",
        val trackLength: Int? = null,
        val hasSubtitles: Int? = null,
        val hasRichSync: Int? = null
    )

    suspend fun fetch(title: String, artist: String, durationMs: Long): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                val seconds = (durationMs / 1000).toInt()
                val track = bestTrack(title, artist, seconds) ?: return@withContext null

                // Rich sync first (syllable timings); subtitle mxm is line-timed.
                if ((track.hasRichSync ?: 0) != 0) {
                    val rich = fetchRichSync(track.trackId)
                        ?.let(::parseRichSyncBody)
                        ?.takeIf { lines -> lines.any { it.words.isNotEmpty() } }
                    if (rich != null) return@withContext LyricsResponse(rich)
                }

                val subtitle = if ((track.hasSubtitles ?: 0) != 0) fetchSubtitle(track.trackId) else null
                val lrc = subtitle?.let(::subtitleToLrc)?.takeIf { it.isNotBlank() }
                    ?: return@withContext null
                UnisonLyrics.parseLrc(lrc)?.takeIf { it.isNotEmpty() }?.let { LyricsResponse(it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    private fun score(track: Track, title: String, artist: String, seconds: Int): Double {
        var score = 0.0
        val name = track.trackName.trim().lowercase()
        val targetTitle = title.trim().lowercase()
        score += when {
            name == targetTitle -> 80.0
            name.contains(targetTitle) || targetTitle.contains(name) -> 40.0
            else -> 0.0
        }
        if (track.artistName.trim().lowercase().contains(artist.trim().lowercase())) {
            score += 40.0
        }
        track.trackLength?.let { length ->
            val diff = abs(length - seconds)
            score += when {
                diff <= 2 -> 30.0
                diff <= 5 -> 15.0
                diff <= 10 -> 5.0
                else -> -20.0
            }
        }
        return score
    }

    private suspend fun bestTrack(title: String, artist: String, seconds: Int): Track? {
        val tracks = searchTrack(title, artist) ?: return null
        return tracks.maxByOrNull { score(it, title, artist, seconds) }
    }

    private suspend fun apiGetWithParams(url: String, params: Map<String, String>): String? {
        val response = signedGet { token ->
            buildString {
                append(url)
                append(if (url.contains("?")) "&" else "?")
                append(params.entries.joinToString("&") { (k, v) ->
                    "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
                })
                append("&usertoken=").append(URLEncoder.encode(token, "UTF-8"))
            }
        }
        return response
    }

    private suspend fun searchTrack(title: String, artist: String): List<Track>? {
        val response = apiGetWithParams(
            "$BASE/track.search",
            mapOf(
                "app_id" to APP_ID, "format" to "json",
                "q_track" to title, "q_artist" to artist,
                "f_has_lyrics" to "1", "s_track_rating" to "desc",
                "quorum_factor" to "1", "page_size" to "10", "page" to "1"
            )
        ) ?: return null
        val body = runCatching { json.parseToJsonElement(response) }.getOrNull() as? JsonObject ?: return null
        val trackList = body.obj("message")?.obj("body")?.arr("track_list") ?: return null
        return trackList.mapNotNull { el ->
            val track = (el as? JsonObject)?.obj("track") ?: return@mapNotNull null
            val id = track["track_id"]?.jsonPrimitive?.longOrNullCompat() ?: return@mapNotNull null
            Track(
                trackId = id,
                trackName = track.str("track_name").orEmpty(),
                artistName = track.str("artist_name").orEmpty(),
                trackLength = track.int("track_length"),
                hasSubtitles = track.int("has_subtitles"),
                hasRichSync = track.int("has_richsync")
            )
        }
    }

    private suspend fun fetchSubtitle(trackId: Long): String? {
        val response = apiGetWithParams(
            "$BASE/track.subtitle.get",
            mapOf(
                "app_id" to APP_ID, "format" to "json",
                "track_id" to trackId.toString(), "subtitle_format" to "mxm"
            )
        ) ?: return null
        val body = runCatching { json.parseToJsonElement(response) }.getOrNull() as? JsonObject ?: return null
        return body.obj("message")?.obj("body")?.obj("subtitle")?.str("subtitle_body")
    }

    private suspend fun fetchRichSync(trackId: Long): String? {
        val response = apiGetWithParams(
            "$BASE/track.richsync.get",
            mapOf(
                "app_id" to APP_ID, "format" to "json",
                "track_id" to trackId.toString()
            )
        ) ?: return null
        val body = runCatching { json.parseToJsonElement(response) }.getOrNull() as? JsonObject ?: return null
        return body.obj("message")?.obj("body")?.obj("richsync")?.str("richsync_body")
    }

    private fun kotlinx.serialization.json.JsonPrimitive.longOrNullCompat(): Long? =
        contentOrNull?.toLongOrNull()

    /** Rich-sync offsets decoded without flattening through line LRC. */
    private fun parseRichSyncBody(body: String): List<LyricLine> {
        val entries = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonArray
            ?: return emptyList()

        return entries.mapNotNull { el ->
            val entry = el as? JsonObject ?: return@mapNotNull null
            val lineStart = secondsToMs(entry.dbl("ts") ?: 0.0)
            val lineEnd = max(lineStart, secondsToMs(entry.dbl("te") ?: 0.0))
            val fragments = entry.arr("l").orEmpty()
            var previousStart = lineStart
            val words = ArrayList<LyricWord>()
            fragments.forEachIndexed { index, fragEl ->
                val frag = fragEl as? JsonObject ?: return@forEachIndexed
                val rawText = frag.str("c").orEmpty()
                if (rawText.isEmpty()) return@forEachIndexed
                val offset = frag.dbl("o") ?: 0.0
                val start = maxOf(lineStart, previousStart, secondsToMs((entry.dbl("ts") ?: 0.0) + offset))
                val next = fragments.getOrNull(index + 1)?.let { nextEl ->
                    val nextObj = nextEl as? JsonObject
                    secondsToMs((entry.dbl("ts") ?: 0.0) + (nextObj?.dbl("o") ?: 0.0))
                } ?: lineEnd
                previousStart = start
                val end = max(start, min(lineEnd, next))
                val trimmed = rawText.trim()
                if (trimmed.isNotEmpty()) {
                    words.add(LyricWord(trimmed, start, end, spaceAfter = rawText.endsWith(" ")))
                }
            }
            val text = entry.str("x")?.trim()?.ifEmpty { null }
                ?: words.joinToString(" ") { it.text }
            if (text.isEmpty()) return@mapNotNull null
            LyricLine(
                timeMs = minOf(lineStart, words.firstOrNull()?.startMs ?: lineStart),
                text = text,
                words = words
            )
        }.sortedBy { it.timeMs }
    }

    /** Musixmatch `mxm` subtitle JSON → LRC text for the line-sync fallback. */
    private fun subtitleToLrc(subtitleBody: String): String {
        val lines = runCatching { json.parseToJsonElement(subtitleBody) }.getOrNull() as? JsonArray
            ?: return ""
        return buildString {
            for (el in lines) {
                val line = el as? JsonObject ?: continue
                val text = line.str("text").orEmpty()
                if (text.isBlank()) continue
                val totalMs = secondsToMs(line.obj("time")?.dbl("total") ?: 0.0)
                val minutes = totalMs / 1000 / 60
                val seconds = (totalMs / 1000) % 60
                val millis = totalMs % 1000
                appendLine(
                    "[" + minutes.toString().padStart(2, '0') + ":" +
                        seconds.toString().padStart(2, '0') + "." +
                        millis.toString().padStart(3, '0') + "]" + text
                )
            }
        }.trim()
    }

    private fun secondsToMs(seconds: Double): Long = (seconds * 1_000.0).toLong()

    /** Signs and issues; an auth failure refreshes both moving credentials once. */
    private suspend fun signedGet(buildUrl: (token: String) -> String): String? {
        val secret = getSecret()
        val token = getToken(secret) ?: return null
        val first = apiGet(sign(buildUrl(token), secret))
        if (first != null && !looksUnauthorized(first)) return first

        cachedToken = null
        cachedSecret = null
        val freshSecret = getSecret()
        val freshToken = getToken(freshSecret) ?: return null
        return apiGet(sign(buildUrl(freshToken), freshSecret))
    }

    private fun looksUnauthorized(body: String): Boolean =
        runCatching {
            (json.parseToJsonElement(body) as? JsonObject)
                ?.obj("message")?.obj("header")?.int("status_code")
        }.getOrNull()?.let { it == 401 || it == 402 } ?: false

    private suspend fun getToken(secret: String): String? =
        cachedToken ?: tokenMutex.withLock { cachedToken ?: fetchToken(secret)?.also { cachedToken = it } }

    private suspend fun fetchToken(secret: String): String? {
        val url = "$BASE/token.get?app_id=$APP_ID&guid=$processGuid&format=json"
        val body = apiGet(sign(url, secret)) ?: return null
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
        return root.obj("message")?.obj("body")?.str("user_token")
    }

    /** Reads the rotating signing key from the JS linked by the web client's search page. */
    private suspend fun getSecret(): String {
        cachedSecret?.let { return it }
        val found = runCatching {
            val page = browserGet(SEARCH_PAGE, "text/html,application/xhtml+xml")
                ?: error("search page unavailable")
            val script = APP_SCRIPT.find(page)?.groupValues?.get(1)
                ?: error("application script not found")
            val scriptUrl = if (script.startsWith("http")) script else "https://www.musixmatch.com$script"
            val javascript = browserGet(scriptUrl, "*/*") ?: error("application script unavailable")
            val encoded = ENCODED_SECRET.find(javascript)?.groupValues?.get(1)
                ?: error("signing key not found")
            Base64.decode(encoded.reversed(), Base64.DEFAULT).decodeToString()
                .takeIf { it.isNotBlank() } ?: error("empty signing key")
        }.getOrElse { FALLBACK_SIGNING_SECRET }
        cachedSecret = found
        return found
    }

    /** Signs `<url><UTC yyyyMMdd>` with HMAC-SHA256, matching the current web client. */
    private fun sign(url: String, secret: String): String {
        val normalized = url.replace("%20", "+").replace(" ", "+")
        val date = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val signature = Base64.encodeToString(
            mac.doFinal("$normalized$date".toByteArray(Charsets.UTF_8)), Base64.NO_WRAP
        )
        return "$normalized&signature=${URLEncoder.encode(signature, "UTF-8")}&signature_protocol=sha256"
    }

    private suspend fun apiGet(url: String): String? =
        request(url, "application/json, text/plain, */*")

    private suspend fun browserGet(url: String, accept: String): String? =
        request(url, accept, cookie = "mxm_bab=AB")

    private suspend fun request(url: String, accept: String, cookie: String? = null): String? =
        runCatching {
            http.get(url) {
                header("User-Agent", BROWSER_AGENT)
                header("Accept", accept)
                header("Accept-Language", "en-US,en;q=0.9")
                if (cookie != null) header("Cookie", cookie)
            }.bodyAsText()
        }.getOrNull()

    private val APP_SCRIPT = Regex(
        """src=["']([^"']*/_next/static/chunks/pages/_app-[^"']+\.js)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val ENCODED_SECRET = Regex("""from\(\s*["']([^"']+)["']\s*\.split""")
}

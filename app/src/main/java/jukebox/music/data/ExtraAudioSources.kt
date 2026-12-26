package jukebox.music.data

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume

data class ExtraStreamResult(
    val url: String,
    val sourceName: String,
    val qualityLabel: String,
    val codec: String
)

/**
 * Free, keyless catalogues used ahead of (or instead of) YouTube Music for
 * better bitrates: JioSaavn (AAC up to 320 kbps) and Monochrome (FLAC lossless).
 *
 * Both are unofficial public endpoints. Every failure is swallowed and the
 * caller falls back to YouTube Music, so playback never becomes worse than it
 * was before these sources existed.
 */
object ExtraAudioSources {
    private val json = Json { ignoreUnknownKeys = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private const val SAAVN_API = "https://www.jiosaavn.com/api.php"
    private const val SAAVN_MEDIA_KEY = "38346591"
    // tracks.monochrome.st now 308-redirects here; go direct (search is public,
    // the track stream itself still wants a session and 401s anonymously).
    private const val MONOCHROME_SERVER = "https://apiv2.monochrome.st/default"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    suspend fun resolve(
        title: String,
        artist: String,
        durationMs: Long = 0L,
        option: AudioSourceOption = AppSettings.audioSource.value,
        allowJioSaavn: Boolean = true,
        allowMonochrome: Boolean = true
    ): ExtraStreamResult? = withContext(Dispatchers.IO) {
        if (option == AudioSourceOption.YOUTUBE) return@withContext null
        if (title.isBlank() || artist.isBlank()) return@withContext null
        val queries = buildQueries(title, artist)
        if (queries.isEmpty()) return@withContext null
        // JioSaavn currently answers 320 kbps AAC without a session, while
        // Monochrome's track endpoint needs one, so Auto tries JioSaavn first
        // and keeps its retry budget quick. Monochrome remains available as an
        // explicit preference (and as a first try there) with fallback after.
        if (allowMonochrome && option == AudioSourceOption.MONOCHROME) {
            resolveMonochrome(queries, title, artist, durationMs)?.let { return@withContext it }
        }
        if (allowJioSaavn && (option == AudioSourceOption.AUTO || option == AudioSourceOption.JIOSAAVN ||
            option == AudioSourceOption.MONOCHROME)
        ) {
            resolveJioSaavn(queries, title, artist, durationMs)?.let { return@withContext it }
        }
        if (allowMonochrome && option == AudioSourceOption.AUTO) {
            resolveMonochrome(queries, title, artist, durationMs)?.let { return@withContext it }
        }
        // Explicit JioSaavn request falls back to YouTube at the caller. A
        // Monochrome request is allowed to try JioSaavn first (above).
        null
    }

    private data class Query(val text: String, val title: String, val artist: String)

    private fun buildQueries(title: String, artist: String): List<Query> {
        val cleanTitle = title
            .replace(Regex("\\((?:official|lyrics?|audio|video|visualizer)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[(?:official|lyrics?|audio|video)[^]]*]", RegexOption.IGNORE_CASE), "")
            .trim()
        val primaryArtist = artist
            .split(",", "&", "·", "•", "feat.", "ft.", "featuring")
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() } ?: artist.trim()
        val out = ArrayList<Query>(4)
        out.add(Query("$cleanTitle $primaryArtist", cleanTitle, primaryArtist))
        if (primaryArtist != artist.trim()) out.add(Query("$cleanTitle $artist", cleanTitle, artist.trim()))
        out.add(Query(cleanTitle, cleanTitle, primaryArtist))
        return out.distinctBy { it.text }
    }

    private val STOP = setOf(
        "the", "a", "an", "and", "of", "to", "in", "on", "for", "feat", "ft",
        "featuring", "official", "video", "audio", "lyrics", "lyric", "visualizer",
        "remaster", "remastered", "version", "with"
    )

    private fun tokens(text: String): Set<String> =
        text.lowercase()
            .replace(Regex("[^a-z0-9\\p{L}]+"), " ")
            .split(" ")
            .filter { it.length > 1 && it !in STOP }
            .toSet()

    private fun titleScore(wantTitle: String, candTitle: String): Double {
        val want = tokens(wantTitle)
        val cand = tokens(candTitle)
        if (want.isEmpty() || cand.isEmpty()) return 0.0
        val overlap = want.count { it in cand }
        return overlap.toDouble() / want.size
    }

    private fun artistScore(wantArtist: String, candArtist: String): Double {
        val want = tokens(wantArtist)
        val cand = tokens(candArtist)
        if (want.isEmpty() || cand.isEmpty()) return 0.5
        val overlap = want.count { it in cand }
        return overlap.toDouble() / want.size
    }

    private fun durationScore(durationMs: Long, candSec: Int?): Double {
        if (durationMs <= 0L || candSec == null || candSec <= 0) return 0.5
        val diff = kotlin.math.abs(durationMs / 1000L - candSec)
        return when {
            diff <= 5 -> 1.0
            diff <= 20 -> 0.7
            diff <= 60 -> 0.3
            else -> 0.0
        }
    }

    internal data class Candidate<T>(
        val item: T,
        val title: String,
        val artist: String,
        val durationSec: Int?
    )

    private fun <T> selectBest(
        candidates: List<Candidate<T>>,
        q: Query,
        durationMs: Long
    ): T? {
        var best: Pair<T, Double>? = null
        for (c in candidates) {
            val ts = titleScore(q.title, c.title)
            if (ts < 0.55) continue
            val as_ = artistScore(q.artist, c.artist)
            if (as_ < 0.2) continue
            val ds = durationScore(durationMs, c.durationSec)
            val score = ts * 0.62 + as_ * 0.25 + ds * 0.13
            if (best == null || score > best.second) best = c.item to score
        }
        return best?.takeIf { it.second >= 0.45 }?.first
    }

    private fun encode(text: String): String =
        URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /**
     * One cancellable OkHttp call. The blocking `execute()` used to sit inside
     * `withContext(IO)`, so cancelling a losing playback race left the socket
     * open until the read timed out. Enqueue + cancel on coroutine cancellation
     * tears the request down immediately.
     */
    private suspend fun getBody(request: Request): String? =
        suspendCancellableCoroutine { cont ->
            val call = http.newCall(request)
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val body = try {
                        if (!response.isSuccessful) null
                        else response.body.source().readUtf8(MAX_BODY_BYTES)
                    } catch (_: Exception) {
                        null
                    } finally {
                        response.close()
                    }
                    if (cont.isActive) cont.resume(body)
                }
            })
        }

    private suspend fun probeOk(request: Request): Boolean =
        suspendCancellableCoroutine { cont ->
            val call = http.newCall(request)
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false)
                }

                override fun onResponse(call: Call, response: Response) {
                    val ok = response.isSuccessful
                    response.close()
                    if (cont.isActive) cont.resume(ok)
                }
            })
        }

    private const val MAX_BODY_BYTES = 2_000_000L

    /**
     * Stream URLs come from unofficial endpoints (one is DES-decrypted from a
     * response body anyone can mint). Refuse private/loopback/link-local
     * hosts so a poisoned response cannot aim the player/probes at the LAN
     * or cloud metadata endpoints.
     */
    private fun isPublicHttpUrl(url: String): Boolean {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        if (uri.scheme != "http" && uri.scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host == "localhost" || host.endsWith(".local")) return false
        if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.")) return false
        if (host.startsWith("169.254.") || host == "::1" || host == "[::1]") return false
        if (host.startsWith("172.")) {
            val second = host.split(".").getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return false
        }
        if (host.startsWith("fc") || host.startsWith("fd")) return false
        return true
    }

    // ---- Monochrome (FLAC) -------------------------------------------------

    private suspend fun resolveMonochrome(
        queries: List<Query>,
        wantTitle: String,
        wantArtist: String,
        durationMs: Long
    ): ExtraStreamResult? = try {
        var matchedId: String? = null
        for (q in queries) {
            val req = Request.Builder()
                .url("$MONOCHROME_SERVER/search/tracks?q=${encode(q.text)}&limit=5")
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .build()
            val body = getBody(req) ?: continue
            val candidates = parseMonochromeCandidates(body)
            matchedId = selectBest(candidates, Query(q.text, wantTitle, wantArtist), durationMs)
            if (matchedId != null) break
        }
        val id = matchedId ?: return null
        val streamUrl = "$MONOCHROME_SERVER/track/$id"
        val probe = Request.Builder()
            .url(streamUrl)
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-41")
            .build()
        if (!probeOk(probe)) return null
        ExtraStreamResult(streamUrl, "Monochrome", "FLAC Lossless", "FLAC")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    internal fun parseMonochromeCandidates(body: String): List<Candidate<String>> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return emptyList()
        val tracks = root["tracks"] as? JsonArray ?: return emptyList()
        return tracks.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            if ((obj["playable"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
            val id = (obj["trackId"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["id"] as? JsonPrimitive)?.contentOrNull
                ?: return@mapNotNull null
            val title = (obj["title"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["name"] as? JsonPrimitive)?.contentOrNull
                ?: return@mapNotNull null
            val artist = monoArtist(obj)
            val durSec = (obj["duration"] as? JsonPrimitive)?.longOrNull?.let {
                if (it > 100_000L) (it / 1000L).toInt() else it.toInt()
            }
            Candidate(id, title, artist, durSec)
        }
    }

    private fun monoArtist(obj: JsonObject): String {
        (obj["artist"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        (obj["artist"] as? JsonObject)?.let { a ->
            (a["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (key in listOf("artistNames", "artists")) {
            val arr = obj[key] as? JsonArray ?: continue
            val names = arr.mapNotNull { e ->
                when (e) {
                    is JsonPrimitive -> e.contentOrNull
                    is JsonObject -> (e["name"] as? JsonPrimitive)?.contentOrNull
                    else -> null
                }?.takeIf { it.isNotBlank() }
            }
            if (names.isNotEmpty()) return names.joinToString(", ")
        }
        return ""
    }

    // ---- JioSaavn (AAC 320) ------------------------------------------------

    private suspend fun resolveJioSaavn(
        queries: List<Query>,
        wantTitle: String,
        wantArtist: String,
        durationMs: Long
    ): ExtraStreamResult? = try {
        var matched: JsonObject? = null
        for (q in queries) {
            val req = Request.Builder()
                .url("$SAAVN_API?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=android&p=1&n=5&q=${encode(q.text)}")
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .header("Cookie", "explicit_content=1")
                .build()
            val body = getBody(req) ?: continue
            val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: continue
            val results = root["results"] as? JsonArray ?: continue
            val candidates = results.mapNotNull { el ->
                val song = el as? JsonObject ?: return@mapNotNull null
                val more = song["more_info"] as? JsonObject ?: return@mapNotNull null
                val encrypted = (more["encrypted_media_url"] as? JsonPrimitive)?.contentOrNull
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (decryptSaavnUrl(encrypted) == null) return@mapNotNull null
                val title = decodeHtml(
                    (song["title"] as? JsonPrimitive)?.contentOrNull
                        ?: (song["song"] as? JsonPrimitive)?.contentOrNull
                        ?: return@mapNotNull null
                )
                val artist = decodeHtml(saavnArtist(song, more))
                val dur = (more["duration"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                    ?: (more["duration"] as? JsonPrimitive)?.intOrNull
                Candidate(song, title, artist, dur)
            }
            matched = selectBest(candidates, Query(q.text, wantTitle, wantArtist), durationMs)
            if (matched != null) break
        }
        val song = matched ?: return null
        val more = song["more_info"] as? JsonObject ?: return null
        val encrypted = (more["encrypted_media_url"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: return null
        val decrypted = decryptSaavnUrl(encrypted) ?: return null
        val has320 = (more["320kbps"] as? JsonPrimitive)?.contentOrNull.equals("true", ignoreCase = true)
        val bestUrl = if (has320) upgradeBitrate(decrypted, 320) else decrypted
        ExtraStreamResult(
            url = bestUrl.replaceFirst("http://", "https://"),
            sourceName = "JioSaavn",
            qualityLabel = if (has320) "AAC 320" else "AAC 160",
            codec = "AAC"
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun saavnArtist(song: JsonObject, more: JsonObject): String {
        val primary = (more["artistMap"] as? JsonObject)?.get("primary_artists") as? JsonArray
        val names = primary?.mapNotNull { el ->
            ((el as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }.orEmpty()
        if (names.isNotEmpty()) return names.joinToString(", ")
        (more["singers"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        return (song["subtitle"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private fun decodeHtml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun decryptSaavnUrl(encrypted: String): String? = runCatching {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(SAAVN_MEDIA_KEY.toByteArray(), "DES"))
        val raw = Base64.decode(encrypted.trim(), Base64.DEFAULT)
        String(cipher.doFinal(raw), Charsets.UTF_8).trim()
    }.getOrNull()?.takeIf { isPublicHttpUrl(it) }

    private suspend fun upgradeBitrate(url: String, kbps: Int): String {
        val pattern = Regex("_(12|48|96|160|320)\\.(mp4|m4a|aac|mp3)(?=[?#]|$)", RegexOption.IGNORE_CASE)
        val match = pattern.find(url) ?: return url
        val candidate = url.replaceRange(match.range, "_$kbps.${match.groupValues[2]}")
        val req = Request.Builder()
            .url(candidate)
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-1")
            .build()
        return if (probeOk(req)) candidate else url
    }
}

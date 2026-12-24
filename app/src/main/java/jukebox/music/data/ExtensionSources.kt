package jukebox.music.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * User-configured audio extension servers, Echo-style addon protocol:
 *
 *   GET {base}/manifest.json          -> {name, ...}
 *   GET {base}/search?q=<query>        -> {tracks:[{id,title,artist,duration,artworkURL}]}
 *   GET {base}/stream/{id}?quality=LOSSLESS -> {url, format, quality, codec}
 *
 * When "Prefer extension audio" is on, these are tried before the built-in
 * catalogues and YouTube; otherwise they are the last resort before giving
 * up. Every failure is swallowed and playback falls back, so a dead server
 * can never cost a song — only time (bounded by short timeouts).
 */
object ExtensionSources {

    data class Endpoint(val id: String, val name: String, val url: String, val enabled: Boolean = true)

    private const val PREFS = "jukebox_extensions"
    private const val KEY_ENDPOINTS = "endpoints_json"
    private const val KEY_PREFER = "prefer_extensions"

    private var prefs: android.content.SharedPreferences? = null

    var endpoints by mutableStateOf<List<Endpoint>>(emptyList())
        private set

    var preferExtensions by mutableStateOf(false)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        preferExtensions = prefs?.getBoolean(KEY_PREFER, false) ?: false
        endpoints = parseEndpoints(prefs?.getString(KEY_ENDPOINTS, null))
    }

    fun hasEnabled(): Boolean = endpoints.any { it.enabled }

    fun sanitizeUrl(url: String): String {
        var u = url.trim()
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        u = u.removeSuffix("/")
        if (u.endsWith("/manifest.json", ignoreCase = true)) {
            u = u.substringBeforeLast("/manifest.json")
        }
        return u.removeSuffix("/")
    }

    /** Adds an endpoint, fetching its manifest name when [name] is blank. Returns the stored endpoint. */
    suspend fun add(name: String, url: String): Endpoint {
        val clean = sanitizeUrl(url)
        val resolvedName = name.ifBlank { fetchManifestName(clean) ?: "Custom extension" }
        val endpoint = Endpoint(
            id = clean.hashCode().toString(),
            name = resolvedName,
            url = clean,
            enabled = true
        )
        endpoints = endpoints.filterNot { it.url == clean } + endpoint
        persist()
        return endpoint
    }

    fun remove(id: String) {
        endpoints = endpoints.filterNot { it.id == id }
        persist()
    }

    fun setEnabled(id: String, enabled: Boolean) {
        endpoints = endpoints.map { if (it.id == id) it.copy(enabled = enabled) else it }
        persist()
    }

    // Named apply* (not set*): the preferExtensions property delegate already
    // generates a JVM setPreferExtensions(Z), clashing with a same-named fun.
    fun applyPreferExtensions(value: Boolean) {
        preferExtensions = value
        prefs?.edit()?.putBoolean(KEY_PREFER, value)?.apply()
    }

    fun exportJson(): String = buildJsonArray {
        for (e in endpoints) {
            add(buildJsonObject {
                put("id", JsonPrimitive(e.id))
                put("name", JsonPrimitive(e.name))
                put("url", JsonPrimitive(e.url))
                put("enabled", JsonPrimitive(e.enabled))
            })
        }
    }.toString()

    fun importJson(json: String) {
        endpoints = parseEndpoints(json)
        persist()
    }

    private fun parseEndpoints(json: String?): List<Endpoint> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            (Json.parseToJsonElement(json) as? JsonArray)?.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val url = sanitizeUrl(s("url"))
                if (url.isBlank()) null else Endpoint(
                    id = s("id").ifBlank { url.hashCode().toString() },
                    name = s("name").ifBlank { "Custom extension" },
                    url = url,
                    enabled = (o["enabled"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true
                )
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        prefs?.edit()?.putString(KEY_ENDPOINTS, exportJson())?.apply()
    }

    suspend fun fetchManifestName(baseUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val body = getText("${sanitizeUrl(baseUrl)}/manifest.json") ?: return@runCatching null
            val name = (Json.parseToJsonElement(body).jsonObject["name"] as? JsonPrimitive)?.contentOrNull
            name?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * Resolves a stream URL for [title]/[artist] through the enabled
     * extensions (search -> best title/artist match -> stream). Returns null
     * when nothing matches anywhere.
     */
    suspend fun resolve(title: String, artist: String): ExtraStreamResult? =
        withContext(Dispatchers.IO) {
            for (endpoint in endpoints.filter { it.enabled }) {
                val hit = resolveVia(endpoint, title, artist) ?: continue
                return@withContext hit
            }
            null
        }

    private fun resolveVia(endpoint: Endpoint, title: String, artist: String): ExtraStreamResult? {
        val base = endpoint.url.removeSuffix("/")
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        val searchBody = getText("$base/search?q=${URLEncoder.encode(query, "UTF-8")}") ?: return null
        val tracks = runCatching {
            (Json.parseToJsonElement(searchBody).jsonObject["tracks"] as? JsonArray)
        }.getOrNull() ?: return null
        var best: JsonObject? = null
        var bestScore = 0
        for (el in tracks) {
            val t = el as? JsonObject ?: continue
            fun s(k: String) = (t[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val score = matchScore(title, artist, s("title"), s("artist"))
            if (score > bestScore) {
                bestScore = score
                best = t
            }
        }
        val track = best ?: return null
        if (bestScore < 2) return null
        val trackId = (track["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (trackId.isBlank()) return null
        val streamBody = getText("$base/stream/${URLEncoder.encode(trackId, "UTF-8")}?quality=LOSSLESS")
            ?: return null
        val stream = runCatching { Json.parseToJsonElement(streamBody).jsonObject }.getOrNull()
            ?: return null
        fun s2(k: String) = (stream[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val url = s2("url")
        if (url.isBlank()) return null
        val quality = listOf(s2("format"), s2("quality"), s2("streamQuality"), s2("audioQuality"))
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Extension" }
        return ExtraStreamResult(
            url = url,
            sourceName = endpoint.name,
            qualityLabel = quality,
            codec = s2("codec").ifBlank { s2("format") }
        )
    }

    /** 0..3 crude match score: title match is required for anything useful. */
    private fun matchScore(title: String, artist: String, candTitle: String, candArtist: String): Int {
        fun norm(s: String) = s.lowercase()
            .replace(Regex("\\(.*?feat\\..*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val nt = norm(title)
        val ct = norm(candTitle)
        var score = 0
        if (ct == nt || ct.contains(nt) || nt.contains(ct)) score += 2
        if (artist.isNotBlank() && candArtist.isNotBlank()) {
            val na = norm(artist)
            val ca = norm(candArtist)
            if (ca == na || ca.contains(na) || na.contains(ca)) score += 1
        }
        return score
    }

    private fun getText(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Jukebox/2.5 (Android; extensions)")
            setRequestProperty("Accept", "application/json")
        }
        if (conn.responseCode != 200) return@runCatching null
        conn.inputStream.bufferedReader().use { it.readText() }
    }.getOrNull()
}

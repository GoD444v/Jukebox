package jukebox.music.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Artist canvas videos, Echo-style: Echo Music ships a public manifest index
 * of canvas clips keyed by song + artist. Jukebox reads the same manifest
 * (cached in memory) and plays the matching clip muted/looped behind the
 * Ambient screen. No match -> Ambient keeps its artwork glow.
 */
object CanvasProvider {

    private const val MANIFEST_URL = "https://canvas.echomusic.fun/canvas.json"
    private const val TTL_MS = 5 * 60_000L

    private data class Item(val song: String, val artist: String, val url: String)

    @Volatile
    private var cache: List<Item>? = null

    @Volatile
    private var expiresAtMs = 0L

    suspend fun urlFor(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        if (title.isBlank() || artist.isBlank()) return@withContext null
        val items = fetchManifest() ?: return@withContext null
        fun norm(s: String) = s.lowercase()
            .replace(Regex("\\(.*?feat\\..*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val nt = norm(title)
        val na = norm(artist)
        items.firstOrNull { item ->
            val ns = norm(item.song)
            val nar = norm(item.artist)
            (ns == nt || ns.contains(nt) || nt.contains(ns)) &&
                (nar == na || nar.contains(na) || na.contains(nar))
        }?.url?.takeIf { it.isNotBlank() }
    }

    private fun fetchManifest(): List<Item>? {
        val cached = cache
        if (cached != null && System.currentTimeMillis() < expiresAtMs) return cached
        val fetched = runCatching {
            val conn = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", "Jukebox/2.5 (Android; canvas)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != 200) return@runCatching null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val items = (Json.parseToJsonElement(body).jsonObject["items"] as? JsonArray)
                ?: return@runCatching null
            items.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val url = s("url")
                if (url.isBlank()) null else Item(s("song"), s("artist"), url)
            }
        }.getOrNull()
        if (fetched != null) {
            cache = fetched
            expiresAtMs = System.currentTimeMillis() + TTL_MS
        }
        return fetched ?: cached
    }
}

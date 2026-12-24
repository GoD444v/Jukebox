package jukebox.music.data

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.auth.YtSession
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricsResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder

/**
 * Genius song annotations for Song DNA. Echo's README advertises Genius, but
 * its shipped Song DNA sheet resolves to Wikipedia + description credits —
 * this is Jukebox going one step further with the real thing: Genius' public
 * web endpoints (no API token needed), best-effort throughout. Any failure
 * returns null and the DNA sheet simply hides the section, exactly like the
 * Wikipedia fallbacks.
 */
object Genius {

    data class GeniusAbout(val text: String, val url: String? = null)

    private fun ua(block: io.ktor.client.request.HttpRequestBuilder) {
        // Deliberately NOT a browser: Genius sits behind Cloudflare, which
        // challenges browser-claiming agents whose TLS fingerprint doesn't
        // back the claim (Laya's measurement: Chrome UA → 403 bot page,
        // plain UA → 200). A 403 reads upstream as "no lyrics", silently.
        block.header("User-Agent", "Jukebox")
        block.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,application/json,*/*;q=0.8")
        block.header("Accept-Language", "en-US,en;q=0.9")
    }

    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    /** First Genius song hit matching [title] (+[artist] when given), or null. */
    suspend fun fetchSongAbout(title: String, artist: String?): GeniusAbout? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanTitle = title.replace(Regex("(?i)\\s*\\(.*?\\).*"), "").trim()
                if (cleanTitle.isBlank()) return@runCatching null
                val query = listOf(artist.orEmpty(), cleanTitle).filter { it.isNotBlank() }
                    .joinToString(" ")
                val enc = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
                val text = YtSession.httpClient()
                    .get("https://genius.com/api/search/multi?q=$enc") { ua(this) }
                    .bodyAsText()
                val root = Json.parseToJsonElement(text).jsonObject
                val sections = root["response"]?.jsonObject?.get("sections") as? JsonArray
                    ?: return@runCatching null
                var bestId: Long? = null
                var bestPath: String? = null
                var bestScore = -1
                for (section in sections) {
                    val hits = (section as? JsonObject)?.get("hits") as? JsonArray ?: continue
                    for (hit in hits) {
                        val result = (hit as? JsonObject)?.get("result") as? JsonObject ?: continue
                        val type = result["primary_artist"]?.jsonObject?.get("name")
                            ?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                        val hitTitle = (result["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val hitArtist = type
                        var score = 0
                        val nt = normalize(cleanTitle)
                        val nh = normalize(hitTitle)
                        if (nh == nt || nh.contains(nt) || nt.contains(nh)) score += 2
                        if (!artist.isNullOrBlank()) {
                            val na = normalize(artist)
                            if (normalize(hitArtist).contains(na) || na.contains(normalize(hitArtist))) score += 1
                        }
                        val id = (result["id"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
                        if (id != null && score > bestScore) {
                            bestScore = score
                            bestId = id
                            bestPath = (result["path"] as? JsonPrimitive)?.contentOrNull
                        }
                    }
                    if (bestId != null) break
                }
                val id = bestId ?: return@runCatching null
                val url = bestPath?.let { "https://genius.com$it" }
                // 1) Internal song API: description DOM -> plain text.
                val about = runCatching {
                    val detail = YtSession.httpClient()
                        .get("https://genius.com/api/songs/$id") { ua(this) }
                        .bodyAsText()
                    val song = Json.parseToJsonElement(detail).jsonObject["song"]?.jsonObject
                    val descDom = song?.get("description")?.jsonObject?.get("dom")
                    val sb = StringBuilder()
                    fun collect(el: JsonElement) {
                        when (el) {
                            is JsonObject -> {
                                val t = (el["text"] as? JsonPrimitive)?.contentOrNull
                                if (!t.isNullOrBlank()) sb.append(t).append(' ')
                                el.values.forEach { collect(it) }
                            }
                            is JsonArray -> el.forEach { collect(it) }
                            else -> Unit
                        }
                    }
                    if (descDom != null) collect(descDom)
                    sb.toString().replace(Regex("\\s+"), " ").trim()
                }.getOrNull().orEmpty()
                if (about.length > 40) return@runCatching GeniusAbout(about.take(900), url)
                // 2) Fallback: meta description on the song page.
                val path = bestPath ?: return@runCatching null
                val html = runCatching {
                    YtSession.httpClient()
                        .get("https://genius.com$path") { ua(this) }
                        .bodyAsText()
                }.getOrNull().orEmpty()
                val meta = Regex("property=\"og:description\" content=\"([^\"]+)\"")
                    .find(html)?.groupValues?.get(1)?.let { decodeEntities(it) }.orEmpty()
                if (meta.length > 40) GeniusAbout(meta.take(900), url) else null
            }.getOrNull()
        }

    /**
     * Full unsynced lyrics text for the lyrics provider chain (Laya's Genius
     * scraper, adapted): search → best song hit → page HTML →
     * data-lyrics-container text with Genius chrome stripped. Plain UA on
     * purpose — Genius 403s browser-claiming agents (Laya's measurement).
     * Null on any miss.
     */
    suspend fun fetchLyrics(title: String, artist: String?): LyricsResponse? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanTitle = title.replace(Regex("(?i)\\s*\\(.*?\\).*"), "").trim()
                if (cleanTitle.isBlank()) return@runCatching null
                val query = listOf(artist.orEmpty(), cleanTitle).filter { it.isNotBlank() }
                    .joinToString(" ")
                val enc = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
                val text = YtSession.httpClient()
                    .get("https://genius.com/api/search/multi?q=$enc") { ua(this) }
                    .bodyAsText()
                val root = Json.parseToJsonElement(text).jsonObject
                val sections = root["response"]?.jsonObject?.get("sections") as? JsonArray
                    ?: return@runCatching null
                val songSection = sections.firstOrNull { sec ->
                    (sec as? JsonObject)?.get("type")?.let {
                        (it as? JsonPrimitive)?.contentOrNull
                    } == "song"
                } as? JsonObject ?: return@runCatching null
                val hits = songSection["hits"] as? JsonArray ?: return@runCatching null
                val nt = cleanTitle.lowercase()
                val na = artist.orEmpty().lowercase()
                var bestUrl: String? = null
                var bestScore = 0
                for (hit in hits) {
                    val result = (hit as? JsonObject)?.get("result") as? JsonObject ?: continue
                    val hitTitle = (result["title"] as? JsonPrimitive)?.contentOrNull
                        ?.lowercase().orEmpty()
                    val hitArtist = (result["artist_names"] as? JsonPrimitive)?.contentOrNull
                        ?.lowercase().orEmpty()
                    val titleMatch = nt.isNotBlank() &&
                        (hitTitle == nt || hitTitle.contains(nt) || nt.contains(hitTitle))
                    val artistMatch = na.isNotBlank() &&
                        (hitArtist == na || hitArtist.contains(na) || na.contains(hitArtist))
                    if (!titleMatch && !artistMatch) continue
                    var score = if (hitTitle == nt) 50 else 25
                    if (artistMatch) score += if (hitArtist == na) 40 else 20
                    val path = (result["path"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (path.contains("translation", true) && !nt.contains("translation")) score -= 30
                    if (path.contains("tracklist", true) || path.contains("album-art", true)) score -= 50
                    if (score > bestScore) {
                        bestScore = score
                        bestUrl = (result["url"] as? JsonPrimitive)?.contentOrNull
                    }
                }
                val url = bestUrl
                if (url == null) {
                    jukebox.music.data.PlaybackDiagnostics.log("genius miss: no search hit score=$bestScore")
                    return@runCatching null
                }
                val html = YtSession.httpClient()
                    .get(url) { ua(this) }
                    .bodyAsText()
                val lines = extractLyricsLines(html)
                jukebox.music.data.PlaybackDiagnostics.log(
                    "genius url=$url htmlLen=${html.length} lines=${lines?.size}"
                )
                if (lines.isNullOrEmpty()) null else LyricsResponse(lines)
            }.onFailure {
                jukebox.music.data.PlaybackDiagnostics.log(
                    "genius miss: ${it.javaClass.simpleName}: ${it.message?.take(120)}"
                )
            }.getOrNull()
        }

    /** data-lyrics-container text → lines, Genius chrome stripped (regex/div-depth, no DOM lib). */
    private fun extractLyricsLines(html: String): List<LyricLine>? {
        val containers = ArrayList<String>()
        var from = 0
        while (true) {
            val marker = html.indexOf("data-lyrics-container", from)
            if (marker < 0) break
            val tagEnd = html.indexOf('>', marker)
            if (tagEnd < 0) break
            // Walk div depth to the matching close.
            var depth = 1
            var i = tagEnd + 1
            val start = i
            while (i < html.length && depth > 0) {
                val open = html.indexOf("<div", i)
                val close = html.indexOf("</div>", i)
                if (close < 0) { i = html.length; break }
                if (open in 0 until close) {
                    depth++
                    i = open + 4
                } else {
                    depth--
                    if (depth == 0) {
                        containers.add(html.substring(start, close))
                        i = close + 6
                        break
                    }
                    i = close + 6
                }
            }
            from = i
        }
        if (containers.isEmpty()) {
            val legacy = Regex("(?s)<div class=\"lyrics\".*?>(.*?)</div>").find(html)
                ?.groupValues?.getOrNull(1) ?: return null
            containers.add(legacy)
        }
        val text = containers.joinToString("\n") { container ->
            container
                .replace(Regex("(?is)<script.*?</script>"), "")
                .replace(Regex("(?is)<style.*?</style>"), "")
                .replace(Regex("(?is)<button.*?</button>"), "")
                .replace(Regex("(?is)<[^>]*data-exclude-from-selection[^>]*>.*?</[^>]+>"), " ")
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("(?i)<p[^>]*>"), "\n")
                .replace(Regex("<[^>]+>"), "")
        }
        val cleaned = decodeEntities(text)
            .replace(' ', ' ').replace('​', ' ').replace('﻿', ' ')
            .replace(Regex("""\d*You might also like""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\d*Embed\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank()) return null
        val out = ArrayList<LyricLine>()
        var lastGap = false
        for (rawLine in cleaned.lines()) {
            val line = rawLine.trim().replace(Regex("""\d*Embed\s*$""", RegexOption.IGNORE_CASE), "").trim()
            if (line.isEmpty()) {
                if (!lastGap && out.isNotEmpty()) {
                    out.add(LyricLine(timeMs = 0L, text = ""))
                    lastGap = true
                }
            } else {
                out.add(LyricLine(timeMs = 0L, text = line))
                lastGap = false
            }
        }
        while (out.isNotEmpty() && out.first().text.isBlank()) out.removeAt(0)
        while (out.isNotEmpty() && out.last().text.isBlank()) out.removeAt(out.lastIndex)
        return out.takeIf { it.isNotEmpty() }
    }

    private fun decodeEntities(s: String): String = s
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}

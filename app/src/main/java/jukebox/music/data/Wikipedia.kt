package jukebox.music.data

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.auth.YtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder

/**
 * Wikipedia summaries for Song DNA's bio/story fallbacks (Echo's Wikipedia
 * helper, adapted to the shared client). Every lookup is best-effort:
 * failures and disambiguation pages return null and the caller degrades.
 */
object Wikipedia {

    @Serializable
    data class WikiThumbnail(val source: String? = null)

    @Serializable
    data class WikiSummary(
        val title: String? = null,
        val extract: String? = null,
        val description: String? = null,
        val thumbnail: WikiThumbnail? = null,
        val type: String? = null
    )

    private fun ua(block: io.ktor.client.request.HttpRequestBuilder) {
        block.header("User-Agent", "Jukebox/2.1 (Android; song-dna)")
    }

    suspend fun fetchSummary(title: String): WikiSummary? = runCatching {
        val enc = URLEncoder.encode(title.replace(" ", "_"), "UTF-8").replace("+", "%20")
        YtSession.httpClient()
            .get("https://en.wikipedia.org/api/rest_v1/page/summary/$enc") { ua(this) }
            .body<WikiSummary>()
    }.getOrNull()?.takeIf {
        !it.extract.isNullOrBlank() && !it.extract.contains("may refer to", ignoreCase = true)
    }

    suspend fun searchWikipedia(
        query: String,
        filterKeywords: List<String> = emptyList()
    ): WikiSummary? = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val text = YtSession.httpClient()
                .get(
                    "https://en.wikipedia.org/w/api.php?action=query&list=search" +
                        "&srsearch=$enc&utf8=&format=json"
                ) { ua(this) }
                .bodyAsText()
            val root = Json.parseToJsonElement(text).jsonObject
            val search = (root["query"] as? JsonObject)?.get("search")
                as? kotlinx.serialization.json.JsonArray ?: return@runCatching null
            for (item in search) {
                val obj = item as? JsonObject ?: continue
                val itemTitle = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: continue
                val snippet = (obj["snippet"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val matches = filterKeywords.isEmpty() || filterKeywords.any {
                    snippet.contains(it, ignoreCase = true) ||
                        itemTitle.contains(it, ignoreCase = true)
                }
                if (matches) {
                    val summary = fetchSummary(itemTitle)
                    if (!summary?.extract.isNullOrBlank()) return@runCatching summary
                }
            }
            null
        }.getOrNull()
    }

    suspend fun fetchArtistBio(artistName: String): WikiSummary? {
        val clean = artistName.replace(Regex("(?i)\\s*-\\s*Topic|\\s*\\(.*\\)"), "").trim()
        if (clean.isBlank()) return null
        val direct = fetchSummary("$clean (musician)")
            ?: fetchSummary("$clean (singer)")
            ?: fetchSummary("$clean (composer)")
            ?: fetchSummary(clean)?.takeIf {
                val desc = it.description.orEmpty().lowercase()
                val ext = it.extract.orEmpty().lowercase()
                listOf(
                    "music", "singer", "composer", "artist", "band", "song",
                    "rapper", "producer", "playback"
                ).any { kw -> desc.contains(kw) || ext.contains(kw) }
            }
        if (direct != null) return direct
        return searchWikipedia(
            clean,
            listOf("singer", "composer", "musician", "band", "music", "artist", "rapper", "soundtrack")
        )
    }

    suspend fun fetchSongStory(
        songTitle: String,
        artistName: String?,
        albumTitle: String?
    ): WikiSummary? {
        val cleanTitle = songTitle
            .replace(Regex("(?i)\\s*\\(From.*?\\)|\\s*\\[.*?\\]|\\s*\\(Official.*?\\)|\\s*\\(Lyric.*?\\)"), "")
            .trim()
        if (cleanTitle.isNotBlank()) {
            val direct = fetchSummary("$cleanTitle (song)")
                ?: if (!artistName.isNullOrBlank()) {
                    fetchSummary("$cleanTitle ($artistName song)")
                } else {
                    null
                }
            if (direct != null) return direct
        }
        val fromMatch = Regex("(?i)\\(From\\s+[\"']?(.*?)[\"']?\\)").find(songTitle)
        if (fromMatch != null) {
            val movieName = fromMatch.groupValues[1].trim()
            if (movieName.isNotBlank()) {
                val ost = fetchSummary("$movieName (soundtrack)") ?: fetchSummary(movieName)
                if (ost != null) return ost
            }
        }
        if (!albumTitle.isNullOrBlank() && !albumTitle.equals("Unknown", ignoreCase = true)) {
            val albumSummary = fetchSummary("$albumTitle (soundtrack)")
                ?: fetchSummary("$albumTitle (album)")
                ?: fetchSummary(albumTitle)
            if (albumSummary != null) return albumSummary
        }
        if (cleanTitle.isNotBlank()) {
            return searchWikipedia(
                "$cleanTitle ${artistName.orEmpty()}",
                listOf("song", "soundtrack", "album", "single", "composed", "film", "music")
            )
        }
        return null
    }
}

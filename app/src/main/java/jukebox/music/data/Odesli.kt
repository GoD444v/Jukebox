package jukebox.music.data

import android.content.Context
import android.content.Intent
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Odesli (song.link) universal sharing, Echo-style: resolve a YouTube Music
 * URL to cross-platform links and share the best match (YouTube Music first,
 * then Spotify/Apple/etc.). The public API is keyless at low volume; every
 * failure falls back to sharing the plain YouTube Music URL.
 */
object Odesli {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun resolve(ytMusicUrl: String): String? = withContext(Dispatchers.IO) {
        cache[ytMusicUrl]?.let { return@withContext it }
        runCatching {
            val encoded = URLEncoder.encode(ytMusicUrl, "UTF-8")
            val conn = (URL(
                "https://api.song.link/v1-alpha.1/links?url=$encoded&userCountry=IN"
            ).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Jukebox/2.5 (Android; song-link)")
            }
            if (conn.responseCode != 200) return@runCatching null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val links = Json.parseToJsonElement(body).jsonObject["linksByPlatform"] as? JsonObject
                ?: return@runCatching null
            val preferred = listOf("youtubeMusic", "spotify", "appleMusic", "youtube", "deezer", "tidal")
            val picked = preferred.firstNotNullOfOrNull { key ->
                ((links[key] as? JsonObject)?.get("url")?.let { it as? kotlinx.serialization.json.JsonPrimitive })
                    ?.contentOrNull
            } ?: links.values.firstNotNullOfOrNull { entry ->
                ((entry as? JsonObject)?.get("url") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            }
            if (!picked.isNullOrBlank()) cache[ytMusicUrl] = picked
            picked
        }.getOrNull()
    }

    /**
     * Fire-and-forget variant for menus: runs on its own scope so dismissing
     * the caller (which cancels its composition-scoped jobs) cannot kill the
     * lookup before the chooser opens — that cancellation is exactly why
     * "Share everywhere" used to do nothing.
     */
    fun shareAsync(context: Context, song: SearchResult) {
        appScope.launch { share(context.applicationContext, song) }
    }

    /** Share [song] via its cross-platform link, falling back to the YouTube Music URL. */
    suspend fun share(context: Context, song: SearchResult) {
        val ytUrl = "https://music.youtube.com/watch?v=${song.videoId}"
        val link = resolve(ytUrl) ?: ytUrl
        val text = "${song.title} — ${song.artist}\n$link"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, song.title)
        }
        context.startActivity(Intent.createChooser(intent, "Share everywhere"))
    }
}

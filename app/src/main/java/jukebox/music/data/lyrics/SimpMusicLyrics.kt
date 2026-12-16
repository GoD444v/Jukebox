package jukebox.music.data.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.models.LyricsResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/**
 * SimpMusic lyrics (free, no key): GET {base}{videoId} →
 * { success, data: [{ durationSeconds, richSyncLyrics (TTML), syncedLyrics
 * (LRC), plainLyric }] }. Primary host with a fallback mirror. Own client
 * following that public API shape; parsing reuses Unison's TTML/LRC parsers.
 */
object SimpMusicLyrics {

    private val BASES = listOf(
        "https://api-lyrics.simpmusic.org/v1/",
        "https://vivi-yt-music-server.onrender.com/v1/"
    )

    private val http = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetch(videoId: String, durationMs: Long): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (videoId.length != 11) return@withContext null
                for (base in BASES) {
                    fetchFrom(base, videoId, durationMs)?.let { return@withContext it }
                }
                null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    private suspend fun fetchFrom(base: String, videoId: String, durationMs: Long): LyricsResponse? {
        val text = http.get(base + videoId) {
            header("User-Agent", "Jukebox/2.1")
            header("Accept", "application/json")
        }.bodyAsText()
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull()?.jsonObject
            ?: return null
        if (root["success"]?.jsonPrimitive?.booleanOrNull == false) return null
        val data = root["data"]?.jsonArray?.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
            ?.takeIf { it.isNotEmpty() } ?: return null

        val wantedSec = (durationMs / 1000).toInt()
        val candidates = if (wantedSec > 0) {
            data.filter { el ->
                val dur = el["durationSeconds"]?.jsonPrimitive?.longOrNull
                dur == null || abs(dur.toInt() - wantedSec) <= 10
            }.ifEmpty { data }
        } else {
            data
        }
        val best = if (wantedSec > 0) {
            candidates.minByOrNull { el ->
                val dur = el["durationSeconds"]?.jsonPrimitive?.longOrNull ?: 0L
                abs(dur.toInt() - wantedSec)
            } ?: candidates.first()
        } else {
            candidates.first()
        }
        fun str(key: String) =
            best[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

        str("richSyncLyrics")?.let { ttml ->
            UnisonLyrics.parseTtml(ttml)?.takeIf { it.isNotEmpty() }
                ?.let { return LyricsResponse(it) }
        }
        str("syncedLyrics")?.let { lrc ->
            UnisonLyrics.parseLrc(lrc)?.takeIf { it.isNotEmpty() }
                ?.let { return LyricsResponse(it) }
        }
        str("plainLyric")?.let { return LyricsResponse(emptyList(), it) }
        return null
    }
}

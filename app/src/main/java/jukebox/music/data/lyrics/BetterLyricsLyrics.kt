package jukebox.music.data.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.models.LyricsResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * BetterLyrics (key-less): Apple Music TTML, per-syllable, keyed on
 * title/artist/duration. Ported from Laya's BetterLyrics (GPL-3.0):
 * one GET to the extension's original host answering TTML directly.
 * Parsing reuses Unison's TTML parser. Null on any miss.
 */
object BetterLyricsLyrics {

    private const val BASE = "https://lyrics-api.boidu.dev/getLyrics"

    /** QQ Music karaoke timings through BetterLyrics' Portato endpoint
     *  (Laya's host; the newer Cloudflare API sits behind a Turnstile
     *  challenge a native client cannot answer). */
    const val PORTATO_BASE = "https://lyrics-api.boidu.dev/qq/getLyrics"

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

    suspend fun fetch(
        title: String,
        artist: String,
        durationMs: Long,
        base: String = BASE
    ): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                val body = http.get(base) {
                    header("User-Agent", "Jukebox/2.5")
                    header("Accept", "application/json")
                    parameter("s", title)
                    parameter("a", artist)
                    val seconds = durationMs / 1000
                    if (seconds > 0) parameter("d", seconds.toString())
                }.bodyAsText()
                // The API answers JSON envelopes, not raw documents: the
                // main endpoint {"ttml": "<tt …>"}, Portato (QQ) {"lyrics":
                // "<QrcInfos>…"}. Feeding either envelope to one parser
                // yielded nothing — unwrap, then dispatch on the format.
                val content = if (body.trimStart().startsWith("{")) {
                    runCatching {
                        val obj = Json.parseToJsonElement(body).jsonObject
                        listOf("ttml", "lyrics", "lrc", "content", "text")
                            .firstNotNullOfOrNull { obj[it]?.jsonPrimitive?.contentOrNull }
                    }.getOrNull() ?: body
                } else {
                    body
                }
                val parsed = if (QrcLyrics.looksLike(content)) {
                    QrcLyrics.parse(content)
                } else {
                    UnisonLyrics.parseTtml(content)?.takeIf { it.isNotEmpty() }
                }
                if (parsed == null) {
                    jukebox.music.data.PlaybackDiagnostics.log(
                        "betterlyrics miss body=${body.take(140)}"
                    )
                }
                parsed?.let { LyricsResponse(it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }
}

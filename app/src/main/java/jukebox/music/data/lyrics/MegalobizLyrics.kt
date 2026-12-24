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

/**
 * Megalobiz (line-synced community LRC, scraped). Ported from Laya's
 * Megalobiz (GPL-3.0): searchall → first /lrc/maker/download link → page
 * body span → strip tags/entities → Unison's LRC parser.
 */
object MegalobizLyrics {

    private const val BASE = "https://www.megalobiz.com"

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

    private val LRC_LINK = Regex("""href=["'](/lrc/maker/download/[^"']+)["']""", RegexOption.IGNORE_CASE)
    private val LRC_BODY = Regex(
        """id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    suspend fun fetch(title: String, artist: String): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                val search = http.get("$BASE/searchall") {
                    header("User-Agent", "Jukebox/2.5")
                    parameter("qry", "$artist $title".trim())
                }.bodyAsText()
                val path = LRC_LINK.find(search)?.groupValues?.get(1) ?: return@withContext null
                val page = http.get(BASE + path.replace("&amp;", "&")) {
                    header("User-Agent", "Jukebox/2.5")
                }.bodyAsText()
                val raw = LRC_BODY.find(page)?.groupValues?.get(1) ?: return@withContext null
                val lrc = raw.replace(Regex("""(?i)<br\s*/?>"""), "\n")
                    .replace(Regex("""<[^>]+>"""), "")
                    .let(::decodeEntities)
                UnisonLyrics.parseLrc(lrc)?.takeIf { lines -> lines.any { it.text.isNotBlank() } }
                    ?.let { LyricsResponse(it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    private fun decodeEntities(text: String): String {
        var out = text
            .replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">")
        out = Regex("""&#x([0-9a-fA-F]+);""").replace(out) {
            it.groupValues[1].toIntOrNull(16)?.let { c -> String(Character.toChars(c)) } ?: it.value
        }
        out = Regex("""&#(\d+);""").replace(out) {
            it.groupValues[1].toIntOrNull()?.let { c -> String(Character.toChars(c)) } ?: it.value
        }
        return out.replace("&amp;", "&")
    }
}

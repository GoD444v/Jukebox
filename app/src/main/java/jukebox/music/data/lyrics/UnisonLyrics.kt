package jukebox.music.data.lyrics

import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import jukebox.music.data.models.LyricsResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/** Unison lyrics (Better Lyrics crowd-sourced API, no key needed).
 *  GET /lyrics?song=&artist=&duration=(sec) → { success, data: { lyrics, format }}.
 *  Hand-parsed JSON DOM (no serialization plugin here). Null on any miss. */
object UnisonLyrics {

    private val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 8_000
        }
    }

    suspend fun fetch(title: String, artist: String, durationMs: Long): LyricsResponse? =
        withContext(Dispatchers.IO) {
            try {
                if (title.isBlank()) return@withContext null
                val text = http.get("https://unison.boidu.dev/lyrics") {
                    parameter("song", title.trim())
                    if (artist.isNotBlank()) parameter("artist", artist.trim())
                    if (durationMs > 0) parameter("duration", durationMs / 1000)
                }.bodyAsText()
                parseEnvelope(Json.parseToJsonElement(text) as? JsonObject)
                    ?: fetchFuzzy(title.trim(), artist.trim(), durationMs)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            }
        }

    /** Exact envelope shared by /lyrics and /lyrics/{id}. */
    private fun parseEnvelope(root: JsonObject?): LyricsResponse? {
        if (root == null) return null
        if (root["success"]?.jsonPrimitive?.booleanOrNull == false) return null
        val data = root["data"] as? JsonObject ?: return null
        val raw = data["lyrics"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: return null
        return when (data["format"]?.jsonPrimitive?.contentOrNull?.lowercase()) {
            "ttml" -> parseTtml(raw)?.let { LyricsResponse(it) }
            "lrc" -> parseLrc(raw)?.let { LyricsResponse(it) }
            else -> LyricsResponse(emptyList(), raw.trim())
        }
    }

    /** Fuzzy fallback: /lyrics/search?q= → closest title+artist id → /lyrics/{id}. */
    private suspend fun fetchFuzzy(title: String, artist: String, durationMs: Long = 0L): LyricsResponse? {
        val text = http.get("https://unison.boidu.dev/lyrics/search") {
            parameter("q", "$title $artist".trim())
        }.bodyAsText()
        val items = (Json.parseToJsonElement(text) as? JsonObject)
            ?.get("data") as? JsonArray ?: return null
        val ct = title.lowercase()
        val ca = artist.lowercase()
        val hit = items.mapNotNull { it as? JsonObject }.firstOrNull { o ->
            val s = o["song"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val a = o["artist"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val f = o["format"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            // A blank candidate artist must not pass a named-artist query
            // (contains("") is always true), and a known duration must fit.
            val artistOk = ca.isEmpty() || (a.isNotEmpty() && (a.contains(ca) || ca.contains(a)))
            val candMs = o["duration"]?.jsonPrimitive?.let {
                it.longOrNull?.times(1000) ?: it.doubleOrNull?.times(1000)?.toLong()
            } ?: 0L
            val durationOk = durationMs <= 0L || candMs <= 0L ||
                kotlin.math.abs(candMs - durationMs) <= 15_000L
            (s == ct || (ct.isNotEmpty() && s.contains(ct)) || (s.isNotEmpty() && ct.contains(s))) &&
                artistOk && durationOk &&
                (f == "ttml" || f == "lrc")
        } ?: return null
        val id = hit["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val detail = http.get("https://unison.boidu.dev/lyrics/$id").bodyAsText()
        return parseEnvelope(Json.parseToJsonElement(detail) as? JsonObject)
    }

    /** TTML <p begin> lines + <span begin end> words (Apple-style richsync). */
    /** Internal: shared with the Paxsenix/SimpMusic clients (same TTML shape). */
    internal fun parseTtml(raw: String): List<LyricLine>? = try {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(StringReader(raw))
        val out = ArrayList<LyricLine>(64)
        val lineText = StringBuilder()
        var words = ArrayList<LyricWord>(8)
        // Untrimmed span texts, parallel to [words]: the only place the
        // syllable-vs-word boundary survives (see the </p> handling below).
        val rawSpans = ArrayList<String>(8)
        var inP = false
        // Stack so nested syllable spans keep their parent text (a single
        // cleared buffer lost everything before the nested span).
        var lineBegin = -1L
        val spanStack = ArrayDeque<Triple<StringBuilder, Long, Boolean>>()
        val spaceBefore = ArrayList<Boolean>()
        var pendingSpace = false
        var spanStart = -1L
        var spanEnd = -1L
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                    "p" -> {
                        inP = true
                        lineBegin = ttmlTime(parser.getAttributeValue(null, "begin")) ?: -1L
                        lineText.clear()
                        words = ArrayList(8)
                        rawSpans.clear()
                        spanStack.clear()
                        spaceBefore.clear()
                        pendingSpace = false
                    }
                    "span" -> if (inP) {
                        spanStack.addLast(
                            Triple(
                                StringBuilder(),
                                ttmlTime(parser.getAttributeValue(null, "begin")) ?: -1L,
                                pendingSpace
                            )
                        )
                        pendingSpace = false
                        spanStart = spanStack.last().second
                        spanEnd = ttmlTime(parser.getAttributeValue(null, "end")) ?: -1L
                    }
                }
                XmlPullParser.TEXT -> {
                    val top = spanStack.lastOrNull()
                    if (top != null) top.first.append(parser.text)
                    else if (inP) {
                        lineText.append(parser.text)
                        if (parser.text.any { it.isWhitespace() }) pendingSpace = true
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "span" -> {
                        val popped = spanStack.removeLastOrNull()
                        if (popped != null && inP) {
                            val (buf, start, spaceBeforeSpan) = popped
                            val w = buf.toString().trim()
                            if (w.isNotEmpty() && start >= 0) {
                                words.add(LyricWord(w, start, if (spanEnd >= 0) spanEnd else start))
                                rawSpans.add(buf.toString())
                                spaceBefore.add(spaceBeforeSpan)
                            }
                            // Nested text belongs to the parent span/line too.
                            val parent = spanStack.lastOrNull()
                            if (parent != null) parent.first.append(buf) else lineText.append(buf)
                        }
                        spanStart = spanStack.lastOrNull()?.second ?: -1L
                    }
                    "p" -> {
                        inP = false
                        val text = lineText.toString().trim().replace(Regex("\\s+"), " ")
                        // Syllable spans of one word have no whitespace between
                        // them ("Nev"+"er"); word spans do. Mark fragments so
                        // the renderer joins them instead of splitting words.
                        val spaced = words.mapIndexed { i, word ->
                            val raw = rawSpans.getOrNull(i).orEmpty()
                            val nextRaw = rawSpans.getOrNull(i + 1)
                            val joinsNext = nextRaw != null && raw.isNotEmpty() &&
                                !raw.last().isWhitespace() && !nextRaw.first().isWhitespace()
                            // Whitespace text between spans is a word boundary
                            // even when neither span carries it internally.
                            val spaceAfter = !joinsNext || spaceBefore.getOrNull(i + 1) == true
                            if (spaceAfter) word else word.copy(spaceAfter = false)
                        }
                        if (lineBegin >= 0 && text.isNotEmpty()) out.add(LyricLine(lineBegin, text, spaced))
                    }
                }
            }
            ev = parser.next()
        }
        out.sortBy { it.timeMs }
        out.takeIf { it.isNotEmpty() }
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        null
    }

    /** Parses `[mm:ss.xx] words` lines. Null when there is nothing usable. */
    /** Internal: shared with the Paxsenix/SimpMusic clients. */
    internal fun parseLrc(raw: String): List<LyricLine>? {
        val tag = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
        val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
        val offsetMs = offsetTag.find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val out = ArrayList<LyricLine>(64)
        for (line in raw.lineSequence()) {
            var cursor = 0
            val times = mutableListOf<Long>()
            while (true) {
                val m = tag.find(line, cursor) ?: break
                if (m.range.first != cursor) break
                val min = m.groupValues[1].toLongOrNull() ?: break
                val sec = m.groupValues[2].toLongOrNull() ?: break
                val frac = m.groupValues[3]
                val fracMs = frac.take(3).padEnd(3, '0').toLongOrNull()?.takeIf { frac.isNotEmpty() } ?: 0L
                val ms = min * 60_000 + sec * 1_000 + fracMs
                times.add((ms - offsetMs).coerceAtLeast(0L))
                cursor = m.range.last + 1
            }
            if (times.isEmpty()) continue
            val text = line.substring(cursor).trim()
            if (text.isBlank()) continue
            times.forEach { out.add(LyricLine(it, text)) }
        }
        if (out.isEmpty()) return null
        out.sortBy { it.timeMs }; return out
    }

    /** TTML clock: "12.000" or "m:ss.mmm" (also h:mm:ss.mmm) → ms. */
    private fun ttmlTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return try {
            val parts = s.trim().split(':')
            val last = parts.last().split('.', ',')
            var ms = last[0].toLong() * 1_000 + (last.getOrNull(1)?.take(3)?.padEnd(3, '0')?.toLong() ?: 0L)
            var unit = 60_000L
            for (i in parts.size - 2 downTo 0) { ms += parts[i].toLong() * unit; unit *= 60 }
            ms
        } catch (_: Exception) { null }
    }
}

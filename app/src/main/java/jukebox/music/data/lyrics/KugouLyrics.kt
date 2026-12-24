package jukebox.music.data.lyrics

// ponytail: KRC algorithm ported from kugou-lyric (ISC) — see licenses/KUGOU-ISC.txt
// SPDX-License-Identifier: GPL-3.0-or-later
import android.util.Base64
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import jukebox.music.data.models.LyricsResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLQueryComponent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

object KugouLyrics {
    private const val SEARCH_URL = "https://lyrics.kugou.com/search"
    private const val SONG_SEARCH_URL = "https://mobileservice.kugou.com/api/v3/search/song"
    private const val DOWNLOAD_URL = "https://lyrics.kugou.com/download"
    private val KEY = byteArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206.toByte(), 210.toByte(), 110, 105)
    private val json = Json { ignoreUnknownKeys = true }
    private val lineHead = Regex("""^((?:\[\d+,\d+\])+)(.*)$""")
    private val headTag = Regex("""\[(\d+),(\d+)\]""")
    private val wordTag = Regex("""<(\d+),(\d+)(?:,\d+)?>([^<]*)""")
    private val lrcLine = Regex("""^((?:\[\d+:\d+(?:[.:]\d+)?\])+)(.*)$""")
    private val lrcTag = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?\]""")

    private val http = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }

    /**
     * Laya's KuGou flow (GPL-3.0): keyword is "Title - Artist"; song hashes
     * come from the mobile search endpoint first (cuts within 8s of the
     * playing track, closest first), lyrics candidates are searched against
     * the recording's hash, and the keyword lyrics search is only the
     * fallback. A keyword-only search on lyrics.kugou.com returns no
     * candidates at all for most Western tracks — the hash is the way in.
     */
    suspend fun fetch(title: String, artist: String, durationMs: Long): LyricsResponse? {
        return try {
            val keyword = "${title.stripParenthetical()} - ${artist.stripParenthetical()}"
                .trim().trimEnd('-').trim()
            val seconds = (durationMs / 1000).toInt()
            val byHash = searchSongs(keyword, seconds).firstNotNullOfOrNull { hash ->
                val first = searchLyrics(hash = hash)?.firstOrNull() ?: return@firstNotNullOfOrNull null
                val id = first["id"]?.jsonPrimitive?.content ?: return@firstNotNullOfOrNull null
                val key = first["accesskey"]?.jsonPrimitive?.content ?: return@firstNotNullOfOrNull null
                id to key
            }
            val candidate = byHash ?: searchLyrics(keyword = keyword, seconds = seconds)
                ?.let { cands -> pickCandidate(cands, durationMs) }
                ?: return null
            val id = candidate.first
            val key = candidate.second
            download(id, key, "lrc")?.let { text ->
                val cleaned = text.stripCredits()
                if (!cleaned.isInstrumentalNotice()) parseLrc(cleaned)
                else null
            }?.takeIf { it.lines.isNotEmpty() }
                ?: download(id, key, "krc")?.let { parseKrc(it) }?.takeIf { it.lines.isNotEmpty() }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private suspend fun searchSongs(keyword: String, seconds: Int): List<String> {
        return try {
            val text = http.get(SONG_SEARCH_URL) {
                parameter("version", "9108"); parameter("plat", "0")
                parameter("pagesize", "8"); parameter("showtype", "0")
                url.parameters.append("keyword", keyword)
            }.bodyAsText()
            val info = json.parseToJsonElement(text).jsonObject["data"]?.jsonObject
                ?.get("info") as? kotlinx.serialization.json.JsonArray
                ?: return emptyList()
            info.mapNotNull { el ->
                val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val hash = o["hash"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val dur = o["duration"]?.jsonPrimitive?.intOrNull ?: -1
                hash to dur
            }.filter { seconds <= 0 || kotlin.math.abs(it.second - seconds) <= 8 }
                .sortedBy { kotlin.math.abs(it.second - seconds) }
                .map { it.first }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
    }

    private suspend fun searchLyrics(hash: String? = null, keyword: String? = null, seconds: Int = -1)
        : List<kotlinx.serialization.json.JsonObject>? {
        if (hash == null && keyword == null) return null
        return try {
            val text = http.get(SEARCH_URL) {
                parameter("ver", "1"); parameter("man", "yes"); parameter("client", "pc")
                if (hash != null) {
                    url.parameters.append("hash", hash)
                } else if (keyword != null) {
                    url.parameters.append("keyword", keyword)
                    if (seconds > 0) parameter("duration", seconds * 1000L)
                }
            }.bodyAsText()
            if (text.isBlank()) return null
            (json.parseToJsonElement(text).jsonObject["candidates"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    /** Closest-duration candidate (duration unknown -> relevance order). */
    private fun pickCandidate(
        cands: List<kotlinx.serialization.json.JsonObject>,
        durationMs: Long,
    ): Pair<String, String>? {
        var bestId = ""; var bestKey = ""; var bestDelta = Double.MAX_VALUE
        var firstId = ""; var firstKey = ""
        for (o in cands) {
            val id = o["id"]?.jsonPrimitive?.content ?: continue
            val key = o["accesskey"]?.jsonPrimitive?.content ?: continue
            if (firstId.isEmpty()) { firstId = id; firstKey = key }
            val durRaw = o["duration"]?.jsonPrimitive?.longOrNull
                ?: o["duration"]?.jsonPrimitive?.intOrNull?.toLong()
                ?: o["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: continue
            val durSec = if (durRaw > 100000) durRaw / 1000.0 else durRaw.toDouble()
            val d = kotlin.math.abs(durSec - durationMs / 1000.0)
            if (d < bestDelta) { bestDelta = d; bestId = id; bestKey = key }
        }
        if (durationMs <= 0) { bestId = firstId; bestKey = firstKey }
        return if (bestId.isEmpty()) null else bestId to bestKey
    }

    private fun String.stripParenthetical(): String =
        replace(Regex("""[(（].*?[)）]"""), "").trim().ifBlank { this }

    /** KuGou credit lines ("词曲：…") at either end are not sung words (Laya). */
    private fun String.stripCredits(): String {
        val stamped = Regex("""\[\d{2}:\d{2}\.\d{2,3}].*""")
        val credit = Regex(""".+][^\[]+[:：].+""")
        val lines = lineSequence().filter { stamped.matches(it) }.toList()
        if (lines.isEmpty()) return this
        val headLimit = minOf(30, lines.lastIndex)
        val headCut = (headLimit downTo 0).firstOrNull { credit.matches(lines[it]) }?.let { it + 1 } ?: 0
        val body = lines.drop(headCut)
        if (body.isEmpty()) return this
        val tailLimit = minOf(30, body.lastIndex)
        val tailCut = (0..tailLimit).firstOrNull { credit.matches(body[body.lastIndex - it]) }?.let { it + 1 } ?: 0
        return body.dropLast(tailCut).joinToString("\n")
    }

    private fun String.isInstrumentalNotice(): Boolean {
        val stamp = Regex("""\[\d{2}:\d{2}\.\d{2,3}]""")
        val instrumental = Regex("""纯音乐.*欣赏""")
        val lines = lineSequence().map { it.replace(stamp, "").trim() }.filter { it.isNotEmpty() }.toList()
        return lines.isNotEmpty() && lines.all { instrumental.containsMatchIn(it) }
    }

    private suspend fun download(id: String, key: String, fmt: String): String? {
        return try {
            val url = "$DOWNLOAD_URL?ver=1&client=pc&id=${id.encodeURLQueryComponent()}" +
                "&accesskey=${key.encodeURLQueryComponent()}&fmt=$fmt&charset=utf8"
            val el = json.parseToJsonElement(http.get(url).bodyAsText()).jsonObject
            val content = el["content"]?.jsonPrimitive?.content ?: return null
            if (content.isBlank()) return null
            val raw = Base64.decode(content, Base64.DEFAULT)
            if (fmt == "krc") decodeKrc(raw) else String(raw, Charsets.UTF_8)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private fun decodeKrc(raw: ByteArray): String? {
        return try {
            if (raw.size <= 4) return null
            val xored = ByteArray(raw.size - 4) { i -> (raw[i + 4].toInt() xor KEY[i % KEY.size].toInt()).toByte() }
            String(inflate(xored), Charsets.UTF_8)
        } catch (_: Exception) { null }
    }

    private fun inflate(data: ByteArray): ByteArray {
        val inf = Inflater()
        return try {
            inf.setInput(data)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0) { if (inf.needsInput()) break else continue }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } finally { inf.end() }
    }

    private fun parseKrc(text: String): LyricsResponse {
        val lines = mutableListOf<LyricLine>()
        for (raw in text.split("\n")) {
            val line = raw.trim().trim('\uFEFF').ifEmpty { continue }
            if (line.startsWith("[ti:") || line.startsWith("[ar:") || line.startsWith("[al:") ||
                line.startsWith("[by:") || line.startsWith("[offset:")) continue
            val m = lineHead.find(line) ?: continue
            val tags = headTag.findAll(m.groupValues[1]).toList().ifEmpty { continue }
            val body = m.groupValues[2]
            val words = wordTag.findAll(body).map {
                Triple(it.groupValues[1].toLongOrNull() ?: 0L, it.groupValues[2].toLongOrNull() ?: 0L, it.groupValues[3])
            }.filter { it.third.isNotEmpty() }.toList().ifEmpty { continue }
            for (t in tags) {
                val start = t.groupValues[1].toLongOrNull() ?: continue
                val ws = words.map { (off, dur, txt) -> LyricWord(txt, start + off, start + off + dur) }
                val txt = StringBuilder().apply { words.forEach { append(it.third) } }.toString().trim()
                if (txt.isNotEmpty()) lines.add(LyricLine(start, txt, ws))
            }
        }
        lines.sortBy { it.timeMs }
        return LyricsResponse(lines, lines.joinToString("\n") { it.text })
    }

    private fun parseLrc(text: String): LyricsResponse {
        val lines = mutableListOf<LyricLine>()
        val offsetMs = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        for (raw in text.split("\n")) {
            val line = raw.trim().trim('\uFEFF').ifEmpty { continue }
            if (line.startsWith("[ti:") || line.startsWith("[ar:") || line.startsWith("[al:") ||
                line.startsWith("[by:") || line.startsWith("[offset:")) continue
            val m = lrcLine.find(line) ?: continue
            val txt = m.groupValues[2].trim().ifEmpty { continue }
            for (t in lrcTag.findAll(m.groupValues[1])) {
                val min = t.groupValues[1].toLongOrNull() ?: continue
                val sec = t.groupValues[2].toLongOrNull() ?: continue
                val frac = t.groupValues[3]
                val ms = frac.take(3).padEnd(3, '0').toLongOrNull()?.takeIf { frac.isNotEmpty() } ?: 0L
                lines.add(LyricLine(((min * 60 + sec) * 1000 + ms - offsetMs).coerceAtLeast(0L), txt))
            }
        }
        lines.sortBy { it.timeMs }
        return LyricsResponse(lines, lines.joinToString("\n") { it.text })
    }
}

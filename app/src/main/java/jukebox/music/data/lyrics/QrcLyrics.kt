package jukebox.music.data.lyrics

import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord

/**
 * QQ Music QRC karaoke lyrics (BetterLyrics Portato): `[lineStart,lineDur]`
 * lines whose words carry `(absStart,dur)` suffix stamps (a prefix-stamped
 * variant exists too). Ported structure from Laya's KaraokeLrc (GPL-3.0),
 * simplified to Jukebox's LyricLine/LyricWord model. Null when no timed
 * lines parse.
 */
object QrcLyrics {

    private val LINE = Regex("""^\[(\d{1,8}),(\d{1,8})](.*)$""")
    private val SUFFIX_WORD = Regex("""([^()]*)\((\d{1,8}),(\d{1,8})(?:,\d{1,8})?\)""")
    private val PREFIX_WORD = Regex("""\((\d{1,8}),(\d{1,8})(?:,\d{1,8})?\)([^()]*)""")
    private val WORD_TIME = Regex("""\(\d{1,8},\d{1,8}(?:,\d{1,8})?\)""")
    private val CONTENT = Regex("""LyricContent\s*=\s*"([^"]*)""", RegexOption.IGNORE_CASE)

    fun looksLike(raw: String): Boolean {
        if (CONTENT.containsMatchIn(raw)) return true
        return raw.lineSequence().any { line ->
            LINE.matchEntire(line.trim())?.groupValues?.get(3)?.let { body ->
                SUFFIX_WORD.containsMatchIn(body) || PREFIX_WORD.containsMatchIn(body)
            } == true
        }
    }

    fun parse(raw: String): List<LyricLine>? {
        val rows = lyricContent(raw).lineSequence().mapNotNull { source ->
            val match = LINE.matchEntire(source.trim()) ?: return@mapNotNull null
            val lineStart = match.groupValues[1].toLong()
            val body = match.groupValues[3]
            val words = wordsFromSuffix(body) ?: wordsFromPrefix(body, lineStart)
                ?: return@mapNotNull null
            val text = decodeEntities(body.replace(WORD_TIME, ""))
                .replace(Regex("""\s+"""), " ").trim()
            if (text.isEmpty() || words.isEmpty()) return@mapNotNull null
            LyricLine(
                timeMs = minOf(lineStart, words.first().startMs),
                text = text,
                words = words,
            )
        }.sortedBy { it.timeMs }.toList()
        return rows.takeIf { it.isNotEmpty() }
    }

    /** `word(absStart,dur)` runs; a trailing space in the fragment ends a word. */
    private fun wordsFromSuffix(body: String): List<LyricWord>? {
        val runs = SUFFIX_WORD.findAll(body).toList()
        if (runs.isEmpty()) return null
        val words = mutableListOf<LyricWord>()
        for (run in runs) {
            val frag = decodeEntities(run.groupValues[1])
            val text = frag.trim()
            val start = run.groupValues[2].toLong()
            val end = start + run.groupValues[3].toLong()
            when {
                text.isEmpty() -> {
                    // A bare-space fragment is a word boundary.
                    if (frag.isNotEmpty() && words.isNotEmpty()) {
                        words[words.lastIndex] = words.last().copy(spaceAfter = true)
                    }
                }
                else -> words.add(
                    LyricWord(text, start, end, spaceAfter = frag.endsWith(" "))
                )
            }
        }
        return words.takeIf { it.isNotEmpty() }
    }

    /** `(offset,dur)word` runs with offsets relative to the line start. */
    private fun wordsFromPrefix(body: String, lineStart: Long): List<LyricWord>? {
        val runs = PREFIX_WORD.findAll(body).toList()
        if (runs.isEmpty()) return null
        val words = runs.mapNotNull { run ->
            val text = decodeEntities(run.groupValues[3]).trim()
            if (text.isEmpty()) return@mapNotNull null
            val start = lineStart + run.groupValues[1].toLong()
            LyricWord(
                text, start, start + run.groupValues[2].toLong(),
                spaceAfter = run.groupValues[3].endsWith(" "),
            )
        }
        return words.takeIf { it.isNotEmpty() }
    }

    private fun lyricContent(raw: String): String =
        CONTENT.find(raw)?.groupValues?.get(1)
            ?.replace("&quot;", "\"")?.replace("&apos;", "'")
            ?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&amp;", "&")
            ?: raw

    private fun decodeEntities(s: String): String = s
        .replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
}

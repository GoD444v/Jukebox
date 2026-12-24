package jukebox.music.data.lyrics

/**
 * Title/artist cleaning for lyrics searches. Ported from Laya's
 * LyricsQuery (GPL-3.0): YouTube titles carry credits and packaging
 * ("Dracula (feat. JENNIE)", "Song (Official Video)") that no catalogue
 * filed the recording under, so searches strip them once, centrally.
 * Words that name a different recording (Remix, Live, Acoustic) stay.
 */
fun String.forLyricsSearch(): String {
    var name = this
    CREDITS.forEach { pattern -> name = pattern.replace(name, " ") }
    return name.replace(WHITESPACE, " ").trim().trimEnd(',', '-', '–', '—').trim()
        .ifBlank { trim() }
}

/** "The Stranglers - Topic" → "The Stranglers" (auto-generated channels). */
fun String.artistForLyricsSearch(): String =
    removeSuffix(" - Topic").trim().ifBlank { trim() }

private val WHITESPACE = Regex("""\s+""")

private val CREDITS = listOf(
    Regex("""\s*[(\[]\s*(feat|ft|featuring|with)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE),
    Regex("""\s+(feat|ft|featuring)\.?\s+.*$""", RegexOption.IGNORE_CASE),
    Regex(
        """\s*[(\[]\s*(official\s*)?(music\s*)?""" +
            """(video|audio|visuali[sz]er|lyrics?\s*video|lyrics?|m/?v|hd|hq|4k|full\s*song)""" +
            """\s*[)\]]""",
        RegexOption.IGNORE_CASE,
    ),
    Regex("""\s*[(\[]\s*official\s*[)\]]""", RegexOption.IGNORE_CASE),
)

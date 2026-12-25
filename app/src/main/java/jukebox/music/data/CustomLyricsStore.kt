package jukebox.music.data

import android.content.Context
import android.content.SharedPreferences
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricsResponse

/**
 * Per-song custom lyrics (Echo's Edit lyrics / Custom Lyrics): the user's own
 * text for a videoId, kept on device and consulted before every provider and
 * cache tier in [LyricsRepository.getSyncedLyrics]. Stored as the raw editor
 * text; [parse] turns it into synced lines. Lines may carry LRC timestamps
 * (`[mm:ss.xx]`) — those are honored; plain lines are spread evenly across
 * the song duration the player reports at fetch time.
 */
object CustomLyricsStore {
    private const val PREFS = "custom_lyrics"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Synchronized
    private fun store(context: Context): SharedPreferences =
        prefs ?: context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .also { prefs = it }

    fun get(context: Context, videoId: String): String? {
        if (videoId.isBlank()) return null
        return store(context).getString(videoId, null)?.takeIf { it.isNotBlank() }
    }

    fun has(context: Context, videoId: String): Boolean = get(context, videoId) != null

    /** Blank text clears the override (same as [remove]). */
    fun put(context: Context, videoId: String, text: String) {
        if (videoId.isBlank()) return
        val edit = store(context).edit()
        if (text.isBlank()) edit.remove(videoId) else edit.putString(videoId, text)
        edit.commit()
    }

    fun remove(context: Context, videoId: String) {
        if (videoId.isBlank()) return
        store(context).edit().remove(videoId).commit()
    }

    fun parse(context: Context, videoId: String, durationMs: Long): LyricsResponse? =
        get(context, videoId)?.let { parseText(it, durationMs) }

    fun parseText(raw: String, durationMs: Long): LyricsResponse? {
        val lines = raw.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return null
        val stamp = Regex("""^\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]\s*(.*)$""")
        val timed = lines.mapNotNull { line ->
            val m = stamp.matchEntire(line) ?: return@mapNotNull null
            val minutes = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val seconds = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val frac = m.groupValues[3].padEnd(3, '0').toLongOrNull() ?: 0L
            LyricLine(
                timeMs = minutes * 60_000L + seconds * 1_000L + frac,
                text = m.groupValues[4].trim()
            )
        }
        val parsed = if (timed.size == lines.size) {
            timed.sortedBy { it.timeMs }
        } else {
            val texts = lines.map { stamp.replace(it, "$4").trim() }
            val step = if (durationMs > 0) durationMs / texts.size.coerceAtLeast(1) else 0L
            texts.mapIndexed { index, text -> LyricLine(timeMs = index * step, text = text) }
        }
        return LyricsResponse(
            lines = parsed,
            plainText = parsed.joinToString("\n") { it.text },
            provider = "Custom"
        )
    }
}

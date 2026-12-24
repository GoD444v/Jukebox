package jukebox.music.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Per-episode resume positions for YouTube Music podcast episodes.
 *
 * Episodes are long and are frequently paused; remembering the last second
 * played locally makes tapping an episode again continue where the listener
 * stopped. YouTube Music's own account state is not written from here.
 */
object PodcastProgress {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences("podcast_progress", Context.MODE_PRIVATE)
        }
    }

    fun get(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        return prefs?.getLong(videoId, 0L) ?: 0L
    }

    fun save(videoId: String, positionMs: Long) {
        if (videoId.isBlank()) return
        val value = positionMs.coerceAtLeast(0L)
        prefs?.edit()?.putLong(videoId, value)?.apply()
    }

    /** Every saved resume position (backup export / cross-device file sync). */
    fun snapshot(): Map<String, Long> =
        prefs?.all?.entries?.mapNotNull { (k, v) ->
            (v as? Long)?.let { k to it }
        }?.toMap().orEmpty()

    /** Merges positions from a backup into the local store (never clears). */
    fun restoreAll(values: Map<String, Long>) {
        val editor = prefs?.edit() ?: return
        values.forEach { (k, v) -> if (k.isNotBlank() && v > 0L) editor.putLong(k, v) }
        editor.apply()
    }
}

package jukebox.music.data

import android.content.Context
import android.content.SharedPreferences
import jukebox.music.data.models.SearchResult

/**
 * Last fetched tracklist per browse id, kept on disk so a playlist opened
 * online still lists its songs offline.
 *
 * YouTube playlist/album pages are network-only in the repository: without
 * this, an offline cold start rendered the detail screen empty ("no playlist")
 * until the app was force-stopped and reopened with a connection, even though
 * every local playlist (Room rows) worked offline all along. Echo caches the
 * songs beside the playlist in its database at browse time, so its detail page
 * lists tracks offline and only the thumbnails wait for the network. This is
 * the same idea in Jukebox's existing SharedPreferences idiom (see
 * AccountLibrary, whose list cache this complements one level down).
 *
 * One row per line, fields joined by the unit separator — titles cannot
 * contain either character in practice, and [clean] strips both regardless.
 * Written with commit() so a force-stop right after browsing cannot lose the
 * snapshot to an async flush that never ran.
 */
object PlaylistDetailCache {
    private const val PREFS = "playlist_detail_cache"
    private const val SEP = "\u001F"

    private var prefs: SharedPreferences? = null

    /** Called once from Application.onCreate, next to AccountLibrary.init. */
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun get(browseId: String): DetailPage? {
        val store = prefs ?: return null
        val raw = store.getString(browseId, null) ?: return null
        return runCatching { parse(raw) }.getOrNull()
    }

    fun put(browseId: String, page: DetailPage) {
        val store = prefs ?: return
        if (page.tracks.isEmpty()) return
        runCatching { store.edit().putString(browseId, write(page)).commit() }
    }

    private fun clean(value: String): String =
        value.replace(SEP, " ").replace("\n", " ").replace("\r", " ")

    private fun write(page: DetailPage): String = buildString {
        append(listOf(page.title, page.subtitle, page.thumbnailUrl).joinToString(SEP) { clean(it) })
        page.tracks.forEach { t ->
            append('\n')
            append(
                listOf(
                    t.videoId, t.title, t.artist, t.thumbnailUrl, t.setVideoId,
                    if (t.isVideoSong) "1" else "0"
                ).joinToString(SEP) { clean(it) }
            )
        }
    }

    private fun parse(raw: String): DetailPage? {
        val lines = raw.lineSequence().toList()
        if (lines.isEmpty()) return null
        val header = lines.first().split(SEP)
        if (header.size < 3) return null
        val tracks = lines.drop(1).mapNotNull { line ->
            val f = line.split(SEP)
            if (f.size < 6 || f[0].isBlank()) return@mapNotNull null
            SearchResult(
                videoId = f[0],
                title = f[1],
                artist = f[2],
                thumbnailUrl = f[3],
                isVideoSong = f[5] == "1",
                setVideoId = f[4]
            )
        }
        if (tracks.isEmpty()) return null
        return DetailPage(
            title = header[0],
            subtitle = header[1],
            thumbnailUrl = header[2],
            tracks = tracks
        )
    }
}

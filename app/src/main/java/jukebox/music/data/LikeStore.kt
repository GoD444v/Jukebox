package jukebox.music.data

import android.content.Context
import android.content.SharedPreferences
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local mirror of the user's like/dislike reactions, keyed by videoId.
 *
 * Toggling a reaction updates this store immediately and (when signed in)
 * syncs to YouTube Music from the ViewModel; signed out, the heart still
 * flips locally but never reaches the account. The liked set is also topped
 * up from the account's Liked-songs page when that page loads, so hearts on
 * songs liked in YouTube Music itself show correctly.
 *
 * The store also keeps the metadata of locally liked songs. The Liked-songs
 * screen is a YouTube page, so without this a song liked offline — or whose
 * sync the account rejected — flipped its heart but never appeared in the
 * list. Echo avoids that by keeping liked songs in its own database; this is
 * the same idea in miniature.
 */
object LikeStore {

    private const val PREFS = "jukebox_likes"
    private const val KEY_LIKED = "liked_ids"
    private const val KEY_DISLIKED = "disliked_ids"
    private const val KEY_REMOVED = "removed_ids"
    private const val KEY_META = "liked_meta"

    /** Newest first, capped so a long-lived install cannot grow forever. */
    private const val META_LIMIT = 500

    private val _liked = MutableStateFlow<Set<String>>(emptySet())
    val liked: StateFlow<Set<String>> = _liked.asStateFlow()

    private val _disliked = MutableStateFlow<Set<String>>(emptySet())
    val disliked: StateFlow<Set<String>> = _disliked.asStateFlow()

    // Tombstones: songs unliked locally. The account Liked page may still
    // list them (signed-out unlike, or a failed sync), and merging that page
    // must not resurrect the heart the user just turned off.
    private var removed: Set<String> = emptySet()

    private var meta: MutableList<LikedMeta> = mutableListOf()

    private var shared: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (shared != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        shared = sp
        _liked.value = sp.getStringSet(KEY_LIKED, emptySet())?.toSet() ?: emptySet()
        _disliked.value = sp.getStringSet(KEY_DISLIKED, emptySet())?.toSet() ?: emptySet()
        removed = sp.getStringSet(KEY_REMOVED, emptySet())?.toSet() ?: emptySet()
        meta = parseMeta(sp.getString(KEY_META, null))
    }

    fun isLiked(videoId: String): Boolean = videoId in _liked.value

    fun isDisliked(videoId: String): Boolean = videoId in _disliked.value

    /**
     * Ids unliked on this device. Read by the Liked-songs page so a cached
     * account page cannot re-show a row whose heart the user turned off.
     */
    fun unlikedIds(): Set<String> = removed

    @Synchronized
    fun setLiked(videoId: String, value: Boolean) {
        if (videoId.isBlank()) return
        if (value) {
            _liked.value = _liked.value + videoId
            removed = removed - videoId
        } else {
            _liked.value = _liked.value - videoId
            removed = removed + videoId
        }
        persist()
    }

    @Synchronized
    fun setDisliked(videoId: String, value: Boolean) {
        if (videoId.isBlank()) return
        _disliked.value = if (value) _disliked.value + videoId else _disliked.value - videoId
        persist()
    }

    /** Replace the local dislike set (backup restore). */
    @Synchronized
    fun restoreDisliked(ids: Collection<String>) {
        _disliked.value = ids.filter { it.isNotBlank() }.toSet()
        persist()
    }

    /** Merges ids learned from the account Liked-songs page into the local sets. */
    @Synchronized
    fun mergeLiked(videoIds: Collection<String>) {
        val clean = videoIds
            .filter { it.isNotBlank() && !it.startsWith("local:") && it !in removed }
            .toSet()
        if (clean.isEmpty()) return
        _liked.value = _liked.value + clean
        _disliked.value = _disliked.value - clean
        persist()
    }

    /**
     * Remembers the metadata of one song so a local like can be rendered in
     * the Liked-songs list even when YouTube never acknowledged it.
     */
    @Synchronized
    fun remember(song: SearchResult) {
        if (!song.isRememberable()) return
        meta.removeAll { it.videoId == song.videoId }
        meta.add(
            0,
            LikedMeta(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl
            )
        )
        if (meta.size > META_LIMIT) meta = meta.take(META_LIMIT).toMutableList()
        persist()
    }

    /** Remembers a batch (the account's Liked page) with one write. */
    @Synchronized
    fun rememberAll(songs: Collection<SearchResult>) {
        var changed = false
        songs.forEach { song ->
            if (!song.isRememberable()) return@forEach
            meta.removeAll { it.videoId == song.videoId }
            meta.add(
                0,
                LikedMeta(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    thumbnailUrl = song.thumbnailUrl
                )
            )
            changed = true
        }
        if (!changed) return
        if (meta.size > META_LIMIT) meta = meta.take(META_LIMIT).toMutableList()
        persist()
    }

    /**
     * Every locally liked song we hold metadata for, newest first. The
     * Liked-songs screen prepends the ones YouTube's page does not contain;
     * unlike removes the id from [liked], so it drops out of this list too.
     */
    @Synchronized
    fun likedSongs(): List<SearchResult> {
        val likedNow = _liked.value
        return meta.toList()
            .asSequence()
            .filter { it.videoId in likedNow }
            .map {
                SearchResult(
                    videoId = it.videoId,
                    title = it.title,
                    artist = it.artist,
                    thumbnailUrl = it.thumbnailUrl
                )
            }
            .toList()
    }

    /** Every locally disliked song we hold metadata for, newest first. */
    @Synchronized
    fun dislikedSongs(): List<SearchResult> {
        val dislikedNow = _disliked.value
        return meta.toList()
            .asSequence()
            .filter { it.videoId in dislikedNow }
            .map {
                SearchResult(
                    videoId = it.videoId,
                    title = it.title,
                    artist = it.artist,
                    thumbnailUrl = it.thumbnailUrl
                )
            }
            .toList()
    }

    private fun SearchResult.isRememberable(): Boolean =
        videoId.isNotBlank() &&
            !videoId.startsWith("local:") &&
            title.isNotBlank() &&
            title != "Loading..." &&
            title != "Select a song to play"

    private fun persist() {
        shared?.edit()
            ?.putStringSet(KEY_LIKED, _liked.value)
            ?.putStringSet(KEY_DISLIKED, _disliked.value)
            ?.putStringSet(KEY_REMOVED, removed)
            ?.putString(KEY_META, metaJson())
            ?.apply()
    }

    private fun metaJson(): String {
        val arr = JSONArray()
        meta.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.videoId)
                    .put("title", it.title)
                    .put("artist", it.artist)
                    .put("thumb", it.thumbnailUrl)
            )
        }
        return arr.toString()
    }

    private fun parseMeta(raw: String?): MutableList<LikedMeta> {
        if (raw.isNullOrBlank()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<LikedMeta>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank() || out.any { it.videoId == id }) continue
                out += LikedMeta(
                    videoId = id,
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    thumbnailUrl = o.optString("thumb")
                )
            }
            out
        }.getOrDefault(mutableListOf())
    }

    private data class LikedMeta(
        val videoId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String
    )
}

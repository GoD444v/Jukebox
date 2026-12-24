package jukebox.music.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.blockedArtistsDataStore: DataStore<Preferences> by preferencesDataStore(name = "blocked_artists")

/**
 * Blocked artists: the artist-level twin of [BlockedSongs]. Blocked artists
 * are filtered out of Home and Search alongside blocked songs (see the
 * artist check inside [BlockedSongs.filter]). Same DataStore idiom:
 * browseId is the stable key, name rides along for display and for matching
 * rows that carry no artist browse id.
 */
object BlockedArtists {
    data class Entry(val browseId: String, val name: String)

    /** Newest first. */
    var artists by mutableStateOf<List<Entry>>(emptyList())
        private set

    private var dataStore: DataStore<Preferences>? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun init(context: Context) {
        dataStore = context.applicationContext.blockedArtistsDataStore
        runBlocking {
            artists = dataStore!!.data.first()[KEY].orEmpty()
                .split(ENTRY_SEP)
                .filter { it.isNotBlank() }
                .map { line ->
                    val parts = line.split(FIELD_SEP)
                    Entry(
                        browseId = parts.getOrElse(0) { "" },
                        name = parts.getOrElse(1) { "" }
                    )
                }
                .filter { it.browseId.isNotBlank() || it.name.isNotBlank() }
        }
    }

    fun isBlocked(browseId: String, name: String): Boolean = artists.any { entry ->
        (browseId.isNotBlank() && entry.browseId.isNotBlank() && entry.browseId == browseId) ||
            (name.isNotBlank() && entry.name.equals(name.trim(), ignoreCase = true))
    }

    fun isBlockedSong(item: SearchResult): Boolean = isBlocked(item.artistBrowseId, item.artist)

    fun block(browseId: String, name: String) {
        if ((browseId.isBlank() && name.isBlank()) || isBlocked(browseId, name)) return
        artists = listOf(Entry(browseId.trim(), name.trim())) + artists
        persist()
    }

    fun unblock(browseId: String, name: String) {
        if (!isBlocked(browseId, name)) return
        artists = artists.filterNot { entry ->
            (browseId.isNotBlank() && entry.browseId == browseId) ||
                (entry.browseId.isBlank() && name.isNotBlank() &&
                    entry.name.equals(name.trim(), ignoreCase = true))
        }
        persist()
    }

    fun filter(items: List<SearchResult>): List<SearchResult> =
        if (artists.isEmpty()) items else items.filterNot { isBlockedSong(it) }

    /** Replace the whole list (backup restore). */
    fun restore(entries: List<Entry>) {
        artists = entries.filter { it.browseId.isNotBlank() || it.name.isNotBlank() }
        persist()
    }

    private fun persist() {
        val snapshot = artists
        scope.launch {
            dataStore?.edit {
                it[KEY] = snapshot.joinToString(ENTRY_SEP) { e ->
                    "${e.browseId}$FIELD_SEP${e.name}"
                }
            }
        }
    }

    private val KEY = stringPreferencesKey("blocked")
    private val ENTRY_SEP = Char(30).toString()
    private val FIELD_SEP = Char(31).toString()
}

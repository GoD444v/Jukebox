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
import jukebox.music.data.db.entities.LocalSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.hiddenLocalSongsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "hidden_local_songs")

/**
 * Songs the user has excluded from the Local library.
 *
 * The Local tab is a straight projection of MediaStore, so there was no way to say
 * "not this one" — a 40-minute DJ set sitting in Music/ made the whole list worse.
 * This is that escape hatch: the file stays on the device and stays in the scan
 * table (a rescan must not resurrect it), it is just filtered out of every Local
 * list. The key is the MediaStore content URI ([LocalSong.filePath]) because it is
 * the only stable identity a local file has — the Room row id changes on rescan.
 *
 * Same Shape as [BlockedSongs]: Compose state recomposes the list the moment a song
 * is hidden, DataStore survives a restart. Title/artist are display-only snapshots
 * so Settings can name what it is offering to restore.
 */
object HiddenLocalSongs {
    data class Entry(val filePath: String, val title: String, val artist: String)

    /** Newest first. */
    var songs by mutableStateOf<List<Entry>>(emptyList())
        private set

    private var dataStore: DataStore<Preferences>? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun init(context: Context) {
        dataStore = context.applicationContext.hiddenLocalSongsDataStore
        runBlocking {
            songs = dataStore!!.data.first()[KEY].orEmpty()
                .split(ENTRY_SEP)
                .filter { it.isNotBlank() }
                .map { line ->
                    val parts = line.split(FIELD_SEP)
                    Entry(
                        filePath = parts.getOrElse(0) { "" },
                        title = parts.getOrElse(1) { "" },
                        artist = parts.getOrElse(2) { "" }
                    )
                }
                .filter { it.filePath.isNotBlank() }
        }
    }

    fun isHidden(filePath: String): Boolean = songs.any { it.filePath == filePath }

    fun hide(song: LocalSong) {
        hide(song.filePath, song.title, song.artist)
    }

    /** A blank path has no identity, so it can never be hidden. */
    fun hide(filePath: String, title: String, artist: String) {
        if (filePath.isBlank() || isHidden(filePath)) return
        songs = listOf(Entry(filePath, title, artist)) + songs
        persist()
    }

    fun unhide(filePath: String) {
        if (songs.none { it.filePath == filePath }) return
        songs = songs.filterNot { it.filePath == filePath }
        persist()
    }

    fun filter(items: List<LocalSong>): List<LocalSong> {
        if (songs.isEmpty()) return items
        val hidden = songs.mapTo(HashSet()) { it.filePath }
        return items.filterNot { it.filePath in hidden }
    }

    private fun persist() {
        val snapshot = songs
        scope.launch {
            dataStore?.edit {
                it[KEY] = snapshot.joinToString(ENTRY_SEP) { e ->
                    "${e.filePath}$FIELD_SEP${e.title}$FIELD_SEP${e.artist}"
                }
            }
        }
    }

    private val KEY = stringPreferencesKey("hidden")
    // Same ASCII record (30) / unit (31) separators BlockedSongs uses: they never
    // occur in paths, titles or artists, so no escaping is needed. Built from Char
    // so no control-character literal sits in this file.
    private val ENTRY_SEP = Char(30).toString()
    private val FIELD_SEP = Char(31).toString()
}

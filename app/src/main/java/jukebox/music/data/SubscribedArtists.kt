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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.subscribedArtistsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "subscribed_artists")

/**
 * Local (offline) artist subscriptions: the Echo on-device bookmark.
 * Subscribing works with no account and no network — this store is the
 * source of truth on the device; the signed-in YouTube subscription write
 * in the artist page is a best-effort mirror on top of it. Same DataStore
 * idiom as [BlockedArtists]: browseId is the stable key, name/thumbnail
 * ride along for display.
 */
object SubscribedArtists {
    data class Entry(val browseId: String, val name: String, val thumbnailUrl: String = "")

    /** Newest first. */
    var artists by mutableStateOf<List<Entry>>(emptyList())
        private set

    private var dataStore: DataStore<Preferences>? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun init(context: Context) {
        dataStore = context.applicationContext.subscribedArtistsDataStore
        runBlocking {
            artists = dataStore!!.data.first()[KEY].orEmpty()
                .split(ENTRY_SEP)
                .filter { it.isNotBlank() }
                .map { line ->
                    val parts = line.split(FIELD_SEP)
                    Entry(
                        browseId = parts.getOrElse(0) { "" },
                        name = parts.getOrElse(1) { "" },
                        thumbnailUrl = parts.getOrElse(2) { "" }
                    )
                }
                .filter { it.browseId.isNotBlank() }
        }
    }

    fun isSubscribed(browseId: String): Boolean =
        browseId.isNotBlank() && artists.any { it.browseId == browseId }

    fun toggle(browseId: String, name: String, thumbnailUrl: String = ""): Boolean {
        if (browseId.isBlank()) return false
        return if (isSubscribed(browseId)) {
            unsubscribe(browseId)
            false
        } else {
            artists = listOf(Entry(browseId.trim(), name.trim(), thumbnailUrl)) +
                artists.filterNot { it.browseId == browseId }
            persist()
            true
        }
    }

    fun unsubscribe(browseId: String) {
        if (!isSubscribed(browseId)) return
        artists = artists.filterNot { it.browseId == browseId }
        persist()
    }

    /** Replace the whole list (backup restore). */
    fun restore(entries: List<Entry>) {
        artists = entries.filter { it.browseId.isNotBlank() }
        persist()
    }

    private fun persist() {
        val snapshot = artists
        scope.launch {
            dataStore?.edit {
                it[KEY] = snapshot.joinToString(ENTRY_SEP) { e ->
                    "${e.browseId}$FIELD_SEP${e.name}$FIELD_SEP${e.thumbnailUrl}"
                }
            }
        }
    }

    private val KEY = stringPreferencesKey("subscribed")
    private val ENTRY_SEP = Char(30).toString()
    private val FIELD_SEP = Char(31).toString()
}

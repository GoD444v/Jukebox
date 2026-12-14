package jukebox.music.data.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A playlist. Local-first: `id` is a local autoincrement key rather than a
 * browseId. [remoteId] links the row to a YouTube Music playlist created by
 * [jukebox.music.viewmodel.PlaylistsViewModel] when the user is signed in;
 * null means local-only (signed out, offline at create time, or the built-in
 * Downloaded playlist). Linked playlists mirror adds/removes/renames.
 *
 * [isSystem] marks the one built-in playlist that mirrors the download index. It is
 * undeletable and is found by this flag rather than by name, so renaming it cannot
 * break the sync that keeps it up to date.
 *
 * [isHidden] takes a playlist out of the Playlists tab without deleting it. Removing a
 * playlist is destructive and forces a re-import to undo, so the mild version is a flag:
 * the songs, the remote link and the row all stay, and Settings lists it again.
 */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val thumbnailUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUpdatedAt: Long = System.currentTimeMillis(),
    val isSystem: Boolean = false,
    val remoteId: String? = null,
    val isHidden: Boolean = false
)

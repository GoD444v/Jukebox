package jukebox.music.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import jukebox.music.data.PlaylistCsv
import jukebox.music.data.SearchRepository
import jukebox.music.data.auth.YtCookieStore
import jukebox.music.data.db.JukeboxDatabase
import jukebox.music.data.auth.YtSession
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.db.dao.PlaylistWithCount
import jukebox.music.data.db.dao.PinnedPlaylist
import jukebox.music.data.db.entities.PlaylistEntity
import jukebox.music.data.db.entities.PlaylistSongEntity
import jukebox.music.data.db.entities.SpeedDialItem
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.screens.PlaylistSortType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import jukebox.music.data.lyrics.AiLyricsTranslator

/**
 * Outcome of adding songs to one playlist.
 *
 * Split counts rather than a boolean because "added 2, 1 was already there" and "nothing
 * was added" are different messages and the user acted differently in each case.
 */
data class AddToPlaylistResult(val added: Int, val duplicates: Int)

/**
 * One playlist's sort choice: which order, and which direction.
 *
 * A data class rather than two loose fields so the pair is replaced together and cannot
 * be left half-updated.
 *
 * Defaults to DATE_ADDED because the human partner asked for it directly, having been
 * told that a manual reorder stays invisible while it is selected. The stored positions
 * are never rewritten by a sort, so choosing CUSTOM order still restores the arrangement
 * exactly — it is one tap away, not a recovery. Changing this default back to CUSTOM is
 * the whole fix if that trade stops suiting.
 */
data class PlaylistSortChoice(
    val type: PlaylistSortType = PlaylistSortType.DATE_ADDED,
    val descending: Boolean = false
)

/**
 * Playlists the user has created in Jukebox. Local-first: the tab works with
 * no account and no network. When signed in, a new playlist is also created
 * on YouTube Music and linked ([PlaylistEntity.remoteId]) so adds, removes,
 * renames and deletes mirror to the account automatically.
 */
class PlaylistsViewModel(app: Application) : AndroidViewModel(app) {

    private val db = JukeboxDatabase.getDatabase(app)
    private val dao = db.playlistDao()
    private val speedDial = db.speedDialDao()
    private val repo = SearchRepository()

    init {
        // Repairs the Downloaded playlist against anything the listener missed while
        // the app was dead. Done here, not in JukeboxDownloads.init, so opening the app
        // never writes to the database behind the user's back.
        viewModelScope.launch {
            JukeboxDownloads.reconcileDownloadedPlaylist()
        }
        // One-time migration (Echo parity): older builds auto-created a real
        // "My Top 50" playlist on first tap of the entry; Top 50 is now a
        // virtual screen computed from history, like Echo's. Remove that
        // auto-created copy once. The prefs flag makes this run exactly once,
        // so a playlist the user later creates under the same name is safe.
        viewModelScope.launch {
            val prefs = getApplication<Application>().getSharedPreferences(
                "playlists_migration", android.content.Context.MODE_PRIVATE
            )
            if (!prefs.getBoolean("top50_autocreated_removed", false)) {
                dao.observePlaylists().first()
                    .firstOrNull { it.playlist.name == "My Top 50" && !it.playlist.isSystem }
                    ?.let { victim ->
                        if (dao.delete(victim.playlist.id) > 0) {
                            speedDial.unpin(victim.playlist.id)
                        }
                    }
                prefs.edit().putBoolean("top50_autocreated_removed", true).apply()
            }
        }
    }

    val playlists: StateFlow<List<PlaylistWithCount>> =
        dao.observePlaylists()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * The speed dial: playlists the user pinned for one-tap access from Home, in pin order.
     *
     * Lives here rather than in a ViewModel of its own because it is playlists, and the
     * pin lives in the same database as the playlist it points at.
     */
    val pinnedPlaylists: StateFlow<List<PinnedPlaylist>> =
        speedDial.observePinned()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Adds [playlistId] to the dial. Idempotent — the pin is keyed on the playlist id. */
    fun pinToSpeedDial(playlistId: Long) = viewModelScope.launch {
        speedDial.pin(SpeedDialItem(playlistId = playlistId))
    }

    fun unpinFromSpeedDial(playlistId: Long) = viewModelScope.launch {
        speedDial.unpin(playlistId)
    }

    /** Which playlist the detail screen is showing; null = showing none. */
    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId.asStateFlow()

    /**
     * The songs of the selected playlist, or an empty list while none is selected.
     *
     * `flatMapLatest` so switching playlists drops the previous subscription instead of
     * leaving two collectors writing the same slot. Null maps to emptyList because
     * "no playlist selected" is a legitimate state that must not throw.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val songs: StateFlow<List<PlaylistSongEntity>> = selectedPlaylistId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dao.observeSongs(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Opens [id] for [songs]. Called when a card is tapped. */
    fun select(id: Long) {
        _selectedPlaylistId.value = id
    }

    /**
     * The sort choice for each playlist, so it survives leaving and re-entering.
     *
     * Held here rather than in the screen with `remember` because the screen composable
     * is rebuilt from scratch on every visit: `remember` starts at CUSTOM again, so a
     * list sorted by Name silently reverted to manual order the moment the user went
     * back and returned. Keyed by playlist id so two playlists keep separate choices.
     *
     * Only in memory, so it resets when the app process dies — the same lifetime as the
     * tab order in DataStore would give, minus the file. Deliberately not persisted:
     * sort is view-only and a forgotten choice is harmless, so there is nothing here
     * worth a schema.
     */
    private val _sorts = MutableStateFlow<Map<Long, PlaylistSortChoice>>(emptyMap())
    val sorts: StateFlow<Map<Long, PlaylistSortChoice>> = _sorts.asStateFlow()

    fun sortFor(playlistId: Long): PlaylistSortChoice =
        _sorts.value[playlistId] ?: PlaylistSortChoice()

    fun setSort(playlistId: Long, choice: PlaylistSortChoice) {
        _sorts.value = _sorts.value + (playlistId to choice)
    }

    /**
     * The one built-in playlist's id, or null if it has not been created yet.
     *
     * Matches on `isSystem` rather than on the name, which is the whole reason the flag
     * exists: a user who renames the Downloaded playlist must still find it.
     */
    suspend fun systemPlaylistId(): Long? = dao.getSystemPlaylistBlocking()?.id

    /**
     * Creates the YouTube Music counterpart of a just-created local playlist
     * and links it ([PlaylistEntity.remoteId]), then uploads whatever songs
     * the playlist already holds — including any added while the remote
     * create was in flight. One-way mirror from then on: adds, removes,
     * renames and deletes on the local row are replayed remotely.
     * Signed out (or offline): silently stays local-only.
     */
    private fun toastSyncFailed() {
        if (!YtCookieStore.hasSapisid()) return
        android.widget.Toast.makeText(
            getApplication(),
            "YouTube sync failed — change kept on this device",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun linkToYouTube(id: Long, name: String) {
        if (!YtCookieStore.hasSapisid()) return
        viewModelScope.launch {
            val remoteId = repo.createYtPlaylist(name) ?: return@launch
            if (dao.setRemoteId(id, remoteId) <= 0) return@launch
            dao.observeSongs(id).first().forEach { row ->
                if (!row.videoId.startsWith("local:")) {
                    if (!repo.addSongToYtPlaylist(remoteId, row.videoId)) toastSyncFailed()
                }
            }
        }
    }

    fun create(name: String) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@launch
        val id = dao.insert(PlaylistEntity(name = trimmed))
        linkToYouTube(id, trimmed)
    }

    fun rename(id: Long, name: String) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@launch
        if (dao.rename(id, trimmed, System.currentTimeMillis()) > 0) {
            dao.getById(id)?.remoteId?.takeIf { it.isNotBlank() }?.let { remoteId ->
                viewModelScope.launch {
                    if (!repo.renameYtPlaylist(remoteId, trimmed)) toastSyncFailed()
                }
            }
        }
    }

    fun delete(id: Long) = viewModelScope.launch {
        val remoteId = dao.getById(id)?.remoteId
        if (dao.delete(id) > 0 && !remoteId.isNullOrBlank()) {
            viewModelScope.launch {
                if (!repo.deleteYtPlaylist(remoteId)) toastSyncFailed()
            }
        }
    }

    /**
     * Takes [id] out of the Playlists tab, or puts it back.
     *
     * `isSystem = 0` in the WHERE clause for the same reason Delete has it: the Downloaded
     * playlist is the app's own list, and hiding it would leave the download index with no
     * screen while looking like a user choice. Settings only offers the toggle for
     * user playlists, so this is the second line of defence.
     */
    fun setHidden(id: Long, hidden: Boolean) = viewModelScope.launch {
        dao.setHidden(id, hidden)
    }

    /**
     * Takes [videoId] out of the playlist [playlistId].
     *
     * The row is deleted, not flagged: a song the user removes from their own playlist
     * should be gone from it. Any downloaded file is untouched — the Downloaded playlist
     * is a separate list, built from the download index.
     */
    fun removeSong(playlistId: Long, videoId: String) = viewModelScope.launch {
        val remoteId = dao.getById(playlistId)?.remoteId
        dao.removeSong(playlistId, videoId)
        if (!remoteId.isNullOrBlank() && !videoId.startsWith("local:")) {
            viewModelScope.launch {
                // The remote row's setVideoId only exists on the playlist page;
                // resolve it from a fresh detail load, then remove by it.
                val browseId = if (remoteId.startsWith("VL")) remoteId else "VL$remoteId"
                val setVideoId = repo.getDetail(browseId).tracks
                    .firstOrNull { it.videoId == videoId }?.setVideoId.orEmpty()
                if (setVideoId.isNotBlank()) {
                    repo.removeSongFromYtPlaylist(remoteId, videoId, setVideoId)
                }
            }
        }
    }

    /**
     * Moves the song shown at row [from] to row [to] in [playlistId].
     *
     * The row indexes are translated to stored `position` values before touching the DAO,
     * and that translation is the whole point of this function. `PlaylistDao.moveSong`
     * shifts on `position`, but every caller — the playlist screen, the drag handle, a
     * future gesture — thinks in row indexes. Those are the same number only while the
     * positions are exactly 0..n-1.
     *
     * They are not guaranteed to be. Anything that removes a song without renumbering
     * leaves a permanent hole (`DownloadedPlaylistSync.reconcile` used to do exactly
     * that), and installs that already did have holes before this translation existed
     * still have them. With a hole the two numbering schemes diverge, `moveSong`'s
     * `BETWEEN MIN(..) AND MAX(..)` window covers the wrong rows, and the reorder
     * silently does nothing — which reads to the user as "the order reset itself".
     * Demonstrated by `ReorderGapDiagnosticTest`, which failed with the order unchanged.
     *
     * Reading the rows is therefore load-bearing, not a defensive extra: it is what makes
     * the two schemes line up. It also bounds the indexes, since a row that does not
     * exist can have no position.
     */
    fun reorder(playlistId: Long, from: Int, to: Int) = viewModelScope.launch {
        if (from == to) return@launch
        val rows = dao.observeSongs(playlistId).first()
        val fromPosition = rows.getOrNull(from)?.position ?: return@launch
        val toPosition = rows.getOrNull(to)?.position ?: return@launch
        if (fromPosition == toPosition) return@launch
        dao.moveSong(playlistId, fromPosition, toPosition)
    }

    /**
     * Creates a playlist named [name] and immediately puts [songs] in it, returning the
     * new playlist's id.
     *
     * One call rather than `create` then `addSongs`, because the two-step version leaves a
     * real window in which the songs are lost: `create` launches into `viewModelScope` and
     * returns immediately, so a caller cannot await the id it needs for `addSongs`. The
     * insert happens inline here so the songs and the playlist are written together.
     *
     * The id is also published through [selectedPlaylistId], so the picker can create-then-
     * populate and land the user in the playlist they just made.
     *
     * Returns null for a blank name, which [create] also rejects.
     */
    suspend fun createWithSongs(name: String, songs: List<SearchResult>): Long? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val id = dao.insert(PlaylistEntity(name = trimmed))
        addSongs(id, songs)
        linkToYouTube(id, trimmed)
        select(id)
        return id
    }

    /**
     * Tracklist import: one "Artist - Title" per line, first song result wins.
     * Sequential, not parallel — search bursts get throttled, and 50 lines
     * finish in under a minute. Returns songs matched (0 = nothing found).
     */
    suspend fun importTracklist(name: String, lines: List<String>): Int = withContext(Dispatchers.IO) {
        val matched = matchLines(
            SearchRepository(),
            lines.map { it.trim() }.filter { it.isNotBlank() }
        )
        if (matched.isEmpty()) return@withContext 0
        createWithSongs(name.ifBlank { "Imported songs" }, matched)
        matched.size
    }

    /**
     * CSV import (Jukebox/Spotify-Chosic/Others-TuneMyMusic exports). Rows with
     * a watch URL restore exact videoIds with no search; the rest fall through
     * to the same first-hit matching as pasted lists.
     */
    suspend fun importCsv(name: String, text: String): Int = withContext(Dispatchers.IO) {
        val rows = PlaylistCsv.rows(text)
        if (rows.isEmpty()) return@withContext 0
        val repository = SearchRepository()
        val exact = ArrayList<SearchResult>()
        val searchLines = ArrayList<String>()
        for (row in rows.take(100)) {
            val vid = PlaylistCsv.videoIdOf(row.url)
            if (vid.isNotBlank()) {
                exact.add(SearchResult(vid, row.title, row.artist, ""))
            } else if (row.title.isNotBlank()) {
                searchLines.add(
                    listOf(row.artist, row.title).filter { it.isNotBlank() }.joinToString(" - ")
                )
            }
        }
        val all = exact + matchLines(repository, searchLines)
        if (all.isEmpty()) return@withContext 0
        createWithSongs(name.ifBlank { "Imported songs" }, all)
        all.size
    }

    /**
     * Spotify playlist link import without any account login: reads the
     * public embed page's track list, then matches each song on YouTube
     * Music like the pasted-list import. Best-effort — Spotify can change
     * the embed format at any time, and failure just imports nothing.
     */
    suspend fun importSpotifyPlaylist(name: String, url: String): Int = withContext(Dispatchers.IO) {
        val id = Regex("(?:playlist/|spotify:playlist:)([A-Za-z0-9]+)").find(url)
            ?.groupValues?.getOrNull(1) ?: return@withContext 0
        val html = try {
            YtSession.httpClient()
                .get("https://open.spotify.com/embed/playlist/$id") {
                    header("User-Agent", "Mozilla/5.0 (Linux; Android 13) Jukebox/2.5")
                }
                .bodyAsText()
        } catch (e: Exception) {
            return@withContext 0
        }
        fun unescape(raw: String): String = runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement("\"$raw\"")
                .let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: raw }
        }.getOrDefault(raw)
        val lines = ArrayList<String>()
        for (chunk in html.split("\"spotify:track:").drop(1)) {
            val window = chunk.take(900)
            val title = Regex("\"title\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .find(window)?.groupValues?.getOrNull(1)?.let { unescape(it) }.orEmpty()
            if (title.isBlank()) continue
            val artistsPart = window.substringAfter("\"artists\"", "")
            val artist = Regex("\"name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .find(artistsPart)?.groupValues?.getOrNull(1)?.let { unescape(it) }.orEmpty()
            lines.add(listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - "))
            if (lines.size >= 50) break
        }
        if (lines.isEmpty()) return@withContext 0
        val matched = matchLines(SearchRepository(), lines)
        if (matched.isEmpty()) return@withContext 0
        createWithSongs(name.ifBlank { "Imported songs" }, matched)
        matched.size
    }

    private suspend fun matchLines(
        repository: SearchRepository,
        lines: List<String>
    ): List<SearchResult> {
        val matched = ArrayList<SearchResult>()
        for (line in lines.take(50)) {
            try {
                repository.search(line, SearchRepository.SearchFilter.SONGS)
                    .items.firstOrNull()?.let { matched.add(it) }
            } catch (_: Exception) {
            }
        }
        return matched
    }

    /**
     * The songs of [playlistId] as queue items, in stored order.
     *
     * Exists because nothing could previously read a playlist's songs without observing
     * it: "Play all" from a Home card needs the list up front, and subscribing to the
     * detail screen's flow just to take a snapshot of it would keep a collector alive for
     * a one-shot read.
     *
     * The SDD ledger lists a `queueItems` here as already shipped. It was not, which is
     * why this is being added rather than called.
     */
    /** Direct DB read for callers off the UI flow (library search index). */
    suspend fun playlistsSnapshot(): List<PlaylistWithCount> = dao.getAllWithCount()

    suspend fun songsOf(playlistId: Long): List<SearchResult> =
        dao.observeSongs(playlistId).first().map { row ->
            SearchResult(
                videoId = row.videoId,
                title = row.title,
                artist = row.artist,
                thumbnailUrl = row.thumbnailUrl.orEmpty(),
                addedAt = row.addedAt
            )
        }

    /**
     * Adds [songs] to an existing playlist and reports what happened, so the picker can
     * tell the difference between "added" and "already there" instead of appearing to do
     * nothing.
     */
    suspend fun addToPlaylist(id: Long, songs: List<SearchResult>): AddToPlaylistResult {
        val added = addSongs(id, songs)
        return AddToPlaylistResult(
            added = added,
            duplicates = songs.size - added
        )
    }

    /**
     * Appends [results] to the playlist and returns how many were genuinely new.
     * A song already present is skipped by the composite primary key, so the count
     * lets the caller say "already in playlist" instead of appearing to do nothing.
     */
    suspend fun addSongs(playlistId: Long, results: List<SearchResult>): Int {
        if (results.isEmpty()) return 0
        var position = dao.nextPosition(playlistId)
        val rows = results.map { result ->
            PlaylistSongEntity(
                playlistId = playlistId,
                videoId = result.videoId,
                title = result.title,
                artist = result.artist,
                thumbnailUrl = result.thumbnailUrl,
                position = position++
            )
        }
        val insertResults = dao.insertSongs(rows)
        val addedCount = insertResults.count { it != -1L }
        if (addedCount > 0) {
            val remoteId = dao.getById(playlistId)?.remoteId
            if (!remoteId.isNullOrBlank()) {
                val addedRows = rows.filterIndexed { index, _ ->
                    insertResults.getOrNull(index) != -1L
                }
                viewModelScope.launch {
                    addedRows.forEach { row ->
                        if (!row.videoId.startsWith("local:")) {
                            if (!repo.addSongToYtPlaylist(remoteId, row.videoId)) toastSyncFailed()
                        }
                    }
                }
            }
        }
        return addedCount
    }

    /** (done, total) while a manual YouTube sync runs; null when idle. */
    private val _syncProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val syncProgress: StateFlow<Pair<Int, Int>?> = _syncProgress.asStateFlow()

    private fun toast(msg: String) {
        android.widget.Toast.makeText(getApplication(), msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    /**
     * Echo's Sync: push this local playlist to the signed-in YouTube Music
     * account — create + link it first when it has no counterpart yet, then
     * upload every song (mirrored adds afterwards keep it in step). Already
     * linked playlists are mirrored on each edit, so the menu hides Sync for
     * them instead of re-uploading duplicates.
     */
    fun syncToYouTube(id: Long) {
        if (_syncProgress.value != null) return
        viewModelScope.launch {
            val entity = dao.getById(id) ?: return@launch
            var remoteId = entity.remoteId?.takeIf { it.isNotBlank() }
            if (remoteId == null) {
                remoteId = repo.createYtPlaylist(entity.name)
                if (remoteId == null) {
                    toast("Couldn't create the playlist on YouTube Music")
                    return@launch
                }
                if (dao.setRemoteId(id, remoteId) <= 0) return@launch
            }
            val rows = dao.observeSongs(id).first()
                .filter { !it.videoId.startsWith("local:") }
            _syncProgress.value = 0 to rows.size
            var ok = 0
            rows.forEachIndexed { index, row ->
                if (repo.addSongToYtPlaylist(remoteId, row.videoId)) ok++
                _syncProgress.value = (index + 1) to rows.size
                delay(200)
            }
            _syncProgress.value = null
            toast(
                if (ok == rows.size) "Synced ${rows.size} songs to YouTube Music"
                else "Synced $ok of ${rows.size} songs to YouTube Music"
            )
        }
    }

    /**
     * Echo's Modify with AI, in place: the model answers with remove_ids
     * (indexes into the current list as sent) and additions (title+artist,
     * resolved through song search and appended). Removals/additions go
     * through the same DAO paths as manual edits, so a linked playlist's
     * YouTube counterpart mirrors them.
     */
    suspend fun modifyPlaylistWithAi(
        id: Long,
        instruction: String,
        onLog: suspend (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        onLog("Connecting to AI provider...")
        val current = dao.observeSongs(id).first()
        val currentJson = JSONArray().apply {
            current.forEachIndexed { index, row ->
                put(
                    JSONObject().apply {
                        put("id", index)
                        put("title", row.title)
                        put("artist", row.artist)
                    }
                )
            }
        }.toString()
        val system = """
            You are a highly accurate and strict music historian. The user wants to modify an existing playlist based on a specific prompt.
            The user will provide an INSTRUCTION.
            The CURRENT playlist is:
            $currentJson

            You must output ONLY a valid JSON object containing exactly two arrays: "remove_ids" (list of internal IDs to remove) and "additions" (list of objects with "title" and "artist").

            CRITICAL RULES:
            1. YOU MUST VERIFY THE RELEASE YEAR, MOVIE, AND ARTIST/ACTOR for EVERY SINGLE TRACK you add or remove.
            2. For removals, ONLY include the "id" from the CURRENT playlist that match the user's removal instruction.
            3. For additions, ONLY include songs that match the user's addition instruction.
            4. You MUST output ONLY raw JSON. Do NOT include any markdown formatting (like ```json), explanations, or conversational text.

            Example format:
            {
              "remove_ids": [123, 456],
              "additions": [
                {"title": "Song Name", "artist": "Artist Name"}
              ]
            }
        """.trimIndent()
        val raw = AiLyricsTranslator.chatRaw(getApplication(), system, instruction)
            .getOrElse { e ->
                onLog(e.message ?: "AI request failed")
                return@withContext
            }
        onLog("Parsing AI response...")
        val parsed = try {
            JSONObject(raw.replace("```json", "").replace("```", "").trim())
        } catch (e: Exception) {
            onLog("Failed to parse AI output.")
            return@withContext
        }
        val removeIds = parsed.optJSONArray("remove_ids")
        var removed = 0
        if (removeIds != null) {
            for (i in 0 until removeIds.length()) {
                val row = current.getOrNull(removeIds.optInt(i, -1))
                if (row != null) {
                    removeSong(id, row.videoId)
                    removed++
                }
            }
        }
        if (removed > 0) onLog("Removing $removed songs...")
        val additions = parsed.optJSONArray("additions")
        val totalAdd = additions?.length() ?: 0
        val resolved = ArrayList<SearchResult>()
        for (i in 0 until totalAdd) {
            val item = additions?.optJSONObject(i) ?: continue
            val title = item.optString("title")
            val artist = item.optString("artist")
            if (title.isNotEmpty()) {
                onLog("Searching [${i + 1}/$totalAdd]: $title - $artist")
                val hits = repo.search("$title $artist", SearchRepository.SearchFilter.SONGS).items
                hits.firstOrNull { it.videoId.isNotBlank() && !it.isVideoSong }?.let { resolved.add(it) }
            }
        }
        if (resolved.isNotEmpty()) {
            onLog("Adding ${resolved.size} songs to playlist...")
            addSongs(id, resolved)
        } else if (totalAdd > 0) {
            onLog("Failed to find any of the suggested additions.")
        }
        onLog(
            if (removed == 0 && resolved.isEmpty()) "No modifications requested by AI."
            else "Done! Playlist modified."
        )
    }
}

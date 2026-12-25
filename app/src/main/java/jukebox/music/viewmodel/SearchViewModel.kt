package jukebox.music.viewmodel

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import jukebox.music.data.BlockedSongs
import jukebox.music.data.LikeStore
import jukebox.music.data.SearchHistory
import jukebox.music.data.SearchRepository
import jukebox.music.data.toSearchResult
import jukebox.music.data.db.dao.PlaylistWithCount
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.models.SearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One local playlist row in library search results. */
data class LibraryPlaylistRow(
    val id: Long,
    val name: String,
    val songCount: Int,
    val thumbnailUrl: String = ""
)

/** Case-insensitive substring match over title/artist. Pure — tested. */
internal fun filterLibrarySongs(songs: List<SearchResult>, query: String): List<SearchResult> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return songs
    return songs.filter {
        it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
    }
}

/** Case-insensitive substring match over playlist names. Pure — tested. */
internal fun filterLibraryPlaylists(
    rows: List<LibraryPlaylistRow>,
    query: String
): List<LibraryPlaylistRow> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return rows
    return rows.filter { it.name.lowercase().contains(q) }
}

class SearchViewModel(
    private val repository: SearchRepository = SearchRepository()
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Null = All: unfiltered results group by type with headings (Echo's pattern).
    private val _filter = MutableStateFlow<String?>(null)
    val filter: StateFlow<String?> = _filter.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val searchResults: StateFlow<List<SearchResult>> = _searchResults.asStateFlow()

    private val _continuationToken = MutableStateFlow<String?>(null)
    val continuationToken: StateFlow<String?> = _continuationToken.asStateFlow()

    // Unfiltered (All) searches only: the Top result card item, already
    // track-promoted by the repository. Excluded from the grouped rows.
    private val _topResult = MutableStateFlow<SearchResult?>(null)
    val topResult: StateFlow<SearchResult?> = _topResult.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // Active-state "Top result" items (Echo's suggestion surface). Typing no
    // longer runs the full search: the full grouped search only runs on a
    // committed submit (IME search, suggestion tap, voice) via performSearch.
    private val _suggestions = MutableStateFlow<List<SearchResult>>(emptyList())
    val suggestions: StateFlow<List<SearchResult>> = _suggestions.asStateFlow()

    private val _suggestLoading = MutableStateFlow(false)
    val suggestLoading: StateFlow<Boolean> = _suggestLoading.asStateFlow()

    // Typeahead text suggestions (Laya-style): plain query strings shown
    // while typing, above the Top result cards.
    private val _textSuggestions = MutableStateFlow<List<String>>(emptyList())
    val textSuggestions: StateFlow<List<String>> = _textSuggestions.asStateFlow()

    // Library (globe-off) index: liked + downloaded + playlist songs, deduped
    // by videoId, plus the playlist rows themselves. Built by
    // refreshLibraryIndex when library mode is entered; filtering is local.
    private val _librarySongs = MutableStateFlow<List<SearchResult>>(emptyList())
    val librarySongs: StateFlow<List<SearchResult>> = _librarySongs.asStateFlow()

    private val _libraryPlaylists = MutableStateFlow<List<LibraryPlaylistRow>>(emptyList())
    val libraryPlaylists: StateFlow<List<LibraryPlaylistRow>> = _libraryPlaylists.asStateFlow()

    private val _libraryFilter = MutableStateFlow("all")
    val libraryFilter: StateFlow<String> = _libraryFilter.asStateFlow()

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var suggestJob: Job? = null
    private var lastKey: String? = null

    init {
        // Drop a song from whatever is on screen the instant it is blocked — filtering
        // only at fetch time would leave the row visible until the next search. Unblock
        // does not resurrect rows here; the next search brings them back.
        viewModelScope.launch {
            snapshotFlow { BlockedSongs.songs }.collect {
                val current = _searchResults.value
                val filtered = BlockedSongs.filter(current)
                if (filtered != current) _searchResults.value = filtered
                val sugg = _suggestions.value
                val filteredSugg = BlockedSongs.filter(sugg)
                if (filteredSugg != sugg) _suggestions.value = filteredSugg
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
    }

    /** Debounced (300ms, Echo's) Top-result fetch for the current query.
     *  Blank query clears; a new call cancels the in-flight one, so stale
     *  responses never land after the user kept typing. */
    fun fetchSuggestions() {
        suggestJob?.cancel()
        val query = _searchQuery.value.trim()
        if (query.isEmpty()) {
            _suggestions.value = emptyList()
            _textSuggestions.value = emptyList()
            _suggestLoading.value = false
            return
        }
        _suggestLoading.value = true
        suggestJob = viewModelScope.launch {
            try {
                delay(300)
                val (results, texts) = kotlinx.coroutines.coroutineScope {
                    val top = async { repository.searchSuggestions(query) }
                    val txt = async { repository.searchTextSuggestions(query) }
                    top.await() to txt.await()
                }
                _suggestions.value = BlockedSongs.filter(results)
                _textSuggestions.value = texts
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _suggestions.value = emptyList()
                _textSuggestions.value = emptyList()
            } finally {
                _suggestLoading.value = false
            }
        }
    }

    fun setLibraryFilter(filter: String) {
        _libraryFilter.value = filter
    }

    /**
     * (Re)builds the library index from the persistent stores, Echo-style:
     * device local songs (Room local_songs), liked songs, completed
     * downloads, local playlist songs, and YouTube account playlist songs
     * (detail cache, fetching misses). Downloads are awaited until
     * rehydrated and the Downloaded playlist reconciled first, so a cold
     * start never reads empty in-memory snapshots.
     */
    suspend fun refreshLibraryIndex(
        context: android.content.Context,
        playlistsVm: PlaylistsViewModel?
    ) {
        JukeboxDownloads.awaitRehydrated()
        runCatching { JukeboxDownloads.reconcileDownloadedPlaylist() }
        // Kick the account-playlist load/prefetch if it hasn't happened this
        // process; the snapshot below still reads whatever is already held.
        jukebox.music.data.auth.AccountLibrary.load()

        val byVideoId = LinkedHashMap<String, SearchResult>()
        runCatching { jukebox.music.data.LocalMusicRepository().all(context) }
            .getOrDefault(emptyList())
            .forEach { val r = it.toSearchResult(); byVideoId[r.videoId] = r }
        LikeStore.likedSongs().forEach { byVideoId[it.videoId] = it }
        JukeboxDownloads.downloads.first().values
            .mapNotNull { JukeboxDownloads.songOf(it) }
            .filter { JukeboxDownloads.isDownloaded(it.videoId) }
            .forEach { byVideoId[it.videoId] = it }

        val playlists = playlistsVm?.playlistsSnapshot().orEmpty()
        for (p in playlists) {
            if (p.playlist.isHidden) continue
            val songs = playlistsVm?.let {
                runCatching { it.songsOf(p.playlist.id) }.getOrDefault(emptyList())
            }.orEmpty()
            songs.forEach { byVideoId[it.videoId] = it }
        }

        // YouTube account playlists: cached tracklists first (AccountLibrary
        // prefetches them at startup), fetching misses on demand. The Liked
        // playlist row is skipped — liked songs are already indexed above.
        val ytPlaylists = jukebox.music.data.auth.AccountLibrary.playlists.value.orEmpty()
        for (row in ytPlaylists) {
            if (row.title.contains("liked", ignoreCase = true)) continue
            val tracks = jukebox.music.data.PlaylistDetailCache.get(row.browseId)?.tracks
                ?: runCatching { repository.getDetail(row.browseId).tracks }
                    .getOrDefault(emptyList())
            tracks.forEach { byVideoId[it.videoId] = it }
        }

        _librarySongs.value = BlockedSongs.filter(byVideoId.values.toList())
        _libraryPlaylists.value = playlists
            .filterNot { it.playlist.isHidden }
            .map {
                LibraryPlaylistRow(
                    id = it.playlist.id,
                    name = it.playlist.name,
                    songCount = it.songCount,
                    thumbnailUrl = it.coverThumbnailUrl.orEmpty()
                )
            }
    }

    fun setFilter(newFilter: String?) {
        if (_filter.value == newFilter) return
        _filter.value = newFilter
        lastKey = null // Reset cache key to force search with new filter
        val query = _searchQuery.value.trim()
        if (query.isNotEmpty()) {
            performSearchInternal(query, newFilter)
        }
    }

    // Alias for backwards compatibility
    fun selectFilter(newFilter: String?) = setFilter(newFilter)

    fun performSearch(recordHistory: Boolean = true) {
        val query = _searchQuery.value.trim()
        if (query.isNotEmpty()) {
            // Committed search (IME search key or the button) — keystroke-level
            // typing stays out of history, matching the reference's onSearch save.
            // Discover-card taps pass false: browsing a genre is not a search
            // the user typed, so it must not enter recent searches.
            if (recordHistory) SearchHistory.add(query)
            performSearchInternal(query, _filter.value)
        }
    }

    private fun performSearchInternal(query: String, currentFilter: String?) {
        val key = "$query|${currentFilter ?: "all"}"
        if (key == lastKey && _searchResults.value.isNotEmpty()) return
        lastKey = key

        _errorMessage.value = null
        _topResult.value = null
        searchJob?.cancel()
        _isLoading.value = true

        searchJob = viewModelScope.launch {
            try {
                // Echo 3-step search: initial search + automatic multi-page continuation to load 50+ results
                val result = repository.searchInitialAndFill(
                    query = query,
                    filter = currentFilter,
                    targetCount = 50,
                    maxPages = 3
                )
                _searchResults.value = BlockedSongs.filter(result.items.distinctBy { it.videoId.ifBlank { it.browseId + it.playlistId + it.title } })
                _topResult.value = if (currentFilter == null) result.topResult else null
                _continuationToken.value = result.continuationToken
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                lastKey = null
                _errorMessage.value = "Search failed — check connection"
                _searchResults.value = emptyList()
                _topResult.value = null
                _continuationToken.value = null
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadMore() {
        val token = _continuationToken.value ?: return
        if (_isLoading.value || _isLoadingMore.value) return

        loadMoreJob?.cancel()
        _isLoadingMore.value = true

        loadMoreJob = viewModelScope.launch {
            try {
                val nextResult = repository.searchContinuation(token)
                val currentList = _searchResults.value
                val combined = (currentList + nextResult.items).distinctBy { it.videoId.ifBlank { it.browseId + it.playlistId + it.title } }
                _searchResults.value = BlockedSongs.filter(combined)
                _continuationToken.value = nextResult.continuationToken
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Failed to load more, keep existing items
            } finally {
                _isLoadingMore.value = false
            }
        }
    }
}

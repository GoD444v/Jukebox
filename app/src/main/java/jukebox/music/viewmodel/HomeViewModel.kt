package jukebox.music.viewmodel

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import jukebox.music.data.BlockedSongs
import jukebox.music.data.SearchRepository
import jukebox.music.data.models.HomeCard
import jukebox.music.data.models.HomeChip
import jukebox.music.data.models.HomeFeed
import jukebox.music.data.models.HomeSection
import jukebox.music.ui.theme.OnboardingStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The Home tab feed: the anonymous FEmusic_home browse, so a fresh install shows
 * real content instead of an empty card. No history mining yet — YouTube serves it.
 */
class HomeViewModel(
    private val repository: SearchRepository = SearchRepository()
) : ViewModel() {

    private val _feed = MutableStateFlow<HomeFeed?>(null)
    val feed: StateFlow<HomeFeed?> = _feed.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // SearchRepository swallows network errors into an empty feed, so "empty" IS the failure
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _selectedChip = MutableStateFlow<String?>(null)
    val selectedChip: StateFlow<String?> = _selectedChip.asStateFlow()
    // Echo parity (carouselShuffleSeed): pull-to-refresh re-seeds the hero
    // carousel shuffle, so the hero order — and its first/big thumbnail —
    // changes on every refresh instead of replaying the feed's stable order.
    private val _heroShuffleSeed = MutableStateFlow(kotlin.random.Random.nextInt())
    val heroShuffleSeed: StateFlow<Int> = _heroShuffleSeed.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    // Chips come back on every page; keep the list from the default feed pinned
    private var defaultChips: List<HomeChip> = emptyList()
    private var loadJob: Job? = null
    // Personalized sections are fetched beside the base feed instead of after
    // it, so a cold launch shows YouTube's feed as soon as it lands and patches
    // in the genre/playlist/artist rows when they arrive.
    private var personalizedJob: Job? = null
    private var baseHome: HomeFeed? = null
    private var personalizedSections: List<HomeSection> = emptyList()
    // Playlist seeds outlive a single load: refresh, retry and chip-toggling all reload the
    // feed, and passing emptyList() to any of them silently dropped every "Because you have
    // X" section with no way back short of editing a playlist.
    private var lastPlaylistSeeds: List<Pair<String, List<String>>> = emptyList()

    init {
        // Live removal: blocking a song drops it from the feed on screen without a
        // refresh. Unblock does not resurrect cards here — the next load brings them
        // back. Same companion for SearchViewModel.
        viewModelScope.launch {
            snapshotFlow { BlockedSongs.songs }.collect {
                val f = _feed.value ?: return@collect
                val filtered = f.withoutBlocked()
                if (filtered != f) _feed.value = filtered
            }
        }
        // Returning user with saved personalization gets the personalized feed;
        // everyone else gets the default. OnboardingStore.init runs in onCreate,
        // before any ViewModel exists, so in-memory state is ready here.
        // Playlist seeds arrive separately (MainActivity, once playlists load).
        val saved = OnboardingStore.selectedGenreEndpoints
        if (saved.isNotEmpty() || OnboardingStore.artistSeeds.isNotEmpty()) {
            loadPersonalized()
        } else {
            load()
        }
    }

    /** params = null loads the default feed; a chip's params reloads just that category. */
    fun load(params: String? = null) {
        if (params == null) {
            reloadDefault()
            return
        }
        loadJob?.cancel()
        personalizedJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val result = repository.home(params)
            if (result.sections.isEmpty()) {
                // Empty sections IS the failure signal — must match HomeScreen's check,
                // so a sectionless result never overwrites a good feed with a broken one.
                if (_feed.value == null) {
                    _errorMessage.value = "Couldn't load your home feed"
                }
            } else {
                _feed.value = result.copy(chips = defaultChips.ifEmpty { result.chips }).withoutBlocked()
                _selectedChip.value = params
            }
            _isLoading.value = false
        }
    }

    /** Tapping the active chip jumps back to the default feed. */
    fun onChipSelected(chip: HomeChip) =
        if (chip.params == _selectedChip.value) reloadDefault() else load(chip.params)

    fun loadMoreYouTubeItems(continuation: String?) {
        if (continuation.isNullOrBlank() || _isLoadingMore.value) return
        viewModelScope.launch {
            _isLoadingMore.value = true
            val next = try { repository.homeContinuation(continuation) } catch (_: Exception) { null }
            val cur = _feed.value
            if (next != null && cur != null && next.sections.isNotEmpty()) {
                _feed.value = cur.copy(
                    sections = cur.sections + next.sections.filter { ns -> cur.sections.none { it.title == ns.title } },
                    continuation = next.continuation ?: cur.continuation
                ).withoutBlocked()
            }
            _isLoadingMore.value = false
        }
    }

    /** Pull-to-refresh keeps the active chip filter — or the personalized feed when unfiltered. */
    fun refresh() {
        _heroShuffleSeed.value = kotlin.random.Random.nextInt()
        val chip = _selectedChip.value
        if (chip != null) load(chip) else reloadDefault()
    }

    fun retry() = reloadDefault()

    /** Genre/playlist/artist feed for returning users, plain feed otherwise. */
    private fun reloadDefault() = loadPersonalized()

    /**
     * The personalized feed: genre sections, then playlist-based recommendations
     * ("Because you have X"), then artist-based ones ("Because you like Y"),
     * then the default YouTube feed. Every personalized fetch is independent —
     * a failure yields an empty section, never blocks the rest.
     *
     * @param playlistSeeds (playlist name, seed videoIds). Passed in because
     * playlists live behind PlaylistsViewModel and change over time; genres
     * and artists come straight from the store. Null = keep the seeds from last
     * time, which is what every reload from refresh / chip / settings must do.
     */
    fun loadPersonalized(playlistSeeds: List<Pair<String, List<String>>>? = null) {
        if (playlistSeeds != null) lastPlaylistSeeds = playlistSeeds
        loadJob?.cancel()
        personalizedJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val baseDeferred = async { repository.home(null) }
            // Start the extra rows immediately: waiting for the base feed first
            // put every genre/related request behind its whole latency.
            recomputePersonalized()
            val home = baseDeferred.await()
            baseHome = home
            if (home.chips.isNotEmpty()) defaultChips = home.chips
            _selectedChip.value = null
            if (home.sections.isNotEmpty() || personalizedSections.isNotEmpty()) {
                showDefaultFeed()
                // Keep the refresh spinner up until the personalized sections
                // also land: stopping at the base feed made pull-to-refresh
                // look like it did nothing while sections still changed after.
                _isLoading.value = personalizedJob?.isActive == true
            } else if (personalizedJob?.isActive != true) {
                if (_feed.value == null) _errorMessage.value = "Couldn't load your home feed"
                _isLoading.value = false
            }
        }
    }

    /** Playlist seeds arrived after startup: patch the feed without refetching its base. */
    fun setPlaylistSeeds(playlistSeeds: List<Pair<String, List<String>>>) {
        if (playlistSeeds == lastPlaylistSeeds) return
        lastPlaylistSeeds = playlistSeeds
        if (_selectedChip.value != null) return
        recomputePersonalized()
    }

    private fun showDefaultFeed() {
        if (_selectedChip.value != null) return
        val base = baseHome ?: return
        val sections = personalizedSections + base.sections
        if (sections.isEmpty()) return
        _errorMessage.value = null
        _feed.value = base.copy(
            chips = defaultChips.ifEmpty { base.chips },
            sections = sections
        ).withoutBlocked()
    }

    private fun recomputePersonalized() {
        personalizedJob?.cancel()
        val genreDefs = OnboardingStore.selectedGenreEndpoints
        val artistSeeds = OnboardingStore.artistSeeds
        val playlistSeeds = lastPlaylistSeeds
        if (genreDefs.isEmpty() && artistSeeds.isEmpty() && playlistSeeds.isEmpty()) {
            personalizedSections = emptyList()
            if (baseHome != null && _selectedChip.value == null) showDefaultFeed()
            return
        }
        personalizedJob = viewModelScope.launch {
            val genreSections = genreDefs.map { (title, browseId, params) ->
                async {
                    try {
                        repository.genreTracks(browseId, params).copy(title = title)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        HomeSection(title, emptyList())
                    }
                }
            }.awaitAll().filter { it.cards.isNotEmpty() }
            val playlistSections = playlistSeeds.map { (name, vids) ->
                async { relatedSection("Because you have $name", vids) }
            }.awaitAll().filter { it.cards.isNotEmpty() }
            val artistSections = artistSeeds.map { (name, vids) ->
                async { relatedSection("Because you like $name", vids) }
            }.awaitAll().filter { it.cards.isNotEmpty() }
            ensureActive()
            personalizedSections = genreSections + playlistSections + artistSections
            if (_selectedChip.value == null) {
                showDefaultFeed()
                if (baseHome != null) {
                    val base = baseHome!!
                    if (personalizedSections.isNotEmpty() || base.sections.isNotEmpty()) {
                        _errorMessage.value = null
                        _isLoading.value = false
                    } else if (_feed.value == null) {
                        _errorMessage.value = "Couldn't load your home feed"
                        _isLoading.value = false
                    }
                }
            }
        }
    }

    /** One recommendation section from seed songs' related tracks. */
    private suspend fun relatedSection(title: String, seedIds: List<String>): HomeSection {
        val cards = seedIds.take(2).flatMap { vid ->
            try {
                repository.getRelatedSongs(vid)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }.distinctBy { it.videoId.ifBlank { it.title } }.take(10).map {
            HomeCard(
                it.title, it.artist, it.thumbnailUrl, videoId = it.videoId,
                isPodcastEpisode = it.isPodcastEpisode, isVideoSong = it.isVideoSong
            )
        }
        return HomeSection(title, cards)
    }

    /** Cards whose videoId is blocked never reach a feed the user sees. Sections
     *  emptied by the filter are dropped rather than shown as blank bands. */
    private fun HomeFeed.withoutBlocked(): HomeFeed = copy(
        sections = sections
            .map { it.copy(cards = it.cards.filterNot { card -> BlockedSongs.isBlocked(card.videoId) }) }
            .filter { it.cards.isNotEmpty() }
    )
}

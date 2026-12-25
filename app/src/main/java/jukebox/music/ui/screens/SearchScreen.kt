package jukebox.music.ui.screens

import android.content.Context
import android.app.Activity
import android.content.Intent
import android.widget.Toast
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.AddToPlaylistDialog
import jukebox.music.ui.components.SongInfoDialog
import jukebox.music.ui.components.SongMenuSheet
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.viewmodel.AddToPlaylistResult
import jukebox.music.viewmodel.PlaylistsViewModel
import kotlinx.coroutines.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.SearchHistory
import jukebox.music.data.AppSettings
import jukebox.music.data.GenreSection
import jukebox.music.data.parseYouTubeLink
import jukebox.music.data.SearchRepository
import jukebox.music.ui.theme.AmoledBlack
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.MintTeal
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.ui.theme.TextGrey
import jukebox.music.ui.theme.TextWhite
import jukebox.music.viewmodel.PlayerViewModel
import jukebox.music.viewmodel.SearchViewModel

private data class FilterOption(val label: String, val param: String?)

// Chip order + labels exactly as Echo orders them (All first, playlists split in two)
private val FilterOptions = listOf(
    FilterOption("All", SearchRepository.SearchFilter.ALL),
    FilterOption("Songs", SearchRepository.SearchFilter.SONGS),
    FilterOption("Videos", SearchRepository.SearchFilter.VIDEOS),
    FilterOption("Albums", SearchRepository.SearchFilter.ALBUMS),
    FilterOption("Artists", SearchRepository.SearchFilter.ARTISTS),
    FilterOption("Community Playlists", SearchRepository.SearchFilter.COMMUNITY_PLAYLISTS),
    FilterOption("Featured Playlists", SearchRepository.SearchFilter.FEATURED_PLAYLISTS),
    FilterOption("Podcasts", SearchRepository.SearchFilter.PODCASTS),
)

/**
 * Echo's DiscoverCategory model: a genre/mood card. Tapping it searches
 * [searchQuery] in the bar (Hits -> "Top Hits").
 */
data class DiscoverCategory(
    val title: String,
    val searchQuery: String,
    val startColor: Color,
    val endColor: Color,
    val imageUrl: String?,
    /** YouTube Music `FEmusic_moods_and_genres_category` params. */
    val ytParams: String? = null,
    val browseId: String? = null
)

data class DiscoverSection(val title: String?, val categories: List<DiscoverCategory>)

/** Echo's curated categories: artwork/colours/search terms keyed by ytParams,
 *  and the offline fallback grid (searched by name) when the API list fails. */
private val CURATED_CATEGORIES = listOf(
    DiscoverCategory("Apple Music Live", "Live Concert Music", Color(0xFF1E2124), Color(0xFF0F1012), "https://images.unsplash.com/photo-1501386761578-eac5c94b800a?w=450&auto=format&fit=crop&q=80"),
    DiscoverCategory("Hits", "Top Hits", Color(0xFFF59E0B), Color(0xFFD97706), "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=450&auto=format&fit=crop&q=80"),
    DiscoverCategory("Alternative", "Alternative Rock", Color(0xFF84CC16), Color(0xFF65A30D), "https://images.unsplash.com/photo-1465847899084-d164df4dedc6?w=450&auto=format&fit=crop&q=80"),
    DiscoverCategory("Pop", "Pop Hits", Color(0xFFEC4899), Color(0xFFDB2777), "https://images.unsplash.com/photo-1529626455594-4ff0802cfb7e?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX1BmNzc2V2p0YXJ5"),
    DiscoverCategory("Hip-Hop", "Hip Hop", Color(0xFF3B82F6), Color(0xFF1D4ED8), "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX2E4aVJuU05GOVQ0"),
    DiscoverCategory("Country", "Country Music", Color(0xFFD97706), Color(0xFFB45309), "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX1RXcFlyZEpRb1d3"),
    DiscoverCategory("Dance", "Dance Electronic", Color(0xFF10B981), Color(0xFF047857), "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX1NPTld3SDN3WGs4"),
    DiscoverCategory("Rock", "Classic Rock", Color(0xFFEF4444), Color(0xFFB91C1C), "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uXzJKTm5jUEZ5Uzlu"),
    DiscoverCategory("Latin", "Latin Music", Color(0xFFF43F5E), Color(0xFFBE123C), "https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX29wWTRjMHV1dWN5"),
    DiscoverCategory("R&B", "R&B Soul", Color(0xFF8B5CF6), Color(0xFF6D28D9), "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX2JxQ2hxc2J5UFhR"),
    DiscoverCategory("Indie", "Indie Pop Folk", Color(0xFF06B6D4), Color(0xFF0E7490), "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX21NWWpBbU01SDgy"),
    DiscoverCategory("Workout", "Workout Motivation Music", Color(0xFFF97316), Color(0xFFC2410C), "https://images.unsplash.com/photo-1517838277536-f5f99be501cd?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uXzIxYkNac21YZ2Z0"),
    DiscoverCategory("Chill", "Chill Vibes", Color(0xFF6366F1), Color(0xFF4338CA), "https://images.unsplash.com/photo-1518495973542-4542c06a5843?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX1JOQWZFeDByc2Jm"),
    DiscoverCategory("Party", "Party Hits", Color(0xFFA855F7), Color(0xFF7E22CE), "https://images.unsplash.com/photo-1492684223066-81342ee5ff30?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX2w1aW1CRDFTSUNo"),
    DiscoverCategory("Focus", "Deep Focus Study", Color(0xFF14B8A6), Color(0xFF0F766E), "https://images.unsplash.com/photo-1434030216411-0b793f4b4173?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX0NvNGNhWThMYWRh"),
    DiscoverCategory("Electronic", "Electronic EDM", Color(0xFF0284C7), Color(0xFF0369A1), "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=450&auto=format&fit=crop&q=80"),
    DiscoverCategory("Classical", "Classical Essentials", Color(0xFFCA8A04), Color(0xFFA16207), "https://images.unsplash.com/photo-1507838153414-b4b713384a76?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX1N4VmduTmdUR3dm"),
    DiscoverCategory("Jazz", "Jazz Classics", Color(0xFF4338CA), Color(0xFF312E81), "https://images.unsplash.com/photo-1511192336575-5a79af67a629?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX3lPcDFRaE9wM1BS"),
    DiscoverCategory("K-Pop", "K-Pop Hits", Color(0xFFD946EF), Color(0xFFA21CAF), "https://images.unsplash.com/photo-1516280440614-37939bbacd81?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX0JrbjBDOFFPSzJW"),
    DiscoverCategory("Metal", "Heavy Metal", Color(0xFF991B1B), Color(0xFF7F1D1D), "https://images.unsplash.com/photo-1526478806334-5fd488fcaabc?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uXzdlSXhKZ0hMV1Z4"),
    DiscoverCategory("Soul", "Soul Classics", Color(0xFFC2410C), Color(0xFF9A3412), "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=450&auto=format&fit=crop&q=80"),
    DiscoverCategory("Bollywood", "Bollywood Hits", Color(0xFFF59E0B), Color(0xFFB45309), "https://images.unsplash.com/photo-1533174072545-7a4b6ad7a6c3?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX0JrcUJGUHhxaTFV"),
    DiscoverCategory("Sleep", "Sleep Relaxing Music", Color(0xFF334155), Color(0xFF1E293B), "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uX1MxaFQ3Z0JMZkN4"),
    DiscoverCategory("Acoustic", "Acoustic Chill", Color(0xFF78350F), Color(0xFF451A03), "https://images.unsplash.com/photo-1510915361894-db8b60106cb1?w=450&auto=format&fit=crop&q=80", ytParams = "ggMPOg1uXzBTRFBmQ3N4b0R6")
)

/**
 * Echo's buildDiscoverSections: API sections in YouTube's order, curated
 * artwork/colours/search terms attached by matching ytParams. Without an
 * API list (offline, error) the curated grid is the fallback.
 */
internal fun buildDiscoverSections(
    moodAndGenres: List<jukebox.music.data.GenreSection>?
): List<DiscoverSection> {
    val sections = moodAndGenres.orEmpty().mapNotNull { group ->
        val categories = group.items.mapNotNull { item ->
            val params = item.params.ifBlank { return@mapNotNull null }
            val art = CURATED_CATEGORIES.firstOrNull { it.ytParams == params }
            val stripe = Color(item.stripeColor.toInt())
            DiscoverCategory(
                title = item.title,
                searchQuery = art?.searchQuery ?: item.title,
                startColor = art?.startColor ?: stripe.darken(0.35f),
                endColor = art?.endColor ?: stripe.darken(0.6f),
                imageUrl = art?.imageUrl,
                ytParams = params,
                browseId = item.browseId
            )
        }
        if (categories.isEmpty()) null else DiscoverSection(group.title, categories)
    }
    return sections.ifEmpty { listOf(DiscoverSection(null, CURATED_CATEGORIES)) }
}

private fun Color.darken(fraction: Float): Color = Color(
    red = red * (1f - fraction),
    green = green * (1f - fraction),
    blue = blue * (1f - fraction),
    alpha = 1f
)

/** Process-wide artwork cache for API categories without curated photos
 *  (Echo MoodAndGenresViewModel: borrowed from the category's first playlist). */
private object DiscoverArtworkCache {
    val artwork = java.util.concurrent.ConcurrentHashMap<String, String>()
    val requested: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
}

@Composable
fun SearchScreen(
    vm: PlayerViewModel = viewModel(),
    searchVm: SearchViewModel = viewModel(),
    onPlayDone: () -> Unit = {},
    playlistsVm: PlaylistsViewModel? = null,
    onListenTogether: () -> Unit = {},
    onOpenCharts: () -> Unit = {},
    onOpenLocalPlaylist: (Long) -> Unit = {}
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val searchQuery by searchVm.searchQuery.collectAsState()
    val searchResults by searchVm.searchResults.collectAsState()
    val currentFilter by searchVm.filter.collectAsState()
    val topResult by searchVm.topResult.collectAsState()
    val isLoading by searchVm.isLoading.collectAsState()
    val isLoadingMore by searchVm.isLoadingMore.collectAsState()
    val errorMessage by searchVm.errorMessage.collectAsState()

    val listState = rememberLazyListState()

    // Which song the overflow menu, the playlist picker or the info dialog is acting on.
    // Declared out here rather than inside the LazyColumn: a MutableState created in a
    // list item's scope is rebuilt per item and does not survive the item.
    var menuFor by remember { mutableStateOf<SearchResult?>(null) }
    var addingToPlaylist by remember { mutableStateOf<SearchResult?>(null) }
    var showingInfoFor by remember { mutableStateOf<SearchResult?>(null) }
    // Playlist/album drill-down: detail renders in place so the results survive back.
    var browseFor by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Auto-load more results when user scrolls near the bottom
    LaunchedEffect(listState, searchResults) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisibleIndex >= totalItems - 3 && totalItems > 0
        }.collect { nearBottom ->
            if (nearBottom) {
                searchVm.loadMore()
            }
        }
    }

    val suggestions by searchVm.suggestions.collectAsState()
    val textSuggestions by searchVm.textSuggestions.collectAsState()
    val suggestLoading by searchVm.suggestLoading.collectAsState()
    val librarySongs by searchVm.librarySongs.collectAsState()
    val libraryPlaylists by searchVm.libraryPlaylists.collectAsState()
    val libraryFilter by searchVm.libraryFilter.collectAsState()
    val libraryMode by AppSettings.searchLibraryMode.state.collectAsState()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    // Echo's two states: inactive shows Discover (or submitted results),
    // active hides it for history / Top result / library. submitted marks
    // a committed search whose full results stay inline under the bar.
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var discoverSections by remember { mutableStateOf<List<DiscoverSection>>(emptyList()) }
    val repo = remember { SearchRepository() }

    LaunchedEffect(Unit) { discoverSections = buildDiscoverSections(repo.moodAndGenresSections()) }
    LaunchedEffect(searchActive, libraryMode) {
        if (libraryMode) {
            searchVm.refreshLibraryIndex(context, playlistsVm)
        }
    }
    LaunchedEffect(searchQuery, searchActive, libraryMode) {
        if (searchActive && !libraryMode) searchVm.fetchSuggestions()
    }

    fun exitActive() {
        searchActive = false
        submitted = false
        searchVm.onQueryChange("")
        focusManager.clearFocus()
        keyboard?.hide()
    }

    // Committed search: library stays local (no history), a pasted YouTube
    // link plays/opens directly, anything else runs the full online search.
    val submitSearch: (String, Boolean) -> Unit = { raw, recordHistory ->
        val q = raw.trim()
        if (q.isNotEmpty()) {
            if (libraryMode) {
                searchActive = false
                submitted = true
                focusManager.clearFocus(force = true)
                keyboard?.hide()
            } else {
                val link = parseYouTubeLink(q)
                when {
                    !link?.videoId.isNullOrBlank() -> {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        searchActive = false
                        vm.playYouTubeSong(link!!.videoId, "", "")
                        onPlayDone()
                    }
                    !link?.channelId.isNullOrBlank() -> {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        searchActive = false
                        browseFor = link!!.channelId to "Artist"
                    }
                    else -> {
                        searchActive = false
                        submitted = true
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        searchVm.onQueryChange(q)
                        searchVm.performSearch(recordHistory)
                    }
                }
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                searchVm.onQueryChange(spoken)
                submitSearch(spoken, true)
            }
        }
    }
    val launchVoice: () -> Unit = {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    java.util.Locale.getDefault().toLanguageTag()
                )
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search...")
            }
            voiceLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Voice search is not available on this device",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    BackHandler(enabled = searchActive) { exitActive() }
    // Back from submitted results undoes the search back to Discover (bar
    // text kept, like Echo popping its results screen) instead of falling
    // through to the generic back-to-Home handler in MainActivity.
    BackHandler(enabled = submitted && !searchActive) { submitted = false }

    val playResult: (SearchResult) -> Unit = { r ->
        if (r.videoId.isBlank()) {
            browseFor = detailBrowseId(r) to r.title
        } else {
            vm.play(r)
            onPlayDone()
        }
    }


    // Playlist/album/artist tap lands here, not on another tab - back returns to results.
    val browse = browseFor
    if (browse != null) {
        BackHandler { browseFor = null }
        if (browse.first.startsWith("UC")) {
            ArtistDetailScreen(
                browseId = browse.first,
                title = browse.second,
                vm = vm,
                onBack = { browseFor = null },
                onOpenAlbum = { id, t -> browseFor = id to t },
                onBrowse = { id, t -> browseFor = id to t }
            )
        } else {
            AlbumDetailScreen(
                browseId = browse.first,
                title = browse.second,
                vm = vm,
                playlistsVm = playlistsVm,
                onBack = { browseFor = null },
                onBrowse = { id, t -> browseFor = id to t }
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // Slanted Search Title Banner — hidden while searching (Echo)
        if (!searchActive) {
        Box {
            if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 5.dp, y = 5.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outline)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Search", color = MaterialTheme.colorScheme.onSurface)
            }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.tertiary))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Search", fontWeight = FontWeight.Black, fontSize = 16.sp, color = if (glassOn) glassOnColor() else MaterialTheme.colorScheme.onTertiary)
            }
        }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Search bar: Echo pill anatomy (leading search/back, mic-or-clear,
        // globe ⇄ library source toggle) in Jukebox's chunky card language.
        // Tapping the pill activates the search states below; the leading
        // icon becomes Back while active, like Echo.
        Box(modifier = Modifier.fillMaxWidth()) {
            if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                    .clickable {
                        if (!searchActive) {
                            searchActive = true
                            focusRequester.requestFocus()
                        }
                    }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (searchActive) {
                            exitActive()
                        } else {
                            searchActive = true
                            focusRequester.requestFocus()
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (searchActive) Icons.Filled.ArrowBack else Icons.Filled.Search,
                        contentDescription = if (searchActive) "Back to discover" else "Search",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                TextField(
                    value = searchQuery,
                    onValueChange = { searchVm.onQueryChange(it) },
                    placeholder = {
                        Text(
                            if (libraryMode) "Search library" else "Artists, Songs, Lyrics & More",
                            maxLines = 1
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitSearch(searchQuery, true) }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused) searchActive = true },
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedPlaceholderColor = TextGrey(),
                        unfocusedPlaceholderColor = TextGrey()
                    )
                )
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchVm.onQueryChange("") }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    IconButton(onClick = { launchVoice() }) {
                        Icon(
                            Icons.Filled.Mic,
                            contentDescription = "Voice search",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(
                    onClick = { AppSettings.searchLibraryMode.set(!libraryMode) }
                ) {
                    Icon(
                        imageVector = if (libraryMode) Icons.Filled.LibraryMusic else Icons.Filled.Language,
                        contentDescription = if (libraryMode) "Library search — tap for online" else "Online search — tap to search your library",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Online filter chips belong to the submitted full-results state
        // only. Library chips live inside the library content (Echo's
        // sticky row), so they are not duplicated here.
        if (!searchActive && submitted && !libraryMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterOptions.forEach { option ->
                    val isSelected = currentFilter == option.param
                    FilterChip(
                        label = option.label,
                        selected = isSelected,
                        onClick = {
                            keyboard?.hide()
                            searchVm.setFilter(option.param)
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        if (searchActive && libraryMode) {
            LibraryResults(
                query = searchQuery,
                songs = librarySongs,
                playlists = libraryPlaylists,
                filter = libraryFilter,
                onFilterChange = { searchVm.setLibraryFilter(it) },
                currentVideoId = vm.currentVideoId,
                onPlaySong = { playResult(it) },
                onMoreSong = { menuFor = it },
                onOpenPlaylist = { onOpenLocalPlaylist(it) }
            )
        } else if (searchActive) {
            // Active online state: history when empty, Top result while typing.
            // Recommendations (Discover) are hidden — Echo's two-state model.
            if (searchQuery.isBlank()) {
                if (SearchHistory.queries.isNotEmpty()) {
                    RecentSearches(
                        queries = SearchHistory.queries,
                        onPick = { q -> submitSearch(q, true) },
                        onFill = { q -> searchVm.onQueryChange(q) },
                        onRemove = { SearchHistory.remove(it) },
                        onClearAll = { SearchHistory.clear() }
                    )
                } else {
                    Text(
                        "Search your library, or type to search YouTube Music",
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            } else if (suggestions.isEmpty() && textSuggestions.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (suggestLoading) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.tertiary)
                    } else {
                        Text(
                            "Press search to see all results",
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            } else {
                val topState = rememberLazyListState()
                LazyColumn(
                    state = topState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Typeahead text suggestions (Laya-style): tap commits a
                    // full search for that exact text.
                    if (textSuggestions.isNotEmpty()) {
                        items(textSuggestions, key = { "txt-$it" }) { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { submitSearch(suggestion, true) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    suggestion,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1
                                )
                            }
                        }
                        item(key = "top-head") {
                            SectionBanner(title = "Top result", isFirst = true)
                        }
                    } else {
                        item(key = "top-head") {
                            SectionBanner(title = "Top result", isFirst = true)
                        }
                    }
                    items(suggestions, key = { r -> "top-" + r.videoId.ifBlank { r.browseId + r.title } }) { r ->
                        ResultCard(
                            title = r.title,
                            artist = r.artist,
                            thumbnailUrl = r.thumbnailUrl,
                            onPlay = { playResult(r) },
                            onMore = if (r.videoId.isBlank()) null else ({ menuFor = r }),
                            isPlaying = r.videoId.isNotBlank() && r.videoId == vm.currentVideoId
                        )
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        } else if (submitted && libraryMode) {
            LibraryResults(
                query = searchQuery,
                songs = librarySongs,
                playlists = libraryPlaylists,
                filter = libraryFilter,
                onFilterChange = { searchVm.setLibraryFilter(it) },
                currentVideoId = vm.currentVideoId,
                onPlaySong = { playResult(it) },
                onMoreSong = { menuFor = it },
                onOpenPlaylist = { onOpenLocalPlaylist(it) }
            )
        } else if (submitted) {
            // Full results, Echo's grouped pattern; a chip filter keeps the
            // flat list. Pure function of the list, pagination regroups free.
            val groups = remember(searchResults, currentFilter, topResult) {
                if (currentFilter == null) {
                    // The Top result card shows its item above the groups;
                    // keep it out of the grouped rows so it appears once.
                    val topKey = topResult?.let {
                        it.videoId.ifBlank { it.browseId + it.playlistId + it.title }
                    }
                    val rows = if (topKey == null) searchResults else searchResults.filter { r ->
                        r.videoId.ifBlank { r.browseId + r.playlistId + r.title } != topKey
                    }
                    groupSearchResults(rows)
                } else listOf("" to searchResults)
            }
            when {
                isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Box {
                        if (!glassOn) {
                        Box(
                            modifier = Modifier
                                .offset(x = 4.dp, y = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.outline)
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Text("Loading...", color = BorderBlack)
                        }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.tertiary))
                                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            Text("Loading results...", fontWeight = FontWeight.Black, fontSize = 16.sp, color = if (glassOn) glassOnColor() else MaterialTheme.colorScheme.onTertiary)
                        }
                    }
                }
                errorMessage != null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(errorMessage ?: "", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                }
                searchResults.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No results found", color = MaterialTheme.colorScheme.onBackground)
                }
                else -> LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val top = if (currentFilter == null) topResult else null
                    if (top != null) {
                        item(key = "head-Top result") {
                            SectionBanner(title = "Top result", isFirst = true)
                        }
                        item(key = "top-result") {
                            ResultCard(
                                title = top.title,
                                artist = top.artist,
                                thumbnailUrl = top.thumbnailUrl,
                                onPlay = { playResult(top) },
                                onMore = if (top.videoId.isBlank()) null else ({ menuFor = top }),
                                isPlaying = top.videoId.isNotBlank() && top.videoId == vm.currentVideoId,
                                large = true
                            )
                        }
                    }
                    groups.forEachIndexed { groupIndex, (heading, rows) ->
                        if (heading.isNotBlank()) {
                            item(key = "head-$heading") {
                                SectionBanner(title = heading, isFirst = groupIndex == 0 && topResult == null)
                            }
                        }
                        items(
                            rows,
                            key = { r -> r.videoId.ifBlank { r.browseId + r.title } }
                        ) { r ->
                            ResultCard(
                                title = r.title,
                                artist = r.artist,
                                thumbnailUrl = r.thumbnailUrl,
                                onPlay = { playResult(r) },
                                onMore = if (r.videoId.isBlank()) null else ({ menuFor = r }),
                                isPlaying = r.videoId.isNotBlank() && r.videoId == vm.currentVideoId
                            )
                        }
                    }
                    if (isLoadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Idle: Echo's Discover — Charts entry, then YouTube's own
            // moods & genres sections in API order (no pinning). Tapping a
            // card searches its term in the bar (Hits -> "Top Hits").
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "charts", span = { GridItemSpan(maxLineSpan) }) {
                    DiscoverCategoryCard(
                        category = DiscoverCategory(
                            title = "Charts",
                            searchQuery = "",
                            startColor = Color(0xFFE11D48),
                            endColor = Color(0xFF7C3AED),
                            imageUrl = "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=900&auto=format&fit=crop&q=80"
                        ),
                        repo = repo,
                        onClick = { onOpenCharts() }
                    )
                }
                discoverSections.forEachIndexed { index, section ->
                    section.title?.let { title ->
                        item(key = "section_$index", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 12.dp, start = 2.dp)
                            )
                        }
                    }
                    items(section.categories, key = { c -> "${index}_${c.ytParams ?: c.title}" }) { category ->
                        DiscoverCategoryCard(
                            category = category,
                            repo = repo,
                            onClick = { submitSearch(category.searchQuery, false) }
                        )
                    }
                }
            }
        }

        // One sheet at a time: the menu closes before the picker or the info dialog
        // opens, so nothing stacks.
        menuFor?.let { song ->
            SongMenuSheet(
                song = song,
                isDownloaded = JukeboxDownloads.isDownloaded(song.videoId),
                onDismiss = { menuFor = null },
                onPlayNext = { vm.playNext(song); menuFor = null },
                onAddToQueue = { vm.addToQueue(song); menuFor = null },
                onStartRadio = { vm.startRadioFrom(song); menuFor = null; onPlayDone() },
                onAddToPlaylist = {
                    menuFor = null
                    addingToPlaylist = song
                },
                onShare = {
                    menuFor = null
                    shareSong(context, song)
                },
                onDownload = {
                    JukeboxDownloads.enqueue(song)
                    menuFor = null
                },
                onRemoveDownload = {
                    JukeboxDownloads.remove(song.videoId)
                    menuFor = null
                },
                onShowInfo = {
                    menuFor = null
                    showingInfoFor = song
                },
                onListenTogether = {
                    menuFor = null
                    onListenTogether()
                },
                onViewArtist = {
                    menuFor = null
                    val bid = song.artistBrowseId
                    if (bid.isNotBlank()) {
                        browseFor = bid to song.artist
                    } else {
                        scope.launch {
                            val found = SearchRepository().search(song.artist, SearchRepository.SearchFilter.ARTISTS)
                                .items.firstOrNull { it.browseId.isNotBlank() && it.title.equals(song.artist, ignoreCase = true) }
                                ?: SearchRepository().search(song.artist, SearchRepository.SearchFilter.ARTISTS)
                                    .items.firstOrNull { it.browseId.isNotBlank() }
                            if (found != null) browseFor = found.browseId to found.title.ifBlank { song.artist }
                        }
                    }
                },
                onViewAlbum = {
                    menuFor = null
                    val bid = song.albumBrowseId
                    if (bid.isNotBlank()) {
                        browseFor = bid to song.title
                    } else {
                        scope.launch {
                            val found = SearchRepository().search(song.title, SearchRepository.SearchFilter.ALBUMS)
                                .items.firstOrNull { it.browseId.isNotBlank() }
                            if (found != null) browseFor = found.browseId to found.title.ifBlank { song.title }
                        }
                    }
                },
                onRefetch = {
                    menuFor = null
                    jukebox.music.data.SearchRepository.invalidateStream(song.videoId)
                    if (song.videoId == vm.currentVideoId) vm.retryPlayback()
                    android.widget.Toast.makeText(context, "Refetched", android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        }

        val toAdd = addingToPlaylist
        if (toAdd != null && playlistsVm != null) {
            val playlists by playlistsVm.playlists.collectAsState()
            AddToPlaylistDialog(
                songs = listOf(toAdd),
                playlists = playlists,
                onAddToExisting = { id ->
                    scope.launch {
                        val result = playlistsVm.addToPlaylist(id, listOf(toAdd))
                        addingToPlaylist = null
                        toastResult(context, result)
                    }
                },
                onCreateWith = { name ->
                    scope.launch {
                        playlistsVm.createWithSongs(name, listOf(toAdd))
                        addingToPlaylist = null
                        Toast.makeText(context, "Added to $name", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { addingToPlaylist = null }
            )
        }

        showingInfoFor?.let { song ->
            SongInfoDialog(
                title = song.title,
                artist = song.artist,
                artworkUrl = song.thumbnailUrl,
                videoId = song.videoId,
                onDismiss = { showingInfoFor = null }
            )
        }
    }
}

/** Shares a plain text link, as the reference implementation does — no file attachment. */
internal fun shareSong(context: Context, song: SearchResult) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.videoId}")
    }
    context.startActivity(Intent.createChooser(intent, null))
}

internal fun toastResult(context: Context, result: AddToPlaylistResult) {
    val message = when {
        result.added == 0 -> "Already in that playlist"
        result.duplicates == 0 -> "Added ${result.added}"
        else -> "Added ${result.added}, ${result.duplicates} already there"
    }
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

/**
 * Library-mode results: local songs + local playlists, offline. In All only
 * the first 3 of each kind show (Echo's preview), filtered views show all.
 */
@Composable
private fun LibraryResults(
    query: String,
    songs: List<SearchResult>,
    playlists: List<jukebox.music.viewmodel.LibraryPlaylistRow>,
    filter: String,
    onFilterChange: (String) -> Unit,
    onPlaySong: (SearchResult) -> Unit,
    onMoreSong: (SearchResult) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    currentVideoId: String
) {
    val matchedSongs = remember(songs, query) {
        jukebox.music.viewmodel.filterLibrarySongs(songs, query)
    }
    val matchedPlaylists = remember(playlists, query) {
        jukebox.music.viewmodel.filterLibraryPlaylists(playlists, query)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("all" to "All", "songs" to "Songs", "playlists" to "Playlists").forEach { (value, label) ->
                FilterChip(label = label, selected = filter == value, onClick = { onFilterChange(value) })
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (query.isBlank()) {
            Text(
                "Search your playlists, liked and downloaded songs",
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp)
            )
            return@Column
        }
        val showSongs = filter == "all" || filter == "songs"
        val showPlaylists = filter == "all" || filter == "playlists"
        val visibleSongs = if (filter == "all") matchedSongs.take(3) else matchedSongs
        val visiblePlaylists = if (filter == "all") matchedPlaylists.take(3) else matchedPlaylists
        if ((showSongs && visibleSongs.isEmpty()) || (showPlaylists && visiblePlaylists.isEmpty()) ||
            (!showSongs && !showPlaylists)
        ) {
            val nothingMatches = (filter == "songs" && matchedSongs.isEmpty()) ||
                (filter == "playlists" && matchedPlaylists.isEmpty()) ||
                (filter == "all" && matchedSongs.isEmpty() && matchedPlaylists.isEmpty())
            if (nothingMatches) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No results in your library",
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                return@Column
            }
        }
        val libState = rememberLazyListState()
        LazyColumn(
            state = libState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (showSongs && visibleSongs.isNotEmpty()) {
                item(key = "lib-songs-head") {
                    SectionBanner(title = "Songs", isFirst = true)
                }
                items(visibleSongs, key = { r -> "lib-" + r.videoId }) { r ->
                    ResultCard(
                        title = r.title,
                        artist = r.artist,
                        thumbnailUrl = r.thumbnailUrl,
                        onPlay = { onPlaySong(r) },
                        onMore = { onMoreSong(r) },
                        isPlaying = r.videoId.isNotBlank() && r.videoId == currentVideoId
                    )
                }
            }
            if (showPlaylists && visiblePlaylists.isNotEmpty()) {
                item(key = "lib-playlists-head") {
                    SectionBanner(title = "Playlists", isFirst = visibleSongs.isEmpty())
                }
                items(visiblePlaylists, key = { r -> "libpl-" + r.id }) { row ->
                    ResultCard(
                        title = row.name,
                        artist = "${row.songCount} songs",
                        thumbnailUrl = row.thumbnailUrl,
                        onPlay = { onOpenPlaylist(row.id) },
                        onMore = null
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

/** Jukebox 3D chunky frame (offset shadow + thick border) around Echo's
 *  photo + gradient card: photo fills the tile, the start-colour gradient
 *  fades it out on the left for the title, bottom scrim for readability.
 *  Categories without curated art lazily borrow their first playlist cover. */
@Composable
private fun DiscoverCategoryCard(
    category: DiscoverCategory,
    repo: SearchRepository,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassOn = glassEnabled()
    var imageUrl by remember(category.ytParams) { mutableStateOf(category.imageUrl) }
    LaunchedEffect(category.ytParams) {
        val params = category.ytParams
        if (params != null && category.imageUrl == null) {
            val cached = DiscoverArtworkCache.artwork[params]
            if (cached != null) {
                imageUrl = cached
            } else if (DiscoverArtworkCache.requested.add(params)) {
                val url = runCatching {
                    repo.genreTracks(
                        category.browseId ?: "FEmusic_moods_and_genres_category",
                        params
                    ).cards.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl
                }.getOrNull()
                if (url != null) {
                    DiscoverArtworkCache.artwork[params] = url
                    imageUrl = url
                } else {
                    DiscoverArtworkCache.requested.remove(params)
                }
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(104.dp)
    ) {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(category.startColor, category.endColor)
                    )
                )
                .clickable(onClick = onClick)
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.CenterEnd,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.28f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .size(76.dp)
                        .rotate(18f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to category.startColor,
                                0.25f to category.startColor,
                                0.48f to category.startColor.copy(alpha = 0.85f),
                                0.70f to category.startColor.copy(alpha = 0.40f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.38f)
                            ),
                            startY = 60f
                        )
                    )
            )
            Text(
                text = category.title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 12.dp, end = 24.dp)
            )
            // Chunky 3D border drawn last so the photo cannot cover it.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
            )
        }
    }
}

@Composable
private fun RecentSearches(
    queries: List<String>,
    onPick: (String) -> Unit,
    onFill: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val glassOn = glassEnabled()
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionBanner(title = "Search history", isFirst = true)
        }
        items(queries, key = { it }) { query ->
            Box {
                // 3D shadow layer, same as every other card in the app.
                if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 3.dp, y = 3.dp)
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                        .clickable { onPick(query) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        query,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    // Its own tap target, so forgetting a query never starts it.
                    IconButton(onClick = { onRemove(query) }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Remove $query from recent searches",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    // Fill the bar without searching (Echo's arrow_top_left).
                    IconButton(onClick = { onFill(query) }) {
                        Icon(
                            Icons.Filled.NorthWest,
                            contentDescription = "Put $query in the search bar",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        item {
            Box(modifier = Modifier.padding(top = 8.dp)) {
                FilterChip(label = "Clear all", selected = false, onClick = onClearAll)
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    val bgColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val textColor = if (glassOn && selected) glassOnColor() else if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        // 3D Shadow Layer
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 3.dp, y = 3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.outline)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(label, fontWeight = FontWeight.Black, fontSize = 13.sp, color = BorderBlack)
        }
        }
        // Main Chip Surface
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = if (selected) glassIndicatorTint() else null) else Modifier.background(bgColor))
                .border(if (glassOn) GlassEdgeWidth else 2.5.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = textColor
            )
        }
    }
}

@Composable
private fun ResultCard(
    title: String,
    artist: String,
    thumbnailUrl: String,
    onPlay: () -> Unit,
    onMore: (() -> Unit)? = null,
    isPlaying: Boolean = false,
    large: Boolean = false
) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(if (large) 112.dp else 76.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (large) 112.dp else 76.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = if (isPlaying) glassIndicatorTint() else null) else Modifier.background(
                    if (isPlaying) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.surface
                ))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                // The card plays, matching the playlist rows. A play button beside the
                // title read as "play this one song" while the row did something else.
                .clickable(onClick = onPlay)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(if (large) 88.dp else 56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MintTeal)
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnailUrl.isBlank()) {
                    Text(
                        title.firstOrNull()?.uppercase() ?: "?",
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    SubcomposeAsyncImage(
                        model = thumbnailUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Text(
                                title.firstOrNull()?.uppercase() ?: "?",
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        error = {
                            Text(
                                title.firstOrNull()?.uppercase() ?: "?",
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Black, fontSize = if (large) 16.sp else 14.sp, maxLines = 1, color = if (glassOn && isPlaying) glassOnColor() else if (isPlaying) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface)
                Text(artist, fontSize = if (large) 14.sp else 12.sp, maxLines = 1, color = if (glassOn && isPlaying) glassOnColor().copy(alpha = 0.72f) else if (isPlaying) MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurface)
            }
            // Its own tap target, so opening the menu does not also start playback.
            // Browse rows carry none — tap opens the detail page instead.
            if (onMore != null) {
                IconButton(
                    onClick = onMore,
                    modifier = Modifier.then(if (glassEnabled()) Modifier.lightweightGlassSurface(CircleShape) else Modifier)
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "More options for $title",
                        tint = if (glassOn && isPlaying) glassOnColor() else if (isPlaying) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** Unfiltered results split by type into fixed-order headings, Echo's pattern. */
private fun groupSearchResults(items: List<SearchResult>): List<Pair<String, List<SearchResult>>> {
    val songs = items.filter { it.videoId.isNotBlank() && !it.isVideoSong }
    val videos = items.filter { it.videoId.isNotBlank() && it.isVideoSong }
    val playlists =
        items.filter { it.videoId.isBlank() && (it.isPlaylist || it.pageType.contains("PLAYLIST")) }
    val albums =
        items.filter { it.videoId.isBlank() && !it.isPlaylist && it.pageType.contains("ALBUM") }
    val artists =
        items.filter { it.videoId.isBlank() && !it.isPlaylist && it.pageType.contains("ARTIST") }
    val seen = (songs + videos + playlists + albums + artists).toSet()
    val rest = items.filter { it !in seen && it.browseId.isNotBlank() }
    return listOf(
        "Songs" to songs,
        "Videos" to videos,
        "Playlists" to playlists,
        "Albums" to albums,
        "Artists" to artists,
        "More" to rest
    ).filter { it.second.isNotEmpty() }
}

/** Detail target: raw browseId, or VL-prefixed when only a playlistId survived. */
private fun detailBrowseId(r: SearchResult): String =
    r.browseId.ifBlank { "VL${r.playlistId}" }

@Preview(showBackground = true, name = "Search Light")
@Composable
private fun SearchPreviewLight() {
    JukeboxTheme(darkTheme = false) {
        SearchScreen(vm = PlayerViewModel(), searchVm = SearchViewModel())
    }
}

package jukebox.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import jukebox.music.data.jukeboxNavDataStore
import jukebox.music.data.listen.ListenClient
import jukebox.music.data.listen.SyncManager
import jukebox.music.ui.components.MiniPlayer
import jukebox.music.ui.components.QueueSheet
import jukebox.music.ui.components.SongToolsHost
import jukebox.music.ui.screens.AlbumDetailScreen
import jukebox.music.ui.screens.AmbientModeScreen
import jukebox.music.ui.screens.ChartsScreen
import jukebox.music.ui.screens.PodcastsScreen
import jukebox.music.ui.screens.MoodsScreen
import jukebox.music.ui.screens.ArtistDetailScreen
import jukebox.music.ui.screens.FullSheetPlayer
import jukebox.music.ui.screens.ListenTogetherScreen
import jukebox.music.ui.screens.download.DownloadQueueScreen
import jukebox.music.ui.screens.DownloadedPlaylistScreen
import jukebox.music.ui.screens.HomeScreen
import jukebox.music.ui.screens.CachedSongsScreen
import jukebox.music.ui.screens.TopSongsScreen
import jukebox.music.ui.screens.HistoryScreen
import jukebox.music.ui.screens.OnboardingScreen
import jukebox.music.ui.screens.LocalSongsScreen
import jukebox.music.ui.screens.PlaylistsScreen
import jukebox.music.ui.screens.SearchScreen
import jukebox.music.ui.screens.SettingsScreen
import jukebox.music.ui.screens.TabCustomizerScreen
import jukebox.music.ui.screens.NavTab
import jukebox.music.ui.screens.allAvailableTabs
import jukebox.music.data.HomePrefs
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.SearchHistory
import jukebox.music.data.UpdateChecker
import jukebox.music.data.UpdatePrefs
import jukebox.music.data.UpdateResult
import jukebox.music.data.WhatsNewInfo
import jukebox.music.data.lyrics.LyricsProviderRegistry
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import jukebox.music.JukeboxLinks
import jukebox.music.ui.components.UpdateDialog
import jukebox.music.ui.components.WhatsNewDialog
import jukebox.music.updater.UpdateNotificationHelper
import jukebox.music.data.auth.AccountLibrary
import jukebox.music.data.auth.YtAuth
import jukebox.music.data.auth.YtCookieAuth
import jukebox.music.data.AppSettings
import jukebox.music.data.LikeStore
import jukebox.music.data.PodcastProgress
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.LocalDialogBackdrop
import jukebox.music.ui.components.LocalLiquidBackdrop
import androidx.compose.foundation.shape.CircleShape
import jukebox.music.ui.components.barEdgeColor
import jukebox.music.ui.components.glassBarTint
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.LocalBarsBottomPadding
import jukebox.music.ui.components.liquidGlassSurface
import jukebox.music.data.auth.YtCookieStore
import jukebox.music.ui.screens.LoginScreen
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.ui.theme.OnboardingStore
import jukebox.music.ui.theme.TextBlack
import jukebox.music.ui.theme.TextWhite
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.viewmodel.HomeViewModel
import jukebox.music.viewmodel.PlaylistsViewModel
import jukebox.music.viewmodel.PlayerViewModel

// YouTube's library page for the signed-in account's likes (same address
// Echo browses for `FEmusic_liked_videos`).
private const val LIKED_BROWSE_ID = "FEmusic_liked_videos"

// Local-only disliked-songs page (LikeStore mirror), handled like the liked
// page but resolved on-device in SearchRepository.getDetail.
private const val DISLIKED_BROWSE_ID = "jukebox_disliked"

/**
 * Asks the window for the display's highest refresh-rate mode when the user
 * enabled "High refresh rate"; resets to the system default mode when off.
 */
@Suppress("DEPRECATION")
private fun applyHighRefreshRate(activity: ComponentActivity, enabled: Boolean) {
    runCatching {
        val window = activity.window
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            window.windowManager.defaultDisplay
        } ?: return
        val best = display.supportedModes?.maxByOrNull { it.refreshRate }
        val attrs = window.attributes
        if (enabled && best != null) {
            attrs.preferredDisplayModeId = best.modeId
            attrs.preferredRefreshRate = best.refreshRate
        } else {
            attrs.preferredDisplayModeId = 0
            attrs.preferredRefreshRate = 0f
        }
        window.attributes = attrs
    }
}

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()
    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val mediaPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // YouTube account login — cookie session behind the YtAuth seam
    // (Echo architecture). No Google SDK, no OAuth client IDs.
    private val auth: YtAuth by lazy { YtCookieAuth() }

    // The startup check's verdict is held for Compose instead of being shown
    // from a background thread. A process death simply re-runs the check.
    private val pendingUpdate = MutableStateFlow<UpdateResult.UpdateAvailable?>(null)
    private val whatsNewInfo = MutableStateFlow<WhatsNewInfo?>(null)

    // Incoming VIEW/SEND link intents (tapped YouTube links, share-to-Jukebox),
    // consumed once by the composition; onNewIntent reposts into the same flow.
    private val pendingLink = MutableStateFlow<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLink.value = intent
    }

    private val currentVersionName: String
        get() = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingLink.value = intent
        ThemeStore.init(applicationContext)
        OnboardingStore.init(applicationContext)
        HomePrefs.init(applicationContext)
        PlayerAppearancePrefs.init(applicationContext)
        SearchHistory.init(applicationContext)
        LyricsProviderRegistry.init(applicationContext)
        YtCookieStore.init(applicationContext)
        LikeStore.init(applicationContext)
        PodcastProgress.init(applicationContext)
        // Warm the account library now so the Playlists tab doesn't pay the
        // 1-2s browse wait on first open.
        if (YtCookieStore.hasSapisid() && AppSettings.youtubeSync.value) AccountLibrary.load()
        // Startup update flow, mirroring Echo: check GitHub, show the release
        // notes, notify if the user wants it, then send every public download
        // path to the ad-supported website. What's New is fetched separately
        // for the version that was actually installed.
        UpdatePrefs.init(applicationContext)
        lifecycleScope.launch {
            val current = currentVersionName
            val lastSeen = UpdatePrefs.getLastSeenVersion(applicationContext)
            val shouldShowWhatsNew = lastSeen.isNotBlank() && lastSeen != current
            if (lastSeen.isBlank()) {
                // Fresh install, not an update — nothing "new" to show.
                UpdatePrefs.setLastSeenVersion(current)
            }

            // Fetch both in parallel, but publish What's New only after the
            // update check finishes so the update prompt always leads. If an
            // update exists, its dialog shows first; What's New follows after
            // the user dismisses it.
            val whatsNewJob = if (shouldShowWhatsNew) {
                async { UpdateChecker.fetchWhatsNew(current) }
            } else {
                null
            }

            if (UpdatePrefs.shouldAutoCheck(applicationContext)) {
                // Let the notification-permission prompt settle before posting.
                delay(2_000L)
                val result = UpdateChecker.check(
                    applicationContext,
                    includeBeta = UpdatePrefs.shouldCheckBeta(applicationContext)
                )
                when (result) {
                    is UpdateResult.UpdateAvailable -> {
                        UpdatePrefs.setAvailable(true, result.latestVersion)
                        pendingUpdate.value = result
                        if (UpdatePrefs.shouldNotify(applicationContext) &&
                            !UpdatePrefs.wasNotified(applicationContext, result.latestVersion) &&
                            UpdateNotificationHelper.showUpdateNotification(
                                applicationContext,
                                result.latestVersion
                            )
                        ) {
                            UpdatePrefs.markNotified(applicationContext, result.latestVersion)
                        }
                    }
                    is UpdateResult.UpToDate -> {
                        UpdatePrefs.setAvailable(false)
                        UpdateNotificationHelper.cancel(applicationContext)
                    }
                    is UpdateResult.Error -> Unit
                }
                UpdatePrefs.setLastChecked("Just now")
            }

            whatsNewInfo.value = whatsNewJob?.await()
        }
        vm.attach(applicationContext)
        askNotificationPermission()
        askMediaPermission()
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            // Same instance PlaylistsScreen resolves internally: both `viewModel()` calls
            // land in the Activity's ViewModelStore, so the list and the detail screen
            // share one selection instead of each holding its own.
            val playlistsVm: PlaylistsViewModel = viewModel()
            // Same Activity-scoped instance HomeScreen resolves internally — the
            // onboarding gate's loadPersonalized lands on the feed Home shows.
            val homeVm: HomeViewModel = viewModel()
            val context = androidx.compose.ui.platform.LocalContext.current
            val startupUpdate = pendingUpdate.collectAsState().value
            val startupWhatsNew = whatsNewInfo.collectAsState().value
            var screen by remember { mutableStateOf("home") }
            var showSheet by remember { mutableStateOf(false) }
            // Queue lives at the Box level, not inside FullSheetPlayer, so it can open
            // from the mini player on any tab as well as from the full player.
            var showQueue by remember { mutableStateOf(false) }
            var showTabCustomizer by remember { mutableStateOf(false) }
            var showOnboarding by remember { mutableStateOf(!OnboardingStore.isDone) }
            var showListenTogether by remember { mutableStateOf(false) }
            var showLogin by remember { mutableStateOf(false) }
            var showAmbient by remember { mutableStateOf(false) }
            val highRefresh by AppSettings.highRefreshRate.state.collectAsState()
            LaunchedEffect(highRefresh) {
                applyHighRefreshRate(this@MainActivity, highRefresh)
            }
            // "downloads" is intentionally absent: it is no longer a nav tab —
            // it lives inside Playlists now (PlaylistsScreen's Downloads card).
            val defaultTabs = listOf("home", "search", "playlists", "settings")
            var activeTabs by remember { mutableStateOf(defaultTabs) }
            // Album/playlist detail page — lives inside the Home tab
            var detailId by remember { mutableStateOf<String?>(null) }
            var detailTitle by remember { mutableStateOf("") }
            // Which local playlist the detail screen is showing. Separate from detailId,
            // which is a YouTube browseId for AlbumDetailScreen — the two id spaces are
            // unrelated, so sharing one variable would invite a Long/String mixup.
            var playlistId by remember { mutableStateOf<Long?>(null) }
            // Where Back from a local playlist detail returns to: the tab it was
            // opened from (Home/Search/Playlists), not always Playlists.
            var playlistReturnTab by remember { mutableStateOf("playlists") }

            // Incoming links (Echo's handleDeepLinkIntent): tapped YouTube
            // links and share-to-Jukebox text route into playback/detail.
            // Songs fetch their title/author first so the mini/player never
            // show blank, then autoplay with the full player open.
            val linkRepo = remember { jukebox.music.data.SearchRepository() }
            fun handleDeepLink(intent: Intent) {
                var uri = intent.data
                if (uri == null) {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                        Regex("(https?://[^\\s]+)").find(text)?.let { match ->
                            uri = android.net.Uri.parse(
                                match.value.trimEnd(')', ',', '.', '"', '\'')
                            )
                        }
                    }
                }
                val u = uri ?: return
                intent.data = null
                intent.removeExtra(Intent.EXTRA_TEXT)
                val host = u.host.orEmpty()
                val seg = u.pathSegments
                val first = seg.firstOrNull().orEmpty()
                // Detail/search destinations must close the player sheet or
                // they open invisibly underneath it (Echo pops its player
                // route on navigate; Jukebox's sheet is an overlay sibling).
                when (first) {
                    "playlist" -> {
                        val listId = u.getQueryParameter("list").orEmpty()
                        if (listId.isNotBlank()) {
                            showSheet = false
                            detailId = listId
                            detailTitle = ""
                            screen = "home"
                        }
                    }
                    "browse" -> seg.lastOrNull()?.takeIf { it.isNotBlank() }?.let {
                        showSheet = false
                        detailId = it
                        detailTitle = ""
                        screen = "home"
                    }
                    "channel", "c", "user" -> seg.getOrNull(1)?.takeIf { it.startsWith("UC") }?.let {
                        showSheet = false
                        detailId = it
                        detailTitle = ""
                        screen = "home"
                    }
                    "search" -> {
                        showSheet = false
                        screen = "search"
                    }
                    else -> {
                        val videoId = when {
                            first == "watch" -> u.getQueryParameter("v")
                            first == "v" || first == "embed" || first == "shorts" -> seg.getOrNull(1)
                            host == "youtu.be" -> seg.firstOrNull()
                            else -> null
                        }?.takeIf { it.isNotBlank() }
                        if (videoId != null) {
                            scope.launch {
                                val info = runCatching { linkRepo.getMediaInfo(videoId) }.getOrNull()
                                vm.playYouTubeSong(
                                    videoId = videoId,
                                    title = info?.title?.ifBlank { null } ?: "Unknown song",
                                    artist = info?.author?.ifBlank { null } ?: "Unknown artist",
                                    artUrl = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
                                )
                                showSheet = true
                            }
                        }
                    }
                }
            }
            val incomingLink by pendingLink.collectAsState()
            LaunchedEffect(incomingLink) {
                val link = incomingLink ?: return@LaunchedEffect
                pendingLink.value = null
                handleDeepLink(link)
            }

            // Listen Together — WebSocket client + sync manager. Created once, live for
            // the Activity's lifetime. The client connects to the public community server.
            val listenClient = remember { ListenClient() }
            val syncManager = remember { SyncManager(listenClient) }
            vm.setSyncManager(syncManager)
            // When a guest is approved, the host immediately pushes the room's
            // current track/position so the guest doesn't sit on their own song.
            syncManager.onSendCurrentTrack = { vm.broadcastCurrentTrackToRoom() }

            // Track saved tab order live: backup restore writes the same
            // DataStore key, and the nav bar must follow without a restart.
            LaunchedEffect(Unit) {
                context.jukeboxNavDataStore.data.collect { prefs ->
                    val saved = prefs[stringPreferencesKey("tab_order")]
                        ?.split(",")
                        // Old installs persisted "downloads"; drop it so the removed
                        // tab doesn't resurrect from the saved order.
                        ?.filter { it.isNotBlank() && it != "downloads" && allAvailableTabs.any { t -> t.id == it } }
                    if (!saved.isNullOrEmpty()) {
                        // Settings (locked) always sits last, whatever an
                        // older save or drag-move left behind.
                        activeTabs = saved.sortedBy { id ->
                            allAvailableTabs.find { it.id == id }?.locked == true
                        }
                    }
                }
            }

            // Playlist seeds for personalized home sections. One upgrade load per
            // playlist-set change: songsOf is suspend, so this lives in an effect.
            // Guarded by lastSeeds so adding songs behind the current seeds never
            // refires a feed reload.
            val playlistState by playlistsVm.playlists.collectAsState()
            var lastSeeds by remember {
                mutableStateOf<List<Pair<String, List<String>>>>(emptyList())
            }
            LaunchedEffect(playlistState) {
                if (playlistState.isEmpty()) return@LaunchedEffect
                val seeds = playlistState.take(3).mapNotNull { e ->
                    val vids = playlistsVm.songsOf(e.playlist.id)
                        .take(2).map { it.videoId }.filter { it.isNotBlank() }
                    if (vids.isEmpty()) null else e.playlist.name to vids
                }
                if (seeds.isNotEmpty() && seeds != lastSeeds) {
                    lastSeeds = seeds
                    homeVm.setPlaylistSeeds(seeds)
                }
            }

            // Backdrop hoisted above the early-return branches below so
            // Onboarding/TabCustomizer (composed before the main provider)
            // also see glassEnabled() == true in Liquid Glass mode.
            val appBackdrop = rememberLayerBackdrop()
            // Glass dock fold: scrolling the page down collapses the docked
            // mini row into the tab pill; scrolling up brings it back.
            // Continuous fold progress 0 (expanded) -> 1 (minimal), driven
            // by cumulative scroll travel like Laya's scroll connection.
            // Dock fold controlled by scroll; only active when glass is fully enabled
            // (liquid switch + API 31+ + backdrop available). Continuous 0..1
            // progress from scroll travel shrinks the mini player and crossfades
            // to the folded row.
            val dockFoldState = remember { mutableFloatStateOf(0f) }
            // NOTE: no backdrop check here — this read happens ABOVE the
            // CompositionLocalProvider that supplies the backdrop (line ~638),
            // so current is always null there and the fold would never run.
            // The backdrop is checked at the GlassDockedBar call site instead,
            // which is inside the provider.
            val glassNavEnabledNow by androidx.compose.runtime.rememberUpdatedState(
                PlayerAppearancePrefs.liquidNavEffective &&
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            )
            val dockConnection = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (!glassNavEnabledNow) return Offset.Zero
                        val next = (dockFoldState.floatValue - available.y / 300f)
                            .coerceIn(0f, 1f)
                        // Smooth interpolation: update continuously for buttery
                        // fold animation (no quantization jank).
                        dockFoldState.floatValue = next
                        return Offset.Zero
                    }
                }
            }
            val dockFold = dockFoldState.floatValue

            // First launch: genre picker gates everything, same early-return
            // pattern as the tab customizer below. Back exits — the user can
            // onboard on next launch; nothing half-persisted.
            if (showOnboarding) {
                BackHandler { (context as? ComponentActivity)?.finish() }
                JukeboxTheme {
                    CompositionLocalProvider(
                        LocalLiquidBackdrop provides appBackdrop,
                        LocalDialogBackdrop provides appBackdrop
                    ) {
                        // Pages persist their own data; completion just reveals home.
                        OnboardingScreen(
                            onComplete = {
                                showOnboarding = false
                                homeVm.loadPersonalized()
                            },
                            auth = auth
                        )
                    }
                }
                return@setContent
            }

            if (showTabCustomizer) {
                // This branch returns before the BackHandler below is ever composed,
                // so nothing consumed the system back key and the Activity finished —
                // dumping the user on the launcher. Register one here instead.
                BackHandler { showTabCustomizer = false }
                JukeboxTheme {
                CompositionLocalProvider(
                    LocalLiquidBackdrop provides appBackdrop,
                    LocalDialogBackdrop provides appBackdrop
                ) {
                TabCustomizerScreen(
                    activeTabs = activeTabs,
                    onSave = { tabs ->
                        activeTabs = tabs
                        showTabCustomizer = false
                        // If the current screen was hidden, go to the first visible tab
                        if (screen !in tabs) {
                            screen = tabs.firstOrNull() ?: "home"
                        }
                        // Persist tab order to DataStore
                        scope.launch {
                            context.jukeboxNavDataStore.edit { prefs ->
                                prefs[stringPreferencesKey("tab_order")] = tabs.joinToString(",")
                            }
                        }
                    },
                    onBack = { showTabCustomizer = false }
                )
                }
                }
                return@setContent
            }

            // There was NO BackHandler, so system back finished the activity and dumped
            // the user on the launcher. Back now: close the player sheet first, then walk
            // any tab back to Home, then close an open detail page. Only plain Home exits.
            // Listen Together screen: back closes it before anything else.
            BackHandler(enabled = showListenTogether) {
                showListenTogether = false
            }
            BackHandler(enabled = showSheet || screen != "home" || detailId != null || playlistId != null) {
                when {
                    showListenTogether -> showListenTogether = false
                    showSheet -> showSheet = false
                    // A detail page is an OVERLAY: it never changes `screen`, so closing
                    // it drops straight back to whatever tab is underneath — no tab
                    // switch animation, which is what used to flash Home for half a
                    // second on the way back to Playlists.
                    detailId != null -> { detailId = null; detailTitle = "" }
                    // Back returns to whichever tab opened this playlist detail.
                    screen == "playlist" -> { playlistId = null; screen = playlistReturnTab }
                    // Downloads is entered from Playlists, so back goes there.
                    screen == "downloads" -> screen = "playlists"
                    screen == "cached" -> screen = "playlists"
                    else -> screen = "home"
                }
            }
            JukeboxTheme {
                if (startupUpdate != null) {
                    UpdateDialog(
                        checking = false,
                        result = startupUpdate,
                        onDismiss = { pendingUpdate.value = null },
                        onRetry = {},
                        onOpenWebsite = {
                            val version = startupUpdate.latestVersion
                            pendingUpdate.value = null
                            if (!JukeboxLinks.openWebsite(context, version)) {
                                Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                } else if (startupWhatsNew != null) {
                    WhatsNewDialog(
                        info = startupWhatsNew,
                        onDismiss = {
                            scope.launch {
                                UpdatePrefs.setLastSeenVersion(currentVersionName)
                            }
                            whatsNewInfo.value = null
                        }
                    )
                }
                val barsBottom = if (vm.currentVideoId.isNotBlank()) 168.dp else 88.dp
                CompositionLocalProvider(
                    LocalLiquidBackdrop provides appBackdrop,
                    // Dialogs/menus sample the app backdrop from ANY screen
                    // (previously only provided inside the player, so menus
                    // elsewhere fell back to solid). Player overrides locally.
                    LocalDialogBackdrop provides appBackdrop,
                    LocalBarsBottomPadding provides barsBottom
                ) {
                Surface(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        // Content fills the whole window behind the floating
                        // bars; the backdrop layer is this content box only,
                        // so glass bars sample the screen, never themselves.
                        Box(modifier = Modifier.fillMaxSize().nestedScroll(dockConnection).layerBackdrop(appBackdrop)) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                // edge-to-edge: without this every banner ("Keep Listening",
                                // "Search", "Playlists", "Settings") sat under the status bar
                                // clock / notification panel. Pushes all screen content clear.
                                .statusBarsPadding()
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                // ponytail: VoxMusic/Echo concept (directional slide + fade), original code
                                AnimatedContent(
                                    targetState = screen,
                                    transitionSpec = {
                                        val order = listOf("home", "search", "playlists", "podcasts", "charts", "moods", "playlist", "downloads", "settings")
                                        val dir = if (order.indexOf(targetState) >= order.indexOf(initialState)) 1 else -1
                                        (slideInHorizontally(animationSpec = tween(300, easing = EaseOutCubic)) { it * dir / 2 } +
                                            fadeIn(animationSpec = tween(200))) togetherWith
                                            (slideOutHorizontally(animationSpec = tween(300, easing = EaseOutCubic)) { -it * dir / 2 } +
                                                fadeOut(animationSpec = tween(200)))
                                    },
                                    label = "tabswitch"
                                ) { target ->
                                    when (target) {
                                        // Detail pages are NOT rendered here — they are an
                                        // overlay above this Box (see `DetailOverlay`), so
                                        // opening one never changes `screen`.
                                        "home"      -> {
                                                HomeScreen(
                                                    vm,
                                                    playlistsVm = playlistsVm,
                                                    onBrowseClick = { id, pageTitle ->
                                                        detailId = id
                                                        detailTitle = pageTitle
                                                    },
                                                    // Same route the Playlists tab uses, so a
                                                    // playlist opened from Home behaves
                                                    // identically to one opened from the list.
                                                    onOpenPlaylist = { id ->
                                                        playlistReturnTab = "home"
                                                        playlistId = id
                                                        screen = "playlist"
                                                    },
                                                    onOpenHistory = { screen = "history" },
                                                    onListenTogether = { screen = "listen_together" },
                                                    onOpenPodcasts = { screen = "podcasts" },
                                                    onOpenCharts = { screen = "charts" }
                                                )
                                        }
                                        // Playing from search must not navigate. It used to set
                                         // screen = "home" on play, so tapping a result teleported the
                                         // user out of the results they were reading. The MiniPlayer
                                         // is already visible from every tab, so there is nothing to gain.
                                         // Playing from search opens the full-screen player rather than
                                         // navigating to a tab: the MiniPlayer is the player surface here, and
                                         // switching to Home threw away the results the user was reading.
                                         "search"    -> SearchScreen(
                                            vm = vm,
                                            onPlayDone = { showSheet = true },
                                            playlistsVm = playlistsVm,
                                            onListenTogether = { screen = "listen_together" },
                                            onOpenCharts = { screen = "charts" },
                                            onOpenLocalPlaylist = { id ->
                                                playlistReturnTab = "search"
                                                playlistId = id
                                                screen = "playlist"
                                            }
                                        )
                                        // Downloads is reached from the Playlists
                                        // card, not the nav bar — the route stays.
                                        "playlists" -> PlaylistsScreen(
                                            onOpenLocal = { screen = "local" },
                                            // AlbumDetailScreen already renders any
                                            // browse page by id, so liked songs reuse
                                            // it — no separate screen, no new data code.
                                            onOpenLiked = {
                                                detailId = LIKED_BROWSE_ID
                                                detailTitle = "Liked songs"
                                            },
                                            // A YouTube playlist is a browseId, so the
                                            // existing detail screen opens and plays it.
                                            onOpenYtPlaylist = { browseId, title ->
                                                detailId = browseId
                                                detailTitle = title
                                            },
                                            onOpenArtist = { browseId, title ->
                                                detailId = browseId
                                                detailTitle = title
                                            },
                                            onOpenPlaylist = { id ->
                                                playlistReturnTab = "playlists"
                                                playlistId = id
                                                screen = "playlist"
                                            },
                                            onOpenCachedSongs = { screen = "cached" },
                                            // Echo's My Top 50 is virtual (live
                                            // history query), not a created playlist.
                                            onOpenTop50 = { screen = "top50" }
                                        )
                                        "local" -> LocalSongsScreen(
                                            playerVm = vm,
                                            onBack = { screen = "playlists" }
                                        )
                                        "playlist" -> DownloadedPlaylistScreen(
                                            vm = playlistsVm,
                                            playerVm = vm,
                                            onBack = { playlistId = null; screen = playlistReturnTab },
                                            playlistId = playlistId,
                                            onListenTogether = { screen = "listen_together" },
                                            onOpenDownloads = { screen = "downloads" }
                                        )
                                        "cached" -> CachedSongsScreen(
                                            playerVm = vm,
                                            onBack = { screen = "playlists" },
                                            onPlayDone = { showSheet = true }
                                        )
                                        "top50" -> TopSongsScreen(
                                            playerVm = vm,
                                            onBack = { screen = "playlists" },
                                            onPlayDone = { showSheet = true }
                                        )
                                        "downloads" -> DownloadQueueScreen(
                                            onBack = { screen = "playlists" },
                                            playlistsVm = playlistsVm,
                                            // So the row overflow can reach queue actions. The
                                            // queue's own DownloadViewModel deliberately knows
                                            // nothing about playback.
                                            playerVm = vm,
                                            onListenTogether = { screen = "listen_together" }
                                        )
                                        "listen_together" -> ListenTogetherScreen(
                                            client = listenClient,
                                            syncManager = syncManager,
                                            onBack = { screen = "home" }
                                        )
                                        // Top-bar history button on Home lands here.
                                        // The generic BackHandler already sends any
                                        // non-home screen back to Home.
                                        "history" -> HistoryScreen(
                                            playerVm = vm,
                                            onBack = { screen = "home" },
                                            onPlayDone = { showSheet = true },
                                            onBrowseClick = { id, t -> detailId = id; detailTitle = t }
                                        )
                                        "podcasts" -> PodcastsScreen(
                                            vm = vm,
                                            onBack = { screen = "home" },
                                            onBrowseClick = { id, t -> detailId = id; detailTitle = t },
                                            onPlayDone = { showSheet = true }
                                        )
                                        "charts" -> ChartsScreen(
                                            vm = vm,
                                            onBack = { screen = "home" },
                                            onBrowseClick = { id, t -> detailId = id; detailTitle = t },
                                            onPlayDone = { showSheet = true },
                                            onOpenMoods = { screen = "moods" }
                                        )
                                        "moods" -> MoodsScreen(
                                            vm = vm,
                                            onBack = { screen = "charts" },
                                            onBrowseClick = { id, t -> detailId = id; detailTitle = t },
                                            onPlayDone = { showSheet = true }
                                        )
                                        else        -> SettingsScreen(
                                            onCustomizeTabs = { showTabCustomizer = true },
                                            // Temporary probe: proves whether the row tap
                                            // reaches the Activity at all. Remove once
                                            // the dialog is confirmed on device.
                                            onSignIn = {
                                                Toast.makeText(
                                                    applicationContext,
                                                    "opening login…",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                showLogin = true
                                            },
                                            auth = auth,
                                            playlistsVm = playlistsVm,
                                            onOpenAmbient = { showAmbient = true },
                                            onOpenDisliked = {
                                                detailId = DISLIKED_BROWSE_ID
                                                detailTitle = "Disliked songs"
                                            }
                                        )
                                    }
                                }
                                // Album / artist / playlist detail, drawn ABOVE the tab
                                // rather than inside it. Keeping `screen` untouched while a
                                // detail is open is what makes back return to the tab you came
                                // from, and it removed the Home flash the tab-switch animation
                                // used to cause on the way back from a Playlists-opened page.
                                val dId = detailId
                                if (dId != null) {
                                    if (dId.startsWith("UC")) {
                                        ArtistDetailScreen(
                                            browseId = dId,
                                            title = detailTitle,
                                            vm = vm,
                                            onBack = { detailId = null },
                                            onOpenAlbum = { id, t -> detailId = id; detailTitle = t },
                                            onBrowse = { id, t -> detailId = id; detailTitle = t },
                                            onListenTogether = { detailId = null; detailTitle = ""; screen = "listen_together" }
                                        )
                                    } else {
                                        AlbumDetailScreen(
                                            browseId = dId,
                                            title = detailTitle,
                                            vm = vm,
                                            // So the per-track menu's "Add to playlist"
                                            // has a playlist list to write into.
                                            playlistsVm = playlistsVm,
                                            onBack = { detailId = null },
                                            onBrowse = { id, t -> detailId = id; detailTitle = t },
                                            onListenTogether = { detailId = null; detailTitle = ""; screen = "listen_together" }
                                        )
                                    }
                                }
                            }
                        }
                        }
                        // Vox morph: mini + nav slide/fade away as the player
                        // expands from the mini's corner of the screen, and
                        // reverse on close. One emphasized 380ms motion for
                        // the player (Vox: easeInOutCubicEmphasized), nav
                        // exits downward like Vox's bottom bar.
                        val emphEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
                        AnimatedVisibility(
                            visible = !showSheet,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            enter = fadeIn(tween(300)) +
                                slideInVertically(tween(350, easing = EaseOutCubic)) { it },
                            exit = fadeOut(tween(250)) +
                                slideOutVertically(tween(350, easing = EaseOutCubic)) { it }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // A detail/playlist page is an overlay that never
                                // changes `screen`, so picking a tab must dismiss
                                // it first — otherwise the tap swaps the hidden
                                // tab underneath while the overlay stays on top
                                // and the tap looks dead.
                                val navPick: (String) -> Unit = { picked ->
                                    detailId = null
                                    detailTitle = ""
                                    playlistId = null
                                    screen = picked
                                }
                                val glassNavOn = PlayerAppearancePrefs.liquidNavEffective &&
                                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                                    LocalLiquidBackdrop.current != null
                                if (glassNavOn) {
                                    GlassDockedBar(
                                        vm = vm,
                                        current = screen,
                                        activeTabs = activeTabs,
                                        onPick = navPick,
                                        onOpenPlayer = { showSheet = true },
                                        foldProgress = dockFold
                                    )
                                } else {
                                    if (vm.currentVideoId.isNotBlank()) {
                                        MiniPlayer(vm = vm, onOpen = { showSheet = true })
                                    }
                                    AppNavBar(
                                        current = screen,
                                        activeTabs = activeTabs,
                                        onPick = navPick
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = showSheet,
                            // Zoom-from-mini approximation (Laya zoom): the sheet
                            // scales up from the mini player as it rises, instead
                            // of a true shared-element flight.
                            enter = fadeIn(tween(380, easing = emphEasing)) +
                                slideInVertically(tween(380, easing = emphEasing)) { h -> (h * 0.85f).toInt() } +
                                androidx.compose.animation.scaleIn(
                                    animationSpec = tween(380, easing = emphEasing),
                                    initialScale = 0.94f
                                ),
                            // Fast fade only on exit: both player layouts already
                            // animate the sheet down themselves (drag/back spring)
                            // before calling onClose, so a second 380ms slide-out
                            // here read as a slow, laggy close.
                            exit = fadeOut(tween(160))
                        ) {
                            FullSheetPlayer(
                                vm = vm,
                                onClose = { showSheet = false },
                                playlistsVm = playlistsVm,
                                onOpenQueue = { showQueue = true },
                                onListenTogether = { showSheet = false; detailId = null; detailTitle = ""; screen = "listen_together" },
                                onBrowse = { id, t -> showSheet = false; detailId = id; detailTitle = t },
                                onOpenAmbient = { showSheet = false; showAmbient = true }
                            )
                        }
                        // After FullSheetPlayer so it composites on top of it when both
                        // are open (queue launched from the full player).
                        if (showQueue) {
                            QueueSheet(vm = vm, onDismiss = { showQueue = false }, onBrowse = { id, t -> showQueue = false; showSheet = false; detailId = id; detailTitle = t }, onListenTogether = { showQueue = false; detailId = null; detailTitle = ""; screen = "listen_together" })
                        }
                        // YouTube account sign-in overlay — opens from Settings.
                        if (showLogin) {
                            LoginScreen(
                                auth = auth,
                                onClose = { showLogin = false }
                            )
                        }
                        if (showAmbient) {
                            AmbientModeScreen(
                                vm = vm,
                                onExit = { showAmbient = false }
                            )
                        }
                        // Ringtone trimmer/progress + Song DNA windows, opened
                        // from any song menu via SongToolsState.
                        SongToolsHost()
                    }
                }
                }
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun askMediaPermission() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            mediaPermission.launch(permission)
        }
    }

    override fun onDestroy() {
        vm.release()
        super.onDestroy()
    }
}


/**
 * Glass-mode docked bar: the mini player merges into the tab surface
 * (expanded) and folds away on scroll, leaving the tabs pill + separate
 * circular search button. Behaviorally Laya's glass bar; original code.
 */

/**
 * Glass-mode bar, Laya-shaped in both states (original implementation):
 * expanded = mini pill above the tabs pill (search inside); folded =
 * [selected-tab capsule][inline mini segment][search circle], no tabs row.
 * The fold is continuous: [foldProgress] 0..1 from scroll travel shrinks
 * and fades the mini pill and crossfades to the folded row.
 */
@Composable
private fun GlassDockedBar(
    vm: PlayerViewModel,
    current: String,
    activeTabs: List<String>,
    onPick: (String) -> Unit,
    onOpenPlayer: () -> Unit,
    foldProgress: Float
) {
    val hasSong = vm.currentVideoId.isNotBlank()
    val folded = foldProgress > 0.5f
    val expandedAmount = 1f - foldProgress
    val allTabs = activeTabs.mapNotNull { id -> allAvailableTabs.find { it.id == id } }
    val pillShape = RoundedCornerShape(percent = 50)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        if (hasSong && foldProgress < 0.99f) {
            Box(
                modifier = Modifier
                    .height((72f * expandedAmount).dp)
                    .graphicsLayer { alpha = expandedAmount }
                    .clip(RoundedCornerShape(16.dp))
            ) {
                MiniPlayer(vm = vm, onOpen = onOpenPlayer)
            }
        }
        if (!folded) {
            Box(
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = (expandedAmount * 2f).coerceIn(0f, 1f) }
            ) {
                LayaTabsRow(
                    tabs = allTabs,
                    selectedIndex = allTabs.indexOfFirst { it.id == current },
                    onPick = onPick,
                    glass = true,
                    containerModifier = Modifier
                        .clip(pillShape)
                        .liquidGlassSurface(pillShape)
                        .border(GlassEdgeWidth, GlassEdgeColor, pillShape)
                        .padding(6.dp)
                )
            }
        } else {
            // Folded: selected-tab capsule (icon only) + inline mini
            // segment + search circle, one row at bar height.
            val selectedTab = allTabs.find { it.id == current }
            val searchTab = allTabs.find { it.id == "search" }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .graphicsLayer { alpha = ((foldProgress - 0.5f) * 2f).coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedTab != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .liquidGlassSurface(CircleShape)
                            .border(GlassEdgeWidth, GlassEdgeColor, CircleShape)
                            .clickable { onPick(selectedTab.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = selectedTab.icon,
                            contentDescription = selectedTab.label,
                            tint = glassOnColor(),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                if (hasSong) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .liquidGlassSurface(pillShape)
                            .border(GlassEdgeWidth, GlassEdgeColor, pillShape)
                    ) {
                        MiniPlayer(vm = vm, onOpen = onOpenPlayer, embedded = true, inline = true)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (searchTab != null) {
                    val selected = current == "search"
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .liquidGlassSurface(
                                CircleShape,
                                surfaceTint = if (selected) glassIndicatorTint() else null
                            )
                            .border(GlassEdgeWidth, GlassEdgeColor, CircleShape)
                            .clickable { onPick("search") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = searchTab.icon,
                            contentDescription = searchTab.label,
                            tint = if (selected) glassOnColor()
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Glass-OFF navigation: the original chunky 3D bar returns whole — offset
 * extrusion shadow, 3dp ink border, solid selected pill with its own shadow
 * stamp, bare icons elsewhere. (Glass ON uses the docked Laya bar instead.)
 */
@Composable
private fun AppNavBar(current: String, activeTabs: List<String>, onPick: (String) -> Unit) {
    val barShape = RoundedCornerShape(20.dp)
    // Outer padding gives room for the side-extrusion 3D shadow (offset 4,4).
    Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 0.dp)) {
        // 3D shadow box — offset down+right behind the main bar, read from
        // the theme like every other card's.
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(barShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            activeTabs.forEach { tabId ->
                val tab = allAvailableTabs.find { it.id == tabId }
                if (tab != null) {
                    NavButton(tab.label, tab.icon, current == tab.id) { onPick(tab.id) }
                }
            }
        }
    }
}

/** Chunky tab: bare icon unselected; color pill + label selected. */
@Composable
private fun NavButton(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Box(contentAlignment = Alignment.Center) {
            // 3D shadow behind pill.
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outline)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    label.uppercase(),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            // Active pill = the palette's Navigation colour (primaryContainer).
            val navColor = MaterialTheme.colorScheme.primaryContainer
            val onNav = if (navColor.luminance() > 0.5f) TextBlack else TextWhite
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(navColor)
                    .border(2.5.dp, BorderBlack, RoundedCornerShape(12.dp))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = onNav, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(label.uppercase(), fontWeight = FontWeight.Black, fontSize = 12.sp, color = onNav)
            }
        }
    } else {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun FloatingTabsBar(
    current: String,
    activeTabs: List<String>,
    onPick: (String) -> Unit
) {
    val shape = RoundedCornerShape(percent = 50)
    val lightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val allTabs = activeTabs.mapNotNull { id -> allAvailableTabs.find { it.id == id } }
    Box(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .fillMaxWidth()
    ) {
        LayaTabsRow(
            tabs = allTabs,
            selectedIndex = allTabs.indexOfFirst { it.id == current },
            onPick = onPick,
            glass = false,
            containerModifier = Modifier
                .then(
                    if (lightTheme) Modifier.shadow(
                        10.dp, shape, clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.10f),
                        spotColor = Color.Black.copy(alpha = 0.16f)
                    ) else Modifier
                )
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(GlassEdgeWidth, barEdgeColor(), shape)
                .padding(6.dp)
        )
    }
}

/**
 * The tabs row shared by both bars: equal labeled cells (icon over label),
 * a travelling indicator that lifts past the bar while grabbed/travelling,
 * stretches with travel lag, follows the finger directly while dragging
 * (hold, slide, release to select, haptic tick per tab crossed), then
 * settles back down on landing. In [minimal] (folded) only the selected
 * tab keeps its label. The container paint is caller-supplied and drawn on
 * an empty match-parent layer so the lifted pill can stand past the bar's
 * edges unclipped, behind the glyphs.
 */
@Composable
private fun LayaTabsRow(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onPick: (String) -> Unit,
    glass: Boolean,
    minimal: Boolean = false,
    containerModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val cellCenters = remember { mutableStateMapOf<String, Float>() }
    var cellWidthPx by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }
    var pillCenterPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf(false) }
    fun nearestTabIndex(centerPx: Float): Int =
        tabs.indices.minByOrNull { i -> abs((cellCenters[tabs[i].id] ?: 0f) - centerPx) } ?: -1
    val pillCenterAnim by animateFloatAsState(
        targetValue = pillCenterPx,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "pillCenter"
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (selectedIndex >= 0 || dragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "pillAlpha"
    )
    val lift by animateFloatAsState(
        targetValue = if (lifted) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "pillLift"
    )
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(selectedIndex, tabs.size, cellCenters.size) {
        if (!dragging && selectedIndex in tabs.indices) {
            cellCenters[tabs[selectedIndex].id]?.let { center ->
                if (abs(center - pillCenterPx) > 1.5f) lifted = true
                pillCenterPx = center
            }
        }
    }
    // Lifted = settled back down once the travel animation lands.
    LaunchedEffect(pillCenterAnim) {
        if (!dragging && abs(pillCenterAnim - pillCenterPx) < 1.5f) lifted = false
    }
    val stepPx = if (tabs.size > 1) {
        val first = cellCenters[tabs.first().id] ?: 0f
        val last = cellCenters[tabs.last().id] ?: first
        (last - first) / (tabs.size - 1)
    } else cellWidthPx
    val lag = if (stepPx > 0f) (abs(pillCenterPx - pillCenterAnim) / stepPx).coerceIn(0f, 1f) else 0f
    val lightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    // While the finger holds the pill it tracks the finger directly; the
    // spring only owns the travel after a tap/release.
    val renderedCenter = if (dragging) pillCenterPx else pillCenterAnim
    Box(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.matchParentSize().then(containerModifier))
        if (tabs.isNotEmpty() && cellWidthPx > 0f && rowHeightPx > 0f) {
            val density = LocalDensity.current
            val restW = cellWidthPx
            val restH = rowHeightPx
            val liftedH = restH + with(density) { (12.dp + 9.dp).toPx() }
            val liftedW = liftedH * restW / restH
            val pillWPx = restW + (liftedW - restW) * lift
            val pillHPx = restH + (liftedH - restH) * lift
            val pillShape = RoundedCornerShape(percent = 50)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    // Zero-size layout: the lifted pill draws past the bar's
                    // edges without ever resizing the bar (Laya's pill is
                    // placed by its own layout, measured separately).
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            Constraints(
                                minWidth = 0, minHeight = 0,
                                maxWidth = constraints.maxWidth.coerceAtLeast(0),
                                maxHeight = constraints.maxHeight.coerceAtLeast(0)
                            )
                        )
                        layout(0, 0) { placeable.place(0, 0) }
                    }
                    .width(with(density) { pillWPx.toDp() })
                    .height(with(density) { pillHPx.toDp() })
                    .graphicsLayer {
                        translationX = renderedCenter - pillWPx / 2f
                        translationY = (restH - pillHPx) / 2f
                        alpha = pillAlpha
                        scaleX = 1f + lag * 0.16f
                        scaleY = 1f - lag * 0.08f
                    }
                    .clip(pillShape)
            ) {
                // Flat indicator at rest; the glass lens hands over as the
                // pill lifts (Laya's flat-to-lifted handover).
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            if (glass) {
                                if (lightTheme) Color.White.copy(alpha = 0.55f)
                                else Color.Black.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            }
                        )
                )
                if (glass && lift > 0.01f) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = lift }
                            .liquidGlassSurface(
                                pillShape,
                                surfaceTint = if (lightTheme) Color.White.copy(alpha = 0.55f)
                                else Color.Black.copy(alpha = 0.5f)
                            )
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { rowHeightPx = it.height.toFloat() }
                .pointerInput(tabs, selectedIndex) {
                    if (tabs.isEmpty()) return@pointerInput
                    var lastHapticIndex = -1
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragging = true
                            lifted = true
                            lastHapticIndex = selectedIndex.coerceAtLeast(0)
                        },
                        onDragCancel = { dragging = false },
                        onDragEnd = {
                            dragging = false
                            val target = nearestTabIndex(pillCenterPx)
                            if (target >= 0 && target != selectedIndex) onPick(tabs[target].id)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val firstC = cellCenters[tabs.first().id] ?: 0f
                            val lastC = cellCenters[tabs.last().id] ?: firstC
                            // Track the finger itself, 1:1 (Laya's dragTo).
                            pillCenterPx = change.position.x.coerceIn(firstC, lastC)
                            val idx = nearestTabIndex(pillCenterPx)
                            if (idx >= 0 && idx != lastHapticIndex) {
                                lastHapticIndex = idx
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
                    label = "tabScale"
                )
                val tint by animateColorAsState(
                    targetValue = if (glass) {
                        if (selected) glassOnColor() else glassOnColor().copy(alpha = 0.65f)
                    } else {
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(200),
                    label = "tabTint"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { coords ->
                            cellCenters[tab.id] =
                                coords.positionInParent().x + coords.size.width / 2f
                            cellWidthPx = coords.size.width.toFloat()
                        }
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable {
                            if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPick(tab.id)
                        }
                        .padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier
                            .size(25.dp)
                            .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                    )
                    if (!minimal || selected) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

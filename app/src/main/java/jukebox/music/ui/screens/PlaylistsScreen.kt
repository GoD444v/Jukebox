package jukebox.music.ui.screens

import android.widget.Toast
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import jukebox.music.data.HomePrefs
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ThumbDown
import jukebox.music.data.AppSettings
import jukebox.music.data.auth.AccountLibrary
import jukebox.music.data.auth.YtCookieStore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import jukebox.music.data.DetailPage
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.SearchRepository
import jukebox.music.data.YtPlaylistRow
import jukebox.music.data.db.dao.PlaylistWithCount
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.export.AudioExport
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.ChunkyAction
import jukebox.music.ui.components.ChunkyWindow
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.MintTeal
import jukebox.music.ui.theme.NeonPink
import jukebox.music.ui.theme.SunnyYellow
import jukebox.music.ui.theme.TextGrey
import jukebox.music.viewmodel.PlayerViewModel
import jukebox.music.viewmodel.PlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Placeholder tile colour, cycling the same three accents the mockup used. */
private val tileAccents = listOf(NeonPink, SunnyYellow, MintTeal)

@Composable
/**
 * The playlist list.
 *
 * No card offers Delete or Rename. The built-in Downloaded playlist must not be
 * deletable at all, and `PlaylistDao.delete` enforces that in SQL with
 * `AND isSystem = 0` — so a Delete button on a system card would look enabled and then
 * silently do nothing. Omitting the control everywhere is the consistent answer, and it
 * spares the UI a branch on `isSystem` that the DAO already guards.
 *
 * [onOpenPlaylist] opens a playlist's detail screen, which is where Play lives.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun PlaylistsScreen(
    vm: PlaylistsViewModel = viewModel(),
    onOpenPlaylist: (Long) -> Unit = {},
    onOpenLocal: () -> Unit = {},
    onOpenCachedSongs: () -> Unit = {},
    onOpenLiked: () -> Unit = {},
    onOpenYtPlaylist: (String, String) -> Unit = { _, _ -> },
    onOpenArtist: (String, String) -> Unit = { _, _ -> }
) {
    val glassOn = glassEnabled()
    val playlists by vm.playlists.collectAsState()
    val pinned by vm.pinnedPlaylists.collectAsState()
    // Play next / Add to queue / Download all are playlist-level actions, and the player
    // owns the queue — the same Activity-scoped instance the rest of the app uses, so a
    // playlist queued from here is the queue the player sheet shows.
    val playerVm: PlayerViewModel = viewModel()
    var showAddDialog by remember { mutableStateOf(false) }
    var showSpotifyImport by remember { mutableStateOf(false) }
    // Horizontal scroll layout: this tab takes Laya's shape (action tiles,
    // plain rows, horizontal playlist cards) instead of the chunky cards.
    val horizontalMode = HomePrefs.horizontalScrollLayout
    var busy by remember { mutableStateOf(false) }
    var renameFor by remember { mutableStateOf<PlaylistWithCount?>(null) }
    var deleteFor by remember { mutableStateOf<PlaylistWithCount?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { SearchRepository() }

    // Pinned first, in pin order, then everything else in the database's own
    // last-updated order. `sortedWith` is stable, so the tails keep that order; a
    // hidden playlist is filtered out rather than deleted.
    val hiddenCount = playlists.count { !it.playlist.isSystem && it.playlist.isHidden }
    val visiblePlaylists = androidx.compose.runtime.remember(playlists, pinned) {
        val pinnedIds = pinned.map { it.playlistId }
        playlists
            .filter { !it.playlist.isSystem && !it.playlist.isHidden }
            .sortedBy { pinnedIds.indexOf(it.playlist.id).let { i -> if (i == -1) Int.MAX_VALUE else i } }
    }

    // Pull to refresh: reloads the YouTube account list (and re-kicks the
    // detail prefetch for anything new) and reconciles the Downloaded
    // playlist against the download index. Local playlists are Room flows and
    // update themselves; this exists for the two things that need the network
    // or the index — and as the manual retry when an offline load failed.
    var refreshing by remember { mutableStateOf(false) }
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                AccountLibrary.load(force = true)
                runCatching { JukeboxDownloads.reconcileDownloadedPlaylist() }
                withTimeoutOrNull(4000) {
                    AccountLibrary.playlists.first { it != null }
                }
                delay(400)
                refreshing = false
            }
        },
        state = pullState,
        modifier = Modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = jukebox.music.ui.components.LocalBarsBottomPadding.current)
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // Banner + downloads button, so the list below is entirely playlists.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 5.dp, y = 5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text("Playlists", color = MaterialTheme.colorScheme.onSurface)
                }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    // Under Nothing, primary == onSurface (both textPrimary),
                    // so the banner ink must flip to onPrimary to stay visible.
                    Text(
                        "Playlists", fontWeight = FontWeight.Black, fontSize = 16.sp,
                        color = if (glassOn) glassOnColor() else if (PlayerAppearancePrefs.nothingStyle) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // One entry for create + all four import sources. Previously separate
            // + and import buttons opened two dialogs; a playlist starts either
            // empty or from somewhere, so one window covers both.
            NewPlaylistButton(onClick = { showAddDialog = true })
            // The download-queue button used to sit here; it lives on the
            // Downloaded songs screen now, next to the list it manages.
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Badge
        Box {
            if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 3.dp, y = 3.dp)
                    .clip(RoundedCornerShape(50.dp))
                    .background(MaterialTheme.colorScheme.outline)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("${visiblePlaylists.size} PLAYLISTS", color = BorderBlack, fontSize = 11.sp)
            }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.tertiary))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(50.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    "${visiblePlaylists.size} PLAYLISTS",
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = if (glassOn) glassOnColor() else MaterialTheme.colorScheme.onTertiary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Liked songs. Shown regardless of sign-in: local likes are mirrored
        // on this device, so a signed-out user still has a real list here
        // instead of the card vanishing and reading as a broken feature.
        if (horizontalMode) {
            LayaEntryRow(
                icon = Icons.Filled.Favorite,
                title = "YouTube liked songs",
                subtitle = "Liked on your YouTube account",
                onClick = onOpenLiked
            )
        } else {
            LikedEntryCard(onClick = onOpenLiked)
        }
        Spacer(modifier = Modifier.height(14.dp))

        // Local songs, labelled exactly as EchoMusic labels this entry ("Local").
        // (Disliked songs moved to Settings → Library.)
        if (horizontalMode) {
            LayaEntryRow(
                icon = Icons.Filled.MusicNote,
                title = "Local",
                subtitle = "Songs on this device",
                onClick = onOpenLocal
            )
        } else {
            LocalEntryCard(onClick = onOpenLocal)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Downloaded playlist — every completed download. Opens the downloaded
        // songs playlist (not the download queue), so it plays like any playlist.
        if (horizontalMode) {
            LayaEntryRow(
                icon = Icons.Filled.Download,
                title = "Downloaded",
                subtitle = "Downloads on this device",
                onClick = {
                    scope.launch {
                        vm.systemPlaylistId()?.let { onOpenPlaylist(it) }
                    }
                }
            )
        } else {
            DownloadedEntryCard(onClick = {
                scope.launch {
                    vm.systemPlaylistId()?.let { onOpenPlaylist(it) }
                }
            })
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Laya's cached-songs folder: streamed songs still in the song cache.
        if (horizontalMode) {
            LayaEntryRow(
                icon = Icons.Filled.Storage,
                title = "Cached songs",
                subtitle = "Streamed songs kept on this device",
                onClick = onOpenCachedSongs
            )
        } else {
            CachedEntryCard(onClick = onOpenCachedSongs)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // My Top 50 (Laya): rebuilt from play history on every tap.
        val top50Click: () -> Unit = {
            scope.launch {
                // Already built: just open it like every other entry. Only
                // the first tap creates it (from history, below).
                playlists.firstOrNull { it.playlist.name == "My Top 50" }?.let {
                    onOpenPlaylist(it.playlist.id)
                    return@launch
                }
                val songs = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val rows = jukebox.music.data.db.JukeboxDatabase
                            .getDatabase(context.applicationContext)
                            .playHistoryDao().observeAll().first()
                        rows.filter { it.videoId.isNotBlank() && !it.videoId.startsWith("local:") }
                            .groupBy { it.videoId }
                            .values
                            .sortedByDescending { it.size }
                            .take(50)
                            .map { group ->
                                val e = group.maxByOrNull { it.playedAt } ?: group.first()
                                jukebox.music.data.models.SearchResult(
                                    videoId = e.videoId,
                                    title = e.title,
                                    artist = e.artist,
                                    thumbnailUrl = e.thumbnailUrl?.takeIf { it.isNotBlank() }
                                        ?: "https://i.ytimg.com/vi/${e.videoId}/mqdefault.jpg"
                                )
                            }
                    }.getOrDefault(emptyList())
                }
                if (songs.isEmpty()) {
                    android.widget.Toast.makeText(context, "Play some songs first — your Top 50 builds from history", android.widget.Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val id = vm.createWithSongs("My Top 50", songs)
                if (id != null) onOpenPlaylist(id)
            }
        }
        if (horizontalMode) {
            LayaEntryRow(
                icon = Icons.Filled.Favorite,
                title = "My Top 50",
                subtitle = "Your most-played songs",
                onClick = top50Click
            )
        } else {
            Top50EntryCard(onClick = top50Click)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // The account's own YouTube playlists, under the same gate. Tapping
        // a row opens getDetail on its browseId, so they play like any album.
        // "Sync with YouTube" off hides this whole section: without it the
        // switch would stop writes but still surface the account's library.
        val syncOn by AppSettings.youtubeSync.state.collectAsState()
        if (syncOn && YtCookieStore.hasSapisid()) {
            val ytPlaylists by AccountLibrary.playlists.collectAsState()
            val loadFailed by AccountLibrary.loadFailed.collectAsState()
            val loaded = ytPlaylists
            // Dedup: filter out YouTube playlists whose name contains "liked"
            // since we already show "YouTube liked songs" as a separate entry.
            val filteredYt = loaded?.filter { !it.title.contains("liked", ignoreCase = true) }
            LaunchedEffect(Unit) { AccountLibrary.load() }
            when {
                filteredYt != null && filteredYt.isNotEmpty() -> {
                    Text(
                        "YOUR YOUTUBE PLAYLISTS",
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                    )
                    if (horizontalMode) {
                        // Laya/Echo horizontal mode: scrolling square cards, same
                        // shape as the local-playlists row below — not vertical rows.
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 16.dp)
                        ) {
                            items(filteredYt, key = { "hyt-" + it.browseId + it.title }) { row ->
                                HorizontalYtPlaylistCard(
                                    title = row.title,
                                    subtitle = row.subtitle,
                                    thumbnailUrl = row.thumbnailUrl,
                                    onClick = { onOpenYtPlaylist(row.browseId, row.title) }
                                )
                            }
                        }
                    } else {
                        filteredYt.forEach { row ->
                            YtPlaylistRowItem(
                                title = row.title,
                                subtitle = row.subtitle,
                                thumbnailUrl = row.thumbnailUrl,
                                onClick = { onOpenYtPlaylist(row.browseId, row.title) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                // Empty and still-loading used to look identical — the section
                // simply vanished, so "no playlists" could not be told apart
                // from "not signed in".
                filteredYt != null -> Text(
                    "No playlists in this account yet",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
                loadFailed && loaded == null -> Text(
                    "You're offline — your playlists will load when you're back online. Pull down to retry.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
                else -> Text(
                    "Loading your playlists…",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
            }
            // Liked albums + artist subscriptions ride the same account sync
            // (AccountLibrary reads all three lists). Shown only when the
            // synced list actually has rows: an account without either reads
            // as a feature that vanished, same failure the empty-playlists
            // text above already guards against.
            val likedAlbums by AccountLibrary.likedAlbums.collectAsState()
            val subscriptions by AccountLibrary.subscriptions.collectAsState()
            if (!likedAlbums.isNullOrEmpty()) {
                Text(
                    "LIKED ALBUMS",
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                )
                if (horizontalMode) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 16.dp)
                    ) {
                        items(likedAlbums!!.take(50), key = { "hal-" + it.browseId + it.title }) { row ->
                            HorizontalYtPlaylistCard(
                                title = row.title,
                                subtitle = row.subtitle,
                                thumbnailUrl = row.thumbnailUrl,
                                onClick = { onOpenYtPlaylist(row.browseId, row.title) }
                            )
                        }
                    }
                } else {
                    likedAlbums!!.take(50).forEach { row ->
                        YtPlaylistRowItem(
                            title = row.title,
                            subtitle = row.subtitle,
                            thumbnailUrl = row.thumbnailUrl,
                            onClick = { onOpenYtPlaylist(row.browseId, row.title) }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            if (!subscriptions.isNullOrEmpty()) {
                Text(
                    "SUBSCRIPTIONS",
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                )
                if (horizontalMode) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 16.dp)
                    ) {
                        items(subscriptions!!.take(50), key = { "hsub-" + it.browseId + it.title }) { row ->
                            HorizontalYtPlaylistCard(
                                title = row.title,
                                subtitle = row.subtitle,
                                thumbnailUrl = row.thumbnailUrl,
                                onClick = { onOpenArtist(row.browseId, row.title) }
                            )
                        }
                    }
                } else {
                    subscriptions!!.take(50).forEach { row ->
                        YtPlaylistRowItem(
                            title = row.title,
                            subtitle = row.subtitle,
                            thumbnailUrl = row.thumbnailUrl,
                            onClick = { onOpenArtist(row.browseId, row.title) }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        if (horizontalMode && visiblePlaylists.isNotEmpty()) {
            // Horizontal mode (Laya): your playlists as a scrolling card row.
            Text(
                "YOUR PLAYLISTS",
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 16.dp)
            ) {
                items(visiblePlaylists, key = { "hpl-" + it.playlist.id }) { entry ->
                    HorizontalPlaylistCard(
                        entry = entry,
                        onClick = { onOpenPlaylist(entry.playlist.id) }
                    )
                }
            }
        } else if (visiblePlaylists.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Button(onClick = { showAddDialog = true }) {
                    Text("Create your first playlist")
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Skip system playlists (e.g. Downloaded) — they are already
                // shown as fixed entries above, so listing them again here
                // would duplicate them.
                visiblePlaylists.forEachIndexed { index, playlist ->
                    PlaylistCard(
                        playlist = playlist,
                        accent = tileAccents[index % tileAccents.size],
                        isPinned = pinned.any { it.playlistId == playlist.playlist.id },
                        onClick = { onOpenPlaylist(playlist.playlist.id) },
                        menu = { dismiss ->
                            PlaylistOptionsWindow(
                                entry = playlist,
                                pinnedNow = pinned.any { it.playlistId == playlist.playlist.id },
                                vm = vm,
                                playerVm = playerVm,
                                onDismiss = dismiss,
                                onRename = { renameFor = playlist },
                                onDelete = { deleteFor = playlist }
                            )
                        }
                    )
                }
            }
        }

        // Horizontal mode (Laya): action tiles pinned at the bottom of the
        // tab — create empty, or import a Spotify playlist by link. They
        // stay last even after creating: the user's playlists sit above.
        if (horizontalMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LayaActionTile(
                    icon = Icons.Filled.Add,
                    title = "New playlist",
                    subtitle = "Saved on this device",
                    modifier = Modifier.weight(1f),
                    onClick = { showAddDialog = true }
                )
                LayaActionTile(
                    icon = Icons.Filled.MusicNote,
                    title = "Import Spotify",
                    subtitle = "From a playlist link",
                    modifier = Modifier.weight(1f),
                    onClick = { showSpotifyImport = true }
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }


        if (hiddenCount > 0) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                "$hiddenCount hidden — restore in Settings → Playlists",
                fontSize = 11.sp,
                color = TextGrey(),
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
    }

    if (showSpotifyImport) {
        var spotifyUrl by remember { mutableStateOf("") }
        ChunkyWindow(
            title = "Import Spotify",
            onDismissRequest = { showSpotifyImport = false }
        ) {
            Text(
                "Paste a Spotify playlist link. Songs are matched on YouTube Music and saved as a local playlist.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = spotifyUrl,
                onValueChange = { spotifyUrl = it },
                label = { Text("Spotify playlist URL") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChunkyAction(
                label = "Import",
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                onClick = {
                    val url = spotifyUrl.trim()
                    if (url.isNotBlank()) {
                        scope.launch {
                            busy = true
                            val count = runCatching {
                                vm.importSpotifyPlaylist("Spotify playlist", url)
                            }.getOrDefault(0)
                            busy = false
                            showSpotifyImport = false
                            Toast.makeText(
                                context,
                                if (count == 0) "No songs matched — check the link" else "Imported $count songs",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showAddDialog) {
        AddPlaylistWindow(
            busy = busy,
            onCreate = { name ->
                vm.create(name)
                showAddDialog = false
            },
            onImportUrl = { url, name ->
                scope.launch {
                    busy = true
                    val msg = importPlaylistUrl(repo, vm, url, name)
                    busy = false
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    showAddDialog = false
                }
            },
            onImportCsv = { name, text ->
                scope.launch {
                    busy = true
                    val count = vm.importCsv(name.ifBlank { "Imported songs" }, text)
                    busy = false
                    Toast.makeText(
                        context,
                        if (count == 0) "No songs matched" else "Imported $count songs",
                        Toast.LENGTH_SHORT
                    ).show()
                    showAddDialog = false
                }
            },
            onImportSpotify = { url, name ->
                scope.launch {
                    busy = true
                    val count = vm.importSpotifyPlaylist(name.ifBlank { "Imported songs" }, url)
                    busy = false
                    Toast.makeText(
                        context,
                        if (count == 0) "Couldn't import that Spotify playlist" else "Imported $count songs",
                        Toast.LENGTH_SHORT
                    ).show()
                    showAddDialog = false
                }
            },
            onImportList = { name, text ->
                scope.launch {
                    busy = true
                    val count = vm.importTracklist(name.ifBlank { "Imported songs" }, text.lines())
                    busy = false
                    Toast.makeText(
                        context,
                        if (count == 0) "No songs matched" else "Imported $count songs",
                        Toast.LENGTH_SHORT
                    ).show()
                    showAddDialog = false
                }
            },
            onDismiss = { if (!busy) showAddDialog = false }
        )
    }

    renameFor?.let { target ->
        RenamePlaylistDialog(
            current = target.playlist.name,
            onRename = { newName ->
                vm.rename(target.playlist.id, newName)
                renameFor = null
            },
            onDismiss = { renameFor = null }
        )
    }

    deleteFor?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("Delete playlist?") },
            text = {
                Text(
                    "\"${target.playlist.name}\" and its ${target.songCount} tracks will be " +
                        "removed. The songs themselves stay in your library."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(target.playlist.id)
                    deleteFor = null
                    toast(context, "Playlist deleted")
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteFor = null }) { Text("Cancel") }
            }
        )
    }
}

/** One row in a playlist's options window. */
@Composable
private fun PlaylistMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val color = if (danger) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, fontSize = 15.sp, color = color)
    }
}

/** 3dp black rule between groups inside a playlist's options window. */
@Composable
private fun PlaylistMenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(3.dp)
            .background(BorderBlack)
    )
}

private fun toast(context: android.content.Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

/**
 * Shares the playlist as plain text: a name and a numbered track list.
 *
 * Deliberately not a link. A Jukebox playlist is a local database row, so there is no
 * URL to send — inventing one that only works on this device would be a broken link
 * dressed as a share. Text is what the receiving person can act on.
 */
private fun sharePlaylist(
    context: android.content.Context,
    name: String,
    songs: List<SearchResult>
) {
    if (songs.isEmpty()) {
        toast(context, "This playlist is empty")
        return
    }
    val body = buildString {
        append(name).append('\n').append('\n')
        songs.forEachIndexed { index, song ->
            append(index + 1).append(". ")
            if (song.artist.isNotBlank()) append(song.artist).append(" - ")
            append(song.title).append('\n')
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, name)
        putExtra(Intent.EXTRA_TEXT, body.trim())
    }
    context.startActivity(Intent.createChooser(intent, "Share playlist"))
}

@Composable
private fun RenamePlaylistDialog(
    current: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onRename(name.trim()) else onDismiss() }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

internal const val CHOSIC_URL = "https://www.chosic.com/spotify-playlist-exporter/"
internal const val TUNEMYMUSIC_URL = "https://www.tunemymusic.com/transfer/spotify-to-file"

/**
 * Numbered steps with an optional tappable site link underneath. One helper
 * because the same steps render in the Add window and onboarding.
 */
@Composable
internal fun HelpText(text: String, linkUrl: String? = null) {
    val context = LocalContext.current
    Text(
        text,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    )
    if (linkUrl != null) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            linkUrl,
            fontSize = 12.sp,
            // primary, not secondary: secondary is MintTeal on every palette and the URL
            // disappeared into the teal card backgrounds on the onboarding import cards.
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(linkUrl))
                )
            }
        )
    }
}

/**
 * Shared YouTube-URL import: extract the list ID, resolve anonymously (raw ID
 * first, VL-prefixed fallback), save under the given or playlist title.
 * Returns the toast message. Used by the Playlists dialog and onboarding.
 */
internal suspend fun importPlaylistUrl(
    repo: SearchRepository,
    vm: PlaylistsViewModel,
    url: String,
    name: String
): String {
    val id = Regex("[?&]list=([a-zA-Z0-9_-]+)").find(url)?.groupValues?.get(1)
    val page = if (id == null) {
        DetailPage("")
    } else {
        val first = repo.getDetail(id)
        if (first.tracks.isNotEmpty()) first
        else repo.getDetail(if (id.startsWith("VL")) id else "VL$id")
    }
    if (page.tracks.isEmpty()) return "Couldn't import that playlist"
    vm.createWithSongs(
        name.ifBlank { page.title.ifBlank { "Imported playlist" } },
        page.tracks
    )
    return "Imported ${page.tracks.size} songs"
}

/**
 * One row in the playlist list. Tapping it is the only affordance.
 *
 * There is deliberately no play button on the card. Two buttons on a row invites the
 * question "which one do I press", and a play button next to the name reads as "play this
 * one song" when it means "open this list". Opening the playlist and pressing Play there
 * is one unambiguous path, and the detail screen already has a Play button.
 */
/** One YouTube playlist from the account library: cover, title, song count. */
@Composable
private fun YtPlaylistRowItem(
    title: String,
    subtitle: String,
    thumbnailUrl: String,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Fixed entry for the signed-in account's YouTube likes. Same card anatomy as [LocalEntryCard]. */
@Composable
private fun LikedEntryCard(onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                // "YouTube liked songs", not "Liked songs": a local playlist the user named
                // "Liked songs" sits in the same list, and two identically named
                // entries read as one duplicated item.
                Text(
                    "YouTube liked songs",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Liked on your YouTube account",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Fixed entry for songs stored on the device. Label matches EchoMusic's "Local". */
@Composable
private fun LocalEntryCard(onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.QueueMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Local",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Songs on this device",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Fixed entry for the Downloaded playlist. Same card anatomy as [LocalEntryCard]. */
@Composable
private fun DownloadedEntryCard(onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Downloaded",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Downloads on this device",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Fixed entry for the cached-songs folder. Same card anatomy as [DownloadedEntryCard]. */
@Composable
private fun CachedEntryCard(onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Cached songs",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Streamed songs kept on this device",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Laya-style My Top 50 entry. Same card anatomy as [CachedEntryCard]. */
@Composable
private fun Top50EntryCard(onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "My Top 50",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Your most-played songs",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Laya-style entry row (horizontal layout) in Jukebox dress: chunky card chrome, glass when glass is on. */
@Composable
private fun LayaEntryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                maxLines = 1
            )
        }
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.size(22.dp)
        )
    }
    }
}

/** Laya-style action tile (horizontal layout): big glyph over its caption, Jukebox chunky/glass paint. */
@Composable
private fun LayaActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Box(modifier = modifier) {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(14.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(44.dp)
                )
            }
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}

/** Square playlist card for the horizontal layout's scrolling row. */
@Composable
private fun HorizontalPlaylistCard(
    entry: jukebox.music.data.db.dao.PlaylistWithCount,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Column(
        modifier = Modifier
            .width(150.dp)
            .clickable(onClick = onClick)
    ) {
        Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            // First-song cover (coverThumbnailUrl), like the classic card's:
            // the entity's own thumbnailUrl column is never written.
            val thumb = entry.coverThumbnailUrl ?: entry.playlist.thumbnailUrl
            if (!thumb.isNullOrBlank()) {
                coil3.compose.SubcomposeAsyncImage(
                    model = thumb,
                    contentDescription = entry.playlist.name,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        Text(
                            entry.playlist.name.firstOrNull()?.uppercase() ?: "?",
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    error = {
                        Text(
                            entry.playlist.name.firstOrNull()?.uppercase() ?: "?",
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                )
            } else {
                Text(
                    entry.playlist.name.firstOrNull()?.uppercase() ?: "?",
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            entry.playlist.name,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            "${entry.songCount} songs",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            maxLines = 1
        )
    }
}

/**
 * Horizontal-mode (Laya/Echo) card for a YouTube account playlist / liked
 * album / subscription: the same square-cover anatomy as [HorizontalPlaylistCard]
 * (which could not be reused — it takes a local [PlaylistWithCount]), fed from
 * browse rows instead.
 */
@Composable
private fun HorizontalYtPlaylistCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Column(
        modifier = Modifier
            .width(150.dp)
            .clickable(onClick = onClick)
    ) {
        Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnailUrl.isNotBlank()) {
                coil3.compose.SubcomposeAsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        Text(
                            title.firstOrNull()?.uppercase() ?: "?",
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    error = {
                        Text(
                            title.firstOrNull()?.uppercase() ?: "?",
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                )
            } else {
                Text(
                    title.firstOrNull()?.uppercase() ?: "?",
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            title,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                maxLines = 1
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PlaylistCard(
    playlist: PlaylistWithCount,
    accent: Color,
    isPinned: Boolean,
    onClick: () -> Unit,
    menu: @Composable (onDismiss: () -> Unit) -> Unit
) {
    val glassOn = glassEnabled()
    // The window flag lives with the card, not on the screen. Hoisting it up to
    // PlaylistsScreen — as it was — meant the flag changed but the window never
    // appeared, while the identical pattern inside a list row worked. Keeping the
    // state and the window in the same composition as the gesture is what the
    // working local-song rows do, so this follows them exactly.
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val openMenu = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        menuOpen = true
    }
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                // Long-press opens the same menu the 3-dot does, the Echo gesture: a
                // long list of playlists is faster to manage in place than to open each
                // one and use the menu on its detail screen.
                .combinedClickable(onClick = onClick, onLongClick = openMenu)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The first song's artwork, supplied by the query's subquery. The playlist
            // row's own thumbnailUrl column is never written by any call site, so
            // reading it here always yielded null and every card showed the lettered
            // accent tile. Accent tile now means only "this playlist has no songs".
            val thumbnail = playlist.coverThumbnailUrl
            if (!thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    // Crop, so a non-square cover fills the square rather than
                    // being letterboxed. Without this the same song looked right in
                    // search and wrong here.
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .width(52.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(20.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(accent)
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(14.dp)
                                .padding(end = 4.dp)
                        )
                    }
                    Text(
                        playlist.playlist.name,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    "${playlist.songCount} tracks",
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = TextGrey()
                )
            }

            // The 3-dot is the visible affordance; long-press is the shortcut. Kept
            // small and borderless so the card still reads as a row, not a toolbar.
            //
            // Both open the same window (below), not a DropdownMenu: a focusable
            // popup opened while the long-press finger is still down gets its
            // dismiss from the following ACTION_UP, so the menu flashed and closed
            // — which read as "long-press does nothing". A Dialog survives that.
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "Playlist options",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (glassEnabled()) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp)) else Modifier)
                    .clickable(onClick = openMenu)
                    .padding(8.dp)
            )
        }
    }
    if (menuOpen) {
        menu { menuOpen = false }
    }
}

/**
 * The options window for one playlist card.
 *
 * Built here rather than inline in [PlaylistsScreen] so the card can host it:
 * the open flag and the window then live in the same place as the long-press
 * that raises them, which is how the local-song hold menu is wired.
 */
@Composable
private fun PlaylistOptionsWindow(
    entry: PlaylistWithCount,
    pinnedNow: Boolean,
    vm: PlaylistsViewModel,
    playerVm: PlayerViewModel,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = entry.playlist.id
    val title = entry.playlist.name
    // Every action that needs the songs reads them once, here, instead of
    // each item fetching its own copy.
    val withSongs: (suspend (List<SearchResult>) -> Unit) -> Unit = { block ->
        onDismiss()
        scope.launch { block(vm.songsOf(id)) }
    }
    ChunkyWindow(
        title = title,
        onDismissRequest = onDismiss,
        scrollContent = true
    ) {
        PlaylistMenuItem("Play next", Icons.Filled.PlaylistPlay) {
            withSongs { songs ->
                if (songs.isEmpty()) toast(context, "This playlist is empty")
                else playerVm.playNext(songs)
            }
        }
        PlaylistMenuItem("Add to queue", Icons.Filled.QueueMusic) {
            withSongs { songs ->
                if (songs.isEmpty()) toast(context, "This playlist is empty")
                else playerVm.addToQueue(songs)
            }
        }
        PlaylistMenuDivider()
        PlaylistMenuItem(
            if (pinnedNow) "Unpin from speed dial" else "Pin to speed dial",
            Icons.Filled.PushPin
        ) {
            onDismiss()
            if (pinnedNow) vm.unpinFromSpeedDial(id) else vm.pinToSpeedDial(id)
        }
        PlaylistMenuItem("Rename", Icons.Filled.Edit) {
            onDismiss()
            onRename()
        }
        // Hide, not delete: the destructive option is below, and a long-press
        // that silently removed a playlist would be the worst possible reading
        // of "get this out of my list".
        PlaylistMenuItem("Hide from Playlists", Icons.Filled.VisibilityOff) {
            onDismiss()
            vm.setHidden(id, true)
            toast(context, "Hidden — restore it in Settings → Library")
        }
        PlaylistMenuDivider()
        if (entry.songCount > 0) {
            PlaylistMenuItem("Download all", Icons.Filled.Download) {
                withSongs { songs ->
                    val queued = JukeboxDownloads.enqueueAll(songs)
                    toast(
                        context,
                        if (queued == 0) "Already downloaded"
                        else "Downloading $queued songs"
                    )
                }
            }
            PlaylistMenuItem("Save all as MP3", Icons.Filled.MusicNote) {
                withSongs { songs ->
                    AudioExport.exportPlaylist(
                        context, songs, AudioExport.Format.MP3
                    ) { msg -> toast(context, msg) }
                }
            }
            PlaylistMenuItem("Save all as m4a", Icons.Filled.AudioFile) {
                withSongs { songs ->
                    AudioExport.exportPlaylist(
                        context, songs, AudioExport.Format.M4A
                    ) { msg -> toast(context, msg) }
                }
            }
        }
        PlaylistMenuItem("Share", Icons.Filled.Share) {
            withSongs { songs -> sharePlaylist(context, title, songs) }
        }
        PlaylistMenuItem("Delete playlist", Icons.Filled.Delete, danger = true) {
            onDismiss()
            onDelete()
        }
    }
}

/**
 * "New playlist" header button.
 *
 * Same offset-shadow / 3px border / 16dp corner anatomy as [DownloadsIconButton], so the
 * header reads as one row of controls rather than two competing styles.
 */
@Composable
private fun NewPlaylistButton(onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .size(BUTTON_SIZE)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Box(
            modifier = Modifier
                .size(BUTTON_SIZE)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(SunnyYellow))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "New playlist",
                tint = if (glassOn) glassOnColor() else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/**
 * One window for create + all four import sources. Previously a + button and
 * an import button opened two windows; a playlist starts either empty or from
 * somewhere, so one window with a source row covers both. Sources: a YouTube
 * link, a CSV file (Jukebox's own export, Spotify via Chosic, anything via
 * TuneMyMusic), or a pasted song list. No accounts anywhere.
 */
private enum class AddSource { NEW, NEBULA, YOUTUBE, SPOTIFY, OTHERS }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPlaylistWindow(
    busy: Boolean,
    onCreate: (name: String) -> Unit,
    onImportUrl: (url: String, name: String) -> Unit,
    onImportCsv: (name: String, text: String) -> Unit,
    onImportSpotify: (url: String, name: String) -> Unit = { _, _ -> },
    onImportList: (name: String, text: String) -> Unit,
    onDismiss: () -> Unit
) {
    var source by remember { mutableStateOf(AddSource.NEW) }
    var name by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // One picker for every file source — Jukebox, Spotify and Others all import
    // CSV. Content routes by source at pick time.
    val pickCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.readText().orEmpty()
            withContext(Dispatchers.Main) { onImportCsv(name, text) }
        }
    }
    ChunkyWindow(
        title = "Add playlist",
        onDismissRequest = onDismiss
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeFilterChip(label = "New", selected = source == AddSource.NEW, onClick = { source = AddSource.NEW })
            HomeFilterChip(label = "Jukebox", selected = source == AddSource.NEBULA, onClick = { source = AddSource.NEBULA })
            HomeFilterChip(label = "YouTube", selected = source == AddSource.YOUTUBE, onClick = { source = AddSource.YOUTUBE })
            HomeFilterChip(label = "Spotify", selected = source == AddSource.SPOTIFY, onClick = { source = AddSource.SPOTIFY })
            HomeFilterChip(label = "Others", selected = source == AddSource.OTHERS, onClick = { source = AddSource.OTHERS })
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            label = { Text("Name (optional)") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        when (source) {
            AddSource.NEW -> {
                HelpText("An empty playlist, ready to fill from any song menu.")
                Spacer(modifier = Modifier.height(12.dp))
                ChunkyAction(
                    label = "Create",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (name.isNotBlank() && !busy) onCreate(name) }
                )
            }
            AddSource.NEBULA -> {
                HelpText(
                    "On any playlist → 3-dots → Export CSV, then pick the file " +
                        "here. Exact restore, no re-matching."
                )
                Spacer(modifier = Modifier.height(12.dp))
                ChunkyAction(
                    label = if (busy) "Importing..." else "Pick file",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (!busy) pickCsv.launch(arrayOf("text/csv", "text/*")) }
                )
            }
            AddSource.YOUTUBE -> {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    label = { Text("YouTube playlist link") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                HelpText(
                    "1. Open the playlist in YouTube / YouTube Music\n" +
                        "2. Share → Copy link → paste it here\n" +
                        "3. Public playlists only, no sign-in needed"
                )
                Spacer(modifier = Modifier.height(12.dp))
                ChunkyAction(
                    label = if (busy) "Importing..." else "Import",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (input.isNotBlank() && !busy) onImportUrl(input, name) }
                )
            }
            AddSource.SPOTIFY -> {
                HelpText(
                    "Paste a Spotify playlist link to import it directly (no login), " +
                        "or export CSV at the site below and pick the file",
                    CHOSIC_URL
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    label = { Text("Spotify playlist link") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChunkyAction(
                    label = if (busy) "Importing..." else "Import link",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (input.isNotBlank() && !busy) onImportSpotify(input, name) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChunkyAction(
                    label = if (busy) "Importing..." else "Pick file",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (!busy) pickCsv.launch(arrayOf("text/csv", "text/*")) }
                )
            }
            AddSource.OTHERS -> {
                HelpText(
                    "1. In your app, copy the playlist link\n" +
                        "2. Paste it at the transfer site and download the CSV\n" +
                        "3. Pick the file here — or paste " +
                        "one Artist - Title per line below",
                    TUNEMYMUSIC_URL
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChunkyAction(
                    label = if (busy) "Importing..." else "Pick file",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (!busy) pickCsv.launch(arrayOf("text/csv", "text/*")) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    minLines = 3,
                    label = { Text("One Artist - Title per line") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                ChunkyAction(
                    label = if (busy) "Importing..." else "Import list",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = { if (input.isNotBlank() && !busy) onImportList(name, input) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        ChunkyAction(
            label = "Cancel",
            color = MaterialTheme.colorScheme.surface,
            onClick = onDismiss
        )
    }
}
/**
 * Header button into the download queue. It lives at the top-right of the
 * Downloaded songs screen (next to its overflow), not on the Playlists banner.
 *
 * Built from the same primitives as [PlaylistCard] — offset shadow, 3px
 * [BorderBlack] border, 16dp corners — so it cannot drift from the VoxMusic look.
 * Deliberately NOT a full-width row: downloads are a queue with its own screen,
 * not a playlist, and a card-sized entry made it read as one.
 *
 * The badge counts downloads still in flight and is not composed at all when that
 * count is zero, rather than being drawn transparent.
 */
@Composable
fun DownloadsIconButton(activeCount: Int, onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .size(BUTTON_SIZE)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Box(
            modifier = Modifier
                .size(BUTTON_SIZE)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MintTeal))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Download,
                contentDescription = "Downloads",
                tint = if (glassOn) glassOnColor() else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )

            if (activeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-6).dp)
                        .clip(RoundedCornerShape(50.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(NeonPink))
                        .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(50.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        "$activeCount",
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = if (glassOn) glassOnColor() else BorderBlack
                    )
                }
            }
        }
    }
}

private val BUTTON_SIZE = 52.dp

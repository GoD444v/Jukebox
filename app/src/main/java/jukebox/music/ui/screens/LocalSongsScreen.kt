package jukebox.music.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.HiddenLocalSongs
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.LocalMusicRepository
import jukebox.music.data.LocalSongScanSummary
import jukebox.music.data.db.entities.LocalSong
import jukebox.music.ui.components.ChunkyWindow
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.SunnyYellow
import jukebox.music.viewmodel.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.media3.common.Player

private const val SORT_KEY = "local_sort_type"
private const val SORT_DESC_KEY = "local_sort_desc"

// The queue-scope key for this list. Local songs get their own, so a shuffle switched on
// here never follows you into a streaming playlist (or back).
private const val LocalScope = "local"

/**
 * Songs stored on this device, reachable from Playlists → Local.
 *
 * Deliberately screen-local state over a ViewModel: this is a list plus a search box, and
 * OnboardingScreen already reaches for a `remember { SearchRepository() }` the same way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalSongsScreen(
    playerVm: PlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val repo = remember { LocalMusicRepository() }

    // The whole scan result, held in memory. Search filters THIS list instead of
    // asking Room again: a query per keystroke is why typing in a large library
    // felt slow, and the data is already here after the scan.
    var library by remember { mutableStateOf<List<LocalSong>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<LocalSongScanSummary?>(null) }

    // Sort + scan filters, persisted so the choices survive a restart — same prefs file
    // the rest of the player uses.
    val prefs = remember { context.getSharedPreferences("jukebox", Context.MODE_PRIVATE) }
    var sortType by remember {
        mutableStateOf(
            LocalSongSortType.valueOf(
                prefs.getString(SORT_KEY, LocalSongSortType.NAME.name)
                    ?: LocalSongSortType.NAME.name
            )
        )
    }
    var sortDescending by remember { mutableStateOf(prefs.getBoolean(SORT_DESC_KEY, false)) }
    // Sort + direction live in the header's 3-dot menu now, so the search bar has the whole
    // row to itself. Hoisted out of the row it used to live in, which is being deleted.
    var sortMenuOpen by remember { mutableStateOf(false) }

    // Songs / Albums / Artists / Folders. Null means the tile landing is showing;
    // every open starts there. Albums and artists are derived from the columns
    // local_songs already carries, so this costs no new table.
    var browseMode by remember { mutableStateOf<LocalBrowseMode?>(null) }
    // Which album or artist is open, or null when showing the group list itself.
    var openGroup by remember { mutableStateOf<String?>(null) }
    // One snapshot of the mode for this pass of the composition — the delegated
    // var cannot smart-cast, and every layer below branches on it.
    val mode = browseMode

    // Vox's per-song actions, reached from the long-press (hold) menu — the
    // rows stay dot-free. Share and Set as Ringtone fire straight from the
    // menu; Edit Tags, Information and Delete open screen-level windows, so
    // they survive list recycling and only one can be open at a time.
    var editSong by remember { mutableStateOf<LocalSong?>(null) }
    var infoSong by remember { mutableStateOf<LocalSong?>(null) }
    var songToDelete by remember { mutableStateOf<LocalSong?>(null) }

    suspend fun removeDeletedSong(song: LocalSong) {
        repo.deleteSongRow(context, song.filePath)
        // Take the deleted file out of the queue too, highest index first so
        // each removal leaves the lower indices valid. removeFromQueue
        // repairs history and stops playback if the queue empties.
        val videoId = "local:" + song.filePath
        playerVm.queueList
            .mapIndexedNotNull { i, item -> i.takeIf { item.videoId == videoId } }
            .sortedDescending()
            .forEach { playerVm.removeFromQueue(it) }
        library = library.filterNot { it.filePath == song.filePath }
    }

    fun finishDelete(song: LocalSong, ok: Boolean) {
        if (ok) {
            scope.launch {
                removeDeletedSong(song)
                Toast.makeText(context, "Song deleted successfully", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(
                context, "Failed to delete song (or cancelled)", Toast.LENGTH_SHORT
            ).show()
        }
        songToDelete = null
    }

    // Android 11+ requires the system confirm dialog (createDeleteRequest)
    // before another app's media file can be deleted; the result lands here.
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val song = songToDelete
        if (song != null) {
            finishDelete(song, result.resultCode == Activity.RESULT_OK)
        }
    }

    fun requestDelete(song: LocalSong) {
        songToDelete = song
        val uri = Uri.parse(song.filePath)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val launched = runCatching {
                val sender = MediaStore.createDeleteRequest(
                    context.contentResolver, listOf(uri)
                ).intentSender
                deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                true
            }.getOrDefault(false)
            if (!launched) {
                // No system dialog available: fall back to a direct delete.
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching { context.contentResolver.delete(uri, null, null) > 0 }
                            .getOrDefault(false)
                    }
                    finishDelete(song, ok)
                }
            }
        } else {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.delete(uri, null, null) > 0 }
                        .getOrDefault(false)
                }
                finishDelete(song, ok)
            }
        }
    }

    fun saveEditedTags(edited: LocalSong) {
        scope.launch {
            val mediaUpdated = repo.updateSongTags(context, edited)
            library = library.map { if (it.filePath == edited.filePath) edited else it }
            editSong = null
            Toast.makeText(
                context,
                if (mediaUpdated) "\"${edited.title}\" tags saved"
                else "\"${edited.title}\" saved in Jukebox",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Excluded songs are filtered out of every view below. Reading the store's
    // Compose state is what makes Hide land on screen immediately, without a rescan.
    val hiddenSongs = HiddenLocalSongs.songs
    val songs = remember(library, query, hiddenSongs) {
        val visible =
            if (hiddenSongs.isEmpty()) library else HiddenLocalSongs.filter(library)
        if (query.isBlank()) visible else filterLocalSongs(visible, query)
    }

    fun persistFilters() {
        prefs.edit()
            .putString(SORT_KEY, sortType.name)
            .putBoolean(SORT_DESC_KEY, sortDescending)
            .apply()
    }

    // The permission decides whether MediaStore returns anything at all, and a denied
    // permission looks exactly like "no music on the phone". Track it so the empty state
    // can say which one it is instead of guessing.
    fun neededPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, neededPermission()) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // Nothing ever called scanLocalMusic(), so the table was permanently empty and this
    // screen would have opened blank forever. Errors are surfaced instead of swallowed —
    // a SecurityException here used to render as "no songs on this device".
    suspend fun scan() {
        scanning = true
        error = null
        runCatching {
            repo.scanLocalMusic(
                context,
                jukebox.music.data.LocalSongScanConfig(
                    filterNonMusic = jukebox.music.data.AppSettings.filterNonMusicAudio.value,
                    excludedFolders = jukebox.music.data.AppSettings.excludedLocalFolderSet
                )
            )
        }
            .onSuccess { summary = it }
            .onFailure { error = it.message ?: it.javaClass.simpleName }
        scanning = false
        // includeHidden: the exclusion list is applied in composition, so that
        // hiding a song removes it from the list right away instead of at the
        // next scan. A rescan must not silently drop the hidden rows either.
        library = runCatching { repo.all(context, includeHidden = true) }.getOrDefault(emptyList())
    }

    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        granted = ok
        if (ok) scope.launch { scan() }
    }

    LaunchedEffect(Unit) {
        if (!granted) return@LaunchedEffect
        // Load what is on disk right away; a rescan is the slow path and only
        // runs when the table is empty (pull-to-refresh forces one later).
        if (repo.count(context) == 0) {
            scan()
        } else {
            library = runCatching { repo.all(context, includeHidden = true) }
                .getOrDefault(emptyList())
        }
    }

    // Back peels one layer at a time: the open group first, then the mode back to
    // the tiles (and the search with it — the landing is always the full library),
    // then leaves the screen. The header arrow and every in-screen arrow share
    // this one path, so the button and the gesture never behave differently.
    fun peelBack() {
        when {
            openGroup != null -> openGroup = null
            browseMode != null -> {
                browseMode = null
                openGroup = null
                query = ""
            }
            else -> onBack()
        }
    }

    BackHandler { peelBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { peelBack() }) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                "Local",
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                "${songs.size} SONGS",
                fontWeight = FontWeight.Black,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(8.dp))
            // Deliberately the same overflow as a playlist's header: the same chunky 3-dot
            // and the same menu, so Sort lives in the same place on every list. The search
            // field had been sharing its row with the sort pill and the direction toggle,
            // neither of which it has anything to do with. Hidden on the tile landing:
            // there is no list there for it to order.
            if (mode != null) Box {
                ChunkyIconButton(
                    icon = Icons.Filled.MoreVert,
                    description = "More options",
                    tint = MaterialTheme.colorScheme.surface,
                    size = 48.dp,
                    onClick = { sortMenuOpen = true }
                )
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                    // Pinned to `surface`, as on the playlist screen. A bare DropdownMenu
                    // takes Material's `surfaceContainer`, which no Vox palette defines,
                    // so the panel resolved to a colour nobody chose while the item text used
                    // the palette's `onSurface` — near-black on a dark panel, unreadable.
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        "Sort by",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    LocalSongSortType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = {
                                Text(type.label, color = MaterialTheme.colorScheme.onSurface)
                            },
                            leadingIcon = {
                                Icon(
                                    if (sortType == type) Icons.Filled.RadioButtonChecked
                                    else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                sortType = type
                                sortMenuOpen = false
                                persistFilters()
                            }
                        )
                    }
                    // Direction stays open when flipped, as on the playlist screen: it is a
                    // mode you can keep adjusting, not a choice you are done with. Leaving it
                    // open is also the only way to see the result against the list behind it.
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (sortDescending) "Descending" else "Ascending",
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (sortDescending) Icons.Filled.ArrowDownward
                                else Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            sortDescending = !sortDescending
                            persistFilters()
                        }
                    )
                }
            }
        }

        // Inside a mode: just the search bar. No extra arrow crowds the list —
        // the gesture and the header arrow are the way back to the tiles, and
        // they both peel one layer at a time. On the landing the search hides;
        // the tiles ARE the chooser.
        if (mode != null) {
            // A touch of air between the header and the input — at the user's ask
            // they sat flush, which read as one cluttered block.
            Spacer(modifier = Modifier.height(12.dp))

            LocalSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search ${mode.label.lowercase()}",
                keyboard = keyboard
            )

            // Halved at the user's ask (was 20 + 12): 10 + 6 still clears the
            // 4dp extrusion shadow under the search bar.
            Spacer(modifier = Modifier.height(10.dp))
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Sorted once and shared: the play-all row and the list below must never
        // disagree about order, or tapping index N plays a different track.
        val ordered = remember(songs, sortType, sortDescending) {
            sortLocalSongs(songs, sortType, sortDescending)
        }

        // Play all / Shuffle / Repeat — the same three controls the playlist, liked and
        // browse screens carry, so local is not the one list you cannot shuffle. `ordered`
        // (the searched + sorted list) is what plays, not the whole library, matching what
        // tapping a row does.
        //
        // Only in SONGS view: Albums and Artists are grouped headers, not a track list, so
        // "play all" there has no queue to build from.
        if (ordered.isNotEmpty() && mode == LocalBrowseMode.SONGS) {
            val repeatMode = playerVm.repeatFor(LocalScope)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VoxPlayAllButton(onClick = { playerVm.playLocalSongs(ordered, 0, LocalScope) })
                ChunkyIconButton(
                    icon = Icons.Filled.Shuffle,
                    description = "Shuffle local songs",
                    tint = if (playerVm.shuffleFor(LocalScope)) SunnyYellow else MaterialTheme.colorScheme.surface,
                    size = 44.dp,
                    onClick = { playerVm.shufflePlayLocalSongs(ordered, LocalScope) }
                )
                ChunkyIconButton(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    description = if (repeatMode != Player.REPEAT_MODE_OFF) "Repeat on" else "Repeat off",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) SunnyYellow else MaterialTheme.colorScheme.surface,
                    size = 44.dp,
                    onClick = { playerVm.toggleRepeat(LocalScope) }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Scan summary, EchoMusic's "Last scan: N songs found, M removed". Shown only after a
        // scan has actually run, so it never claims a scan that did not happen.
        summary?.let {
            Text(
                "Last scan: ${it.scannedSongs} songs found, ${it.removedSongs} removed",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Pull down to rescan — same PullToRefreshBox HomeScreen uses, so no
        // Rescan button crowding the control row. Wraps everything so even the
        // empty state can refresh.
        PullToRefreshBox(
            isRefreshing = scanning,
            onRefresh = { scope.launch { scan() } },
            modifier = Modifier.fillMaxSize()
        ) {
        when {
            scanning -> LocalMessage("Scanning your device...")
            !granted -> LocalMessage(
                "Storage permission needed",
                detail = "Jukebox cannot see your music until you allow it.",
                action = "Allow" to { askPermission.launch(neededPermission()) }
            )
            error != null -> LocalMessage(
                "Scan failed: $error",
                action = "Try again" to { scope.launch { scan() } }
            )
            songs.isEmpty() && query.isNotBlank() ->
                LocalMessage("No matching local songs")
            songs.isEmpty() -> LocalMessage(
                "No local songs found on this device",
                detail = "Pull down to rescan"
            )
            else -> {
                when {
                    // The tile landing: the ways in, each with its live count so a card
                    // answers "is anything in here" before you enter it.
                    mode == null -> LocalLanding(songs) { chosen ->
                        browseMode = chosen
                        openGroup = null
                    }
                    mode == LocalBrowseMode.SONGS -> {
                        // `ordered` is the one sorted list the play-all row also uses —
                        // sorting inline in itemsIndexed while handing the RAW list to
                        // playLocalSongs made `index` an offset into a different list, so
                        // tapping a row played whatever sat at that position.
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            // The MiniPlayer floats over the bottom of the screen, so without
                            // this the last row was cut through the middle and could not be
                            // tapped. Matches the player's own height plus the nav bar.
                            contentPadding =
                                androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(ordered) { index, song ->
                                LocalSongRow(
                                    song = song,
                                    isPlaying = playerVm.currentSongTitle == song.title &&
                                        playerVm.isPlayingLocal(),
                                    onClick = { playerVm.playLocalSongs(ordered, index, LocalScope) },
                                    onPlayNext = { playerVm.playNext(playerVm.localSongItem(song)) },
                                    onAddToQueue = { playerVm.addToQueue(playerVm.localSongItem(song)) },
                                    onShare = { shareLocalSong(context, song) },
                                    onEditTags = { editSong = song },
                                    onInfo = { infoSong = song },
                                    onSetRingtone = { setLocalSongRingtone(context, song) },
                                    onDelete = { songToDelete = song },
                                    onHide = {
                                        HiddenLocalSongs.hide(song)
                                        Toast.makeText(
                                            context,
                                            "\"${song.title}\" hidden from Local",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    }
                    else -> {
                        // Group modes. The groups come from the SAME list the Songs view
                        // shows (on the landing the search is always blank), and each
                        // group carries its own songs — opening one needs no query.
                        val groups = when (mode) {
                            LocalBrowseMode.ALBUMS -> localAlbums(songs)
                            LocalBrowseMode.ARTISTS -> localArtists(songs)
                            LocalBrowseMode.ALBUM_ARTISTS -> localAlbumArtists(songs)
                            else -> localFolders(songs)
                        }
                        val open = openGroup
                        if (open != null) {
                            val group = groups.firstOrNull { it.name == open }
                            if (group != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ChunkyIconButton(
                                        icon = Icons.Filled.ArrowBack,
                                        description = "Back to the ${mode.label} list",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        size = 44.dp,
                                        onClick = { peelBack() }
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            group.name,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            group.subtitle,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding =
                                        androidx.compose.foundation.layout.PaddingValues(
                                            bottom = 96.dp
                                        ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(group.songs) { index, song ->
                                        LocalSongRow(
                                            song = song,
                                            isPlaying = playerVm.currentSongTitle == song.title &&
                                                playerVm.isPlayingLocal(),
                                            onClick = {
                                                playerVm.playLocalSongs(group.songs, index, LocalScope)
                                            },
                                            onPlayNext = { playerVm.playNext(playerVm.localSongItem(song)) },
                                            onAddToQueue = { playerVm.addToQueue(playerVm.localSongItem(song)) },
                                            onShare = { shareLocalSong(context, song) },
                                            onEditTags = { editSong = song },
                                            onInfo = { infoSong = song },
                                            onSetRingtone = { setLocalSongRingtone(context, song) },
                                            onDelete = { songToDelete = song },
                                            onHide = {
                                                HiddenLocalSongs.hide(song)
                                                Toast.makeText(
                                                    context,
                                                    "\"${song.title}\" hidden from Local",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        )
                                    }
                                }
                            } else {
                                // The drill's name fell off the list (the search box outran it);
                                // render the list the way a closed drill would.
                                LocalGroupList(groups) { openGroup = it }
                            }
                        } else {
                            LocalGroupList(groups) { openGroup = it }
                        }
                    }
                }
            }
        }
        }
    }

    editSong?.let { song ->
        LocalSongEditTagsDialog(
            song = song,
            onDismiss = { editSong = null },
            onSave = { saveEditedTags(it) }
        )
    }
    infoSong?.let { song ->
        LocalSongInfoDialog(song = song, onDismiss = { infoSong = null })
    }
    songToDelete?.let { song ->
        LocalSongDeleteDialog(
            song = song,
            onDismiss = { songToDelete = null },
            onConfirm = { requestDelete(song) }
        )
    }
}


/**
 * One album / artist / folder row. The group carries its own songs, so tapping
 * it just drills in — no screen change, no second query.
 */
@Composable
private fun LocalGroupRow(group: LocalGroup, onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 3.dp, y = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The same letter square the song rows use as their art fallback — the
            // one identity a group without artwork still has.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    initial(group.name),
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onTertiary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    group.name,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    group.subtitle,
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = "Open ${group.name}",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun LocalGroupList(groups: List<LocalGroup>, onOpenGroup: (String) -> Unit) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        // The MiniPlayer floats over the bottom, same as the Songs list.
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(groups) { _, group ->
            LocalGroupRow(group = group, onClick = { onOpenGroup(group.name) })
        }
    }
}

/**
 * The landing the Local screen opens on. Tiles pair up per row; one row more
 * than four entries stacks the odd card full-width. Each carries the live count
 * of the thing it leads to, so a tile answers "is anything in here" before you
 * enter it.
 */
@Composable
private fun LocalLanding(songs: List<LocalSong>, onOpenMode: (LocalBrowseMode) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            // The MiniPlayer floats over the bottom — the same clearance every
            // list on this screen keeps, so the lower shadows stay visible.
            .padding(bottom = 96.dp)
    ) {
        LocalBrowseMode.entries.chunked(2).forEach { rowModes ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowModes.forEach { tileMode ->
                    val count = when (tileMode) {
                        LocalBrowseMode.SONGS -> songs.size
                        LocalBrowseMode.ALBUMS -> localAlbums(songs).size
                        LocalBrowseMode.ARTISTS -> localArtists(songs).size
                        LocalBrowseMode.FOLDERS -> localFolders(songs).size
                        LocalBrowseMode.ALBUM_ARTISTS -> localAlbumArtists(songs).size
                    }
                    LocalTile(
                        mode = tileMode,
                        count = count,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenMode(tileMode) }
                    )
                }
            }
        }
    }
}

/**
 * One landing card. Same extrusion, border and letter-square family as the rows
 * below; the icon square is SunnyYellow so the ways in read as buttons,
 * not data rows.
 */
@Composable
private fun LocalTile(
    mode: LocalBrowseMode,
    count: Int,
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
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(10.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(SunnyYellow))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    tileIcon(mode),
                    contentDescription = mode.label,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                mode.label,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                tileCountLabel(mode, count),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun tileIcon(mode: LocalBrowseMode) = when (mode) {
    LocalBrowseMode.SONGS -> Icons.Filled.QueueMusic
    LocalBrowseMode.ALBUMS -> Icons.Filled.Album
    LocalBrowseMode.ARTISTS -> Icons.Filled.Person
    LocalBrowseMode.FOLDERS -> Icons.Filled.Folder
    LocalBrowseMode.ALBUM_ARTISTS -> Icons.Filled.Groups
}

private fun tileCountLabel(mode: LocalBrowseMode, count: Int): String = when (mode) {
    LocalBrowseMode.SONGS -> if (count == 1) "1 song" else "$count songs"
    LocalBrowseMode.ALBUMS -> if (count == 1) "1 album" else "$count albums"
    LocalBrowseMode.ARTISTS -> if (count == 1) "1 artist" else "$count artists"
    LocalBrowseMode.FOLDERS -> if (count == 1) "1 folder" else "$count folders"
    LocalBrowseMode.ALBUM_ARTISTS -> if (count == 1) "1 album artist" else "$count album artists"
}

/**
 * The chunky search field, extracted whole so the mode layer can show and hide
 * it. Same idiom as SearchScreen's input: transparent indicators, and the 3dp
 * border does the work — an OutlinedTextField would draw its own 1dp outline on
 * top, a double edge with mismatched corners.
 */
@Composable
private fun LocalSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    keyboard: SoftwareKeyboardController?
) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        // 3D extrusion behind the input, the same idiom every card on this screen uses.
        // Without it the search bar sat flat while everything around it was chunky.
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .matchParentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text(placeholder) },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                // TextField defaults to a 4dp corner, so its container was drawn with
                // squarer corners than the 16dp border wrapped around it, which read as a
                // mismatched double edge. The shape has to match the border exactly.
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp)),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LocalSongRow(
    song: LocalSong,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onShare: () -> Unit,
    onEditTags: () -> Unit,
    onInfo: () -> Unit,
    onSetRingtone: () -> Unit,
    onDelete: () -> Unit,
    onHide: () -> Unit
) {
    val glassOn = glassEnabled()
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 3.dp, y = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp), surfaceTint = if (isPlaying) glassIndicatorTint() else null) else Modifier.background(if (isPlaying) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                // Long-press, not a 3-dot: the reference implementation keeps local
                // rows clean and puts these actions behind a press-and-hold. The
                // visible button crowded out the duration on narrow screens.
                .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Album art is a MediaStore content URI; albumId is often 0 for files with no
            // album tag, which resolves to nothing, hence the letter fallback.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (song.thumbnailUri.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = song.thumbnailUri,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { Text(initial(song.title), color = MaterialTheme.colorScheme.onTertiary) },
                        error = { Text(initial(song.title), color = MaterialTheme.colorScheme.onTertiary) }
                    )
                } else {
                    Text(initial(song.title), color = MaterialTheme.colorScheme.onTertiary)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    maxLines = 1,
                    color = if (isPlaying) MaterialTheme.colorScheme.onTertiary
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    song.artist,
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = if (isPlaying) MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                formatDuration(song.duration),
                fontSize = 11.sp,
                color = if (isPlaying) MaterialTheme.colorScheme.onTertiary
                else MaterialTheme.colorScheme.onSurface
            )
        }
        // Same actions as before, moved behind the long press. A dialog rather
        // than a DropdownMenu: the long press fires while the finger is still down,
        // and a focusable popup opened then takes the following ACTION_UP as an
        // outside tap — the menu flashes and closes, which reads as "long-press
        // does nothing".
        if (menuOpen) {
            LocalSongMenu(
                title = song.title,
                onDismiss = { menuOpen = false },
                onPlayNext = {
                    menuOpen = false
                    onPlayNext()
                },
                onAddToQueue = {
                    menuOpen = false
                    onAddToQueue()
                },
                onShare = {
                    menuOpen = false
                    onShare()
                },
                onEditTags = {
                    menuOpen = false
                    onEditTags()
                },
                onInfo = {
                    menuOpen = false
                    onInfo()
                },
                onSetRingtone = {
                    menuOpen = false
                    onSetRingtone()
                },
                onDelete = {
                    menuOpen = false
                    onDelete()
                },
                onHide = {
                    menuOpen = false
                    onHide()
                }
            )
        }
    }
}

/**
 * The long-press (hold) window for a local song. No 3-dot button lives on
 * the row itself — pressing and holding is how these actions are reached,
 * Vox-style. Queue actions first, then Vox's file actions (Share, Edit
 * Tags, Information, Set as Ringtone), then Hide and the destructive
 * Delete last.
 */
@Composable
private fun LocalSongMenu(
    title: String,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onShare: () -> Unit,
    onEditTags: () -> Unit,
    onInfo: () -> Unit,
    onSetRingtone: () -> Unit,
    onDelete: () -> Unit,
    onHide: () -> Unit
) {
    ChunkyWindow(title = title, onDismissRequest = onDismiss, scrollContent = true) {
        LocalMenuRow("Play next", Icons.Filled.PlaylistPlay, onPlayNext)
        LocalMenuRow("Add to queue", Icons.Filled.QueueMusic, onAddToQueue)
        LocalMenuRow("Share", Icons.Filled.Share, onShare)
        LocalMenuRow("Edit Tags", Icons.Filled.Edit, onEditTags)
        LocalMenuRow("Information", Icons.Filled.Info, onInfo)
        LocalMenuRow("Set as Ringtone", Icons.Filled.RingVolume, onSetRingtone)
        LocalMenuRow("Hide from Local", Icons.Filled.VisibilityOff, onHide)
        LocalMenuRow("Delete", Icons.Filled.Delete, onDelete, danger = true)
    }
}

@Composable
private fun LocalMenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    danger: Boolean = false
) {
    val color = if (danger) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, fontSize = 15.sp, color = color)
    }
}

/** MediaStore facts the scanned row does not carry, for Information/Share. */
private data class LocalTrackInfo(
    val sizeBytes: Long = 0L,
    val mimeType: String = "",
    val year: Int = 0,
    val track: Int = 0,
    val dateAddedSeconds: Long = 0L
)

private fun queryLocalTrackInfo(context: Context, song: LocalSong): LocalTrackInfo {
    val projection = arrayOf(
        MediaStore.Audio.Media.SIZE,
        MediaStore.Audio.Media.MIME_TYPE,
        MediaStore.Audio.Media.YEAR,
        MediaStore.Audio.Media.TRACK,
        MediaStore.Audio.Media.DATE_ADDED
    )
    return runCatching {
        context.contentResolver.query(Uri.parse(song.filePath), projection, null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use LocalTrackInfo()
                fun longAt(col: String) = cursor.getColumnIndex(col)
                    .takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L
                fun textAt(col: String) = cursor.getColumnIndex(col)
                    .takeIf { it >= 0 }?.let { cursor.getString(it) }.orEmpty()
                LocalTrackInfo(
                    sizeBytes = longAt(MediaStore.Audio.Media.SIZE),
                    mimeType = textAt(MediaStore.Audio.Media.MIME_TYPE),
                    year = longAt(MediaStore.Audio.Media.YEAR).toInt(),
                    track = longAt(MediaStore.Audio.Media.TRACK).toInt(),
                    dateAddedSeconds = longAt(MediaStore.Audio.Media.DATE_ADDED)
                )
            } ?: LocalTrackInfo()
    }.getOrDefault(LocalTrackInfo())
}

/** Share sends the MediaStore content URI itself — no FileProvider needed. */
private fun shareLocalSong(context: Context, song: LocalSong) {
    val uri = runCatching { Uri.parse(song.filePath) }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "Cannot share this file", Toast.LENGTH_SHORT).show()
        return
    }
    val mime = queryLocalTrackInfo(context, song).mimeType.takeIf { it.isNotBlank() }
        ?: "audio/*"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, song.title)
        putExtra(Intent.EXTRA_TEXT, "Check out this song: ${song.title}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share"))
}

/**
 * Set as Ringtone, Vox's flow: writing the default ringtone needs the
 * "modify system settings" grant, so without it the system settings page
 * for this app opens and the attempt reports failure rather than lying.
 */
private fun setLocalSongRingtone(context: Context, song: LocalSong) {
    val uri = Uri.parse(song.filePath)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(context)) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:" + context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        Toast.makeText(
            context,
            "Failed to set ringtone (Permission denied or error)",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    val ok = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.IS_RINGTONE, true)
        }
        context.contentResolver.update(uri, values, null, null)
        RingtoneManager.setActualDefaultRingtoneUri(
            context, RingtoneManager.TYPE_RINGTONE, uri
        )
        true
    }.getOrDefault(false)
    Toast.makeText(
        context,
        if (ok) "Ringtone set successfully!" else "Failed to set ringtone (Permission denied or error)",
        Toast.LENGTH_SHORT
    ).show()
}

/** Vox's TRACK INFORMATION sheet, built from the row plus a MediaStore query. */
@Composable
private fun LocalSongInfoDialog(song: LocalSong, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var info by remember(song.filePath) { mutableStateOf(LocalTrackInfo()) }
    LaunchedEffect(song.filePath) {
        info = withContext(Dispatchers.IO) { queryLocalTrackInfo(context, song) }
    }
    val format = info.mimeType.substringAfterLast('/', "")
        .uppercase().takeIf { it.isNotBlank() } ?: "Unknown"
    val size = if (info.sizeBytes > 0) {
        "%.2f MB".format(info.sizeBytes / (1024.0 * 1024.0))
    } else {
        "Unknown"
    }
    val durationSeconds = song.duration / 1000
    val bitrate = if (info.sizeBytes > 0 && durationSeconds > 0) {
        "~${(info.sizeBytes * 8) / (durationSeconds * 1000)} kbps"
    } else {
        "Unknown"
    }
    ChunkyWindow(title = "TRACK INFORMATION", onDismissRequest = onDismiss, scrollContent = true) {
        LocalInfoRow("TITLE", song.title)
        LocalInfoRow("ARTIST", song.artist)
        LocalInfoRow("ALBUM", song.album)
        LocalInfoRow("ALBUM ARTIST", song.albumArtist.ifBlank { "Unknown" })
        LocalInfoRow("FORMAT", format)
        LocalInfoRow("SIZE", size)
        LocalInfoRow("BITRATE", bitrate)
        LocalInfoRow("DURATION", formatDuration(song.duration))
        LocalInfoRow("YEAR", info.year.takeIf { it > 0 }?.toString() ?: "Unknown")
        LocalInfoRow("TRACK", info.track.takeIf { it > 0 }?.toString() ?: "Unknown")
        if (info.dateAddedSeconds > 0) {
            LocalInfoRow("ADDED", formatLocalDate(info.dateAddedSeconds * 1000))
        }
        if (song.dateModified > 0) {
            LocalInfoRow("MODIFIED", formatLocalDate(song.dateModified * 1000))
        }
        LocalInfoRow("SOURCE", "Local Storage")
        LocalInfoRow("FOLDER", song.folderPath.ifBlank { "Unknown" })
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text("Close", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun LocalInfoRow(label: String, value: String) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Text(
            label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )
        Text(
            value,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatLocalDate(epochMs: Long): String =
    java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault())
        .format(java.util.Date(epochMs))

/** Vox's EDIT TAGS dialog, over the fields Jukebox's local row actually stores. */
@Composable
private fun LocalSongEditTagsDialog(
    song: LocalSong,
    onDismiss: () -> Unit,
    onSave: (LocalSong) -> Unit
) {
    var title by remember(song.filePath) { mutableStateOf(song.title) }
    var artist by remember(song.filePath) { mutableStateOf(song.artist) }
    var album by remember(song.filePath) { mutableStateOf(song.album) }
    var albumArtist by remember(song.filePath) { mutableStateOf(song.albumArtist) }
    ChunkyWindow(title = "EDIT TAGS", onDismissRequest = onDismiss, scrollContent = true) {
        LocalTagField("Title", title) { title = it }
        Spacer(modifier = Modifier.height(12.dp))
        LocalTagField("Artist", artist) { artist = it }
        Spacer(modifier = Modifier.height(12.dp))
        LocalTagField("Album", album) { album = it }
        Spacer(modifier = Modifier.height(12.dp))
        LocalTagField("Album Artist", albumArtist) { albumArtist = it }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) {
                Text(
                    "CANCEL", fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = {
                onSave(
                    song.copy(
                        title = title.trim().ifBlank { song.title },
                        artist = artist.trim().ifBlank { song.artist },
                        album = album.trim().ifBlank { song.album },
                        albumArtist = albumArtist.trim()
                    )
                )
            }) {
                Text(
                    "SAVE", fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LocalTagField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    )
}

/** Delete confirmation; confirming hands the file to the system delete request. */
@Composable
private fun LocalSongDeleteDialog(
    song: LocalSong,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    ChunkyWindow(title = "Delete song", onDismissRequest = onDismiss) {
        Text(
            "\"${song.title}\" will be permanently deleted from this device.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) {
                Text(
                    "Cancel", fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onConfirm) {
                Text(
                    "Delete", fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun LocalMessage(
    text: String,
    detail: String? = null,
    action: Pair<String, () -> Unit>? = null
) {
    val glassOn = glassEnabled()
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (detail != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    detail,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (action != null) {
                Spacer(modifier = Modifier.height(14.dp))
                // PinkButton lives in OnboardingScreen.kt and is private there; this is
                // the same chunky idiom rather than pulling that file into the dependency.
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .offset(x = 3.dp, y = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(x = if (glassOn) 0.dp else (-3).dp, y = if (glassOn) 0.dp else (-3).dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                        .clickable(onClick = action.second)
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text(
                        action.first,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        // Under Nothing, primary == onSurface; flip ink to onPrimary.
                        color = if (PlayerAppearancePrefs.nothingStyle) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun initial(title: String): String =
    title.firstOrNull()?.uppercase() ?: "?"

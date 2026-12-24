package jukebox.music.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import kotlinx.coroutines.launch
import jukebox.music.data.AppSettings
import jukebox.music.data.BlockedArtists
import jukebox.music.data.SearchRepository
import jukebox.music.data.SubscribedArtists
import jukebox.music.data.YtPlaylistRow
import jukebox.music.data.auth.AccountLibrary
import jukebox.music.data.auth.YtCookieStore
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.components.SongInfoDialog
import jukebox.music.ui.components.SongMenuSheet
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.TextGrey
import jukebox.music.viewmodel.PlayerViewModel

/**
 * Artist detail page, Echo-parity layout in the Jukebox chunky paint:
 * hero banner artwork, name, subscriber/listener count pills, About
 * artist, Subscribe (offline-first) / Radio / Shuffle / Block / Share
 * actions, then the page's own shelves (Top songs, Albums, Singles,
 * Related artists, …) with See-all screens behind each header.
 * browseId is an artist browse id ("UC...").
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistDetailScreen(
    browseId: String,
    title: String,
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String, String) -> Unit = { _, _ -> },
    onBrowse: (String, String) -> Unit = { _, _ -> },
    onListenTogether: () -> Unit = {}
) {
    val glassOn = glassEnabled()
    val repo = remember { SearchRepository() }
    var page by remember(browseId) { mutableStateOf<SearchRepository.ArtistDetailPage?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var menuFor by remember { mutableStateOf<SearchResult?>(null) }
    var showingInfoFor by remember { mutableStateOf<SearchResult?>(null) }
    var seeAll by remember(browseId) { mutableStateOf<SearchRepository.ArtistSection?>(null) }

    var retryTick by remember(browseId) { mutableStateOf(0) }
    LaunchedEffect(browseId, retryTick) {
        page = repo.getArtistDetail(browseId)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val section = seeAll
        if (section != null) {
            ArtistSeeAllScreen(
                section = section,
                vm = vm,
                onBack = { seeAll = null },
                onOpenAlbum = onOpenAlbum,
                onBrowse = onBrowse,
                onShowMenu = { menuFor = it }
            )
        } else {
            val current = page
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Loading...", fontWeight = FontWeight.Black, color = TextGrey())
                }
            } else if (current.title.isBlank() && current.sections.isEmpty() && current.topSongs.isEmpty()) {
                // Fetch failed (or returned nothing usable): offer a retry
                // instead of a permanently blank page.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Couldn't load this artist", fontWeight = FontWeight.Black, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(percent = 50), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(percent = 50))
                                .clickable { retryTick++ }
                                .padding(horizontal = 22.dp, vertical = 12.dp)
                        ) {
                            Text("RETRY", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            } else {
                ArtistMainContent(
                    browseId = browseId,
                    title = title,
                    page = current,
                    vm = vm,
                    repo = repo,
                    onBack = onBack,
                    onOpenAlbum = onOpenAlbum,
                    onBrowse = onBrowse,
                    onShowMenu = { menuFor = it },
                    onSeeAll = { seeAll = it }
                )
            }
        }

        menuFor?.let { song ->
            SongMenuSheet(
                song = song,
                isDownloaded = jukebox.music.data.download.JukeboxDownloads.isDownloaded(song.videoId),
                onDismiss = { menuFor = null },
                onPlayNext = { vm.playNext(song); menuFor = null },
                onAddToQueue = { vm.addToQueue(song); menuFor = null },
                onViewArtist = {
                    menuFor = null
                    val bid = song.artistBrowseId
                    if (bid.isNotBlank()) onBrowse(bid, song.artist)
                    else scope.launch {
                        val found = jukebox.music.data.SearchRepository().search(song.artist, jukebox.music.data.SearchRepository.SearchFilter.ARTISTS)
                            .items.firstOrNull { it.browseId.isNotBlank() && it.title.equals(song.artist, ignoreCase = true) }
                            ?: jukebox.music.data.SearchRepository().search(song.artist, jukebox.music.data.SearchRepository.SearchFilter.ARTISTS)
                                .items.firstOrNull { it.browseId.isNotBlank() }
                        if (found != null) onBrowse(found.browseId, found.title.ifBlank { song.artist })
                    }
                },
                onViewAlbum = {
                    menuFor = null
                    val bid = song.albumBrowseId
                    if (bid.isNotBlank()) onBrowse(bid, song.title)
                    else scope.launch {
                        val found = jukebox.music.data.SearchRepository().search(song.title, jukebox.music.data.SearchRepository.SearchFilter.ALBUMS)
                            .items.firstOrNull { it.browseId.isNotBlank() }
                        if (found != null) onBrowse(found.browseId, found.title.ifBlank { song.title })
                    }
                },
                onRefetch = {
                    menuFor = null
                    jukebox.music.data.SearchRepository.invalidateStream(song.videoId)
                    if (song.videoId == vm.currentVideoId) vm.retryPlayback()
                    android.widget.Toast.makeText(context, "Refetched", android.widget.Toast.LENGTH_SHORT).show()
                },
                onShowInfo = {
                    menuFor = null
                    showingInfoFor = song
                },
                onListenTogether = {
                    menuFor = null
                    onListenTogether()
                }
            )
        }

        showingInfoFor?.let { s ->
            jukebox.music.ui.components.SongInfoDialog(
                title = s.title, artist = s.artist, artworkUrl = s.thumbnailUrl, videoId = s.videoId,
                onDismiss = { showingInfoFor = null }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistMainContent(
    browseId: String,
    title: String,
    page: SearchRepository.ArtistDetailPage,
    vm: PlayerViewModel,
    repo: SearchRepository,
    onBack: () -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onBrowse: (String, String) -> Unit,
    onShowMenu: (SearchResult) -> Unit,
    onSeeAll: (SearchRepository.ArtistSection) -> Unit
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val artistName = page.title.ifBlank { title }
    val topSongs = page.topSongs

    // Subscribe state: local offline bookmark first; the synced YouTube
    // subscription also counts as subscribed when the user is signed in.
    val localSub = SubscribedArtists.artists.any { it.browseId == browseId }
    val subscriptions by AccountLibrary.subscriptions.collectAsState()
    val ytSynced = YtCookieStore.hasSapisid() && AppSettings.youtubeSync.value &&
        subscriptions?.any { it.browseId == browseId } == true
    val subscribed = localSub || ytSynced
    var subBusy by remember(browseId) { mutableStateOf(false) }
    val onToggleSubscribe: () -> Unit = onSubscribe@{
        if (subBusy) return@onSubscribe
        val nowSubscribed = !subscribed
        if (nowSubscribed) {
            SubscribedArtists.toggle(browseId, artistName, page.thumbnailUrl)
        } else {
            SubscribedArtists.unsubscribe(browseId)
        }
        // Best-effort mirror to the signed-in YouTube subscription; the
        // local bookmark above is the source of truth on this device.
        if (YtCookieStore.hasSapisid() && AppSettings.youtubeSync.value) {
            subBusy = true
            scope.launch {
                val ok = repo.setSubscription(browseId, nowSubscribed)
                if (ok) {
                    AccountLibrary.setSubscriptionRow(
                        YtPlaylistRow(browseId, artistName, page.subtitle, page.thumbnailUrl),
                        nowSubscribed
                    )
                } else {
                    AccountLibrary.noteSyncError("Couldn't update subscriptions — check connection")
                }
                subBusy = false
            }
        }
    }

    val artistBlocked = BlockedArtists.isBlocked(browseId, artistName)
    var aboutExpanded by remember(browseId) { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // ---- Hero banner: big artwork, scrim, overlaid back/share ----
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    if (page.thumbnailUrl.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = page.thumbnailUrl,
                            contentDescription = artistName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                artistName.firstOrNull()?.uppercase() ?: "?",
                                fontWeight = FontWeight.Black,
                                fontSize = 72.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChunkyIconBtn(icon = Icons.Filled.ArrowBack, description = "Back") { onBack() }
                        ChunkyIconBtn(icon = Icons.Filled.Share, description = "Share") {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "https://music.youtube.com/channel/$browseId"
                                )
                            }
                            context.startActivity(Intent.createChooser(intent, "Share artist"))
                        }
                    }
                }
            }

            // ---- Name + count pills ----
            item(key = "heading") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        artistName,
                        fontWeight = FontWeight.Black,
                        fontSize = 26.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val chips = buildList {
                        if (page.subscriberCount.isNotBlank()) {
                            add(Icons.Filled.People to page.subscriberCount)
                        }
                        if (page.monthlyListeners.isNotBlank() &&
                            page.monthlyListeners != page.subscriberCount
                        ) {
                            add(Icons.Filled.BarChart to page.monthlyListeners)
                        }
                    }
                    if (chips.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chips.forEach { (icon, text) ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                                        .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                }
                            }
                        }
                    } else if (page.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(page.subtitle, fontSize = 12.sp, color = TextGrey(), maxLines = 1, modifier = Modifier.basicMarquee())
                    }
                }
            }

            // ---- About artist (expandable) ----
            if (page.description.isNotBlank()) {
                item(key = "about") {
                    Column(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .clickable { aboutExpanded = !aboutExpanded }
                    ) {
                        Text("About artist", fontWeight = FontWeight.Black, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            page.description,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (aboutExpanded) Int.MAX_VALUE else 3
                        )
                        Text(
                            if (aboutExpanded) "Show less" else "Read more",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // ---- Actions: each button its own shape ----
            // Subscribe = wide filled pill; Block = ghost outline (no fill,
            // no shadow); Radio/Shuffle = compact rounded icon+label buttons.
            item(key = "actions") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChunkyActionBtn(
                            text = when {
                                subBusy -> "…"
                                subscribed -> "SUBSCRIBED"
                                else -> "SUBSCRIBE"
                            },
                            bg = if (subscribed) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
                            ink = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1.4f),
                            shape = RoundedCornerShape(percent = 50),
                            verticalPadding = 13.dp,
                            onClick = onToggleSubscribe
                        )
                        ChunkyActionBtn(
                            text = if (artistBlocked) "BLOCKED" else "BLOCK",
                            bg = Color.Transparent,
                            ink = if (artistBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(0.85f),
                            shape = RoundedCornerShape(percent = 50),
                            borderWidth = 2.dp,
                            borderColor = MaterialTheme.colorScheme.outline,
                            shadow = false,
                            verticalPadding = 13.dp,
                            onClick = {
                                if (artistBlocked) BlockedArtists.unblock(browseId, artistName)
                                else BlockedArtists.block(browseId, artistName)
                            }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChunkyActionBtn(
                            text = "RADIO",
                            icon = Icons.Filled.Radio,
                            bg = MaterialTheme.colorScheme.surface,
                            ink = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            onClick = { topSongs.firstOrNull()?.let { vm.startRadioFrom(it) } }
                        )
                        ChunkyActionBtn(
                            text = "SHUFFLE",
                            icon = Icons.Filled.Shuffle,
                            bg = MaterialTheme.colorScheme.surface,
                            ink = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            onClick = { if (topSongs.isNotEmpty()) vm.playAll(topSongs.shuffled()) }
                        )
                    }
                }
            }

            // ---- Dynamic shelves from the page itself ----
            page.sections.forEachIndexed { index, section ->
                val isSongs = section.items.firstOrNull()?.videoId?.isNotBlank() == true
                item(key = "sec-head-$index") {
                    SectionHeader(
                        title = section.title.ifBlank { if (isSongs) "Top songs" else "More" },
                        onPlayAll = if (isSongs) ({ vm.playAll(section.items) }) else null,
                        onSeeAll = if (section.browseId.isNotBlank()) ({ onSeeAll(section) }) else null
                    )
                }
                if (isSongs) {
                    itemsIndexed(section.items, key = { i, t -> "sec$index-$i-${t.videoId}" }) { _, track ->
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            ArtistTrackRow(
                                track = track,
                                isPlaying = track.videoId == vm.currentVideoId,
                                onPlay = { vm.playFromHere(track, section.items) },
                                onShowMenu = { onShowMenu(track) }
                            )
                        }
                    }
                } else {
                    item(key = "sec-row-$index") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            items(section.items.size) { i ->
                                val card = section.items[i]
                                ArtistCard(
                                    item = card,
                                    isArtist = isArtistCard(card, section.title),
                                    onClick = {
                                        if (isArtistCard(card, section.title)) {
                                            onBrowse(card.browseId, card.title)
                                        } else {
                                            onOpenAlbum(card.browseId, card.title)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (page.sections.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                        Text("Nothing to show here yet", fontWeight = FontWeight.Black, fontSize = 14.sp, color = TextGrey())
                    }
                }
            }
        }

        // ---- Hide-on-scroll Play-all FAB (Echo's) ----
        AnimatedVisibility(
            visible = listState.firstVisibleItemIndex > 2 && topSongs.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            Box {
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .offset(x = 4.dp, y = 4.dp)
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                        .clickable { vm.playAll(topSongs) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play all", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Artist-type card: UC browse id, ARTIST page type, or a Related/Fans shelf title. */
private fun isArtistCard(item: SearchResult, sectionTitle: String): Boolean =
    item.browseId.startsWith("UC") ||
        item.pageType.contains("ARTIST", ignoreCase = true) ||
        sectionTitle.contains("related", ignoreCase = true) ||
        sectionTitle.contains("fan", ignoreCase = true)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistCard(item: SearchResult, isArtist: Boolean, onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Column(
        modifier = Modifier.width(120.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(120.dp)
                .clip(if (isArtist) CircleShape else RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.secondary)
                .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, if (isArtist) CircleShape else RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (item.thumbnailUrl.isBlank()) {
                Text(item.title.firstOrNull()?.uppercase() ?: "?", fontWeight = FontWeight.Black, fontSize = 32.sp)
            } else {
                SubcomposeAsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold, modifier = Modifier.basicMarquee())
        if (item.artist.isNotBlank()) {
            Text(item.artist, fontSize = 11.sp, maxLines = 1, color = TextGrey(), modifier = Modifier.basicMarquee())
        }
    }
}

@Composable
private fun SectionHeader(title: String, onPlayAll: (() -> Unit)?, onSeeAll: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontWeight = FontWeight.Black, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (onPlayAll != null) {
            Text(
                "PLAY ALL",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onPlayAll).padding(6.dp)
            )
        }
        if (onSeeAll != null) {
            Text(
                "SEE ALL",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onSeeAll).padding(6.dp)
            )
        }
    }
}

/** Chunky square icon button (hero back/share): offset shadow + ink border. */
@Composable
private fun ChunkyIconBtn(icon: ImageVector, description: String, onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 3.dp, y = 3.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * One artist-action button; each action gets its own shape: Subscribe is a
 * wide filled pill, Radio/Shuffle compact rounded buttons, Block a ghost
 * outline (transparent fill, thin adaptive border, no shadow — [shadow]).
 */
@Composable
private fun ChunkyActionBtn(
    text: String,
    bg: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp),
    borderWidth: androidx.compose.ui.unit.Dp = 3.dp,
    borderColor: Color = BorderBlack,
    shadow: Boolean = true,
    verticalPadding: androidx.compose.ui.unit.Dp = 11.dp,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Box(modifier = modifier) {
        if (shadow && !glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 3.dp, y = 3.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(if (glassOn && bg != Color.Transparent) Modifier.lightweightGlassSurface(shape, surfaceTint = glassIndicatorTint()) else Modifier.background(bg))
                .border(if (glassOn) GlassEdgeWidth else borderWidth, if (glassOn) GlassEdgeColor else borderColor, shape)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = verticalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                color = ink.copy(alpha = if (enabled) 1f else 0.45f),
                maxLines = 1
            )
        }
    }
}

/**
 * See-all screen behind a shelf header (Echo's ArtistSongs/Albums screens):
 * loads the section's full list via its browse endpoint, then renders
 * song rows or tappable cards exactly like the parent page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistSeeAllScreen(
    section: SearchRepository.ArtistSection,
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onBrowse: (String, String) -> Unit,
    onShowMenu: (SearchResult) -> Unit
) {
    val glassOn = glassEnabled()
    val repo = remember { SearchRepository() }
    var items by remember(section.browseId, section.params) { mutableStateOf<List<SearchResult>?>(null) }
    LaunchedEffect(section.browseId, section.params) {
        items = repo.getArtistSectionItems(section.browseId, section.params)
    }
    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 0.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChunkyIconBtn(icon = Icons.Filled.ArrowBack, description = "Back") { onBack() }
            Spacer(Modifier.width(12.dp))
            Text(
                section.title.ifBlank { "Artist" },
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))
        val loaded = items
        when {
            loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading...", fontWeight = FontWeight.Black, color = TextGrey())
            }
            loaded.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing to show here yet", fontWeight = FontWeight.Black, fontSize = 14.sp, color = TextGrey())
            }
            loaded.firstOrNull()?.videoId?.isNotBlank() == true -> LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(loaded, key = { i, t -> "$i-${t.videoId}" }) { _, track ->
                    ArtistTrackRow(
                        track = track,
                        isPlaying = track.videoId == vm.currentVideoId,
                        onPlay = { vm.playFromHere(track, loaded) },
                        onShowMenu = { onShowMenu(track) }
                    )
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(loaded, key = { i, t -> "$i-${t.browseId}-${t.title}" }) { _, item ->
                  Box {
                    if (!glassOn) {
                        Box(
                            modifier = Modifier.offset(x = 4.dp, y = 4.dp).fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.outline)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                            .clickable {
                                if (isArtistCard(item, section.title)) onBrowse(item.browseId, item.title)
                                else onOpenAlbum(item.browseId, item.title)
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(if (isArtistCard(item, section.title)) CircleShape else RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondary)
                                .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, if (isArtistCard(item, section.title)) CircleShape else RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.thumbnailUrl.isBlank()) {
                                Text(item.title.firstOrNull()?.uppercase() ?: "?", fontWeight = FontWeight.Black, fontSize = 22.sp)
                            } else {
                                SubcomposeAsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1, modifier = Modifier.basicMarquee())
                            if (item.artist.isNotBlank()) {
                                Text(item.artist, fontSize = 12.sp, maxLines = 1, color = TextGrey(), modifier = Modifier.basicMarquee())
                            }
                        }
                    }
                  }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistTrackRow(
    track: SearchResult,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onShowMenu: () -> Unit
) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier.offset(x = 4.dp, y = 4.dp).fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = if (isPlaying) glassIndicatorTint() else null) else Modifier.background(if (isPlaying) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp)).clickable(onClick = onPlay).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondary)
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                if (track.thumbnailUrl.isBlank()) {
                    Text(track.title.firstOrNull()?.uppercase() ?: "?", fontWeight = FontWeight.Black, fontSize = 22.sp)
                } else {
                    SubcomposeAsyncImage(model = track.thumbnailUrl, contentDescription = track.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1, color = if (isPlaying) MaterialTheme.colorScheme.onTertiary else Color.Unspecified, modifier = Modifier.basicMarquee())
                Text(track.artist, fontSize = 12.sp, maxLines = 1, color = if (isPlaying) MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.72f) else TextGrey(), modifier = Modifier.basicMarquee())
            }
            IconButton(
                onClick = onShowMenu,
                modifier = Modifier.then(if (glassEnabled()) Modifier.lightweightGlassSurface(CircleShape) else Modifier)
            ) {
                Icon(Icons.Filled.MoreVert, contentDescription = "More options for ${track.title}", tint = if (isPlaying) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

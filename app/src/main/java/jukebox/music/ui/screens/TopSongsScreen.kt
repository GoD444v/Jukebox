package jukebox.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.db.JukeboxDatabase
import jukebox.music.data.db.entities.PlayHistoryEntity
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.LocalBarsBottomPadding
import jukebox.music.ui.components.SongMenuSheet
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.viewmodel.PlayerViewModel

/**
 * Echo's My Top 50: a VIRTUAL list computed live from play history on every
 * visit (Echo's `mostPlayedSongs(period, top)` behind TopPlaylistScreen) —
 * never a persisted playlist, so it tracks listening instead of freezing a
 * first-tap snapshot. Period filter mirrors Echo's MyTopFilter.
 */
@Composable
fun TopSongsScreen(
    playerVm: PlayerViewModel,
    onBack: () -> Unit = {},
    onPlayDone: () -> Unit = {}
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val db = remember(context) { JukeboxDatabase.getDatabase(context.applicationContext) }
    val history by db.playHistoryDao().observeAll().collectAsState(initial = emptyList())
    var period by remember { mutableStateOf(TopPeriod.ALL_TIME) }
    var menuFor by remember { mutableStateOf<SearchResult?>(null) }

    val ranked = remember(history, period) { rankTopSongs(history, period) }
    val songs = ranked.map { it.song }
    val totalDurationMs = ranked.sumOf { it.durationMs }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "My Top 50",
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    when {
                        songs.isEmpty() -> "Your most-played songs will appear here"
                        totalDurationMs > 0 -> "${songs.size} songs · ${formatDuration(totalDurationMs)} · most played first"
                        else -> "${songs.size} songs · most played first"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        // Echo's period filter (SortHeader in TopPlaylistScreen).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopPeriod.entries.forEach { option ->
                val selected = option == period
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .then(
                            if (glassOn) Modifier.lightweightGlassSurface(
                                RoundedCornerShape(50.dp),
                                surfaceTint = if (selected) glassIndicatorTint() else null
                            ) else Modifier.background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface
                            )
                        )
                        .border(
                            if (glassOn) GlassEdgeWidth else 3.dp,
                            if (glassOn) GlassEdgeColor else BorderBlack,
                            RoundedCornerShape(50.dp)
                        )
                        .combinedClickable(onClick = { period = option })
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        option.label,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        // Ink follows the surface actually painted: onPrimary is
                        // white-on-cream in the light themes, unreadable there.
                        color = when {
                            selected && glassOn -> glassOnColor()
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (songs.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TopHeaderButton(
                    label = "Play all",
                    icon = Icons.Filled.PlayArrow,
                    container = MaterialTheme.colorScheme.primary,
                    content = MaterialTheme.colorScheme.onSurface,
                    glassOn = glassOn,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        playerVm.playAll(songs)
                        onPlayDone()
                    }
                )
                TopHeaderButton(
                    label = "Shuffle",
                    icon = Icons.Filled.Shuffle,
                    container = MaterialTheme.colorScheme.surface,
                    content = MaterialTheme.colorScheme.onSurface,
                    glassOn = glassOn,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        playerVm.shufflePlayAll(songs, null)
                        onPlayDone()
                    }
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        if (songs.isEmpty()) {
            Text(
                "Play some songs first — your Top 50 builds from history.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 12.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalBarsBottomPadding.current + 16.dp)
            ) {
                itemsIndexed(ranked, key = { _, item -> item.song.videoId }) { index, item ->
                    TopSongRow(
                        rank = index + 1,
                        item = item,
                        glassOn = glassOn,
                        onPlay = {
                            playerVm.playFromHere(songs[index], songs.drop(index + 1))
                            onPlayDone()
                        },
                        onMore = { menuFor = item.song }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    menuFor?.let { song ->
        SongMenuSheet(
            song = song,
            isDownloaded = JukeboxDownloads.isDownloaded(song.videoId),
            onDismiss = { menuFor = null },
            onPlayNext = { playerVm.playNext(listOf(song)) },
            onAddToQueue = { playerVm.addToQueue(listOf(song)) },
            onStartRadio = { playerVm.startRadioFrom(song) }
        )
    }
}

/** Echo's MyTopFilter periods, as look-back windows over play history. */
private enum class TopPeriod(val label: String, val millis: Long) {
    ALL_TIME("All time", 0L),
    DAY("24 hours", 86_400_000L),
    WEEK("Past week", 7 * 86_400_000L),
    MONTH("Past month", 30 * 86_400_000L),
    YEAR("Past year", 365 * 86_400_000L)
}

private data class RankedSong(val song: SearchResult, val plays: Int, val durationMs: Long)

/**
 * Echo's mostPlayedSongs: count plays per song inside the period window,
 * most-played first (ties broken by latest play), capped at 50. Metadata
 * comes from the song's most recent play row, like [CachedSongsScreen].
 */
private fun rankTopSongs(rows: List<PlayHistoryEntity>, period: TopPeriod): List<RankedSong> {
    val cutoff = if (period.millis == 0L) 0L else System.currentTimeMillis() - period.millis
    return rows
        .filter { it.videoId.isNotBlank() && !it.videoId.startsWith("local:") && it.playedAt >= cutoff }
        .groupBy { it.videoId }
        .values
        .sortedWith(
            compareByDescending<List<PlayHistoryEntity>> { it.size }
                .thenByDescending { group -> group.maxOf { it.playedAt } }
        )
        .take(50)
        .map { group ->
            val e = group.maxByOrNull { it.playedAt } ?: group.first()
            RankedSong(
                song = SearchResult(
                    videoId = e.videoId,
                    title = e.title,
                    artist = e.artist,
                    thumbnailUrl = e.thumbnailUrl?.takeIf { it.isNotBlank() }
                        ?: "https://i.ytimg.com/vi/${e.videoId}/mqdefault.jpg"
                ),
                plays = group.size,
                durationMs = e.durationMs
            )
        }
}

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    return if (hours > 0) "${hours}h ${minutes}m" else "$minutes min"
}

@Composable
private fun TopHeaderButton(
    label: String,
    icon: ImageVector,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    glassOn: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ink = if (glassOn) glassOnColor() else content
    Box(modifier = modifier) {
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
                .then(
                    if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp))
                    else Modifier.background(container)
                )
                .border(
                    if (glassOn) GlassEdgeWidth else 3.dp,
                    if (glassOn) GlassEdgeColor else BorderBlack,
                    RoundedCornerShape(14.dp)
                )
                .combinedClickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.Black, fontSize = 14.sp, color = ink)
        }
    }
}

@Composable
private fun TopSongRow(
    rank: Int,
    item: RankedSong,
    glassOn: Boolean,
    onPlay: () -> Unit,
    onMore: () -> Unit
) {
    val entry = item.song
    val letterFallback: @Composable () -> Unit = {
        Text(
            entry.title.firstOrNull()?.uppercase() ?: "?",
            fontWeight = FontWeight.Black,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onTertiary
        )
    }
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 3.dp, y = 3.dp)
                    .fillMaxWidth()
                    .height(66.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp), surfaceTint = glassIndicatorTint())
                    else Modifier.background(MaterialTheme.colorScheme.surface)
                )
                .border(
                    if (glassOn) GlassEdgeWidth else 3.dp,
                    if (glassOn) GlassEdgeColor else BorderBlack,
                    RoundedCornerShape(14.dp)
                )
                .combinedClickable(onClick = onPlay, onLongClick = onMore)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "$rank",
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.width(28.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
                    .border(
                        if (glassOn) GlassEdgeWidth else 3.dp,
                        if (glassOn) GlassEdgeColor else BorderBlack,
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (entry.thumbnailUrl.isNullOrBlank()) {
                    letterFallback()
                } else {
                    SubcomposeAsyncImage(
                        model = entry.thumbnailUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { letterFallback() },
                        error = { letterFallback() }
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (item.plays == 1) "${entry.artist} · 1 play"
                    else "${entry.artist} · ${item.plays} plays",
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

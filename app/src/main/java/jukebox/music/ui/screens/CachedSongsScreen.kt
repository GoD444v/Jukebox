package jukebox.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import jukebox.music.JukeboxApplication
import jukebox.music.data.db.JukeboxDatabase
import jukebox.music.data.db.entities.PlayHistoryEntity
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.viewmodel.PlayerViewModel

/**
 * Laya's "Cached songs" folder: the streamed songs still held in the song
 * cache, listed in the Library. Cache spans are keyed by videoId (the same
 * key the download cache uses), and titles/artists come from the play-history
 * rows for those ids — the cache itself stores no metadata. History rows for
 * songs since evicted simply fall out of the intersection.
 */
@Composable
fun CachedSongsScreen(
    playerVm: PlayerViewModel,
    onBack: () -> Unit = {},
    onPlayDone: () -> Unit = {}
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val db = remember(context) { JukeboxDatabase.getDatabase(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<PlayHistoryEntity>?>(null) }

    LaunchedEffect(db) {
        val cachedKeys = withContext(Dispatchers.IO) {
            runCatching { JukeboxApplication.getCache().keys }.getOrDefault(emptySet())
        }
        val history = runCatching { db.playHistoryDao().observeAll().first() }
            .getOrDefault(emptyList())
        entries = history
            .filter { it.videoId in cachedKeys }
            .distinctBy { it.videoId }
    }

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
                    "Cached songs",
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    when (val rows = entries) {
                        null -> "Looking in the song cache…"
                        else -> "${rows.size} songs kept on this device"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        val rows = entries
        if (rows != null && rows.isEmpty()) {
            Text(
                "Nothing is cached yet. Songs you stream will appear here until the cache limit evicts them.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 12.dp)
            )
        } else if (rows != null) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(rows, key = { it.id }) { entry ->
                    CachedSongRow(
                        entry = entry,
                        glassOn = glassOn,
                        onPlay = {
                            val index = rows.indexOfFirst { it.id == entry.id }
                            if (index >= 0) {
                                val songs = rows.map { it.toCachedSearchResult() }
                                playerVm.playFromHere(songs[index], songs.drop(index + 1))
                                onPlayDone()
                            }
                        },
                        onClear = {
                            // Evict just this song's spans from the streaming
                            // cache (keyed by videoId); downloads live in their
                            // own cache and are never touched from here.
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        JukeboxApplication.getCache().removeResource(entry.videoId)
                                    }
                                }
                                entries = entries?.filterNot { it.videoId == entry.videoId }
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

private fun PlayHistoryEntity.toCachedSearchResult(): SearchResult = SearchResult(
    videoId = videoId,
    title = title,
    artist = artist,
    thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
)

@Composable
private fun CachedSongRow(
    entry: PlayHistoryEntity,
    glassOn: Boolean,
    onPlay: () -> Unit,
    onClear: () -> Unit = {}
) {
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
                .clickable(onClick = onPlay)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                    entry.artist,
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onClear) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Clear cached audio for ${entry.title}",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

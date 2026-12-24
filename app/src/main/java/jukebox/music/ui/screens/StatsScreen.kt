package jukebox.music.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.Odesli
import jukebox.music.data.SearchRepository
import jukebox.music.data.db.JukeboxDatabase
import jukebox.music.data.db.entities.PlayHistoryEntity
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.ChunkyAction
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.components.ChunkyWindow
import jukebox.music.ui.components.LocalBarsBottomPadding
import jukebox.music.ui.components.SongMenuSheet
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ListeningStats(
    val totalPlays: Int = 0,
    val uniqueSongs: Int = 0,
    val uniqueArtists: Int = 0,
    val estimatedMinutes: Int = 0,
    val topSongs: List<Pair<String, Int>> = emptyList(),
    val topArtists: List<Pair<String, Int>> = emptyList(),
    val topDays: List<Pair<String, Int>> = emptyList(),
    val activeHour: Int? = null,
    val firstPlay: Long = 0L,
    val lastPlay: Long = 0L,
    val yearPlays: Int = 0
)

private const val AVERAGE_TRACK_SECONDS = 210

fun computeListeningStats(entries: List<PlayHistoryEntity>, now: Long = System.currentTimeMillis()): ListeningStats {
    if (entries.isEmpty()) return ListeningStats()
    val zone = ZoneId.systemDefault()
    val year = Instant.ofEpochMilli(now).atZone(zone).year
    val songs = entries.groupingBy { "${it.title} · ${it.artist}" }.eachCount()
    val artists = entries
        .filter { it.artist.isNotBlank() }
        .groupingBy { it.artist }
        .eachCount()
    val days = entries.groupingBy {
        Instant.ofEpochMilli(it.playedAt).atZone(zone).toLocalDate().toString()
    }.eachCount()
    val hours = entries.groupingBy {
        Instant.ofEpochMilli(it.playedAt).atZone(zone).hour
    }.eachCount()
    val yearPlays = entries.count {
        Instant.ofEpochMilli(it.playedAt).atZone(zone).year == year
    }
    return ListeningStats(
        totalPlays = entries.size,
        uniqueSongs = entries.map { it.videoId.ifBlank { it.title } }.distinct().size,
        uniqueArtists = entries.map { it.artist }.filter { it.isNotBlank() }.distinct().size,
        estimatedMinutes = (entries.size * AVERAGE_TRACK_SECONDS) / 60,
        topSongs = songs.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topArtists = artists.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topDays = days.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        activeHour = hours.maxByOrNull { it.value }?.key,
        firstPlay = entries.minOf { it.playedAt },
        lastPlay = entries.maxOf { it.playedAt },
        yearPlays = yearPlays
    )
}

/** Kate-style achievement badges computed from the same history Jukebox already stores. */
private fun computeAchievements(
    entries: List<PlayHistoryEntity>,
    stats: ListeningStats
): List<Triple<String, Long, Long>> {
    if (entries.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val hours = entries.map { Instant.ofEpochMilli(it.playedAt).atZone(zone).hour }
    val night = hours.count { it >= 23 || it < 4 }.toLong()
    val early = hours.count { it in 5..7 }.toLong()
    val days = entries.map { Instant.ofEpochMilli(it.playedAt).atZone(zone).toLocalDate() }.toSet()
    var bestStreak = 0L
    var run = 0L
    var cursor: LocalDate? = null
    for (day in days.sorted()) {
        run = if (cursor != null && day == cursor.plusDays(1)) run + 1 else 1
        if (run > bestStreak) bestStreak = run
        cursor = day
    }
    val loyal = stats.topArtists.firstOrNull()?.second?.toLong() ?: 0L
    return listOf(
        Triple("First play", minOf(stats.totalPlays.toLong(), 1L), 1L),
        Triple("100 plays", minOf(stats.totalPlays.toLong(), 100L), 100L),
        Triple("1,000 plays", minOf(stats.totalPlays.toLong(), 1_000L), 1_000L),
        Triple("10,000 plays", minOf(stats.totalPlays.toLong(), 10_000L), 10_000L),
        Triple("10 listening hours", minOf((stats.estimatedMinutes / 60).toLong(), 10L), 10L),
        Triple("100 listening hours", minOf((stats.estimatedMinutes / 60).toLong(), 100L), 100L),
        Triple("7-day streak", minOf(bestStreak, 7L), 7L),
        Triple("Night owl · 50 late plays", minOf(night, 50L), 50L),
        Triple("Early bird · 50 morning plays", minOf(early, 50L), 50L),
        Triple("Explorer · 100 songs", minOf(stats.uniqueSongs.toLong(), 100L), 100L),
        Triple("Loyal fan · 100 plays of one artist", minOf(loyal, 100L), 100L)
    )
}

// ---- Echo-style Stats page ----
// TopAppBar (back, Stats, Wrapped star, history), period chips (Continuous /
// Weeks / Months / Years + buckets), dismissible Wrapped banner, then ranked
// Songs / Artists / Albums rows of artwork cards with plays • time subtitles,
// and a shuffle FAB. Data is Jukebox's play history; durations resolve live
// via media info when a row doesn't carry one yet.

private enum class StatsMode(val label: String) {
    CONTINUOUS("Continuous"), WEEKS("Weeks"), MONTHS("Months"), YEARS("Years")
}

private data class PeriodBucket(val label: String, val fromMs: Long, val toMs: Long)

private fun buildPeriodBuckets(mode: StatsMode, firstPlayMs: Long, nowMs: Long): List<PeriodBucket> {
    val zone = ZoneId.systemDefault()
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val dayMs = 86_400_000L
    fun ms(zdt: java.time.ZonedDateTime) = zdt.toInstant().toEpochMilli()
    return when (mode) {
        StatsMode.CONTINUOUS -> listOf(
            PeriodBucket("1 week", nowMs - 7 * dayMs, nowMs),
            PeriodBucket("1 month", ms(now.minusMonths(1)), nowMs),
            PeriodBucket("3 months", ms(now.minusMonths(3)), nowMs),
            PeriodBucket("6 months", ms(now.minusMonths(6)), nowMs),
            PeriodBucket("1 year", ms(now.minusYears(1)), nowMs),
            PeriodBucket("All", 0L, nowMs)
        )
        StatsMode.WEEKS -> buildList {
            var end = now
            val first = if (firstPlayMs > 0) Instant.ofEpochMilli(firstPlayMs).atZone(zone) else now.minusWeeks(1)
            val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
            var guard = 0
            while (end.isAfter(first) && guard++ < 52) {
                val start = end.minusWeeks(1)
                add(PeriodBucket("${fmt.format(start)} - ${fmt.format(end.minusDays(1))}", ms(start), ms(end) - 1))
                end = start
            }
            if (isEmpty()) add(PeriodBucket("This week", ms(now.minusWeeks(1)), nowMs))
        }
        StatsMode.MONTHS -> buildList {
            var cursor = now.withDayOfMonth(1)
            val firstMonth = if (firstPlayMs > 0)
                Instant.ofEpochMilli(firstPlayMs).atZone(zone).withDayOfMonth(1) else cursor
            var guard = 0
            while (!cursor.isBefore(firstMonth) && guard++ < 24) {
                val label = if (cursor.year != now.year)
                    DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()).format(cursor)
                else DateTimeFormatter.ofPattern("MMM", Locale.getDefault()).format(cursor)
                add(PeriodBucket(label, ms(cursor), ms(cursor.plusMonths(1)) - 1))
                cursor = cursor.minusMonths(1)
            }
            if (isEmpty()) add(PeriodBucket("This month", ms(now.withDayOfMonth(1)), nowMs))
        }
        StatsMode.YEARS -> buildList {
            var cursor = now.withDayOfYear(1)
            val firstYear = if (firstPlayMs > 0)
                Instant.ofEpochMilli(firstPlayMs).atZone(zone).withDayOfYear(1) else cursor
            var guard = 0
            while (!cursor.isBefore(firstYear) && guard++ < 10) {
                add(PeriodBucket("${cursor.year}", ms(cursor), ms(cursor.plusYears(1)) - 1))
                cursor = cursor.minusYears(1)
            }
            if (isEmpty()) add(PeriodBucket("${now.year}", ms(now.withDayOfYear(1)), nowMs))
        }
    }
}

private data class StatSong(
    val videoId: String, val title: String, val artist: String, val thumb: String,
    val plays: Int, val durationMs: Long?, val albumBrowseId: String, val latestMs: Long
) {
    fun toSearchResult() = SearchResult(
        videoId = videoId, title = title, artist = artist, thumbnailUrl = thumb,
        albumBrowseId = albumBrowseId
    )
}

private data class StatArtist(val name: String, val plays: Int, val thumb: String, val totalMs: Long?)
private data class StatAlbum(val browseId: String, val title: String, val thumb: String, val plays: Int, val totalMs: Long?)

private fun fmtDurationMs(ms: Long?): String {
    if (ms == null || ms <= 0L) return ""
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun playsLabel(n: Int) = "$n time${if (n == 1) "" else "s"}"

private fun statSubtitle(plays: Int, totalMs: Long?): String =
    listOf(playsLabel(plays), fmtDurationMs(totalMs)).filter { it.isNotBlank() }.joinToString(" • ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    vm: PlayerViewModel? = null,
    onPlayDone: () -> Unit = {},
    onBrowseClick: (String, String) -> Unit = { _, _ -> }
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember(context) { JukeboxDatabase.getDatabase(context.applicationContext) }
    var entries by remember { mutableStateOf<List<PlayHistoryEntity>>(emptyList()) }
    LaunchedEffect(db) {
        db.playHistoryDao().observeAll().collect { entries = it }
    }

    var mode by remember { mutableStateOf(StatsMode.CONTINUOUS) }
    var chipIndex by remember { mutableStateOf(0) }
    var showWrapped by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<SearchResult?>(null) }
    val statsPrefs = remember(context) { context.getSharedPreferences("jukebox_stats", android.content.Context.MODE_PRIVATE) }
    var wrappedDismissed by remember { mutableStateOf(statsPrefs.getBoolean("wrapped_banner_dismissed", false)) }

    val firstPlayMs = entries.minOfOrNull { it.playedAt } ?: System.currentTimeMillis()
    val buckets = remember(mode, entries.size, firstPlayMs) {
        buildPeriodBuckets(mode, firstPlayMs, System.currentTimeMillis())
    }
    val safeIndex = chipIndex.coerceIn(0, (buckets.size - 1).coerceAtLeast(0))
    val bucket = buckets.getOrNull(safeIndex)
    val filtered = remember(entries, bucket) {
        val b = bucket ?: return@remember entries
        entries.filter { it.playedAt in b.fromMs..b.toMs }
    }

    // Live durations for rows that don't carry one yet (older history).
    var durations by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(filtered) {
        val ids = filtered.filter { it.durationMs == 0L }
            .map { it.videoId }.distinct().filter { it.isNotBlank() }.take(20)
        if (ids.isNotEmpty()) {
            val repo = SearchRepository()
            val found = HashMap<String, Long>()
            for (id in ids) {
                val d = runCatching { repo.getMediaInfo(id)?.lengthSeconds }.getOrNull()
                if (d != null && d > 0) found[id] = d * 1000
            }
            if (found.isNotEmpty()) durations = durations + found
        }
    }
    fun perPlayDuration(e: PlayHistoryEntity): Long? =
        e.durationMs.takeIf { it > 0 } ?: durations[e.videoId]

    val songs = remember(filtered, durations) {
        filtered.groupBy { it.videoId.ifBlank { it.title + "|" + it.artist } }.values.map { group ->
            val latest = group.maxByOrNull { it.playedAt } ?: group.first()
            val perPlay = group.firstOrNull { it.durationMs > 0 }?.durationMs ?: durations[latest.videoId]
            StatSong(
                videoId = latest.videoId,
                title = latest.title,
                artist = latest.artist,
                thumb = latest.thumbnailUrl.orEmpty(),
                plays = group.size,
                durationMs = perPlay,
                albumBrowseId = group.firstOrNull { it.albumBrowseId.isNotBlank() }?.albumBrowseId.orEmpty(),
                latestMs = latest.playedAt
            )
        }.sortedWith(compareByDescending<StatSong> { it.plays }.thenByDescending { it.latestMs })
    }
    val artists = remember(songs) {
        songs.filter { it.artist.isNotBlank() }
            .groupBy { it.artist }
            .map { (name, group) ->
                val total = if (group.all { it.durationMs != null }) {
                    group.sumOf { it.plays * (it.durationMs ?: 0L) }
                } else null
                StatArtist(name, group.sumOf { it.plays }, group.maxByOrNull { it.latestMs }?.thumb.orEmpty(), total)
            }
            .sortedByDescending { it.plays }
    }
    val albumGroups = remember(songs) {
        songs.filter { it.albumBrowseId.isNotBlank() }.groupBy { it.albumBrowseId }
    }
    var albumTitles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(albumGroups.keys) {
        if (albumGroups.isEmpty()) return@LaunchedEffect
        val repo = SearchRepository()
        val found = HashMap<String, String>()
        for (id in albumGroups.keys.take(5)) {
            val t = runCatching { repo.getDetail(id).title }.getOrNull()
            if (!t.isNullOrBlank()) found[id] = t
        }
        if (found.isNotEmpty()) albumTitles = albumTitles + found
    }
    val albums = remember(albumGroups, albumTitles) {
        albumGroups.map { (browseId, group) ->
            val total = if (group.all { it.durationMs != null }) {
                group.sumOf { it.plays * (it.durationMs ?: 0L) }
            } else null
            StatAlbum(
                browseId = browseId,
                title = albumTitles[browseId] ?: "Album",
                thumb = group.maxByOrNull { it.latestMs }?.thumb.orEmpty(),
                plays = group.sumOf { it.plays },
                totalMs = total
            )
        }.sortedByDescending { it.plays }
    }

    fun totalMsFor(list: List<PlayHistoryEntity>): Long =
        list.sumOf { perPlayDuration(it) ?: (AVERAGE_TRACK_SECONDS * 1000L) }
    fun hasExactDurations(list: List<PlayHistoryEntity>): Boolean =
        list.all { perPlayDuration(it) != null }

    val periodLabel = bucket?.label ?: "All time"
    val year = remember { LocalDate.now().year }

    fun shareWrappedText(): String {
        val totalMs = totalMsFor(filtered)
        return buildString {
            appendLine("My Jukebox Wrapped — $periodLabel")
            appendLine("Plays: ${filtered.size} · Songs: ${songs.size} · Artists: ${artists.size} · Albums: ${albums.size}")
            appendLine("About ${totalMs / 60_000} minutes of listening")
            artists.firstOrNull()?.let { appendLine("Top artist: ${it.name} (${it.plays}×)") }
            songs.firstOrNull()?.let { appendLine("Top song: ${it.title} (${it.plays}×)") }
            albums.firstOrNull()?.let { appendLine("Top album: ${it.title} (${it.plays}×)") }
        }
    }
    fun shareWrapped() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareWrappedText())
        }
        context.startActivity(Intent.createChooser(intent, "Share Wrapped"))
    }

    if (showWrapped) {
        WrappedScreen(
            onBack = { showWrapped = false },
            periodLabel = periodLabel,
            filtered = filtered,
            songs = songs,
            artists = artists,
            albums = albums,
            totalMs = totalMsFor(filtered),
            exactDurations = hasExactDurations(filtered),
            onShare = { shareWrapped() },
            onPlaySong = { song ->
                val item = song.toSearchResult()
                if (vm != null) {
                    if (song.videoId == vm.currentVideoId) vm.togglePlay() else vm.startRadioFrom(item)
                    onPlayDone()
                }
            },
            onOpenArtist = { artist ->
                scope.launch {
                    val repo = SearchRepository()
                    val bid = runCatching {
                        repo.search(artist.name, SearchRepository.SearchFilter.ARTISTS)
                            .items.firstOrNull()?.browseId
                    }.getOrNull().orEmpty()
                    if (bid.isNotBlank()) onBrowseClick(bid, artist.name)
                }
            },
            onOpenAlbum = { album -> onBrowseClick(album.browseId, album.title) }
        )
        menuFor?.let { song ->
            SongMenuSheet(
                song = song,
                isDownloaded = JukeboxDownloads.isDownloaded(song.videoId),
                onDismiss = { menuFor = null },
                onPlayNext = { vm?.playNext(song); menuFor = null },
                onAddToQueue = { vm?.addToQueue(song); menuFor = null },
                onStartRadio = { vm?.startRadioFrom(song); menuFor = null; onPlayDone() },
                onShare = { menuFor = null; scope.launch { Odesli.share(context, song) } },
                onDownload = { JukeboxDownloads.enqueue(song); menuFor = null }
            )
        }
        return
    }

    val listState = rememberLazyListState()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatChunkyIconBox(Icons.Filled.ArrowBack, "Back") { onBack() }
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    SectionBanner(title = "Stats", isFirst = true)
                }
                Spacer(modifier = Modifier.width(10.dp))
                StatChunkyIconBox(Icons.Filled.Star, "Wrapped") { showWrapped = true }
                Spacer(modifier = Modifier.width(8.dp))
                StatChunkyIconBox(Icons.Filled.History, "Listening activity") { showHistory = true }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    bottom = 24.dp + LocalBarsBottomPadding.current
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "chips") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            StatsMode.entries.forEach { option ->
                                StatChip(option.label, selected = mode == option) {
                                    mode = option
                                    chipIndex = 0
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            buckets.forEachIndexed { index, bucket ->
                                StatChip(bucket.label, selected = safeIndex == index) {
                                    chipIndex = index
                                }
                            }
                        }
                    }
                }

                if (entries.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Play something first — stats and your Wrapped appear here",
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    if (!wrappedDismissed) {
                        item(key = "wrapped_banner") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))))
                                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                                    .clickable { showWrapped = true }
                                    .padding(16.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "$year REPLAY",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.2.sp,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            "Your Year in Music",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            "Tap to explore your top songs, artists & stats",
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            wrappedDismissed = true
                                            statsPrefs.edit().putBoolean("wrapped_banner_dismissed", true).apply()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Dismiss",
                                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "songs") {
                        SectionBanner(title = "${songs.size} SONGS", isFirst = false)
                        LazyRow(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(songs, key = { _, s -> s.videoId.ifBlank { s.title } }) { index, song ->
                                val isActive = vm != null && song.videoId == vm.currentVideoId
                                StatArtCard(
                                    title = "${index + 1}. ${song.title}",
                                    subtitle = statSubtitle(song.plays, song.durationMs?.times(song.plays)),
                                    thumbUrl = song.thumb,
                                    isActive = isActive,
                                    isPlaying = vm?.isPlaying == true && isActive,
                                    onClick = {
                                        if (vm != null) {
                                            if (isActive) vm.togglePlay()
                                            else {
                                                vm.startRadioFrom(song.toSearchResult())
                                                onPlayDone()
                                            }
                                        }
                                    },
                                    onLongClick = { menuFor = song.toSearchResult() }
                                )
                            }
                        }
                    }

                    item(key = "artists") {
                        SectionBanner(title = "${artists.size} ARTISTS", isFirst = false)
                        LazyRow(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(artists, key = { _, a -> a.name }) { index, artist ->
                                StatArtCard(
                                    title = "${index + 1}. ${artist.name}",
                                    subtitle = statSubtitle(artist.plays, artist.totalMs),
                                    thumbUrl = artist.thumb,
                                    isActive = false,
                                    isPlaying = false,
                                    onClick = {
                                        scope.launch {
                                            val repo = SearchRepository()
                                            val bid = runCatching {
                                                repo.search(artist.name, SearchRepository.SearchFilter.ARTISTS)
                                                    .items.firstOrNull()?.browseId
                                            }.getOrNull().orEmpty()
                                            if (bid.isNotBlank()) onBrowseClick(bid, artist.name)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    item(key = "albums") {
                        SectionBanner(title = "${albums.size} ALBUMS", isFirst = false)
                        if (albums.isNotEmpty()) {
                            LazyRow(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                itemsIndexed(albums, key = { _, a -> a.browseId }) { index, album ->
                                    StatArtCard(
                                        title = "${index + 1}. ${album.title}",
                                        subtitle = statSubtitle(album.plays, album.totalMs),
                                        thumbUrl = album.thumb,
                                        isActive = false,
                                        isPlaying = false,
                                        onClick = { onBrowseClick(album.browseId, album.title) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (songs.isNotEmpty() && listState.firstVisibleItemIndex == 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp + LocalBarsBottomPadding.current)
                    .size(52.dp)
            ) {
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(x = 4.dp, y = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                        .clickable {
                            val shuffled = songs.map { it.toSearchResult() }.shuffled()
                            val first = shuffled.firstOrNull()
                            if (vm != null && first != null) {
                                vm.playFromHere(first, shuffled.drop(1))
                                onPlayDone()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Shuffle top songs",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }

    menuFor?.let { song ->
        SongMenuSheet(
            song = song,
            isDownloaded = JukeboxDownloads.isDownloaded(song.videoId),
            onDismiss = { menuFor = null },
            onPlayNext = { vm?.playNext(song); menuFor = null },
            onAddToQueue = { vm?.addToQueue(song); menuFor = null },
            onStartRadio = { vm?.startRadioFrom(song); menuFor = null; onPlayDone() },
            onShare = { menuFor = null; scope.launch { Odesli.share(context, song) } },
            onDownload = { JukeboxDownloads.enqueue(song); menuFor = null }
        )
    }

    if (showHistory) {
        ChunkyWindow(title = "Listening activity", onDismissRequest = { showHistory = false }, scrollContent = true) {
            Column {
                ActivityRow("Period", periodLabel)
                ActivityRow("Plays in period", "${filtered.size}")
                ActivityRow(
                    "Listening time",
                    "~${fmtDurationMs(totalMsFor(filtered))}" + if (hasExactDurations(filtered)) "" else " (approx.)"
                )
                ActivityRow("All-time plays", "${entries.size}")
                ActivityRow(
                    "All-time listening",
                    "~${fmtDurationMs(totalMsFor(entries))}" + if (hasExactDurations(entries)) "" else " (approx.)"
                )
                ActivityRow("Unique songs", "${songs.size}")
                ActivityRow("Unique artists", "${artists.size}")
                ActivityRow("Unique albums", "${albums.size}")
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    "RECENT PLAYS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    Text(
                        "No plays in this period yet.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                } else {
                    val fmt = remember { DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault()) }
                    filtered.take(15).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    entry.artist,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                            }
                            Text(
                                fmt.format(Instant.ofEpochMilli(entry.playedAt).atZone(ZoneId.systemDefault())),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                ChunkyAction(
                    label = "Close",
                    color = MaterialTheme.colorScheme.surface,
                    onClick = { showHistory = false }
                )
            }
        }
    }
}

@Composable
private fun StatChunkyIconBox(icon: ImageVector, description: String, onClick: () -> Unit) {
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
            Icon(
                icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StatChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val glassOn = glassEnabled()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50), surfaceTint = if (selected) glassIndicatorTint() else null) else Modifier.background(if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface))
            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onTertiary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatArtCard(
    title: String,
    subtitle: String,
    thumbUrl: String,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val glassOn = glassEnabled()
    Column(modifier = Modifier.width(124.dp)) {
        Box(modifier = Modifier.size(124.dp)) {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 4.dp, y = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
                contentAlignment = Alignment.Center
            ) {
            AsyncImage(
                model = thumbUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            title,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            subtitle,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun ActivityRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun WrappedScreen(
    onBack: () -> Unit,
    periodLabel: String,
    filtered: List<PlayHistoryEntity>,
    songs: List<StatSong>,
    artists: List<StatArtist>,
    albums: List<StatAlbum>,
    totalMs: Long,
    exactDurations: Boolean,
    onShare: () -> Unit,
    onPlaySong: (StatSong) -> Unit,
    onOpenArtist: (StatArtist) -> Unit,
    onOpenAlbum: (StatAlbum) -> Unit
) {
    val glassOn = glassEnabled()
    val allStats = remember(filtered) { computeListeningStats(filtered) }
    val achievements = remember(filtered) { computeAchievements(filtered, allStats) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                "Wrapped",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp + LocalBarsBottomPadding.current),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(20.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(20.dp))
                        .padding(20.dp)
                ) {
                    Column {
                        Text(
                            periodLabel.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "${filtered.size} plays",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "~${fmtDurationMs(totalMs)} of music" + if (exactDurations) "" else " (approx.)",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${songs.size} songs · ${artists.size} artists · ${albums.size} albums",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                        )
                    }
                }
            }
            if (songs.isNotEmpty()) {
                item {
                    StatCard(title = "Top songs") {
                        songs.take(5).forEachIndexed { index, song ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onPlaySong(song) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = song.thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${index + 1}. ${song.title}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        song.artist,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                    )
                                }
                                Text(
                                    "${song.plays}×",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
            if (artists.isNotEmpty()) {
                item {
                    StatCard(title = "Top artists") {
                        artists.take(5).forEachIndexed { index, artist ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onOpenArtist(artist) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = artist.thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    "${index + 1}. ${artist.name}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${artist.plays}×",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item {
                    StatCard(title = "Top albums") {
                        albums.take(5).forEachIndexed { index, album ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onOpenAlbum(album) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = album.thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    "${index + 1}. ${album.title}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${album.plays}×",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
            item {
                StatCard(title = "Achievements") {
                    val unlocked = achievements.count { it.second >= it.third }
                    Text(
                        "$unlocked of ${achievements.size} unlocked",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    achievements.forEach { (name, progress, target) ->
                        val done = progress >= target
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (done) "★" else "☆",
                                fontSize = 16.sp,
                                color = if (done) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                name,
                                fontSize = 14.sp,
                                fontWeight = if (done) FontWeight.Black else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onBackground.copy(
                                    alpha = if (done) 1f else 0.55f
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "$progress/$target",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
            item {
                ChunkyAction(
                    label = "Share Wrapped",
                    color = MaterialTheme.colorScheme.primary,
                    onClick = onShare
                )
            }
        }
    }
}

private fun plural(count: Int, word: String) = if (count == 1) word else "${word}s"

@Composable
private fun StatCard(
    title: String,
    content: @Composable () -> Unit
) {
    val glassOn = glassEnabled()
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = Modifier.fillMaxWidth()) {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(if (glassOn) Modifier.lightweightGlassSurface(shape) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, shape)
                .padding(14.dp)
        ) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun StatRow(rank: Int, title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$rank",
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(24.dp)
        )
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            value,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

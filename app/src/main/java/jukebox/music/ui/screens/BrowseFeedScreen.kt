package jukebox.music.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import jukebox.music.data.GenreSection
import jukebox.music.data.SearchRepository
import jukebox.music.data.models.HomeCard
import jukebox.music.data.models.HomeFeed
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

/**
 * YouTube Music's Podcasts home. Shows open into the usual album/detail page
 * (podcast show pages carry an MPSP browseId, which SearchRepository resolves
 * to episode rows); episodes and any playable cards start playback directly.
 */
@Composable
fun PodcastsScreen(
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onBrowseClick: (String, String) -> Unit = { _, _ -> },
    onPlayDone: () -> Unit = {}
) {
    val repo = remember { SearchRepository() }
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    LaunchedEffect(Unit) {
        feed = repo.podcastHome()
    }
    BrowseFeedScaffold(
        title = "Podcasts",
        subtitle = "Browse shows from YouTube Music · search with the Podcasts filter",
        feed = feed,
        vm = vm,
        onBack = onBack,
        onBrowseClick = onBrowseClick,
        onPlayDone = onPlayDone
    )
}

/** YouTube Music Charts: video charts, regional picks and top artists. */
@Composable
fun ChartsScreen(
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onBrowseClick: (String, String) -> Unit = { _, _ -> },
    onPlayDone: () -> Unit = {},
    onOpenMoods: (() -> Unit)? = null
) {
    val repo = remember { SearchRepository() }
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    LaunchedEffect(Unit) {
        feed = repo.charts()
    }
    BrowseFeedScaffold(
        title = "Charts",
        subtitle = "What's trending on YouTube Music",
        feed = feed,
        vm = vm,
        onBack = onBack,
        onBrowseClick = onBrowseClick,
        onPlayDone = onPlayDone,
        onOpenMoods = onOpenMoods
    )
}

/** YouTube Music moods & genres: tap a mood to play its mix (Echo's MoodAndGenres). */
@Composable
fun MoodsScreen(
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onBrowseClick: (String, String) -> Unit = { _, _ -> },
    onPlayDone: () -> Unit = {}
) {
    val glassOn = glassEnabled()
    val repo = remember { SearchRepository() }
    val scope = rememberCoroutineScope()
    var sections by remember { mutableStateOf<List<GenreSection>?>(null) }
    LaunchedEffect(Unit) {
        sections = runCatching { repo.moodAndGenresSections() }.getOrNull() ?: emptyList()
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
            Box(modifier = Modifier.weight(1f)) {
                SectionBanner(title = "Moods & genres", isFirst = true)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Tap a mood to play its mix",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        val current = sections
        when {
            current == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.tertiary)
            }
            current.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Nothing to show right now — check your connection and try again",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current)
            ) {
                current.forEachIndexed { sectionIndex, section ->
                    section.title?.let { title ->
                        item(key = "mood-title-$sectionIndex") {
                            SectionBanner(title = title, isFirst = false)
                        }
                    }
                    itemsIndexed(section.items.chunked(2), key = { rowIndex, row ->
                        "mood-$sectionIndex-$rowIndex-${row.first().browseId}-${row.first().params}-${row.first().title}"
                    }) { _, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { item ->
                                val stripe = if (item.stripeColor != 0L) Color(item.stripeColor.toInt())
                                else MaterialTheme.colorScheme.tertiary
                                Box(modifier = Modifier.weight(1f)) {
                                    if (!glassOn) {
                                        Box(
                                            modifier = Modifier
                                                .offset(x = 3.dp, y = 3.dp)
                                                .fillMaxWidth()
                                                .height(64.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.outline)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(64.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(stripe)
                                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                                            .clickable {
                                                scope.launch {
                                                    val feed = runCatching {
                                                        repo.genreTracks(
                                                            item.browseId.ifBlank { "FEmusic_moods_and_genres_category" },
                                                            item.params
                                                        )
                                                    }.getOrNull()
                                                    val first = feed?.cards?.firstOrNull { it.isSong }
                                                    if (first != null) {
                                                        vm.playYouTubeSong(
                                                            first.videoId,
                                                            first.title,
                                                            first.subtitle,
                                                            first.thumbnailUrl,
                                                            isPodcastEpisode = first.isPodcastEpisode
                                                        )
                                                        onPlayDone()
                                                    }
                                                }
                                            }
                                            .padding(12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            item.title,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            color = if (stripe.luminance() > 0.5f) Color(0xFF141414) else Color.White
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseFeedScaffold(
    title: String,
    subtitle: String,
    feed: HomeFeed?,
    vm: PlayerViewModel,
    onBack: () -> Unit,
    onBrowseClick: (String, String) -> Unit,
    onPlayDone: () -> Unit,
    onOpenMoods: (() -> Unit)? = null
) {
    val glassOn = glassEnabled()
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
            Box(modifier = Modifier.weight(1f)) {
                SectionBanner(title = title, isFirst = true)
            }
            if (onOpenMoods != null) {
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(50))
                        .clickable { onOpenMoods() }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        "Moods",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            subtitle,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        val current = feed
        when {
            current == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.tertiary)
            }
            current.sections.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Nothing to show right now — check your connection and try again",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current)
            ) {
                current.sections.forEachIndexed { sectionIndex, section ->
                    item(key = "title-$sectionIndex") {
                        SectionBanner(title = section.title, isFirst = sectionIndex == 0)
                    }
                    item(key = "row-$sectionIndex") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(
                                section.cards,
                                key = { i, _ -> "$sectionIndex-$i-${section.title}" }
                            ) { _, card ->
                                BrowseCard(
                                    card = card,
                                    isPlaying = card.isSong && card.videoId == vm.currentVideoId,
                                    onClick = {
                                        if (card.isSong) {
                                            vm.playYouTubeSong(
                                                card.videoId,
                                                card.title,
                                                card.subtitle,
                                                card.thumbnailUrl,
                                                isPodcastEpisode = card.isPodcastEpisode
                                            )
                                            onPlayDone()
                                        } else if (card.browseId.isNotBlank()) {
                                            onBrowseClick(card.browseId, card.title)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseCard(
    card: HomeCard,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Box(modifier = Modifier.width(150.dp).padding(end = 4.dp, bottom = 4.dp)) {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = 4.dp, start = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = if (isPlaying) glassIndicatorTint() else null) else Modifier.background(if (isPlaying) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
                    .border(if (glassOn) GlassEdgeWidth else 2.5.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (card.thumbnailUrl.isBlank()) {
                    Text(
                        card.title.firstOrNull()?.uppercase() ?: "♪",
                        fontWeight = FontWeight.Black,
                        fontSize = 30.sp,
                        color = MaterialTheme.colorScheme.onTertiary
                    )
                } else {
                    AsyncImage(
                        model = card.thumbnailUrl,
                        contentDescription = card.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                card.title,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2
            )
            Text(
                card.subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                maxLines = 2
            )
        }
    }
}

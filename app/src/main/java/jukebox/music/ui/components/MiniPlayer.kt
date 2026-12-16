package jukebox.music.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.MiniPlayerStyle
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.viewmodel.PlayerViewModel

// ponytail: extracted from MainActivity verbatim so the call site stays one line
@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val artUrl = vm.currentSong()?.thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: "https://i.ytimg.com/vi/${vm.currentVideoId}/mqdefault.jpg".takeIf {
            vm.currentVideoId.isNotBlank() && !vm.currentVideoId.startsWith("local:")
        }
    MiniPlayerCard(
        title = vm.currentSongTitle,
        artist = vm.currentArtist.ifBlank { "Unknown artist" },
        artUrl = artUrl,
        playing = vm.isPlaying,
        // Fraction feeds the Nothing dotted progress line; null under every
        // other palette, where the bar stays progress-free as before.
        progress = if (vm.durationMs > 0L) {
            (vm.positionMs.toFloat() / vm.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        },
        style = PlayerAppearancePrefs.miniPlayerStyle,
        onOpen = onOpen,
        onPrevious = { vm.previous() },
        onPlayPause = { vm.togglePlay() },
        onNext = { vm.next() },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/**
 * The mini player shell, separated from [PlayerViewModel] so Settings can show
 * a true live preview of every surface instead of a static mock.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayerCard(
    title: String,
    artist: String,
    artUrl: String?,
    playing: Boolean,
    style: MiniPlayerStyle,
    progress: Float? = null,
    onOpen: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    previewArtwork: Boolean = false
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val (playFill, playInk) = playerButtonColors()
    val shape = RoundedCornerShape(16.dp)
    // True liquid glass (Echo-style): the bar samples the captured app
    // backdrop through RenderEffect blur/saturation/lens. Never in previews:
    // the settings preview lives inside the captured layer and would sample
    // itself. Below API 31 or without a captured backdrop it falls back to
    // the painted wash.
    val useGlass = !previewArtwork &&
        style == MiniPlayerStyle.LIQUID_GLASS &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        LocalLiquidBackdrop.current != null

    Box(modifier = modifier) {
        // 3D Shadow Layer
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outline)
        )
        // Main Bar — the chosen mini-player paint sits under a real control row.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(shape)
                .then(if (useGlass) Modifier.liquidGlassSurface(shape) else Modifier)
        ) {
            if (!useGlass) {
                PlayerBackdrop(
                    style = style.backgroundStyle(),
                    artUrl = if (previewArtwork) null else artUrl,
                    modifier = Modifier.fillMaxSize(),
                    compact = true
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Art
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiary)
                        .border(3.dp, BorderBlack, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewArtwork) {
                        PreviewArtwork()
                    } else if (!artUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = artUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = { MiniLetter(title) },
                            error = { MiniLetter(title) }
                        )
                    } else {
                        MiniLetter(title)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        maxLines = 1,
                        color = onSurface,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        artist,
                        fontSize = 11.sp,
                        maxLines = 1,
                        color = onSurface,
                        modifier = Modifier.basicMarquee()
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                // Square stamp: the same 16dp radius and 3dp ink border as the
                // full player, so the two screens cannot drift apart.
                ChunkyPlayButton(
                    playing = playing,
                    onClick = onPlayPause,
                    size = 44.dp,
                    fill = playFill,
                    contentColor = playInk,
                    shadowOffset = 3.dp
                )
                IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            // Nothing's dotted progress rides the bar's bottom edge (drawn only
            // when a progress fraction was supplied and Nothing is active).
            if (progress != null && !previewArtwork && isNothingTheme()) {
                NothingMiniProgress(
                    progress = progress,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                )
            }
            // Draw the ink frame last: PlayerBackdrop fills the node, so a border
            // declared on the parent would be painted under the artwork wash.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(3.dp, BorderBlack, shape)
            )
        }
    }
}

@Composable
private fun MiniLetter(title: String) {
    Text(
        title.firstOrNull()?.uppercase() ?: "?",
        fontWeight = FontWeight.Black,
        fontSize = 18.sp,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/** Palette-painted stand-in art for the Settings preview card. */
@Composable
private fun PreviewArtwork() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                        MaterialTheme.colorScheme.secondary
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "J",
            fontWeight = FontWeight.Black,
            fontSize = 20.sp,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}

/** Live mini-player preview used by Appearance → Player. */
@Composable
fun MiniPlayerStylePreview(style: MiniPlayerStyle) {
    MiniPlayerCard(
        title = "Midnight Drive",
        artist = "Jukebox",
        artUrl = null,
        playing = true,
        style = style,
        onOpen = {},
        onPrevious = {},
        onPlayPause = {},
        onNext = {},
        previewArtwork = true
    )
}

@Composable
fun MiniPlayerPreview() {
    JukeboxTheme(darkTheme = false) {
        MiniPlayer(vm = PlayerViewModel(), onOpen = {})
    }
}

@Composable
fun MiniPlayerPreviewAmoled() {
    JukeboxTheme(darkTheme = true, paletteId = "amoled") {
        MiniPlayer(vm = PlayerViewModel(), onOpen = {})
    }
}

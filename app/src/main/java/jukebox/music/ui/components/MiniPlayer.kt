package jukebox.music.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import androidx.compose.ui.input.pointer.pointerInput
import jukebox.music.data.KatePlayerPrefs
import jukebox.music.data.MiniPlayerStyle
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.viewmodel.PlayerViewModel

// ponytail: extracted from MainActivity verbatim so the call site stays one line
@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit, embedded: Boolean = false, inline: Boolean = false) {
    val miniDragX = remember { Animatable(0f) }
    val miniDragY = remember { Animatable(0f) }
    val miniScope = rememberCoroutineScope()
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
        // The Mini glass toggle (under Liquid Glass) decides the paint; the
        // stored mini style is kept in sync by Settings for previews/backups.
        style = if (PlayerAppearancePrefs.liquidMiniEffective) {
            MiniPlayerStyle.LIQUID_GLASS
        } else {
            MiniPlayerStyle.DEFAULT
        },
        onOpen = onOpen,
        embedded = embedded,
        inline = inline,
        onPrevious = { vm.previous() },
        onPlayPause = { vm.togglePlay() },
        onNext = { vm.next() },
        visualizerStrip = KatePlayerPrefs.VIS_PLACE_MINI in KatePlayerPrefs.visualizerPlacements,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (embedded) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            // Kate mini gestures with finger-follow: the card tracks the
            // finger while dragging and springs back (or exits/skips past
            // the threshold) on release.
            .graphicsLayer { translationX = miniDragX.value; translationY = miniDragY.value }
            .pointerInput(vm, embedded) {
                if (embedded) {
                    // Docked pull: flick up into the full player.
                    var totalUp = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalUp = 0f },
                        onDragEnd = { if (totalUp < -48.dp.toPx()) onOpen() },
                        onDragCancel = { totalUp = 0f },
                        onVerticalDrag = { change, amount ->
                            totalUp += amount
                            if (totalUp < -12.dp.toPx()) change.consume()
                        }
                    )
                } else {
                // Density-relative thresholds (Kate converts with density).
                val skipThresholdPx = 56.dp.toPx()
                val slopPx = 12.dp.toPx()
                var totalX = 0f
                var totalY = 0f
                detectDragGestures(
                    onDragStart = { totalX = 0f; totalY = 0f },
                    onDragEnd = {
                        val adx = kotlin.math.abs(totalX)
                        val ady = kotlin.math.abs(totalY)
                        val tx = totalX
                        val ty = totalY
                        miniScope.launch {
                            when {
                                KatePlayerPrefs.miniSwipeDismiss && ty > skipThresholdPx && ty > adx -> {
                                    miniDragY.animateTo(300.dp.toPx(), tween(180))
                                    vm.dismissMiniPlayer()
                                    miniDragY.snapTo(0f)
                                }
                                KatePlayerPrefs.miniSwipeSkip && adx > skipThresholdPx && adx > ady -> {
                                    miniDragX.animateTo(if (tx > 0f) size.width.toFloat() else -size.width.toFloat(), tween(150))
                                    if (tx > 0f) vm.previous() else vm.next()
                                    miniDragX.snapTo(0f)
                                }
                                else -> {
                                    miniDragX.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 400f))
                                    miniDragY.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 400f))
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        totalX = 0f; totalY = 0f
                        miniScope.launch {
                            miniDragX.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 400f))
                            miniDragY.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 400f))
                        }
                    },
                    onDrag = { change, amount ->
                        totalX += amount.x
                        totalY += amount.y
                        if (kotlin.math.abs(totalX) + kotlin.math.abs(totalY) > slopPx) {
                            change.consume()
                            val cx = totalX
                            val cy = totalY.coerceAtLeast(0f)
                            miniScope.launch {
                                miniDragX.snapTo(cx)
                                miniDragY.snapTo(cy)
                            }
                        }
                    }
                )
                }
            }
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
    previewArtwork: Boolean = false,
    visualizerStrip: Boolean = false,
    // Docked inside the glass bar's merged surface: no container paint,
    // shadow or frame of its own, plain transport icons, pull-up to open.
    embedded: Boolean = false,
    // Folded-bar inline density: narrower art, title only, no previous.
    inline: Boolean = false
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val (playFill, playInk) = playerButtonColors()
    val shape = RoundedCornerShape(16.dp)
    // True liquid glass (Echo-style): the bar samples the captured app
    // backdrop through RenderEffect blur/saturation/lens. Never in previews:
    // the settings preview lives inside the captured layer and would sample
    // itself. Below API 31 or without a captured backdrop it falls back to
    // the painted wash.
    // The explicit mini style wins: Default stays chunky even when the
    // app-wide liquid-glass toggle is on (that toggle drives nav/windows).
    val useGlass = !embedded && !previewArtwork &&
        style == MiniPlayerStyle.LIQUID_GLASS &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        LocalLiquidBackdrop.current != null
    // Plain (no container paint) only when embedded in the glass bar;
    // standalone DEFAULT keeps the chunky 3D paint (glass off = chunky back).
    val plainPaint = embedded
    val barShape = if (useGlass || embedded) RoundedCornerShape(percent = 50) else shape
    // The glass pill rides taller than the chunky card (64dp): at Laya's bar
    // proportions the glass mini read small next to the tab pill.
    val barHeight = if (useGlass) 72.dp else 64.dp

    Box(modifier = modifier) {
        if (!useGlass && !plainPaint) {
            // 3D Shadow Layer
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        // Main Bar — the chosen mini-player paint sits under a real control row.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .then(
                    // Light-theme lift for the solid off-mode pill (Laya's
                    // lightBarLift): soft shadow so a white bar reads on a
                    // white page. Glass/embedded surfaces carry their own.
                    if (!embedded && !useGlass && plainPaint &&
                        MaterialTheme.colorScheme.surface.luminance() > 0.5f
                    ) Modifier.shadow(
                        10.dp, barShape, clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.10f),
                        spotColor = Color.Black.copy(alpha = 0.16f)
                    )
                    else Modifier
                )
                .clip(barShape)
                .then(
                    when {
                        embedded -> Modifier
                        useGlass -> Modifier.liquidGlassSurface(barShape)
                            .border(GlassEdgeWidth, GlassEdgeColor, barShape)
                        else -> Modifier
                    }
                )
        ) {
            if (!useGlass && !plainPaint) {
                PlayerBackdrop(
                    style = style.backgroundStyle(),
                    artUrl = if (previewArtwork) null else artUrl,
                    modifier = Modifier.fillMaxSize(),
                    compact = true
                )
            }
            if (visualizerStrip && !previewArtwork) {
                // Full-bar backdrop: bars rise from the bar's bottom edge
                // behind the content (Kate mini placement, slightly stronger).
                AudioVisualizer(
                    modifier = Modifier.matchParentSize(),
                    alpha = 0.35f,
                    playing = playing,
                    placement = KatePlayerPrefs.VIS_PLACE_MINI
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
                        .size(if (inline) 40.dp else if (useGlass) 56.dp else 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiary)
                        .then(
                            if (!useGlass && !plainPaint) Modifier.border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                            else Modifier
                        ),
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
                Spacer(modifier = Modifier.width(if (inline) 8.dp else 12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontWeight = FontWeight.Black,
                        fontSize = if (inline) 12.sp else 14.sp,
                        maxLines = 1,
                        color = onSurface,
                        modifier = Modifier.basicMarquee()
                    )
                    if (!inline) {
                        Text(
                            artist,
                            fontSize = 11.sp,
                            maxLines = 1,
                            color = onSurface,
                            modifier = Modifier.basicMarquee()
                        )
                    }
                }
                if (!inline) {
                    IconButton(onClick = onPrevious, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            tint = onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (plainPaint) {
                    // Docked / solid-pill modes: plain transport glyph, like
                    // the prev/next buttons either side of it.
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(40.dp)) {
                        Icon(
                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    // Square stamp: the same 16dp radius and 3dp ink border as the
                    // full player, so the two screens cannot drift apart.
                    ChunkyPlayButton(
                        playing = playing,
                        onClick = onPlayPause,
                        size = if (useGlass) 52.dp else 44.dp,
                        fill = playFill,
                        contentColor = playInk,
                        shadowOffset = 3.dp,
                        glassSurface = useGlass
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            // No dotted progress/time line under Nothing in the mini player
            // (removed by request; Echo shows none there either).
            // Draw the ink frame last: PlayerBackdrop fills the node, so a border
            // declared on the parent would be painted under the artwork wash.
            // Glass capsule: no frame at all — the rimless edge is the glass
            // highlight/scrim, and the offset shadow above already drops too.
            if (!useGlass && !plainPaint) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(3.dp, BorderBlack, shape)
                )
            }
        }
    }
}

@Composable
private fun MiniLetter(title: String) {
    Text(
        title.firstOrNull()?.uppercase() ?: "?",
        fontWeight = FontWeight.Black,
        fontSize = 18.sp,
        color = MaterialTheme.colorScheme.onTertiary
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

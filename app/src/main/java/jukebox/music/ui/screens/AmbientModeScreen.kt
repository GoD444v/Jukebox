package jukebox.music.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.compose.AsyncImage
import jukebox.music.data.AppSettings
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.ui.theme.paletteById
import jukebox.music.viewmodel.PlayerViewModel
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import android.graphics.Matrix
import android.view.TextureView
import jukebox.music.data.CanvasProvider
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ambient mode, Echo's layout: a landscape row — artwork (plus optional
 * title/artist) on the left, synced lyrics filling the right half. Forces
 * sensor-landscape while open and restores the previous orientation on exit.
 * Jukebox keeps its chunky palette styling and its transport controls, which
 * sit under the lyrics half when enabled.
 */
@Composable
fun AmbientModeScreen(
    vm: PlayerViewModel,
    onExit: () -> Unit
) {
    val glassOn = glassEnabled()
    val view = LocalView.current
    val context = LocalContext.current
    val pal = paletteById(ThemeStore.paletteId)
    val showArt by AppSettings.ambientShowArt.state.collectAsState()
    val showTitle by AppSettings.ambientShowTitle.state.collectAsState()
    val showArtist by AppSettings.ambientShowArtist.state.collectAsState()
    val showLyrics by AppSettings.ambientShowLyrics.state.collectAsState()
    val showControls by AppSettings.ambientShowControls.state.collectAsState()
    val showClock by AppSettings.ambientShowClock.state.collectAsState()
    val glow by AppSettings.ambientGlow.state.collectAsState()

    BackHandler(onBack = onExit)

    DisposableEffect(Unit) {
        val previousKeepOn = view.keepScreenOn
        view.keepScreenOn = true
        val activity = context as? Activity
        // Echo: ambient is a landscape dock surface. Remember the caller's
        // orientation and put it back on dispose.
        val originalOrientation =
            activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = previousKeepOn
            activity?.requestedOrientation = originalOrientation
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val lyrics by vm.lyrics.collectAsState()
    val lyricIndex by vm.lyricIndex.collectAsState()
    val prevLine = lyrics?.lines?.getOrNull(lyricIndex - 1)?.text
    val activeLine = lyrics?.lines?.getOrNull(lyricIndex)?.text
    val nextLine = lyrics?.lines?.getOrNull(lyricIndex + 1)?.text

    val clockText by produceState(initialValue = currentClock()) {
        while (true) {
            value = currentClock()
            delay(15_000L)
        }
    }

    val currentSongItem = vm.currentSong()
    val art = currentSongItem?.thumbnailUrl.orEmpty()
    // Hi-res ladder (googleusercontent resize / maxresdefault first) — the
    // raw queue thumbnail tops out ~544px and read as blurry full-screen.
    val artUrls = artUrls(currentSongItem?.videoId.orEmpty(), currentSongItem?.thumbnailUrl)
    // Echo-style canvas: a looping artist clip behind Ambient when the
    // manifest has one for this song; null keeps the artwork glow below.
    val canvasUrl by produceState<String?>(null, currentSongItem?.videoId) {
        val item = currentSongItem
        value = if (item == null) null else runCatching {
            CanvasProvider.urlFor(item.title, item.artist)
        }.getOrNull()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            // Echo ambient gestures: horizontal swipe skips, double-tap
            // (anywhere) toggles play. Children (slider/buttons) consume
            // their own drags first in the main pass.
            .pointerInput(Unit) {
                var totalX = 0f
                val threshold = 110.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { totalX = 0f },
                    onDragEnd = {
                        when {
                            totalX < -threshold -> vm.next()
                            totalX > threshold -> vm.previous()
                        }
                    },
                    onHorizontalDrag = { change, amount ->
                        totalX += amount
                        if (kotlin.math.abs(totalX) > threshold) change.consume()
                    }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { vm.togglePlay() })
            }
    ) {
        if (!canvasUrl.isNullOrBlank()) {
            CanvasVideoLayer(canvasUrl.orEmpty())
        } else if (glow && art.isNotBlank()) {
            AsyncImage(
                model = artUrls.firstOrNull() ?: art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(56.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to pal.bg.copy(alpha = 0.30f),
                            0.5f to pal.bg.copy(alpha = 0.18f),
                            1f to pal.bg.copy(alpha = 0.45f)
                        )
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left half: artwork and (opt-in) title/artist under it, as in Echo.
            if (showArt) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 32.dp, end = if (showLyrics) 16.dp else 32.dp, top = 24.dp, bottom = 24.dp),
                    contentAlignment = if (showLyrics) Alignment.CenterEnd else Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AmbientArt(artUrls, vm.currentSongTitle, pal)
                        if (showTitle || showArtist) {
                            Spacer(modifier = Modifier.height(12.dp))
                            if (showTitle) {
                                Text(
                                    vm.currentSongTitle,
                                    color = pal.onBg,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                            if (showArtist && vm.currentArtist.isNotBlank()) {
                                Text(
                                    vm.currentArtist,
                                    color = pal.onBg.copy(alpha = 0.65f),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Right half: lyrics (previous / active / next), then the seek
            // slider and transport when controls are enabled.
            if (showLyrics || showControls) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(
                            start = if (showArt) 16.dp else 32.dp,
                            end = 32.dp,
                            top = 24.dp,
                            bottom = 24.dp
                        )
                        .padding(top = if (showClock) 28.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (showLyrics && !activeLine.isNullOrBlank()) {
                        if (!prevLine.isNullOrBlank()) {
                            AmbientLyricLine(prevLine, pal.onBg.copy(alpha = 0.35f), 14.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        AmbientLyricLine(activeLine, pal.onBg, 22.sp, bold = true)
                        if (!nextLine.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            AmbientLyricLine(nextLine, pal.onBg.copy(alpha = 0.45f), 14.sp)
                        }
                        if (showControls) Spacer(modifier = Modifier.height(18.dp))
                    }
                    if (showControls) {
                        val duration = vm.durationMs.coerceAtLeast(1L)
                        var scrubValue by remember { mutableStateOf<Float?>(null) }
                        Slider(
                            value = (scrubValue ?: vm.positionMs.toFloat()).coerceIn(0f, duration.toFloat()),
                            onValueChange = { scrubValue = it },
                            onValueChangeFinished = {
                                scrubValue?.let { vm.seekTo(it.toLong()) }
                                scrubValue = null
                            },
                            valueRange = 0f..duration.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = pal.pink,
                                activeTrackColor = pal.pink,
                                inactiveTrackColor = pal.onBg.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                formatAmbientTime(vm.positionMs),
                                color = pal.onBg.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                            Text(
                                formatAmbientTime(vm.durationMs),
                                color = pal.onBg.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(26.dp)
                        ) {
                            AmbientControl(Icons.Filled.SkipPrevious, "Previous") { vm.previous() }
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(20.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(20.dp))
                                    .clickable { vm.togglePlay() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (vm.isPlaying) "Pause" else "Play",
                                    tint = pal.onBg,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            AmbientControl(Icons.Filled.SkipNext, "Next") { vm.next() }
                        }
                    }
                }
            }
        }

        // Overlays: clock top-left (opt-in), exit top-right.
        if (showClock) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .safeDrawingPadding()
                    .padding(start = 24.dp, top = 16.dp)
            ) {
                Text(
                    clockText,
                    color = pal.onBg,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    "Ambient mode",
                    color = pal.onBg.copy(alpha = 0.55f),
                    fontSize = 11.sp
                )
            }
        }
        IconButton(
            onClick = onExit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(end = 16.dp, top = 8.dp)
        ) {
            Icon(
                Icons.Filled.FullscreenExit,
                contentDescription = "Exit ambient mode",
                tint = pal.onBg
            )
        }
    }
}

@Composable
private fun AmbientLyricLine(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    bold: Boolean = false
) {
    Text(
        text,
        color = color,
        fontSize = fontSize,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Muted looping canvas clip filling Ambient mode (Echo canvas-style). */
@Composable
private fun CanvasVideoLayer(url: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    var videoSize by remember(url) { mutableStateOf(VideoSize.UNKNOWN) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
                player.setVideoTextureView(this)
            }
        },
        update = { tv ->
            player.setVideoTextureView(tv)
            // Center-crop: scale the texture so the clip covers the surface
            // without distortion (canvas clips are usually portrait).
            val vw = videoSize.width
            val vh = videoSize.height
            if (vw > 0 && vh > 0 && tv.width > 0 && tv.height > 0) {
                val videoAspect = vw.toFloat() / vh.toFloat()
                val viewAspect = tv.width.toFloat() / tv.height.toFloat()
                val scaleX = if (videoAspect > viewAspect) videoAspect / viewAspect else 1f
                val scaleY = if (videoAspect < viewAspect) viewAspect / videoAspect else 1f
                val matrix = Matrix()
                matrix.setScale(scaleX, scaleY, tv.width / 2f, tv.height / 2f)
                tv.setTransform(matrix)
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun AmbientArt(artUrlList: List<String>, title: String, pal: jukebox.music.ui.theme.VoxPalette) {
    val glassOn = glassEnabled()
    Box(contentAlignment = Alignment.Center) {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 5.dp, y = 5.dp)
                    .fillMaxHeight(0.82f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(BorderBlack)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxHeight(0.82f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(pal.surface)
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (artUrlList.isNotEmpty()) {
                // Same ladder as the full player: hi-res first, fall back
                // down the list on error, letter tile last.
                ArtImage(artUrlList, title)
            } else {
                Text(
                    title.firstOrNull()?.uppercase() ?: "♪",
                    color = pal.onSurface.copy(alpha = 0.7f),
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun AmbientControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val pal = paletteById(ThemeStore.paletteId)
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = description,
            tint = pal.onBg,
            modifier = Modifier.size(32.dp)
        )
    }
}

private fun currentClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun formatAmbientTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

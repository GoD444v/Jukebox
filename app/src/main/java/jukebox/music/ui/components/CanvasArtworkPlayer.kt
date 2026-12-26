package jukebox.music.ui.components

import android.graphics.Matrix
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Echo's CanvasArtworkPlayer, transport simplified: Echo injects YouTube
 * stream headers and its download cache, which canvas URLs (Apple/Tidal
 * CDNs) don't need — a plain muted looping ExoPlayer over the artwork,
 * fading in on the first frame. Errors fall back primary -> fallback.
 */
private fun updateTextureTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int
) {
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
    val viewRatio = viewWidth.toFloat() / viewHeight
    val videoRatio = videoWidth.toFloat() / videoHeight
    var scaleX = 1f
    var scaleY = 1f
    if (viewRatio > videoRatio) {
        scaleY = viewRatio / videoRatio
    } else {
        scaleX = videoRatio / viewRatio
    }
    // Cinematic letterbox cropping (Echo): zoom past 2.35:1 bars on 16:9 clips.
    val letterboxCrop = if (videoRatio > 1.2f) 1.32f else 1.0f
    scaleX *= letterboxCrop
    scaleY *= letterboxCrop
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    textureView.setTransform(matrix)
}

@Composable
fun CanvasArtworkPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    clipStartMs: Long? = null,
    clipEndMs: Long? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    val initial = primary ?: fallback ?: return
    var currentUrl by remember(initial) { mutableStateOf(initial) }
    var isVideoReady by remember(initial) { mutableStateOf(false) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var currentVideoWidth by remember { mutableIntStateOf(0) }
    var currentVideoHeight by remember { mutableIntStateOf(0) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = isPlaying
        }
    }

    LaunchedEffect(isPlaying) {
        if (exoPlayer.playWhenReady != isPlaying) {
            exoPlayer.playWhenReady = isPlaying
        }
    }

    DisposableEffect(exoPlayer, primary, fallback) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val next = when (currentUrl) {
                    primary -> fallback
                    else -> null
                }
                if (!next.isNullOrBlank()) {
                    currentUrl = next
                    isVideoReady = false
                }
            }

            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    currentVideoWidth = videoSize.width
                    currentVideoHeight = videoSize.height
                    textureViewRef?.let { tv ->
                        updateTextureTransform(tv, tv.width, tv.height, videoSize.width, videoSize.height)
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    LaunchedEffect(currentUrl, exoPlayer, clipStartMs, clipEndMs) {
        val normalized = currentUrl.trim()
        val mimeType = when {
            normalized.contains("googlevideo.com", ignoreCase = true) ||
                normalized.contains("mime=video", ignoreCase = true) ||
                normalized.contains(".mp4", ignoreCase = true) ||
                normalized.contains("mp4", ignoreCase = true) -> MimeTypes.VIDEO_MP4
            normalized.contains(".m3u8", ignoreCase = true) ||
                normalized.contains("m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            normalized.contains("apple.com") || normalized.contains("music.apple") ->
                MimeTypes.APPLICATION_M3U8
            else -> MimeTypes.VIDEO_MP4
        }
        val mediaItemBuilder = MediaItem.Builder().setUri(normalized).setMimeType(mimeType)
        if (clipStartMs != null && clipEndMs != null && clipEndMs > clipStartMs) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clipStartMs)
                    .setEndPositionMs(clipEndMs)
                    .setStartsAtKeyFrame(true)
                    .build()
            )
        }
        exoPlayer.stop()
        isVideoReady = false
        // Never crash the player for a bad/unplayable canvas source: fall
        // back to the secondary URL, else stay invisible over the static art.
        runCatching {
            exoPlayer.setMediaItem(mediaItemBuilder.build())
            exoPlayer.prepare()
            exoPlayer.playWhenReady = isPlaying
        }.onFailure {
            val next = if (currentUrl == primary) fallback else null
            if (!next.isNullOrBlank()) {
                currentUrl = next
            }
        }
    }

    DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "canvasAlpha"
    )

    AndroidView(
        factory = { viewContext ->
            FrameLayout(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                clipChildren = true
                val textureView = TextureView(viewContext).apply {
                    layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                        val w = right - left
                        val h = bottom - top
                        updateTextureTransform(this, w, h, currentVideoWidth, currentVideoHeight)
                    }
                }
                addView(textureView)
                textureViewRef = textureView
                exoPlayer.setVideoTextureView(textureView)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { _ ->
            textureViewRef?.let { tv ->
                updateTextureTransform(tv, tv.width, tv.height, currentVideoWidth, currentVideoHeight)
            }
        },
        modifier = modifier.alpha(alpha)
    )
}

package jukebox.music.ui.screens

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioDeviceCallback
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import jukebox.music.ui.components.LocalLiquidBackdrop
import jukebox.music.ui.components.LocalDialogBackdrop
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.animatedCoverArt
import jukebox.music.ui.components.liquidGlassRim
import jukebox.music.ui.components.liquidGlassSurface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.BarChart
import jukebox.music.ui.components.chunkyButtonBorderWidth
import jukebox.music.ui.components.chunkyButtonShape
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.AppSettings
import jukebox.music.data.CanvasArtwork
import jukebox.music.data.CanvasStore
import jukebox.music.data.CustomLyricsStore
import jukebox.music.ui.components.CanvasArtworkPlayer
import jukebox.music.data.KatePlayerPrefs
import jukebox.music.ui.components.AudioVisualizer
import jukebox.music.ui.components.VinylPanel
import jukebox.music.data.HomePrefs
import jukebox.music.data.LikeStore
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerBackgroundStyle
import jukebox.music.data.SearchRepository
import jukebox.music.data.models.SearchResult
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.data.models.LyricsPageStyle
import jukebox.music.data.models.LyricsStyleStore
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.ui.components.AddToPlaylistDialog
import jukebox.music.ui.components.ChunkyPlayButton
import jukebox.music.ui.components.ImmersiveMode
import jukebox.music.ui.components.JukeboxSeekSlider
import jukebox.music.ui.components.LyricsGradientBackground
import jukebox.music.ui.components.NothingCropMarks
import jukebox.music.ui.components.PlayerBackdrop
import jukebox.music.ui.components.hiResArtUrl
import jukebox.music.ui.components.isNothingTheme
import jukebox.music.ui.components.rememberNothingTokens
import jukebox.music.ui.components.ChunkyAction
import jukebox.music.ui.components.ChunkyWindow
import jukebox.music.ui.components.SongInfoDialog
import jukebox.music.ui.components.SongMenuSheet
import jukebox.music.ui.components.playerButtonColors
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.DotMatrixFontFamily
import jukebox.music.ui.theme.MintTeal
import jukebox.music.ui.theme.NothingRed
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.ui.theme.NeonPink
import jukebox.music.viewmodel.PlayerViewModel
import jukebox.music.viewmodel.PlaylistsViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ponytail: scrollable sheet; queue taps replay (playAt arrives with playlists)
@androidx.media3.common.util.UnstableApi
@Composable
fun FullSheetPlayer(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    playlistsVm: PlaylistsViewModel? = null,
    onOpenQueue: () -> Unit = {},
    onListenTogether: () -> Unit = {},
    onBrowse: (String, String) -> Unit = { _, _ -> },
    onOpenAmbient: () -> Unit = {}
) {
    // Dialogs opened from the player (song menu, EQ sheet) must sample the
    // PLAYER backdrop, not the home content behind the sheet.
    val playerBackdrop = rememberLayerBackdrop()
    val fullPlayerBackdrop = rememberLayerBackdrop()
    CompositionLocalProvider(
        LocalLiquidBackdrop provides playerBackdrop,
        LocalDialogBackdrop provides fullPlayerBackdrop
    ) {
        Box(modifier = Modifier.fillMaxSize().layerBackdrop(fullPlayerBackdrop)) {
            FullSheetPlayerContent(
                vm = vm,
                onClose = onClose,
                playlistsVm = playlistsVm,
                onOpenQueue = onOpenQueue,
                onListenTogether = onListenTogether,
                onBrowse = onBrowse,
                onOpenAmbient = onOpenAmbient,
                playerBackdrop = playerBackdrop
            )
        }
    }
}

@androidx.media3.common.util.UnstableApi
@Composable
private fun FullSheetPlayerContent(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    playlistsVm: PlaylistsViewModel? = null,
    onOpenQueue: () -> Unit = {},
    onListenTogether: () -> Unit = {},
    onBrowse: (String, String) -> Unit = { _, _ -> },
    onOpenAmbient: () -> Unit = {},
    playerBackdrop: LayerBackdrop
) {
    val glassOn = glassEnabled()
    var showSongMenu by remember { mutableStateOf(false) }
    var addingToPlaylist by remember { mutableStateOf(false) }
    val showSeekButtons by AppSettings.showSeekButtons.state.collectAsState()
    KatePlayerPrefs.version
    // Hoisted spin angle: survives layout/lyrics composition changes (Kate
    // keeps it at sheet level too) instead of resetting to 0 mid-song.
    val vinylSpin by jukebox.music.ui.components.rememberSpinAngle(
        running = vm.isPlaying,
        degreesPerSecond = KatePlayerPrefs.vinylDegreesPerSecond()
    )
    val vinylOn = KatePlayerPrefs.playerLayout == KatePlayerPrefs.LAYOUT_VINYL
    val lyricsNow by vm.lyrics.collectAsState()
    // Title plate tint sampled from the cover itself, so the plate matches
    // the sleeve instead of always wearing the palette yellow. Falls back
    // to tertiary until the artwork has been sampled.
    val plateAccent = jukebox.music.ui.components.rememberArtworkAccentOrNull(
        vm.currentSong()?.thumbnailUrl
    )
    val plateColor = plateAccent ?: MaterialTheme.colorScheme.tertiary
    val plateInk = if (plateColor.luminance() > 0.45f) Color.Black else Color.White
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showLyrics by remember { mutableStateOf(false) }
    var showLyricsFull by remember { mutableStateOf(false) }
    // Volume is a button-then-slider: tap reveals it.
    var volumeOpen by remember { mutableStateOf(false) }
    var eqOpen by remember { mutableStateOf(false) }

    val audioManager = remember {
        context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
    }
    val volMax = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var vol by remember { mutableStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            }
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    // "Keep screen on" is scoped to the expanded player — the one screen where
    // the phone is in your hand doing nothing but showing artwork and lyrics.
    // Keyed on the setting so toggling it takes effect without reopening.
    val keepScreenOn by AppSettings.keepScreenOn.state.collectAsState()
    val view = LocalView.current
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val hideVolume = PlayerAppearancePrefs.hideVolumeSlider
    val appleInspired = PlayerAppearancePrefs.appleMusicInspired
    val swipeSongs = PlayerAppearancePrefs.swipeToChangeSong
    val backdropStyle = PlayerAppearancePrefs.backgroundStyle
    // Apple Inspired off: the classic sheet always paints the Default
    // (plain theme) backdrop, whatever backdrop was stored while Apple
    // Inspired was on. The Settings toggle also resets the stored style
    // to Default on switch-off; this keeps the classic layout correct
    // even for values restored from a backup.
    val effectiveBackdropStyle =
        if (appleInspired) backdropStyle else PlayerBackgroundStyle.DEFAULT
    // Nothing player paint: a monochrome scheme swapped in for the whole sheet
    // (black canvas in dark mode, white in light), independent of palette and
    // of Apple Music Inspired — both toggles can be on. Chunky anatomy stays;
    // only the paint, the dotted seekbar and the title face change.
    val nothingStyle = PlayerAppearancePrefs.nothingStyle
    val nothingTokens = rememberNothingTokens()
    val baseScheme = MaterialTheme.colorScheme
    val playerScheme = if (nothingStyle) {
        baseScheme.copy(
            background = nothingTokens.canvas,
            surface = nothingTokens.surface1,
            surfaceVariant = nothingTokens.surface2,
            onBackground = nothingTokens.textPrimary,
            onSurface = nothingTokens.textPrimary,
            onSurfaceVariant = nothingTokens.textSecondary,
            primary = NothingRed,
            onPrimary = Color.White,
            secondary = nothingTokens.textPrimary,
            onSecondary = nothingTokens.canvas,
            tertiary = nothingTokens.surface2,
            onTertiary = nothingTokens.textPrimary,
            outlineVariant = nothingTokens.border,
            surfaceContainer = nothingTokens.surface1,
            surfaceContainerHigh = nothingTokens.surface2,
            surfaceContainerHighest = nothingTokens.surface2
        )
    } else {
        baseScheme
    }
    // Lyrics page: Echo paints the thumbnail gradient behind the whole player
    // and enlarges/fades the lines; Jukebox keeps the previous backdrop and
    // card. The player layout and controls are identical either way.
    val modernLyrics = LyricsStyleStore.getPageStyle(context) == LyricsPageStyle.MODERN
    val autoHideLyrics = LyricsStyleStore.getAutoHide(context)
    val lyricsInk = if (nothingStyle) nothingTokens.textPrimary else Color.White
    // Classic-layout control auto-hide while lyrics are on (tap/drag revives).
    var lyricsControlsVisible by remember { mutableStateOf(true) }
    var lyricsShowPulse by remember { mutableIntStateOf(0) }
    LaunchedEffect(showLyrics, lyricsControlsVisible, lyricsShowPulse) {
        if (showLyrics && autoHideLyrics && lyricsControlsVisible) {
            delay(2500)
            lyricsControlsVisible = false
        }
    }
    // Hidden controls leave composition below once faded (alpha-gated if),
    // so they cannot catch taps meant for the empty lyrics area — and no
    // AnimatedVisibility size animation compresses the title block mid-fade.
    val controlsShown = !showLyrics || !autoHideLyrics || lyricsControlsVisible
    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsShown) 1f else 0f,
        animationSpec = tween(250),
        label = "classicLyricsControlsAlpha"
    )
    // Backdrop source: the same hi-res candidate list the framed art
    // uses (Echo's resize(1200) first). AppleMusicBackdrop derives the
    // always-generated hqdefault sibling for its blurred halo and walks
    // maxres -> hq720 -> hqdefault for the sharp layer, so a hi-res lead
    // cannot 404 the sheet blank the way a bare maxresdefault could.
    // (This was hqdefault-only: the big Apple artwork stretched a 480px
    // landscape slice to a full portrait screen and read as flat blur.)
    val backdropArt = artUrls(vm.currentVideoId, vm.currentSong()?.thumbnailUrl).firstOrNull()
    // Animated canvas (Echo, player only): fetched once per song here at the
    // common parent so both layouts (Apple-Inspired backdrop, classic ArtBox)
    // can overlay it; null keeps the static artwork.
    val canvasEnabled by AppSettings.canvasEnabled.state.collectAsState()
    var canvasArtwork by remember(vm.currentVideoId) { mutableStateOf<CanvasArtwork?>(null) }
    LaunchedEffect(vm.currentVideoId, canvasEnabled) {
        val song = vm.currentSong()
        canvasArtwork = if (canvasEnabled && song != null && !song.videoId.startsWith("local:")) {
            CanvasStore.fetch(context, song.videoId, song.title, song.artist)
        } else {
            null
        }
    }
    val (transportFill, transportInk) = if (nothingStyle) {
        nothingTokens.textPrimary to nothingTokens.canvas
    } else {
        playerButtonColors()
    }
    // Download state is read once here so the classic column and the
    // Apple-Inspired poster layout share the same flag.
    val currentDownload by JukeboxDownloads.downloads
        .map { it[vm.currentVideoId] }
        .collectAsState(initial = null)
    val downloadState = currentDownload?.state
    val alreadySaved = downloadState == Download.STATE_COMPLETED
    val likedIds by LikeStore.liked.collectAsState()
    val currentLiked = vm.currentVideoId in likedIds

    // Back does what a pull-down does: lyrics leave first, then the sheet
    // slides away with its own drop animation instead of vanishing. Without
    // this the system back fell through to the activity and closed the app
    // from the player, which is the one screen where back should mean "put
    // this down".
    var sheetClosing by remember { mutableStateOf(false) }
    var sheetDragPx by remember { mutableFloatStateOf(0f) }
    var sheetDragging by remember { mutableStateOf(false) }
    val sheetOffset by animateFloatAsState(
        targetValue = when {
            sheetClosing -> 2600f
            sheetDragging -> sheetDragPx
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
        label = "sheetBackOffset"
    )
    LaunchedEffect(sheetClosing) {
        // The Apple-Inspired body owns its own pull-down animation and close
        // callback, so only the classic column needs the timer here.
        if (sheetClosing && !appleInspired) {
            delay(320)
            onClose()
        }
    }
    BackHandler {
        if (showLyrics) showLyrics = false else sheetClosing = true
    }

    MaterialTheme(colorScheme = playerScheme) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Only the artwork paint is recorded: glass controls/dialogs
        // sample it without ever sampling themselves.
        Box(modifier = Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
            PlayerBackdrop(
                style = effectiveBackdropStyle,
                artUrl = backdropArt,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Animated canvas (Echo): looping clip over the Apple-Inspired
        // backdrop art when one was fetched for this song. The classic
        // layout overlays its ArtBox instead, so this stays Apple-only.
        if (appleInspired) {
            canvasArtwork?.let { canvas ->
                CanvasArtworkPlayer(
                    primaryUrl = canvas.animated,
                    fallbackUrl = canvas.videoUrl,
                    isPlaying = vm.isPlaying,
                    clipStartMs = canvas.clipStartMs,
                    clipEndMs = canvas.clipEndMs,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        // Echo page: thumbnail-colour gradient behind the whole player while
        // lyrics are on. Crossfade it OVER the player backdrop instead of
        // swapping layers: the old instant swap painted the gradient's
        // async fallback colours full-screen for a frame (light-blue flicker
        // on tapping the lyrics button). Buttons/layout are untouched.
        if (modernLyrics && !nothingStyle) {
            val lyricsGradAlpha by animateFloatAsState(
                targetValue = if (showLyrics) 1f else 0f,
                animationSpec = tween(500),
                label = "lyricsGradAlpha"
            )
            if (lyricsGradAlpha > 0.01f) {
                Box(modifier = Modifier.fillMaxSize().alpha(lyricsGradAlpha)) {
                    LyricsGradientBackground(
                        artUrl = backdropArt,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        // Background placement: full-size behind everything (original
        // Jukebox placement; bars are bottom-anchored by the draw itself).
        if (!appleInspired && KatePlayerPrefs.VIS_PLACE_BACKGROUND in KatePlayerPrefs.visualizerPlacements) {
            AudioVisualizer(modifier = Modifier.fillMaxSize(), alpha = 0.55f, playing = vm.isPlaying)
        }
        if (appleInspired) {
            AppleInspiredPlayerBody(
                vm = vm,
                onClose = onClose,
                onOpenQueue = onOpenQueue,
                showLyrics = showLyrics,
                onToggleLyrics = { showLyrics = !showLyrics },
                onOpenLyricsFull = { showLyricsFull = true },
                hideVolume = hideVolume,
                vol = vol,
                volMax = volMax,
                onVolChange = { v ->
                    vol = v
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                },
                onShowMenu = { if (vm.currentSong() != null) showSongMenu = true },
                onOpenAmbient = onOpenAmbient,
                vinylSpin = vinylSpin,
                transportFill = transportFill,
                transportInk = transportInk,
                alreadySaved = alreadySaved,
                onDownload = {
                    if (!alreadySaved) vm.currentSong()?.let { JukeboxDownloads.enqueue(it) }
                },
                swipeSongs = swipeSongs,
                backdropStyle = effectiveBackdropStyle,
                closeRequested = sheetClosing
            )
        } else {
        val classicScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, sheetOffset.roundToInt()) }
                .verticalScroll(classicScrollState)
                .clickable {
                    if (showLyrics) {
                        lyricsControlsVisible = !lyricsControlsVisible
                        lyricsShowPulse++
                    }
                }
                // Without these the close button sat under the status bar clock and
                // the queue list sat under the gesture bar.
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        // Classic layout always keeps its close button: this layout has no
        // pull-down-to-close, so hiding it (Modern rule or auto-hide) would
        // strand the user with only the system back gesture. Only the
        // right-side EQ/menu group fades with auto-hide.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChunkyBtn(Icons.Filled.KeyboardArrowDown, "Close", MaterialTheme.colorScheme.surface, 48.dp, onClick = onClose)

            Spacer(Modifier.weight(1f))
            if (controlsShown || controlsAlpha > 0.05f) {
            Row(
                modifier = Modifier.alpha(controlsAlpha),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (HomePrefs.equalizerEnabled) {
                    ChunkyBtn(Icons.Filled.Equalizer, "Equalizer", MaterialTheme.colorScheme.surface, 48.dp, onClick = { eqOpen = true })
                }
                // Ambient mode lives in the 3-dot overflow menu now.
                // The same overflow the search rows and playlist rows use.
                if (vm.currentSong() != null) {
                    ChunkyBtn(
                        Icons.Filled.MoreVert, "More options",
                        MaterialTheme.colorScheme.surface, 48.dp,
                        onClick = { showSongMenu = true }
                    )
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val artAlpha by animateFloatAsState(
            targetValue = if (showLyrics) 0f else 1f,
            animationSpec = tween(500),
            label = "artAlpha"
        )
        // Thumbnail is 280dp (300dp in the Apple-Music-inspired layout), lyrics
        // 360dp. The box grows/shrinks so the title always sits right under the
        // artwork (no dead space) while keeping the gap from the top icon row
        // constant. Artwork is top-aligned, not centred, for the same reason.
        //
        // Keyed off showLyrics, NOT off artAlpha. artAlpha only reaches its settled value
        // on the LAST frame of the fade, so `showLyrics || artAlpha < 1f` stayed true for
        // the whole hide: the lyrics faded out with the box stuck at 360dp, then the box
        // shrank on a SECOND 500ms tween after they were already gone — hide ran twice as
        // long as show, with a dead pause between the two halves. Off the state, the
        // shrink and the crossfade start on the same frame, so hide is show backwards.
        val artSide = if (appleInspired) 300.dp else 280.dp
        val boxHeight by animateDpAsState(
            targetValue = if (showLyrics) 360.dp else artSide,
            animationSpec = tween(500),
            label = "boxHeight"
        )
        // Echo's Apple Music player changes songs with a horizontal flick over
        // the cover. It is opt-in, and the vertical sheet scroll still owns
        // vertical drags because this detector only claims the horizontal axis.
        // Finger-follow horizontal swipe (Kate): the cover tracks the
        // finger while dragging and springs back (or changes song past the
        // threshold) on release.
        val classicSwipeAnim = remember { Animatable(0f) }
        val classicSwipeScope = rememberCoroutineScope()
        val swipeModifier = if (swipeSongs && !showLyrics) {
            Modifier
                .graphicsLayer { translationX = classicSwipeAnim.value }
                .pointerInput(swipeSongs, showLyrics) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onDragEnd = {
                            val t = totalDrag
                            classicSwipeScope.launch {
                                if (t > 64.dp.toPx()) vm.previous()
                                else if (t < -64.dp.toPx()) vm.next()
                                classicSwipeAnim.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.9f, stiffness = 400f)
                                )
                            }
                        },
                        onDragCancel = {
                            totalDrag = 0f
                            classicSwipeScope.launch {
                                classicSwipeAnim.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.9f, stiffness = 400f)
                                )
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            totalDrag += amount
                            val clamped = totalDrag.coerceIn(-size.width.toFloat(), size.width.toFloat())
                            classicSwipeScope.launch { classicSwipeAnim.snapTo(clamped) }
                        }
                    )
                }
        } else {
            Modifier
        }
        // Classic pull-down-to-close on the artwork, following the finger
        // (downward drags only; upward still scrolls the sheet).
        val sheetPullModifier = Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { sheetDragging = true },
                onDragEnd = {
                    sheetDragging = false
                    if (sheetDragPx > 120.dp.toPx()) sheetClosing = true else sheetDragPx = 0f
                },
                onDragCancel = {
                    sheetDragging = false
                    sheetDragPx = 0f
                },
                onVerticalDrag = { change, amount ->
                    // Only pull-to-close from the very top; mid-scroll downward
                    // drags belong to the sheet scroll, not the pull detector.
                    if (amount > 0f && !classicScrollState.canScrollBackward) {
                        change.consume()
                        sheetDragPx = (sheetDragPx + amount).coerceIn(0f, 2600f)
                    }
                }
            )
        }
        Box(
            modifier = Modifier
                .width(360.dp)
                .height(boxHeight)
                .clickable {
                    if (showLyrics) {
                        lyricsControlsVisible = !lyricsControlsVisible
                        lyricsShowPulse++
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            val artGestures = Modifier.kateGestures(vm, enabled = !showLyrics) { action ->
                runKatePlayerAction(action, vm, context,
                    onLyrics = { showLyrics = !showLyrics },
                    onQueue = onOpenQueue,
                    onMenu = { if (vm.currentSong() != null) showSongMenu = true },
                    onEqualizer = { eqOpen = true })
            }
            if (vinylOn) {
                VinylPanel(
                    size = artSide,
                    artUrl = vm.currentSong()?.thumbnailUrl,
                    isPlaying = vm.isPlaying && !showLyrics,
                    playbackFraction = if (vm.durationMs > 0L) vm.positionMs.toFloat() / vm.durationMs else 0f,
                    tonearm = KatePlayerPrefs.vinylTonearm,
                    degreesPerSecond = KatePlayerPrefs.vinylDegreesPerSecond(),
                    spinAngle = vinylSpin,
                    modifier = Modifier.alpha(artAlpha).then(swipeModifier).then(sheetPullModifier).then(artGestures)
                )
            } else {
                ArtBox(
                    artSide,
                    vm.currentSongTitle,
                    vm.currentVideoId,
                    vm.currentSong()?.thumbnailUrl,
                    playing = vm.isPlaying,
                    canvas = canvasArtwork,
                    modifier = Modifier.alpha(artAlpha).then(swipeModifier).then(sheetPullModifier).then(artGestures)
                )
            }
            if (showLyrics || artAlpha < 1f) {
                LyricsScreen(
                    vm = vm,
                    onFullScreen = { showLyricsFull = true },
                    onProviderPicked = { vm.applyLyricsProviderOverride(it) },
                    centerActiveLine = true,
                    // Same animated height as the box, so the card shrinks WITH it on
                    // hide instead of hanging 80dp past the container and over the title.
                    height = boxHeight,
                    // Echo page: plain (no card) over the gradient, Echo lines.
                    plain = modernLyrics,
                    modernStyle = modernLyrics,
                    plainInk = if (modernLyrics) lyricsInk else null,
                    onInteract = {
                        lyricsControlsVisible = true
                        lyricsShowPulse++
                    },
                    modifier = Modifier.alpha(1f - artAlpha)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (controlsShown || controlsAlpha > 0.05f) {
        // Column, not Box: the else branch stacks plate/artist/like-row as
        // sequential children — inside a Box they would all overlap.
        Column(modifier = Modifier.alpha(controlsAlpha)) {
        if (appleInspired) {
            // Echo's hierarchy: the title and artist sit together, left-aligned,
            // directly under the cover. Jukebox keeps its chunky yellow plate
            // instead of copying Echo's plain text-over-art treatment.
            Box(modifier = Modifier.fillMaxWidth()) {
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(x = 5.dp, y = 5.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(plateColor))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        vm.currentSongTitle,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        color = plateInk
                    )
                    Text(
                        if (vm.isLoading) "Loading..."
                        else vm.currentArtist.ifBlank { "Unknown artist" },
                        fontSize = 12.sp,
                        color = plateInk.copy(alpha = 0.72f)
                    )
                }
            }
        } else {
            // Title plate + artist as one anchored block: the column takes
            // the widest child's width (the title plate), and the artist
            // fills that same width left-aligned under the plate instead
            // of floating wherever its own short text happens to land.
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
            Box {
                // Extrusion plate: same size as the foreground plate
                // (matchParentSize), with NO text of its own. It used to
                // carry a second copy of the title in the default font,
                // measured wider than the foreground (Dot Matrix face in
                // Nothing style) — the duplicate text overlapped the
                // plate edges.
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(x = 5.dp, y = 5.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(plateColor))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(
                            vm.currentSongTitle,
                            fontFamily = if (nothingStyle) DotMatrixFontFamily else FontFamily.Default,
                            fontWeight = if (nothingStyle) FontWeight.Normal else FontWeight.Black,
                            fontSize = 16.sp,
                            color = plateInk,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(
                                iterations = 1,
                                initialDelayMillis = 3000,
                                velocity = 30.dp
                            )
                        )
                        // Artist inside the plate (like Apple Inspired) so it
                        // never floats detached below the title plate.
                        Text(
                            if (vm.isLoading) "Loading..."
                            else vm.currentArtist.ifBlank { "Unknown artist" },
                            fontSize = 12.sp,
                            color = plateInk.copy(alpha = 0.72f),
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(
                                iterations = 1,
                                initialDelayMillis = 3000,
                                velocity = 30.dp
                            )
                        )
                    }
                }
            }
            }

            // No like/dislike row here: in this (Apple Inspired off) layout
            // the two buttons floated left under the artist with dead space
            // beside them. Dislike lives in the 3-dot menu (PlayerShared-
            // Dialogs wires it for both layouts) and Like shares the
            // Start Radio row below, half and half.
        }
        }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val duration = vm.durationMs.coerceAtLeast(1L)
        if (controlsShown || controlsAlpha > 0.05f) {
        Box(modifier = Modifier.fillMaxWidth().alpha(controlsAlpha)) {
            Column {
                JukeboxSeekSlider(
                    value = vm.positionMs.toFloat().coerceIn(0f, duration.toFloat()),
                    onValueChange = { vm.seekTo(it.toLong()) },
                    valueRange = 0f..duration.toFloat(),
                    style = PlayerAppearancePrefs.sliderStyle,
                    isPlaying = vm.isPlaying,
                    dotted = nothingStyle,
                    enabled = controlsShown,
                    modifier = Modifier.fillMaxWidth(),
                    markers = if (KatePlayerPrefs.seekLyricMarkers && duration > 0L)
                        lyricsNow?.lines?.map { it.timeMs.toFloat() / duration } ?: emptyList()
                    else emptyList()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        fmtTime(vm.positionMs), fontSize = 12.sp,
                        color = if (PlayerAppearancePrefs.liquidPlayerEffective) Color.White.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        if (KatePlayerPrefs.showRemainingTime) "-" + fmtTime((vm.durationMs - vm.positionMs).coerceAtLeast(0L))
                        else fmtTime(vm.durationMs),
                        fontSize = 12.sp,
                        color = if (PlayerAppearancePrefs.liquidPlayerEffective) Color.White.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onBackground
                    )
                }
                // Stats-for-nerds badge: live codec/depth/rate of the playing stream.
                if (jukebox.music.data.AppSettings.statsForNerds.value && vm.liveAudioLabel.isNotBlank()) {
                    Text(
                        vm.liveAudioLabel,
                        fontSize = 11.sp,
                        color = if (PlayerAppearancePrefs.liquidPlayerEffective) Color.White.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
                    )
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (controlsShown || controlsAlpha > 0.05f) {
        Row(
            modifier = Modifier.fillMaxWidth().alpha(controlsAlpha).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KateSlotButton(vm, KatePlayerPrefs.slotLeft, 52.dp,
                onLyrics = { showLyrics = !showLyrics }, onQueue = onOpenQueue,
                onMenu = { if (vm.currentSong() != null) showSongMenu = true },
                onEqualizer = { eqOpen = true })
            KateSlotButton(vm, KatePlayerPrefs.slotInnerLeft, 56.dp,
                onLyrics = { showLyrics = !showLyrics }, onQueue = onOpenQueue,
                onMenu = { if (vm.currentSong() != null) showSongMenu = true },
                onEqualizer = { eqOpen = true })
            if (showSeekButtons) {
                ChunkyBtn(Icons.Filled.Replay10, "Back ${KatePlayerPrefs.seekStepSeconds} seconds", MaterialTheme.colorScheme.surface, 52.dp, onClick = { vm.seekBy(-KatePlayerPrefs.seekStepSeconds * 1000L) })
            }
            // Square transport stamp, filled by the chosen button palette.
            ChunkyPlayButton(
                playing = vm.isPlaying,
                onClick = { vm.togglePlay() },
                size = 72.dp,
                fill = transportFill,
                contentColor = transportInk
            )
            if (showSeekButtons) {
                ChunkyBtn(Icons.Filled.Forward10, "Forward ${KatePlayerPrefs.seekStepSeconds} seconds", MaterialTheme.colorScheme.surface, 52.dp, onClick = { vm.seekBy(KatePlayerPrefs.seekStepSeconds * 1000L) })
            }
            KateSlotButton(vm, KatePlayerPrefs.slotInnerRight, 56.dp,
                onLyrics = { showLyrics = !showLyrics }, onQueue = onOpenQueue,
                onMenu = { if (vm.currentSong() != null) showSongMenu = true },
                onEqualizer = { eqOpen = true })
            KateSlotButton(vm, KatePlayerPrefs.slotRight, 52.dp,
                onLyrics = { showLyrics = !showLyrics }, onQueue = onOpenQueue,
                onMenu = { if (vm.currentSong() != null) showSongMenu = true },
                onEqualizer = { eqOpen = true })
        }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Start Radio — Echo's one-tap radio: fresh related songs replace
        // everything after the current one. In this (Apple Inspired off)
        // layout the row splits half and half with Like: Start Radio on
        // the left, the heart on the right. Dislike is not here — it lives
        // in the 3-dot menu. (The Apple-Inspired layout keeps its
        // title-row dislike/heart pair untouched.)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        Box(modifier = Modifier.weight(1f)) {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Start Radio", color = BorderBlack)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                    .clickable { vm.startRadio() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (vm.isLoadingRadio) {
                    Text(
                        "Finding songs...",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                } else {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "Start Radio", tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Start Radio",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(if (currentLiked) "Liked" else "Like", color = BorderBlack)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(14.dp), surfaceTint = if (currentLiked) glassIndicatorTint() else null) else Modifier.background(if (currentLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                    .clickable { vm.toggleLike() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (currentLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (currentLiked) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (currentLiked) "Liked" else "Like",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = if (currentLiked) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Lyrics — one tap opens the panel. Full screen is a button INSIDE the
        // panel (LyricsScreen's onFullScreen), so this card is a single target
        // and needs no second affordance of its own.
        Box {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Lyrics", color = BorderBlack)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                    .clickable { showLyrics = !showLyrics }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (showLyrics) "Hide Lyrics" else "Lyrics",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Save offline. Media3 does the work in the background via
        // JukeboxDownloadService; this only enqueues and reads back the state so
        // the card can say "Downloaded" instead of offering the action again.
        // Download state is read once at the top of FullSheetPlayer so both layouts share it.

        Box {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        if (alreadySaved) "Downloaded" else "Download",
                        color = BorderBlack
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                    .clickable(enabled = !alreadySaved && vm.currentSong() != null) {
                        // The whole song, so artist and artwork reach the download index
                        // and can populate the Downloaded playlist later.
                        vm.currentSong()?.let { JukeboxDownloads.enqueue(it) }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (alreadySaved) Icons.Filled.Check else Icons.Filled.Download,
                    contentDescription = "Download",
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    when {
                        alreadySaved -> "Downloaded"
                        downloadState == Download.STATE_DOWNLOADING ->
                            "Downloading… ${currentDownload?.percentDownloaded?.toInt() ?: 0}%"
                        downloadState == Download.STATE_QUEUED -> "Queued"
                        downloadState == Download.STATE_FAILED -> "Failed — tap to retry"
                        else -> "Download"
                    },
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Volume: button-then-slider. The whole row disappears when "Hide volume
        // slider" is on, but the system stream keeps its current level.
        if (!hideVolume) {
            Box {
                if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .offset(x = 4.dp, y = 4.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.outline)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) { Text("Volume", color = BorderBlack) }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                        .clickable { volumeOpen = !volumeOpen }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.VolumeUp, contentDescription = "Volume", tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (volumeOpen) "Hide volume" else "Volume",
                        fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            // Volume slider moved below "Up Next" (see bottom of sheet).
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Song menu / playlist picker / fullscreen lyrics moved to PlayerSharedDialogs below.

        // Fullscreen lyrics live in PlayerSharedDialogs below.

        Spacer(modifier = Modifier.height(16.dp))

        // The queue list that used to live here was destructive: tapping a row called
        // playYouTubeSong -> play() -> queue.clear(); history.clear(), so every tap deleted
        // the entire queue. It also could not scroll independently (a non-lazy forEach inside
        // this verticalScroll Column) and highlighted by videoId, lighting up every copy of a
        // duplicated song. Replaced by the shared QueueSheet.
        Box {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Up Next (${vm.queueList.size})", color = BorderBlack)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(14.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(14.dp))
                    .clickable { onOpenQueue() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Queue",
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Up Next (${vm.queueList.size})",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (!hideVolume && volumeOpen) {
            Spacer(modifier = Modifier.height(8.dp))
            Slider(
                value = vol.toFloat(),
                onValueChange = { v ->
                    vol = v.toInt()
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v.toInt(), 0)
                },
                valueRange = 0f..volMax.toFloat(),
                colors = if (glassOn) SliderDefaults.colors(
                    thumbColor = androidx.compose.ui.graphics.Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = glassIndicatorTint()
                ) else SliderDefaults.colors(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        }
        }

        PlayerSharedDialogs(
            vm = vm,
            playlistsVm = playlistsVm,
            showSongMenu = showSongMenu,
            onDismissMenu = { showSongMenu = false },
            addingToPlaylist = addingToPlaylist,
            onDismissAdd = { addingToPlaylist = false },
            onRequestAddToPlaylist = { addingToPlaylist = true },
            showLyricsFull = showLyricsFull,
            onDismissLyricsFull = { showLyricsFull = false },
            // Only the poster layout lost its equalizer button, so only it needs
            // the menu row; the classic layout keeps its header button and would
            // otherwise show the same action twice.
            onOpenEqualizer = if (HomePrefs.equalizerEnabled && appleInspired) {
                {
                    showSongMenu = false
                    eqOpen = true
                }
            } else {
                null
            },
            onOpenAmbient = { onOpenAmbient() },
            onBrowse = onBrowse
        )
    }
    }

    // Equalizer studio: full-screen overlay in the activity window (not a
    // Dialog — the Dialog's status-bar inset left a transparent strip above
    // its header), kept OUT of the scrollable Column so it is not nested
    // inside verticalScroll.
    if (eqOpen) {
        EqualizerContent(onDismiss = { eqOpen = false })
    }
}



@Composable
private fun ArtBox(side: Dp, title: String, videoId: String, thumbnailUrl: String? = null, playing: Boolean = false, canvas: CanvasArtwork? = null, modifier: Modifier = Modifier) {
    val glassOn = glassEnabled()
    val shape = RoundedCornerShape(24.dp)
    // modifier rides the OUTER box so the alpha fades the art and its extrusion together.
    Box(modifier = modifier.size(side)) {
        // The extrusion every other chunky element in this sheet has. The artwork was the
        // one that lacked it, which is why the big art read flat next to the buttons.
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 6.dp, y = 6.dp)
                    .size(side)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Box(
            modifier = Modifier
                .size(side)
                .clip(shape)
                .background(MintTeal)
                .border(if (glassOn) GlassEdgeWidth else 4.dp, if (glassOn) GlassEdgeColor else BorderBlack, shape),
            contentAlignment = Alignment.Center
        ) {
            ArtImage(artUrls(videoId, thumbnailUrl), title, animate = playing)
            // Animated canvas (Echo): looping clip over the cover when one
            // was fetched for this song; absent -> static art stays.
            if (canvas != null) {
                CanvasArtworkPlayer(
                    primaryUrl = canvas.animated,
                    fallbackUrl = canvas.videoUrl,
                    isPlaying = playing,
                    clipStartMs = canvas.clipStartMs,
                    clipEndMs = canvas.clipEndMs,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Nothing hardware crop marks over the cover, under the ink frame.
            if (isNothingTheme()) {
                NothingCropMarks(Modifier.fillMaxSize())
            }
            // The black frame, redrawn ON TOP. A child draws after the parent's own draw
            // modifiers, so the border above was painted over by the fillMaxSize photo and
            // by the letter tile — the art had no black edge at all. Sibling, declared last.
            Box(modifier = Modifier.fillMaxSize().clip(shape).border(if (glassOn) GlassEdgeWidth else 4.dp, if (glassOn) GlassEdgeColor else BorderBlack, shape))
        }
    }
}

/**
 * Album-art URLs, best first. [ArtImage] renders the first one that loads.
 *
 * Echo's order: the song's own artwork resized large first — a square
 * `lh3.googleusercontent.com` album cover at `=w1200-h1200` beats the
 * 16:9 video frame for a square/portrait box, and resizing is what makes
 * it large (the stored URL tops out around 544px). Then the ytimg ladder
 * maxresdefault -> hq720 (same 16:9 frame, still sharp), then the stored
 * URL untouched as the last resort before the letter tile. For non-Google
 * queue art (already a ytimg variant or an unknown host) maxres leads,
 * as before.
 *
 * Local songs are the exception and keep the queue URL first: their videoId is
 * `local:content://…`, so i.ytimg.com has nothing for them and the MediaStore uri
 * is the only artwork that exists.
 */
internal fun artUrls(videoId: String, thumbnailUrl: String?): List<String> {
    if (videoId.isBlank()) return emptyList()
    val queueArt = thumbnailUrl?.takeIf { it.isNotBlank() }
    return if (videoId.startsWith("local:")) {
        // A queue saved before the album-art repair can still say albumart/0.
        // The track URI is embedded in the id, so use it rather than showing a
        // letter tile for a file that has a cover.
        val track = videoId.removePrefix("local:")
        listOfNotNull(queueArt?.takeIf { !it.endsWith("/albumart/0") } ?: track)
    } else {
        val out = LinkedHashSet<String>()
        val queueHiRes = hiResArtUrl(queueArt)
        val queueIsGoogleArt = queueArt != null &&
            (queueArt.contains("googleusercontent.com") || queueArt.contains("yt3.ggpht.com"))
        if (queueIsGoogleArt && queueHiRes != null) out.add(queueHiRes)
        out.add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
        out.add("https://i.ytimg.com/vi/$videoId/hq720.jpg")
        queueHiRes?.let(out::add)
        queueArt?.let(out::add)
        out.toList()
    }
}

/**
 * First candidate that loads wins; a song with no usable art lands on the letter tile.
 * The next URL renders itself straight out of the error slot, so there is no retry state
 * to reset and no request goes out until the one before it has actually failed.
 */
@Composable
// Internal (not private) so Ambient mode can reuse the same hi-res ladder
// instead of stretching the small stored queue thumbnail full-screen.
internal fun ArtImage(urls: List<String>, title: String, animate: Boolean = false) {
    val url = urls.firstOrNull()
    if (url == null) {
        SheetLetter(title, 64)
        return
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().then(Modifier.animatedCoverArt(animate)),
        loading = { SheetLetter(title, 64) },
        error = { ArtImage(urls.drop(1), title, animate) }
    )
}

@Composable
/**
 * A chunky extruded button.
 *
 * [tint] is the ink drawn on [bg], defaulting to `onSurface`. It was previously hardcoded,
 * which meant any non-`onSurface` background got `onSurface` ink regardless of whether
 * that was readable -- the play/pause button is the case that mattered: on `primary` pink
 * in Classic80s Vox that is 3.8:1, while the MiniPlayer's same action on `secondary` is
 * well clear. Passing the pair keeps the two screens identical by construction.
 */
/**
 * Kate-style artwork gestures: double-tap (centre = configured action, sides
 * seek by the configured step when sides are on) and long-press. Resolution
 * of the action string is the caller's [runKatePlayerAction].
 */
private fun Modifier.kateGestures(
    vm: PlayerViewModel,
    enabled: Boolean = true,
    runAction: (String) -> Unit
): Modifier = pointerInput(vm, enabled) {
    if (!enabled) return@pointerInput
    detectTapGestures(
        onDoubleTap = { offset ->
            val sides = KatePlayerPrefs.doubleTapSides
            val action = when {
                sides && offset.x < size.width / 3f -> "rewind"
                sides && offset.x > size.width * 2f / 3f -> "forward"
                else -> KatePlayerPrefs.doubleTapAction
            }
            if (action.isNotBlank() && action != KatePlayerPrefs.GESTURE_NONE) runAction(action)
        },
        onLongPress = {
            val action = KatePlayerPrefs.longPressAction
            if (action.isNotBlank() && action != KatePlayerPrefs.GESTURE_NONE) runAction(action)
        }
    )
}

/** Kate PlayerActions.run, mapped onto Jukebox's player + host callbacks. */
private fun runKatePlayerAction(
    action: String,
    vm: PlayerViewModel,
    context: android.content.Context,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onMenu: () -> Unit,
    onEqualizer: () -> Unit
) {
    val stepMs = KatePlayerPrefs.seekStepSeconds * 1000L
    when (action) {
        KatePlayerPrefs.SLOT_SHUFFLE -> vm.toggleShuffle()
        KatePlayerPrefs.SLOT_REPEAT -> vm.toggleRepeat()
        KatePlayerPrefs.SLOT_FAVORITE -> vm.toggleLike()
        KatePlayerPrefs.SLOT_LYRICS -> onLyrics()
        KatePlayerPrefs.SLOT_QUEUE -> onQueue()
        KatePlayerPrefs.SLOT_MENU -> onMenu()
        KatePlayerPrefs.SLOT_REWIND -> vm.seekBy(-stepMs)
        KatePlayerPrefs.SLOT_FORWARD -> vm.seekBy(stepMs)
        KatePlayerPrefs.SLOT_PREVIOUS -> vm.previous()
        KatePlayerPrefs.SLOT_NEXT -> vm.next()
        KatePlayerPrefs.SLOT_VISUALIZER -> {
            val next = if (KatePlayerPrefs.visualizerStyle == KatePlayerPrefs.VIS_OFF) {
                KatePlayerPrefs.VIS_BARS
            } else {
                KatePlayerPrefs.VIS_OFF
            }
            KatePlayerPrefs.visualizerStyle = next
            android.widget.Toast.makeText(
                context,
                if (next == KatePlayerPrefs.VIS_OFF) "Visualiser off" else "Visualiser on",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        KatePlayerPrefs.GESTURE_PLAY_PAUSE -> vm.togglePlay()
        KatePlayerPrefs.GESTURE_QUEUE -> onQueue()
        KatePlayerPrefs.GESTURE_MENU -> onMenu()
        KatePlayerPrefs.GESTURE_LYRICS -> onLyrics()
    }
}

/** One configurable classic-transport slot (Kate's side/inner slots). */
@Composable
private fun KateSlotButton(
    vm: PlayerViewModel,
    action: String,
    size: androidx.compose.ui.unit.Dp,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onMenu: () -> Unit,
    onEqualizer: () -> Unit
) {
    if (action == KatePlayerPrefs.SLOT_NONE || action.isBlank()) {
        // Reserve the slot's space so NONE doesn't shift the play button.
        Spacer(Modifier.size(size))
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val likedIds by LikeStore.liked.collectAsState()
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    fun run() = runKatePlayerAction(action, vm, context, onLyrics, onQueue, onMenu, onEqualizer)
    when (action) {
        KatePlayerPrefs.SLOT_SHUFFLE -> ChunkyBtn(
            Icons.Filled.Shuffle, "Shuffle",
            if (vm.shuffleOn) primary else surface, size
        ) { run() }
        KatePlayerPrefs.SLOT_REPEAT -> ChunkyBtn(
            if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            "Repeat",
            if (vm.repeatMode != Player.REPEAT_MODE_OFF) primary else surface, size
        ) { run() }
        KatePlayerPrefs.SLOT_FAVORITE -> ChunkyBtn(
            if (vm.currentVideoId in likedIds) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            "Favourite",
            if (vm.currentVideoId in likedIds) primary else surface, size
        ) { run() }
        KatePlayerPrefs.SLOT_LYRICS -> ChunkyBtn(Icons.Filled.Lyrics, "Lyrics", surface, size) { run() }
        KatePlayerPrefs.SLOT_QUEUE -> ChunkyBtn(Icons.AutoMirrored.Filled.QueueMusic, "Queue", surface, size) { run() }
        KatePlayerPrefs.SLOT_MENU -> ChunkyBtn(Icons.Filled.MoreVert, "More options", surface, size) { run() }
        KatePlayerPrefs.SLOT_REWIND -> ChunkyBtn(Icons.Filled.Replay10, "Back", surface, size) { run() }
        KatePlayerPrefs.SLOT_FORWARD -> ChunkyBtn(Icons.Filled.Forward10, "Forward", surface, size) { run() }
        KatePlayerPrefs.SLOT_PREVIOUS -> ChunkyBtn(Icons.Filled.SkipPrevious, "Previous", surface, size) { run() }
        KatePlayerPrefs.SLOT_NEXT -> ChunkyBtn(Icons.Filled.SkipNext, "Next", surface, size) { run() }
        KatePlayerPrefs.SLOT_VISUALIZER -> ChunkyBtn(Icons.Filled.BarChart, "Visualiser", surface, size) { run() }
        else -> Unit
    }
}

@Composable
private fun ChunkyBtn(
    icon: ImageVector,
    description: String,
    bg: Color,
    size: Dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    KatePlayerPrefs.version
    val preset = KatePlayerPrefs.buttonPreset
    // Liquid glass everywhere: glass circles sampling the player backdrop
    // (Echo-style), no chunky paint/border/shadow underneath.
    val glass = glassEnabled()
    val shape = if (glass) CircleShape else chunkyButtonShape(preset, size)
    val shadowOff = if (glass || preset == KatePlayerPrefs.BUTTON_MINIMAL) 0.dp else 4.dp
    Box {
        if (!glass) {
            Box(
                modifier = Modifier
                    .offset(x = shadowOff, y = shadowOff)
                    .size(size)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .then(
                    // App-wide glass: player circles are full glass surfaces.
                    if (glass) Modifier.liquidGlassSurface(shape)
                        .border(GlassEdgeWidth, GlassEdgeColor, shape)
                    else Modifier.background(bg).border(chunkyButtonBorderWidth(preset), BorderBlack, shape)
                )
        ) {
            Icon(icon, contentDescription = description, tint = tint)
        }
    }
}

@Composable
private fun SheetLetter(title: String, fontSize: Int) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MintTeal),
        contentAlignment = Alignment.Center
    ) {
        Text(
            title.firstOrNull()?.uppercase() ?: "?",
            fontWeight = FontWeight.Black,
            fontSize = fontSize.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun fmtTime(ms: Long): String {
    val total = (ms / 1000).toInt().coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

/** Connected Bluetooth output name for the Apple player's bottom pill, or null for the built-in speaker. */
@Composable
private fun rememberOutputDeviceName(): String? {
    val context = LocalContext.current
    var name by remember { mutableStateOf(readOutputDeviceName(context)) }
    DisposableEffect(context) {
        val am = context.getSystemService(AudioManager::class.java)
        if (am == null) {
            onDispose { }
        } else {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                    name = readOutputDeviceName(context)
                }

                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                    name = readOutputDeviceName(context)
                }
            }
            am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            onDispose { am.unregisterAudioDeviceCallback(callback) }
        }
    }
    return name
}

private fun readOutputDeviceName(context: Context): String? {
    val am = context.getSystemService(AudioManager::class.java) ?: return null
    val btTypes = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_HEARING_AID
    )
    return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .firstOrNull { it.type in btTypes }
        ?.productName?.toString()
        ?.takeIf { it.isNotBlank() }
}

/**
 * Song menu, playlist picker and fullscreen lyrics, shared by the classic
 * scrolling layout and the Apple-Inspired poster layout. Reads
 * `currentSong()` at draw time so the sheet and the header button can never
 * disagree about which song is playing.
 */
@Composable
private fun PlayerSharedDialogs(
    vm: PlayerViewModel,
    playlistsVm: PlaylistsViewModel?,
    showSongMenu: Boolean,
    onDismissMenu: () -> Unit,
    addingToPlaylist: Boolean,
    onDismissAdd: () -> Unit,
    onRequestAddToPlaylist: () -> Unit,
    showLyricsFull: Boolean,
    onDismissLyricsFull: () -> Unit,
    // Player-scope equalizer hook: the menu row closes the sheet and opens the
    // studio. Null when the equalizer is switched off in Home preferences.
    onOpenEqualizer: (() -> Unit)? = null,
    // Ambient mode entry in the overflow menu (moved out of the top row).
    onOpenAmbient: (() -> Unit)? = null,
    // Detail navigation for View artist / View album (same route MainActivity wires).
    onBrowse: (String, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val likedIds by LikeStore.liked.collectAsState()
    val dislikedIds by LikeStore.disliked.collectAsState()
    val menuSong = vm.currentSong()
    var showingInfo by remember { mutableStateOf<SearchResult?>(null) }
    var offsetFor by remember { mutableStateOf<SearchResult?>(null) }
    var showLyricsProviderPicker by remember { mutableStateOf(false) }
    var showEditLyrics by remember { mutableStateOf(false) }

    if (showSongMenu && menuSong != null) {
        SongMenuSheet(
            song = menuSong,
            isDownloaded = JukeboxDownloads.isDownloaded(menuSong.videoId),
            onDismiss = onDismissMenu,
            onPlayNext = { vm.playNext(menuSong); onDismissMenu() },
            onAddToQueue = { vm.addToQueue(menuSong); onDismissMenu() },
            onStartRadio = { vm.startRadio(); onDismissMenu() },
            // Player-only transport section (this sheet is only opened from the
            // player here, so shuffle/repeat rows belong). Menu stays open so
            // the row label flips to the new state.
            onToggleShuffle = { vm.toggleShuffle() },
            shuffleOn = vm.shuffleOn,
            onCycleRepeat = { vm.toggleRepeat() },
            repeatModeLabel = when (vm.repeatMode) {
                Player.REPEAT_MODE_ONE -> "One"
                Player.REPEAT_MODE_ALL -> "All"
                else -> "Off"
            },
            onToggleLike = { vm.toggleLike() },
            liked = vm.currentVideoId in likedIds,
            // Dislike skips the track (Echo), so the menu closes with it.
            onToggleDislike = { vm.toggleDislike(); onDismissMenu() },
            disliked = vm.currentVideoId in dislikedIds,
            // Same picker as search rows: the menu closes first so nothing stacks.
            onAddToPlaylist = { onDismissMenu(); onRequestAddToPlaylist() },
            // Already playing, so a radio from here would only replace it with
            // something else. Left off rather than wired to a surprising action.
            onShare = {
                onDismissMenu()
                scope.launch { jukebox.music.data.Odesli.share(context, menuSong) }
            },
            onDownload = { JukeboxDownloads.enqueue(menuSong); onDismissMenu() },
            onRemoveDownload = { JukeboxDownloads.remove(menuSong.videoId); onDismissMenu() },
            onOpenEqualizer = onOpenEqualizer,
            onOpenAmbient = onOpenAmbient?.let { ambient -> { onDismissMenu(); ambient() } },
            onAdjustLyricsOffset = { offsetFor = menuSong; onDismissMenu() },
            onLyricsProvider = { onDismissMenu(); showLyricsProviderPicker = true },
            onEditLyrics = { onDismissMenu(); showEditLyrics = true },
            onViewArtist = {
                onDismissMenu()
                val bid = menuSong.artistBrowseId
                if (bid.isNotBlank()) {
                    onBrowse(bid, menuSong.artist)
                } else {
                    scope.launch {
                        val results = SearchRepository().search(menuSong.artist, SearchRepository.SearchFilter.ARTISTS).items
                        val found = results.firstOrNull { it.browseId.isNotBlank() && it.title.equals(menuSong.artist, ignoreCase = true) }
                            ?: results.firstOrNull { it.browseId.isNotBlank() }
                        if (found != null) onBrowse(found.browseId, found.title.ifBlank { menuSong.artist })
                        else android.widget.Toast.makeText(context, "No artist found", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onViewAlbum = {
                onDismissMenu()
                val bid = menuSong.albumBrowseId
                if (bid.isNotBlank()) {
                    onBrowse(bid, menuSong.title)
                } else {
                    scope.launch {
                        val found = SearchRepository().search(menuSong.title, SearchRepository.SearchFilter.ALBUMS)
                            .items.firstOrNull { it.browseId.isNotBlank() }
                        if (found != null) onBrowse(found.browseId, found.title.ifBlank { menuSong.title })
                        else android.widget.Toast.makeText(context, "No album found", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onShowInfo = { showingInfo = menuSong; onDismissMenu() },
            onRefetch = {
                onDismissMenu()
                SearchRepository.invalidateStream(menuSong.videoId)
                if (menuSong.videoId == vm.currentVideoId) vm.retryPlayback()
                android.widget.Toast.makeText(context, "Refetched", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }

    val currentLyricsResponse by vm.lyrics.collectAsState()
    if (showLyricsProviderPicker) {
        LyricsProviderPickerDialog(
            currentProviderLabel = currentLyricsResponse?.provider,
            onPick = { vm.applyLyricsProviderOverride(it) },
            onFetch = { vm.applyLyricsProviderOverride(it) },
            onDismiss = { showLyricsProviderPicker = false },
            hasOverride = vm.lyricsProviderOverride != null,
            onReset = { vm.clearLyricsProviderOverride() },
            states = vm.lyricsProviderStates
        )
    }

    if (showEditLyrics) {
        val editSong = menuSong ?: vm.currentSong()
        if (editSong != null) {
            EditLyricsDialog(
                initialText = CustomLyricsStore.get(context, editSong.videoId)
                    ?: currentLyricsResponse?.plainText.orEmpty(),
                hasCustom = CustomLyricsStore.has(context, editSong.videoId),
                onDismiss = { showEditLyrics = false },
                onSave = { text ->
                    CustomLyricsStore.put(context, editSong.videoId, text)
                    if (editSong.videoId == vm.currentVideoId) vm.refreshLyricsAfterCustomEdit()
                    showEditLyrics = false
                },
                onReset = {
                    vm.clearCustomLyricsForCurrent()
                    showEditLyrics = false
                }
            )
        }
    }

    showingInfo?.let { song ->
        SongInfoDialog(
            title = song.title,
            artist = song.artist,
            artworkUrl = song.thumbnailUrl,
            videoId = song.videoId,
            onDismiss = { showingInfo = null }
        )
    }

    offsetFor?.let { song ->
        var offset by remember(song.videoId) {
            mutableStateOf(AppSettings.songLyricsOffset(song.videoId) ?: AppSettings.lyricsOffsetMs.value)
        }
        var hasOverride by remember(song.videoId) {
            mutableStateOf(AppSettings.songLyricsOffset(song.videoId) != null)
        }
        ChunkyWindow(
            title = "Lyrics offset",
            onDismissRequest = { offsetFor = null }
        ) {
            Text(
                song.title,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Offset for this song only: ${if (offset > 0) "+" else ""}$offset ms" +
                    if (hasOverride) "" else " (following the global offset)",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChunkyAction(
                    label = "-100 ms",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        offset = (offset - 100).coerceIn(-3000, 3000)
                        AppSettings.setSongLyricsOffset(song.videoId, offset)
                        hasOverride = true
                    }
                )
                ChunkyAction(
                    label = "+100 ms",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        offset = (offset + 100).coerceIn(-3000, 3000)
                        AppSettings.setSongLyricsOffset(song.videoId, offset)
                        hasOverride = true
                    }
                )
            }
            if (hasOverride) {
                Spacer(modifier = Modifier.height(8.dp))
                ChunkyAction(
                    label = "Reset to global offset",
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    onClick = {
                        AppSettings.clearSongLyricsOffset(song.videoId)
                        offset = AppSettings.lyricsOffsetMs.value
                        hasOverride = false
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Done",
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                onClick = { offsetFor = null }
            )
        }
    }

    if (addingToPlaylist && menuSong != null && playlistsVm != null) {
        val allPlaylists by playlistsVm.playlists.collectAsState()
        AddToPlaylistDialog(
            songs = listOf(menuSong),
            playlists = allPlaylists,
            onAddToExisting = { id ->
                scope.launch {
                    val result = playlistsVm.addToPlaylist(id, listOf(menuSong))
                    onDismissAdd()
                    toastResult(context, result)
                }
            },
            onCreateWith = { name ->
                scope.launch {
                    playlistsVm.createWithSongs(name, listOf(menuSong))
                    onDismissAdd()
                    Toast.makeText(context, "Added to $name", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = onDismissAdd
        )
    }

    // Fullscreen lyrics: edge-to-edge dialog (under the status bar too),
    // plain Echo-style lines on the bare background (no card). The close
    // button auto-hides after a few seconds; tap empty space to bring it
    // back, and pull down from the top edge to drop the dialog away.
    // Back closes the dialog first.
    if (showLyricsFull) {
        BackHandler { onDismissLyricsFull() }
        val modernFs = LyricsStyleStore.getPageStyle(context) == LyricsPageStyle.MODERN
        var fsControlsVisible by remember { mutableStateOf(true) }
        var fsShowPulse by remember { mutableIntStateOf(0) }
        // Auto-hide off: the close control stays up, so the sung line
        // centres in the fullscreen viewport (same rule as the inline
        // Apple-Inspired lyrics). Exception: with Apple Inspired OFF the
        // fullscreen back button always auto-hides — that layout has no
        // other transient chrome, so a permanent button sits on the lyrics.
        val fsAutoHide = LyricsStyleStore.getAutoHide(context) ||
            !PlayerAppearancePrefs.appleMusicInspired
        LaunchedEffect(showLyricsFull, fsControlsVisible, fsShowPulse) {
            if (showLyricsFull && fsControlsVisible && fsAutoHide) {
                delay(2500)
                fsControlsVisible = false
            }
        }
        val fsControlsAlpha by animateFloatAsState(
            targetValue = if (fsControlsVisible) 1f else 0f,
            animationSpec = tween(250),
            label = "fsControlsAlpha"
        )
        var fsPullDragPx by remember { mutableFloatStateOf(0f) }
        var fsPullDragging by remember { mutableStateOf(false) }
        var fsPullClosing by remember { mutableStateOf(false) }
        val fsPullAnimated by animateFloatAsState(
            targetValue = when {
                fsPullClosing -> 2600f
                fsPullDragging -> fsPullDragPx
                else -> 0f
            },
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
            label = "fsPullOffset"
        )
        LaunchedEffect(fsPullClosing) {
            if (fsPullClosing) {
                delay(350)
                onDismissLyricsFull()
            }
        }
        // Overlay in the activity window, not a Dialog: a separate dialog
        // window left a strip of the player visible at the top on punch-hole
        // devices whatever its layout params said (the cast to its window
        // could come back null, so setLayout never applied).
        ImmersiveMode(enabled = showLyricsFull && LyricsStyleStore.getHideStatusBar(context))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (modernFs && !PlayerAppearancePrefs.nothingStyle) Color.Transparent
                        else MaterialTheme.colorScheme.background
                    )
                    .offset { IntOffset(0, fsPullAnimated.roundToInt()) }
                    .pointerInput(Unit) {
                        detectTapGestures {
                            fsControlsVisible = !fsControlsVisible
                        }
                    }
            ) {
                if (modernFs && !PlayerAppearancePrefs.nothingStyle) {
                    LyricsGradientBackground(
                        artUrl = vm.currentSong()?.thumbnailUrl,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // Pull strip behind everything: only empty top-edge drags land
                // here (the list and the close button consume their own), so
                // lyric scrolling is never stolen.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(96.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { fsPullDragging = true },
                                onDragEnd = {
                                    fsPullDragging = false
                                    if (fsPullDragPx > 120.dp.toPx()) fsPullClosing = true
                                    else fsPullDragPx = 0f
                                },
                                onDragCancel = {
                                    fsPullDragging = false
                                    fsPullDragPx = 0f
                                },
                                onVerticalDrag = { change, amount ->
                                    if (amount > 0f) {
                                        change.consume()
                                        fsPullDragPx = (fsPullDragPx + amount).coerceIn(0f, 2600f)
                                    }
                                }
                            )
                        }
                )
                // Kate lyrics placement: full-size behind fullscreen lyrics,
                // bars grow from the bottom edge. (Bars stay bottom-anchored
                // by the draw itself; the canvas fills the screen.)
                if (KatePlayerPrefs.VIS_PLACE_LYRICS in KatePlayerPrefs.visualizerPlacements) {
                    AudioVisualizer(
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.28f,
                        playing = vm.isPlaying,
                        placement = KatePlayerPrefs.VIS_PLACE_LYRICS
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, top = 40.dp, end = 16.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Transient close button: visible on entry and on tap;
                    // auto-hides only when the auto-hide setting is on.
                    if (fsControlsAlpha > 0.05f && !PlayerAppearancePrefs.appleMusicInspired) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            Box(modifier = Modifier.alpha(fsControlsAlpha)) {
                                ChunkyBtn(Icons.Filled.KeyboardArrowDown, "Close", MaterialTheme.colorScheme.surface, 48.dp, onClick = onDismissLyricsFull)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        LyricsScreen(
                            vm = vm,
                            expanded = true,
                            plain = true,
                            modernStyle = modernFs,
                            plainInk = if (modernFs && !PlayerAppearancePrefs.nothingStyle) Color.White else null,
                            centerActiveLine = true,
                            // Match the inline hero: active line sits ~35% down
                            // the screen instead of jumping to mid-screen.
                            centerFraction = 0.35f,
                            onProviderPicked = { vm.applyLyricsProviderOverride(it) },
                            onInteract = {
                                fsControlsVisible = true
                                fsShowPulse++
                            }
                        )
                    }
                }
            }
    }
}

/**
 * Apple-Inspired poster layout: Echo's hierarchy (top pill over full-bleed
 * artwork, title block, seek, transport, volume, bottom toolbar) with every
 * control rebuilt in solid Jukebox 3D — cream/yellow chunky plates with the
 * 3dp ink border and hard offset shadow. Nothing here is translucent glass.
 * The artwork itself stays clean and unframed: the Apple Music backdrop's
 * sharp cover layer is the hero, with no extrusion box around it.
 */
@Composable
private fun AppleInspiredPlayerBody(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onOpenLyricsFull: () -> Unit,
    hideVolume: Boolean,
    vol: Int,
    volMax: Int,
    onVolChange: (Int) -> Unit,
    onShowMenu: () -> Unit,
    onOpenAmbient: () -> Unit,
    transportFill: Color,
    transportInk: Color,
    alreadySaved: Boolean,
    onDownload: () -> Unit,
    swipeSongs: Boolean,
    backdropStyle: PlayerBackgroundStyle,
    closeRequested: Boolean,
    vinylSpin: Float = 0f
) {
    val glassOn = glassEnabled()
    val bg = MaterialTheme.colorScheme.background
    val context = LocalContext.current
    // Title plate tint sampled from the cover (see FullSheetPlayerContent).
    val plateAccent = jukebox.music.ui.components.rememberArtworkAccentOrNull(
        vm.currentSong()?.thumbnailUrl
    )
    val plateColor = plateAccent ?: MaterialTheme.colorScheme.tertiary
    val plateInk = if (plateColor.luminance() > 0.45f) Color.Black else Color.White
    var showSleepDialog by remember { mutableStateOf(false) }
    val outputName = rememberOutputDeviceName()
    val modernLyrics = LyricsStyleStore.getPageStyle(context) == LyricsPageStyle.MODERN
    val autoHideLyrics = LyricsStyleStore.getAutoHide(context)
    val appleNothingTokens = rememberNothingTokens()
    val lyricsInk = if (PlayerAppearancePrefs.nothingStyle) appleNothingTokens.textPrimary else Color.White
    val likedIds by LikeStore.liked.collectAsState()
    val dislikedIds by LikeStore.disliked.collectAsState()
    val isLiked = vm.currentVideoId in likedIds
    val isDisliked = vm.currentVideoId in dislikedIds
    val showSeekButtons by AppSettings.showSeekButtons.state.collectAsState()
    KatePlayerPrefs.version
    val vinylOnApple = KatePlayerPrefs.playerLayout == KatePlayerPrefs.LAYOUT_VINYL
    val lyricsNowApple by vm.lyrics.collectAsState()
    // Lyrics crossfade, Echo-style: the artwork (and the backdrop art under
    // the bare-background layer below) fades out over 500ms while the plain
    // lyrics fade in. Keyed off showLyrics, same as the classic layout.
    val artAlpha by animateFloatAsState(
        targetValue = if (showLyrics) 0f else 1f,
        animationSpec = tween(500),
        label = "appleArtAlpha"
    )
    // Lyric controls (back + fullscreen) show on entry/tap, then auto-hide.
    var lyricsControlsVisible by remember { mutableStateOf(true) }
    var lyricsShowPulse by remember { mutableIntStateOf(0) }
    LaunchedEffect(showLyrics, lyricsControlsVisible, lyricsShowPulse) {
        if (showLyrics && lyricsControlsVisible && autoHideLyrics) {
            delay(2500)
            lyricsControlsVisible = false
        }
    }
    // Pull-down-to-close with Echo's sheet feel: the whole player follows
    // the finger, springs back under the threshold, and drops away past it.
    var pullDragPx by remember { mutableFloatStateOf(0f) }
    var pullDragging by remember { mutableStateOf(false) }
    var pullClosing by remember { mutableStateOf(false) }
    // A back gesture raises the same flag a long enough pull does, so the
    // sheet drops away under the same spring and closes after the same beat
    // instead of snapping shut.
    LaunchedEffect(closeRequested) {
        if (closeRequested) pullClosing = true
    }
    val pullAnimated by animateFloatAsState(
        targetValue = when {
            pullClosing -> 2600f
            pullDragging -> pullDragPx
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 400f),
        label = "pullDownOffset"
    )
    LaunchedEffect(pullClosing) {
        if (pullClosing) {
            delay(350)
            onClose()
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        // No chunky frame or extrusion on the art itself.
        // The hero IS the backdrop paint (Echo): every background style gets
        // to show — Apple sharp layer, blur wash, gradient, glow, mesh. An
        // opaque artwork box here covered all of them, which made the style
        // picker do nothing with Apple Inspired on. Default (flat theme
        // background) draws the sharp cover here; Liquid Glass draws its
        // sharp thumbnail as a bounded square in the hero box below (Echo
        // hides its thumbnail only for Apple Music, whose backdrop carries
        // the sharp layer itself). Apple Music needs neither.
        Box(modifier = Modifier.fillMaxSize().alpha(artAlpha)) {
            if (backdropStyle == PlayerBackgroundStyle.DEFAULT && !vinylOnApple) {
                val heroUrls = artUrls(vm.currentVideoId, vm.currentSong()?.thumbnailUrl)
                if (heroUrls.isNotEmpty()) {
                    ArtImage(heroUrls, vm.currentSongTitle, animate = vm.isPlaying)
                }
            }
        }
        // Bare background revealed as the artwork fades — this also covers
        // the Apple backdrop's own artwork layers, exactly like Echo fading
        // its clear-artwork layer to the sheet base.
        // Echo page (not Nothing): transparent here so the root gradient shows
        // through instead of a flat sheet over it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(1f - artAlpha)
                .background(
                    if (modernLyrics && !PlayerAppearancePrefs.nothingStyle) Color.Transparent else bg
                )
        )
        // Bottom scrim so the solid chunky controls stay legible over bright
        // covers. The paint fades to the theme background at the very bottom.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.35f to Color.Transparent,
                            0.55f to (if (modernLyrics && !PlayerAppearancePrefs.nothingStyle) Color.Black else bg).copy(alpha = 0.25f),
                            0.75f to (if (modernLyrics && !PlayerAppearancePrefs.nothingStyle) Color.Black else bg).copy(alpha = 0.65f),
                            1.00f to (if (modernLyrics && !PlayerAppearancePrefs.nothingStyle) Color.Black else bg).copy(alpha = 0.94f)
                        )
                    )
                )
        )
        // Background visualiser: inside this body because its opaque
        // layers above cover the root-level draw in FullSheetPlayer.
        if (KatePlayerPrefs.VIS_PLACE_BACKGROUND in KatePlayerPrefs.visualizerPlacements) {
            AudioVisualizer(modifier = Modifier.fillMaxSize(), alpha = 0.55f, playing = vm.isPlaying)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, pullAnimated.roundToInt()) }
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // No close arrow in this layout: pull down on the artwork to dismiss
        // the player, exactly like Echo's sheet. The equalizer moved into the
        // overflow menu, so this layout no longer needs a corner row at all.

        // Hero: swipe changes song, pull down closes the player. In lyrics
        // mode both are off — the auto-hiding back button (tapped back into
        // view from empty space) exits lyrics instead; the lyric list owns
        // vertical drags there.
        val heroSwipeAnim = remember { Animatable(0f) }
        val heroSwipeScope = rememberCoroutineScope()
        val heroSwipe = if (swipeSongs && !showLyrics) {
            Modifier
                .graphicsLayer { translationX = heroSwipeAnim.value }
                .pointerInput(swipeSongs, showLyrics) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onDragEnd = {
                            val t = totalDrag
                            heroSwipeScope.launch {
                                if (t > 64.dp.toPx()) vm.previous()
                                else if (t < -64.dp.toPx()) vm.next()
                                heroSwipeAnim.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.9f, stiffness = 400f)
                                )
                            }
                        },
                        onDragCancel = {
                            totalDrag = 0f
                            heroSwipeScope.launch {
                                heroSwipeAnim.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.9f, stiffness = 400f)
                                )
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            totalDrag += amount
                            val clamped = totalDrag.coerceIn(-size.width.toFloat(), size.width.toFloat())
                            heroSwipeScope.launch { heroSwipeAnim.snapTo(clamped) }
                        }
                    )
                }
        } else {
            Modifier
        }
        val pullDown = if (!showLyrics) {
            Modifier.pointerInput(Unit) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragStart = { pullDragging = true },
                    onDragEnd = {
                        pullDragging = false
                        if (pullDragPx > 120.dp.toPx()) pullClosing = true
                        else pullDragPx = 0f
                    },
                    onDragCancel = {
                        pullDragging = false
                        pullDragPx = 0f
                    },
                    onVerticalDrag = { change, amount ->
                        if (amount > 0f) {
                            change.consume()
                            pullDragPx = (pullDragPx + amount).coerceIn(0f, 2600f)
                        }
                    }
                )
            }
        } else {
            Modifier
        }
        val lyricsTap = Modifier.pointerInput(showLyrics) {
            detectTapGestures {
                if (showLyrics) lyricsControlsVisible = !lyricsControlsVisible
            }
        }
        val controlsAlpha by animateFloatAsState(
            targetValue = if (showLyrics && lyricsControlsVisible) 1f else 0f,
            animationSpec = tween(250),
            label = "lyricsControlsAlpha"
        )
        // Whole-player controls follow the same auto-hide while lyrics are on
        // (both page modes); off = they never fade. AnimatedVisibility (not
        // alpha) so hidden controls leave the tree and cannot catch taps
        // meant for the lyrics area — taps then land on the hero below.
        val playerControlsShown = !showLyrics || !autoHideLyrics || lyricsControlsVisible
        val playerControlsAlpha by animateFloatAsState(
            targetValue = if (playerControlsShown) 1f else 0f,
            animationSpec = tween(250),
            label = "applePlayerControlsAlpha"
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(heroSwipe)
                .then(pullDown)
                .then(lyricsTap)
                .then(Modifier.kateGestures(vm, enabled = !showLyrics) { action ->
                    runKatePlayerAction(action, vm, context,
                        onLyrics = onToggleLyrics,
                        onQueue = onOpenQueue,
                        onMenu = onShowMenu,
                        onEqualizer = onShowMenu)
                })
        ) {
            // The bounded square thumbnail shown over non-Apple backdrops
            // was only for the removed mesh style; Apple Music already paints
            // the sharp full-bleed cover, so no hero thumb is needed here.
            if (vinylOnApple && artAlpha > 0f) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().alpha(artAlpha),
                    contentAlignment = Alignment.Center
                ) {
                    val discSize = (minOf(maxWidth, maxHeight) - 32.dp).coerceAtLeast(0.dp)
                    VinylPanel(
                        size = discSize,
                        artUrl = vm.currentSong()?.thumbnailUrl,
                        isPlaying = vm.isPlaying && !showLyrics,
                        playbackFraction = if (vm.durationMs > 0L) vm.positionMs.toFloat() / vm.durationMs else 0f,
                        tonearm = KatePlayerPrefs.vinylTonearm,
                        degreesPerSecond = KatePlayerPrefs.vinylDegreesPerSecond(),
                        spinAngle = vinylSpin
                    )
                }
            }
            if (showLyrics || artAlpha < 1f) {
                LyricsScreen(
                    vm = vm,
                    expanded = true,
                    plain = true,
                    modernStyle = modernLyrics,
                    plainInk = if (modernLyrics) lyricsInk else null,
                    plainControlsVisible = lyricsControlsVisible,
                    onInteract = {
                        lyricsControlsVisible = true
                        lyricsShowPulse++
                    },
                    onFullScreen = onOpenLyricsFull,
                    onProviderPicked = { vm.applyLyricsProviderOverride(it) },
                    // Always centred (user report): with auto-hide on the
                    // top-anchored follow put the sung line down by the title.
                    centerActiveLine = true,
                    modifier = Modifier.fillMaxSize().alpha(1f - artAlpha)
                )
            }
            // Modern page: no close-lyrics button floating over the lyrics.
            if (controlsAlpha > 0.05f && !modernLyrics) {
                Box(modifier = Modifier.padding(16.dp).alpha(controlsAlpha)) {
                    ChunkyBtn(
                        Icons.Filled.KeyboardArrowDown, "Close lyrics",
                        MaterialTheme.colorScheme.surface, 44.dp,
                        onClick = onToggleLyrics
                    )
                }
            }
        }

        // Floating controls over the artwork scrim — no opaque deck. Every
        // control is still the solid chunky 3D family.
        if (playerControlsShown || playerControlsAlpha > 0.05f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(playerControlsAlpha)
        ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Title plate + overflow, Echo's title-row hierarchy.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (!glassOn) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .offset(x = 5.dp, y = 5.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.outline)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(if (glassOn) Modifier.liquidGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(plateColor))
                                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = vm.currentSongTitle,
                                    fontFamily = if (PlayerAppearancePrefs.nothingStyle) DotMatrixFontFamily else FontFamily.Default,
                                    fontWeight = if (PlayerAppearancePrefs.nothingStyle) FontWeight.Normal else FontWeight.Black,
                                    fontSize = 20.sp,
                                    color = plateInk,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(
                                        iterations = 1,
                                        initialDelayMillis = 3000,
                                        velocity = 30.dp
                                    )
                                )
                                Text(
                                    text = if (vm.isLoading) "Loading..."
                                    else vm.currentArtist.ifBlank { "Unknown artist" },
                                    fontSize = 12.sp,
                                    color = plateInk.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(
                                        iterations = 1,
                                        initialDelayMillis = 3000,
                                        velocity = 30.dp
                                    )
                                )
                                if (vm.audioSourceLabel.isNotBlank() && vm.audioSourceLabel != "YouTube Music") {
                                    Text(
                                        text = vm.audioSourceLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = plateInk.copy(alpha = 0.9f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (vm.currentSong() != null) {
                            Spacer(modifier = Modifier.width(10.dp))
                            ChunkyBtn(
                                Icons.Filled.ThumbDown, "Dislike",
                                if (isDisliked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface, 44.dp,
                                tint = if (isDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                onClick = { vm.toggleDislike() }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            ChunkyBtn(
                                if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like",
                                if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, 44.dp,
                                tint = if (isLiked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                onClick = { vm.toggleLike() }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            ChunkyBtn(Icons.Filled.MoreVert, "More options", MaterialTheme.colorScheme.surface, 48.dp, onClick = onShowMenu)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val duration = vm.durationMs.coerceAtLeast(1L)
                    JukeboxSeekSlider(
                        value = vm.positionMs.toFloat().coerceIn(0f, duration.toFloat()),
                        onValueChange = { vm.seekTo(it.toLong()) },
                        valueRange = 0f..duration.toFloat(),
                        style = PlayerAppearancePrefs.sliderStyle,
                        isPlaying = vm.isPlaying,
                        dotted = PlayerAppearancePrefs.nothingStyle,
                        modifier = Modifier.fillMaxWidth(),
                        markers = if (KatePlayerPrefs.seekLyricMarkers && duration > 0L)
                            lyricsNowApple?.lines?.map { it.timeMs.toFloat() / duration } ?: emptyList()
                        else emptyList()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            fmtTime(vm.positionMs), fontSize = 12.sp,
                            color = if (PlayerAppearancePrefs.liquidPlayerEffective) Color.White.copy(alpha = 0.85f)
                            else MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            if (KatePlayerPrefs.showRemainingTime) "-" + fmtTime((duration - vm.positionMs).coerceAtLeast(0L))
                            else fmtTime(duration),
                            fontSize = 12.sp,
                            color = if (PlayerAppearancePrefs.liquidPlayerEffective) Color.White.copy(alpha = 0.85f)
                            else MaterialTheme.colorScheme.onBackground
                        )
                    }
                    // Stats-for-nerds badge: live codec/depth/rate of the playing stream.
                    if (jukebox.music.data.AppSettings.statsForNerds.value && vm.liveAudioLabel.isNotBlank()) {
                        Text(
                            vm.liveAudioLabel,
                            fontSize = 11.sp,
                            color = if (PlayerAppearancePrefs.liquidPlayerEffective) Color.White.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Echo's new-design transport: previous, play, next only.
                    // Shuffle/repeat/download/radio live in the 3-dots menu.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChunkyBtn(Icons.Filled.SkipPrevious, "Previous", MaterialTheme.colorScheme.surface, 64.dp, onClick = { vm.previous() })
                        if (showSeekButtons) {
                            ChunkyBtn(Icons.Filled.Replay10, "Back ${KatePlayerPrefs.seekStepSeconds} seconds", MaterialTheme.colorScheme.surface, 56.dp, onClick = { vm.seekBy(-KatePlayerPrefs.seekStepSeconds * 1000L) })
                        }
                        ChunkyPlayButton(
                            playing = vm.isPlaying,
                            onClick = { vm.togglePlay() },
                            size = 84.dp,
                            fill = transportFill,
                            contentColor = transportInk
                        )
                        if (showSeekButtons) {
                            ChunkyBtn(Icons.Filled.Forward10, "Forward ${KatePlayerPrefs.seekStepSeconds} seconds", MaterialTheme.colorScheme.surface, 56.dp, onClick = { vm.seekBy(KatePlayerPrefs.seekStepSeconds * 1000L) })
                        }
                        ChunkyBtn(Icons.Filled.SkipNext, "Next", MaterialTheme.colorScheme.surface, 64.dp, onClick = { vm.next() })
                    }

                    if (!hideVolume) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.VolumeDown,
                                contentDescription = "Mute",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .clickable { onVolChange(0) }
                                    .padding(4.dp)
                            )
                            Slider(
                                value = vol.toFloat().coerceIn(0f, volMax.toFloat()),
                                onValueChange = { v -> onVolChange(v.toInt()) },
                                valueRange = 0f..volMax.toFloat(),
                                colors = if (glassOn) SliderDefaults.colors(
                                    thumbColor = androidx.compose.ui.graphics.Color.White,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = glassIndicatorTint()
                                ) else SliderDefaults.colors(),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Filled.VolumeUp,
                                contentDescription = "Max volume",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .clickable { onVolChange(volMax) }
                                    .padding(4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Bottom pill, Echo-style: Queue left, segmented
                    // Output/Sleep-timer center, Lyrics right. Solid chunky
                    // containers — output shows the connected Bluetooth device
                    // (tap opens Bluetooth settings), timer opens the dialog.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChunkyBtn(
                            Icons.AutoMirrored.Filled.QueueMusic, "Queue",
                            MaterialTheme.colorScheme.surface, 52.dp,
                            onClick = onOpenQueue
                        )
                        val glassPill = PlayerAppearancePrefs.liquidPlayerEffective &&
                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                            LocalLiquidBackdrop.current != null
                        Box {
                            if (!glassPill) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .offset(x = 4.dp, y = 4.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.outline)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(if (glassPill) RoundedCornerShape(percent = 50) else RoundedCornerShape(16.dp))
                                    .then(
                                        if (glassPill) Modifier.liquidGlassSurface(
                                            RoundedCornerShape(percent = 50)
                                        ).border(GlassEdgeWidth, GlassEdgeColor, RoundedCornerShape(percent = 50))
                                        else Modifier.background(MaterialTheme.colorScheme.surface)
                                            .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
                                    )
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val bt = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            runCatching { context.startActivity(bt) }
                                                .onFailure {
                                                    context.startActivity(
                                                        Intent(Settings.ACTION_SOUND_SETTINGS)
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.VolumeUp,
                                        contentDescription = "Output device",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = outputName ?: "Output",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        modifier = Modifier.widthIn(max = 90.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(28.dp)
                                        .background(
                                            if (glassPill) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                            else BorderBlack
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (vm.sleepTimerActive) MaterialTheme.colorScheme.primary
                                            else if (glassPill) Color.Transparent
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .clickable { showSleepDialog = true }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Timer,
                                        contentDescription = "Sleep timer",
                                        tint = if (vm.sleepTimerActive) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            vm.sleepTimerActive -> fmtTime(vm.sleepTimerRemainingMs)
                                            vm.sleepAfterTrack -> "End"
                                            else -> "Timer"
                                        },
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        color = if (vm.sleepTimerActive) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        ChunkyBtn(
                            Icons.Filled.Lyrics, if (showLyrics) "Hide lyrics" else "Lyrics",
                            if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, 52.dp,
                            onClick = onToggleLyrics
                        )
                    }
                }
                }
        }
        }
    }

    if (showSleepDialog) {
        SleepTimerDialog(vm = vm, onDismiss = { showSleepDialog = false })
    }
}

@Composable
private fun SleepTimerDialog(vm: PlayerViewModel, onDismiss: () -> Unit) {
    ChunkyWindow(title = "Sleep timer", onDismissRequest = onDismiss) {
                    if (vm.sleepTimerActive) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Stops in ${fmtTime(vm.sleepTimerRemainingMs)}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    } else if (vm.sleepAfterTrack) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Stops after this track",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.startSleepAfterTrack()
                                onDismiss()
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = "After this track",
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    listOf(5, 10, 15, 20, 30, 45, 60).forEach { mins ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.startSleepTimer(mins)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "$mins minutes",
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (vm.sleepTimerActive || vm.sleepAfterTrack) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.cancelSleepTimer()
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "Turn off timer",
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "Close",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { onDismiss() }
                                .padding(8.dp)
                        )
                    }
    }
}

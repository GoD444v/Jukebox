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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import coil3.compose.SubcomposeAsyncImage
import jukebox.music.data.AppSettings
import jukebox.music.data.HomePrefs
import jukebox.music.data.LikeStore
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerBackgroundStyle
import jukebox.music.data.PlayerLayoutStyle
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.data.models.LyricsPageStyle
import jukebox.music.data.models.LyricsStyleStore
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.ui.components.AddToPlaylistDialog
import jukebox.music.ui.components.CassettePanel
import jukebox.music.ui.components.ChunkyPlayButton
import jukebox.music.ui.components.ImmersiveMode
import jukebox.music.ui.components.JukeboxSeekSlider
import jukebox.music.ui.components.LyricsGradientBackground
import jukebox.music.ui.components.NothingCropMarks
import jukebox.music.ui.components.PlayerBackdrop
import jukebox.music.ui.components.isNothingTheme
import jukebox.music.ui.components.rememberNothingTokens
import jukebox.music.ui.components.SongMenuSheet
import jukebox.music.ui.components.VinylPanel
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
    onBrowse: (String, String) -> Unit = { _, _ -> }
) {
    var showSongMenu by remember { mutableStateOf(false) }
    var addingToPlaylist by remember { mutableStateOf(false) }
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
    // Kate player layout (Big Art / Minimal / Vinyl / Cassette / Card). Any
    // non-Classic layout replaces both sheet bodies below; Classic keeps the
    // pre-existing Apple-Inspired toggle behaviour untouched.
    val kateLayout = PlayerAppearancePrefs.playerLayout
    val useKateLayout = kateLayout != PlayerLayoutStyle.CLASSIC
    val swipeSongs = PlayerAppearancePrefs.swipeToChangeSong
    val backdropStyle = PlayerAppearancePrefs.backgroundStyle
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
    // The wash is blurred, so an always-generated thumbnail beats
    // maxresdefault here: it exists for far more videos and cannot 404 into a
    // plain sheet. hqdefault (480px) over mqdefault (320x180): the mesh and
    // blur centre-crop a portrait slice, and 180px tall mushes into mud.
    // Local files keep using their content URI.
    val backdropArt = when {
        vm.currentVideoId.startsWith("local:") -> vm.currentSong()?.thumbnailUrl
        vm.currentVideoId.isNotBlank() ->
            "https://i.ytimg.com/vi/${vm.currentVideoId}/hqdefault.jpg"
        else -> null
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
    val dislikedIds by LikeStore.disliked.collectAsState()
    val currentLiked = vm.currentVideoId in likedIds
    val currentDisliked = vm.currentVideoId in dislikedIds

    // Back does what a pull-down does: lyrics leave first, then the sheet
    // slides away with its own drop animation instead of vanishing. Without
    // this the system back fell through to the activity and closed the app
    // from the player, which is the one screen where back should mean "put
    // this down".
    var sheetClosing by remember { mutableStateOf(false) }
    val sheetOffset by animateFloatAsState(
        targetValue = if (sheetClosing) 2600f else 0f,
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
        if (showLyrics && modernLyrics && !nothingStyle) {
            // Echo page: thumbnail-colour gradient behind the whole player.
            // Buttons and layout below are untouched Jukebox.
            LyricsGradientBackground(
                artUrl = backdropArt,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PlayerBackdrop(
                style = backdropStyle,
                artUrl = backdropArt,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (appleInspired && !useKateLayout) {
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
                transportFill = transportFill,
                transportInk = transportInk,
                alreadySaved = alreadySaved,
                onDownload = {
                    if (!alreadySaved) vm.currentSong()?.let { JukeboxDownloads.enqueue(it) }
                },
                swipeSongs = swipeSongs,
                backdropStyle = backdropStyle,
                closeRequested = sheetClosing
            )
        } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, sheetOffset.roundToInt()) }
                .verticalScroll(rememberScrollState())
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
        val artSide = when (kateLayout) {
            PlayerLayoutStyle.BIG_ART -> 360.dp
            PlayerLayoutStyle.MINIMAL -> 88.dp
            else -> if (appleInspired && !useKateLayout) 300.dp else 280.dp
        }
        // Kate Vinyl/Card panels are 340dp squares and the Cassette is
        // 340dp wide at its 1.6 aspect, all inside the same 360dp box;
        // the box animates to the panel height exactly like the square art.
        val panelHeight = when (kateLayout) {
            PlayerLayoutStyle.VINYL, PlayerLayoutStyle.CARD -> 340.dp
            PlayerLayoutStyle.CASSETTE -> 213.dp
            else -> artSide
        }
        val boxHeight by animateDpAsState(
            targetValue = if (showLyrics) 360.dp else panelHeight,
            animationSpec = tween(500),
            label = "boxHeight"
        )
        // Echo's Apple Music player changes songs with a horizontal flick over
        // the cover. It is opt-in, and the vertical sheet scroll still owns
        // vertical drags because this detector only claims the horizontal axis.
        val swipeModifier = if (swipeSongs && !showLyrics) {
            Modifier.pointerInput(swipeSongs, showLyrics) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onDragEnd = {
                        if (totalDrag > 64.dp.toPx()) vm.previous()
                        else if (totalDrag < -64.dp.toPx()) vm.next()
                    },
                    onDragCancel = { totalDrag = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        totalDrag += amount
                    }
                )
            }
        } else {
            Modifier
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
            val panelProgress = {
                val d = vm.durationMs.coerceAtLeast(1L)
                (vm.positionMs.toFloat() / d.toFloat()).coerceIn(0f, 1f)
            }
            when (kateLayout) {
                PlayerLayoutStyle.VINYL -> VinylPanel(
                    size = 340.dp,
                    isPlaying = vm.isPlaying,
                    active = !showLyrics,
                    tonearm = PlayerAppearancePrefs.vinylTonearm,
                    progress = panelProgress,
                    modifier = Modifier.alpha(artAlpha).then(swipeModifier)
                ) { mod ->
                    Box(
                        modifier = mod
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .border(3.dp, BorderBlack, androidx.compose.foundation.shape.CircleShape)
                    ) {
                        ArtImage(
                            artUrls(vm.currentVideoId, vm.currentSong()?.thumbnailUrl),
                            vm.currentSongTitle
                        )
                    }
                }
                PlayerLayoutStyle.CASSETTE -> CassettePanel(
                    width = 340.dp,
                    labelLine = vm.currentSongTitle,
                    subLine = vm.currentArtist.ifBlank { "Unknown artist" },
                    isPlaying = vm.isPlaying,
                    active = !showLyrics,
                    tapeColor = PlayerAppearancePrefs.cassetteColor,
                    progress = panelProgress,
                    modifier = Modifier.alpha(artAlpha).then(swipeModifier)
                ) { mod ->
                    Box(
                        modifier = mod
                            .clip(RoundedCornerShape(6.dp))
                            .border(2.dp, BorderBlack, RoundedCornerShape(6.dp))
                    ) {
                        ArtImage(
                            artUrls(vm.currentVideoId, vm.currentSong()?.thumbnailUrl),
                            vm.currentSongTitle
                        )
                    }
                }
                PlayerLayoutStyle.CARD -> Box(
                    modifier = Modifier.alpha(artAlpha).then(swipeModifier)
                ) {
                    ArtBox(
                        340.dp,
                        vm.currentSongTitle,
                        vm.currentVideoId,
                        vm.currentSong()?.thumbnailUrl
                    )
                    // Kate's card carries its info as pills on the artwork
                    // (the title block below the card is hidden in this layout).
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 230.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(3.dp, BorderBlack, RoundedCornerShape(50.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                vm.currentSongTitle,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .widthIn(max = 230.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(3.dp, BorderBlack, RoundedCornerShape(50.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                vm.currentArtist.ifBlank { "Unknown artist" },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        ChunkyBtn(
                            if (currentLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like",
                            if (currentLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, 48.dp,
                            tint = if (currentLiked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            onClick = { vm.toggleLike() }
                        )
                        if (vm.currentSong() != null) {
                            ChunkyBtn(
                                Icons.Filled.MoreVert, "More options",
                                MaterialTheme.colorScheme.surface, 48.dp,
                                onClick = { showSongMenu = true }
                            )
                        }
                    }
                }
                else -> ArtBox(
                    artSide,
                    vm.currentSongTitle,
                    vm.currentVideoId,
                    vm.currentSong()?.thumbnailUrl,
                    modifier = Modifier.alpha(artAlpha).then(swipeModifier)
                )
            }
            if (showLyrics || artAlpha < 1f) {
                LyricsScreen(
                    vm = vm,
                    onFullScreen = { showLyricsFull = true },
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
        when {
            kateLayout == PlayerLayoutStyle.CARD -> {
                // Kate's Card layout carries title/artist as pills on the
                // artwork itself, so there is no block under the card.
            }
            kateLayout == PlayerLayoutStyle.MINIMAL -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        vm.currentSongTitle,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (vm.isLoading) "Loading..."
                        else vm.currentArtist.ifBlank { "Unknown artist" },
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChunkyBtn(
                            Icons.Filled.ThumbDown, "Dislike",
                            if (currentDisliked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface, 48.dp,
                            tint = if (currentDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            onClick = { vm.toggleDislike() }
                        )
                        ChunkyBtn(
                            if (currentLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like",
                            if (currentLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, 48.dp,
                            tint = if (currentLiked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            onClick = { vm.toggleLike() }
                        )
                    }
                }
            }
            appleInspired && !useKateLayout -> {
            // Echo's hierarchy: the title and artist sit together, left-aligned,
            // directly under the cover. Jukebox keeps its chunky yellow plate
            // instead of copying Echo's plain text-over-art treatment.
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 5.dp, y = 5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.outline)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiary)
                        .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        vm.currentSongTitle,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onTertiary
                    )
                    Text(
                        if (vm.isLoading) "Loading..."
                        else vm.currentArtist.ifBlank { "Unknown artist" },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.72f)
                    )
                }
            }
            }
        else -> {
            Box {
                Box(
                    modifier = Modifier
                        .offset(x = 5.dp, y = 5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(vm.currentSongTitle, color = MaterialTheme.colorScheme.onSurface)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiary)
                        .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        vm.currentSongTitle,
                        fontFamily = if (nothingStyle) DotMatrixFontFamily else FontFamily.Default,
                        fontWeight = if (nothingStyle) FontWeight.Normal else FontWeight.Black,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            iterations = 1,
                            initialDelayMillis = 3000,
                            velocity = 30.dp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (vm.isLoading) {
                Text("Loading...", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground)
            } else if (vm.currentArtist.isNotBlank()) {
                Text(
                    vm.currentArtist,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(
                        iterations = 1,
                        initialDelayMillis = 3000,
                        velocity = 30.dp
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChunkyBtn(
                    Icons.Filled.ThumbDown, "Dislike",
                    if (currentDisliked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface, 48.dp,
                    tint = if (currentDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    onClick = { vm.toggleDislike() }
                )
                ChunkyBtn(
                    if (currentLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like",
                    if (currentLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, 48.dp,
                    tint = if (currentLiked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    onClick = { vm.toggleLike() }
                )
            }
        }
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
                    // Kate's Card layout always rides its squiggle seek track.
                    style = if (kateLayout == PlayerLayoutStyle.CARD && !nothingStyle) {
                        PlayerSliderStyle.SQUIGGLY
                    } else {
                        PlayerAppearancePrefs.sliderStyle
                    },
                    isPlaying = vm.isPlaying,
                    dotted = nothingStyle,
                    enabled = controlsShown,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmtTime(vm.positionMs), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground)
                    Text(fmtTime(vm.durationMs), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (controlsShown || controlsAlpha > 0.05f) {
        Row(
            modifier = Modifier.fillMaxWidth().alpha(controlsAlpha),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChunkyBtn(
                Icons.Filled.Shuffle, "Shuffle",
                if (vm.shuffleOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, 52.dp,
                onClick = { vm.toggleShuffle() }
            )
            ChunkyBtn(Icons.Filled.SkipPrevious, "Previous", MaterialTheme.colorScheme.surface, 56.dp, onClick = { vm.previous() })
            // Square transport stamp, filled by the chosen button palette.
            ChunkyPlayButton(
                playing = vm.isPlaying,
                onClick = { vm.togglePlay() },
                size = 72.dp,
                fill = transportFill,
                contentColor = transportInk
            )
            ChunkyBtn(Icons.Filled.SkipNext, "Next", MaterialTheme.colorScheme.surface, 56.dp, onClick = { vm.next() })
            ChunkyBtn(
                if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                "Repeat",
                if (vm.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                52.dp,
                onClick = { vm.toggleRepeat() }
            )
        }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Start Radio — Echo's one-tap radio: fresh related songs replace
        // everything after the current one.
        Box {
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
                    .clickable { vm.startRadio() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (vm.isLoadingRadio) {
                    Text(
                        "Finding songs...",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "Start Radio", tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Start Radio",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Lyrics — one tap opens the panel. Full screen is a button INSIDE the
        // panel (LyricsScreen's onFullScreen), so this card is a single target
        // and needs no second affordance of its own.
        Box {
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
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
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Text("Volume", color = BorderBlack) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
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
            }
        )
    }
    }

    // Equalizer studio: a full-screen Dialog, kept OUT of the scrollable Column so it
    // is not nested inside verticalScroll (which can stop the dialog window showing).
    if (eqOpen) {
        EqualizerScreen(onDismiss = { eqOpen = false })
    }
}



@Composable
private fun ArtBox(side: Dp, title: String, videoId: String, thumbnailUrl: String? = null, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    // modifier rides the OUTER box so the alpha fades the art and its extrusion together.
    Box(modifier = modifier.size(side)) {
        // The extrusion every other chunky element in this sheet has. The artwork was the
        // one that lacked it, which is why the big art read flat next to the buttons.
        Box(
            modifier = Modifier
                .offset(x = 6.dp, y = 6.dp)
                .size(side)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outline)
        )
        Box(
            modifier = Modifier
                .size(side)
                .clip(shape)
                .background(MintTeal)
                .border(4.dp, BorderBlack, shape),
            contentAlignment = Alignment.Center
        ) {
            ArtImage(artUrls(videoId, thumbnailUrl), title)
            // Nothing hardware crop marks over the cover, under the ink frame.
            if (isNothingTheme()) {
                NothingCropMarks(Modifier.fillMaxSize())
            }
            // The black frame, redrawn ON TOP. A child draws after the parent's own draw
            // modifiers, so the border above was painted over by the fillMaxSize photo and
            // by the letter tile — the art had no black edge at all. Sibling, declared last.
            Box(modifier = Modifier.fillMaxSize().clip(shape).border(4.dp, BorderBlack, shape))
        }
    }
}

/**
 * Album-art URLs, best first. [ArtImage] renders the first one that loads.
 *
 * The queue's own [thumbnailUrl] is an InnerTube `lh3.googleusercontent.com`
 * thumbnail that tops out around 544px, and it was being tried FIRST — so a 280dp
 * box upscaled a ~544px image and the art read soft. `maxresdefault.jpg` is
 * 1280x720 and has to lead. It does not exist for every track, so the queue
 * thumbnail stays as the second try rather than the art falling to a letter tile.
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
        listOfNotNull("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg", queueArt)
    }
}

/**
 * First candidate that loads wins; a song with no usable art lands on the letter tile.
 * The next URL renders itself straight out of the error slot, so there is no retry state
 * to reset and no request goes out until the one before it has actually failed.
 */
@Composable
private fun ArtImage(urls: List<String>, title: String) {
    val url = urls.firstOrNull()
    if (url == null) {
        SheetLetter(title, 64)
        return
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        loading = { SheetLetter(title, 64) },
        error = { ArtImage(urls.drop(1), title) }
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
private fun ChunkyBtn(
    icon: ImageVector,
    description: String,
    bg: Color,
    size: Dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Box {
        Box(
            modifier = Modifier
                .offset(x = 4.dp, y = 4.dp)
                .size(size)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
    onOpenEqualizer: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val likedIds by LikeStore.liked.collectAsState()
    val dislikedIds by LikeStore.disliked.collectAsState()
    val menuSong = vm.currentSong()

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
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "https://music.youtube.com/watch?v=${menuSong.videoId}"
                            )
                        },
                        null
                    )
                )
            },
            onDownload = { JukeboxDownloads.enqueue(menuSong); onDismissMenu() },
            onRemoveDownload = { JukeboxDownloads.remove(menuSong.videoId); onDismissMenu() },
            onOpenEqualizer = onOpenEqualizer
        )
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
        LaunchedEffect(showLyricsFull, fsControlsVisible, fsShowPulse) {
            if (showLyricsFull && fsControlsVisible && LyricsStyleStore.getAutoHide(context)) {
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
    transportFill: Color,
    transportInk: Color,
    alreadySaved: Boolean,
    onDownload: () -> Unit,
    swipeSongs: Boolean,
    backdropStyle: PlayerBackgroundStyle,
    closeRequested: Boolean
) {
    val bg = MaterialTheme.colorScheme.background
    val context = LocalContext.current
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
        // picker do nothing with Apple Inspired on. Only Default (flat
        // theme background) draws the sharp cover, so the player is never
        // an empty sheet.
        Box(modifier = Modifier.fillMaxSize().alpha(artAlpha)) {
            if (backdropStyle == PlayerBackgroundStyle.DEFAULT) {
                val heroUrls = artUrls(vm.currentVideoId, vm.currentSong()?.thumbnailUrl)
                if (heroUrls.isNotEmpty()) {
                    ArtImage(heroUrls, vm.currentSongTitle)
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
        val heroSwipe = if (swipeSongs && !showLyrics) {
            Modifier.pointerInput(swipeSongs, showLyrics) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onDragEnd = {
                        if (totalDrag > 64.dp.toPx()) vm.previous()
                        else if (totalDrag < -64.dp.toPx()) vm.next()
                    },
                    onDragCancel = { totalDrag = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        totalDrag += amount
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
        ) {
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
        // control is still the solid chunky 3D family. With Liquid Glass the
        // mesh backdrop shows through (hero art skipped above) and the
        // controls sit on a frosted glass plate: blurred saturated cover
        // under a theme tint, fading with the artwork when lyrics open.
        if (playerControlsShown || playerControlsAlpha > 0.05f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(playerControlsAlpha)
        ) {
            if (backdropStyle == PlayerBackgroundStyle.LIQUID_GLASS) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(artAlpha)
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                ) {
                    val glassUrl = artUrls(vm.currentVideoId, vm.currentSong()?.thumbnailUrl).firstOrNull()
                    if (!glassUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = glassUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(
                                ColorMatrix().apply { setToSaturation(1.5f) }
                            ),
                            modifier = Modifier.fillMaxSize().blur(28.dp),
                            loading = {},
                            error = {}
                        )
                    }
                    Box(Modifier.fillMaxSize().background(bg.copy(alpha = 0.45f)))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(BorderBlack)
                    )
                }
            }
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
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .offset(x = 5.dp, y = 5.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.tertiary)
                                    .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = vm.currentSongTitle,
                                    fontFamily = if (PlayerAppearancePrefs.nothingStyle) DotMatrixFontFamily else FontFamily.Default,
                                    fontWeight = if (PlayerAppearancePrefs.nothingStyle) FontWeight.Normal else FontWeight.Black,
                                    fontSize = 20.sp,
                                    color = MaterialTheme.colorScheme.onTertiary,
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
                                    color = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(
                                        iterations = 1,
                                        initialDelayMillis = 3000,
                                        velocity = 30.dp
                                    )
                                )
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(fmtTime(vm.positionMs), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground)
                        Text(fmtTime(duration), fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground)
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
                        ChunkyPlayButton(
                            playing = vm.isPlaying,
                            onClick = { vm.togglePlay() },
                            size = 84.dp,
                            fill = transportFill,
                            contentColor = transportInk
                        )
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
                        Box {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .offset(x = 4.dp, y = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                                        .background(BorderBlack)
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (vm.sleepTimerActive) MaterialTheme.colorScheme.primary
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
                                        text = if (vm.sleepTimerActive) fmtTime(vm.sleepTimerRemainingMs) else "Timer",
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
    Dialog(onDismissRequest = onDismiss) {
        Box {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 4.dp, y = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.outline)
                )
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Sleep timer",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (vm.sleepTimerActive) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Stops in ${fmtTime(vm.sleepTimerRemainingMs)}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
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
                    if (vm.sleepTimerActive) {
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
        }
    }

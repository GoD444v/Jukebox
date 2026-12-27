package jukebox.music.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SpatialAudio
import kotlin.math.roundToInt
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import jukebox.music.data.jukeboxNavDataStore
import kotlinx.coroutines.flow.first
import androidx.lifecycle.viewmodel.compose.viewModel
import jukebox.music.data.BackupManager
import jukebox.music.data.BlockedSongs
import jukebox.music.data.BlockedArtists
import jukebox.music.data.LikeStore
import jukebox.music.data.ExtensionSources
import jukebox.music.data.HiddenLocalSongs
import coil3.compose.AsyncImage
import jukebox.music.data.AppSettings
import jukebox.music.data.AudioQualityOption
import jukebox.music.data.KatePlayerPrefs
import jukebox.music.data.PlaybackEngineOption
import jukebox.music.data.AudioSourceOption
import jukebox.music.data.CustomIconShortcut
import jukebox.music.data.GenreItem
import jukebox.music.data.HomePrefs
import jukebox.music.data.EqStyle
import jukebox.music.data.MiniPlayerStyle
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerBackgroundStyle
import jukebox.music.data.PlayerButtonStyle
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.data.SearchRepository
import jukebox.music.data.StreamQuality
import jukebox.music.data.auth.AccountLibrary
import jukebox.music.data.auth.AccountSyncStatus
import jukebox.music.data.auth.YtAuth
import jukebox.music.data.models.SearchResult
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jukebox.music.JukeboxApplication
import jukebox.music.R
import jukebox.music.data.download.DownloadPrefs
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.ui.components.ChunkyAction
import jukebox.music.ui.components.ChunkyPlayButton
import jukebox.music.ui.components.ChunkyWindow
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.components.MiniPlayerStylePreview
import jukebox.music.ui.components.PlayerBackdrop
import jukebox.music.ui.components.rememberNothingTokens
import jukebox.music.ui.components.playerButtonColors
import jukebox.music.ui.theme.AppFontOptions
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.ui.theme.OnboardingStore
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.ui.theme.toCustom
import jukebox.music.ui.theme.VoxCustom
import jukebox.music.ui.theme.VoxPalette
import jukebox.music.ui.theme.VoxPalettes
import jukebox.music.ui.theme.asNothing
import jukebox.music.ui.theme.paletteById
import jukebox.music.ui.theme.toPalette
import jukebox.music.viewmodel.HomeViewModel
import jukebox.music.viewmodel.PlayerViewModel
import jukebox.music.viewmodel.PlaylistsViewModel

// VoxMusic pattern: every screen reads the palette directly — no MaterialTheme dependency
@Composable
fun SettingsScreen(
    onCustomizeTabs: () -> Unit = {},
    onSignIn: () -> Unit = {},
    auth: YtAuth? = null,
    homeVm: HomeViewModel = viewModel(),
    playlistsVm: PlaylistsViewModel? = null,
    playerVm: PlayerViewModel = viewModel(),
    onOpenAmbient: (() -> Unit)? = null,
    onOpenDisliked: (() -> Unit)? = null
) {
    val picked = ThemeStore.paletteId
    // Nothing app-wide: Settings paints from VoxPalette directly, so wrap it
    // the same way JukeboxTheme wraps the Material scheme.
    val pal = paletteById(picked).let { base ->
        if (PlayerAppearancePrefs.nothingStyle) {
            val dark = when (ThemeStore.mode) {
                "light" -> false
                "dark", "amoled" -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            base.asNothing(dark)
        } else {
            base
        }
    }
    // Sub-screen navigation as a tiny stack: empty = the hub menu, last entry =
    // the current screen (so Appearance's lyrics screens nest one level deeper).
    var stack by remember { mutableStateOf<List<String>>(emptyList()) }
    // Direction for the slide animation: forward on open, backward on back.
    var forward by remember { mutableStateOf(true) }

    // System back (gesture or button) must close the open sub-screen instead of
    // leaving Settings. Before this, the hardware/gesture back had no handler at
    // all, so it fell through to the app and did nothing from a sub-screen.
    BackHandler(enabled = stack.isNotEmpty()) {
        forward = false
        stack = stack.dropLast(1)
    }

    // Hoisted OUTSIDE AnimatedContent on purpose: the hub page's saveable holder
    // inside AnimatedContent is keyed by the null target state and never
    // restored, so Back from a sub-screen always landed at the top. Living at
    // this level, the hub position survives every push/pop below.
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    // The page is taller than the viewport (CLEAR CACHE sat below the fold, so the tap
    // never landed and its window never opened), hence the verticalScroll — but it now
    // lives INSIDE AnimatedContent, one per page. When the hub and every sub-screen
    // shared a single ScrollState, opening a section started already scrolled to
    // wherever the hub was (its top cut off), and Back returned to that same offset.
    // Each page keeps its own position: sub-screens rememberSaveable by section
    // (open at the top first time), the hub uses the hoisted hubScrollState above.
    // Order matters: .background() stays OUTSIDE the scroll so it still paints the full
    // screen when the content is shorter than the viewport, and .padding() stays inside
    // it so the 16dp gutter scrolls away with the content. fillMaxSize() before
    // verticalScroll is what gives the scroll node its finite height — measure the scroll
    // node with an infinite maxHeight and it throws outright.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
    ) {
        // Push/pop animation: opening a screen slides it in from the right, back
        // slides it out to the right (standard Android navigation feel).
        //
        // A tween, not the default spring: a spring settled over roughly a
        // second, and until it finished the new section's offset shadows were
        // clipped by the content transform — the 3D cards visibly appeared
        // late. 200 ms with clip off draws the card and its shadow together.
        AnimatedContent(
            targetState = stack.lastOrNull(),
            transitionSpec = {
                val slide = tween<androidx.compose.ui.unit.IntOffset>(
                    durationMillis = 220,
                    easing = FastOutSlowInEasing
                )
                val fade = tween<Float>(durationMillis = 140)
                val transform = if (forward) {
                    (slideInHorizontally(slide) { it } + fadeIn(fade)) togetherWith
                        (slideOutHorizontally(slide) { -it / 4 } + fadeOut(fade))
                } else {
                    (slideInHorizontally(slide) { -it / 4 } + fadeIn(fade)) togetherWith
                        (slideOutHorizontally(slide) { it } + fadeOut(fade))
                }
                transform.using(SizeTransform(clip = false))
            },
            label = "settings-nav"
        ) { section ->
          val scrollState = if (section == null) hubScrollState
              else rememberSaveable(section, saver = ScrollState.Saver) { ScrollState(0) }
          Column(
              modifier = Modifier
                  .fillMaxSize()
                  .verticalScroll(scrollState)
                  .padding(bottom = jukebox.music.ui.components.LocalBarsBottomPadding.current)
                  .padding(16.dp)
          ) {
            val popBack: () -> Unit = { forward = false; stack = stack.dropLast(1) }
            if (section == null) {
                Column {
                    SettingsHub(
                        pal = pal,
                        auth = auth,
                        onOpenAmbient = onOpenAmbient,
                        onNavigate = { forward = true; stack = stack + it }
                    )
                }
            } else {
                // Swipe right anywhere on a sub-screen to go back, same as the ← button.
                // Nothing else in Settings drags horizontally, so no gesture conflicts.
                Column(
                    modifier = Modifier.pointerInput(section) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onDragEnd = { if (totalDrag > 64.dp.toPx()) popBack() },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                totalDrag += amount
                            }
                        )
                    }
                ) {
                    BackRow(
                        pal = pal,
                        title = sectionTitle(section),
                        onBack = popBack
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    when (section) {
                        "appearance" -> AppearanceHubSection(pal) { forward = true; stack = stack + it }
                        "theme_colours" -> ThemeColoursSection(pal)
                        "ambient_settings" -> AmbientSettingsSection(pal)
                        "player_style" -> PlayerStyleHubSection(pal) { forward = true; stack = stack + it }
                        "player_layout" -> PlayerLayoutSection(pal)
                        "player_seek" -> PlayerSeekSection(pal)
                        "player_visualiser" -> PlayerVisualiserSection(pal) { forward = true; stack = stack + it }
                        "vis_player" -> VisualiserSurfaceSection(pal, KatePlayerPrefs.VIS_PLACE_BACKGROUND)
                        "vis_lyrics" -> VisualiserSurfaceSection(pal, KatePlayerPrefs.VIS_PLACE_LYRICS)
                        "vis_mini" -> VisualiserSurfaceSection(pal, KatePlayerPrefs.VIS_PLACE_MINI)
                        "player_controls" -> PlayerControlsSection(pal)
                        "player_lyrics_motion" -> PlayerLyricsMotionSection(pal)
                        "account" -> if (auth != null) AccountSection(pal, auth, onSignIn)
                        "navigation" -> NavigationSection(pal, onCustomizeTabs)
                        "playback_home" -> PlaybackHomeSection(pal, playerVm, homeVm, playlistsVm)
                        "queue_playback" -> QueuePlaybackSection(pal, playerVm)
                        "dsp" -> DspSection(pal, playerVm)
                        "storage" -> StorageDownloadsSection(pal)
                        "audio_downloads" -> AudioDownloadsSection(pal)
                        "backup" -> BackupUpdateSection(pal, playlistsVm, homeVm)
                        "library" -> LibrarySection(pal, playlistsVm, onOpenDisliked)
                        "lyrics_style" -> LyricsStyleSection()
                        "lyrics" -> LyricsProvidersSection()
                        else -> {}
                    }
                }
            }
          }
        }
    }
}

// ---- The hub menu: banner, category groups, About ----

/**
 * The menu page of Settings: title banner, three groups of category rows (each
 * row opens a sub-screen via [onNavigate]), and the About rows — unchanged.
 */
@Composable
private fun SettingsHub(
    pal: VoxPalette,
    auth: YtAuth?,
    onOpenAmbient: (() -> Unit)? = null,
    onNavigate: (String) -> Unit
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current

    // Title banner — uses palette bg for shadow, pink for highlight
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .offset(x = 5.dp, y = 5.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.outline)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text("Settings", color = pal.onBg)
        }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.pink))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            // Ink flips by luminance under Nothing: pal.pink and pal.onBg are
            // both textPrimary there, so onBg text vanished on the pink pill.
            Text(
                "Settings", fontWeight = FontWeight.Black, fontSize = 16.sp,
                color = if (glassOn) glassOnColor() else if (PlayerAppearancePrefs.nothingStyle) {
                    if (pal.pink.luminance() > 0.5f) BorderBlack else androidx.compose.ui.graphics.Color.White
                } else pal.onBg
            )
        }
    }

    // Search sits directly under the banner and replaces EVERY group while it has a
    // query, which is the one thing a 3,400-line settings page needs: a way in that is
    // not "remember which of seven categories holds the switch".
    // Saveable: the hub leaves composition while a sub-screen is open, and the
    // query must still be here (with its results) when Back returns — Echo
    // keeps it the same way instead of making the user type it again.
    var query by rememberSaveable { mutableStateOf("") }
    Spacer(modifier = Modifier.height(14.dp))
    Box(modifier = Modifier.fillMaxWidth()) {
        // 3D offset shadow, same idiom as every SettingsGroup card.
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Search settings", color = pal.onSurface.copy(alpha = 0.6f)) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = pal.onSurface)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = pal.onSurface,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { query = "" }
                            .padding(7.dp)
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = pal.onSurface,
                unfocusedTextColor = pal.onSurface,
                focusedBorderColor = BorderBlack,
                unfocusedBorderColor = BorderBlack,
                focusedContainerColor = pal.surface,
                unfocusedContainerColor = pal.surface,
                cursorColor = pal.onSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        )
    }
    if (query.isNotBlank()) {
        val results = remember(query) { searchSettings(query) }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsHeader(title = "Results", pal = pal)
        Spacer(modifier = Modifier.height(10.dp))
        if (results.isEmpty()) {
            Text(
                "No setting matches \"$query\"",
                fontSize = 13.sp,
                color = pal.onSurface,
                modifier = Modifier.padding(start = 4.dp)
            )
        } else {
            SettingsGroup(pal = pal) {
                results.forEachIndexed { index, result ->
                    if (index > 0) GroupDivider()
                    HubRow(
                        pal = pal,
                        icon = result.icon,
                        title = result.title,
                        subtitle = result.subtitle,
                        onClick = { onNavigate(result.section) }
                    )
                }
            }
        }
        // Everything below is the normal hub; with a query the results ARE the page.
        return
    }

    if (auth != null) {
        Spacer(modifier = Modifier.height(16.dp))
        SettingsHeader(title = "You", pal = pal)
        Spacer(modifier = Modifier.height(10.dp))
        SettingsGroup(pal = pal) {
            val ytSignedIn by auth.isLoggedIn.collectAsState(initial = false)
            val ytAccount by auth.currentAccount.collectAsState(initial = null)
            HubRow(
                pal = pal,
                icon = Icons.Filled.AccountCircle,
                title = "Your account",
                subtitle = if (ytSignedIn) ytAccount?.email ?: "Signed in"
                else "Sign in to sync playlists and history with YouTube",
                avatarUrl = if (ytSignedIn) ytAccount?.photoUrl else null,
                onClick = { onNavigate("account") }
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Experience", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        HubRow(
            pal = pal,
            icon = Icons.Filled.Palette,
            title = "Appearance",
            subtitle = "Theme & colours, player, lyrics, ambient",
            onClick = { onNavigate("appearance") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Navigation",
            subtitle = "Reorder & hide tabs",
            onClick = { onNavigate("navigation") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Autorenew,
            title = "Playback",
            subtitle = "Autoplay, crossfade, DSP, engine & Home icons",
            onClick = { onNavigate("playback_home") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Queue",
            subtitle = "Restore, shuffle, duplicates",
            onClick = { onNavigate("queue_playback") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.VisibilityOff,
            title = "Library",
            subtitle = "Hidden playlists & local songs",
            onClick = { onNavigate("library") }
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Data", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        HubRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Audio & Downloads",
            subtitle = "Quality, data saver, auto-download",
            onClick = { onNavigate("audio_downloads") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Storage,
            title = "Storage & Downloads",
            subtitle = "Cache, WiFi-only downloads",
            onClick = { onNavigate("storage") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Refresh,
            title = "Backup & Update",
            subtitle = "One-file backup, app updates",
            onClick = { onNavigate("backup") }
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "About", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    var showAbout by remember { mutableStateOf(false) }
    AboutRow(
        icon = Icons.Filled.Star,
        title = "Give a star",
        subtitle = "Star Jukebox on GitHub",
        onClick = { launchUrl(context, "https://github.com/GoD444v/Jukebox") }
    )
    Spacer(modifier = Modifier.height(12.dp))
    AboutRow(
        icon = Icons.Filled.Lightbulb,
        title = "Request a feature",
        subtitle = "Tell us what to build",
        onClick = { launchUrl(context, "https://github.com/GoD444v/Jukebox/issues") }
    )
    Spacer(modifier = Modifier.height(12.dp))
    AboutRow(
        icon = Icons.Filled.BugReport,
        title = "Report an issue",
        subtitle = "Something broken? File it",
        onClick = { launchUrl(context, "https://github.com/GoD444v/Jukebox/issues") }
    )
    Spacer(modifier = Modifier.height(12.dp))
    Spacer(modifier = Modifier.height(12.dp))
    AboutRow(
        icon = Icons.Filled.BugReport,
        title = "Export crash report",
        subtitle = "Share the last crash log if Jukebox ever dies",
        onClick = {
            if (!jukebox.music.CrashHandler.shareLastCrash(context)) {
                android.widget.Toast.makeText(
                    context, "No crash recorded yet", android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    )
    Spacer(modifier = Modifier.height(12.dp))
    AboutRow(
        icon = Icons.Filled.Info,
        title = "About the app",
        subtitle = "Version, license, source",
        onClick = { showAbout = true }
    )
    if (showAbout) {
        val version = remember {
            runCatching {
                context.packageManager
                    .getPackageInfo(context.packageName, 0).versionName
            }.getOrDefault("1.0")
        }
        ChunkyWindow(
            title = "About Jukebox",
            onDismissRequest = { showAbout = false }
        ) {
            Text("Version $version", fontSize = 13.sp, color = pal.onSurface)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Free software under GPL-3.0-or-later. Streams public " +
                    "YouTube content; nothing is hosted here.",
                fontSize = 13.sp,
                color = pal.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChunkyAction(
                label = "View source",
                color = pal.cyan,
                onClick = {
                    showAbout = false
                    launchUrl(context, "https://github.com/GoD444v/Jukebox")
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Close",
                color = pal.bg,
                onClick = { showAbout = false }
            )
        }
    }
}

// ---- Sub-screen chrome ----

/** Chunky back button + section title — replaces the menu while inside a section. */
@Composable
private fun BackRow(pal: VoxPalette, title: String, onBack: () -> Unit) {
    val glassOn = glassEnabled()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 3.dp, y = 3.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = if (glassOn) glassOnColor() else pal.onYellowColor(),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            title,
            fontWeight = FontWeight.Black,
            fontSize = 18.sp,
            color = pal.onBg
        )
    }
}

/** Sub-screen title for a hub category id. */
private fun sectionTitle(section: String?): String = when (section) {
    "appearance" -> "Appearance"
    "theme_colours" -> "Theme & colours"
    "ambient_settings" -> "Ambient mode"
    "player_style" -> "Player style"
    "player_layout" -> "Layout & backdrop"
    "player_seek" -> "Seek bar"
    "player_visualiser" -> "Visualiser"
    "vis_player" -> "Player screen"
    "vis_lyrics" -> "Lyrics"
    "vis_mini" -> "Mini player"
    "player_controls" -> "Buttons & gestures"
    "player_lyrics_motion" -> "Lyrics motion"
    "account" -> "Your account"
    "navigation" -> "Navigation"
    "playback_home" -> "Playback"
    "storage" -> "Storage & Downloads"
    "audio_downloads" -> "Audio & Downloads"
    "queue_playback" -> "Queue"
    "dsp" -> "Playback DSP"
    "backup" -> "Backup & Update"
    "library" -> "Library"
    "lyrics_style" -> "Lyrics style"
    "lyrics" -> "Lyrics"
    else -> "Settings"
}

/**
 * A setting the hub search can find, and the sub-screen that actually holds it.
 *
 * Search jumps to the GROUP rather than to the row: the hub is the only page that
 * owns sub-screen navigation, and a result that opened a group scrolled to one switch
 * would need every section to accept an anchor. Landing on the right screen with the
 * right header is enough to find a switch you already named.
 *
 * [keywords] carries the words people actually type — "wifi", "colour", "amt", "offline"
 * — because the visible title rarely contains them.
 */
private data class SettingDestination(
    val title: String,
    val subtitle: String,
    val section: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val keywords: String
)

private val settingDestinations = listOf(
    SettingDestination("Theme & colours", "Palette, dark mode, AMOLED", "theme_colours", Icons.Filled.Palette, "theme palette colour color dark amoled custom background"),
    SettingDestination("Player style", "Background, slider, buttons, mini player", "player_style", Icons.Filled.PlayArrow, "player background slider buttons mini apple liquid glass layout"),
    SettingDestination("Equalizer", "Studio EQ, presets, preamp and spatial FX", "playback_home", Icons.Filled.PlayArrow, "equalizer eq bass treble preamp studio sound spatial surround reverb"),
    SettingDestination("Modern equalizer", "Echo-style horizontal EQ sliders", "player_layout", Icons.Filled.Equalizer, "modern equalizer eq horizontal sliders"),
    SettingDestination("Equalizer button", "Show the EQ button in the player", "player_layout", Icons.Filled.Equalizer, "equalizer button player show toolbar"),
    SettingDestination("Audio extensions", "Your own 320/lossless servers", "audio_downloads", Icons.Filled.PlayArrow, "extension server addon 320 lossless custom audio source"),
    SettingDestination("App icon", "Change the launcher icon", "theme_colours", Icons.Filled.Star, "icon launcher logo"),
    SettingDestination("Appearance", "Everything visual", "appearance", Icons.Filled.Palette, "appearance themes look"),
    SettingDestination("Navigation tabs", "Reorder or hide bottom tabs", "navigation", Icons.Filled.QueueMusic, "tabs navigation reorder hide bottom bar"),
    SettingDestination("Autoplay", "Keep playing similar songs", "playback_home", Icons.Filled.Autorenew, "autoplay radio endless"),
    SettingDestination("Crossfade", "Blend songs into each other", "playback_home", Icons.Filled.Autorenew, "crossfade gapless transition"),
    SettingDestination("Home layout", "Sections and chips", "playback_home", Icons.Filled.Autorenew, "home feed sections chips"),
    SettingDestination("Music genres", "Genres shown on Home", "playback_home", Icons.Filled.QueueMusic, "genres mood home chips"),
    SettingDestination("Blocked songs", "Songs hidden from Search & Home", "playback_home", Icons.Filled.Block, "block hide song ban"),
    SettingDestination("Restore last queue", "Continue where you stopped", "queue_playback", Icons.Filled.History, "queue restore resume session offline"),
    SettingDestination("Shuffle & repeat", "Persistent shuffle, remember mode", "queue_playback", Icons.Filled.QueueMusic, "shuffle repeat mode persist"),
    SettingDestination("Prevent duplicate tracks", "One copy per song in the queue", "queue_playback", Icons.Filled.QueueMusic, "duplicate dedupe queue"),
    SettingDestination("Auto load more", "Keep the queue going", "queue_playback", Icons.Filled.Autorenew, "auto load more pagination"),
    SettingDestination("Skip on error", "Next song when one fails", "queue_playback", Icons.Filled.SkipNext, "skip error fail play next"),
    SettingDestination("Volume keys with screen off", "Change track without waking", "queue_playback", Icons.Filled.PhoneAndroid, "volume keys screen off hardware"),
    SettingDestination("Resume on Bluetooth", "Start when headphones connect", "queue_playback", Icons.Filled.PhoneAndroid, "bluetooth headset resume"),
    SettingDestination("Stop when app closed", "Pause on swipe-away", "queue_playback", Icons.Filled.Delete, "stop close kill app background"),
    SettingDestination("Pause when muted", "Follow the media volume", "queue_playback", Icons.Filled.Equalizer, "mute volume pause silent"),
    SettingDestination("Podcasts icon on Home", "Show Podcasts shortcut in Home top bar", "playback_home", Icons.Filled.Podcasts, "podcasts icon home top bar shortcut toggle"),
    SettingDestination("Charts icon on Home", "Show Charts shortcut in Home top bar", "playback_home", Icons.Filled.BarChart, "charts icon home top bar shortcut toggle"),
    SettingDestination("Seek buttons", "10-second back and forward buttons", "playback_home", Icons.Filled.Replay10, "seek buttons 10 second replay forward back"),
    SettingDestination("Preload next song", "Resolve upcoming streams ahead of time", "playback_home", Icons.Filled.SkipNext, "preload next song stream cache ahead"),
    SettingDestination("Preload limit", "How many upcoming songs to preload", "playback_home", Icons.Filled.QueueMusic, "preload limit number songs"),
    SettingDestination("Playback engine", "Auto (Try Both), catalogues or YouTube", "playback_home", Icons.Filled.Waves, "playback engine auto try both resolver innertube catalogue"),
    SettingDestination("Lyrics offset", "Shift lyrics timing to match the audio", "lyrics_style", Icons.Filled.Lyrics, "lyrics offset lag delay timing sync ms"),
    SettingDestination("Vinyl Lounge preset", "Spinning vinyl player with copper palette", "player_layout", Icons.Filled.MusicNote, "vinyl lounge preset tonearm record spin disc"),
    SettingDestination("Deep Space preset", "Deep blue-grey palette with pill controls", "player_layout", Icons.Filled.Brush, "midnight preset dark blue pill"),
    SettingDestination("Vinyl player", "Spinning record layout, speed and tonearm", "player_layout", Icons.Filled.MusicNote, "vinyl layout speed tonearm rpm record"),
    SettingDestination("Seek bar", "Thumb, thickness, colour, bubble, markers, waveform, squiggle", "player_seek", Icons.Filled.MusicNote, "seek bar thumb thickness bubble waveform squiggle pill dots markers reactive"),
    SettingDestination("Visualiser", "Live spectrum styles, placements and bars", "player_visualiser", Icons.Filled.BarChart, "visualizer visualiser spectrum bars wave ring pulse"),
    SettingDestination("Buttons & slots", "Button preset and transport slot actions", "player_controls", Icons.Filled.PlayArrow, "button preset slots shuffle repeat icons shape pill sharp"),
    SettingDestination("Player gestures", "Double-tap, long-press, mini player swipes, seek step", "player_controls", Icons.Filled.Replay10, "gestures double tap long press mini swipe seek step"),
    SettingDestination("Sweep other lines", "Non-active lyrics fill word by word", "player_lyrics_motion", Icons.Filled.Lyrics, "sweep lines other synced fill"),
    SettingDestination("Soften other lines", "Blur and fade distant lyric lines", "player_lyrics_motion", Icons.Filled.Lyrics, "soften lines blur fade distant"),
    SettingDestination("Data saver", "Low quality everywhere", "audio_downloads", Icons.Filled.Storage, "data saver mobile limit"),
    SettingDestination("Audio quality", "Wi-Fi and cellular ceiling", "audio_downloads", Icons.Filled.Waves, "quality bitrate wifi cellular high low"),
    SettingDestination("Audio source", "Lossless / 320 kbps catalogues", "audio_downloads", Icons.Filled.Waves, "source jiosaavn monochrome flac lossless 320 high bitrate"),
    SettingDestination("JioSaavn", "320 kbps catalogue switch", "audio_downloads", Icons.Filled.Waves, "jiosaavn saavn 320 catalogue switch"),
    SettingDestination("Monochrome", "Lossless FLAC catalogue switch", "audio_downloads", Icons.Filled.Waves, "monochrome flac lossless catalogue switch"),
    SettingDestination("Animated canvas", "Looping artwork video in the player", "player_style", Icons.Filled.PlayArrow, "canvas animated artwork video loop motion clip"),
    SettingDestination("SponsorBlock", "Skip sponsor segments", "playback_home", Icons.Filled.SkipNext, "sponsorblock sponsor skip segment ad"),
    SettingDestination("Skip silence", "Skip quiet gaps in tracks", "playback_home", Icons.Filled.Equalizer, "silence skip dsp"),
    SettingDestination("Loudness normalisation", "Even out quiet and loud tracks", "playback_home", Icons.Filled.Equalizer, "loudness normalize volume dsp"),
    SettingDestination("Playback speed", "Change song speed", "playback_home", Icons.Filled.PlayArrow, "speed tempo playback dsp"),
    SettingDestination("Pitch", "Shift pitch in semitones", "playback_home", Icons.Filled.Equalizer, "pitch semitone dsp"),
    SettingDestination("High refresh rate", "Use the display's fastest mode", "playback_home", Icons.Filled.PhoneAndroid, "refresh rate hz 90 120 smooth display"),
    SettingDestination("Fonts", "Bundled and custom typefaces", "theme_colours", Icons.Filled.Brush, "font typeface ttf otf custom text"),
    SettingDestination("Ambient mode", "Full-screen artwork and lyrics", "ambient_settings", Icons.Filled.Fullscreen, "ambient fullscreen clock lyrics"),
    SettingDestination("App icon", "Built-in or custom launcher icon", "theme_colours", Icons.Filled.Star, "icon launcher logo custom shortcut"),
    SettingDestination("Download quality", "Applies to new downloads", "audio_downloads", Icons.Filled.Equalizer, "download quality bitrate"),
    SettingDestination("Parallel downloads", "How many songs at once", "audio_downloads", Icons.Filled.QueueMusic, "parallel downloads simultaneous limit"),
    SettingDestination("Auto-download liked songs", "Save your likes offline", "audio_downloads", Icons.Filled.Download, "auto download liked favourites offline"),
    SettingDestination("Auto-download frequent songs", "Save what you replay", "audio_downloads", Icons.Filled.Download, "auto download frequent played offline"),
    SettingDestination("Preload lyrics", "Fetch lyrics before you open them", "playback_home", Icons.Filled.Lyrics, "preload lyrics offline cache"),
    SettingDestination("Wi-Fi only downloads", "Never download on mobile data", "storage", Icons.Filled.Storage, "wifi only downloads mobile data"),
    SettingDestination("Clear cache", "Free space without losing downloads", "storage", Icons.Filled.Delete, "cache clear space storage"),
    SettingDestination("Remove downloads", "Delete every saved song", "storage", Icons.Filled.Download, "downloads remove delete space"),
    SettingDestination("YouTube sync", "Mirror likes and playlists", "account", Icons.Filled.AccountCircle, "youtube sync account sign in like playlist"),
    SettingDestination("Your account", "Sign in or sign out", "account", Icons.Filled.AccountCircle, "account login sign in google youtube"),
    SettingDestination("Backup", "One-file backup and restore", "backup", Icons.Filled.Refresh, "backup export import restore"),
    SettingDestination("App updates", "Check for a new version", "backup", Icons.Filled.Refresh, "update version upgrade release"),
    SettingDestination("Hidden playlists", "Restore playlists you hid", "library", Icons.Filled.VisibilityOff, "hidden hide playlist restore show"),
    SettingDestination("Hidden local songs", "Restore songs you excluded", "library", Icons.Filled.MusicNote, "hidden hide local song restore show exclude"),
    SettingDestination("Lyrics providers", "Sources and translation", "lyrics", Icons.Filled.Lyrics, "lyrics provider translation romanize"),
    SettingDestination("Lyrics style", "Highlight, position, blur, auto-hide", "lyrics_style", Icons.Filled.Lyrics, "lyrics style font size align highlight glow apple vivi metro lyrics position left center right blur auto scroll auto hide controls hide buttons status bar fullscreen ai translation translate modern page"),
    SettingDestination("Auto-hide controls", "While lyrics are on", "lyrics_style", Icons.Filled.Lyrics, "auto hide controls hide buttons lyrics controls fade"),
    SettingDestination("Hide status bar", "Fullscreen lyrics", "lyrics_style", Icons.Filled.Lyrics, "hide status bar fullscreen status clock")
)

/**
 * Matches every word of [query] against title, subtitle and keywords, so "wifi
 * download" narrows instead of returning nothing the way one concatenated string would.
 */
private fun searchSettings(query: String): List<SettingDestination> {
    val words = query.lowercase().trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    val matched = settingDestinations.filter { destination ->
        val haystack = (destination.title + " " + destination.subtitle + " " +
            destination.keywords + " " + sectionTitle(destination.section)).lowercase()
        words.all { haystack.contains(it) }
    }
    // Title matches first (Equalizer beats a keyword-only mention), then
    // subtitle, then keywords-only hits in list order.
    return matched.sortedByDescending { destination ->
        val title = destination.title.lowercase()
        val subtitle = destination.subtitle.lowercase()
        words.sumOf { word ->
            when {
                title.contains(word) -> 3
                subtitle.contains(word) -> 2
                else -> 1
            }
        }
    }.distinctBy { it.title }
}

/** Connected card block with the standard offset shadow — hub rows sit inside it. */
@Composable
private fun SettingsGroup(pal: VoxPalette, content: @Composable ColumnScope.() -> Unit) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp)),
            content = content
        )
    }
}

/** 3dp black divider between connected rows inside a hub group. */
@Composable
private fun GroupDivider() {
    val glassOn = glassEnabled()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (glassOn) GlassEdgeWidth else 3.dp)
            .background(if (glassOn) GlassEdgeColor else BorderBlack)
    )
}

/**
 * Restore the two kinds of thing the library menus can hide.
 *
 * Both lists are restore-only by design: hiding happens where the item lives (a Local
 * song's 3-dot, a playlist's 3-dot), and putting the "hide" control here too would mean
 * two places that do the same thing with different context. What is missing without this
 * screen is the way BACK, which is exactly what a hidden item removes from view.
 */
@Composable
private fun LibrarySection(pal: VoxPalette, playlistsVm: PlaylistsViewModel?, onOpenDisliked: (() -> Unit)? = null) {
    val playlists = playlistsVm?.playlists?.collectAsState()?.value.orEmpty()
    val hiddenPlaylists = playlists.filter { !it.playlist.isSystem && it.playlist.isHidden }
    val hiddenSongs = HiddenLocalSongs.songs

    // Disliked songs lives here now (moved out of the Playlists tab): the
    // list itself is the same detail page the tab card used to open.
    if (onOpenDisliked != null) {
        SettingsHeader(title = "Disliked songs", pal = pal)
        Spacer(modifier = Modifier.height(10.dp))
        SettingsGroup(pal = pal) {
            HiddenEntryRow(
                pal = pal,
                icon = Icons.Filled.ThumbDown,
                title = "Disliked songs",
                subtitle = "Songs you marked with a thumbs-down",
                action = "Open",
                onAction = onOpenDisliked
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    SettingsHeader(title = "Hidden playlists", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        if (hiddenPlaylists.isEmpty()) {
            Text(
                "Nothing hidden. Use a playlist's 3-dot menu → Hide from Playlists.",
                fontSize = 13.sp,
                color = pal.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        } else {
            hiddenPlaylists.forEachIndexed { index, entry ->
                if (index > 0) GroupDivider()
                HiddenEntryRow(
                    pal = pal,
                    icon = Icons.Filled.QueueMusic,
                    title = entry.playlist.name,
                    subtitle = "${entry.songCount} tracks",
                    action = "Show",
                    onAction = { playlistsVm?.setHidden(entry.playlist.id, false) }
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Hidden local songs", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        if (hiddenSongs.isEmpty()) {
            Text(
                "Nothing hidden. Use a song's 3-dot menu → Hide from Local.",
                fontSize = 13.sp,
                color = pal.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        } else {
            hiddenSongs.forEachIndexed { index, entry ->
                if (index > 0) GroupDivider()
                HiddenEntryRow(
                    pal = pal,
                    icon = Icons.Filled.MusicNote,
                    title = entry.title.ifBlank { "Unknown title" },
                    subtitle = entry.artist.ifBlank { "Unknown artist" },
                    action = "Restore",
                    onAction = { HiddenLocalSongs.unhide(entry.filePath) }
                )
            }
        }
    }

    // Local music scan (Laya's storage/local group): the non-music filter and
    // the folder exclusions, applied at the next scan from the Local tab.
    val filterNonMusic by AppSettings.filterNonMusicAudio.state.collectAsState()
    val excludedFolders by AppSettings.excludedLocalFolders.state.collectAsState()
    val excludedSet = remember(excludedFolders) {
        excludedFolders.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }
    var showFolderPicker by remember { mutableStateOf(false) }
    var localFolderOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    val localContext = LocalContext.current
    LaunchedEffect(Unit) {
        val songs = runCatching {
            jukebox.music.data.LocalMusicRepository().all(localContext, includeHidden = true)
        }.getOrDefault(emptyList())
        localFolderOptions = songs.mapNotNull { localFolderSegment(it.filePath) }
            .distinct().sorted()
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Local music scan", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        PlayerSwitchRow(
            title = "Filter non-music audio",
            subtitle = "Hides clips under 30 seconds, voice notes, recordings and system sounds",
            checked = filterNonMusic,
            pal = pal
        ) { AppSettings.filterNonMusicAudio.set(it) }
        GroupDivider()
        if (excludedSet.isEmpty()) {
            Text(
                "No folders excluded. Every scanned folder is included.",
                fontSize = 13.sp,
                color = pal.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
        } else {
            excludedSet.sorted().forEachIndexed { index, folder ->
                if (index > 0) GroupDivider()
                HiddenEntryRow(
                    pal = pal,
                    icon = Icons.Filled.Folder,
                    title = folder,
                    subtitle = "Excluded from the local scan",
                    action = "Include",
                    onAction = {
                        AppSettings.setExcludedLocalFolders(excludedSet - folder)
                    }
                )
            }
        }
        GroupDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showFolderPicker = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = pal.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Exclude a folder", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = pal.onSurface, maxLines = 1)
                Text("Picked from your scanned songs", fontSize = 11.sp, color = pal.onSurface.copy(alpha = 0.7f))
            }
        }
    }

    if (showFolderPicker) {
        ChunkyWindow(
            title = "Exclude a folder",
            onDismissRequest = { showFolderPicker = false }
        ) {
            val candidates = localFolderOptions.filter { it !in excludedSet }
            if (candidates.isEmpty()) {
                Text(
                    "No more folders to exclude. Scan the Local tab first if this list is empty.",
                    fontSize = 13.sp,
                    color = pal.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            } else {
                candidates.forEachIndexed { index, folder ->
                    if (index > 0) GroupDivider()
                    HiddenEntryRow(
                        pal = pal,
                        icon = Icons.Filled.Folder,
                        title = folder,
                        subtitle = "In the local scan",
                        action = "Exclude",
                        onAction = {
                            AppSettings.setExcludedLocalFolders(excludedSet + folder)
                        }
                    )
                }
            }
        }
    }
}

/** "Music/Sub" segment of an absolute audio path, for scan exclusion matching. */
private fun localFolderSegment(filePath: String): String? {
    val relative = filePath.substringAfter("/0/", "")
    val folder = if (relative.isNotBlank()) {
        relative.substringBeforeLast("/", "")
    } else {
        filePath.substringBeforeLast("/", "")
    }
    return folder.trim('/').ifBlank { null }
}

/** One restorable row: what was hidden, and the one button that puts it back. */
@Composable
private fun HiddenEntryRow(
    pal: VoxPalette,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit
) {
    val glassOn = glassEnabled()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                maxLines = 1,
                color = pal.onSurface.copy(alpha = 0.7f)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        // Same chunky pill as the rest of Settings: offset shadow, 2dp border.
        Box {
            if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 2.dp, y = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.bg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(action, color = pal.onSurface, fontSize = 12.sp)
            }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(10.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                    .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    action,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = if (glassOn) glassOnColor() else pal.onYellowColor()
                )
            }
        }
    }
}

/**
 * One tappable hub category row: icon + title + subtitle + chevron. No card of
 * its own — the surrounding SettingsGroup draws the card, like Grit's list items.
 */
@Composable
private fun HubRow(
    pal: VoxPalette,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    avatarUrl: String? = null,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Signed in with a photo: the account row shows the real avatar, not a
        // generic person glyph. Falls back to the icon when there is no photo.
        if (avatarUrl.isNullOrBlank()) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = pal.onSurface,
                modifier = Modifier.size(22.dp)
            )
        } else {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = pal.onSurface
            )
        }
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(20.dp)
        )
    }
}

// ---- Sub-screens ----

/**
 * Appearance: theme palette picker (with the My Palette editor window), lyrics
 * style, and the app-icon switcher with its picker window.
 */
@Composable
private fun AppearanceHubSection(pal: VoxPalette, onOpen: (String) -> Unit) {
    SettingsHeader(title = "Appearance", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        HubRow(
            pal = pal,
            icon = Icons.Filled.Palette,
            title = "Theme & colours",
            subtitle = "${pal.name} · fonts · app icon",
            onClick = { onOpen("theme_colours") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Player style",
            subtitle = "Background, buttons, slider, vinyl, visualiser, gestures",
            onClick = { onOpen("player_style") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Lyrics style",
            subtitle = "Highlight mode · word colour",
            onClick = { onOpen("lyrics_style") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Lyrics",
            subtitle = "Reading, translation, providers",
            onClick = { onOpen("lyrics") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Fullscreen,
            title = "Ambient mode",
            subtitle = "Artwork, title, lyrics, controls, clock, glow",
            onClick = { onOpen("ambient_settings") }
        )
    }
}

@Composable
private fun ThemeColoursSection(pal: VoxPalette) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked = ThemeStore.paletteId
    val dynamicColor by AppSettings.dynamicColor.state.collectAsState()
    var editorOpen by remember { mutableStateOf(false) }
    var showCustomIcon by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(ThemeStore.custom) }

    SettingsHeader(title = "Theme & colours", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    SettingsGroup(pal = pal) {
        PlayerSwitchRow(
            title = "Dynamic colour",
            subtitle = "Material You colours from your wallpaper instead of the palette (Android 12+)",
            checked = dynamicColor,
            pal = pal
        ) { AppSettings.dynamicColor.set(it) }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Palette group — M3 connected list (Grit: leading shape on top, end shape on
    // the bottom, one 3dp divider) and compact, instead of the old full-height card.
    Box {
        // matchParentSize → shadow always matches the real card.
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            val groupShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .then(if (glassOn) Modifier.lightweightGlassSurface(groupShape) else Modifier.background(pal.surface))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, groupShape)
            ) {
                // Header row — Grit ListItem: leading icon + headline + supporting text
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Palette,
                        contentDescription = null,
                        tint = pal.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            "Theme Palette",
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = pal.onSurface
                        )
                        Text(
                            "Selected: ${pal.name}",
                            fontSize = 11.sp,
                            color = pal.onSurface
                        )
                    }
                }
                // One shared divider, like Grit's connected items
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (glassOn) GlassEdgeWidth else 3.dp)
                        .background(if (glassOn) GlassEdgeColor else BorderBlack)
                )

                // Grit-style picker: each palette is a 6-slice pie of its own colours.
                // 5 per row, 40dp swatches → the whole block stays compact.
                val options = VoxPalettes + ThemeStore.custom.toPalette()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.chunked(5).forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            line.forEach { palette ->
                                PaletteDot(
                                    palette = palette,
                                    selected = picked == palette.id,
                                    tickColor = pal.onBg,
                                    onClick = {
                                        ThemeStore.setPalette(context, palette.id)
                                        // Choosing "My Palette" opens the editor window with a preview
                                        if (palette.id == "custom") {
                                            draft = ThemeStore.custom
                                            editorOpen = true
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

    // Hint lives OUTSIDE the shadow Box: the shadow uses matchParentSize, so it
    // stretched over the hint too and printed a black band across it.
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "Tap My Palette to open the editor with a live preview.",
        fontSize = 11.sp,
        color = pal.onSurface
    )

    Spacer(modifier = Modifier.height(22.dp))

    // App icon switcher — the launcher icon is one of the activity-aliases in
    // AndroidManifest.xml, so enabling an alias literally swaps the home-screen
    // icon. Alias 2 (Glass Finish, picker position 2) is the default; the
    // picker lives in a window so the thumbnails do not bloat this list.
    var icon by remember { mutableStateOf(currentIcon(context)) }
    var showIconPicker by remember { mutableStateOf(false) }
    val iconShape = RoundedCornerShape(16.dp)
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(iconShape)
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(iconShape)
                .then(if (glassOn) Modifier.lightweightGlassSurface(iconShape) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, iconShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showIconPicker = true }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "App icon",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        pickerIconNames.getOrNull(icon - 1)
                            ?.let { "Selected: $it (Icon $icon)" }
                            ?: "Selected: Icon $icon",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                // Chunky chevron — same idiom as the player's controls, and it
                // is the only hint that the whole row is tappable.
                Box {
                    if (!glassOn) {
                    Box(
                        modifier = Modifier
                            .offset(x = 3.dp, y = 3.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (glassOn) glassOnColor() else pal.onYellowColor(),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCustomIcon = true }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Custom launcher icon",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Pin a shortcut with your own picture",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        resetAppIcon(context)
                        icon = 2
                    }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Reset launcher icon",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Back to Glass Finish (Icon 2) — fixes Run failing after picking another icon",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
            }
        }
    }

    if (showIconPicker) {
        ChunkyWindow(
            title = "App icon",
            onDismissRequest = { showIconPicker = false }
        ) {
            // The plain PNGs, NOT @mipmap/ic_icon1: on API 26+ that resolves to
            // the adaptive-icon XML, which painterResource refuses to draw and
            // crashes Settings with "Only VectorDrawables and rasterized asset..."
            val iconImages = listOf(
                R.drawable.ic_icon1_art,
                R.drawable.ic_icon2_art,
                R.drawable.ic_icon4_art,
                R.drawable.ic_icon5_art,
                R.drawable.ic_icon6_art,
                R.drawable.ic_icon7_art
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                iconImages.chunked(3).forEachIndexed { rowIndex, rowIcons ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowIcons.forEachIndexed { colIndex, res ->
                            val index = rowIndex * 3 + colIndex
                            val active = icon == index + 1
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(contentAlignment = Alignment.Center) {
                                if (!glassOn) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 3.dp, y = 3.dp)
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.outline)
                                )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.bg))
                                        .border(
                                            if (glassOn) GlassEdgeWidth else if (active) 4.dp else 3.dp,
                                            if (glassOn) GlassEdgeColor else if (active) pal.pink else BorderBlack,
                                            RoundedCornerShape(16.dp)
                                        )
                                        .clickable {
                                            setAppIcon(context, index + 1)
                                            icon = index + 1
                                        }
                                ) {
                                    Image(
                                        painter = painterResource(res),
                                        contentDescription = pickerIconNames[index],
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                    )
                                    if (active) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = pal.onBg,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = pickerIconNames[index],
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pal.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier.width(76.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            ChunkyAction(
                label = "Custom icon…",
                color = pal.cyan,
                onClick = {
                    showIconPicker = false
                    showCustomIcon = true
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Done",
                color = pal.yellow,
                onClick = { showIconPicker = false }
            )
        }
    }

    if (editorOpen) {
        MyPaletteDialog(
            draft = draft,
            onDraftChange = { draft = it },
            onDismiss = { editorOpen = false },
            onSave = {
                ThemeStore.setCustom(context, draft)
                editorOpen = false
            }
        )
    }

    if (showCustomIcon) {
        CustomIconEditorDialog(pal = pal, onDismiss = { showCustomIcon = false })
    }

    Spacer(modifier = Modifier.height(22.dp))

    // Fonts: bundled open-source families plus a user-imported TTF/OTF.
    val fontId = ThemeStore.fontId
    val customFontPath = ThemeStore.customFontPath
    val customLabel = "Custom (.ttf / .otf)"
    val fontOptions = AppFontOptions.map { it.label } + customLabel
    val currentFontLabel = if (fontId == "custom" && !customFontPath.isNullOrBlank()) customLabel
        else AppFontOptions.firstOrNull { it.id == fontId }?.label ?: "System default"
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { ThemeStore.importCustomFont(context, uri) }
                Toast.makeText(
                    context,
                    if (ok) "Custom font imported" else "Could not read that font file",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "App font",
            subtitle = "Bundled open-source families or your own file",
            value = currentFontLabel,
            options = fontOptions
        ) { label ->
            if (label == customLabel) {
                fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"))
            } else {
                AppFontOptions.firstOrNull { it.label == label }?.let { ThemeStore.setFont(context, it.id) }
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "Bundled: Google Sans Flex, Inter, Outfit, Plus Jakarta Sans, JetBrains Mono, BBH Bartle.",
        fontSize = 11.sp,
        color = pal.onSurface
    )

    Spacer(modifier = Modifier.height(22.dp))
}

@Composable
private fun AmbientSettingsSection(pal: VoxPalette) {
    // Ambient mode options live inside Appearance (high refresh rate moved to Playback).
    val ambientLyrics by AppSettings.ambientShowLyrics.state.collectAsState()
    val ambientControls by AppSettings.ambientShowControls.state.collectAsState()
    val ambientClock by AppSettings.ambientShowClock.state.collectAsState()
    val ambientGlow by AppSettings.ambientGlow.state.collectAsState()
    val ambientArt by AppSettings.ambientShowArt.state.collectAsState()
    val ambientTitle by AppSettings.ambientShowTitle.state.collectAsState()
    val ambientArtist by AppSettings.ambientShowArtist.state.collectAsState()
    SettingsHeader(title = "Ambient mode", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Fullscreen,
            title = "Ambient artwork",
            subtitle = "Show the cover art in Ambient mode",
            checked = ambientArt
        ) { AppSettings.ambientShowArt.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Ambient title",
            subtitle = "Show the song title in Ambient mode",
            checked = ambientTitle
        ) { AppSettings.ambientShowTitle.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Person,
            title = "Ambient artist",
            subtitle = "Show the artist in Ambient mode",
            checked = ambientArtist
        ) { AppSettings.ambientShowArtist.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Fullscreen,
            title = "Ambient lyrics",
            subtitle = "Show synced lyrics in Ambient mode",
            checked = ambientLyrics
        ) { AppSettings.ambientShowLyrics.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Ambient controls",
            subtitle = "Show playback controls in Ambient mode",
            checked = ambientControls
        ) { AppSettings.ambientShowControls.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.History,
            title = "Ambient clock",
            subtitle = "Show the time in Ambient mode",
            checked = ambientClock
        ) { AppSettings.ambientShowClock.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Star,
            title = "Ambient glow",
            subtitle = "Blurred artwork glow behind content",
            checked = ambientGlow
        ) { AppSettings.ambientGlow.set(it) }
    }
}

/**
 * The Player sub-screen (Echo's Appearance -> Player page): a live preview on
 * top, the player toggles, then one row per style surface. Tapping a row opens
 * a picker window with a preview card for every option, and selecting applies
 * immediately so the preview behind the window updates. The layout stays
 * recognisably Jukebox: chunky borders, offset shadows, palette plates.
 */
/** Kate visualiser placement toggle helper for the settings rows. */
private fun toggledPlacement(key: String, on: Boolean): Set<String> =
    (KatePlayerPrefs.visualizerPlacements).toMutableSet().apply { if (on) add(key) else remove(key) }

private fun buttonPresetLabel(preset: String): String = when (preset) {
    KatePlayerPrefs.BUTTON_MINIMAL -> "Minimal"
    KatePlayerPrefs.BUTTON_SHARP -> "Sharp"
    KatePlayerPrefs.BUTTON_ROUNDED -> "Rounded"
    KatePlayerPrefs.BUTTON_PILL -> "Pill"
    KatePlayerPrefs.BUTTON_BOLD -> "Bold"
    else -> "Jukebox chunky"
}

private fun slotLabel(action: String): String = when (action) {
    KatePlayerPrefs.SLOT_SHUFFLE -> "Shuffle"
    KatePlayerPrefs.SLOT_REPEAT -> "Repeat"
    KatePlayerPrefs.SLOT_FAVORITE -> "Favourite"
    KatePlayerPrefs.SLOT_LYRICS -> "Lyrics"
    KatePlayerPrefs.SLOT_QUEUE -> "Queue"
    KatePlayerPrefs.SLOT_MENU -> "Menu"
    KatePlayerPrefs.SLOT_REWIND -> "Seek back"
    KatePlayerPrefs.SLOT_FORWARD -> "Seek forward"
    KatePlayerPrefs.SLOT_PREVIOUS -> "Previous"
    KatePlayerPrefs.SLOT_NEXT -> "Next"
    KatePlayerPrefs.SLOT_VISUALIZER -> "Visualiser"
    else -> "None"
}

private fun gestureLabel(action: String): String = when (action) {
    KatePlayerPrefs.GESTURE_PLAY_PAUSE -> "Play / pause"
    KatePlayerPrefs.GESTURE_FAVORITE -> "Favourite"
    KatePlayerPrefs.GESTURE_LYRICS -> "Lyrics"
    KatePlayerPrefs.GESTURE_QUEUE -> "Queue"
    KatePlayerPrefs.GESTURE_MENU -> "Menu"
    else -> "None"
}

@Composable
private fun PlayerStyleHubSection(pal: VoxPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    SettingsHeader(title = "Player style", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        HubRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Layout & backdrop",
            subtitle = "Apple Inspired, Nothing, Liquid Glass, Vinyl, Deep Space, colours, mini player",
            onClick = { onOpen("player_layout") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.MusicNote,
            title = "Seek bar",
            subtitle = "Thumb, thickness, colour, waveform, squiggle",
            onClick = { onOpen("player_seek") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.BarChart,
            title = "Visualiser",
            subtitle = "Spectrum styles, placements, bars, sensitivity",
            onClick = { onOpen("player_visualiser") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Buttons & gestures",
            subtitle = "Button presets, transport slots, taps and swipes",
            onClick = { onOpen("player_controls") }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Lyrics motion",
            subtitle = "Sweep other lines, soften other lines",
            onClick = { onOpen("player_lyrics_motion") }
        )
        GroupDivider()
        val canvasOn by AppSettings.canvasEnabled.state.collectAsState()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Animated canvas",
            subtitle = "Looping artist clip over the player artwork when available",
            checked = canvasOn
        ) { enabled ->
            AppSettings.canvasEnabled.set(enabled)
        }
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Refresh,
            title = "Reset player style to defaults",
            subtitle = "Background, buttons, slider, vinyl, visualiser, gestures and slots",
            onClick = {
                PlayerAppearancePrefs.setBackgroundStyle(context, PlayerBackgroundStyle.APPLE_MUSIC)
                PlayerAppearancePrefs.setButtonStyle(context, PlayerButtonStyle.DEFAULT)
                PlayerAppearancePrefs.setSliderStyle(context, PlayerSliderStyle.WAVY)
                PlayerAppearancePrefs.setMiniPlayerStyle(context, MiniPlayerStyle.LIQUID_GLASS)
                PlayerAppearancePrefs.setHideVolumeSlider(context, true)
                PlayerAppearancePrefs.setAppleMusicInspired(context, true)
                PlayerAppearancePrefs.setSwipeToChangeSong(context, true)
                PlayerAppearancePrefs.setNothingStyle(context, false)
                PlayerAppearancePrefs.setLiquidEverywhere(context, false)
                PlayerAppearancePrefs.setLiquidSurfaces(context, false)
                PlayerAppearancePrefs.setEqStyle(context, EqStyle.JUKEBOX)
                KatePlayerPrefs.resetAll()
                android.widget.Toast.makeText(context, "Player style reset to defaults", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun PlayerLayoutSection(pal: VoxPalette) {
    val context = LocalContext.current
    KatePlayerPrefs.version
    val appleInspired = PlayerAppearancePrefs.appleMusicInspired
    val background = PlayerAppearancePrefs.backgroundStyle
    val miniStyle = PlayerAppearancePrefs.miniPlayerStyle
    // Which picker window is open: "background", "buttons", "slider" or "mini".
    var picker by remember { mutableStateOf<String?>(null) }
    var presetEditId by remember { mutableStateOf<String?>(null) }
    var presetDraft by remember { mutableStateOf(jukebox.music.ui.theme.VoxCustom()) }

    SettingsHeader(title = "Layout & backdrop", pal = pal)
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "The live preview follows the selected background and button colours.",
        fontSize = 11.sp,
        color = pal.onSurface
    )
    Spacer(modifier = Modifier.height(10.dp))
    // Previews live INSIDE the captured app layer: sampling it from their own
    // glass buttons recurses natively (HWUI stack overflow). A null backdrop
    // makes every glass element in the previews fall back to solid paint.
    androidx.compose.runtime.CompositionLocalProvider(
        jukebox.music.ui.components.LocalLiquidBackdrop provides null
    ) {
        PlayerBackgroundPreview(pal)
    }
    Spacer(modifier = Modifier.height(14.dp))

    // Independent style switches (combinable): each keeps its own state.
    // Liquid Glass is the one glass toggle: on = Apple Music backdrop + app-wide
    // glass + mini capsule; off = app-wide glass only (backdrop/mini stay).
    SettingsGroup(pal = pal) {
        PlayerSwitchRow(
            title = "Apple Inspired",
            subtitle = "Left-aligned title plate, artwork wash and compact controls",
            checked = appleInspired,
            pal = pal
        ) { enabled ->
            PlayerAppearancePrefs.setAppleMusicInspired(context, enabled)
            if (enabled) {
                PlayerAppearancePrefs.setBackgroundStyle(context, PlayerBackgroundStyle.APPLE_MUSIC)
                // Apple layout has no room for a volume slider by default.
                PlayerAppearancePrefs.setHideVolumeSlider(context, true)
                // Apple Inspired pairs with the Modern (horizontal) equalizer.
                PlayerAppearancePrefs.setEqStyle(context, EqStyle.MODERN)
            } else {
                // Classic layout has no artwork-wash backdrop: turning
                // Apple Inspired off resets the player background to Default.
                PlayerAppearancePrefs.setBackgroundStyle(context, PlayerBackgroundStyle.DEFAULT)
            }
        }
        GroupDivider()
        PlayerSwitchRow(
            title = "Nothing",
            subtitle = "Monochrome hardware paint app-wide (like Echo) + dotted seekbar \u00b7 black in dark mode, white in light \u00b7 works with Apple Inspired",
            checked = PlayerAppearancePrefs.nothingStyle,
            pal = pal
        ) { PlayerAppearancePrefs.setNothingStyle(context, it) }
        GroupDivider()
        PlayerSwitchRow(
            title = "Liquid Glass",
            subtitle = "Laya-style frosted glass on the nav bar, mini player and player controls",
            checked = PlayerAppearancePrefs.liquidEverywhere,
            pal = pal
        ) { on ->
            if (on) {
                PlayerAppearancePrefs.setBackgroundStyle(context, PlayerBackgroundStyle.APPLE_MUSIC)
                PlayerAppearancePrefs.setLiquidEverywhere(context, true)
                PlayerAppearancePrefs.setMiniPlayerStyle(context, MiniPlayerStyle.LIQUID_GLASS)
            } else {
                PlayerAppearancePrefs.setLiquidEverywhere(context, false)
                // Mini follows the switch back down: capsule off with glass.
                PlayerAppearancePrefs.setMiniPlayerStyle(context, MiniPlayerStyle.DEFAULT)
            }
        }
        GroupDivider()
        val statsForNerds by AppSettings.statsForNerds.state.collectAsState()
        PlayerSwitchRow(
            title = "Stats for nerds",
            subtitle = "Codec, bit depth and bitrate of the playing stream in the player",
            checked = statsForNerds,
            pal = pal
        ) { AppSettings.statsForNerds.set(it) }
        GroupDivider()
        val reduceAnimations by AppSettings.reduceAnimations.state.collectAsState()
        PlayerSwitchRow(
            title = "Reduce animations",
            subtitle = "Stops app-driven motion in the player (waveform, cover pulse, lyric motion)",
            checked = reduceAnimations,
            pal = pal
        ) { AppSettings.reduceAnimations.set(it) }
        GroupDivider()
        val reduceDynamicBlur by AppSettings.reduceDynamicBlur.state.collectAsState()
        PlayerSwitchRow(
            title = "Reduce dynamic blur",
            subtitle = "Liquid Glass fills solid instead of sampling the backdrop",
            checked = reduceDynamicBlur,
            pal = pal
        ) { AppSettings.reduceDynamicBlur.set(it) }
        GroupDivider()
        PlayerSwitchRow(
            title = "Modern equalizer",
            subtitle = "Echo-style horizontal band sliders \u00b7 off = Jukebox chunky faders",
            checked = PlayerAppearancePrefs.eqStyle == EqStyle.MODERN,
            pal = pal
        ) {
            PlayerAppearancePrefs.setEqStyle(
                context,
                if (it) EqStyle.MODERN else EqStyle.JUKEBOX
            )
        }
        GroupDivider()
        PlayerSwitchRow(
            title = "Horizontal scroll layout",
            subtitle = "Horizontal feed layout on Home \u00b7 moved here from Playback settings",
            checked = HomePrefs.horizontalScrollLayout,
            pal = pal
        ) { HomePrefs.setHorizontalScrollLayout(context, it) }
        GroupDivider()
        PlayerSwitchRow(
            title = "Equalizer button",
            subtitle = "Show Equalizer button in player \u00b7 moved here from Playback settings",
            checked = HomePrefs.equalizerEnabled,
            pal = pal
        ) { HomePrefs.setEqualizerEnabled(context, it) }
        GroupDivider()
        PlayerSwitchRow(
            title = "Vinyl",
            subtitle = "Spinning vinyl player \u00b7 copper palette \u00b7 squiggle seek \u2014 off restores your previous settings",
            checked = KatePlayerPrefs.vinylSnapshot.isNotEmpty(),
            pal = pal
        ) { on ->
            if (on) KatePlayerPrefs.applyVinylPreset(context) else KatePlayerPrefs.restorePresetDirty(
                context, KatePlayerPrefs.vinylSnapshot, KatePlayerPrefs.vinylApplied
            ) { KatePlayerPrefs.vinylSnapshot = ""; KatePlayerPrefs.vinylApplied = "" }
        }
        GroupDivider()
        PlayerSwitchRow(
            title = "Deep Space",
            subtitle = "Deep blue-grey dark palette \u00b7 pill buttons \u00b7 pill seek \u2014 off restores your previous settings",
            checked = KatePlayerPrefs.midnightSnapshot.isNotEmpty(),
            pal = pal
        ) { on ->
            if (on) KatePlayerPrefs.applyDeepSpacePreset(context) else KatePlayerPrefs.restorePresetDirty(
                context, KatePlayerPrefs.midnightSnapshot, KatePlayerPrefs.midnightApplied
            ) { KatePlayerPrefs.midnightSnapshot = ""; KatePlayerPrefs.midnightApplied = "" }
        }
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Palette,
            title = "Edit Vinyl Lounge colours",
            subtitle = "Saved separately and kept when you re-enable Vinyl Lounge",
            onClick = {
                presetDraft = ThemeStore.presetCustoms["kate_vinyl"] ?: paletteById("kate_vinyl").toCustom()
                presetEditId = "kate_vinyl"
            }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Palette,
            title = "Edit Deep Space colours",
            subtitle = "Saved separately and kept when you re-enable Deep Space",
            onClick = {
                presetDraft = ThemeStore.presetCustoms["kate_midnight"] ?: paletteById("kate_midnight").toCustom()
                presetEditId = "kate_midnight"
            }
        )
        if (appleInspired) {
            GroupDivider()
            PlayerSwitchRow(
                title = "Hide volume slider",
                subtitle = "Hide the volume slider on the Apple Music player",
                checked = PlayerAppearancePrefs.hideVolumeSlider,
                pal = pal
            ) {
                PlayerAppearancePrefs.setHideVolumeSlider(context, it)
            }
            GroupDivider()
        }
        PlayerSwitchRow(
            title = "Enable swipe to change song",
            subtitle = "Swipe the cover right for previous, left for next",
            checked = PlayerAppearancePrefs.swipeToChangeSong,
            pal = pal
        ) {
            PlayerAppearancePrefs.setSwipeToChangeSong(context, it)
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    SettingsGroup(pal = pal) {
        PlayerPickerRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Player background style",
            subtitle = "Backdrop paint behind the artwork",
            // Label follows the glass state (Liquid Glass = Apple backdrop +
            // glass on), matching the tick inside the picker.
            value = if (PlayerAppearancePrefs.liquidEverywhere) {
                "Liquid Glass"
            } else {
                background.label
            }
        ) { picker = "background" }
        GroupDivider()
        PlayerPickerRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Player button colors",
            subtitle = "Default cyan, Primary pink, Tertiary yellow",
            value = PlayerAppearancePrefs.buttonStyle.label
        ) { picker = "buttons" }
        GroupDivider()
        PlayerPickerRow(
            pal = pal,
            icon = Icons.Filled.MusicNote,
            title = "Player slider style",
            subtitle = "Bar, Wavy, Squiggly, Slim, Pill, Dots or Waveform seek track",
            value = PlayerAppearancePrefs.sliderStyle.label
        ) { picker = "slider" }
    }

    Spacer(modifier = Modifier.height(22.dp))

    SettingsHeader(title = "Mini player", pal = pal)
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "The preview uses the actual mini-player shell, not a mock-up.",
        fontSize = 11.sp,
        color = pal.onSurface
    )
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                jukebox.music.ui.components.LocalLiquidBackdrop provides null
            ) {
                MiniPlayerStylePreview(miniStyle)
            }
        }
        // No mini picker anymore: the Mini player toggle under Liquid Glass
        // above decides glass capsule vs chunky, and this preview follows it.
    }

    // ---- Kate presets (one-tap combos; every part stays editable below) ----
    // ---- Vinyl layout ----
    presetEditId?.let { pid ->
        MyPaletteDialog(
            draft = presetDraft,
            onDraftChange = { presetDraft = it },
            onDismiss = { presetEditId = null },
            onSave = {
                ThemeStore.setPresetCustom(context, pid, presetDraft)
                presetEditId = null
            }
        )
    }

    // Picker windows. Selecting applies at once and closes, so the live
    // previews above/behind show the new style immediately (Echo's modals).
    when (picker) {
        "background" -> PlayerStyleDialog("Player background style", { picker = null }) {
            PlayerBackgroundStyle.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = background == option,
                    pal = pal,
                    onClick = {
                        // Backdrop only: app-wide glass is the Liquid Glass
                        // switch's alone (changing backdrop never toggles it).
                        PlayerAppearancePrefs.setBackgroundStyle(context, option)
                        picker = null
                    }
                ) {
                    BackgroundStylePreview(option, pal)
                }
            }
        }
        "buttons" -> PlayerStyleDialog("Player button colors", { picker = null }) {
            PlayerButtonStyle.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = PlayerAppearancePrefs.buttonStyle == option,
                    pal = pal,
                    onClick = {
                        PlayerAppearancePrefs.setButtonStyle(context, option)
                        picker = null
                    }
                ) {
                    ButtonStylePreview(option)
                }
            }
        }
        "slider" -> PlayerStyleDialog("Player slider style", { picker = null }) {
            PlayerSliderStyle.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = PlayerAppearancePrefs.sliderStyle == option,
                    pal = pal,
                    onClick = {
                        PlayerAppearancePrefs.setSliderStyle(context, option)
                        picker = null
                    }
                ) {
                    SliderStylePreview(option)
                }
            }
        }
    }
}


@Composable
private fun PlayerSeekSection(pal: VoxPalette) {
    val context = LocalContext.current
    KatePlayerPrefs.version
    Spacer(modifier = Modifier.height(22.dp))
    SettingsHeader(title = "Seek bar", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    fun sizeLabel(v: String) = when (v) {
        KatePlayerPrefs.SIZE_SMALL -> "Small"
        KatePlayerPrefs.SIZE_LARGE -> "Large"
        else -> "Medium"
    }
    fun sizeFromLabel(l: String) = when (l) {
        "Small" -> KatePlayerPrefs.SIZE_SMALL
        "Large" -> KatePlayerPrefs.SIZE_LARGE
        else -> KatePlayerPrefs.SIZE_MEDIUM
    }
    val sliderNow = PlayerAppearancePrefs.sliderStyle
    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.MusicNote,
            title = "Thumb",
            subtitle = "Playhead shape on the seek track",
            value = when (KatePlayerPrefs.seekThumb) {
                KatePlayerPrefs.THUMB_LINE -> "Line"
                KatePlayerPrefs.THUMB_HIDDEN -> "Hidden"
                else -> "Circle"
            },
            options = listOf("Circle", "Line", "Hidden")
        ) { label ->
            KatePlayerPrefs.seekThumb = when (label) {
                "Line" -> KatePlayerPrefs.THUMB_LINE
                "Hidden" -> KatePlayerPrefs.THUMB_HIDDEN
                else -> KatePlayerPrefs.THUMB_CIRCLE
            }
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.MusicNote,
            title = "Thickness",
            subtitle = "Seek track weight",
            value = sizeLabel(KatePlayerPrefs.seekThickness),
            options = listOf("Small", "Medium", "Large")
        ) { KatePlayerPrefs.seekThickness = sizeFromLabel(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Seek colour",
            subtitle = "Filled-portion colour source",
            value = when (KatePlayerPrefs.seekColor) {
                KatePlayerPrefs.SEEK_COLOR_GRADIENT -> "Gradient"
                KatePlayerPrefs.SEEK_COLOR_CUSTOM -> "Custom"
                else -> "Accent"
            },
            options = listOf("Accent", "Gradient", "Custom")
        ) { label ->
            KatePlayerPrefs.seekColor = when (label) {
                "Gradient" -> KatePlayerPrefs.SEEK_COLOR_GRADIENT
                "Custom" -> KatePlayerPrefs.SEEK_COLOR_CUSTOM
                else -> KatePlayerPrefs.SEEK_COLOR_ACCENT
            }
        }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.MusicNote,
            title = "Scrub bubble",
            subtitle = "Show the time while dragging the playhead",
            checked = KatePlayerPrefs.seekBubble
        ) { KatePlayerPrefs.seekBubble = it }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Lyric markers",
            subtitle = "Ticks on the seek track where each lyric line starts",
            checked = KatePlayerPrefs.seekLyricMarkers
        ) { KatePlayerPrefs.seekLyricMarkers = it }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.History,
            title = "Show remaining time",
            subtitle = "Right-hand time counts down instead of counting up",
            checked = KatePlayerPrefs.showRemainingTime
        ) { KatePlayerPrefs.showRemainingTime = it }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Waveform shape",
            subtitle = "Mirrored bars or bars rising from the bottom",
            value = if (KatePlayerPrefs.seekWaveShape == KatePlayerPrefs.WAVE_BOTTOM) "Bottom" else "Mirrored",
            options = listOf("Mirrored", "Bottom"),
            enabled = sliderNow == PlayerSliderStyle.WAVEFORM
        ) { label ->
            KatePlayerPrefs.seekWaveShape =
                if (label == "Bottom") KatePlayerPrefs.WAVE_BOTTOM else KatePlayerPrefs.WAVE_MIRRORED
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Waveform density",
            subtitle = "Fine draws many thin bars, Chunky few wide ones",
            value = if (KatePlayerPrefs.seekWaveDensity == KatePlayerPrefs.DENSITY_CHUNKY) "Chunky" else "Fine",
            options = listOf("Fine", "Chunky"),
            enabled = sliderNow == PlayerSliderStyle.WAVEFORM
        ) { label ->
            KatePlayerPrefs.seekWaveDensity =
                if (label == "Chunky") KatePlayerPrefs.DENSITY_CHUNKY else KatePlayerPrefs.DENSITY_FINE
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Squiggle height",
            subtitle = "Wave amplitude on the Squiggly style",
            value = sizeLabel(KatePlayerPrefs.squiggleHeight),
            options = listOf("Small", "Medium", "Large"),
            enabled = sliderNow == PlayerSliderStyle.SQUIGGLY || sliderNow == PlayerSliderStyle.WAVY
        ) { KatePlayerPrefs.squiggleHeight = sizeFromLabel(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Squiggle length",
            subtitle = "Wavelength of the Squiggly wave",
            value = sizeLabel(KatePlayerPrefs.squiggleLength),
            options = listOf("Small", "Medium", "Large"),
            enabled = sliderNow == PlayerSliderStyle.SQUIGGLY || sliderNow == PlayerSliderStyle.WAVY
        ) { KatePlayerPrefs.squiggleLength = sizeFromLabel(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Squiggle speed",
            subtitle = "How fast the Squiggly wave travels",
            value = sizeLabel(KatePlayerPrefs.squiggleSpeed),
            options = listOf("Small", "Medium", "Large"),
            enabled = sliderNow == PlayerSliderStyle.SQUIGGLY || sliderNow == PlayerSliderStyle.WAVY
        ) { KatePlayerPrefs.squiggleSpeed = sizeFromLabel(it) }
    }

    // ---- Visualiser ----
}

internal fun visualiserStyleLabel(v: String): String = when (v) {
    KatePlayerPrefs.VIS_BARS -> "Bars"
    KatePlayerPrefs.VIS_MIRROR -> "Mirror"
    KatePlayerPrefs.VIS_LINE -> "Line"
    KatePlayerPrefs.VIS_WAVE -> "Wave"
    KatePlayerPrefs.VIS_RING -> "Ring"
    KatePlayerPrefs.VIS_PULSE -> "Pulse"
    KatePlayerPrefs.VIS_ORBITS -> "Orbits"
    KatePlayerPrefs.VIS_PEAKS -> "Peaks"
    KatePlayerPrefs.VIS_SNOW -> "Snowfall"
    KatePlayerPrefs.VIS_SNOWFLAKES -> "Snowfall"
    KatePlayerPrefs.VIS_LEAVES -> "Anthum"
    KatePlayerPrefs.VIS_SAKURA -> "Sakura"
    else -> "Off"
}

/**
 * One placement's visualiser settings: style, bars, sensitivity, smoothing
 * and colour — all stored per surface with the legacy globals as fallback.
 * Rows disable while this surface's style is Off.
 */
@Composable
private fun VisualiserSurfaceRows(
    pal: VoxPalette,
    place: String,
    onStylePick: (String) -> Unit = {}
) {
    // Subscribe to pref writes: without this read Compose skips this whole
    // composable (stable params), leaving labels/values/enabled stale after
    // a pick — the player updated because AudioVisualizer reads version itself.
    KatePlayerPrefs.version
    val style = KatePlayerPrefs.styleFor(place)
    val enabled = style != KatePlayerPrefs.VIS_OFF
    val fallEnabled = style in listOf(
        KatePlayerPrefs.VIS_SNOW, KatePlayerPrefs.VIS_SNOWFLAKES,
        KatePlayerPrefs.VIS_LEAVES, KatePlayerPrefs.VIS_SAKURA
    )
    val styleOptions = listOf(
        "Off", "Bars", "Mirror", "Line", "Wave", "Ring", "Pulse", "Orbits", "Peaks",
        "Snowfall", "Anthum", "Sakura"
    )
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.BarChart,
        title = "Style",
        subtitle = "Live spectrum drawn from the playing audio (no mic)",
        value = visualiserStyleLabel(style),
        options = styleOptions
    ) { picked ->
        KatePlayerPrefs.setStyleFor(
            place,
            KatePlayerPrefs.VIS_STYLES_ALL.firstOrNull { visualiserStyleLabel(it) == picked }
                ?: KatePlayerPrefs.VIS_OFF
        )
        onStylePick(place)
    }
    GroupDivider()
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.Waves,
        title = "Fall from",
        subtitle = "Where snowfall, leaves and sakura start falling on this surface",
        value = if (KatePlayerPrefs.effectiveFallFromCentre(place)) "Centre" else "Top",
        options = listOf("Top", "Centre"),
        enabled = fallEnabled
    ) { picked ->
        KatePlayerPrefs.setFallFromCentreFor(place, picked == "Centre")
        onStylePick(place)
    }
    GroupDivider()
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.BarChart,
        title = "Bars",
        subtitle = "Number of spectrum bars (Line/Wave use it too)",
        value = KatePlayerPrefs.barsFor(place).toString(),
        options = listOf("12", "24", "36", "48", "64", "96"),
        enabled = enabled
    ) { KatePlayerPrefs.setBarsFor(place, it.toIntOrNull() ?: 24) }
    GroupDivider()
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.Waves,
        title = "Sensitivity",
        subtitle = "How strongly quiet sounds are amplified",
        value = KatePlayerPrefs.sensitivityFor(place).toString(),
        options = listOf("40", "80", "120", "180", "250"),
        enabled = enabled
    ) { KatePlayerPrefs.setSensitivityFor(place, it.toIntOrNull() ?: 40) }
    GroupDivider()
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.History,
        title = "Smoothing",
        subtitle = "Higher holds peaks longer (slower fall)",
        value = KatePlayerPrefs.smoothingFor(place).toString(),
        options = listOf("0", "30", "60", "90"),
        enabled = enabled
    ) { KatePlayerPrefs.setSmoothingFor(place, it.toIntOrNull() ?: 90) }
    GroupDivider()
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.Waves,
        title = "Fall speed",
        subtitle = "Snow, leaves and sakura falling speed on this surface",
        value = when {
            KatePlayerPrefs.fallSpeedFor(place) <= 0.6f -> "0.5x"
            KatePlayerPrefs.fallSpeedFor(place) <= 1.25f -> "1x"
            KatePlayerPrefs.fallSpeedFor(place) <= 1.9f -> "1.5x"
            else -> "2.5x"
        },
        options = listOf("0.5x", "1x", "1.5x", "2.5x"),
        enabled = fallEnabled
    ) { picked ->
        KatePlayerPrefs.setFallSpeedFor(
            place,
            when (picked) {
                "0.5x" -> 0.5f
                "1.5x" -> 1.5f
                "2.5x" -> 2.5f
                else -> 1f
            }
        )
        onStylePick(place)
    }
    GroupDivider()
    ChoiceRow(
        pal = pal,
        icon = Icons.Filled.Brush,
        title = "Colour",
        subtitle = "Accent, hue-shifted gradient, or your custom colour",
        value = when (KatePlayerPrefs.colorFor(place)) {
            KatePlayerPrefs.VIS_COLOR_GRADIENT -> "Gradient"
            KatePlayerPrefs.VIS_COLOR_CUSTOM -> "Custom"
            else -> "Accent"
        },
        options = listOf("Accent", "Gradient", "Custom"),
        enabled = enabled
    ) { picked ->
        KatePlayerPrefs.setColorFor(
            place,
            when (picked) {
                "Gradient" -> KatePlayerPrefs.VIS_COLOR_GRADIENT
                "Custom" -> KatePlayerPrefs.VIS_COLOR_CUSTOM
                else -> KatePlayerPrefs.VIS_COLOR_ACCENT
            }
        )
    }
}

/**
 * One visualiser surface's own settings page (Player screen / Lyrics /
 * Mini player), pushed on the settings stack so the scaffold back button
 * and swipe-back return to the Visualiser hub correctly.
 */
@Composable
private fun VisualiserSurfaceSection(pal: VoxPalette, place: String) {
    KatePlayerPrefs.version
    val title = when (place) {
        KatePlayerPrefs.VIS_PLACE_LYRICS -> "Lyrics"
        KatePlayerPrefs.VIS_PLACE_MINI -> "Mini player"
        else -> "Player screen"
    }
    val subtitle = when (place) {
        KatePlayerPrefs.VIS_PLACE_LYRICS -> "Spectrum behind the lyrics in the player"
        KatePlayerPrefs.VIS_PLACE_MINI -> "Spectrum along the bottom of the mini player"
        else -> "Spectrum behind the full-player artwork"
    }
    val icon = when (place) {
        KatePlayerPrefs.VIS_PLACE_LYRICS -> Icons.Filled.Lyrics
        KatePlayerPrefs.VIS_PLACE_MINI -> Icons.Filled.PlayArrow
        else -> Icons.Filled.Brush
    }
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = icon,
            title = title,
            subtitle = subtitle,
            checked = place in KatePlayerPrefs.visualizerPlacements
        ) { on ->
            if (on && KatePlayerPrefs.styleFor(place) == KatePlayerPrefs.VIS_OFF) {
                KatePlayerPrefs.setStyleFor(place, KatePlayerPrefs.VIS_BARS)
            }
            KatePlayerPrefs.visualizerPlacements = toggledPlacement(place, on)
        }
        GroupDivider()
        VisualiserSurfaceRows(pal, place)
    }
}

@Composable
private fun PlayerVisualiserSection(pal: VoxPalette, onOpenSurface: (String) -> Unit) {
    val context = LocalContext.current
    KatePlayerPrefs.version
    // The preview demos whichever surface was edited/opened last.
    var previewPlace by remember { mutableStateOf(KatePlayerPrefs.VIS_PLACE_BACKGROUND) }
    Spacer(modifier = Modifier.height(22.dp))
    SettingsHeader(title = "Visualiser", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
        ) {
            jukebox.music.ui.components.AudioVisualizer(
                modifier = Modifier.fillMaxSize(),
                alpha = 1f,
                playing = true,
                placement = previewPlace,
                demo = true
            )
            Text(
                text = "Preview — " + when (previewPlace) {
                    KatePlayerPrefs.VIS_PLACE_MINI -> "Mini player"
                    KatePlayerPrefs.VIS_PLACE_LYRICS -> "Lyrics"
                    else -> "Player screen"
                },
                fontSize = 10.sp,
                color = pal.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    SettingsGroup(pal = pal) {
        HubRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Player screen",
            subtitle = "Spectrum behind the full-player artwork — style, bars, fall speed",
            onClick = {
                previewPlace = KatePlayerPrefs.VIS_PLACE_BACKGROUND
                onOpenSurface("vis_player")
            }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Lyrics",
            subtitle = "Spectrum behind fullscreen lyrics — style, fall from top/centre",
            onClick = {
                previewPlace = KatePlayerPrefs.VIS_PLACE_LYRICS
                onOpenSurface("vis_lyrics")
            }
        )
        GroupDivider()
        HubRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Mini player",
            subtitle = "Spectrum along the bottom of the mini player",
            onClick = {
                previewPlace = KatePlayerPrefs.VIS_PLACE_MINI
                onOpenSurface("vis_mini")
            }
        )
    }
    Spacer(modifier = Modifier.height(14.dp))
    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.History,
            title = "Frame rate",
            subtitle = "Unlimited can cost battery — applies to every surface",
            value = when (KatePlayerPrefs.visualizerFps) { 30 -> "30 fps"; 0 -> "Unlimited"; else -> "60 fps" },
            options = listOf("30 fps", "60 fps", "Unlimited"),
            enabled = KatePlayerPrefs.VIS_PLACEMENTS_ALL.any {
                KatePlayerPrefs.styleFor(it) != KatePlayerPrefs.VIS_OFF
            }
        ) { label ->
            KatePlayerPrefs.visualizerFps = when (label) { "30 fps" -> 30; "Unlimited" -> 0; else -> 60 }
        }
    }
}

@Composable
private fun PlayerControlsSection(pal: VoxPalette) {
    val context = LocalContext.current
    KatePlayerPrefs.version
    Spacer(modifier = Modifier.height(22.dp))
    SettingsHeader(title = "Buttons & controls", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Button preset",
            subtitle = "Corner shape, border and shadow for player buttons",
            value = buttonPresetLabel(KatePlayerPrefs.buttonPreset),
            options = KatePlayerPrefs.BUTTON_PRESETS.map { buttonPresetLabel(it) }
        ) { label ->
            KatePlayerPrefs.buttonPreset = KatePlayerPrefs.BUTTON_PRESETS.firstOrNull { buttonPresetLabel(it) == label } ?: KatePlayerPrefs.BUTTON_JUKEBOX
        }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Shuffle,
            title = "Show shuffle button",
            subtitle = "Classic transport left slot defaults to Shuffle",
            checked = KatePlayerPrefs.showShuffleButton
        ) { on ->
            KatePlayerPrefs.showShuffleButton = on
            KatePlayerPrefs.slotLeft = if (on) KatePlayerPrefs.SLOT_SHUFFLE else KatePlayerPrefs.SLOT_NONE
        }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Repeat,
            title = "Show repeat button",
            subtitle = "Classic transport right slot defaults to Repeat",
            checked = KatePlayerPrefs.showRepeatButton
        ) { on ->
            KatePlayerPrefs.showRepeatButton = on
            KatePlayerPrefs.slotRight = if (on) KatePlayerPrefs.SLOT_REPEAT else KatePlayerPrefs.SLOT_NONE
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Left slot",
            subtitle = "Classic transport, far left",
            value = slotLabel(KatePlayerPrefs.slotLeft),
            options = KatePlayerPrefs.SIDE_SLOTS.map { slotLabel(it) }
        ) { label -> KatePlayerPrefs.slotLeft = KatePlayerPrefs.SIDE_SLOTS.firstOrNull { slotLabel(it) == label } ?: KatePlayerPrefs.SLOT_NONE }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.SkipPrevious,
            title = "Inner left slot",
            subtitle = "Classic transport, left of play",
            value = slotLabel(KatePlayerPrefs.slotInnerLeft),
            options = KatePlayerPrefs.INNER_SLOTS.map { slotLabel(it) }
        ) { label -> KatePlayerPrefs.slotInnerLeft = KatePlayerPrefs.INNER_SLOTS.firstOrNull { slotLabel(it) == label } ?: KatePlayerPrefs.SLOT_PREVIOUS }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.SkipNext,
            title = "Inner right slot",
            subtitle = "Classic transport, right of play",
            value = slotLabel(KatePlayerPrefs.slotInnerRight),
            options = KatePlayerPrefs.INNER_SLOTS.map { slotLabel(it) }
        ) { label -> KatePlayerPrefs.slotInnerRight = KatePlayerPrefs.INNER_SLOTS.firstOrNull { slotLabel(it) == label } ?: KatePlayerPrefs.SLOT_NEXT }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Right slot",
            subtitle = "Classic transport, far right",
            value = slotLabel(KatePlayerPrefs.slotRight),
            options = KatePlayerPrefs.SIDE_SLOTS.map { slotLabel(it) }
        ) { label -> KatePlayerPrefs.slotRight = KatePlayerPrefs.SIDE_SLOTS.firstOrNull { slotLabel(it) == label } ?: KatePlayerPrefs.SLOT_NONE }
    }

    // ---- Gestures ----
    Spacer(modifier = Modifier.height(22.dp))
    SettingsHeader(title = "Gestures", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Double-tap artwork",
            subtitle = "Centre of the cover (sides seek when enabled below)",
            value = gestureLabel(KatePlayerPrefs.doubleTapAction),
            options = KatePlayerPrefs.GESTURE_ACTIONS.map { gestureLabel(it) }
        ) { label -> KatePlayerPrefs.doubleTapAction = KatePlayerPrefs.GESTURE_ACTIONS.firstOrNull { gestureLabel(it) == label } ?: KatePlayerPrefs.GESTURE_NONE }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SkipNext,
            title = "Double-tap sides seek",
            subtitle = "Left third seeks back, right third forwards by the seek step",
            checked = KatePlayerPrefs.doubleTapSides
        ) { KatePlayerPrefs.doubleTapSides = it }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.History,
            title = "Long-press artwork",
            subtitle = "Action for holding the cover",
            value = gestureLabel(KatePlayerPrefs.longPressAction),
            options = KatePlayerPrefs.GESTURE_ACTIONS.map { gestureLabel(it) }
        ) { label -> KatePlayerPrefs.longPressAction = KatePlayerPrefs.GESTURE_ACTIONS.firstOrNull { gestureLabel(it) == label } ?: KatePlayerPrefs.GESTURE_NONE }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Replay10,
            title = "Seek step",
            subtitle = "Seconds jumped by seek buttons and side double-taps",
            value = "${KatePlayerPrefs.seekStepSeconds}s",
            options = listOf("5s", "10s", "15s", "30s")
        ) { KatePlayerPrefs.seekStepSeconds = it.removeSuffix("s").toIntOrNull() ?: 10 }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SkipNext,
            title = "Mini player swipe skip",
            subtitle = "Swipe the mini player left/right for next/previous",
            checked = KatePlayerPrefs.miniSwipeSkip
        ) { KatePlayerPrefs.miniSwipeSkip = it }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.KeyboardArrowDown,
            title = "Mini player swipe dismiss",
            subtitle = "Swipe the mini player down to stop and clear it",
            checked = KatePlayerPrefs.miniSwipeDismiss
        ) { KatePlayerPrefs.miniSwipeDismiss = it }
    }

    // ---- Lyrics (Kate sweep/soften) ----
}

@Composable
private fun PlayerLyricsMotionSection(pal: VoxPalette) {
    val context = LocalContext.current
    KatePlayerPrefs.version
    Spacer(modifier = Modifier.height(22.dp))
    SettingsHeader(title = "Lyrics motion", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Sweep other synced lines",
            subtitle = "Non-active lines fill word by word as their window passes",
            checked = KatePlayerPrefs.lyricsLineSweep
        ) { KatePlayerPrefs.lyricsLineSweep = it }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Soften other lines",
            subtitle = "Blur and fade lines further from the sung one",
            checked = KatePlayerPrefs.lyricsSoftenLines
        ) { KatePlayerPrefs.lyricsSoftenLines = it }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        "Motion follows the system animation setting. Turning animations off stops the glow, mesh and glass drift while keeping the static look.",
        fontSize = 11.sp,
        color = pal.onSurface
    )
}

/**
 * One style row on the Player page: what it controls, what it is set to, and a
 * chevron into its picker window. Echo's Appearance rows in miniature.
 */
@Composable
private fun PlayerPickerRow(
    pal: VoxPalette,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = pal.onSurface
            )
        }
        Text(
            value,
            fontWeight = FontWeight.Black,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Chunky picker window for one player-style surface (Echo's style modals). */
@Composable
private fun PlayerStyleDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ChunkyWindow(title = title, onDismissRequest = onDismiss, scrollContent = true) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/**
 * One selectable style inside a picker window: a live preview of that style
 * over its label, with a check on the active one. The preview is the point —
 * Echo's modals are grids of mock players for the same reason.
 */
@Composable
private fun StyleOptionCard(
    label: String,
    selected: Boolean,
    pal: VoxPalette,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    val glassOn = glassEnabled()
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (glassOn) Modifier.lightweightGlassSurface(shape) else Modifier.background(pal.surface))
            .border(
                if (glassOn) GlassEdgeWidth else if (selected) 3.dp else 2.dp,
                if (glassOn) GlassEdgeColor else if (selected) MaterialTheme.colorScheme.primary else BorderBlack,
                shape
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            preview()
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = pal.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** What each backdrop paint does to the area behind the artwork, at card size. */
@Composable
private fun BackgroundStylePreview(style: PlayerBackgroundStyle, pal: VoxPalette) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(shape)
            .border(2.dp, BorderBlack, shape)
    ) {
        when (style) {
            PlayerBackgroundStyle.DEFAULT -> Box(
                Modifier.fillMaxSize().background(pal.surface)
            )
            PlayerBackgroundStyle.APPLE_MUSIC -> {
                Box(
                    Modifier.fillMaxSize().background(pal.bg)
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.62f)
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(pal.pink, pal.cyan)
                            )
                        )
                )
            }
        }
        // The cover card every paint sits behind, so the differences read at a glance.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.secondary)
                .border(2.dp, BorderBlack, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "J",
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSecondary
            )
        }
    }
}

/** Transport row painted in one button-colour style. */
@Composable
private fun ButtonStylePreview(style: PlayerButtonStyle) {
    val scheme = MaterialTheme.colorScheme
    val (fill, ink) = when (style) {
        PlayerButtonStyle.DEFAULT -> scheme.secondary to scheme.onSecondary
        PlayerButtonStyle.PRIMARY -> scheme.primary to scheme.onPrimary
        PlayerButtonStyle.TERTIARY -> scheme.tertiary to scheme.onTertiary
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.SkipPrevious,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(18.dp))
        ChunkyPlayButton(
            playing = true,
            onClick = {},
            size = 48.dp,
            fill = fill,
            contentColor = ink,
            shadowOffset = 3.dp
        )
        Spacer(modifier = Modifier.width(18.dp))
        Icon(
            Icons.Filled.SkipNext,
            contentDescription = null,
            tint = scheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Seek track in one slider style, played to the same 46% mark for every option. */
@Composable
private fun SliderStylePreview(style: PlayerSliderStyle) {
    val scheme = MaterialTheme.colorScheme
    val played = scheme.primary
    val rest = scheme.onSurface.copy(alpha = 0.22f)
    val fraction = 0.46f
    Canvas(modifier = Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp)) {
        val cy = size.height / 2f
        val thumbX = size.width * fraction
        when (style) {
            PlayerSliderStyle.DEFAULT, PlayerSliderStyle.SLIM, PlayerSliderStyle.PILL -> {
                val trackH = when (style) {
                    PlayerSliderStyle.SLIM -> 3.dp.toPx()
                    PlayerSliderStyle.PILL -> 10.dp.toPx()
                    else -> 6.dp.toPx()
                }
                drawRoundRect(
                    color = rest,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, cy - trackH / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2f, trackH / 2f)
                )
                drawRoundRect(
                    color = played,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, cy - trackH / 2f),
                    size = androidx.compose.ui.geometry.Size(thumbX, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2f, trackH / 2f)
                )
                drawCircle(played, radius = 7.dp.toPx(), center = androidx.compose.ui.geometry.Offset(thumbX, cy))
                drawCircle(
                    BorderBlack,
                    radius = 7.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(thumbX, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())
                )
            }
            PlayerSliderStyle.WAVY, PlayerSliderStyle.SQUIGGLY -> {
                val amp = if (style == PlayerSliderStyle.WAVY) 5.dp.toPx() else 8.dp.toPx()
                val waves = if (style == PlayerSliderStyle.WAVY) 5f else 11f
                fun sinePath(from: Float, to: Float): androidx.compose.ui.graphics.Path =
                    androidx.compose.ui.graphics.Path().apply {
                        var x = from
                        moveTo(x, cy + kotlin.math.sin(x / size.width * waves * 6.28318f) * amp)
                        while (x < to) {
                            x = minOf(x + 4f, to)
                            lineTo(x, cy + kotlin.math.sin(x / size.width * waves * 6.28318f) * amp)
                        }
                    }
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 3.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawPath(sinePath(0f, size.width), rest, style = stroke)
                drawPath(sinePath(0f, thumbX), played, style = stroke)
                drawCircle(played, radius = 6.dp.toPx(), center = androidx.compose.ui.geometry.Offset(thumbX, cy))
            }
            PlayerSliderStyle.DOTS -> {
                drawLine(
                    played, androidx.compose.ui.geometry.Offset(0f, cy),
                    androidx.compose.ui.geometry.Offset(thumbX, cy),
                    strokeWidth = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                var dx = thumbX + 10.dp.toPx()
                while (dx < size.width) {
                    drawCircle(rest, radius = 2.dp.toPx(), center = androidx.compose.ui.geometry.Offset(dx, cy))
                    dx += 9.dp.toPx()
                }
                drawCircle(played, radius = 6.dp.toPx(), center = androidx.compose.ui.geometry.Offset(thumbX, cy))
            }
            PlayerSliderStyle.WAVEFORM -> {
                val bars = 28
                val slot = size.width / bars
                for (i in 0 until bars) {
                    val peak = 0.3f + 0.7f * kotlin.math.abs(kotlin.math.sin(i * 12.9898f))
                    val h = peak * size.height * 0.42f
                    val cx = slot * i + slot / 2f
                    drawLine(
                        if (cx <= thumbX) played else rest,
                        androidx.compose.ui.geometry.Offset(cx, cy - h),
                        androidx.compose.ui.geometry.Offset(cx, cy + h),
                        strokeWidth = (slot * 0.6f).coerceAtLeast(1f),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * A live full-player preview. It deliberately reuses [PlayerBackdrop] and the
 * real transport stamp, so the settings card cannot promise a style the player
 * does not actually paint.
 */
@Composable
private fun PlayerBackgroundPreview(pal: VoxPalette) {
    val glassOn = glassEnabled()
    val style = PlayerAppearancePrefs.backgroundStyle
    val (fill, ink) = playerButtonColors()
    val shape = RoundedCornerShape(16.dp)
    val onBg = MaterialTheme.colorScheme.onBackground

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(174.dp)
    ) {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
        ) {
            if (PlayerAppearancePrefs.nothingStyle) {
                // Nothing preview: the flat canvas the real player paints.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(rememberNothingTokens().canvas)
                )
            } else {
                PlayerBackdrop(
                    style = style,
                    artUrl = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(pal.yellow)
                        .border(2.dp, BorderBlack, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondary)
                            .border(2.dp, BorderBlack, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "J",
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            "Midnight Drive",
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onTertiary
                        )
                        Text(
                            "Jukebox",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.70f)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(onBg.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = null,
                        tint = onBg,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    ChunkyPlayButton(
                        playing = true,
                        onClick = {},
                        size = 44.dp,
                        fill = fill,
                        contentColor = ink,
                        shadowOffset = 3.dp
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = null,
                        tint = onBg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            // The backdrop is a child, so the ink frame must be drawn after it.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, shape)
            )
        }
    }
}

@Composable
private fun PlayerSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    pal: VoxPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = pal.onSurface
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = pal.yellow,
                checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                uncheckedThumbColor = pal.onSurface,
                uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
            )
        )
    }
}

/**
 * Your account: sign in to YouTube, or manage the signed-in account.
 * Opens LoginScreen, which lives behind the YtAuth seam. The whole card is the
 * tap target; the old version only made the MANAGE label tappable.
 */
@Composable
private fun AccountSection(pal: VoxPalette, auth: YtAuth, onSignIn: () -> Unit) {
    val glassOn = glassEnabled()
    SettingsHeader(title = "Your account", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    val ytSignedIn by auth.isLoggedIn.collectAsState(initial = false)
    val ytAccount by auth.currentAccount.collectAsState(initial = null)
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSignIn() }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val photo = ytAccount?.photoUrl?.takeIf { ytSignedIn && it.isNotBlank() }
                if (photo == null) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = null,
                        tint = pal.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    AsyncImage(
                        model = photo,
                        contentDescription = "Profile picture",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, CircleShape)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        ytAccount?.name?.takeIf { ytSignedIn } ?: "Your account",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        when {
                            !ytSignedIn -> "Sign in to sync playlists and history with YouTube"
                            !ytAccount?.email.isNullOrBlank() -> ytAccount?.email.orEmpty()
                            !ytAccount?.channelHandle.isNullOrBlank() -> ytAccount?.channelHandle.orEmpty()
                            else -> "Signed in"
                        },
                        fontSize = 11.sp,
                        color = pal.onSurface.copy(alpha = 0.65f)
                    )
                }
                Text(
                    if (ytSignedIn) "MANAGE" else "SIGN IN",
                    modifier = Modifier.padding(8.dp),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = pal.pink
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    SettingsHeader(title = "YouTube sync", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // The master switch for every account mutation. Local likes and playlists
    // keep working with it off — they just never reach YouTube.
    val syncOn by AppSettings.youtubeSync.state.collectAsState()
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Refresh,
            title = "Sync with YouTube",
            subtitle = when {
                !ytSignedIn -> "Sign in to sync likes and playlists"
                syncOn -> "Likes and playlists mirror to this account"
                else -> "Everything stays on this phone only"
            },
            checked = syncOn,
            enabled = ytSignedIn
        ) { enabled ->
            AppSettings.youtubeSync.set(enabled)
            // The list of the account's playlists is a read from YouTube, so it
            // belongs to the same switch: off forgets it, on re-reads it.
            if (enabled && ytSignedIn) {
                AccountLibrary.load(force = true)
            } else {
                AccountLibrary.clear()
            }
        }
    }

    // Sync status + manual retry (Echo's sync surface, sized down): the
    // status line names what failed, Sync now is the force-retry that
    // bypasses the 30-minute cooldown.
    if (ytSignedIn) {
        val syncState by AccountLibrary.syncState.collectAsState()
        Spacer(modifier = Modifier.height(12.dp))
        SettingsGroup(pal = pal) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Library sync",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = pal.onSurface
                    )
                    Text(
                        when (syncState.status) {
                            AccountSyncStatus.SYNCING -> "Syncing playlists, liked albums, subscriptions…"
                            AccountSyncStatus.FAILED -> syncState.error ?: "Sync failed"
                            AccountSyncStatus.DONE -> if (syncState.lastSyncAt > 0) {
                                "Last synced " + java.text.SimpleDateFormat(
                                    "MMM d, HH:mm", java.util.Locale.getDefault()
                                ).format(java.util.Date(syncState.lastSyncAt)) +
                                    (syncState.error?.let { " · $it" } ?: "")
                            } else {
                                "Not synced yet"
                            }
                            AccountSyncStatus.IDLE -> "Not synced yet"
                        },
                        fontSize = 11.sp,
                        color = if (syncState.status == AccountSyncStatus.FAILED || syncState.error != null) {
                            pal.pink
                        } else {
                            pal.onSurface.copy(alpha = 0.65f)
                        }
                    )
                }
                if (syncState.status != AccountSyncStatus.SYNCING) {
                    Text(
                        "SYNC NOW",
                        modifier = Modifier
                            .clickable { AccountLibrary.load(force = true) }
                            .padding(8.dp),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = pal.pink
                    )
                }
            }
        }
    }
}

/** Navigation: the Customize Tabs button, which opens the tab customizer overlay. */
@Composable
private fun NavigationSection(pal: VoxPalette, onCustomizeTabs: () -> Unit) {
    val glassOn = glassEnabled()
    // Customize Navigation Tabs button
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        "Navigation Tabs",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Reorder & hide tabs",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .clickable { onCustomizeTabs() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("CUSTOMIZE TABS", fontWeight = FontWeight.Black, fontSize = 14.sp, color = if (glassOn) glassOnColor() else pal.onYellowColor())
                }
            }
        }
    }
}

/**
 * Storage & Downloads: cache size with a chunky clear button (guarded by the
 * warning window), and the WiFi-only downloads toggle.
 */
@Composable
private fun StorageDownloadsSection(pal: VoxPalette) {
    val glassOn = glassEnabled()
    SettingsHeader(title = "Storage & Downloads", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // Storage & Cache — shows current cache size and a chunky clear button.
    // Clearing asks first (mini warning window) and runs off the main thread.
    var cacheSize by remember { mutableStateOf(calculateCacheSize()) }
    val cacheLimitMb by AppSettings.songCacheLimitMb.state.collectAsState()
    var cacheCleared by remember { mutableStateOf(false) }
    var showClearWarn by remember { mutableStateOf(false) }
    // Which cache the warning window is armed for: "songs", "image" or "all".
    var clearTarget by remember { mutableStateOf("songs") }
    val cacheScope = rememberCoroutineScope()
    val cacheShape = RoundedCornerShape(16.dp)
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(cacheShape)
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cacheShape)
                .then(if (glassOn) Modifier.lightweightGlassSurface(cacheShape) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, cacheShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        "Storage & Cache",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Cache size: $cacheSize MB",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .clickable { clearTarget = "songs"; showClearWarn = true },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = if (glassOn) glassOnColor() else pal.onYellowColor(),
                            modifier = Modifier.size(18.dp)
                        )
                        Text("CLEAR CACHE", fontWeight = FontWeight.Black, fontSize = 14.sp, color = if (glassOn) glassOnColor() else pal.onYellowColor())
                    }
                }
            }
            // Laya's song-cache limit: cycles 256/512/1024/2048 MB. The cache
            // evictor is built once at startup, so the new ceiling applies
            // after the app is restarted — the row says so rather than
            // pretending the tap resized a live SimpleCache.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val options = listOf(256, 512, 1024, 2048)
                        val next = options[(options.indexOf(cacheLimitMb).coerceAtLeast(0) + 1) % options.size]
                        AppSettings.songCacheLimitMb.set(next)
                    }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Song cache limit", fontWeight = FontWeight.Black, fontSize = 15.sp, color = pal.onSurface)
                    Text("Applies after restart", fontSize = 11.sp, color = pal.onSurface)
                }
                Text("$cacheLimitMb MB", fontWeight = FontWeight.Black, fontSize = 14.sp, color = pal.onSurface)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            // Laya's split clear actions: song cache (above), image cache, all.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { clearTarget = "image"; showClearWarn = true }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clear image cache", fontWeight = FontWeight.Black, fontSize = 15.sp, color = pal.onSurface)
                    Text("Frees space used by album artwork", fontSize = 11.sp, color = pal.onSurface)
                }
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = pal.onSurface, modifier = Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { clearTarget = "all"; showClearWarn = true }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clear all cache", fontWeight = FontWeight.Black, fontSize = 15.sp, color = pal.onSurface)
                    Text("Songs, artwork and temporary files", fontSize = 11.sp, color = pal.onSurface)
                }
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = pal.onSurface, modifier = Modifier.size(20.dp))
            }
            if (cacheCleared) {
                Text(
                    "Cache cleared!",
                    fontSize = 11.sp,
                    color = pal.onSurface,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // WiFi-only downloads toggle — prevents downloads on mobile data
    val wifiOnly by DownloadPrefs.wifiOnly.collectAsState(initial = false)
    val downloadScope = rememberCoroutineScope()
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "WiFi-only downloads",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Only download on WiFi",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = { enabled ->
                        downloadScope.launch {
                            DownloadPrefs.setWifiOnly(enabled)
                            JukeboxDownloads.setWifiOnly(enabled)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = pal.yellow,
                        checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                        uncheckedThumbColor = pal.onSurface,
                        uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
                    )
                )
            }
        }
    }

    // Mini warning window before wiping downloaded song data: ChunkyWindow, not
    // AlertDialog — this is the app's own window idiom.
    if (showClearWarn) {
        val clearContext = LocalContext.current
        ChunkyWindow(
            title = "Clear cache?",
            onDismissRequest = { showClearWarn = false }
        ) {
            Text(
                when (clearTarget) {
                    "image" -> "Album artwork will reload on next use. Playback and playlists are unaffected."
                    "all" -> "Cached songs and artwork will reload on next play. Downloads, playback and playlists are unaffected."
                    else -> "Cached songs will re-download on next play. Playback and playlists are unaffected."
                },
                fontSize = 13.sp,
                color = pal.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChunkyAction(
                label = "Clear",
                color = pal.pink,
                onClick = {
                    showClearWarn = false
                    val target = clearTarget
                    val ctx = clearContext
                    cacheScope.launch(Dispatchers.IO) {
                        if (target == "songs" || target == "all") {
                            JukeboxApplication.clearCache()
                            cacheSize = 0
                        }
                        if (target == "image" || target == "all") {
                            runCatching {
                                val loader = coil3.SingletonImageLoader.get(ctx)
                                loader.memoryCache?.clear()
                                loader.diskCache?.clear()
                            }
                        }
                        cacheCleared = true
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Cancel",
                // pal.bg, not pal.surface: the window itself is surface-coloured, so a
                // surface Cancel would disappear into the background.
                color = pal.bg,
                onClick = { showClearWarn = false }
            )
        }
    }
}

/**
 * Playback & Home: the autoplay toggle, the music-genre picker (a ChunkyWindow
 * that refreshes the home feed on save), and per-playlist visibility on Home.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackHomeSection(
    pal: VoxPalette,
    playerVm: PlayerViewModel,
    homeVm: HomeViewModel,
    playlistsVm: PlaylistsViewModel?
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    // Genre picker state — dialog fetches the live grid once per open
    var genreOpen by remember { mutableStateOf(false) }
    var blockedOpen by remember { mutableStateOf(false) }
    var genreList by remember { mutableStateOf<List<GenreItem>>(emptyList()) }
    var genreSelected by remember { mutableStateOf(OnboardingStore.selectedGenres.toSet()) }
    var genreLoading by remember { mutableStateOf(false) }

    SettingsHeader(title = "Playback", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // Autoplay: at the end of the queue, wrap back to the top instead of stopping.
    // Same card idiom as the WiFi toggle above.
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Autoplay",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Play the queue again when it ends",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Switch(
                    checked = playerVm.autoplayOn,
                    onCheckedChange = { playerVm.toggleAutoplay() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = pal.yellow,
                        checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                        uncheckedThumbColor = pal.onSurface,
                        uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
                    )
                )
            }
            // Pause history shares the autoplay card (same switch idiom, one divider
            // between rows — the pattern the Home playlists card already uses).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Pause history",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Stop recording what you play",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Switch(
                    checked = playerVm.pauseHistory,
                    onCheckedChange = { playerVm.togglePauseHistory() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = pal.yellow,
                        checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                        uncheckedThumbColor = pal.onSurface,
                        uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
                    )
                )
            }
            // Crossfade takes the third slot on the same card: same switch idiom,
            // same divider — one "how playback behaves" card instead of three.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Waves,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Crossfade",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Fade the last 3 seconds of every song",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Switch(
                    checked = playerVm.crossfadeOn,
                    onCheckedChange = { playerVm.toggleCrossfade() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = pal.yellow,
                        checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                        uncheckedThumbColor = pal.onSurface,
                        uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
                    )
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    SettingsHeader(title = "Player & device", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    val preloadLyrics by AppSettings.preloadLyrics.state.collectAsState()
    val autoSkip by AppSettings.autoSkipOnError.state.collectAsState()
    val keepScreen by AppSettings.keepScreenOn.state.collectAsState()
    val stopOnClear by AppSettings.stopOnTaskClear.state.collectAsState()
    val pauseMuted by AppSettings.pauseWhenMuted.state.collectAsState()
    val volumeKeys by AppSettings.screenOffVolumeKeys.state.collectAsState()
    val resumeBluetooth by AppSettings.resumeOnBluetooth.state.collectAsState()
    val showSeekButtons by AppSettings.showSeekButtons.state.collectAsState()
    val preloadNextSong by AppSettings.preloadNextSong.state.collectAsState()
    val preloadLimit by AppSettings.preloadLimit.state.collectAsState()
    val highRefresh by AppSettings.highRefreshRate.state.collectAsState()
    val playbackEngine by AppSettings.playbackEngine.state.collectAsState()
    val dataSaverOn by AppSettings.dataSaver.state.collectAsState()

    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Lyrics,
            title = "Preload lyrics",
            subtitle = "Fetch the next song's lyrics in advance",
            checked = preloadLyrics
        ) { AppSettings.preloadLyrics.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SkipNext,
            title = "Auto-skip on error",
            subtitle = "Move on when a song cannot play",
            checked = autoSkip
        ) { AppSettings.autoSkipOnError.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.PhoneAndroid,
            title = "Keep screen on",
            subtitle = "While the full player is open",
            checked = keepScreen
        ) { AppSettings.keepScreenOn.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Block,
            title = "Stop music when app is closed",
            subtitle = "A swipe from Recents stops playback",
            checked = stopOnClear
        ) { AppSettings.stopOnTaskClear.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Pause when media is muted",
            subtitle = "Muting the music stream pauses it",
            checked = pauseMuted
        ) { AppSettings.pauseWhenMuted.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SkipPrevious,
            title = "Volume keys skip with screen off",
            subtitle = "Volume up/down changes track, not volume",
            checked = volumeKeys
        ) { AppSettings.screenOffVolumeKeys.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Resume on Bluetooth connect",
            subtitle = "Start again when your headphones return",
            checked = resumeBluetooth
        ) { AppSettings.resumeOnBluetooth.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.PhoneAndroid,
            title = "High refresh rate",
            subtitle = "Ask the display for its fastest mode (90/120 Hz)",
            checked = highRefresh
        ) { AppSettings.highRefreshRate.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Replay10,
            title = "Show 10-second seek buttons",
            subtitle = "Back / forward 10s buttons in the full player",
            checked = showSeekButtons
        ) { AppSettings.showSeekButtons.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SkipNext,
            title = "Preload next song",
            subtitle = if (dataSaverOn) "Paused while Data Saver is on"
                else "Resolve upcoming streams ahead of time",
            checked = preloadNextSong,
            enabled = !dataSaverOn
        ) { AppSettings.preloadNextSong.set(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Preload limit",
            subtitle = "How many upcoming songs to resolve",
            value = preloadLimit.toString(),
            options = listOf("1", "3", "5", "10"),
            enabled = preloadNextSong && !dataSaverOn
        ) { AppSettings.preloadLimit.set(it.toIntOrNull() ?: 10) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Playback engine",
            subtitle = playbackEngine.description,
            value = playbackEngine.label,
            options = PlaybackEngineOption.entries.map { it.label }
        ) { label ->
            PlaybackEngineOption.entries.firstOrNull { it.label == label }
                ?.let { AppSettings.playbackEngine.set(it) }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    SettingsHeader(title = "Home & Library", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // Music genres and Blocked songs are two verbs, not two kinds of control,
    // so they share one card and one 3D shadow like every other settings group
    // instead of floating as two separate cards.
    SettingsGroup(pal = pal) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.QueueMusic,
                contentDescription = null,
                tint = pal.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Music genres",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = pal.onSurface
                )
                Text(
                    if (OnboardingStore.selectedGenres.isEmpty()) "Shapes your home feed"
                    else OnboardingStore.selectedGenres.joinToString(", "),
                    fontSize = 11.sp,
                    color = pal.onSurface
                )
            }
            Text(
                "CHANGE",
                modifier = Modifier
                    .clickable {
                        genreSelected = OnboardingStore.selectedGenres.toSet()
                        genreOpen = true
                    }
                    .padding(8.dp),
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = pal.pink
            )
        }

        GroupDivider()

        // Blacklist management. A blocked song is filtered out of Search and Home — the
        // very lists its menu lives on — so this list is the only way back once it is
        // hidden. Same row, same shadow as the genre verb above.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Block,
                contentDescription = null,
                tint = pal.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Blocked songs",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = pal.onSurface
                )
                Text(
                    if (BlockedSongs.songs.isEmpty()) "Nothing hidden yet"
                    else "${BlockedSongs.songs.size} hidden from Search & Home",
                    fontSize = 11.sp,
                    color = pal.onSurface
                )
            }
            Text(
                "MANAGE",
                modifier = Modifier
                    .clickable { blockedOpen = true }
                    .padding(8.dp),
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = pal.pink
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Home icons", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    val showPodcastsIcon by AppSettings.showPodcastsHomeIcon.state.collectAsState()
    val showChartsIcon by AppSettings.showChartsHomeIcon.state.collectAsState()
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Podcasts,
            title = "Podcasts icon on Home",
            subtitle = "Show the Podcasts shortcut in the Home top bar",
            checked = showPodcastsIcon
        ) { AppSettings.showPodcastsHomeIcon.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.BarChart,
            title = "Charts icon on Home",
            subtitle = "Show the Charts shortcut in the Home top bar",
            checked = showChartsIcon
        ) { AppSettings.showChartsHomeIcon.set(it) }
    }

    if (blockedOpen) {
        ChunkyWindow(
            title = "Blocked songs",
            onDismissRequest = { blockedOpen = false }
        ) {
            if (BlockedSongs.songs.isEmpty()) {
                Text(
                    "Nothing blocked",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    BlockedSongs.songs.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.title,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    entry.artist.ifBlank { "Unknown artist" },
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                                )
                            }
                            TextButton(onClick = { BlockedSongs.unblock(entry.videoId) }) {
                                Text(
                                    "UNBLOCK",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    color = pal.pink
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { blockedOpen = false },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        "DONE",
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = pal.pink
                    )
                }
            }
        }
    }

    if (genreOpen) {
        LaunchedEffect(Unit) {
            genreLoading = true
            genreList = SearchRepository().moodAndGenres()
            genreLoading = false
        }
        ChunkyWindow(
            title = "Music genres",
            onDismissRequest = { genreOpen = false }
        ) {
            if (genreLoading) {
                Text("Loading genres...", fontSize = 13.sp, color = pal.onSurface)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        genreList.forEach { genre ->
                            val isSelected = genre.title in genreSelected
                            HomeFilterChip(
                                label = genre.title,
                                selected = isSelected,
                                onClick = {
                                    genreSelected =
                                        if (isSelected) genreSelected - genre.title
                                        else genreSelected + genre.title
                                }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            ChunkyAction(
                label = "Save",
                color = pal.pink,
                onClick = {
                    genreOpen = false
                    val endpoints = genreList
                        .filter { it.title in genreSelected }
                        .map { Triple(it.title, it.browseId, it.params) }
                    OnboardingStore.complete(context, endpoints)
                    if (endpoints.isNotEmpty()) homeVm.loadPersonalized()
                    else homeVm.load(null)
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Cancel",
                color = pal.bg,
                onClick = { genreOpen = false }
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Your-playlists visibility — master switch for the Home section plus
    // one row per playlist. Same card idiom as the WiFi toggle above.
    val homePlaylists = playlistsVm?.playlists?.collectAsState()?.value.orEmpty()
    val visibleCount =
        homePlaylists.count { HomePrefs.isVisible(it.playlist.id, it.playlist.isSystem) }
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Your playlists on Home",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        if (homePlaylists.isEmpty()) "No playlists yet"
                        else "$visibleCount of ${homePlaylists.size} shown",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Switch(
                    checked = HomePrefs.showYourPlaylists,
                    onCheckedChange = { enabled ->
                        HomePrefs.setShowYourPlaylists(context, enabled)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = pal.yellow,
                        checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                        uncheckedThumbColor = pal.onSurface,
                        uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
                    )
                )
            }
            if (homePlaylists.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (glassOn) GlassEdgeWidth else 3.dp)
                        .background(if (glassOn) GlassEdgeColor else BorderBlack)
                )
                homePlaylists.forEach { entry ->
                    val visible =
                        HomePrefs.isVisible(entry.playlist.id, entry.playlist.isSystem)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.playlist.name,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = pal.onSurface
                            )
                            Text(
                                "${entry.songCount} songs",
                                fontSize = 11.sp,
                                color = pal.onSurface
                            )
                        }
                        Switch(
                            checked = visible,
                            onCheckedChange = { show ->
                                HomePrefs.setVisible(
                                    context, entry.playlist.id, entry.playlist.isSystem, show
                                )
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = pal.yellow,
                                checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                                uncheckedThumbColor = pal.onSurface,
                                uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(22.dp))

    // Playback DSP lives inside Playback now (its own hub row is gone); the
    // "dsp" route still renders it standalone for search deep-links.
    DspSection(pal, playerVm)
}

/**
 * Backup & Update: one JSON file through the system picker (playlists plus every
 * personalization setting — no accounts, no servers), then the updater section.
 */
@Composable
private fun BackupUpdateSection(
    pal: VoxPalette,
    playlistsVm: PlaylistsViewModel?,
    homeVm: HomeViewModel
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current

    SettingsHeader(title = "Backup & Restore", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // Backup & restore — one JSON file through the system picker: playlists
    // plus every personalization setting. No accounts, no servers.
    val backupScope = rememberCoroutineScope()
    var pendingBackup by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingBackup
        if (uri != null && json != null) {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray())
            }
            Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show()
        }
        pendingBackup = null
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || playlistsVm == null) return@rememberLauncherForActivityResult
        backupScope.launch(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.readText()
            val backup = text?.let { BackupManager.import(it) }
            if (backup == null) {
                backupScope.launch(Dispatchers.Main) {
                    Toast.makeText(context, "Invalid backup file", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            // Idempotent import: reuse a same-named playlist (adding only
            // missing songs) instead of duplicating on every import.
            for (bp in backup.playlists) {
                val songs = bp.songs.map {
                    SearchResult(it.videoId, it.title, it.artist, it.thumb, addedAt = it.addedAt)
                }
                val existing = playlistsVm.playlists.value.firstOrNull {
                    it.playlist.name.equals(bp.name, ignoreCase = true)
                }
                if (existing == null) {
                    playlistsVm.createWithSongs(bp.name, songs)
                } else {
                    val have = playlistsVm.songsOf(existing.playlist.id).map { it.videoId }.toSet()
                    val missing = songs.filter { it.videoId !in have }
                    if (missing.isNotEmpty()) playlistsVm.addSongs(existing.playlist.id, missing)
                }
            }
            val s = backup.settings
            OnboardingStore.restoreRaw(context, s.genres, s.artists)
            ThemeStore.setMode(context, s.themeMode)
            ThemeStore.setPalette(context, s.paletteId)
            if (s.customColors.size == 7) {
                ThemeStore.setCustom(
                    context,
                    VoxCustom(
                        s.customColors[0], s.customColors[1], s.customColors[2],
                        s.customColors[3], s.customColors[4], s.customColors[5],
                        s.customColors[6]
                    )
                )
            }
            if (s.tabOrder.isNotBlank()) {
                context.jukeboxNavDataStore.edit { prefs ->
                    prefs[stringPreferencesKey("tab_order")] = s.tabOrder
                }
            }
            // Visibility travels by playlist NAME now; legacy "id=0/1"
            // entries are applied by id as a best-effort fallback.
            val nameToId = playlistsVm.playlists.value.associate { it.playlist.name.lowercase() to it.playlist.id }
            val visibility = mutableMapOf<Long, Boolean>()
            s.homeVisibility.lines().forEach { entry ->
                val byName = entry.split("|").takeIf { it.size == 2 }
                if (byName != null) {
                    nameToId[byName[0].lowercase()]?.let { visibility[it] = byName[1] == "1" }
                } else {
                    val byId = entry.split("=").takeIf { it.size == 2 }
                    val id = byId?.first()?.toLongOrNull()
                    if (id != null && byId != null) visibility[id] = byId[1] == "1"
                }
            }
            HomePrefs.restore(context, s.homeShow, visibility)
            ThemeStore.setFont(context, s.fontId)
            s.presetColors.split(";").forEach { chunk ->
                val parts = chunk.split(",")
                if (parts.size == 8) {
                    val ints = parts.drop(1).mapNotNull { it.toIntOrNull() }
                    if (ints.size == 7) {
                        ThemeStore.setPresetCustom(
                            context, parts[0],
                            jukebox.music.ui.theme.VoxCustom(
                                bg = ints[0], card = ints[1], icons = ints[2], nav = ints[3],
                                pink = ints[4], teal = ints[5], yellow = ints[6]
                            )
                        )
                    }
                }
            }
            DownloadPrefs.setWifiOnly(s.wifiOnly)
            JukeboxDownloads.setWifiOnly(s.wifiOnly)
            PlayerAppearancePrefs.restore(
                context = context,
                background = s.playerBackground,
                buttons = s.playerButtons,
                slider = s.playerSlider,
                miniPlayer = s.miniPlayerStyle,
                hideVolume = s.hideVolumeSlider,
                appleMusicInspired = s.appleMusicInspired,
                swipeToChangeSong = s.swipeToChangeSong,
                nothingStyle = s.playerNothingStyle,
                liquidEverywhere = s.liquidEverywhere,
                liquidBlurDp = s.liquidBlurDp,
                liquidTintAlpha = s.liquidTintAlpha,
                liquidPlayer = s.liquidPlayer,
                liquidMini = s.liquidMini,
                liquidNav = s.liquidNav,
                liquidMenus = s.liquidMenus,
                eqStyle = s.eqStyle
            )
            jukebox.music.data.PodcastProgress.restoreAll(s.podcastProgress)
            BlockedSongs.restore(s.blockedSongs.map {
                BlockedSongs.Entry(it.videoId, it.title, it.artist)
            })
            LikeStore.restoreDisliked(s.dislikedIds)
            BlockedArtists.restore(s.blockedArtists.mapNotNull { encoded ->
                val parts = encoded.split("\t")
                val bid = parts.getOrElse(0) { "" }
                val nm = parts.getOrElse(1) { "" }
                if (bid.isBlank() && nm.isBlank()) null else BlockedArtists.Entry(bid, nm)
            })
            if (s.extensionsJson.isNotBlank()) ExtensionSources.importJson(s.extensionsJson)
            jukebox.music.data.models.LyricsStyleStore.setPageStyle(
                context,
                runCatching {
                    jukebox.music.data.models.LyricsPageStyle.valueOf(s.lyricsPageStyle)
                }.getOrDefault(jukebox.music.data.models.LyricsPageStyle.MODERN)
            )
            jukebox.music.data.models.LyricsStyleStore.setAutoHide(context, s.lyricsAutoHide)
            HomePrefs.setHorizontalScrollLayout(context, s.homeHorizontalLayout)
            HomePrefs.setEqualizerEnabled(context, s.homeEqualizerEnabled)
            // Full "jukebox" prefs dump (all AppSettings + lyrics style): applied
            // last so it wins over the targeted setters above, then reloaded
            // into the in-memory state flows.
            if (s.appPrefs.isNotEmpty()) {
                val prefsFile = context.getSharedPreferences("jukebox", android.content.Context.MODE_PRIVATE)
                val ed = prefsFile.edit()
                // Replace, don't merge: keys the source no longer has (e.g.
                // after a reset) must not survive on the target. Runtime
                // queue state is the only survivor.
                val preserved = setOf("queue_state", "queue_duration_ms", "queue_hand_built", "now_playing")
                prefsFile.all.keys.forEach { key ->
                    if (key !in s.appPrefs && key !in preserved) ed.remove(key)
                }
                for ((k, enc) in s.appPrefs) {
                    if (k == "lyrics_ai_key" || k.contains("cookie", ignoreCase = true)) continue
                    val sep = enc.indexOf(':')
                    if (sep < 0) continue
                    val v = enc.substring(sep + 1)
                    when (enc.substring(0, sep)) {
                        "b" -> ed.putBoolean(k, v == "true")
                        "i" -> v.toIntOrNull()?.let { ed.putInt(k, it) }
                        "l" -> v.toLongOrNull()?.let { ed.putLong(k, it) }
                        "f" -> v.toFloatOrNull()?.let { ed.putFloat(k, it) }
                        "s" -> ed.putString(k, v)
                        "set" -> ed.putStringSet(k, v.split(",").filter { it.isNotBlank() }.toSet())
                    }
                }
                ed.apply()
                AppSettings.init(context)
                KatePlayerPrefs.reload()
            }
            homeVm.loadPersonalized()
            backupScope.launch(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "Restored ${backup.playlists.size} playlists",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    Box {
        if (!glassOn) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Backup & restore",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        "Playlists plus all settings, one file",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    ChunkyAction(
                        label = "Export",
                        color = pal.cyan,
                        onClick = {
                            backupScope.launch(Dispatchers.IO) {
                                val list = playlistsVm?.playlists?.value.orEmpty()
                                    .filter { !it.playlist.isSystem }
                                val bps = list.map { e ->
                                    val songs = playlistsVm!!.songsOf(e.playlist.id)
                                    BackupManager.BackupPlaylist(
                                        e.playlist.name,
                                        songs.map {
                                            BackupManager.BackupSong(
                                                it.videoId, it.title, it.artist,
                                                it.thumbnailUrl, it.addedAt
                                            )
                                        }
                                    )
                                }
                                val tabs = try {
                                    context.jukeboxNavDataStore.data.first()
                                        .get(stringPreferencesKey("tab_order")).orEmpty()
                                } catch (_: Exception) {
                                    ""
                                }
                                pendingBackup = BackupManager.export(
                                    bps,
                                    BackupManager.BackupSettings(
                                        genres = OnboardingStore.rawGenres(),
                                        artists = OnboardingStore.rawArtists(),
                                        themeMode = ThemeStore.mode,
                                        paletteId = ThemeStore.paletteId,
                                        customColors = slotsOf(ThemeStore.custom).map { it.second },
                                        tabOrder = tabs,
                                        homeShow = HomePrefs.showYourPlaylists,
                                        fontId = ThemeStore.fontId,
                                        presetColors = ThemeStore.presetCustoms.entries.joinToString(";") { (pid, c) ->
                                            listOf(pid, c.bg, c.card, c.icons, c.nav, c.pink, c.teal, c.yellow).joinToString(",")
                                        },
                                        // Keyed by playlist NAME (local IDs differ per device).
                                        homeVisibility = playlistsVm?.playlists?.value.orEmpty()
                                            .associate { it.playlist.id to it.playlist.name }
                                            .entries
                                            .mapNotNull { (id, name) ->
                                                HomePrefs.visibilityOverrides[id]?.let { v ->
                                                    "${name.replace("|", " ").replace("\n", " ")}|${if (v) 1 else 0}"
                                                }
                                            }
                                            .joinToString("\n"),
                                        wifiOnly = DownloadPrefs.wifiOnly.value,
                                        playerBackground = PlayerAppearancePrefs.backgroundStyle.name,
                                        playerButtons = PlayerAppearancePrefs.buttonStyle.name,
                                        playerSlider = PlayerAppearancePrefs.sliderStyle.name,
                                        miniPlayerStyle = PlayerAppearancePrefs.miniPlayerStyle.name,
                                        hideVolumeSlider = PlayerAppearancePrefs.hideVolumeSlider,
                                        appleMusicInspired = PlayerAppearancePrefs.appleMusicInspired,
                                        swipeToChangeSong = PlayerAppearancePrefs.swipeToChangeSong,
                                        playerNothingStyle = PlayerAppearancePrefs.nothingStyle,
                                        liquidEverywhere = PlayerAppearancePrefs.liquidEverywhere,
                                        liquidBlurDp = PlayerAppearancePrefs.liquidBlurDp,
                                        liquidTintAlpha = PlayerAppearancePrefs.liquidTintAlpha,
                                        liquidPlayer = PlayerAppearancePrefs.liquidPlayer,
                                        liquidMini = PlayerAppearancePrefs.liquidMini,
                                        liquidNav = PlayerAppearancePrefs.liquidNav,
                                        liquidMenus = PlayerAppearancePrefs.liquidMenus,
                                        eqStyle = PlayerAppearancePrefs.eqStyle.name,
                                        podcastProgress = jukebox.music.data.PodcastProgress.snapshot(),
                                        blockedSongs = BlockedSongs.songs.map {
                                            BackupManager.BackupSong(it.videoId, it.title, it.artist, "", 0L)
                                        },
                                        dislikedIds = LikeStore.disliked.value.toList(),
                                        blockedArtists = BlockedArtists.artists.map { "${it.browseId}\t${it.name}" },
                                        extensionsJson = ExtensionSources.exportJson(),
                                        lyricsPageStyle = jukebox.music.data.models.LyricsStyleStore
                                            .getPageStyle(context).name,
                                        lyricsAutoHide = jukebox.music.data.models.LyricsStyleStore
                                            .getAutoHide(context),
                                        homeHorizontalLayout = HomePrefs.horizontalScrollLayout,
                                        homeEqualizerEnabled = HomePrefs.equalizerEnabled,
                                        // Credentials never ride in a backup file.
                                        appPrefs = context.getSharedPreferences(
                                            "jukebox", android.content.Context.MODE_PRIVATE
                                        ).all.filterKeys { k ->
                                            k != "lyrics_ai_key" && !k.contains("cookie", ignoreCase = true)
                                        }.mapNotNull { (k, v) ->
                                            val enc = when (v) {
                                                is Boolean -> "b:$v"
                                                is Int -> "i:$v"
                                                is Long -> "l:$v"
                                                is Float -> "f:$v"
                                                is String -> "s:$v"
                                                is Set<*> -> "set:" + v.filterIsInstance<String>().joinToString(",")
                                                else -> return@mapNotNull null
                                            }
                                            k to enc
                                        }.toMap()
                                    )
                                )
                                exportLauncher.launch("jukebox-backup.json")
                            }
                        }
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    ChunkyAction(
                        label = "Import",
                        color = pal.bg,
                        onClick = { importLauncher.launch(arrayOf("application/json")) }
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    UpdateSettingsSection(pal = pal)
}

// ---- Section headers + About rows ----

private fun launchUrl(context: Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

/** Small caps label dividing Settings into groups. */
@Composable
private fun SettingsHeader(title: String, pal: VoxPalette) {
    Text(
        title.uppercase(),
        fontWeight = FontWeight.Black,
        fontSize = 12.sp,
        color = pal.yellow,
        modifier = Modifier.padding(start = 4.dp)
    )
}

/** One tappable About row: icon + title + subtitle, same card idiom as above. */
@Composable
private fun AboutRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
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
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ---- App icon switcher ----
// Picker positions 1..6 map to these aliases. The alias numbers of the remaining
// icons are kept stable (Classic=4, Metal=5, Vibrant=6) so devices already using
// one of them keep the same home-screen icon across updates. Legacy alias 3
// carried the removed Retro icon: it stays in the manifest pointing at Glass
// Finish, is never offered in the picker, and is always disabled on a pick.
private val pickerIconAliases = listOf(
    "jukebox.music.LauncherIcon1",
    "jukebox.music.LauncherIcon2",
    "jukebox.music.LauncherIcon4",
    "jukebox.music.LauncherIcon5",
    "jukebox.music.LauncherIcon6",
    "jukebox.music.LauncherIcon7"
)
// Display names matching pickerIconAliases order (picker positions 1..6).
private val pickerIconNames = listOf(
    "Liquid Glass",
    "Glass Finish",
    "Classic",
    "Metal Finish",
    "Vibrant Coral",
    "Paper Music"
)
private const val LEGACY_ICON_ALIAS = "jukebox.music.LauncherIcon3"
private val appIconAliases = pickerIconAliases + LEGACY_ICON_ALIAS

// 1-based picker position (1..6). PackageManager remembers the choice, so no
// extra preference file.
private fun currentIcon(context: Context): Int {
    val pm = context.packageManager
    pickerIconAliases.forEachIndexed { i, name ->
        when (pm.getComponentEnabledSetting(ComponentName(context, name))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> return i + 1
            // DEFAULT only returns here for alias 2, which the manifest enables.
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> if (i == 1) return 2
        }
    }
    // Legacy alias 3 enabled on an older build: it now points at Glass Finish
    // in the manifest, i.e. picker position 2.
    if (pm.getComponentEnabledSetting(ComponentName(context, LEGACY_ICON_ALIAS)) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return 2
    return 2
}

/** Escape hatch: re-enables alias 2 (Glass Finish), the default icon. */
private fun resetAppIcon(context: Context) = setAppIcon(context, 2)

// Enable the picked alias FIRST, so the launcher never sees a moment with zero icons.
// Chosen is a 1-based picker position (1..6), not an alias number.
private fun setAppIcon(context: Context, chosen: Int) {
    val pm = context.packageManager
    val picked = pickerIconAliases[chosen - 1]
    pm.setComponentEnabledSetting(
        ComponentName(context, picked),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP
    )
    appIconAliases.forEach { name ->
        // Every non-picked alias is disabled, so exactly one icon shows on the home screen.
        // That includes the default alias (2) — and Android Studio launches the FIRST
        // main/launcher entry BY NAME from the merged manifest, ignoring device state, so
        // picking another icon breaks the Run button until "Reset launcher icon" is tapped.
        // See resetAppIcon above. The legacy alias is disabled here too.
        if (name != picked) pm.setComponentEnabledSetting(
            ComponentName(context, name),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}

// Calculate total cache size in MB from the cache directory
private fun calculateCacheSize(): Long {
    val dir = JukeboxApplication.getCacheDirectory()
    if (!dir.exists()) return 0
    val bytes = dir.walkTopDown().filter { it.isFile }.map { it.length() }.sum()
    return bytes / (1024 * 1024)
}

// Grit-style swatch: a 6-slice pie of the palette's own colours.
// Concept from Grit's PaletteStylePicker — arcs drawn with useCenter = true.
/** Readable ink on this palette's yellow fill: black on bright yellows
 *  (Vox paints pal.dark there), white on dark ones. Same rule the scheme's
 *  onTertiary uses, for the many Settings fills painted with pal.yellow. */
private fun VoxPalette.onYellowColor(): Color =
    if (yellow.luminance() > 0.5f) BorderBlack else Color.White

@Composable
internal fun PaletteDot(
    palette: VoxPalette,
    selected: Boolean,
    tickColor: Color,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        // Every theme uses Vox's picker look: a hard diagonal split of bg
        // (top-left) and yellow (bottom-right), like its
        // LinearGradient(0.5 | 0.5) swatch, with a plain check when selected.
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(palette.bg)
            val path = Path().apply {
                moveTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path, palette.yellow)
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = palette.name,
                tint = if (palette.yellow.luminance() > 0.5f) BorderBlack else tickColor,
                modifier = Modifier.size(20.dp)
            )
        }
        // Border last, so the ring paints on top of the pie.
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(if (selected) 3.dp else 1.5.dp, BorderBlack, CircleShape)
        )
    }
}

// ---- My Palette: the 7 colours the user picks ----
// Presets = every colour the built-in palettes use, plus neutrals.
private val PresetColours = listOf(
    0xFF000000, 0xFF101014, 0xFF1C1C24, 0xFF2E2E2E, 0xFF4A4A4A, 0xFF8A8A8A, 0xFFB8B8B8, 0xFFEAEAEA,
    0xFFFFFFFF, 0xFFF4F4F6, 0xFFFFE7D0, 0xFFFFF7EC, 0xFFFFC700, 0xFFFFB800, 0xFFFF6B9D, 0xFFFF4D80,
    0xFF00D4AA, 0xFF00FFFF, 0xFF00F0FF, 0xFF118AB2, 0xFF6B48FF, 0xFFB026FF, 0xFFE02A4C, 0xFFFF3333
).map { it.toInt() }

private fun hexOf(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

// Accepts "#RRGGBB" or "RRGGBB"; returns null while the text is incomplete.
private fun parseHex(raw: String): Int? {
    val t = raw.trim().removePrefix("#")
    if (t.length != 6) return null
    val v = t.toLongOrNull(16) ?: return null
    return (0xFF000000L or v).toInt()
}

// The 7 editable slots, shared by the editor window and the colour dialog.
private fun slotsOf(c: VoxCustom) = listOf(
    "Background" to c.bg,
    "Card" to c.card,
    "Icons & text" to c.icons,
    "Navigation" to c.nav,
    "Pink (primary)" to c.pink,
    "Teal (secondary)" to c.teal,
    "Yellow (tertiary)" to c.yellow
)

private fun withSlot(c: VoxCustom, index: Int, value: Int): VoxCustom = when (index) {
    0 -> c.copy(bg = value)
    1 -> c.copy(card = value)
    2 -> c.copy(icons = value)
    3 -> c.copy(nav = value)
    4 -> c.copy(pink = value)
    5 -> c.copy(teal = value)
    else -> c.copy(yellow = value)
}

// My Palette editor window. Edits a throwaway draft, so Cancel discards everything,
// and the preview at the top redraws on every change before you commit.
@Composable
private fun MyPaletteDialog(
    draft: VoxCustom,
    onDraftChange: (VoxCustom) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    var editing by remember { mutableStateOf(-1) }
    val bg = Color(draft.bg)
    val ink = Color(draft.icons)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = bg,
        titleContentColor = ink,
        textContentColor = ink,
        title = { Text("My Palette", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PalettePreview(draft)
                Text("Tap a colour to change it", fontSize = 11.sp, color = ink)
                slotsOf(draft).forEachIndexed { index, (label, argb) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { editing = index }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(3.dp, BorderBlack, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(label, fontWeight = FontWeight.Black, fontSize = 13.sp, color = ink)
                            Text(hexOf(argb), fontSize = 11.sp, color = ink)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text("Save", color = ink, fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ink, fontWeight = FontWeight.Black)
            }
        }
    )

    if (editing in slotsOf(draft).indices) {
        ColourDialog(
            initial = slotsOf(draft)[editing].second,
            container = bg,
            textColor = ink,
            onDismiss = { editing = -1 },
            onConfirm = { c ->
                onDraftChange(withSlot(draft, editing, c))
                editing = -1
            }
        )
    }
}

// Mini mock-up of the app drawn with the draft colours: page bg, a card with a real
// 3D shadow, accent art, and the bottom-nav pill. Live, before you hit Save.
@Composable
private fun PalettePreview(c: VoxCustom) {
    val bg = Color(c.bg)
    val card = Color(c.card)
    val ink = Color(c.icons)
    val navColour = Color(c.nav)
    // Same rule JukeboxTheme uses for shadow colour
    val shadow = if (bg.luminance() < 0.5f) Color(0xFF2E2E2E) else Color.Black
    val navInk = if (navColour.luminance() > 0.5f) Color.Black else Color.White

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        Text("Preview", fontWeight = FontWeight.Black, fontSize = 11.sp, color = ink)
        Spacer(modifier = Modifier.height(8.dp))

        Box {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(shadow)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(card)
                    .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(c.pink))
                        .border(3.dp, BorderBlack, RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Song title", fontWeight = FontWeight.Black, fontSize = 12.sp, color = ink)
                    Text("Artist name", fontSize = 10.sp, color = Color(c.teal))
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(c.yellow))
                        .border(3.dp, BorderBlack, CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(card)
                .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.3f))
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(navColour)
                    .border(2.5.dp, BorderBlack, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("NAV", fontWeight = FontWeight.Black, fontSize = 9.sp, color = navInk)
            }
        }
    }
}

@Composable
private fun ColourDialog(
    initial: Int,
    container: Color,
    textColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember { mutableStateOf(hexOf(initial)) }
    val parsed = parseHex(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = container,
        titleContentColor = textColor,
        textContentColor = textColor,
        title = { Text("Pick a colour", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetColours.chunked(8).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(2.dp, BorderBlack, CircleShape)
                                    .clickable { text = hexOf(c) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Hex  #RRGGBB") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        cursorColor = textColor,
                        focusedContainerColor = container,
                        unfocusedContainerColor = container,
                        focusedBorderColor = BorderBlack,
                        unfocusedBorderColor = BorderBlack,
                        focusedLabelColor = textColor,
                        unfocusedLabelColor = textColor
                    )
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let(onConfirm) }, enabled = parsed != null) {
                Text("Save", color = textColor, fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = textColor, fontWeight = FontWeight.Black)
            }
        }
    )
}

@Preview(showBackground = true, name = "Settings Light")
@Composable
private fun SettingsPreviewLight() {
    JukeboxTheme(darkTheme = false) {
        SettingsScreen()
    }
}

@Preview(showBackground = true, name = "Settings AMOLED")
@Composable
private fun SettingsPreviewAmoled() {
    JukeboxTheme(darkTheme = true, paletteId = "amoled") {
        SettingsScreen()
    }
}

// ---- Reusable rows for the list-style settings screens ----

/**
 * One settings row with a switch, sharing [HubRow]'s anatomy (icon, black title,
 * small subtitle) so a group can mix switches and choices inside one card.
 */
@Composable
private fun SwitchRow(
    pal: VoxPalette,
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = pal.onSurface.copy(alpha = 0.7f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { if (enabled) onCheckedChange(it) },
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = pal.yellow,
                checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                uncheckedThumbColor = pal.onSurface,
                uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
            )
        )
    }
}

/**
 * One settings row that opens a small chooser. The current value is shown on the
 * right, so the card answers "what is it set to?" without opening anything.
 */
@Composable
private fun ChoiceRow(
    pal: VoxPalette,
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String,
    options: List<String>,
    enabled: Boolean = true,
    onPick: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { open = true }
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = pal.onSurface.copy(alpha = 0.7f)
            )
        }
        Text(
            value,
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            color = pal.pink
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = pal.onSurface,
            modifier = Modifier.size(18.dp)
        )
    }
    if (open) {
        ChoiceDialog(
            pal = pal,
            title = title,
            options = options,
            selected = value,
            onDismiss = { open = false }
        ) { picked ->
            open = false
            onPick(picked)
        }
    }
}

/** A chunky-window chooser shared by every [ChoiceRow]. */
@Composable
private fun ChoiceDialog(
    pal: VoxPalette,
    title: String,
    options: List<String>,
    selected: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = pal.pink, fontWeight = FontWeight.Black)
            }
        },
        containerColor = pal.surface,
        title = {
            Text(title, fontWeight = FontWeight.Black, fontSize = 18.sp, color = pal.onSurface)
        },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(option) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            option,
                            modifier = Modifier.weight(1f),
                            fontSize = 15.sp,
                            color = pal.onSurface
                        )
                        if (option == selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = pal.pink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    )
}

// ---- Playback DSP ----

@Composable
private fun DspSection(pal: VoxPalette, playerVm: PlayerViewModel) {
    val skipSilence by AppSettings.skipSilence.state.collectAsState()
    val loudness by AppSettings.loudnessNormalization.state.collectAsState()
    val sponsorBlock by AppSettings.sponsorBlock.state.collectAsState()
    val speedPct by AppSettings.playbackSpeedPct.state.collectAsState()
    val pitch by AppSettings.pitchSemitones.state.collectAsState()
    val crossfadeSec by AppSettings.crossfadeSeconds.state.collectAsState()
    val dolbyAtmos by AppSettings.dolbyAtmos.state.collectAsState()
    val ytPremiumAudio by AppSettings.ytPremiumAudio.state.collectAsState()
    val automixOn by AppSettings.automixOn.state.collectAsState()
    val automixPerformance by AppSettings.automixPerformance.state.collectAsState()
    val animatedCoverArt by AppSettings.animatedCoverArt.state.collectAsState()
    val surroundOn = jukebox.music.player.JukeboxEqualizer.surroundStrength > 0f
    val reverbPresetLabel = listOf("Off", "Small room", "Medium room", "Large room", "Medium hall", "Large hall")[
        (jukebox.music.player.JukeboxEqualizer.reverbLevel * 5f).roundToInt().coerceIn(0, 5)
    ]

    fun apply() = playerVm.applyPlaybackEffects()

    SettingsHeader(title = "Playback DSP", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Skip silence",
            subtitle = "Jump over quiet passages inside a track",
            checked = skipSilence
        ) { AppSettings.skipSilence.set(it); apply() }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Loudness normalisation",
            subtitle = "Even out differences between tracks and sources",
            checked = loudness
        ) { AppSettings.loudnessNormalization.set(it); apply() }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SkipNext,
            title = "SponsorBlock",
            subtitle = "Skip sponsor reads and intros using the public SponsorBlock database",
            checked = sponsorBlock
        ) { AppSettings.sponsorBlock.set(it) }
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Immersive audio", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Dolby Atmos",
            subtitle = "Prefer the immersive spatial version when the source offers one (best effort)",
            checked = dolbyAtmos
        ) { AppSettings.dolbyAtmos.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "YouTube Premium audio",
            subtitle = "Prefer 256 kbps renditions on a Premium account (best effort, free accounts unaffected)",
            checked = ytPremiumAudio
        ) { AppSettings.ytPremiumAudio.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.AutoAwesome,
            title = "Automix [BETA]",
            subtitle = "Times transitions automatically from track length — overrides the crossfade slider",
            checked = automixOn
        ) { AppSettings.automixOn.set(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Automix performance",
            subtitle = "Sets how much of the fade window automix uses",
            value = listOf("Eco", "Balanced", "Performance")[automixPerformance.coerceIn(0, 2)],
            options = listOf("Eco", "Balanced", "Performance"),
            enabled = automixOn
        ) {
            AppSettings.automixPerformance.set(
                listOf("Eco", "Balanced", "Performance").indexOf(it).coerceIn(0, 2)
            )
        }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Image,
            title = "Animated cover art",
            subtitle = "Slow zoom pulse on the player artwork while playing",
            checked = animatedCoverArt
        ) { AppSettings.animatedCoverArt.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.SpatialAudio,
            title = "Spatial audio",
            subtitle = "Widens stereo tracks for a more immersive feel (equalizer virtualizer)",
            checked = surroundOn
        ) {
            jukebox.music.player.JukeboxEqualizer.applySurroundStrength(if (it) 0.6f else 0f)
            apply()
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Reverb",
            subtitle = "Place the music in a room, hall or ceiling",
            value = reverbPresetLabel,
            options = listOf("Off", "Small room", "Medium room", "Large room", "Medium hall", "Large hall")
        ) { label ->
            val levels = listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)
            val idx = listOf("Off", "Small room", "Medium room", "Large room", "Medium hall", "Large hall").indexOf(label)
            jukebox.music.player.JukeboxEqualizer.setReverb(levels[idx.coerceIn(0, 5)])
            apply()
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    SettingsHeader(title = "Speed & pitch", pal = pal)
    Spacer(modifier = Modifier.height(10.dp))
    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Playback speed",
            subtitle = "Changes tempo without changing pitch",
            value = "${speedPct}%",
            options = listOf("50", "75", "90", "100", "110", "125", "150", "175", "200")
        ) {
            AppSettings.playbackSpeedPct.set(it.toIntOrNull() ?: 100); apply()
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Pitch shift",
            subtitle = "Semitones, independent of speed",
            value = if (pitch > 0) "+$pitch" else "$pitch",
            options = (-12..12).map { it.toString() }
        ) {
            AppSettings.pitchSemitones.set(it.toIntOrNull() ?: 0); apply()
        }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Autorenew,
            title = "Crossfade length",
            subtitle = "Fade window applied when Crossfade is on",
            value = "${crossfadeSec}s",
            options = listOf("1", "2", "3", "4", "5", "6", "8", "10", "12", "15")
        ) { AppSettings.crossfadeSeconds.set(it.toIntOrNull() ?: 4) }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        "Current stream: ${playerVm.audioSourceLabel.ifBlank { "not resolved yet" }}",
        fontSize = 12.sp,
        color = pal.onSurface
    )
}

private fun qualityOf(label: String): AudioQualityOption =
    AudioQualityOption.entries.firstOrNull { it.label == label } ?: AudioQualityOption.AUTO

// ---- Audio extensions (Echo addon protocol: /manifest.json, /search, /stream) ----

@Composable
private fun ExtensionsSettingsGroup(pal: VoxPalette) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    SettingsGroup(pal = pal) {
        PlayerSwitchRow(
            title = "Prefer extension audio",
            subtitle = "Try your extension servers before YouTube Music (built-in 320/lossless catalogues still race after them)",
            checked = ExtensionSources.preferExtensions,
            pal = pal
        ) {
            ExtensionSources.applyPreferExtensions(it)
        }
        if (ExtensionSources.endpoints.isEmpty()) {
            GroupDivider()
            Box(modifier = Modifier.padding(12.dp)) {
                Text(
                    "No extensions yet. Add a server below — it needs the Echo addon endpoints (/search, /stream).",
                    fontSize = 11.sp,
                    color = pal.onSurface.copy(alpha = 0.7f)
                )
            }
        }
        ExtensionSources.endpoints.forEach { ep ->
            GroupDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(ep.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = pal.onSurface)
                    Text(
                        ep.url,
                        fontSize = 11.sp,
                        maxLines = 1,
                        color = pal.onSurface.copy(alpha = 0.65f)
                    )
                }
                Switch(
                    checked = ep.enabled,
                    onCheckedChange = { ExtensionSources.setEnabled(ep.id, it) }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Remove",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clickable { ExtensionSources.remove(ep.id) }.padding(6.dp)
                )
            }
        }
        GroupDivider()
        Box(modifier = Modifier.padding(12.dp)) {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    label = { Text("Server URL") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChunkyAction(
                    label = if (busy) "Adding..." else "Add extension",
                    color = pal.yellow,
                    onClick = {
                        if (url.isNotBlank() && !busy) {
                            busy = true
                            scope.launch {
                                ExtensionSources.add(name.trim(), url.trim())
                                busy = false
                                name = ""
                                url = ""
                                android.widget.Toast.makeText(
                                    context, "Extension saved", android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }
        }
    }
}

// ---- Audio & Downloads ----

@Composable
private fun AudioDownloadsSection(pal: VoxPalette) {
    val dataSaver by AppSettings.dataSaver.state.collectAsState()
    val wifiQuality by AppSettings.audioQualityWifi.state.collectAsState()
    val cellQuality by AppSettings.audioQualityCellular.state.collectAsState()
    val downloadQuality by AppSettings.downloadQuality.state.collectAsState()
    val audioSource by AppSettings.audioSource.state.collectAsState()
    val jioSaavnOn by AppSettings.jioSaavnEnabled.state.collectAsState()
    val monochromeOn by AppSettings.monochromeEnabled.state.collectAsState()
    val parallel by AppSettings.downloadLimit.state.collectAsState()
    val autoLiked by AppSettings.autoDownloadLiked.state.collectAsState()
    val autoFrequent by AppSettings.autoDownloadFrequent.state.collectAsState()
    val autoLimit by AppSettings.autoDownloadLimit.state.collectAsState()
    val qualityOptions = AudioQualityOption.entries.map { it.label }

    SettingsHeader(title = "Music quality", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Storage,
            title = "Data Saver Mode (Beta)",
            subtitle = "Disable lyrics, videos, preloading and background syncs; force the low-bitrate (Opus) rendition",
            checked = dataSaver
        ) { StreamQuality.setDataSaver(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Wi-Fi audio quality",
            subtitle = if (dataSaver) "Paused while Data Saver is on"
            else "Lossless addons / 320 kbps first, YouTube Music fallback · " + wifiQuality.detail,
            value = wifiQuality.label,
            options = qualityOptions,
            enabled = !dataSaver
        ) { StreamQuality.setWifi(qualityOf(it)) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.PhoneAndroid,
            title = "Cellular audio quality",
            subtitle = if (dataSaver) "Paused while Data Saver is on"
            else "Streaming ceiling on mobile data · " + cellQuality.detail,
            value = cellQuality.label,
            options = qualityOptions,
            enabled = !dataSaver
        ) { StreamQuality.setCellular(qualityOf(it)) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Audio source",
            subtitle = audioSource.description + " · unofficial, falls back automatically",
            value = audioSource.label,
            options = AudioSourceOption.entries.map { it.label }
        ) { label ->
            AudioSourceOption.entries.firstOrNull { it.label == label }?.let { AppSettings.audioSource.set(it) }
        }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "JioSaavn (320 kbps)",
            subtitle = "Race JioSaavn against YouTube Music — first answer plays. Off = YouTube Music only",
            checked = jioSaavnOn
        ) { AppSettings.jioSaavnEnabled.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Monochrome (FLAC)",
            subtitle = "Try Monochrome lossless FLAC before YouTube Music — falls back automatically when it has no session",
            checked = monochromeOn
        ) { AppSettings.monochromeEnabled.set(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Download quality",
            subtitle = "YouTube Music rendition for new downloads (AAC/default like Echo)",
            value = downloadQuality.label,
            options = qualityOptions
        ) { StreamQuality.setDownload(qualityOf(it)) }
    }

    Spacer(modifier = Modifier.height(16.dp))

    SettingsHeader(title = "Audio extensions", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    ExtensionsSettingsGroup(pal)

    Spacer(modifier = Modifier.height(16.dp))

    SettingsHeader(title = "Downloads", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    SettingsGroup(pal = pal) {
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Parallel downloads",
            subtitle = "How many songs download at once",
            value = parallel.toString(),
            options = listOf("1", "2", "3", "4")
        ) { AppSettings.downloadLimit.set(it.toIntOrNull() ?: 3) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Star,
            title = "Auto-download liked songs",
            subtitle = "Keep every song you heart",
            checked = autoLiked
        ) { AppSettings.autoDownloadLiked.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.History,
            title = "Auto-download frequent songs",
            subtitle = "Keep a song after its third play",
            checked = autoFrequent
        ) { AppSettings.autoDownloadFrequent.set(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Storage,
            title = "Auto-download limit",
            subtitle = "Stop automatic saves past this many",
            value = autoLimit.toString(),
            options = listOf("10", "25", "50", "100")
        ) { AppSettings.autoDownloadLimit.set(it.toIntOrNull() ?: 25) }
    }
}

// ---- Queue & Playback ----

@Composable
private fun QueuePlaybackSection(pal: VoxPalette, playerVm: PlayerViewModel) {
    val persistentQueue by AppSettings.persistentQueue.state.collectAsState()
    val autoLoadMore by AppSettings.autoLoadMore.state.collectAsState()
    val echoBrain by AppSettings.echoBrain.state.collectAsState()
    val rememberModes by AppSettings.rememberShuffleRepeat.state.collectAsState()
    val persistentShuffle by AppSettings.persistentShuffle.state.collectAsState()
    val shuffleFirst by AppSettings.shuffleFirst.state.collectAsState()
    val preventDuplicates by AppSettings.preventDuplicates.state.collectAsState()

    SettingsHeader(title = "Queue", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    SettingsGroup(pal = pal) {
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Restore last queue",
            subtitle = "Reopen with what was playing",
            checked = persistentQueue
        ) { AppSettings.persistentQueue.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Autorenew,
            title = "Auto load more songs",
            subtitle = "Extend a radio queue before it runs out",
            checked = autoLoadMore
        ) { AppSettings.autoLoadMore.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Juke Brain",
            subtitle = "Also seed radio from your most-played recent songs",
            checked = echoBrain
        ) { AppSettings.echoBrain.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.History,
            title = "Remember shuffle and repeat",
            subtitle = "Carry both modes across app launches",
            checked = rememberModes
        ) { AppSettings.rememberShuffleRepeat.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Autorenew,
            title = "Persistent shuffle",
            subtitle = "Keep shuffle on when you switch lists",
            checked = persistentShuffle
        ) { AppSettings.persistentShuffle.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.QueueMusic,
            title = "Shuffle albums first",
            subtitle = "Start every album or playlist shuffled",
            checked = shuffleFirst
        ) { AppSettings.shuffleFirst.set(it) }
        GroupDivider()
        SwitchRow(
            pal = pal,
            icon = Icons.Filled.Block,
            title = "Prevent duplicate tracks",
            subtitle = "Ignore a song already in the queue",
            checked = preventDuplicates
        ) { AppSettings.preventDuplicates.set(it) }
    }
}


// ---- Custom icon editor ----

@Composable
private fun CustomIconEditorDialog(pal: VoxPalette, onDismiss: () -> Unit) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    val supported = remember(context) { CustomIconShortcut.isSupported(context) }
    val density = context.resources.displayMetrics.density

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) { CustomIconShortcut.decode(context, uri) }
                if (loaded != null) {
                    bitmap = loaded
                    zoom = 1f
                    panX = 0f
                    panY = 0f
                } else {
                    Toast.makeText(context, "Could not open that image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    ChunkyWindow(title = "Custom app icon", onDismissRequest = onDismiss, scrollContent = true) {
        if (!supported) {
            Text(
                "This launcher does not support pinned shortcuts, so a custom icon cannot be placed on the home screen.",
                fontSize = 13.sp,
                color = pal.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChunkyAction(label = "Close", color = pal.yellow, onClick = onDismiss)
            return@ChunkyWindow
        }
        val bmp = bitmap
        if (bmp == null) {
            Text(
                "Pick a picture, frame it, then pin it as a Jukebox shortcut on your home screen. " +
                    "Because Android only allows launcher icons from the app itself, the custom icon is pinned as a shortcut.",
                fontSize = 13.sp,
                color = pal.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))
            ChunkyAction(
                label = "Choose image",
                color = pal.yellow,
                onClick = { picker.launch("image/*") }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(label = "Cancel", color = pal.bg, onClick = onDismiss)
        } else {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(176.dp)
                        .clip(RoundedCornerShape(38.dp))
                        .background(pal.bg)
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(38.dp))
                        .clipToBounds(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Custom icon preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoom,
                                scaleY = zoom,
                                translationX = panX * 176f * density,
                                translationY = panY * 176f * density
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text("Zoom ${"%.1f".format(zoom)}x", fontSize = 12.sp, color = pal.onSurface)
            Slider(
                value = zoom,
                onValueChange = { zoom = it },
                valueRange = 1f..5f
            )
            Text("Horizontal pan", fontSize = 12.sp, color = pal.onSurface)
            Slider(
                value = panX,
                onValueChange = { panX = it },
                valueRange = -1f..1f
            )
            Text("Vertical pan", fontSize = 12.sp, color = pal.onSurface)
            Slider(
                value = panY,
                onValueChange = { panY = it },
                valueRange = -1f..1f
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Pin to home screen",
                color = pal.yellow,
                onClick = {
                    val rendered = CustomIconShortcut.render(bmp, zoom, panX, panY)
                    val result = CustomIconShortcut.pin(context, rendered, "Jukebox")
                    val msg = when (result) {
                        CustomIconShortcut.PinResult.REQUESTED -> "Confirm the shortcut pin prompt on your home screen"
                        CustomIconShortcut.PinResult.UPDATED -> "Home-screen shortcut icon updated"
                        CustomIconShortcut.PinResult.FAILED -> "Could not pin the shortcut"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    onDismiss()
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Change image",
                color = pal.bg,
                onClick = { picker.launch("image/*") }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(label = "Cancel", color = pal.bg, onClick = onDismiss)
        }
    }
}

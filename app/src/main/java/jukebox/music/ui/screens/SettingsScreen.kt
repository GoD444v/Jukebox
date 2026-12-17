package jukebox.music.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import jukebox.music.data.jukeboxNavDataStore
import kotlinx.coroutines.flow.first
import androidx.lifecycle.viewmodel.compose.viewModel
import jukebox.music.data.BackupManager
import jukebox.music.data.BlockedSongs
import jukebox.music.data.HiddenLocalSongs
import coil3.compose.AsyncImage
import jukebox.music.data.AppSettings
import jukebox.music.data.AudioQualityOption
import jukebox.music.data.GenreItem
import jukebox.music.data.HomePrefs
import jukebox.music.data.MiniPlayerStyle
import jukebox.music.data.CassetteColor
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerBackgroundStyle
import jukebox.music.data.PlayerButtonStyle
import jukebox.music.data.PlayerLayoutStyle
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.data.VinylSpeed
import jukebox.music.data.SearchRepository
import jukebox.music.data.StreamQuality
import jukebox.music.data.auth.AccountLibrary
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
import jukebox.music.ui.components.MiniPlayerStylePreview
import jukebox.music.ui.components.PlayerBackdrop
import jukebox.music.ui.components.rememberNothingTokens
import jukebox.music.ui.components.playerButtonColors
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.ui.theme.OnboardingStore
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.ui.theme.VoxCustom
import jukebox.music.ui.theme.VoxPalette
import jukebox.music.ui.theme.VoxPalettes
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
    playerVm: PlayerViewModel = viewModel()
) {
    val picked = ThemeStore.paletteId
    val pal = paletteById(picked)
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

    // The page is taller than the viewport (CLEAR CACHE sat below the fold, so the tap
    // never landed and its window never opened), hence the verticalScroll — but it now
    // lives INSIDE AnimatedContent, one per page. When the hub and every sub-screen
    // shared a single ScrollState, opening a section started already scrolled to
    // wherever the hub was (its top cut off), and Back returned to that same offset.
    // rememberSaveable keyed by section gives each page its own position: sub-screens
    // open at the top, and the hub is restored exactly where it was left.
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
          val scrollState = rememberSaveable(
              section ?: "settings_hub",
              saver = ScrollState.Saver
          ) { ScrollState(0) }
          Column(
              modifier = Modifier
                  .fillMaxSize()
                  .verticalScroll(scrollState)
                  .padding(16.dp)
          ) {
            val popBack: () -> Unit = { forward = false; stack = stack.dropLast(1) }
            if (section == null) {
                Column {
                    SettingsHub(
                        pal = pal,
                        auth = auth,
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
                        "appearance" -> AppearanceSection(pal) { forward = true; stack = stack + it }
                        "player_style" -> PlayerStyleSection(pal)
                        "account" -> if (auth != null) AccountSection(pal, auth, onSignIn)
                        "navigation" -> NavigationSection(pal, onCustomizeTabs)
                        "playback_home" -> PlaybackHomeSection(pal, playerVm, homeVm, playlistsVm)
                        "queue_playback" -> QueuePlaybackSection(pal)
                        "storage" -> StorageDownloadsSection(pal)
                        "audio_downloads" -> AudioDownloadsSection(pal)
                        "backup" -> BackupUpdateSection(pal, playlistsVm, homeVm)
                        "library" -> LibrarySection(pal, playlistsVm)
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
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current

    // Title banner — uses palette bg for shadow, pink for highlight
    Box {
        Box(
            modifier = Modifier
                .offset(x = 5.dp, y = 5.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.outline)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text("Settings", color = pal.onBg)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(pal.pink)
                .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text("Settings", fontWeight = FontWeight.Black, fontSize = 16.sp, color = pal.onBg)
        }
    }

    // Search sits directly under the banner and replaces EVERY group while it has a
    // query, which is the one thing a 3,400-line settings page needs: a way in that is
    // not "remember which of seven categories holds the switch".
    var query by remember { mutableStateOf("") }
    Spacer(modifier = Modifier.height(14.dp))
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
            cursorColor = pal.onSurface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .background(pal.surface, RoundedCornerShape(12.dp))
    )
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
            subtitle = "Theme, player, lyrics, app icon",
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
            subtitle = "Autoplay, crossfade, player & Home",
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Box(
                modifier = Modifier
                    .offset(x = 3.dp, y = 3.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.yellow)
                    .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = pal.onSurface,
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
    "player_style" -> "Player style"
    "account" -> "Your account"
    "navigation" -> "Navigation"
    "playback_home" -> "Playback"
    "storage" -> "Storage & Downloads"
    "audio_downloads" -> "Audio & Downloads"
    "queue_playback" -> "Queue"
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
    SettingDestination("Theme & colours", "Palette, dark mode, AMOLED", "appearance", Icons.Filled.Palette, "theme palette colour color dark amoled custom background"),
    SettingDestination("Player style", "Layout, background, slider, buttons, mini player", "player_style", Icons.Filled.PlayArrow, "player background slider buttons mini apple liquid glass layout vinyl cassette card big art minimal drift gradient backdrop tonearm"),
    SettingDestination("App icon", "Change the launcher icon", "appearance", Icons.Filled.Star, "icon launcher logo"),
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
    SettingDestination("Data saver", "Low quality everywhere", "audio_downloads", Icons.Filled.Storage, "data saver mobile limit"),
    SettingDestination("Audio quality", "Wi-Fi and cellular ceiling", "audio_downloads", Icons.Filled.Waves, "quality bitrate wifi cellular high low"),
    SettingDestination("Download quality", "Applies to new downloads", "audio_downloads", Icons.Filled.Equalizer, "download quality bitrate"),
    SettingDestination("Parallel downloads", "How many songs at once", "audio_downloads", Icons.Filled.QueueMusic, "parallel downloads simultaneous limit"),
    SettingDestination("Auto-download liked songs", "Save your likes offline", "audio_downloads", Icons.Filled.Download, "auto download liked favourites offline"),
    SettingDestination("Auto-download frequent songs", "Save what you replay", "audio_downloads", Icons.Filled.Download, "auto download frequent played offline"),
    SettingDestination("Preload lyrics", "Fetch lyrics before you open them", "audio_downloads", Icons.Filled.Lyrics, "preload lyrics offline cache"),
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
    return settingDestinations.filter { destination ->
        val haystack = (destination.title + " " + destination.subtitle + " " +
            destination.keywords).lowercase()
        words.all { haystack.contains(it) }
    }.distinctBy { it.title }
}

/** Connected card block with the standard offset shadow — hub rows sit inside it. */
@Composable
private fun SettingsGroup(pal: VoxPalette, content: @Composable ColumnScope.() -> Unit) {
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
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp)),
            content = content
        )
    }
}

/** 3dp black divider between connected rows inside a hub group. */
@Composable
private fun GroupDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(BorderBlack)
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
private fun LibrarySection(pal: VoxPalette, playlistsVm: PlaylistsViewModel?) {
    val playlists = playlistsVm?.playlists?.collectAsState()?.value.orEmpty()
    val hiddenPlaylists = playlists.filter { !it.playlist.isSystem && it.playlist.isHidden }
    val hiddenSongs = HiddenLocalSongs.songs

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
            Box(
                modifier = Modifier
                    .offset(x = 2.dp, y = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.bg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(action, color = pal.onSurface, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.yellow)
                    .border(2.dp, BorderBlack, RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    action,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = pal.onSurface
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
                    .border(2.dp, BorderBlack, CircleShape)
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
private fun AppearanceSection(pal: VoxPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val picked = ThemeStore.paletteId
    var editorOpen by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(ThemeStore.custom) }

    SettingsHeader(title = "Appearance", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // Palette group — M3 connected list (Grit: leading shape on top, end shape on
    // the bottom, one 3dp divider) and compact, instead of the old full-height card.
    Box {
        // matchParentSize → shadow always matches the real card.
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            val groupShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .background(pal.surface)
                    .border(3.dp, BorderBlack, groupShape)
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
                        .height(3.dp)
                        .background(BorderBlack)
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

    // Player style is its own sub-screen now (Echo's Appearance -> Player
    // page): live preview on top, picker windows for background, buttons,
    // slider and mini player. The row answers "what is it set to?" at a glance.
    SettingsGroup(pal = pal) {
        HubRow(
            pal = pal,
            icon = Icons.Filled.PlayArrow,
            title = "Player style",
            subtitle = "${PlayerAppearancePrefs.backgroundStyle.label} · " +
                "${PlayerAppearancePrefs.buttonStyle.label} · " +
                "${PlayerAppearancePrefs.sliderStyle.label} · " +
                "Mini ${PlayerAppearancePrefs.miniPlayerStyle.label}",
            onClick = { onOpen("player_style") }
        )
    }

    Spacer(modifier = Modifier.height(22.dp))

    // Lyrics used to be one popup window on this page; they are two sub-screens now.
    SettingsGroup(pal = pal) {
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
    }

    Spacer(modifier = Modifier.height(16.dp))

    // App icon switcher — the launcher icon is one of three activity-aliases in
    // AndroidManifest.xml, so enabling an alias literally swaps the home-screen
    // icon. Alias 1 (Icon 1) is the default; the picker lives in a window so
    // the three thumbnails do not bloat this list.
    var icon by remember { mutableStateOf(currentIcon(context)) }
    var showIconPicker by remember { mutableStateOf(false) }
    val iconShape = RoundedCornerShape(16.dp)
    Box {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(iconShape)
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(iconShape)
                .background(pal.surface)
                .border(3.dp, BorderBlack, iconShape)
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
                        "Selected: Icon $icon",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                // Chunky chevron — same idiom as the player's controls, and it
                // is the only hint that the whole row is tappable.
                Box {
                    Box(
                        modifier = Modifier
                            .offset(x = 3.dp, y = 3.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pal.yellow)
                            .border(3.dp, BorderBlack, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = pal.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(BorderBlack)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        resetAppIcon(context)
                        icon = 1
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
                        "Back to Icon 1 — fixes Run failing after picking another icon",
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
                R.drawable.ic_icon3_art
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                iconImages.forEachIndexed { i, res ->
                    val active = icon == i + 1
                    Box(contentAlignment = Alignment.Center) {
                        // Extrusion behind the tile, active tile lifted off it.
                        Box(
                            modifier = Modifier
                                .offset(x = 3.dp, y = 3.dp)
                                .size(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.outline)
                        )
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(pal.bg)
                                .border(
                                    if (active) 4.dp else 3.dp,
                                    if (active) pal.pink else BorderBlack,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    setAppIcon(context, i + 1)
                                    icon = i + 1
                                }
                        ) {
                            Image(
                                painter = painterResource(res),
                                contentDescription = "Icon ${i + 1}",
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
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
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
}

/**
 * The Player sub-screen (Echo's Appearance -> Player page): a live preview on
 * top, the player toggles, then one row per style surface. Tapping a row opens
 * a picker window with a preview card for every option, and selecting applies
 * immediately so the preview behind the window updates. The layout stays
 * recognisably Jukebox: chunky borders, offset shadows, palette plates.
 */
@Composable
private fun PlayerStyleSection(pal: VoxPalette) {
    val context = LocalContext.current
    val appleInspired = PlayerAppearancePrefs.appleMusicInspired
    val background = PlayerAppearancePrefs.backgroundStyle
    val miniStyle = PlayerAppearancePrefs.miniPlayerStyle
    val playerLayout = PlayerAppearancePrefs.playerLayout
    // Which picker window is open: "background", "buttons", "slider", "mini",
    // "layout", "vinylSpeed" or "cassetteColor".
    var picker by remember { mutableStateOf<String?>(null) }

    SettingsHeader(title = "Player", pal = pal)
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "The live preview follows the selected background and button colours.",
        fontSize = 11.sp,
        color = pal.onSurface
    )
    Spacer(modifier = Modifier.height(10.dp))
    PlayerBackgroundPreview(pal)
    Spacer(modifier = Modifier.height(14.dp))

    SettingsGroup(pal = pal) {
        PlayerSwitchRow(
            title = "Apple Music Inspired",
            subtitle = "Left-aligned title plate, artwork wash and compact controls",
            checked = appleInspired,
            pal = pal
        ) { enabled ->
            PlayerAppearancePrefs.setAppleMusicInspired(context, enabled)
            if (enabled) {
                PlayerAppearancePrefs.setBackgroundStyle(
                    context,
                    PlayerBackgroundStyle.APPLE_MUSIC
                )
            }
        }
        GroupDivider()
        PlayerSwitchRow(
            title = "Nothing style",
            subtitle = "Monochrome hardware paint + dotted seekbar · black in dark mode, white in light · works with Apple Music Inspired",
            checked = PlayerAppearancePrefs.nothingStyle,
            pal = pal
        ) {
            PlayerAppearancePrefs.setNothingStyle(context, it)
        }
        GroupDivider()
        if (appleInspired) {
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
            icon = Icons.Filled.MusicNote,
            title = "Player layout",
            subtitle = "Kate layouts: Big Art, Minimal, Vinyl, Cassette, Card",
            value = playerLayout.label
        ) { picker = "layout" }
        GroupDivider()
        if (playerLayout == PlayerLayoutStyle.VINYL) {
            PlayerPickerRow(
                pal = pal,
                icon = Icons.Filled.PlayArrow,
                title = "Vinyl spin speed",
                subtitle = "How fast the record turns while playing",
                value = PlayerAppearancePrefs.vinylSpeed.label
            ) { picker = "vinylSpeed" }
            GroupDivider()
            PlayerSwitchRow(
                title = "Vinyl tonearm",
                subtitle = "Arm swings onto the record while playing",
                checked = PlayerAppearancePrefs.vinylTonearm,
                pal = pal
            ) {
                PlayerAppearancePrefs.setVinylTonearm(context, it)
            }
            GroupDivider()
        }
        if (playerLayout == PlayerLayoutStyle.CASSETTE) {
            PlayerPickerRow(
                pal = pal,
                icon = Icons.Filled.Brush,
                title = "Cassette color",
                subtitle = "Shell colour of the tape",
                value = PlayerAppearancePrefs.cassetteColor.label
            ) { picker = "cassetteColor" }
            GroupDivider()
        }
        PlayerPickerRow(
            pal = pal,
            icon = Icons.Filled.Brush,
            title = "Player background style",
            subtitle = "Backdrop paint behind the artwork",
            value = background.label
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
            subtitle = "Bar, Wavy, Squiggly or Slim seek track",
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
            MiniPlayerStylePreview(miniStyle)
        }
        GroupDivider()
        PlayerPickerRow(
            pal = pal,
            icon = Icons.Filled.MusicNote,
            title = "Mini-player background",
            subtitle = "Default follows the theme surface",
            value = miniStyle.label
        ) { picker = "mini" }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        "Motion follows the system animation setting. Turning animations off stops the glow, mesh and glass drift while keeping the static look.",
        fontSize = 11.sp,
        color = pal.onSurface
    )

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
        "layout" -> PlayerStyleDialog("Player layout", { picker = null }) {
            PlayerLayoutStyle.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = playerLayout == option,
                    pal = pal,
                    onClick = {
                        PlayerAppearancePrefs.setPlayerLayout(context, option)
                        picker = null
                    }
                ) {
                    LayoutStylePreview(option, pal)
                }
            }
        }
        "vinylSpeed" -> PlayerStyleDialog("Vinyl spin speed", { picker = null }) {
            VinylSpeed.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = PlayerAppearancePrefs.vinylSpeed == option,
                    pal = pal,
                    onClick = {
                        PlayerAppearancePrefs.setVinylSpeed(context, option)
                        picker = null
                    }
                ) {
                    Text(
                        "${option.degreesPerSecond.toInt()}° per second",
                        fontSize = 13.sp,
                        color = pal.onSurface
                    )
                }
            }
        }
        "cassetteColor" -> PlayerStyleDialog("Cassette color", { picker = null }) {
            CassetteColor.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = PlayerAppearancePrefs.cassetteColor == option,
                    pal = pal,
                    onClick = {
                        PlayerAppearancePrefs.setCassetteColor(context, option)
                        picker = null
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when (option) {
                                    CassetteColor.WHITE -> androidx.compose.ui.graphics.Color(0xFFECECEE)
                                    CassetteColor.CLEAR -> pal.onSurface.copy(alpha = 0.18f)
                                    CassetteColor.BLACK -> androidx.compose.ui.graphics.Color(0xFF1F1F22)
                                }
                            )
                            .border(2.dp, BorderBlack, RoundedCornerShape(8.dp))
                    )
                }
            }
        }
        "mini" -> PlayerStyleDialog("Mini-player background", { picker = null }) {
            MiniPlayerStyle.entries.forEach { option ->
                StyleOptionCard(
                    label = option.label,
                    selected = miniStyle == option,
                    pal = pal,
                    onClick = {
                        PlayerAppearancePrefs.setMiniPlayerStyle(context, option)
                        picker = null
                    }
                ) {
                    MiniPlayerStylePreview(option)
                }
            }
        }
    }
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
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pal.surface)
            .border(
                if (selected) 3.dp else 2.dp,
                if (selected) MaterialTheme.colorScheme.primary else BorderBlack,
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
            PlayerBackgroundStyle.LIQUID_GLASS -> Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(
                            pal.cyan.copy(alpha = 0.55f),
                            pal.pink.copy(alpha = 0.45f),
                            pal.surface
                        )
                    )
                )
            )
            PlayerBackgroundStyle.DRIFT -> Box(Modifier.fillMaxSize().background(pal.bg)) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 10.dp, y = (-18).dp)
                        .size(64.dp)
                        .background(
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                listOf(pal.pink.copy(alpha = 0.55f), androidx.compose.ui.graphics.Color.Transparent)
                            ),
                            androidx.compose.foundation.shape.CircleShape
                        )
                )
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = (-8).dp, y = 14.dp)
                        .size(56.dp)
                        .background(
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                listOf(pal.cyan.copy(alpha = 0.5f), androidx.compose.ui.graphics.Color.Transparent)
                            ),
                            androidx.compose.foundation.shape.CircleShape
                        )
                )
            }
            PlayerBackgroundStyle.GRADIENT -> Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(
                            pal.pink.copy(alpha = 0.75f),
                            pal.cyan.copy(alpha = 0.55f),
                            pal.surface
                        )
                    )
                )
            )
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

/** A pocket schematic of each Kate player layout, drawn with plain boxes. */
@Composable
private fun LayoutStylePreview(style: PlayerLayoutStyle, pal: VoxPalette) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(shape)
            .background(pal.bg)
            .border(2.dp, BorderBlack, shape),
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            PlayerLayoutStyle.CLASSIC -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                        .background(pal.pink).border(2.dp, BorderBlack, RoundedCornerShape(8.dp))
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(90.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(pal.yellow))
                    Box(Modifier.width(64.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(pal.onSurface.copy(alpha = 0.5f)))
                    Box(Modifier.width(110.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(pal.cyan))
                }
            }
            PlayerLayoutStyle.BIG_ART -> Box(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(pal.pink, pal.cyan))
                    )
                    .border(2.dp, BorderBlack, RoundedCornerShape(8.dp))
            )
            PlayerLayoutStyle.MINIMAL -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier.size(28.dp)
                        .background(pal.pink, androidx.compose.foundation.shape.CircleShape)
                        .border(2.dp, BorderBlack, androidx.compose.foundation.shape.CircleShape)
                )
                Box(Modifier.width(80.dp).height(7.dp).clip(RoundedCornerShape(4.dp)).background(pal.onSurface.copy(alpha = 0.7f)))
                Box(Modifier.width(120.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(pal.cyan))
            }
            PlayerLayoutStyle.VINYL -> Box(
                Modifier.size(58.dp)
                    .background(androidx.compose.ui.graphics.Color(0xFF121214), androidx.compose.foundation.shape.CircleShape)
                    .border(2.dp, BorderBlack, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(22.dp)
                        .background(pal.pink, androidx.compose.foundation.shape.CircleShape)
                        .border(2.dp, BorderBlack, androidx.compose.foundation.shape.CircleShape)
                )
            }
            PlayerLayoutStyle.CASSETTE -> Box(
                Modifier.width(150.dp).height(42.dp).clip(RoundedCornerShape(8.dp))
                    .background(androidx.compose.ui.graphics.Color(0xFF1F1F22))
                    .border(2.dp, BorderBlack, RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp))
                        .background(androidx.compose.ui.graphics.Color(0xFFF3EAD7))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(12.dp).background(androidx.compose.ui.graphics.Color(0xFF2A2A2E), androidx.compose.foundation.shape.CircleShape))
                        Box(Modifier.size(12.dp).background(androidx.compose.ui.graphics.Color(0xFF2A2A2E), androidx.compose.foundation.shape.CircleShape))
                    }
                }
            }
            PlayerLayoutStyle.CARD -> Box(
                Modifier.width(110.dp).height(62.dp).clip(RoundedCornerShape(10.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(pal.pink, pal.cyan))
                    )
                    .border(2.dp, BorderBlack, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.width(58.dp).height(10.dp).background(pal.surface, RoundedCornerShape(50.dp)))
                    Box(Modifier.width(42.dp).height(8.dp).background(pal.surface, RoundedCornerShape(50.dp)))
                }
            }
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
            PlayerSliderStyle.DEFAULT, PlayerSliderStyle.SLIM -> {
                val trackH = if (style == PlayerSliderStyle.SLIM) 3.dp.toPx() else 6.dp.toPx()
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
    val style = PlayerAppearancePrefs.backgroundStyle
    val (fill, ink) = playerButtonColors()
    val shape = RoundedCornerShape(16.dp)
    val onBg = MaterialTheme.colorScheme.onBackground

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(174.dp)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outline)
        )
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
                    .border(3.dp, BorderBlack, shape)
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
    SettingsHeader(title = "Your account", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    val ytSignedIn by auth.isLoggedIn.collectAsState(initial = false)
    val ytAccount by auth.currentAccount.collectAsState(initial = null)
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
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                            .border(3.dp, BorderBlack, CircleShape)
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
}

/** Navigation: the Customize Tabs button, which opens the tab customizer overlay. */
@Composable
private fun NavigationSection(pal: VoxPalette, onCustomizeTabs: () -> Unit) {
    // Customize Navigation Tabs button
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
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                    .height(3.dp)
                    .background(BorderBlack)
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
                        .background(pal.yellow)
                        .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                        .clickable { onCustomizeTabs() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("CUSTOMIZE TABS", fontWeight = FontWeight.Black, fontSize = 14.sp, color = pal.onSurface)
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
    SettingsHeader(title = "Storage & Downloads", pal = pal)

    Spacer(modifier = Modifier.height(10.dp))

    // Storage & Cache — shows current cache size and a chunky clear button.
    // Clearing asks first (mini warning window) and runs off the main thread.
    var cacheSize by remember { mutableStateOf(calculateCacheSize()) }
    var cacheCleared by remember { mutableStateOf(false) }
    var showClearWarn by remember { mutableStateOf(false) }
    val cacheScope = rememberCoroutineScope()
    val cacheShape = RoundedCornerShape(16.dp)
    Box {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(cacheShape)
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cacheShape)
                .background(pal.surface)
                .border(3.dp, BorderBlack, cacheShape)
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
                    .height(3.dp)
                    .background(BorderBlack)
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
                        .background(pal.yellow)
                        .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                        .clickable { showClearWarn = true },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = pal.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("CLEAR CACHE", fontWeight = FontWeight.Black, fontSize = 14.sp, color = pal.onSurface)
                    }
                }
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
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
        ChunkyWindow(
            title = "Clear cache?",
            onDismissRequest = { showClearWarn = false }
        ) {
            Text(
                "Cached songs will re-download on next play. Playback and playlists are unaffected.",
                fontSize = 13.sp,
                color = pal.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChunkyAction(
                label = "Clear",
                color = pal.pink,
                onClick = {
                    showClearWarn = false
                    cacheScope.launch(Dispatchers.IO) {
                        JukeboxApplication.clearCache()
                        cacheSize = 0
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
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                    .height(3.dp)
                    .background(BorderBlack)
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
                    .height(3.dp)
                    .background(BorderBlack)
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
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                        .height(3.dp)
                        .background(BorderBlack)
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

    Spacer(modifier = Modifier.height(16.dp))

    // Echo-style horizontal scroll layout for Home sections.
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
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                    "Horizontal scroll layout",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = pal.onSurface
                )
                Text(
                    "Horizontal feed layout",
                    fontSize = 11.sp,
                    color = pal.onSurface
                )
            }
            Switch(
                checked = HomePrefs.horizontalScrollLayout,
                onCheckedChange = { enabled ->
                    HomePrefs.setHorizontalScrollLayout(context, enabled)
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

    Spacer(modifier = Modifier.height(16.dp))

    // Equalizer button in the now-playing sheet header.
    val eqCtx = LocalContext.current
    Box {
        Box(
            modifier = Modifier.matchParentSize().offset(x = 4.dp, y = 4.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Equalizer, contentDescription = null, tint = pal.onSurface, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Equalizer", fontWeight = FontWeight.Black, fontSize = 15.sp, color = pal.onSurface)
                Text("Show Equalizer button in player", fontSize = 11.sp, color = pal.onSurface)
            }
            Switch(
                checked = HomePrefs.equalizerEnabled,
                onCheckedChange = { enabled -> HomePrefs.setEqualizerEnabled(eqCtx, enabled) },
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
            for (bp in backup.playlists) {
                playlistsVm.createWithSongs(
                    bp.name,
                    bp.songs.map {
                        SearchResult(it.videoId, it.title, it.artist, it.thumb, addedAt = it.addedAt)
                    }
                )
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
            HomePrefs.restore(
                context, s.homeShow,
                s.homeVisibility.split(",").mapNotNull { entry ->
                    val (id, v) = entry.split("=").takeIf { it.size == 2 }
                        ?: return@mapNotNull null
                    id.toLongOrNull()?.let { it to (v == "1") }
                }.toMap()
            )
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
                playerLayout = s.playerLayout,
                vinylSpeed = s.vinylSpeed,
                vinylTonearm = s.vinylTonearm,
                cassetteColor = s.cassetteColor
            )
            jukebox.music.data.models.LyricsStyleStore.setPageStyle(
                context,
                runCatching {
                    jukebox.music.data.models.LyricsPageStyle.valueOf(s.lyricsPageStyle)
                }.getOrDefault(jukebox.music.data.models.LyricsPageStyle.MODERN)
            )
            jukebox.music.data.models.LyricsStyleStore.setAutoHide(context, s.lyricsAutoHide)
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
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.outline)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(pal.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
                                        homeVisibility = HomePrefs.visibilityOverrides.entries
                                            .joinToString(",") { (k, v) -> "$k=${if (v) 1 else 0}" },
                                        wifiOnly = DownloadPrefs.wifiOnly.value,
                                        playerBackground = PlayerAppearancePrefs.backgroundStyle.name,
                                        playerButtons = PlayerAppearancePrefs.buttonStyle.name,
                                        playerSlider = PlayerAppearancePrefs.sliderStyle.name,
                                        miniPlayerStyle = PlayerAppearancePrefs.miniPlayerStyle.name,
                                        hideVolumeSlider = PlayerAppearancePrefs.hideVolumeSlider,
                                        appleMusicInspired = PlayerAppearancePrefs.appleMusicInspired,
                                        swipeToChangeSong = PlayerAppearancePrefs.swipeToChangeSong,
                                        playerNothingStyle = PlayerAppearancePrefs.nothingStyle,
                                        playerLayout = PlayerAppearancePrefs.playerLayout.name,
                                        vinylSpeed = PlayerAppearancePrefs.vinylSpeed.name,
                                        vinylTonearm = PlayerAppearancePrefs.vinylTonearm,
                                        cassetteColor = PlayerAppearancePrefs.cassetteColor.name,
                                        lyricsPageStyle = jukebox.music.data.models.LyricsStyleStore
                                            .getPageStyle(context).name,
                                        lyricsAutoHide = jukebox.music.data.models.LyricsStyleStore
                                            .getAutoHide(context)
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
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(3.dp, BorderBlack, RoundedCornerShape(16.dp))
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
// The three launcher icons are activity-aliases declared in AndroidManifest.xml.
// Alias 1 is enabled there, so "Icon 1" is the default out of the box.
private val appIconAliases = listOf(
    "jukebox.music.LauncherIcon1",
    "jukebox.music.LauncherIcon2",
    "jukebox.music.LauncherIcon3"
)

// 1-based. PackageManager remembers the choice, so no extra preference file.
private fun currentIcon(context: Context): Int {
    val pm = context.packageManager
    appIconAliases.forEachIndexed { i, name ->
        when (pm.getComponentEnabledSetting(ComponentName(context, name))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> return i + 1
            // DEFAULT only returns here for alias 1, which the manifest enables.
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> if (i == 0) return 1
        }
    }
    return 1
}

/** Escape hatch: re-enables alias 1, which is what Android Studio's Run button targets. */
private fun resetAppIcon(context: Context) = setAppIcon(context, 1)

// Enable the picked alias FIRST, so the launcher never sees a moment with zero icons.
private fun setAppIcon(context: Context, chosen: Int) {
    val pm = context.packageManager
    pm.setComponentEnabledSetting(
        ComponentName(context, appIconAliases[chosen - 1]),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP
    )
    appIconAliases.forEachIndexed { i, name ->
        // Every non-picked alias is disabled, so exactly one icon shows on the home screen.
        // That includes alias 0 — and Android Studio launches the FIRST main/launcher entry
        // BY NAME from the merged manifest, ignoring device state, so picking 2 or 3 breaks
        // the Run button until "Reset launcher icon" is tapped. See resetAppIcon below.
        if (i != chosen - 1) pm.setComponentEnabledSetting(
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
        Canvas(modifier = Modifier.matchParentSize()) {
            val slices = listOf(
                palette.pink, palette.bg, palette.yellow,
                palette.surface, palette.cyan, palette.nav
            )
            val sweep = 360f / slices.size
            slices.forEachIndexed { i, colour ->
                drawArc(
                    color = colour,
                    startAngle = i * sweep,
                    sweepAngle = sweep,
                    useCenter = true
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.pink.copy(alpha = 0.55f))
            )
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = palette.name,
                tint = tickColor,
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

private fun qualityOf(label: String): AudioQualityOption =
    AudioQualityOption.entries.firstOrNull { it.label == label } ?: AudioQualityOption.AUTO

// ---- Audio & Downloads ----

@Composable
private fun AudioDownloadsSection(pal: VoxPalette) {
    val dataSaver by AppSettings.dataSaver.state.collectAsState()
    val wifiQuality by AppSettings.audioQualityWifi.state.collectAsState()
    val cellQuality by AppSettings.audioQualityCellular.state.collectAsState()
    val downloadQuality by AppSettings.downloadQuality.state.collectAsState()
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
            title = "Data saver",
            subtitle = if (dataSaver) "Low quality on every network"
            else "High quality everywhere; uses more data",
            checked = dataSaver
        ) { StreamQuality.setDataSaver(it) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Waves,
            title = "Wi-Fi audio quality",
            subtitle = if (dataSaver) "Paused while Data saver is on"
            else "Streaming ceiling on Wi-Fi",
            value = wifiQuality.label,
            options = qualityOptions,
            enabled = !dataSaver
        ) { StreamQuality.setWifi(qualityOf(it)) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.PhoneAndroid,
            title = "Cellular audio quality",
            subtitle = if (dataSaver) "Paused while Data saver is on"
            else "Streaming ceiling on mobile data",
            value = cellQuality.label,
            options = qualityOptions,
            enabled = !dataSaver
        ) { StreamQuality.setCellular(qualityOf(it)) }
        GroupDivider()
        ChoiceRow(
            pal = pal,
            icon = Icons.Filled.Equalizer,
            title = "Download quality",
            subtitle = "Applies to new downloads",
            value = downloadQuality.label,
            options = qualityOptions
        ) { StreamQuality.setDownload(qualityOf(it)) }
    }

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
private fun QueuePlaybackSection(pal: VoxPalette) {
    val persistentQueue by AppSettings.persistentQueue.state.collectAsState()
    val autoLoadMore by AppSettings.autoLoadMore.state.collectAsState()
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

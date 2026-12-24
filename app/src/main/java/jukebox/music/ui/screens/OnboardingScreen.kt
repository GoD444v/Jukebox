package jukebox.music.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import jukebox.music.data.GenreItem
import jukebox.music.data.HomePrefs
import jukebox.music.data.KatePlayerPrefs
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.PlayerBackgroundStyle
import jukebox.music.data.PlayerSliderStyle
import jukebox.music.data.auth.YtAuth
import jukebox.music.data.models.LyricsPageStyle
import jukebox.music.data.models.LyricsStyleStore
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import jukebox.music.data.SearchRepository
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.OnboardingStore
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.ui.theme.VoxPalettes
import jukebox.music.ui.theme.paletteById
import jukebox.music.ui.theme.toPalette
import jukebox.music.viewmodel.PlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * First-launch flow: account → import (signed in) or genres (without
 * account) → theme → home scroll → player style → lyrics style → artists.
 * Each page persists its own data immediately, so killing the app mid-flow
 * never loses earlier picks — only the unfinished page repeats. Skip on any
 * page jumps to the end (marking done, so onboarding never loops).
 */
@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    auth: YtAuth? = null
) {
    var page by remember { mutableStateOf(OnboardingStore.page) }
    var signedInPath by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(page) { OnboardingStore.setPage(context, page) }
    val skipAll: () -> Unit = {
        OnboardingStore.markDone(context)
        onComplete()
    }
    when (page) {
        0 -> AccountPage(
            auth = auth,
            onSkip = skipAll,
            onSignedIn = { signedInPath = true; page = 1 },
            onWithoutAccount = { signedInPath = false; page = 1 }
        )
        1 -> if (signedInPath) {
            ImportPage(
                onSkip = { page = 2 },
                onContinue = { page = 2 }
            )
        } else {
            GenrePage(
                onSkip = { page = 2 },
                onContinue = { picked ->
                    OnboardingStore.saveGenres(
                        context, picked.map { Triple(it.title, it.browseId, it.params) }
                    )
                    page = 2
                }
            )
        }
        2 -> ThemePage(
            onSkip = { page = 3 },
            onContinue = { page = 3 }
        )
        3 -> HomeScrollPage(
            onSkip = { page = 4 },
            onContinue = { page = 4 }
        )
        4 -> PlayerStyleOnboardPage(
            onSkip = { page = 5 },
            onContinue = { page = 5 }
        )
        5 -> LyricsStyleOnboardPage(
            onSkip = { page = 6 },
            onContinue = { page = 6 }
        )
        else -> ArtistPage(
            onSkip = skipAll,
            onDone = { seeds ->
                OnboardingStore.saveArtists(context, seeds)
                OnboardingStore.markDone(context)
                onComplete()
            }
        )
    }
}

@Composable
private fun AccountPage(
    auth: YtAuth?,
    onSkip: () -> Unit,
    onSignedIn: () -> Unit,
    onWithoutAccount: () -> Unit
) {
    var showLogin by remember { mutableStateOf(false) }
    val signedInState = auth?.isLoggedIn?.collectAsState(initial = false)
    val signedIn = signedInState?.value ?: false
    LaunchedEffect(signedIn) {
        if (signedIn && showLogin) {
            showLogin = false
            onSignedIn()
        }
    }
    OnboardingShell(
        title = "Welcome to Jukebox",
        subtitle = "Sign in with YouTube to sync playlists, likes and history — or just listen, no account needed.",
        skipLabel = "Skip everything",
        onSkip = onSkip,
        actionLabel = "Continue without account",
        onAction = onWithoutAccount
    ) {
        OnboardCard(title = "Your YouTube account") {
            HelpText(
                "Sign-in uses your browser cookies on this device only. " +
                    "You can also turn sync off any time in Settings."
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (signedIn) {
                PinkButton(label = "Signed in — continue", enabled = true, onClick = onSignedIn)
            } else {
                PinkButton(
                    label = "Sign in with YouTube",
                    enabled = auth != null,
                    onClick = { showLogin = true }
                )
            }
        }
    }
    if (showLogin && auth != null) {
        LoginScreen(auth = auth, onClose = { showLogin = false })
    }
}

@Composable
private fun HomeScrollPage(
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    var horizontal by remember { mutableStateOf(HomePrefs.horizontalScrollLayout) }
    OnboardingShell(
        title = "Home layout",
        subtitle = "Feed your home sections vertically, or swipe them sideways.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Continue",
        onAction = onContinue
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HomeScrollPreview(
                title = "Vertical scroll",
                horizontal = false,
                selected = !horizontal,
                modifier = Modifier.weight(1f)
            ) {
                horizontal = false
                HomePrefs.setHorizontalScrollLayout(context, false)
            }
            HomeScrollPreview(
                title = "Horizontal scroll",
                horizontal = true,
                selected = horizontal,
                modifier = Modifier.weight(1f)
            ) {
                horizontal = true
                HomePrefs.setHorizontalScrollLayout(context, true)
            }
        }
    }
}

@Composable
private fun HomeScrollPreview(
    title: String,
    horizontal: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    val pal = paletteById(ThemeStore.paletteId)
    // The passed modifier (Row weight) must land on this outer Box; putting
    // it on the inner Column made it a no-op and collapsed the vertical card.
    Box(modifier = modifier) {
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
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = if (selected) glassIndicatorTint() else null) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else if (selected) 4.dp else 3.dp, if (glassOn) GlassEdgeColor else if (selected) pal.pink else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(10.dp)
        ) {
            Text(title, fontWeight = FontWeight.Black, fontSize = 13.sp, color = pal.onSurface)
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                if (horizontal) {
                    Row(
                        modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(pal.pink.copy(alpha = 0.35f))
                                    .border(2.dp, BorderBlack, RoundedCornerShape(12.dp))
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(pal.pink.copy(alpha = 0.35f))
                                        .border(2.dp, BorderBlack, RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(pal.onSurface.copy(alpha = 0.35f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class OnboardPlayerOption(val id: String, val label: String)

@Composable
private fun PlayerStyleOnboardPage(
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    // Multi-select: appearances combine (Apple layout + Nothing paint +
    // Liquid Glass can all be on together). Start from whatever is actually
    // in effect, not a hard-coded default: onboarding can be re-entered
    // mid-flow, and a stale default made the highlighted cards disagree
    // with the applied style. Classic is the empty selection.
    var selectedSet by remember {
        mutableStateOf(buildSet {
            if (PlayerAppearancePrefs.appleMusicInspired) add("apple")
            if (PlayerAppearancePrefs.nothingStyle) add("nothing")
            if (PlayerAppearancePrefs.liquidEverywhere) add("liquid")
            if (KatePlayerPrefs.vinylSnapshot.isNotEmpty()) add("vinyl")
            if (KatePlayerPrefs.midnightSnapshot.isNotEmpty()) add("deepspace")
            if (isEmpty()) add("classic")
        })
    }
    val options = listOf(
        OnboardPlayerOption("classic", "Jukebox Classic"),
        OnboardPlayerOption("apple", "Apple Inspired"),
        OnboardPlayerOption("liquid", "Liquid Glass"),
        OnboardPlayerOption("nothing", "Nothing"),
        OnboardPlayerOption("vinyl", "Vinyl Lounge"),
        OnboardPlayerOption("deepspace", "Deep Space")
    )
    fun toggleOption(id: String) {
        selectedSet = when {
            id == "classic" -> setOf("classic")
            id in selectedSet -> selectedSet - id
            id == "vinyl" -> (selectedSet - "classic" - "deepspace") + "vinyl"
            id == "deepspace" -> (selectedSet - "classic" - "vinyl") + "deepspace"
            else -> (selectedSet - "classic") + id
        }.ifEmpty { setOf("classic") }
    }
    fun applySelection() {
        val s = selectedSet
        val liquid = "liquid" in s
        PlayerAppearancePrefs.setAppleMusicInspired(context, "apple" in s)
        PlayerAppearancePrefs.setNothingStyle(context, "nothing" in s)
        PlayerAppearancePrefs.setLiquidEverywhere(context, liquid)
        if (liquid) {
            PlayerAppearancePrefs.setMiniPlayerStyle(context, jukebox.music.data.MiniPlayerStyle.LIQUID_GLASS)
        }
        if ("apple" in s) {
            PlayerAppearancePrefs.setHideVolumeSlider(context, true)
        }
        if ("apple" in s || liquid) {
            PlayerAppearancePrefs.setBackgroundStyle(context, PlayerBackgroundStyle.APPLE_MUSIC)
        } else if ("classic" in s) {
            PlayerAppearancePrefs.setBackgroundStyle(context, PlayerBackgroundStyle.DEFAULT)
        }
        // Presets apply last: they snapshot/restore a whole settings bundle
        // (layout included), so nothing after them may override the layout.
        when {
            "vinyl" in s -> KatePlayerPrefs.applyVinylPreset(context)
            "deepspace" in s -> KatePlayerPrefs.applyDeepSpacePreset(context)
            else -> {
                KatePlayerPrefs.clearActivePresets(context)
                KatePlayerPrefs.playerLayout = KatePlayerPrefs.LAYOUT_CLASSIC
            }
        }
    }
    OnboardingShell(
        title = "Player style",
        subtitle = "Select one or more appearances, then tap Continue to apply them together. Change anytime in Settings.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Continue",
        onAction = { applySelection(); onContinue() }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            options.chunked(2).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowOptions.forEach { option ->
                        PlayerStylePreviewCard(
                            option = option,
                            selected = option.id in selectedSet,
                            modifier = Modifier.weight(1f)
                        ) { toggleOption(option.id) }
                    }
                    if (rowOptions.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PlayerStylePreviewCard(
    option: OnboardPlayerOption,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val glassOn = glassEnabled()
    val pal = paletteById(ThemeStore.paletteId)
    val vinylPal = paletteById("kate_vinyl")
    val deepPal = paletteById("kate_midnight")
    Box(modifier = modifier) {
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
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = if (selected) glassIndicatorTint() else null) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else if (selected) 4.dp else 3.dp, if (glassOn) GlassEdgeColor else if (selected) pal.pink else BorderBlack, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(10.dp)
        ) {
            // Mini player mock, tinted per option.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when (option.id) {
                            "nothing" -> androidx.compose.ui.graphics.Color.Black
                            "vinyl" -> vinylPal.bg
                            "deepspace" -> deepPal.bg
                            "apple", "liquid" -> pal.pink.copy(alpha = 0.55f)
                            else -> pal.surface
                        }
                    )
                    .border(2.dp, BorderBlack, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (option.id) {
                    "vinyl" -> Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(androidx.compose.ui.graphics.Color(0xFF121214))
                            .border(2.dp, vinylPal.pink, androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(vinylPal.pink.copy(alpha = 0.8f))
                        )
                    }
                    "nothing" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("NOTHING", color = androidx.compose.ui.graphics.Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .width(70.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f))
                        )
                    }
                    "liquid" -> Box(
                        modifier = Modifier
                            .width(84.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f))
                            .border(2.dp, BorderBlack, RoundedCornerShape(13.dp))
                    )
                    else -> Box(
                        modifier = Modifier
                            .width(84.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pal.yellow)
                            .border(2.dp, BorderBlack, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Song title", fontSize = 9.sp, fontWeight = FontWeight.Black, color = pal.onBg)
                    }
                }
                // Lower mock row: seek line + transport dots, always drawn so
                // every preview shows the full player anatomy.
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when (option.id) {
                                    "nothing" -> androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f)
                                    "deepspace" -> deepPal.pink
                                    "vinyl" -> vinylPal.pink
                                    else -> pal.pink
                                }
                            )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.Center) {
                        repeat(3) { i ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .size(if (i == 1) 18.dp else 13.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        when (option.id) {
                                            "nothing" -> androidx.compose.ui.graphics.Color.White
                                            "deepspace" -> deepPal.yellow
                                            "vinyl" -> vinylPal.pink
                                            else -> pal.cyan
                                        }.copy(alpha = if (i == 1) 1f else 0.65f)
                                    )
                                    .border(1.5.dp, BorderBlack, RoundedCornerShape(5.dp))
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(option.label, fontWeight = FontWeight.Black, fontSize = 13.sp, color = pal.onSurface)
            Text(
                when (option.id) {
                    "classic" -> "Chunky plate · slot transport"
                    "apple" -> "Artwork backdrop · plate title · volume hidden"
                    "nothing" -> "Monochrome hardware · dotted seek"
                    "vinyl" -> "Spinning record · tonearm"
                    "deepspace" -> "Deep-blue palette · pill controls"
                    "liquid" -> "Glass blur backdrop"
                    else -> ""
                },
                fontSize = 10.sp,
                color = pal.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricsStyleOnboardPage(
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    var pageStyle by remember { mutableStateOf(LyricsStyleStore.getPageStyle(context)) }
    var mode by remember { mutableStateOf(LyricsStyleStore.getMode(context)) }
    val pal = paletteById(ThemeStore.paletteId)
    OnboardingShell(
        title = "Lyrics style",
        subtitle = "How synced lyrics look while a song plays.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Continue",
        onAction = onContinue
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OnboardCard(title = "Lyrics page") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        LyricsPageStyle.JUKEBOX to "Jukebox",
                        LyricsPageStyle.MODERN to "Modern"
                    ).forEach { (value, label) ->
                        val isSelected = pageStyle == value
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (value == LyricsPageStyle.MODERN) pal.pink.copy(alpha = 0.35f) else pal.surface)
                                .border(if (glassOn) GlassEdgeWidth else if (isSelected) 4.dp else 3.dp, if (glassOn) GlassEdgeColor else if (isSelected) pal.pink else BorderBlack, RoundedCornerShape(12.dp))
                                .clickable {
                                    pageStyle = value
                                    LyricsStyleStore.setPageStyle(context, value)
                                }
                                .padding(10.dp)
                        ) {
                            Text(label, fontWeight = FontWeight.Black, fontSize = 13.sp, color = pal.onSurface)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "the sung line",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = pal.pink
                            )
                            Text(
                                "next line up",
                                fontSize = 12.sp,
                                color = pal.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
            OnboardCard(title = "Highlight style") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeLabels.forEach { (value, label) ->
                        val isSelected = mode == value
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(10.dp), surfaceTint = if (isSelected) glassIndicatorTint() else null) else Modifier.background(if (isSelected) pal.pink else pal.surface))
                                .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(10.dp))
                                .clickable {
                                    mode = value
                                    LyricsStyleStore.setMode(context, value)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isSelected) pal.onBg else pal.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePage(
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    // Read live: setPalette flips this state, JukeboxTheme repaints this very
    // screen, so the picker previews for real instead of showing swatches.
    val picked = ThemeStore.paletteId
    val pal = paletteById(picked)
    val options = VoxPalettes + ThemeStore.custom.toPalette()
    OnboardingShell(
        title = "Make it yours",
        subtitle = "Pick a palette — the whole app repaints live, including this screen.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Continue",
        onAction = onContinue
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            options.forEach { palette ->
                PaletteDot(
                    palette = palette,
                    selected = picked == palette.id,
                    tickColor = pal.onBg,
                    onClick = { ThemeStore.setPalette(context, palette.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenrePage(
    onSkip: () -> Unit,
    onContinue: (selectedGenres: List<GenreItem>) -> Unit
) {
    var genres by remember { mutableStateOf<List<GenreItem>>(emptyList()) }
    var selected by remember { mutableStateOf(OnboardingStore.selectedGenres.toSet()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        launch {
            genres = SearchRepository().moodAndGenres()
            loading = false
        }
    }

    OnboardingShell(
        title = "Welcome to Jukebox",
        subtitle = "Pick your vibes — we'll shape your home feed around them.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Continue",
        onAction = { onContinue(genres.filter { it.title in selected }) }
    ) {
        if (loading) {
            Text(
                "Loading genres...",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                genres.forEach { genre ->
                    val isSelected = genre.title in selected
                    HomeFilterChip(
                        label = genre.title,
                        selected = isSelected,
                        onClick = {
                            selected = if (isSelected) selected - genre.title
                            else selected + genre.title
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportPage(
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlistsVm: PlaylistsViewModel = viewModel()
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    // Same picker PlaylistsScreen uses for "Others" — this card used to be text only,
    // telling the user to go and find the CSV import elsewhere in the app.
    val pickCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText().orEmpty()
            }
            busy = true
            val count = playlistsVm.importCsv("Imported songs", text)
            busy = false
            Toast.makeText(
                context,
                if (count == 0) "No songs matched" else "Imported $count songs",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    OnboardingShell(
        title = "Bring your music",
        subtitle = "Paste a Spotify song list or pick a CSV. No accounts, ever.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Continue",
        onAction = onContinue
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OnboardCard(title = "YouTube link") {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    label = { Text("Playlist link") },
                    modifier = Modifier.fillMaxWidth()
                )
                HelpText(
                    "Share → Copy link in YouTube / YouTube Music. Public " +
                        "playlists only."
                )
                Spacer(modifier = Modifier.height(8.dp))
                PinkButton(
                    label = if (busy) "Importing..." else "Import link",
                    enabled = !busy && url.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val msg = importPlaylistUrl(SearchRepository(), playlistsVm, url.trim(), "")
                            busy = false
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            OnboardCard(title = "Spotify song list") {
                HelpText(
                    "In Spotify, select the songs → copy, then open the exporter " +
                        "site to download them as CSV, then pick the file here.",
                    CHOSIC_URL
                )
                Spacer(modifier = Modifier.height(8.dp))
                PinkButton(
                    label = if (busy) "Importing..." else "Import CSV file",
                    enabled = !busy,
                    onClick = { pickCsv.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/octet-stream")) }
                )
            }
            OnboardCard(title = "Anything else") {
                HelpText(
                    "Copy the playlist link in your app, convert it at the " +
                        "transfer site, then pick the CSV file here.",
                    TUNEMYMUSIC_URL
                )
                Spacer(modifier = Modifier.height(8.dp))
                PinkButton(
                    label = if (busy) "Importing..." else "Import CSV file",
                    enabled = !busy,
                    onClick = { pickCsv.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/octet-stream")) }
                )
            }
        }
    }
}

/** Chunky card container for onboarding sections. */
@Composable
private fun OnboardCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistPage(
    onSkip: () -> Unit,
    onDone: (seeds: List<Pair<String, List<String>>>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { SearchRepository() }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<List<Pair<String, List<String>>>>(emptyList()) }

    fun doSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            searching = true
            results = try {
                repo.search(q, SearchRepository.SearchFilter.ARTISTS).items
            } catch (_: Exception) {
                emptyList()
            }
            searching = false
        }
    }

    OnboardingShell(
        title = "Favorite artists?",
        subtitle = "We'll mix in songs related to theirs. Optional — skip freely.",
        skipLabel = "Skip",
        onSkip = onSkip,
        actionLabel = "Done",
        onAction = { onDone(picked) }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text("Artist name") },
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = ::doSearch) {
                Icon(Icons.Filled.Search, contentDescription = "Search artists")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (searching) {
            Text("Searching...", fontSize = 14.sp)
        }
        results.forEach { artist ->
            if (picked.none { it.first == artist.title }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                val vids = try {
                                    repo.search(artist.title, SearchRepository.SearchFilter.SONGS)
                                        .items.take(2).map { it.videoId }.filter { it.isNotBlank() }
                                } catch (_: Exception) {
                                    emptyList()
                                }
                                if (vids.isEmpty()) {
                                    Toast.makeText(
                                        context, "No songs found for ${artist.title}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    picked = picked + (artist.title to vids)
                                }
                            }
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        artist.title,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Filled.Add, contentDescription = "Add ${artist.title}")
                }
            }
        }
        if (picked.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                picked.forEach { (name, _) ->
                    HomeFilterChip(
                        label = "$name ×",
                        selected = true,
                        onClick = { picked = picked.filter { it.first != name } }
                    )
                }
            }
        }
    }
}

/** Shared onboarding chrome: title, subtitle, scrollable body, Skip + pink action. */
@Composable
private fun OnboardingShell(
    title: String,
    subtitle: String,
    skipLabel: String,
    onSkip: () -> Unit,
    actionLabel: String,
    onAction: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(48.dp))

        Text(
            title,
            fontWeight = FontWeight.Black,
            fontSize = 28.sp,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            subtitle,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PinkButton(label = actionLabel, onClick = onAction)
            Text(
                skipLabel,
                modifier = Modifier
                    .clickable(onClick = onSkip)
                    .padding(12.dp),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** The chunky pink action button, shared by all onboarding pages. */
@Composable
private fun PinkButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val glassOn = glassEnabled()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(24.dp), surfaceTint = if (enabled) glassIndicatorTint() else null) else Modifier.background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface))
            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontWeight = FontWeight.Black,
            fontSize = 16.sp,
            maxLines = 1,
            color = if (enabled) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

package jukebox.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.os.Build
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jukebox.music.data.models.LyricHighlight
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import androidx.compose.material.icons.filled.Sync
import jukebox.music.data.lyrics.AiLyricsTranslator
import jukebox.music.data.models.LyricsPosition
import jukebox.music.data.models.LyricsStyleStore
import jukebox.music.ui.components.rememberMotionEnabled
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.viewmodel.PlayerViewModel
import kotlin.math.PI
import kotlin.math.sin

/**
 * Synced lyrics panel: highlight style + word color come from LyricsStyleStore
 * (Settings → Lyrics). `expanded` removes the card height caps for fullscreen.
 * `onFullScreen` — when non-null, draws the chunky full-screen button in the
 * panel's top-right corner; pass it only where full screen is reachable.
 * `height` is the panel's own height; the full player animates it 360↔280 so the card
 * shrinks in step with the box it sits in rather than overflowing it mid-animation.
 * Plain-text fallback when no timestamps exist. VoxMusic card: 3px border + extrusion.
 */
@Composable
fun LyricsScreen(
    vm: PlayerViewModel,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    height: Dp = 360.dp,
    onFullScreen: (() -> Unit)? = null,
    // Echo-style inline lyrics: no card chrome and no extrusion shadow —
    // the lines sit directly on the player background. The Apple-Inspired
    // poster layout uses this; the classic layout keeps the chunky card.
    plain: Boolean = false,
    // Plain mode only: whether the floating fullscreen button is shown.
    // The poster layout auto-hides its lyric controls after a few seconds.
    plainControlsVisible: Boolean = true,
    // Fired when the user drags the lyric list (never on auto-scroll), so
    // hosts with auto-hiding controls can resurrect them on scroll.
    onInteract: (() -> Unit)? = null,
    // Echo full-screen lyrics look: provider label, large bold left-aligned
    // plain lines fading by distance, no word-by-word fill on the active line.
    modernStyle: Boolean = false,
    // Ink for modernStyle lines (white over the gradient; Nothing tokens when
    // the Nothing player style is on). Null = theme onSurface.
    plainInk: Color? = null
) {
    val response by vm.lyrics.collectAsState()
    val activeIndex by vm.lyricIndex.collectAsState()
    val isLoadingLyrics by vm.isLoadingLyrics.collectAsState()
    // NOTE: the playback position is deliberately NOT read here. LyricsScreen's
    // scope is the parent of the LazyColumn, so a read at this level would
    // recompose every visible lyric line 30x/sec. ActiveLine reads it instead —
    // see the note on ActiveLine.
    // context/style/accent get a fresh read each composition, so Settings changes
    // apply the next time this draws.
    val context = LocalContext.current
    val style = LyricsStyleStore.getMode(context)
    val accent = LyricsStyleStore.getCustomColor(context)?.let { Color(it) }
        ?: MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    val ink = plainInk ?: MaterialTheme.colorScheme.onSurface
    val position = LyricsStyleStore.getPosition(context)
    val translationStatus by vm.translationStatus.collectAsState()
    val aiConfigured = AiLyricsTranslator.isConfigured(AiLyricsTranslator.config(context))
    val fallbackAlign = when (position) {
        LyricsPosition.LEFT -> TextAlign.Start
        LyricsPosition.CENTER -> TextAlign.Center
        LyricsPosition.RIGHT -> TextAlign.End
    }

    // The 3D extrusion. The design's black box vanishes on the AMOLED
    // palette (pure-black background), so a dark background lifts it
    // to a dark grey that still reads as a raised edge.
    val bgLuminance = with(MaterialTheme.colorScheme.background) {
        red * 0.299f + green * 0.587f + blue * 0.114f
    }
    val shadowColor = if (bgLuminance < 0.5f) Color(0xFF262626) else MaterialTheme.colorScheme.outline

    Box(modifier = modifier.fillMaxWidth()) {
        if (!plain) {
            // Side-extrusion 3D shadow
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .fillMaxWidth()
                    .then(if (expanded) Modifier.fillMaxSize() else Modifier.height(height))
                    .clip(RoundedCornerShape(20.dp))
                    .background(shadowColor)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (expanded) Modifier.fillMaxSize() else Modifier.height(height))
                .then(
                    if (plain) Modifier
                    else Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(3.dp, BorderBlack, RoundedCornerShape(20.dp))
                )
                .padding(horizontal = if (plain) 24.dp else 0.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val res = response
            when {
                // Fetch in flight — the only state that may show the spinner.
                isLoadingLyrics -> Text(
                    "Finding lyrics…",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                vm.currentVideoId.isBlank() -> Text(
                    "Play a song to see its lyrics",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                // Fetch finished with no match — terminal state, never the spinner.
                //
                // Distinguishes "no provider has this song" from "we could not ask".
                // All four providers are network APIs, so offline a downloaded song lands
                // here, and claiming no lyrics exist when the truth is we had no way to
                // look is the message that makes this read as a bug.
                res == null -> Text(
                    if (vm.isOffline) {
                        "No lyrics for this song.\nConnect to look them up."
                    } else {
                        "No lyrics found for this song"
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    textAlign = fallbackAlign,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                // Plain-text fallback: same card, scrollable for long lyrics
                !res.isSynced && res.plainText.isNotBlank() -> Text(
                    res.plainText,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                    textAlign = fallbackAlign,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .userDragNotifier(onInteract)
                        .verticalScroll(rememberScrollState())
                )
                !res.isSynced -> Text(
                    "No lyrics found for this song",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                else -> SyncedList(
                    vm = vm,
                    lines = res.lines,
                    activeIndex = activeIndex,
                    style = style,
                    accent = accent,
                    dim = dim,
                    expanded = expanded,
                    onSeek = vm::seekTo,
                    onUserDrag = onInteract,
                    provider = res.provider,
                    modernStyle = modernStyle,
                    ink = ink,
                    position = position,
                    appleBlur = LyricsStyleStore.getAppleBlur(context),
                    standardBlur = LyricsStyleStore.getStandardBlur(context),
                    autoScrollPref = LyricsStyleStore.getAutoScroll(context)
                )
            }
        }

        // AI translation status pill (Echo-style feedback while translating).
        val tStatus = translationStatus
        if (tStatus is PlayerViewModel.TranslationUiState.Translating ||
            tStatus is PlayerViewModel.TranslationUiState.Error
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 44.dp)
                    .clip(RoundedCornerShape(50.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (tStatus is PlayerViewModel.TranslationUiState.Error) {
                        tStatus.message
                    } else {
                        "Translating…"
                    },
                    fontSize = 11.sp,
                    color = if (tStatus is PlayerViewModel.TranslationUiState.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }

        // Full-screen lives INSIDE the panel, so the Lyrics card itself is a
        // single tap target. Overlaid rather than given its own header row: a
        // header would push the lyrics down and the panel is already short.
        if (aiConfigured || (onFullScreen != null && plainControlsVisible)) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (aiConfigured) {
                    IconButton(
                        onClick = { vm.translateCurrentLyrics() },
                        enabled = translationStatus !is PlayerViewModel.TranslationUiState.Translating,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Filled.Translate,
                            contentDescription = "Translate lyrics",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (onFullScreen != null && plainControlsVisible) {
                // Deliberately bare — no 3D extrusion and no border, unlike every other
                // chunky control in the app. It floats over scrolling lyrics, so any
                // filled or outlined box sits on top of the words it covers. (An
                // extrusion made it worse, not better: `outline` is BorderBlack and a
                // transparent fill covers nothing, so the shadow box showed through and
                // became the button's fill — it rendered solid black.) Nothing here but
                // the icon and the tap target.
                IconButton(
                    onClick = onFullScreen,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = "Full screen",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        }
    }
}

/**
 * Fires [action] while the user drags, without ever consuming the gesture —
 * the list underneath keeps scrolling normally, and programmatic
 * auto-scroll (no pointer events) never fires it.
 */
private fun Modifier.userDragNotifier(action: (() -> Unit)?): Modifier =
    if (action == null) this
    else pointerInput(action) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(requireUnconsumed = false)
                var anchorX = down.position.x
                var anchorY = down.position.y
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val dx = change.position.x - anchorX
                    val dy = change.position.y - anchorY
                    val threshold = 48.dp.toPx()
                    if (dx * dx + dy * dy > threshold * threshold) {
                        anchorX = change.position.x
                        anchorY = change.position.y
                        action()
                    }
                }
            }
        }
    }

@Composable
private fun SyncedList(
    vm: PlayerViewModel,
    lines: List<LyricLine>,
    activeIndex: Int,
    style: LyricHighlight,
    accent: Color,
    dim: Color,
    expanded: Boolean,
    onSeek: (Long) -> Unit,
    onUserDrag: (() -> Unit)? = null,
    provider: String = "",
    modernStyle: Boolean = false,
    ink: Color = Color.White,
    position: LyricsPosition = LyricsPosition.LEFT,
    appleBlur: Boolean = false,
    standardBlur: Boolean = false,
    autoScrollPref: Boolean = true
) {
    val listState = rememberLazyListState()
    val motion = rememberMotionEnabled()

    // Keep the sung line visible: scroll so it sits a couple of rows below the top.
    // Dragging the list pauses the follow (Echo behaviour); the resume pill
    // below re-enables it. The setting only gates whether following exists.
    var autoScrollPaused by rememberSaveable { mutableStateOf(false) }
    // Keyed on the pause flag too: tapping Re-sync re-runs this and scrolls
    // to the current line immediately, instead of waiting for the next line.
    LaunchedEffect(activeIndex, autoScrollPaused, autoScrollPref) {
        if (activeIndex >= 0 && autoScrollPref && !autoScrollPaused) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    // Position setting drives alignment in both page modes (default LEFT);
    // the plain host already pads 24dp, the classic card keeps its 20dp gutter.
    val linePad = if (modernStyle) 2.dp else 20.dp
    val lineAlign = when (position) {
        LyricsPosition.LEFT -> Alignment.Start
        LyricsPosition.CENTER -> Alignment.CenterHorizontally
        LyricsPosition.RIGHT -> Alignment.End
    }
    val textAlign = when (position) {
        LyricsPosition.LEFT -> TextAlign.Start
        LyricsPosition.CENTER -> TextAlign.Center
        LyricsPosition.RIGHT -> TextAlign.End
    }
    val blurInactiveLines =
        if (style == LyricHighlight.APPLE || style == LyricHighlight.APPLE_V2) appleBlur else standardBlur

    Box(modifier = Modifier.fillMaxWidth()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (expanded) Modifier.fillMaxSize() else Modifier.heightIn(max = 396.dp))
            .userDragNotifier {
                autoScrollPaused = true
                onUserDrag?.invoke()
            },
        horizontalAlignment = lineAlign
    ) {
        if (modernStyle && provider.isNotBlank()) {
            item {
                Text(
                    text = "Lyrics from $provider",
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.6f),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
        itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
            val active = i == activeIndex
            // SLIDE is the only style with a line-level entrance. The offset is
            // read inside graphicsLayer, so its short animation invalidates the
            // layer instead of recomposing every lyric line.
            val slideProgress = remember { Animatable(0f) }
            LaunchedEffect(active, style, motion) {
                if (active && style == LyricHighlight.SLIDE && motion) {
                    if (slideProgress.value == 0f) slideProgress.snapTo(1f)
                    slideProgress.animateTo(0f, tween(320))
                } else {
                    slideProgress.snapTo(0f)
                }
            }
            // The English sits ABOVE the original, so the eye reads the meaning
            // first. A Column is the entire cost: ActiveLine still owns the 30fps
            // read and this lambda still reads no playback state, so the static
            // lines recompose exactly as often as they did before.
            val slideModifier = if (style == LyricHighlight.SLIDE) {
                Modifier.graphicsLayer {
                    val p = if (active) slideProgress.value else 0f
                    translationY = p * 14.dp.toPx()
                    alpha = 1f - p * 0.35f
                }
            } else {
                Modifier
            }
            // Echo's distance blur: future lines only, radius grows with
            // distance, animated 360ms; past lines stay crisp at 0.45 alpha.
            val targetBlur =
                if (
                    !active && blurInactiveLines && autoScrollPref && !autoScrollPaused &&
                    activeIndex >= 0 && i > activeIndex
                ) {
                    when (i - activeIndex) {
                        1 -> 1.2.dp
                        2 -> 2.2.dp
                        3 -> 3.0.dp
                        else -> 3.6.dp
                    }
                } else {
                    0.dp
                }
            val animatedBlur by androidx.compose.animation.core.animateDpAsState(
                targetValue = targetBlur,
                animationSpec = tween(360, easing = FastOutSlowInEasing),
                label = "lineBlur"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(slideModifier)
                    .then(
                        if (animatedBlur > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(animatedBlur, BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier
                        }
                    ),
                horizontalAlignment = lineAlign
            ) {
                // The reading sits ABOVE the English rather than between it and the
                // original: the ask was one sub-line sitting "just above" the line it
                // explains, so anything added later stacks on top of that instead of
                // pushing it away. Only Korean lines have one.
                if (!modernStyle && line.romanized.isNotEmpty()) {
                    Text(
                        line.romanized,
                        fontWeight = FontWeight.Normal,
                        fontSize = if (modernStyle) 15.sp else 12.sp,
                        lineHeight = if (modernStyle) 20.sp else 16.sp,
                        textAlign = textAlign,
                        // Dimmer than the English below it: this is a pronunciation
                        // hint, not the meaning, and the original has to stay the
                        // thing the eye lands on.
                        color = if (modernStyle) {
                            ink.copy(alpha = modernLineAlpha(i, activeIndex) * 0.8f)
                        } else {
                            dim.copy(alpha = if (active) 0.50f else 0.30f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = linePad, vertical = 1.dp)
                    )
                }
                if (!modernStyle && line.translation.isNotEmpty()) {
                    Text(
                        line.translation,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = when {
                            modernStyle && active -> 18.sp
                            modernStyle -> 16.sp
                            active -> 15.sp
                            else -> 13.sp
                        },
                        lineHeight = if (active) 20.sp else 18.sp,
                        textAlign = textAlign,
                        // Smaller and dimmer than the line it explains, and dimmer
                        // still when it is not the sung one: the accent-coloured
                        // Japanese has to stay the thing the eye lands on.
                        color = if (modernStyle) {
                            ink.copy(alpha = modernLineAlpha(i, activeIndex) * 0.85f)
                        } else {
                            dim.copy(alpha = if (active) 0.72f else 0.42f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = linePad, vertical = 2.dp)
                    )
                }
                if (!active) {
                    // Static text. Reads no playback state, so it never recomposes
                    // while the song plays. Non-active lines do no per-word work at
                    // all — a line is a single plain Text until it is the sung one.
                    Text(
                        line.text,
                        fontWeight = if (modernStyle) FontWeight.Bold else FontWeight.Normal,
                        fontSize = if (modernStyle) 26.sp else 16.sp,
                        lineHeight = if (modernStyle) 36.sp else 26.sp,
                        textAlign = textAlign,
                        color = if (modernStyle) ink.copy(alpha = modernLineAlpha(i, activeIndex)) else dim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = linePad, vertical = 6.dp)
                    )
                } else {
                    ActiveLine(
                        vm = vm, line = line, style = style, accent = accent, dim = dim,
                        modernStyle = modernStyle, ink = ink, textAlign = textAlign,
                        onSeek = { onSeek(line.timeMs) }
                    )
                }
                // Modern page: pronunciation/translation sit BELOW the line
                // (Echo's placement), Jukebox page keeps them above.
                if (modernStyle && line.romanized.isNotEmpty()) {
                    Text(
                        line.romanized,
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        textAlign = textAlign,
                        color = ink.copy(alpha = modernLineAlpha(i, activeIndex) * 0.8f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = linePad, vertical = 1.dp)
                    )
                }
                if (modernStyle && line.translation.isNotEmpty()) {
                    Text(
                        line.translation,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = if (active) 18.sp else 16.sp,
                        lineHeight = if (active) 20.sp else 18.sp,
                        textAlign = textAlign,
                        color = ink.copy(alpha = modernLineAlpha(i, activeIndex) * 0.85f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(horizontal = linePad, vertical = 2.dp)
                    )
                }
            }
        }
    }
    if (autoScrollPref && autoScrollPaused) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(MaterialTheme.colorScheme.primary)
                .clickable { autoScrollPaused = false }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Sync, null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Re-sync",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
    }
}

/**
 * The sung line in the user's chosen style.
 *
 * A line is ONE `Text` whose text is an [AnnotatedString]: one [SpanStyle] per
 * word. That is the whole point of this file. Per-word composables used to mean
 * N text nodes per line, and a font weight flip across N nodes is N remeasures
 * per frame — so the old code froze weight and every style degenerated into an
 * alpha ramp, which is why they all looked the same. Inside a single text node a
 * weight change is one layout pass, so the three axes (alpha buckets, weight
 * ladder, per-word shadow/brush) can all move and the styles are visibly
 * distinct from each other.
 *
 * The ~30fps `lyricsPositionMs` read lives HERE and nowhere above it. Compose
 * scopes a state read to the enclosing restartable function, so a 30fps tick
 * invalidates ActiveLine's own group and nothing else: the LazyColumn, the item
 * lambda and the static non-active lines are not in that group, so they keep
 * their composition. Exactly one line's worth of text layout is rebuilt per frame.
 */
@Composable
/** Distance fade for Modern lines — Echo's MetroLyricsLine alphas. */
private fun modernLineAlpha(index: Int, activeIndex: Int): Float {
    if (activeIndex < 0) return 0.45f
    if (index < activeIndex) return 0.45f
    return when (index - activeIndex) {
        1 -> 0.48f
        2 -> 0.34f
        3 -> 0.26f
        else -> 0.22f
    }
}

@Composable
private fun ActiveLine(
    vm: PlayerViewModel,
    line: LyricLine,
    style: LyricHighlight,
    accent: Color,
    dim: Color,
    onSeek: () -> Unit,
    modernStyle: Boolean = false,
    ink: Color = Color.White,
    textAlign: TextAlign = TextAlign.Center
) {
    // Echo page: same layout/fade as plain Echo, but the active line still
    // takes the selected highlight style — Echo's own lyrics renderer applies
    // its animation style to the current line over plain fading neighbours,
    // it does not flatten every style to one look. Accent hues become the
    // Echo ink (white over the gradient, Nothing ink on the flat canvas).
    if (modernStyle) {
        if (line.words.isEmpty() || style == LyricHighlight.NONE) {
            Text(
                line.text,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 42.sp,
                textAlign = textAlign,
                color = ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek() }
                    .padding(horizontal = 2.dp, vertical = 6.dp)
            )
            return
        }
        val echoPositionMs = vm.lyricsPositionMs
        val echoText = when (style) {
            LyricHighlight.NONE -> karaokeLine(line, echoPositionMs, ink, ink)
            LyricHighlight.KARAOKE -> karaokeLine(line, echoPositionMs, ink, ink)
            LyricHighlight.APPLE -> appleLine(line, echoPositionMs, ink, ink)
            LyricHighlight.APPLE_V2 -> appleV2Line(line, echoPositionMs, ink, ink)
            LyricHighlight.FADE -> fadeLine(line, echoPositionMs, ink, ink)
            LyricHighlight.GLOW -> glowLine(line, echoPositionMs, ink, ink)
            LyricHighlight.SLIDE -> slideLine(line, echoPositionMs, ink, ink)
            LyricHighlight.VIVI -> viviLine(line, echoPositionMs, ink, ink)
            LyricHighlight.LYRICS_V2 -> lyricsV2Line(line, echoPositionMs, ink, ink)
            LyricHighlight.METRO_LYRICS -> metroLine(line, echoPositionMs, ink, ink)
        }
        Text(
            text = echoText,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 40.sp,
            textAlign = textAlign,
            color = ink,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSeek() }
                .padding(horizontal = 2.dp, vertical = 6.dp)
        )
        return
    }
    // No word timings → every style degrades to the whole-line look. This early
    // return happens BEFORE the position read, so a NONE-style user pays nothing
    // for the frame-rate ticker.
    if (line.words.isEmpty() || style == LyricHighlight.NONE) {
        Text(
            line.text,
            fontWeight = FontWeight.Black,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            textAlign = textAlign,
            color = accent,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSeek() }
                .padding(horizontal = 20.dp, vertical = 6.dp)
        )
        return
    }
    val positionMs = vm.lyricsPositionMs
    val text = when (style) {
        LyricHighlight.NONE -> karaokeLine(line, positionMs, accent, dim)
        LyricHighlight.KARAOKE -> karaokeLine(line, positionMs, accent, dim)
        LyricHighlight.APPLE -> appleLine(line, positionMs, accent, dim)
        LyricHighlight.APPLE_V2 -> appleV2Line(line, positionMs, accent, dim)
        LyricHighlight.FADE -> fadeLine(line, positionMs, accent, dim)
        LyricHighlight.GLOW -> glowLine(line, positionMs, accent, dim)
        LyricHighlight.SLIDE -> slideLine(line, positionMs, accent, dim)
        LyricHighlight.VIVI -> viviLine(line, positionMs, accent, dim)
        LyricHighlight.LYRICS_V2 -> lyricsV2Line(line, positionMs, accent, dim)
        LyricHighlight.METRO_LYRICS -> metroLine(line, positionMs, accent, dim)
    }
    // color is the neutral the unstyled separators inherit; every real word
    // carries its own explicit colour from its SpanStyle.
    Text(
        text = text,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        textAlign = textAlign,
        color = dim,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSeek() }
            .padding(horizontal = 20.dp, vertical = 6.dp)
    )
}

/** 0 before the word starts, 1 once it is over, fractional while it is sung. */
private fun wordProgress(w: LyricWord, positionMs: Long): Float {
    val span = (w.endMs - w.startMs).toFloat()
    if (span <= 0f) return if (w.startMs <= positionMs) 1f else 0f
    return ((positionMs - w.startMs).toFloat() / span).coerceIn(0f, 1f)
}

/** Eased 0..1: flat where the word starts and where it lands, steep in between. */
private fun smoothstep(p: Float): Float = p * p * (3f - 2f * p)

/**
 * One word's three axes collapsed into a [SpanStyle]. A word gets exactly one
 * fill: [brush] for styles that sweep inside the word, otherwise a flat
 * [color]. Omitted axes fall back to the parent Text's style.
 */
private fun spanOf(
    weight: FontWeight,
    color: Color? = null,
    brush: Brush? = null,
    shadow: Shadow? = null
): SpanStyle =
    // Compose 1.8's SpanStyle has a separate constructor for a brush fill, so
    // the two axes cannot be passed together. Pick the branch instead.
    if (brush != null) {
        SpanStyle(brush = brush, fontWeight = weight, shadow = shadow)
    } else {
        SpanStyle(color = color ?: Color.Unspecified, fontWeight = weight, shadow = shadow)
    }

/**
 * Fill brush with its front edge parked at [p] (0..1) *inside a single word*:
 * full accent behind the edge, an [edge]-wide falloff to [ahead] in front of it.
 * Gives the fill a leading edge instead of a hard per-word boundary.
 *
 * A SpanStyle brush maps 0..1 across that span's own width, so this can only
 * ever sweep one word. That is a real limit, not a bug to work around: a
 * line-wide sweep would mean going back to per-character text nodes.
 */
private fun leadingEdge(accent: Color, ahead: Color, p: Float, edge: Float): Brush =
    Brush.horizontalGradient(
        0f to accent,
        (p * (1f - edge)).coerceAtLeast(0f) to accent,
        p to accent,
        (p + edge).coerceAtMost(1f) to ahead,
        1f to ahead
    )

/**
 * The word loop every style shares: one styled span per word, one PLAIN
 * separator between them.
 *
 * [resolve] is handed the word index, the word and its 0..1 progress and returns
 * that word's SpanStyle — the per-style three-axis decision lives there.
 */
private fun buildWordLine(
    line: LyricLine,
    positionMs: Long,
    resolve: (index: Int, word: LyricWord, p: Float) -> SpanStyle
): AnnotatedString = buildAnnotatedString {
    line.words.forEachIndexed { i, w ->
        if (w.text.isBlank()) {
            // Kugou hands over separator "words" (see the spaceAfter note). They
            // are appended unstyled: whitespace never takes colour, brush,
            // weight or shadow.
            append(w.text)
        } else {
            withStyle(resolve(i, w, wordProgress(w, positionMs))) { append(w.text) }
        }
        spaceAfter(w)
    }
}

/**
 * Separator between words — appended only when the word does not already end in
 * whitespace. `KugouLyrics.kt:133` stores the raw KRC payload, whose per-word
 * text carries its own trailing space, so appending unconditionally turned every
 * Kugou line into double-spaced text. Providers that trim per word (Unison) still
 * get the gap here. The separator is appended OUTSIDE any withStyle block, so it
 * is unstyled — a space must never light up.
 */
private fun AnnotatedString.Builder.spaceAfter(word: LyricWord) {
    // spaceAfter=false marks syllable fragments of one word ("Gold"+"en "):
    // joining them without a space is what keeps the word whole. Words whose
    // own text already ends in whitespace (Kugou) never get a second one.
    if (word.spaceAfter && !word.text.isBlank() && !word.text.last().isWhitespace()) append(" ")
}

/**
 * KARAOKE — the flat baseline. Binary per-word snap and nothing else: one colour
 * per word, one weight for the whole line, no brush, no shadow, no within-word
 * motion. Every other style is deliberately unlike this one, and it is unlike
 * them because it does less, not because it does the same thing more.
 *
 * Axes: alpha 1 bucket (0.40 dim future / 1.0 accent sung), weight SemiBold
 * everywhere, no shadow. The flip is on the word's START, as karaoke always has.
 */
private fun karaokeLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color) =
    buildWordLine(line, positionMs) { _, w, _ ->
        val sung = w.startMs <= positionMs
        spanOf(
            weight = FontWeight.SemiBold,
            color = if (sung) accent else dim.copy(alpha = 0.40f)
        )
    }

/**
 * APPLE — the current word is *filled in* left to right through a gradient front
 * edge, and it is visibly heavier than its neighbours, so the fill has somewhere
 * to go. Karaoke instead snaps each whole word dim→solid in one step.
 *
 * Axes: alpha 3 buckets (0.28 future / gradient sweep on the active word / 1.0
 * passed), weight ladder Medium → Black → SemiBold, soft shadow on the active
 * word only and NO afterimage on the words behind it (that is GLOW's signature).
 */
private fun appleLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color) =
    buildWordLine(line, positionMs) { _, _, p ->
        val e = smoothstep(p)
        when {
            p >= 1f -> spanOf(weight = FontWeight.SemiBold, color = accent)
            p > 0f -> spanOf(
                weight = FontWeight.Black,
                brush = leadingEdge(accent, dim.copy(alpha = 0.28f), e, edge = 0.18f),
                // Tight pop on the leading edge, back to nothing as it lands.
                shadow = Shadow(accent.copy(alpha = 0.18f + 0.42f * e), Offset.Zero, 8f + 10f * e)
            )
            else -> spanOf(weight = FontWeight.Medium, color = dim.copy(alpha = 0.28f))
        }
    }

/**
 * APPLE_V2 — per-character fill inside the active word: the word's own duration
 * is spread over its letters, so the accent lands letter by letter in visible
 * steps instead of as one continuous sweep. Steps of a *lighter* weight ladder
 * than Apple, a much harder (narrow) front edge, and no shadow left behind.
 *
 * Axes: alpha 3 buckets (0.35 future / per-char gradient / 1.0 passed), weight
 * ladder Normal → Black → Medium, shadow on the filling character only.
 */
private fun appleV2Line(line: LyricLine, positionMs: Long, accent: Color, dim: Color): AnnotatedString {
    val ahead = dim.copy(alpha = 0.35f)
    return buildAnnotatedString {
        line.words.forEach { w ->
            val p = wordProgress(w, positionMs)
            when {
                // Separator "words" — see buildWordLine.
                w.text.isBlank() -> append(w.text)
                // The one word doing per-character work. Each letter takes its
                // slice of the word's duration, and that slice is the leading
                // edge of a brush scoped to the letter itself.
                p > 0f && p < 1f -> {
                    val n = w.text.length
                    val e = smoothstep(p)
                    w.text.forEachIndexed { i, ch ->
                        if (ch.isWhitespace()) {
                            append(ch)
                        } else {
                            val ce = smoothstep(((p - i.toFloat() / n) * n).coerceIn(0f, 1f))
                            withStyle(
                                if (ce >= 1f) {
                                    spanOf(weight = FontWeight.Medium, color = accent)
                                } else {
                                    spanOf(
                                        weight = FontWeight.Black,
                                        brush = leadingEdge(accent, ahead, ce, edge = 0.10f),
                                        shadow = Shadow(
                                            accent.copy(alpha = 0.16f + 0.30f * ce * e),
                                            Offset.Zero,
                                            4f + 6f * ce * e
                                        )
                                    )
                                }
                            ) { append(ch) }
                        }
                    }
                }
                p >= 1f -> withStyle(spanOf(weight = FontWeight.Medium, color = accent)) { append(w.text) }
                else -> withStyle(spanOf(weight = FontWeight.Normal, color = ahead)) { append(w.text) }
            }
            spaceAfter(w)
        }
    }
}

/**
 * FADE — the signature axis is DISTANCE, not time. Future words fall off in
 * steps away from the frontier word, losing both alpha and a weight step per
 * step, so the line reads as a horizon. The current word eases its own alpha in
 * over its duration, and there is no afterimage behind the singer.
 *
 * Axes: alpha 4 buckets (0.46 → 0.37 → 0.28 → 0.16 by distance, plus the
 * active word's 0.45→1.0 sweep and 1.0 passed), weight ladder SemiBold →
 * Medium → Light by distance with the active word at Black, shadow on the active
 * word only, scaling to zero.
 */
private fun fadeLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color): AnnotatedString {
    val frontier = line.words.indexOfLast { it.startMs <= positionMs }
    return buildWordLine(line, positionMs) { i, _, p ->
        val e = smoothstep(p)
        when {
            p >= 1f -> spanOf(weight = FontWeight.Medium, color = accent)
            p > 0f -> spanOf(
                weight = FontWeight.Black,
                color = accent.copy(alpha = 0.45f + 0.55f * e),
                shadow = Shadow(accent.copy(alpha = 0.30f * e), Offset.Zero, 6f * e)
            )
            else -> {
                val d = (i - frontier - 1).coerceAtLeast(0)
                spanOf(
                    weight = when (d) {
                        0 -> FontWeight.SemiBold
                        1 -> FontWeight.Medium
                        else -> FontWeight.Light
                    },
                    color = dim.copy(alpha = (0.46f - 0.09f * d).coerceAtLeast(0.16f))
                )
            }
        }
    }
}

/**
 * GLOW — a halo that LEADS the fill: the shadow term runs ahead of the fill
 * progress, so the light arrives at a word before the word is full, and it
 * breathes on a 1.6s cycle driven by the playback clock (so it freezes when
 * paused). Words behind keep a soft afterimage that never quite goes away.
 *
 * Axes: alpha 3 buckets (0.35 future / 0.45→1.0 brightness ramp on the active
 * word / 1.0 passed), weight ladder Medium → Black → Bold, a 0.30/12f
 * afterimage on every passed word and a breath-modulated halo on the active one.
 */
private fun glowLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color): AnnotatedString {
    val ahead = dim.copy(alpha = 0.5f)
    val breath = (sin((positionMs % 1600L) / 1600f * 2f * PI.toFloat()) * 0.5f + 0.5f)
    return buildWordLine(line, positionMs) { _, _, p ->
        val e = smoothstep(p)
        when {
            p >= 1f -> spanOf(
                weight = FontWeight.Bold,
                color = accent,
                shadow = Shadow(accent.copy(alpha = 0.30f), Offset.Zero, 12f)
            )
            p > 0f -> {
                // Halo runs ahead of the fill: it is full before the word is.
                val lead = (e * 1.25f).coerceAtMost(1f)
                spanOf(
                    weight = FontWeight.Black,
                    brush = leadingEdge(accent, ahead, e, edge = 0.32f),
                    shadow = Shadow(
                        color = accent.copy(alpha = (0.35f + 0.45f * lead) * (0.72f + 0.28f * breath)),
                        offset = Offset.Zero,
                        blurRadius = 14f + 20f * lead
                    )
                )
            }
            else -> spanOf(weight = FontWeight.Medium, color = dim.copy(alpha = 0.35f))
        }
    }
}

/**
 * SLIDE — a short line entrance plus a rising shadow on the word being sung.
 * The actual translation lives on the line container (SyncedList), so it works
 * even when the provider only gave line timings. The word treatment keeps the
 * active word visibly ahead of the one it is replacing.
 */
private fun slideLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color) =
    buildWordLine(line, positionMs) { _, _, p ->
        val e = smoothstep(p)
        when {
            p >= 1f -> spanOf(weight = FontWeight.Bold, color = accent)
            p > 0f -> spanOf(
                weight = FontWeight.Black,
                brush = leadingEdge(accent, dim.copy(alpha = 0.38f), e, edge = 0.16f),
                shadow = Shadow(
                    accent.copy(alpha = 0.30f * e),
                    Offset(0f, -2.4f * e),
                    5f + 7f * e
                )
            )
            else -> spanOf(weight = FontWeight.Medium, color = dim.copy(alpha = 0.32f))
        }
    }

/**
 * VIVI — the fluid style. A moving highlight runs through the active word, and
 * the shadow breathes with playback time instead of with the word progress, so
 * consecutive words feel connected rather than separately stamped.
 */
private fun viviLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color): AnnotatedString {
    val ahead = dim.copy(alpha = 0.30f)
    return buildWordLine(line, positionMs) { i, _, p ->
        val e = smoothstep(p)
        val shimmer = (sin(positionMs / 620f + i * 0.85f) * 0.5f + 0.5f)
        when {
            p >= 1f -> spanOf(
                weight = FontWeight.ExtraBold,
                color = accent,
                shadow = Shadow(accent.copy(alpha = 0.26f), Offset.Zero, 7f)
            )
            p > 0f -> spanOf(
                weight = FontWeight.ExtraBold,
                brush = leadingEdge(accent, ahead, e, edge = 0.13f),
                shadow = Shadow(
                    accent.copy(alpha = 0.24f + 0.24f * shimmer),
                    Offset(0f, 1.2f * e),
                    9f + 8f * shimmer
                )
            )
            else -> spanOf(weight = FontWeight.Medium, color = ahead)
        }
    }
}

/**
 * LYRICS_V2 — the quieter liquid fill. It uses the same word-local brush as
 * Apple/Glow but a narrower front edge and a trailing shadow, which reads as a
 * single slow wash across the line instead of a sequence of pops.
 */
private fun lyricsV2Line(line: LyricLine, positionMs: Long, accent: Color, dim: Color): AnnotatedString {
    val ahead = dim.copy(alpha = 0.34f)
    return buildWordLine(line, positionMs) { _, _, p ->
        val e = smoothstep(p)
        when {
            p >= 1f -> spanOf(
                weight = FontWeight.Bold,
                color = accent,
                shadow = Shadow(accent.copy(alpha = 0.20f), Offset(0f, 1f), 5f)
            )
            p > 0f -> spanOf(
                weight = FontWeight.Bold,
                brush = leadingEdge(accent, ahead, e, edge = 0.10f),
                shadow = Shadow(
                    accent.copy(alpha = 0.20f + 0.18f * e),
                    Offset(0f, 1f),
                    7f + 5f * e
                )
            )
            else -> spanOf(weight = FontWeight.Normal, color = ahead)
        }
    }
}

/**
 * METRO — hard ink. Passed words keep a solid offset shadow, the active word is
 * the heaviest weight on the line, and the future sits low-contrast. The sharp
 * zero-blur shadow is the signature that separates it from Glow/Apple.
 */
private fun metroLine(line: LyricLine, positionMs: Long, accent: Color, dim: Color): AnnotatedString {
    val ahead = dim.copy(alpha = 0.30f)
    val ink = BorderBlack.copy(alpha = 0.62f)
    return buildWordLine(line, positionMs) { _, _, p ->
        val e = smoothstep(p)
        when {
            p >= 1f -> spanOf(
                weight = FontWeight.Black,
                color = accent,
                shadow = Shadow(ink, Offset(2f, 2f), 0f)
            )
            p > 0f -> spanOf(
                weight = FontWeight.ExtraBold,
                brush = leadingEdge(accent, ahead, e, edge = 0.07f),
                shadow = Shadow(ink, Offset(2f, 2f), 0f)
            )
            else -> spanOf(weight = FontWeight.SemiBold, color = ahead)
        }
    }
}

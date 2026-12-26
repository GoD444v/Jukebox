package jukebox.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jukebox.music.data.KatePlayerPrefs
import jukebox.music.data.models.LyricHighlight
import jukebox.music.data.models.LyricLine
import jukebox.music.data.models.LyricWord
import androidx.compose.material.icons.filled.Sync
import jukebox.music.data.lyrics.AiLyricsTranslator
import jukebox.music.data.lyrics.LyricsProviderState
import jukebox.music.data.models.LyricsPosition
import jukebox.music.data.models.LyricsStyleStore
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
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
    plainInk: Color? = null,
    // Expanded hosts only: keep the sung line at the vertical centre of the
    // lyrics viewport instead of a couple of rows below its top. Expanded
    // hosts pass true unconditionally (centred with auto-hide on or off);
    // false keeps the classic top-anchored follow in the card host.
    centerActiveLine: Boolean = false,
    // Where the sung line sits in the viewport (0.5 = dead centre). The
    // fullscreen host passes ~0.35 so the line stays at the same screen
    // height as in the inline player hero instead of jumping to mid-screen.
    centerFraction: Float = 0.5f,
    // Laya-style provider switch: tapping "Lyrics by …" opens the picker.
    onProviderPicked: ((String) -> Unit)? = null
) {
    val glassOn = glassEnabled()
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
        if (!plain && !glassOn) {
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
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(20.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(20.dp))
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
                    onProviderPicked = onProviderPicked,
                    modernStyle = modernStyle,
                    ink = ink,
                    position = position,
                    appleBlur = LyricsStyleStore.getAppleBlur(context),
                    standardBlur = LyricsStyleStore.getStandardBlur(context),
                    autoScrollPref = LyricsStyleStore.getAutoScroll(context),
                    centerFraction = centerFraction,
                    wordColorOverride = LyricsStyleStore.getCustomColor(context)?.let { Color(it) },
                    centerActiveLine = centerActiveLine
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
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50.dp)) else Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)))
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

/**
 * Laya's instrumental-break dots: three dots lighting in turn across the
 * break, so a long one reads as time running down. The row itself swells
 * open only while the break is playing — collapsed to zero height the rest
 * of the time, so upcoming breaks leave no dead space in the list.
 * The swell is position-based, not index-based: the row only opens once
 * the playhead is actually inside the gap (past the sung line's last word),
 * never while that line is still being sung.
 */
@Composable
private fun InstrumentalDots(
    color: Color,
    startMs: Long,
    endMs: Long,
    vm: PlayerViewModel
) {
    val motion = rememberMotionEnabled()
    // Position read lives here: recomposes these three dots at tick rate,
    // nothing above this row.
    val offsetMs = jukebox.music.data.AppSettings.effectiveLyricsOffsetMs(vm.currentVideoId)
    val posMs = vm.positionMs + offsetMs
    val inGap = posMs in startMs until endMs
    val through = if (inGap) {
        val span = (endMs - startMs).coerceAtLeast(1L)
        ((posMs - startMs).toFloat() / span).coerceIn(0f, 1f)
    } else {
        0f
    }
    val swell by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (inGap) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (!motion) 0 else if (inGap) 400 else 350,
            easing = FastOutSlowInEasing
        ),
        label = "gapSwell"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height((56 * swell).dp)
            .clipToBounds(),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .graphicsLayer {
                    val grow = 0.76f + 0.24f * swell
                    scaleX = grow
                    scaleY = grow
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    alpha = swell
                },
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            repeat(3) { index ->
                val lit = (through * 3f - index).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(color.copy(alpha = 0.25f + 0.75f * lit))
                )
            }
        }
    }
}

/**
 * Provider picker (Laya's LyricsProviderSheet row-for-row, in Jukebox's
 * ChunkyWindow shell): every registry provider in priority order with the
 * state the automatic lyrics race already recorded for it — FOUND rows
 * switch instantly from the race's own answers, FETCHING/NOT_FETCHED rows
 * fetch on tap, NOT_FOUND rows cannot be requested twice. Opening the
 * picker never re-probes. Shared by the lyrics header tap and the player
 * overflow row.
 */
/**
 * Per-song custom lyrics editor (Echo's SongEditorDialog lyrics section,
 * sized down to the player's overflow): the text field starts from the
 * saved custom lyrics, or the fetched plain lyrics when none exist. Save
 * stores it on device (blank clears the override); Reset drops the custom
 * text and refetches from providers. Lines may carry [mm:ss.xx] stamps.
 */
@Composable
internal fun EditLyricsDialog(
    initialText: String,
    hasCustom: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onReset: () -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    jukebox.music.ui.components.ChunkyWindow(
        title = "Edit lyrics",
        onDismissRequest = onDismiss,
        scrollContent = true,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Saved on this device for this song only. Lines may start with [mm:ss.xx] timestamps; plain lines are spread across the song.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Lyrics") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 320.dp),
                minLines = 6
            )
            Spacer(modifier = Modifier.height(14.dp))
            jukebox.music.ui.components.ChunkyAction(
                label = "Save lyrics",
                onClick = { onSave(text) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (hasCustom) {
                    TextButton(onClick = onReset) { Text("Reset to provider lyrics") }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    }
}

@Composable
internal fun LyricsProviderPickerDialog(
    currentProviderLabel: String?,
    onPick: (String) -> Unit,
    onFetch: (String) -> Unit,
    onDismiss: () -> Unit,
    hasOverride: Boolean = false,
    onReset: (() -> Unit)? = null,
    states: Map<String, LyricsProviderState> = emptyMap(),
) {
    val providers = remember {
        jukebox.music.data.lyrics.LyricsProviderRegistry.orderedAll().filterNot { it.hidden }
    }
    // A manual fetch must not close the sheet: Laya keeps it open and only
    // dismisses once the tapped provider actually becomes the current one, so
    // a miss can be followed by tapping another provider.
    var pendingFetchId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingFetchId, currentProviderLabel) {
        val pending = pendingFetchId ?: return@LaunchedEffect
        val label = providers.firstOrNull { it.id == pending }?.label
        if (label != null && currentProviderLabel == label) {
            pendingFetchId = null
            onDismiss()
        }
    }
    jukebox.music.ui.components.ChunkyWindow(
        title = "Lyrics provider",
        onDismissRequest = onDismiss,
        // The window owns the scroll (height-capped content column), like
        // Laya's drawer: nested scroll containers inside a wrap-content
        // dialog either collapse or stretch past the screen.
        scrollContent = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (hasOverride && onReset != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        .clickable {
                            onReset()
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Reset to Auto",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "Best match",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    )
                }
            }
            providers.forEach { provider ->
                val rowState = states[provider.id] ?: LyricsProviderState.NOT_FETCHED
                LyricsProviderRow(
                    label = provider.label,
                    state = rowState,
                    current = provider.label == currentProviderLabel,
                    onClick = {
                        when {
                            // Found: instant switch, Laya closes here.
                            rowState == LyricsProviderState.FOUND -> {
                                pendingFetchId = null
                                onPick(provider.id)
                                onDismiss()
                            }
                            // Never fetched: start this provider's request and
                            // keep the window open (see pendingFetchId).
                            rowState == LyricsProviderState.NOT_FETCHED -> {
                                pendingFetchId = provider.id
                                onFetch(provider.id)
                            }
                            else -> Unit
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricsProviderRow(
    label: String,
    state: LyricsProviderState,
    current: Boolean,
    onClick: () -> Unit,
) {
    // A row that is still fetching (automatic race or a manual request)
    // is not tappable: it would just re-enter the same request.
    val enabled = !current && state != LyricsProviderState.NOT_FOUND &&
        state != LyricsProviderState.FETCHING
    val status = when {
        current -> "Current provider"
        state == LyricsProviderState.FOUND -> "Lyrics found. Tap to use"
        state == LyricsProviderState.NOT_FOUND -> "Lyrics not found"
        state == LyricsProviderState.FETCHING -> "Fetching…"
        else -> "Tap to fetch"
    }
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ink.copy(alpha = if (current) 0.10f else 0.05f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = if (current) 0.16f else 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state == LyricsProviderState.FETCHING && !current -> CircularProgressIndicator(
                    color = ink.copy(alpha = 0.8f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
                current || state == LyricsProviderState.FOUND -> Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = ink.copy(alpha = if (current) 1f else 0.75f),
                    modifier = Modifier.size(21.dp),
                )
                state == LyricsProviderState.NOT_FOUND -> Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = ink.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = ink.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = ink.copy(alpha = if (current) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = status,
                style = MaterialTheme.typography.labelMedium,
                color = ink.copy(alpha = if (current) 0.7f else 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    onProviderPicked: ((String) -> Unit)? = null,
    modernStyle: Boolean = false,
    ink: Color = Color.White,
    position: LyricsPosition = LyricsPosition.LEFT,
    appleBlur: Boolean = false,
    standardBlur: Boolean = false,
    autoScrollPref: Boolean = true,
    centerActiveLine: Boolean = false,
    centerFraction: Float = 0.5f,
    wordColorOverride: Color? = null
) {
    val glassOn = glassEnabled()
    // Fresh scroll/follow state per song's lyrics (not inherited pauses).
    val listState = remember(lines) { androidx.compose.foundation.lazy.LazyListState() }
    val motion = rememberMotionEnabled()

    // Keep the sung line visible: scroll so it sits a couple of rows below the top.
    // Dragging the list pauses the follow (Echo behaviour); the resume pill
    // below re-enables it. The setting only gates whether following exists.
    var autoScrollPaused by rememberSaveable { mutableStateOf(false) }
    var showProviderPicker by remember { mutableStateOf(false) }
    LaunchedEffect(lines) { autoScrollPaused = false }
    // Keyed on the pause flag too: tapping Re-sync re-runs this and scrolls
    // to the current line immediately, instead of waiting for the next line.
    // Keyed on centerActiveLine as well, so toggling auto-hide in Settings
    // re-centres (or un-centres) the sung line without waiting for the next
    // line change. Centred targets the line itself (+1 when the provider
    // header occupies list item 0); the classic follow keeps activeIndex-2.
    val hasProviderHeader = provider.isNotBlank()
    LaunchedEffect(activeIndex, autoScrollPaused, autoScrollPref, centerActiveLine) {
        if (activeIndex >= 0 && autoScrollPref && !autoScrollPaused) {
            val target = if (centerActiveLine) {
                activeIndex + if (hasProviderHeader) 1 else 0
            } else {
                (activeIndex - 2).coerceAtLeast(0)
            }
            listState.animateScrollToItem(target.coerceAtLeast(0))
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

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    // Centred follow: half the viewport as top/bottom content padding puts
    // the scrolled-to item's top edge at the viewport's midline (less a
    // nominal half-line, 24dp, so its first text row sits on the centre).
    // Both ends get the padding, so the first and last lines centre too
    // instead of clamping to an edge. Only expanded hosts centre; the
    // classic card keeps its top-anchored padding-free list.
    val centerPadding =
        if (centerActiveLine) (maxHeight * centerFraction.coerceIn(0.15f, 0.85f) - 24.dp).coerceAtLeast(0.dp) else 0.dp
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (expanded) Modifier.fillMaxSize() else Modifier.heightIn(max = 396.dp))
            .userDragNotifier {
                autoScrollPaused = true
                onUserDrag?.invoke()
            },
        contentPadding = PaddingValues(top = centerPadding, bottom = centerPadding),
        horizontalAlignment = lineAlign
    ) {
        if (provider.isNotBlank()) {
            item {
                Text(
                    text = "Lyrics by $provider",
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.6f),
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .then(
                            if (onProviderPicked != null) {
                                Modifier.clickable { showProviderPicker = true }
                            } else {
                                Modifier
                            }
                        )
                )
            }
        }
        itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
            // Instrumental break after this line (shared with the dots row
            // below): silent span before the next sung line. The position
            // read is short-circuited to the active item only, so just one
            // row ticks — the one ActiveLine already recomposes at 30fps.
            val nextSungLine = lines.drop(i + 1).firstOrNull { it.text.isNotBlank() }
            val nextEntryLine = lines.getOrNull(i + 1)
            val breakStartMs = when {
                line.text.isBlank() -> line.timeMs
                line.words.isNotEmpty() -> line.words.last().endMs
                nextEntryLine != null && nextEntryLine.text.isBlank() -> nextEntryLine.timeMs
                // Plain line-timed providers carry no line ends (Laya
                // normalizes every provider to start+end lines, which is
                // why its dots work everywhere): estimate the singing
                // duration from the line length instead of a flat guess.
                else -> line.timeMs +
                    (line.text.length * 110L).coerceIn(1800L, 5500L)
            }
            val hasBreakAfter = nextSungLine != null &&
                nextSungLine.timeMs - breakStartMs > 2000L
            val inGapAfter = hasBreakAfter && i == activeIndex &&
                (vm.positionMs +
                    jukebox.music.data.AppSettings.effectiveLyricsOffsetMs(vm.currentVideoId)
                    ) in breakStartMs until nextSungLine!!.timeMs
            // During the break the sung line dims (it is done) and the dots
            // row below becomes the active element — Laya's handover.
            val active = i == activeIndex && !inGapAfter
            // Alpha/blur falloff keys off this, not the VM index: during the
            // gap the line reads as "past" (one step back), matching Laya.
            val itemActiveIndex = if (inGapAfter) activeIndex - 1 else activeIndex
            val seekTarget = (line.timeMs -
                jukebox.music.data.AppSettings.effectiveLyricsOffsetMs(vm.currentVideoId))
                .coerceAtLeast(0L)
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
                    itemActiveIndex >= 0 && i > itemActiveIndex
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
            // Kate soften: distance-graded blur + fade on top of the style blur.
            val softenDist = if (itemActiveIndex >= 0) kotlin.math.abs(i - itemActiveIndex) else 0
            val softenBlur = if (KatePlayerPrefs.lyricsSoftenLines && !active && activeIndex >= 0) {
                (softenDist * 1.4f).coerceAtMost(5f).dp
            } else 0.dp
            val softenModifier = if (KatePlayerPrefs.lyricsSoftenLines && !active && activeIndex >= 0) {
                Modifier.graphicsLayer { alpha = (1f - softenDist * 0.06f).coerceAtLeast(0.55f) }
            } else Modifier
            val animatedBlur by androidx.compose.animation.core.animateDpAsState(
                targetValue = maxOf(targetBlur, softenBlur),
                animationSpec = tween(360, easing = FastOutSlowInEasing),
                label = "lineBlur"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(slideModifier)
                    .then(softenModifier)
                    .then(
                        if (animatedBlur > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(animatedBlur, BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier
                        }
                    ),
                horizontalAlignment = lineAlign
            ) {
                // Intro break: dots above the first line while the intro
                // plays (active until the first line is reached).
                if (i == 0 && line.timeMs > 5000L) {
                    InstrumentalDots(
                        color = if (modernStyle) ink else accent,
                        startMs = 0L,
                        endMs = line.timeMs,
                        vm = vm
                    )
                }
                // The reading sits ABOVE the English rather than between it and the
                // original: the ask was one sub-line sitting "just above" the line it
                // explains, so anything added later stacks on top of that instead of
                // pushing it away. Only Korean lines have one.
                if (!modernStyle && line.romanized.isNotEmpty()) {
                    if (active && line.words.isNotEmpty()) {
                        RomanizedWordLine(
                            vm = vm, line = line, fill = accent, dim = dim,
                            fontSize = 13.sp, textAlign = textAlign,
                            onSeek = { onSeek(seekTarget) }, pad = linePad
                        )
                    } else {
                    Text(
                        line.romanized,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        textAlign = textAlign,
                        // Dimmer than the English below it: this is a pronunciation
                        // hint, not the meaning, and the original has to stay the
                        // thing the eye lands on.
                        color = dim.copy(alpha = if (active) 0.85f else 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(seekTarget) }
                            .padding(horizontal = linePad, vertical = 1.dp)
                    )
                    }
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
                            ink.copy(alpha = modernLineAlpha(i, itemActiveIndex) * 0.85f)
                        } else {
                            dim.copy(alpha = if (active) 0.72f else 0.42f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(seekTarget) }
                            .padding(horizontal = linePad, vertical = 2.dp)
                    )
                }
                if (!active && KatePlayerPrefs.lyricsLineSweep && line.words.isNotEmpty()) {
                    // Kate line sweep: upcoming/past lines fill word by word as
                    // their window passes (position read scoped to this line).
                    SweepLine(
                        vm = vm, line = line,
                        filled = if (modernStyle) ink.copy(alpha = modernLineAlpha(i, itemActiveIndex)) else accent,
                        unfilled = if (modernStyle) ink.copy(alpha = modernLineAlpha(i, itemActiveIndex) * 0.45f) else dim,
                        modern = modernStyle, textAlign = textAlign,
                        onSeek = { onSeek(seekTarget) }
                    )
                } else if (!active) {
                    // Static text. Reads no playback state, so it never recomposes
                    // while the song plays. Non-active lines do no per-word work at
                    // all — a line is a single plain Text until it is the sung one.
                    Text(
                        line.text,
                        fontWeight = if (modernStyle) FontWeight.Bold else FontWeight.Normal,
                        fontSize = if (modernStyle) 26.sp else 16.sp,
                        lineHeight = if (modernStyle) 36.sp else 26.sp,
                        textAlign = textAlign,
                        color = if (modernStyle) ink.copy(alpha = modernLineAlpha(i, itemActiveIndex)) else dim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(seekTarget) }
                            .padding(horizontal = linePad, vertical = 6.dp)
                    )
                } else {
                    ActiveLine(
                        vm = vm, line = line, style = style, accent = accent, dim = dim,
                        modernStyle = modernStyle, ink = ink, textAlign = textAlign,
                        wordColorOverride = wordColorOverride,
                        onSeek = { onSeek(seekTarget) }
                    )
                }
                // Modern page: pronunciation/translation sit BELOW the line
                // (Echo's placement), Jukebox page keeps them above.
                if (modernStyle && line.romanized.isNotEmpty()) {
                    if (active && line.words.isNotEmpty()) {
                        RomanizedWordLine(
                            vm = vm, line = line, fill = ink, dim = ink.copy(alpha = 0.5f),
                            fontSize = 16.sp, textAlign = textAlign,
                            onSeek = { onSeek(seekTarget) }, pad = linePad
                        )
                    } else {
                    Text(
                        line.romanized,
                        fontWeight = FontWeight.Normal,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        textAlign = textAlign,
                        color = ink.copy(alpha = modernLineAlpha(i, itemActiveIndex) * 0.95f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(seekTarget) }
                            .padding(horizontal = linePad, vertical = 1.dp)
                    )
                    }
                }
                if (modernStyle && line.translation.isNotEmpty()) {
                    Text(
                        line.translation,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = if (active) 18.sp else 16.sp,
                        lineHeight = if (active) 20.sp else 18.sp,
                        textAlign = textAlign,
                        color = ink.copy(alpha = modernLineAlpha(i, itemActiveIndex) * 0.85f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(seekTarget) }
                            .padding(horizontal = linePad, vertical = 2.dp)
                    )
                }
                // Instrumental break dots (gap measured above, shared with
                // the dimming handover): the row swells open only while the
                // playhead is inside the silent span.
                if (hasBreakAfter) {
                    InstrumentalDots(
                        color = if (modernStyle) ink else accent,
                        startMs = breakStartMs,
                        endMs = nextSungLine!!.timeMs,
                        vm = vm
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
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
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
    if (showProviderPicker) {
        LyricsProviderPickerDialog(
            currentProviderLabel = provider,
            onPick = { id -> onProviderPicked?.invoke(id) },
            onFetch = { id -> vm.applyLyricsProviderOverride(id) },
            onDismiss = { showProviderPicker = false },
            hasOverride = vm.lyricsProviderOverride != null,
            onReset = { vm.clearLyricsProviderOverride() },
            states = vm.lyricsProviderStates
        )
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
/** Kate word styles rendered per-word (scale/offset/background), not spans. */
private val WORD_FX_STYLES = setOf(
    LyricHighlight.POP,
    LyricHighlight.HIGHLIGHTER,
    LyricHighlight.PILL,
    LyricHighlight.REVEAL,
    LyricHighlight.WAVE,
    LyricHighlight.STRETCH,
    LyricHighlight.FOCUS
)

private fun fxSmooth(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

/**
 * Per-word effect line (Kate WordStyles adapted): each word is its own Text,
 * so scale/translation/background effects apply per word. Costs one layout
 * per word — only the sung line pays it, same as the span builders.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordFxLine(
    vm: PlayerViewModel,
    line: LyricLine,
    style: LyricHighlight,
    fill: Color,
    dim: Color,
    modern: Boolean,
    textAlign: TextAlign,
    onSeek: () -> Unit
) {
    val positionMs = vm.lyricsPositionMs
    val words = line.words
    val fontSize = if (modern) 30.sp else 22.sp
    val lineHeight = if (modern) 40.sp else 30.sp
    val fontWeight = if (modern) FontWeight.Bold else FontWeight.Black
    val currentIdx = words.indexOfLast { it.startMs <= positionMs }
    // Fractional word cursor for WAVE (Kate waveCursor).
    val cursor = if (currentIdx < 0) -2f else {
        val w = words[currentIdx]
        val nextStart = if (currentIdx == words.lastIndex) maxOf(w.endMs, w.startMs) + 450L
            else words[currentIdx + 1].startMs
        val frac = ((positionMs - w.startMs).toFloat() / maxOf(nextStart - w.startMs, 1L).toFloat())
            .coerceIn(0f, 1f)
        currentIdx + frac * (if (currentIdx == words.lastIndex) 3f else 1f)
    }
    val arrangement = if (textAlign == TextAlign.Center) Arrangement.Center
        else if (textAlign == TextAlign.End) Arrangement.End else Arrangement.Start
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSeek() }
            .padding(horizontal = if (modern) 2.dp else 20.dp, vertical = 6.dp),
        horizontalArrangement = arrangement
    ) {
        words.forEachIndexed { index, word ->
            val since = (positionMs - word.startMs).toFloat()
            val after = (positionMs - word.endMs).toFloat()
            val duration = maxOf(word.endMs - word.startMs, 1L).toFloat()
            val progress = (since / duration).coerceIn(0f, 1f)
            val sung = since >= 0f
            var scaleX = 1f
            var scaleY = 1f
            var dy = 0f
            var wordAlpha = 1f
            var bg: Color = Color.Transparent
            when (style) {
                LyricHighlight.POP -> {
                    val up = fxSmooth(since / 140f)
                    val bump = up * (1f - fxSmooth(after / 380f))
                    scaleX = 1f + 0.10f * bump
                    scaleY = scaleX
                    dy = -30f * 0.10f * bump
                }
                LyricHighlight.REVEAL -> {
                    val revealed = fxSmooth(since / 220f)
                    dy = (1f - revealed) * 30f * 0.25f
                    wordAlpha = if (since < 0f) 0.35f else 0.1f + 0.9f * revealed
                }
                LyricHighlight.WAVE -> {
                    val distance = index - cursor
                    val lift = kotlin.math.exp(-(distance * distance) / 0.98f)
                    dy = -30f * 0.2f * lift
                }
                LyricHighlight.STRETCH -> {
                    val grow = 0.03f + 0.12f * (((duration - 350f) / 1650f).coerceIn(0f, 1f))
                    scaleX = 1f + grow * fxSmooth(progress) * (1f - fxSmooth(after / 420f))
                }
                LyricHighlight.FOCUS -> {
                    val focus = fxSmooth((since + 200f) / 260f)
                    val bump = fxSmooth(since / 120f) * (1f - fxSmooth(after / 300f))
                    scaleX = (0.9f + 0.1f * focus + 0.05f * bump)
                    scaleY = scaleX
                    wordAlpha = 0.55f + 0.45f * focus
                }
                LyricHighlight.HIGHLIGHTER -> {
                    if (sung) bg = fill.copy(alpha = 0.30f * progress)
                }
                LyricHighlight.PILL -> {
                    if (index == maxOf(currentIdx, 0) && currentIdx >= 0) {
                        bg = fill.copy(alpha = 0.26f)
                    }
                }
                else -> Unit
            }
            val bgModifier = if (bg != Color.Transparent) {
                Modifier
                    .background(bg, RoundedCornerShape(8.dp))
                    .padding(horizontal = 4.dp)
            } else Modifier
            Text(
                text = word.text + if (word.spaceAfter) " " else "",
                fontWeight = fontWeight,
                fontSize = fontSize,
                lineHeight = lineHeight,
                color = if (sung) fill else dim.copy(alpha = dim.alpha * wordAlpha),
                modifier = Modifier
                    .graphicsLayer {
                        this.scaleX = scaleX
                        this.scaleY = scaleY
                        translationY = dy
                        alpha = wordAlpha
                    }
                    .then(bgModifier)
            )
        }
    }
}

/**
 * Romanized reading synced word-by-word with the sung line: each romanized
 * token inherits the timing of the proportionally corresponding original
 * word and lights up as it is sung. Brighter than the old static dim text.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RomanizedWordLine(
    vm: PlayerViewModel,
    line: LyricLine,
    fill: androidx.compose.ui.graphics.Color,
    dim: androidx.compose.ui.graphics.Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    textAlign: TextAlign,
    onSeek: () -> Unit,
    pad: androidx.compose.ui.unit.Dp = 20.dp
) {
    val positionMs = vm.lyricsPositionMs
    val tokens = line.romanized.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty() || line.words.isEmpty()) return
    val arrangement = if (textAlign == TextAlign.Center) Arrangement.Center
        else if (textAlign == TextAlign.End) Arrangement.End else Arrangement.Start
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSeek() }
            .padding(horizontal = pad, vertical = 1.dp),
        horizontalArrangement = arrangement
    ) {
        tokens.forEachIndexed { idx, token ->
            val srcIdx = (idx * line.words.size / tokens.size).coerceIn(0, line.words.lastIndex)
            val sung = positionMs >= line.words[srcIdx].startMs
            Text(
                text = token + " ",
                fontWeight = FontWeight.Normal,
                fontSize = fontSize,
                color = if (sung) fill else dim.copy(alpha = 0.55f)
            )
        }
    }
}

/** Kate line sweep for non-active lines: words light up as their window passes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SweepLine(
    vm: PlayerViewModel,
    line: LyricLine,
    filled: Color,
    unfilled: Color,
    modern: Boolean,
    textAlign: TextAlign,
    onSeek: () -> Unit
) {
    // Quantised to 200ms buckets so visible lines recompose ~5x/s, not 30x/s.
    val positionMs = (vm.lyricsPositionMs / 200L) * 200L
    val arrangement = if (textAlign == TextAlign.Center) Arrangement.Center
        else if (textAlign == TextAlign.End) Arrangement.End else Arrangement.Start
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSeek() }
            .padding(horizontal = if (modern) 2.dp else 20.dp, vertical = 6.dp),
        horizontalArrangement = arrangement
    ) {
        line.words.forEach { word ->
            Text(
                text = word.text + if (word.spaceAfter) " " else "",
                fontWeight = if (modern) FontWeight.Bold else FontWeight.Normal,
                fontSize = if (modern) 26.sp else 16.sp,
                lineHeight = if (modern) 36.sp else 26.sp,
                color = if (word.startMs <= positionMs) filled else unfilled
            )
        }
    }
}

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
    textAlign: TextAlign = TextAlign.Center,
    wordColorOverride: Color? = null
) {
    // Echo page: same layout/fade as plain Echo, but the active line still
    // takes the selected highlight style — Echo's own lyrics renderer applies
    // its animation style to the current line over plain fading neighbours,
    // it does not flatten every style to one look. Accent hues become the
    // Echo ink (white over the gradient, Nothing ink on the flat canvas).
    if (modernStyle) {
        // A user-picked word colour wins over the modern ink (previously the
        // picker appeared dead in Modern style because ink always overrode it).
        val modernFill = wordColorOverride ?: ink
        if (line.words.isEmpty() || style == LyricHighlight.NONE) {
            Text(
                line.text,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 42.sp,
                textAlign = textAlign,
                color = modernFill,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek() }
                    .padding(horizontal = 2.dp, vertical = 6.dp)
            )
            return
        }
        if (style in WORD_FX_STYLES) {
            WordFxLine(vm, line, style, fill = modernFill, dim = modernFill.copy(alpha = 0.45f),
                modern = true, textAlign = textAlign, onSeek = onSeek)
            return
        }
        val echoPositionMs = vm.lyricsPositionMs
        val echoText = when (style) {
            LyricHighlight.NONE -> karaokeLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.KARAOKE -> karaokeLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.APPLE -> appleLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.APPLE_V2 -> appleV2Line(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.FADE -> fadeLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.GLOW -> glowLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.SLIDE -> slideLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.VIVI -> viviLine(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.LYRICS_V2 -> lyricsV2Line(line, echoPositionMs, modernFill, modernFill)
            LyricHighlight.METRO_LYRICS -> metroLine(line, echoPositionMs, modernFill, modernFill)
            else -> karaokeLine(line, echoPositionMs, modernFill, modernFill)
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
    if (style in WORD_FX_STYLES) {
        WordFxLine(vm, line, style, fill = accent, dim = dim,
            modern = false, textAlign = textAlign, onSeek = onSeek)
        return
    }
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
        else -> karaokeLine(line, positionMs, accent, dim)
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

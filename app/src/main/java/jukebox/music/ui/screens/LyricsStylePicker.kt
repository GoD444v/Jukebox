package jukebox.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.runtime.collectAsState
import jukebox.music.data.AppSettings
import jukebox.music.data.models.LyricHighlight
import jukebox.music.data.models.LyricsPageStyle
import jukebox.music.data.models.LyricsPosition
import jukebox.music.data.models.LyricsStyleStore
import jukebox.music.ui.components.ChunkyAction
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.components.ChunkyWindow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import jukebox.music.data.lyrics.AiLyricsTranslator
import jukebox.music.data.lyrics.LyricsProviderRegistry
import jukebox.music.ui.theme.BorderBlack

internal val ModeLabels = listOf(
    LyricHighlight.NONE to "None",
    LyricHighlight.FADE to "Fade",
    LyricHighlight.GLOW to "Glow",
    LyricHighlight.SLIDE to "Slide",
    LyricHighlight.KARAOKE to "Karaoke",
    LyricHighlight.APPLE to "Apple Music",
    LyricHighlight.APPLE_V2 to "Apple Music V2 (Letter by Letter)",
    LyricHighlight.VIVI to "Vivi Music (Fluid)",
    LyricHighlight.LYRICS_V2 to "Lyrics V2 (Fluid)",
    LyricHighlight.METRO_LYRICS to "MetroLyrics",
    LyricHighlight.POP to "Pop",
    LyricHighlight.HIGHLIGHTER to "Highlighter",
    LyricHighlight.PILL to "Pill",
    LyricHighlight.REVEAL to "Reveal",
    LyricHighlight.WAVE to "Wave",
    LyricHighlight.STRETCH to "Stretch",
    LyricHighlight.FOCUS to "Focus"
)

// Word-highlight palette. Ordering is a deliberate hue sweep, warm to cool
// (red -> orange -> yellow -> greens -> teals -> blues -> indigo -> purple ->
// magenta -> pink), so the wrapped grid reads left-to-right like a colour wheel,
// with the neutrals last. The brand entries are the real theme values from
// ui/theme/Color.kt (SunnyYellow, MintTeal, NeonPink, Cream, AmoledBlack), not
// the near-identical legacy literals this list used to hold - two dots you
// cannot tell apart is a defect in a picker. Hues sit ~20+ degrees apart and
// the greys are spaced by lightness, because the whole point of this row is
// telling the colours apart. Every entry is fully opaque 0xFF: a 0x00 alpha
// would be invisible here and 0 is what LyricsStyleStore reads as "not set".
private val WordSwatches = listOf(
    0xFFE53935.toInt(), // red
    0xFFFF6D00.toInt(), // orange
    0xFFFFDE00.toInt(), // SunnyYellow (brand)
    0xFF9CCC3C.toInt(), // lime
    0xFF43A047.toInt(), // green
    0xFF00E5A0.toInt(), // mint green
    0xFF00FFFF.toInt(), // MintTeal (brand)
    0xFF29B6F6.toInt(), // sky
    0xFF1565C0.toInt(), // blue
    0xFF3949AB.toInt(), // indigo
    0xFF9C27B0.toInt(), // purple
    0xFFFF0080.toInt(), // NeonPink (brand)
    0xFFFF4081.toInt(), // pink
    0xFFFFF6E9.toInt(), // Cream (brand)
    0xFFFFFFFF.toInt(), // white
    0xFFBDBDBD.toInt(), // light grey
    0xFF757575.toInt(), // mid grey
    0xFF000000.toInt()  // AmoledBlack (brand)
)

// The visual half of the old combined Lyrics window: highlight mode + word colour.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsStyleSection() {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    var mode by remember { mutableStateOf(LyricsStyleStore.getMode(context)) }
    var customColor by remember { mutableStateOf(LyricsStyleStore.getCustomColor(context)) }
    var pageStyle by remember { mutableStateOf(LyricsStyleStore.getPageStyle(context)) }
    var autoHide by remember { mutableStateOf(LyricsStyleStore.getAutoHide(context)) }
    var position by remember { mutableStateOf(LyricsStyleStore.getPosition(context)) }
    var appleBlur by remember { mutableStateOf(LyricsStyleStore.getAppleBlur(context)) }
    var standardBlur by remember { mutableStateOf(LyricsStyleStore.getStandardBlur(context)) }
    var autoScroll by remember { mutableStateOf(LyricsStyleStore.getAutoScroll(context)) }
    var hideStatusBar by remember { mutableStateOf(LyricsStyleStore.getHideStatusBar(context)) }
    var highlightOpen by remember { mutableStateOf(false) }
    var customColorOpen by remember { mutableStateOf(false) }
    var customHex by remember { mutableStateOf("") }
    val lyricsOffsetMs by AppSettings.lyricsOffsetMs.state.collectAsState()
    val cardShape = RoundedCornerShape(16.dp)
    val rowShape = RoundedCornerShape(12.dp)
    val wordColor = customColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary

    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .then(if (glassOn) Modifier.lightweightGlassSurface(cardShape) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, cardShape)
        ) {
            // Grit ListItem summary: icon + name + current pick + colour dot.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { customColorOpen = true }
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Lyrics,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lyrics style", fontWeight = FontWeight.Black, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Highlight style · ${ModeLabels.firstOrNull { it.first == mode }?.second ?: mode.name}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(wordColor)
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, CircleShape)
                )
            }
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(BorderBlack))
            // The modes and the swatch grid used to hide behind a popup window; as
            // their own sub-screen they show directly on the page. The page scrolls,
            // so no window cap is needed any more.
            Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Which player the lyrics open in. The player itself (layout,
                // buttons) never changes — only the lyrics area and its backdrop.
                Text("Lyrics page", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                listOf(
                    LyricsPageStyle.JUKEBOX to "Jukebox",
                    LyricsPageStyle.MODERN to "Modern"
                ).forEach { (value, label) ->
                    val selected = pageStyle == value
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .then(if (glassOn && selected) Modifier.lightweightGlassSurface(rowShape, surfaceTint = glassIndicatorTint()) else Modifier.background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    LyricsStyleStore.setPageStyle(context, value)
                                    pageStyle = value
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(18.dp).clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.onPrimary else Color.Transparent)
                                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, fontWeight = FontWeight.Black, fontSize = 14.sp,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (value == LyricsPageStyle.MODERN) "Thumbnail gradient · large fading lines"
                                else "Chunky card · centred lines",
                                fontSize = 11.sp,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
                Text("Lyrics position", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                listOf(
                    LyricsPosition.LEFT to "Left",
                    LyricsPosition.CENTER to "Center",
                    LyricsPosition.RIGHT to "Right"
                ).forEach { (value, label) ->
                    val selected = position == value
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .then(if (glassOn && selected) Modifier.lightweightGlassSurface(rowShape, surfaceTint = glassIndicatorTint()) else Modifier.background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    LyricsStyleStore.setPosition(context, value)
                                    position = value
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(18.dp).clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.onPrimary else Color.Transparent)
                                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(label, fontWeight = FontWeight.Black, fontSize = 14.sp,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }
                // Highlight opens in its own window (like the player-style
                // pickers); this page stays a settings list.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .then(if (glassOn) Modifier.lightweightGlassSurface(rowShape) else Modifier.background(MaterialTheme.colorScheme.surface))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                        .clickable { highlightOpen = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lyrics highlight", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            ModeLabels.firstOrNull { it.first == mode }?.second ?: mode.name,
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
                if (highlightOpen) {
                    ChunkyWindow(
                        title = "Lyrics highlight",
                        onDismissRequest = { highlightOpen = false },
                        scrollContent = true
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModeLabels.forEach { (value, label) ->
                                val selected = mode == value
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(rowShape)
                                        .then(if (glassOn && selected) Modifier.lightweightGlassSurface(rowShape, surfaceTint = glassIndicatorTint()) else Modifier.background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
                                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = {
                                                LyricsStyleStore.setMode(context, value)
                                                mode = value
                                                highlightOpen = false
                                            }
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(18.dp).clip(CircleShape)
                                            .background(if (selected) MaterialTheme.colorScheme.onPrimary else Color.Transparent)
                                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(label, fontWeight = FontWeight.Black, fontSize = 14.sp,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
                Text("Word color", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                // 19 chips at 36dp + 10dp gaps overflows any phone width, so this
                // wraps. It deliberately does NOT scroll on its own any more: two
                // vertical scrolls in one window trap the drag — the grid swallows
                // the gesture and the window stops moving under the finger. The grid
                // takes its natural height and the whole group scrolls instead.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val defaultSelected = customColor == null
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .clip(rowShape)
                            .then(if (glassOn && defaultSelected) Modifier.lightweightGlassSurface(rowShape, surfaceTint = glassIndicatorTint()) else Modifier.background(if (defaultSelected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                            .clickable {
                                LyricsStyleStore.setCustomColor(context, null)
                                customColor = null
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Default", fontWeight = FontWeight.Black, fontSize = 13.sp,
                            color = if (defaultSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                    WordSwatches.forEach { argb ->
                        val selected = customColor == argb
                        val swatch = Color(argb)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(if (glassOn) GlassEdgeWidth else if (selected) 4.dp else 3.dp, if (glassOn) GlassEdgeColor else if (selected) MaterialTheme.colorScheme.primary else BorderBlack, CircleShape)
                                .clickable {
                                    LyricsStyleStore.setCustomColor(context, argb)
                                    customColor = argb
                                }
                        ) {
                            // PaletteDot's check + thicker ring, minus its 55% tint
                            // wash: on a 36dp colour dot that wash would cover the
                            // exact colour the user is trying to judge. Tint the
                            // glyph by luminance so it reads on black and on white.
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = if (swatch.luminance() > 0.5f) BorderBlack else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Transparent)
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, CircleShape)
                            .clickable { customHex = ""; customColorOpen = true }
                    ) {
                        Text("+", fontWeight = FontWeight.Black, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(BorderBlack))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hide status bar in fullscreen", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text("Fullscreen lyrics only · swipe down reveals it", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = hideStatusBar,
                        onCheckedChange = { on ->
                            LyricsStyleStore.setHideStatusBar(context, on)
                            hideStatusBar = on
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
                // Auto-hide applies while lyrics are on, in both page modes:
                // controls fade out after a few seconds, tap/drag brings them back.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-hide controls", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text("While lyrics are on · tap to bring them back", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = autoHide,
                        onCheckedChange = { on ->
                            LyricsStyleStore.setAutoHide(context, on)
                            autoHide = on
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-scroll lyrics", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text("Follow the sung line · dragging pauses it", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = autoScroll,
                        onCheckedChange = { on ->
                            LyricsStyleStore.setAutoScroll(context, on)
                            autoScroll = on
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Apple Music lyrics blur", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text("Blur inactive lines in Apple styles", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = appleBlur,
                        onCheckedChange = { on ->
                            LyricsStyleStore.setAppleBlur(context, on)
                            appleBlur = on
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Standard lyrics blur", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text("Blur inactive lines in other styles", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = standardBlur,
                        onCheckedChange = { on ->
                            LyricsStyleStore.setStandardBlur(context, on)
                            standardBlur = on
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
                // Lyrics timing offset: positive shifts lyrics earlier (audio
                // was ahead of the words). Clamped to ±3000 ms like Echo.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lyrics offset", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "Sync fix if words lag the audio · now ${if (lyricsOffsetMs > 0) "+" else ""}$lyricsOffsetMs ms",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    Text(
                        "−100ms",
                        fontWeight = FontWeight.Black, fontSize = 13.sp,
                        color = if (lyricsOffsetMs <= -3000) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            AppSettings.lyricsOffsetMs.set(
                                (lyricsOffsetMs - 100).coerceIn(-3000, 3000)
                            )
                        }.padding(8.dp)
                    )
                    Text(
                        "+100ms",
                        fontWeight = FontWeight.Black, fontSize = 13.sp,
                        color = if (lyricsOffsetMs >= 3000) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            AppSettings.lyricsOffsetMs.set(
                                (lyricsOffsetMs + 100).coerceIn(-3000, 3000)
                            )
                        }.padding(8.dp)
                    )
                    if (lyricsOffsetMs != 0) {
                        Text(
                            "Reset",
                            fontWeight = FontWeight.Black, fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { AppSettings.lyricsOffsetMs.set(0) }.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
    if (customColorOpen) {
        ChunkyWindow(title = "Custom word color", onDismissRequest = { customColorOpen = false }) {
            Text(
                "Hex colour, e.g. #FF0080 or FF0080.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = customHex,
                onValueChange = { customHex = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            ChunkyAction(
                label = "Apply color",
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                onClick = {
                    val cleaned = customHex.trim().removePrefix("#")
                    val argb = cleaned.toIntOrNull(16)?.let { android.graphics.Color.rgb(
                        android.graphics.Color.red(it), android.graphics.Color.green(it), android.graphics.Color.blue(it)
                    ) }
                    if (cleaned.length == 6 && argb != null) {
                        LyricsStyleStore.setCustomColor(context, argb)
                        customColor = argb
                        customColorOpen = false
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChunkyAction(
                label = "Use theme accent",
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                onClick = {
                    LyricsStyleStore.setCustomColor(context, null)
                    customColor = null
                    customColorOpen = false
                }
            )
        }
    }
}

/**
 * The functional half of the old combined Lyrics window: romanized reading,
 * English translation, and the provider priority list.
 */
@Composable
fun LyricsProvidersSection() {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    var aiProvider by remember { mutableStateOf(LyricsStyleStore.getAiProvider(context)) }
    var aiKey by remember { mutableStateOf(LyricsStyleStore.getAiKey(context)) }
    var aiModel by remember { mutableStateOf(LyricsStyleStore.getAiModel(context)) }
    var aiLang by remember { mutableStateOf(LyricsStyleStore.getAiLang(context)) }
    var aiMode by remember { mutableStateOf(LyricsStyleStore.getAiMode(context)) }
    var aiAuto by remember { mutableStateOf(LyricsStyleStore.getAiAuto(context)) }
    var romanize by remember { mutableStateOf(LyricsStyleStore.getRomanize(context)) }
    var providerOrder by remember { mutableStateOf(LyricsProviderRegistry.orderedAll().map { it.id }) }
    var providerEnabled by remember {
        mutableStateOf(LyricsProviderRegistry.all.associate { it.id to LyricsProviderRegistry.isEnabled(it.id) })
    }
    val cardShape = RoundedCornerShape(16.dp)

    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .then(if (glassOn) Modifier.lightweightGlassSurface(cardShape) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, cardShape)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // The two sub-lines that stack above the original share one labelled
            // group with the provider list below a divider, because they read in the
            // opposite direction to everything above them — and they are listed in
            // the order they are drawn: reading, then English, then the line itself.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Romanized reading", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    // Names the language and where the change lands. A Japanese song
                    // has no reading to show, so without saying "Korean" the empty
                    // result would look like a switch that does nothing.
                    Text("Japanese, Chinese, Korean, Hindi, Punjabi, Cyrillic · from the next song", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = romanize,
                    onCheckedChange = { on ->
                        LyricsStyleStore.setRomanize(context, on)
                        romanize = on
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                        uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                )
            }

            // Per-language romanize toggles (Echo's set; all on by default,
            // Cyrillic by-line + romanize-as-main off by default).
            @Composable
            fun RomanizeLangRow(label: String, key: String, default: Boolean = true) {
                var checked by remember(key) {
                    mutableStateOf(LyricsStyleStore.getRomanizeLang(context, key, default))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Switch(
                        checked = checked,
                        onCheckedChange = { on ->
                            LyricsStyleStore.setRomanizeLang(context, key, on)
                            checked = on
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
            }
            RomanizeLangRow("Japanese", LyricsStyleStore.KEY_ROMANIZE_JAPANESE)
            RomanizeLangRow("Chinese", LyricsStyleStore.KEY_ROMANIZE_CHINESE)
            RomanizeLangRow("Korean", LyricsStyleStore.KEY_ROMANIZE_KOREAN)
            RomanizeLangRow("Hindi", LyricsStyleStore.KEY_ROMANIZE_HINDI)
            RomanizeLangRow("Punjabi", LyricsStyleStore.KEY_ROMANIZE_PUNJABI)
            RomanizeLangRow("Russian", LyricsStyleStore.KEY_ROMANIZE_RUSSIAN)
            RomanizeLangRow("Ukrainian", LyricsStyleStore.KEY_ROMANIZE_UKRAINIAN)
            RomanizeLangRow("Serbian", LyricsStyleStore.KEY_ROMANIZE_SERBIAN)
            RomanizeLangRow("Bulgarian", LyricsStyleStore.KEY_ROMANIZE_BULGARIAN)
            RomanizeLangRow("Belarusian", LyricsStyleStore.KEY_ROMANIZE_BELARUSIAN)
            RomanizeLangRow("Kyrgyz", LyricsStyleStore.KEY_ROMANIZE_KYRGYZ)
            RomanizeLangRow("Macedonian", LyricsStyleStore.KEY_ROMANIZE_MACEDONIAN)
            RomanizeLangRow("Cyrillic by line", LyricsStyleStore.KEY_ROMANIZE_CYRILLIC_BY_LINE, default = false)
            RomanizeLangRow("Romanized as main line", LyricsStyleStore.KEY_ROMANIZE_AS_MAIN, default = false)

            // Providers — which lyric sources run, and in what priority order.
            // Order only breaks ties inside a quality tier; an off switch takes
            // a provider out of the race entirely.
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(BorderBlack))
            Text("Providers", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            providerOrder.forEachIndexed { index, id ->
                val info = LyricsProviderRegistry.all.first { it.id == id }
                val enabled = providerEnabled[id] ?: info.enabledByDefault
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        info.label,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = {
                            if (index > 0) {
                                val next = providerOrder.toMutableList().apply { add(index - 1, removeAt(index)) }
                                providerOrder = next
                                LyricsProviderRegistry.setOrder(next)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            if (index < providerOrder.size - 1) {
                                val next = providerOrder.toMutableList().apply { add(index + 1, removeAt(index)) }
                                providerOrder = next
                                LyricsProviderRegistry.setOrder(next)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { on ->
                            LyricsProviderRegistry.setEnabled(id, on)
                            providerEnabled = providerEnabled.toMutableMap().apply { put(id, on) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    )
                }
            }
            // AI translation (Echo-style): own key, per-song cache, manual tap
            // in the lyrics screen or automatic when lyrics load.
            val rowShape = RoundedCornerShape(12.dp)
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(BorderBlack))
            Text("AI translation", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Your own API key · Kilo needs none · cached per song",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiLyricsTranslator.PRESETS.forEach { preset ->
                    val selected = aiProvider == preset.name
                    Box(
                        modifier = Modifier
                            .clip(rowShape)
                            .then(if (glassOn && selected) Modifier.lightweightGlassSurface(rowShape, surfaceTint = glassIndicatorTint()) else Modifier.background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                            .clickable {
                                LyricsStyleStore.setAiProvider(context, preset.name)
                                aiProvider = preset.name
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            preset.name,
                            fontWeight = FontWeight.Black, fontSize = 12.sp,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            val needsKey = AiLyricsTranslator.PRESETS.firstOrNull { it.name == aiProvider }?.requiresKey == true
            if (needsKey) {
                OutlinedTextField(
                    value = aiKey,
                    onValueChange = { aiKey = it; LyricsStyleStore.setAiKey(context, it) },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (aiProvider != "DeepL") {
                OutlinedTextField(
                    value = aiModel,
                    onValueChange = { aiModel = it; LyricsStyleStore.setAiModel(context, it) },
                    label = { Text("Model (blank = provider default)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = aiLang,
                onValueChange = { aiLang = it; LyricsStyleStore.setAiLang(context, it) },
                label = { Text("Target language code (en, hi, ja…)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Literal", "Transcribed").forEach { mode ->
                    val selected = aiMode == mode
                    Box(
                        modifier = Modifier
                            .clip(rowShape)
                            .then(if (glassOn && selected) Modifier.lightweightGlassSurface(rowShape, surfaceTint = glassIndicatorTint()) else Modifier.background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
                            .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, rowShape)
                            .clickable {
                                LyricsStyleStore.setAiMode(context, mode)
                                aiMode = mode
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            mode,
                            fontWeight = FontWeight.Black, fontSize = 12.sp,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-translate lyrics", fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("When lyrics load · tap Translate in the player for one song", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = aiAuto,
                    onCheckedChange = { on ->
                        LyricsStyleStore.setAiAuto(context, on)
                        aiAuto = on
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                        uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                )
            }
        }
    }
}

package jukebox.music.ui.screens

// ponytail: "CUSTOMIZE TABS" string from VoxMusic (MIT) — see licenses/VOXMUSIC-MIT.txt
// SPDX-License-Identifier: GPL-3.0-or-later
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.SunnyYellow
import jukebox.music.ui.theme.ThemeStore
import jukebox.music.ui.theme.VoxPalette
import jukebox.music.ui.theme.paletteById

data class NavTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val locked: Boolean = false
)

val allAvailableTabs = listOf(
    NavTab("home", "Home", Icons.Filled.Home),
    NavTab("search", "Search", Icons.Filled.Search),
    NavTab("playlists", "Playlists", Icons.Filled.PlaylistPlay),
    // Optional tabs: hidden by default, added/removed here like any other tab.
    NavTab("podcasts", "Podcasts", Icons.Filled.Podcasts),
    NavTab("charts", "Charts", Icons.Filled.BarChart),
    NavTab("library", "Library", Icons.Filled.LibraryMusic, locked = true),
    NavTab("albums", "Albums", Icons.Filled.Album, locked = true),
    NavTab("artists", "Artists", Icons.Filled.People, locked = true),
    NavTab("folders", "Folders", Icons.Filled.Folder, locked = true),
    NavTab("settings", "Settings", Icons.Filled.Settings, locked = true)
)

@Composable
fun TabCustomizerScreen(
    activeTabs: List<String>,
    onSave: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    val glassOn = glassEnabled()
    var visibleTabs by remember {
        // Locked tabs (Settings) always sit last, whatever the saved order says.
        mutableStateOf(
            activeTabs.mapNotNull { id -> allAvailableTabs.find { it.id == id } }
                .sortedBy { it.locked }
        )
    }
    var hiddenTabs by remember {
        mutableStateOf(allAvailableTabs.filter { it.id !in activeTabs && !it.locked })
    }
    // Palette-read, like every other screen: hardcoded Cream/Amoled/NeonPink here
    // never followed the theme (VoxMusic pattern — screens read the palette).
    val pal = paletteById(ThemeStore.paletteId)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Text(
            "CUSTOMIZE TABS",
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Reorder with arrows. Hide with down arrow below separator.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(visibleTabs) { index, tab ->
                TabCard(
                    tab = tab,
                    pal = pal,
                    isFirst = index == 0,
                    isLast = index == visibleTabs.lastIndex,
                    isBeforeLocked = visibleTabs.getOrNull(index + 1)?.locked == true,
                    onMoveUp = {
                        if (index > 0) {
                            visibleTabs = visibleTabs.toMutableList().apply {
                                add(index - 1, removeAt(index))
                            }
                        }
                    },
                    onMoveDown = {
                        // Never swap below the locked Settings tab.
                        if (index < visibleTabs.lastIndex && !visibleTabs[index + 1].locked) {
                            visibleTabs = visibleTabs.toMutableList().apply {
                                add(index + 1, removeAt(index))
                            }
                        }
                    },
                    onHide = {
                        if (!tab.locked && visibleTabs.size > 1) {
                            visibleTabs = visibleTabs.filter { it.id != tab.id }
                            hiddenTabs = hiddenTabs + tab
                        }
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f).height(2.dp).background(pal.onSurface))
                    Text(
                        "HIDDEN TABS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = pal.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Box(Modifier.weight(1f).height(2.dp).background(pal.onSurface))
                }
            }

            itemsIndexed(hiddenTabs) { _, tab ->
                TabCard(
                    tab = tab,
                    pal = pal,
                    isHidden = true,
                    onShow = {
                        if (visibleTabs.size < 5) {
                            hiddenTabs = hiddenTabs.filter { it.id != tab.id }
                            // Added tabs land above the locked Settings tab.
                            val insertAt = visibleTabs.indexOfFirst { it.locked }
                                .let { if (it < 0) visibleTabs.size else it }
                            visibleTabs = visibleTabs.toMutableList().apply { add(insertAt, tab) }
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(16.dp))
                .clickable { onSave(visibleTabs.map { it.id }) },
            contentAlignment = Alignment.Center
        ) {
            Text("SAVE", fontWeight = FontWeight.Black, fontSize = 16.sp, color = pal.onBg)
        }
    }
}

@Composable
private fun TabCard(
    tab: NavTab,
    pal: VoxPalette,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    isBeforeLocked: Boolean = false,
    isHidden: Boolean = false,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onHide: () -> Unit = {},
    onShow: () -> Unit = {}
) {
    val glassOn = glassEnabled()
    val ink = pal.onSurface
    val faintInk = pal.onSurface.copy(alpha = 0.4f)
    val bgColor = if (isHidden) pal.bg else pal.surface
    val borderColor = if (tab.locked) pal.yellow else BorderBlack

    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(start = 4.dp, top = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(16.dp)) else Modifier.background(bgColor))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else borderColor, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (tab.locked) Icons.Filled.Lock else Icons.Filled.DragHandle,
                    contentDescription = null,
                    tint = if (isHidden) faintInk else ink,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    tab.icon,
                    contentDescription = null,
                    tint = if (isHidden) faintInk else ink,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    tab.label,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = if (isHidden) faintInk else ink
                )
            }

            if (!isHidden) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!isFirst && !tab.locked) {
                        ArrowButton(Icons.Filled.ArrowUpward, onMoveUp, pal)
                    }
                    if (!isLast && !tab.locked && !isBeforeLocked) {
                        ArrowButton(Icons.Filled.ArrowDownward, onMoveDown, pal)
                    }
                    if (!tab.locked) {
                        ArrowButton(null, onHide, pal, label = "✕")
                    }
                }
            } else {
                ArrowButton(null, onShow, pal, label = "+")
            }
        }
    }
}

@Composable
private fun ArrowButton(
    icon: ImageVector?,
    onClick: () -> Unit,
    pal: VoxPalette,
    label: String? = null
) {
    val glassOn = glassEnabled()
    // Ink flips by luminance: pink-on-navy palettes need white, pink-on-cream needs black.
    val ink = if (glassOn) glassOnColor() else if (pal.pink.luminance() > 0.5f) BorderBlack else androidx.compose.ui.graphics.Color.White
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(8.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.pink))
            .border(if (glassOn) GlassEdgeWidth else 2.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        } else {
            Text(label ?: "", fontWeight = FontWeight.Black, fontSize = 14.sp, color = ink)
        }
    }
}

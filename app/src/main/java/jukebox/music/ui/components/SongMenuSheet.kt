package jukebox.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import jukebox.music.data.BlockedSongs
import jukebox.music.data.Odesli
import jukebox.music.data.PlaybackDiagnostics
import jukebox.music.data.db.JukeboxDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import jukebox.music.data.export.AudioExport
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.MintTeal


/**
 * The per-song overflow menu, in the app's own window idiom.
 *
 * Was a Material ModalBottomSheet: surfaceContainer background the Vox palettes
 * never defined, purple-tinted ink, no border. Now a ChunkyWindow — 3px border,
 * offset shadow, palette surface — with the same grouped items, so the menu
 * reads as part of Jukebox instead of part of Material.
 *
 * Grouped the way the reference implementation groups it: transport and sharing, then
 * queue, then offline, then navigation and diagnostics. The grouping encodes priority —
 * what you reach for most is closest to the top — and a flat list of a dozen items would
 * lose that.
 *
 * Every item here does real work. Items the reference has that need things Jukebox does not
 * (library toggling, Hide from Home, speed-dial pinning, ringtone, MP3 export) are absent
 * rather than present-and-broken, because a menu item that silently does nothing is worse
 * than a missing one.
 */
@Composable
fun SongMenuSheet(
    song: SearchResult,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onStartRadio: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onShare: () -> Unit = {},
    onDownload: () -> Unit = {},
    onRemoveDownload: () -> Unit = {},
    onViewArtist: () -> Unit = {},
    onViewAlbum: () -> Unit = {},
    onRefetch: () -> Unit = {},
    onShowInfo: () -> Unit = {},
    onListenTogether: () -> Unit = {},
    allowNavigation: Boolean = true,
    // Null = this menu has no queue context, so no row is composed. A defaulted no-op
    // lambda would still draw a clickable row that silently does nothing — which is the
    // exact failure the file header says is worse than a missing item.
    onRemoveFromQueue: (() -> Unit)? = null,
    // Null = this song is not in a playlist the user is looking at, so there is nothing
    // to take it out of. Same rule as the queue row above: a defaulted no-op would draw
    // a row that does nothing.
    onRemoveFromPlaylist: (() -> Unit)? = null,
    // Player-only transport section. Null = this menu was not opened from the
    // player, so no rows are composed (same missing-item rule as above).
    // Shuffle/repeat state is passed in as values read at the call site, so
    // tapping a row flips its label without closing the menu.
    onToggleShuffle: (() -> Unit)? = null,
    shuffleOn: Boolean = false,
    onCycleRepeat: (() -> Unit)? = null,
    repeatModeLabel: String = "",
    // Player-only like/dislike (same null-means-not-from-player rule).
    onToggleLike: (() -> Unit)? = null,
    liked: Boolean = false,
    onToggleDislike: (() -> Unit)? = null,
    disliked: Boolean = false,
    // Player-only equalizer entry. Exists only when the equalizer is enabled in
    // Home preferences, so the row follows the same switch the old header
    // button did — and the file's null-means-not-offered rule.
    onOpenEqualizer: (() -> Unit)? = null,
    // Player-only Ambient mode entry (moved out of the player top row).
    onOpenAmbient: (() -> Unit)? = null,
    // Player-only per-song lyrics offset (Echo's clock menu action).
    onAdjustLyricsOffset: (() -> Unit)? = null,
    // Player-only lyrics provider switch (Laya's row): opens the picker.
    onLyricsProvider: (() -> Unit)? = null,
    // Player-only Edit lyrics (Echo): opens the custom-lyrics editor for the
    // playing song. Same null-means-not-from-player rule as the rows above.
    onEditLyrics: (() -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    // Laya's "Remove from history": the row only exists when this song
    // actually has play-history rows, so the count is resolved up front.
    var historyCount by remember(song.videoId) { mutableStateOf(0) }
    LaunchedEffect(song.videoId) {
        historyCount = if (song.videoId.isBlank()) 0 else runCatching {
            JukeboxDatabase.getDatabase(context.applicationContext)
                .playHistoryDao().countFor(song.videoId)
        }.getOrDefault(0)
    }
    ChunkyWindow(
        title = song.title.ifBlank { "Song options" },
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // No inner header: the window title already names the song, and
            // a second title/artist block (with thumbnail) duplicated it.
            // Transport and sharing.
            if (onToggleShuffle != null) {
                MenuItem(if (shuffleOn) "Shuffle on" else "Shuffle off", Icons.Filled.Shuffle, onToggleShuffle)
            }
            if (onCycleRepeat != null) {
                MenuItem("Repeat: $repeatModeLabel", Icons.Filled.Repeat, onCycleRepeat)
            }
            if (onToggleLike != null) {
                MenuItem(
                    if (liked) "Unlike" else "Like",
                    if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    onToggleLike
                )
            }
            if (onToggleDislike != null) {
                MenuItem(
                    if (disliked) "Remove dislike" else "Dislike",
                    Icons.Filled.ThumbDown,
                    onToggleDislike
                )
            }
            // The equalizer used to be a corner button on the Apple-Inspired
            // player; Echo keeps it in the overflow, so the menu is where it
            // lives in both layouts now.
            if (onOpenEqualizer != null) {
                MenuItem("Equalizer", Icons.Filled.Equalizer, onOpenEqualizer)
            }
            if (onOpenAmbient != null) {
                MenuItem("Ambient mode", Icons.Filled.Fullscreen, onOpenAmbient)
            }
            if (onAdjustLyricsOffset != null) {
                MenuItem("Adjust lyrics offset", Icons.Filled.Schedule, onAdjustLyricsOffset)
            }
            if (onLyricsProvider != null) {
                MenuItem("Lyrics provider", Icons.Filled.Lyrics, onLyricsProvider)
            }
            if (onEditLyrics != null && song.videoId.isNotBlank()) {
                MenuItem("Edit lyrics", Icons.Filled.Lyrics, onEditLyrics)
            }
            MenuItem("Start radio", Icons.Filled.Radio, onStartRadio)
            MenuItem("Add to playlist", Icons.Filled.PlaylistAdd, onAddToPlaylist)
            MenuItem("Share", Icons.Filled.Share, onShare)
            if (song.videoId.length == 11) {
                MenuItem("Share everywhere", Icons.Filled.Share, {
                    onDismiss()
                    // Own scope inside Odesli: this sheet's scope dies with
                    // the dismiss below, which is what made the row a no-op.
                    Odesli.shareAsync(context, song)
                })
            }
            MenuItem("Listen Together", Icons.Filled.Person, onListenTogether)

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
            )

            // Queue. Play next and Add to queue are genuinely different: one inserts
            // after the playing track, the other appends.
            MenuItem("Play next", Icons.Filled.PlaylistPlay, onPlayNext)
            MenuItem("Add to queue", Icons.Filled.QueueMusic, onAddToQueue)
            if (onRemoveFromQueue != null) {
                MenuItem(
                    "Remove from queue",
                    Icons.Filled.Close,
                    onRemoveFromQueue,
                    destructive = true
                )
            }
            // Taking a song OUT of the playlist you are looking at. Only offered when the
            // song really is in one of the user's own playlists.
            if (onRemoveFromPlaylist != null) {
                MenuItem(
                    "Remove from this playlist",
                    Icons.Filled.Delete,
                    onRemoveFromPlaylist,
                    destructive = true
                )
            }
            // Laya's history row: only when the song has plays recorded.
            // Delete runs to completion before the dismiss, so the menu's
            // own scope cannot cancel it mid-write.
            if (historyCount > 0) {
                MenuItem("Remove from history", Icons.Filled.History, onClick = {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            JukeboxDatabase.getDatabase(context.applicationContext)
                                .playHistoryDao().deleteForVideo(song.videoId)
                        }
                        launch(Dispatchers.Main) {
                            historyCount = 0
                            onDismiss()
                        }
                    }
                }, destructive = true)
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
            )

            // Offline. The label flips rather than the row disappearing, so the row never
            // moves position under the user's thumb.
            if (isDownloaded) {
                MenuItem("Remove download", Icons.Filled.Delete, onRemoveDownload, destructive = true)
            } else {
                MenuItem("Download", Icons.Filled.Download, onDownload)
            }
            // Offered for every song, in every layout this menu opens from. When the
            // song is not on disk yet the exporter downloads it first (with the
            // export notification showing progress) instead of refusing with
            // "download the song first" — a menu row that only works on one screen
            // reads as broken. MP3 is re-encoded (lossy), m4a is the untouched stream
            // remuxed (lossless).
            MenuItem("Export as MP3", Icons.Filled.SaveAlt, onClick = {
                AudioExport.exportMp3(context, song) { message ->
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                }
            })
            MenuItem("Export audio (.m4a)", Icons.Filled.SaveAlt, onClick = {
                AudioExport.export(context, song) { message ->
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                }
            })

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
            )

            if (allowNavigation && song.artist.isNotBlank()) MenuItem("View artist", Icons.Filled.Person, onViewArtist)
            if (allowNavigation && song.title.isNotBlank()) MenuItem("View album", Icons.Filled.Album, onViewAlbum)
            MenuItem("Song info", Icons.Filled.Info, onShowInfo)
            // Ringtone + Song DNA need a playable YouTube song: a stream to
            // trim and a videoId for the watch page. Local files keep their
            // own hold-menu ringtone (LocalSongsScreen); browse/playlist
            // cards have no videoId to work with. The windows themselves are
            // hosted once at the app root (SongToolsState), so setting the
            // target here is the whole wiring.
            if (song.videoId.isNotBlank() && !song.videoId.startsWith("local:")) {
                MenuItem("Set as Ringtone", Icons.Filled.RingVolume, onClick = {
                    SongToolsState.ringtoneTarget = song
                    onDismiss()
                })
                MenuItem("Song DNA", Icons.Filled.Science, onClick = {
                    SongToolsState.dnaTarget = song
                    onDismiss()
                })
            }
            if (song.videoId.isNotBlank()) MenuItem("Refetch", Icons.Filled.Refresh, onRefetch)
            // Laya's "Copy log": the persistent playback diagnostics, so a
            // bug report can carry the evidence without a live logcat capture.
            MenuItem("Copy log", Icons.Filled.BugReport, onClick = {
                val log = PlaybackDiagnostics.tail(500)
                if (log.isBlank()) {
                    android.widget.Toast.makeText(context, "No playback log yet", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(log))
                    android.widget.Toast.makeText(context, "Playback log copied", android.widget.Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            })
            // Block flips to Unblock in place, the way the download row flips — the
            // song is filtered out of the lists this menu lives on the moment it is
            // blocked, so a flip (not a disappearing row) is what keeps the undo
            // reachable from here.
            if (song.videoId.isNotBlank()) {
                val blocked = BlockedSongs.isBlocked(song.videoId)
                MenuItem(
                    if (blocked) "Unblock song" else "Block song",
                    Icons.Filled.Block,
                    onClick = {
                        if (blocked) {
                            BlockedSongs.unblock(song.videoId)
                        } else {
                            BlockedSongs.block(song.videoId, song.title, song.artist)
                        }
                    },
                    destructive = !blocked
                )
            }
        }
    }
}


@Composable
private fun MenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false
) {
    val tint = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // Dark-glass menu (inside ChunkyWindow): white icon in a translucent
    // rounded square with a thin light rim, like Echo's overflow menu.
    val darkMenu = LocalDarkGlassMenu.current
    val glassOn = glassEnabled()
    val iconBox = if (darkMenu || glassOn) 40.dp else 32.dp
    val iconShape = RoundedCornerShape(if (darkMenu || glassOn) 12.dp else 10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .size(iconBox)
                .clip(iconShape)
                .then(
                    if (glassOn) Modifier.lightweightGlassSurface(iconShape)
                    else Modifier.background(if (darkMenu) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                )
                .border(
                    if (glassOn) GlassEdgeWidth
                    else if (darkMenu) 1.dp else 2.dp,
                    if (glassOn) GlassEdgeColor
                    else if (darkMenu) Color.White.copy(alpha = 0.45f) else BorderBlack,
                    iconShape
                )
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(iconBox)
                    .padding(if (darkMenu) 9.dp else 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            label,
            fontSize = 15.sp,
            color = tint
        )
    }
}

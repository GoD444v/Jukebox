package jukebox.music.ui.components

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import jukebox.music.data.SearchRepository
import jukebox.music.data.export.RingtoneExporter
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.theme.BorderBlack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Progress of an in-flight ringtone make (Echo's RingtoneUiState, trimmed down). */
data class RingtoneProgressState(
    val progress: Float = 0f,
    val message: String = "",
    val complete: Boolean = false,
    val success: Boolean = false,
    val uri: Uri? = null
)

/**
 * Process-wide holder for the ringtone trimmer and Song DNA windows, in the
 * same spirit as the object stores elsewhere in the app (LikeStore etc.).
 * SongMenuSheet writes a target here; [SongToolsHost] — composed once at the
 * app root — renders whichever window is open, so no caller has to thread
 * callbacks through every screen that shows a song menu.
 */
object SongToolsState {
    var ringtoneTarget by mutableStateOf<SearchResult?>(null)
    var ringtoneProgress by mutableStateOf<RingtoneProgressState?>(null)
    var dnaTarget by mutableStateOf<SearchResult?>(null)
}

/** Renders the trimmer / progress / DNA windows. Compose once at the app root. */
@Composable
fun SongToolsHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    SongToolsState.ringtoneTarget?.let { song ->
        RingtoneTrimmerDialog(
            song = song,
            onDismiss = { SongToolsState.ringtoneTarget = null },
            onConfirm = { startMs, endMs ->
                SongToolsState.ringtoneTarget = null
                SongToolsState.ringtoneProgress =
                    RingtoneProgressState(message = "Starting...")
                scope.launch {
                    val uri = RingtoneExporter.makeRingtone(
                        context, song, startMs, endMs
                    ) { progress, message ->
                        SongToolsState.ringtoneProgress =
                            RingtoneProgressState(progress = progress, message = message)
                    }
                    SongToolsState.ringtoneProgress = RingtoneProgressState(
                        progress = 1f,
                        message = if (uri != null) {
                            "\"${song.title}\" added to system ringtones. " +
                                "Please select it from settings."
                        } else {
                            "Failed to set ringtone (Permission denied or error)"
                        },
                        complete = true,
                        success = uri != null,
                        uri = uri
                    )
                }
            }
        )
    }

    SongToolsState.ringtoneProgress?.let { state ->
        RingtoneProgressDialog(
            state = state,
            onDismiss = { SongToolsState.ringtoneProgress = null },
            onOpenSettings = {
                RingtoneExporter.openRingtonePicker(context, state.uri)
                SongToolsState.ringtoneProgress = null
            }
        )
    }

    SongToolsState.dnaTarget?.let { song ->
        SongDnaDialog(song = song, onDismiss = { SongToolsState.dnaTarget = null })
    }
}

/**
 * Echo's trimmer: preview the stream looping just the selected range, pick
 * with a range slider (30s cap), presets at 15/20/30s. The preview player is
 * released on dispose — a leaked ExoPlayer would keep streaming.
 */
@Composable
fun RingtoneTrimmerDialog(
    song: SearchResult,
    onDismiss: () -> Unit,
    onConfirm: (startMs: Long, endMs: Long) -> Unit
) {
    val context = LocalContext.current
    var streamUrl by remember(song.videoId) { mutableStateOf<String?>(null) }
    var totalMs by remember(song.videoId) { mutableLongStateOf(0L) }
    var startSec by remember(song.videoId) { mutableFloatStateOf(0f) }
    var endSec by remember(song.videoId) { mutableFloatStateOf(30f) }
    var previewing by remember(song.videoId) { mutableStateOf(false) }

    LaunchedEffect(song.videoId) {
        val repo = SearchRepository()
        val info = repo.getMediaInfo(song.videoId)
        val total = (info?.lengthSeconds ?: 0L) * 1000L
        if (total > 0) {
            totalMs = total
            // Start with the first 30s selected; the slider may extend to 5 min.
            val (s, e) = RingtoneExporter.clampRange(0L, 30_000L, total)
            startSec = s / 1000f
            endSec = e / 1000f
        }
        streamUrl = repo.getAudioStreamUrl(song.videoId)
    }

    val player = remember(song.videoId) {
        ExoPlayer.Builder(context).build().apply { playWhenReady = false }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LaunchedEffect(streamUrl) {
        val url = streamUrl ?: return@LaunchedEffect
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
    }
    LaunchedEffect(previewing, startSec, endSec) {
        if (previewing && streamUrl != null) {
            player.seekTo((startSec * 1000).toLong())
            player.play()
            while (previewing) {
                delay(150)
                if (player.isPlaying &&
                    player.currentPosition >= (endSec * 1000).toLong()
                ) {
                    player.seekTo((startSec * 1000).toLong())
                }
            }
        } else {
            player.pause()
        }
    }

    val totalSec = totalMs / 1000f
    val ready = totalMs > 0 && streamUrl != null
    val startMs = (startSec * 1000).toLong()
    val endMs = (endSec * 1000).toLong()

    ChunkyWindow(title = "Trim Ringtone", onDismissRequest = onDismiss, scrollContent = true) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                song.title,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                song.artist,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (!ready) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        "Loading preview…",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(3.dp, BorderBlack, RoundedCornerShape(12.dp))
                            .clickable { previewing = !previewing },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (previewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (previewing) "Pause preview" else "Play preview",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        if (previewing) "Previewing selection" else "Listen to your clip",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                RangeSlider(
                    value = startSec..endSec,
                    onValueChange = { range ->
                        val (s, e) = RingtoneExporter.clampRange(
                            (range.start * 1000).toLong(),
                            (range.endInclusive * 1000).toLong(),
                            totalMs
                        )
                        startSec = s / 1000f
                        endSec = e / 1000f
                    },
                    valueRange = 0f..totalSec,
                    enabled = ready
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        formatTrimTime(startMs),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                    Text(
                        "${((endMs - startMs) / 1000)}s selected",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        formatTrimTime(endMs),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(2.dp, BorderBlack, RoundedCornerShape(10.dp))
                                .clickable {
                                    val (s, e) = RingtoneExporter.clampRange(
                                        startMs, startMs + preset * 1000L, totalMs
                                    )
                                    startSec = s / 1000f
                                    endSec = e / 1000f
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "${preset}s",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        "Cancel", fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    enabled = ready,
                    onClick = { previewing = false; onConfirm(startMs, endMs) }
                ) {
                    Text(
                        "Set as Ringtone", fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatTrimTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/** Echo's progress window: bar + stage while running, picker handoff on success. */
@Composable
fun RingtoneProgressDialog(
    state: RingtoneProgressState,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ChunkyWindow(
        title = if (state.complete && state.success) "Ringtone saved"
        else "Setting Ringtone...",
        onDismissRequest = onDismiss
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            if (!state.complete) {
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
            } else if (state.success) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Text(
                state.message,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.complete && state.success) {
                    TextButton(onClick = onOpenSettings) {
                        Text(
                            "Choose in Settings", fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        "Close", fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

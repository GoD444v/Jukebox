package jukebox.music.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import jukebox.music.data.SearchRepository
import androidx.compose.ui.platform.LocalContext
import jukebox.music.data.Wikipedia
import jukebox.music.data.models.SearchResult
import jukebox.music.ui.theme.BorderBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Credits mined from a YouTube description (Echo's ParsedCredits). */
data class ParsedCredits(
    val songwriters: List<String> = emptyList(),
    val producers: List<String> = emptyList(),
    val performers: List<String> = emptyList(),
    val recordLabel: String? = null,
    val releaseDate: String? = null
)

/**
 * Echo's description-credits parser: official uploads carry lines like
 * "Composer, Producer: …", "Provided to YouTube by …", "Released on: …".
 * Pure and defensive — unknown shapes simply yield empty credits.
 */
internal fun parseCreditsFromDescription(description: String?): ParsedCredits {
    if (description.isNullOrBlank()) return ParsedCredits()
    val songwriters = mutableListOf<String>()
    val producers = mutableListOf<String>()
    val performers = mutableListOf<String>()
    var label: String? = null
    var releaseDate: String? = null

    fun namesAfterColon(line: String): List<String> =
        line.substringAfter(":").trim()
            .split("·", ",", "/", ";")
            .map { it.trim() }
            .filter { it.isNotBlank() }

    for (raw in description.lines()) {
        val trimmed = raw.trim()
        when {
            trimmed.startsWith("Provided to YouTube by", ignoreCase = true) -> {
                label = trimmed.removePrefix("Provided to YouTube by").trim()
            }
            trimmed.startsWith("Released on:", ignoreCase = true) -> {
                releaseDate = trimmed.removePrefix("Released on:").trim()
            }
            trimmed.startsWith("Composer:", ignoreCase = true) ||
                trimmed.startsWith("Composer, Producer:", ignoreCase = true) ||
                trimmed.startsWith("Composer, Lyricist:", ignoreCase = true) ||
                trimmed.startsWith("Lyricist:", ignoreCase = true) ||
                trimmed.startsWith("Author:", ignoreCase = true) ||
                trimmed.startsWith("Songwriter:", ignoreCase = true) ||
                trimmed.startsWith("Music Director:", ignoreCase = true) -> {
                val names = namesAfterColon(trimmed)
                songwriters.addAll(names)
                if (trimmed.startsWith("Composer, Producer:", ignoreCase = true)) {
                    producers.addAll(names)
                }
            }
            trimmed.startsWith("Producer:", ignoreCase = true) ||
                trimmed.startsWith("Produced by:", ignoreCase = true) ||
                trimmed.startsWith("Arranger:", ignoreCase = true) -> {
                producers.addAll(namesAfterColon(trimmed))
            }
            trimmed.startsWith("Associated Performer:", ignoreCase = true) ||
                trimmed.startsWith("Vocals:", ignoreCase = true) -> {
                performers.addAll(namesAfterColon(trimmed))
            }
            trimmed.startsWith("℗") -> {
                if (label == null) label = trimmed.trim()
            }
        }
    }
    return ParsedCredits(
        songwriters = songwriters.distinct(),
        producers = producers.distinct(),
        performers = performers.distinct(),
        recordLabel = label,
        releaseDate = releaseDate
    )
}

private data class DnaState(
    val loading: Boolean = true,
    val artistAvatarUrl: String? = null,
    val artistBio: String? = null,
    val artistListenersOrSubs: String? = null,
    val credits: ParsedCredits = ParsedCredits(),
    val songStory: String? = null,
    val songStoryTitle: String? = null,
    val geniusText: String? = null,
    val geniusUrl: String? = null
)

/**
 * Echo's Song DNA sheet in Jukebox's window idiom: track header, artist
 * card with bio, credits parsed from the official description, and the
 * Wikipedia story when one exists. Every section degrades to hidden when
 * its data is missing — DNA for an obscure upload is mostly the header.
 */
@Composable
fun SongDnaDialog(song: SearchResult, onDismiss: () -> Unit) {
    var state by remember(song.videoId) { mutableStateOf(DnaState()) }
    val artistPrimary = remember(song.artist) {
        song.artist.split(",").firstOrNull()?.split("&")?.firstOrNull()?.trim().orEmpty()
    }
    val dnaContext = LocalContext.current

    LaunchedEffect(song.videoId) {
        state = withContext(Dispatchers.IO) {
            val repo = SearchRepository()
            // 1. Description credits (official uploads carry them).
            val info = runCatching { repo.getMediaInfo(song.videoId) }.getOrNull()
            val credits = parseCreditsFromDescription(info?.description)
            // 2. Artist page: avatar, listeners, bio.
            var avatar: String? = song.thumbnailUrl.takeIf { it.isNotBlank() }
            var bio: String? = null
            var listeners: String? = null
            var artistName = artistPrimary
            if (song.artistBrowseId.isNotBlank()) {
                runCatching { repo.getArtistDetail(song.artistBrowseId) }.getOrNull()?.let { page ->
                    if (page.thumbnailUrl.isNotBlank()) avatar = page.thumbnailUrl
                    if (page.title.isNotBlank()) artistName = page.title
                    bio = page.description.takeIf { it.isNotBlank() }
                    listeners = page.monthlyListeners.takeIf { it.isNotBlank() }
                        ?: page.subtitle.takeIf { it.isNotBlank() }
                }
            }
            // 3. Wikipedia fallbacks for bio and song story.
            if (bio.isNullOrBlank() && artistName.isNotBlank()) {
                val wiki = runCatching { Wikipedia.fetchArtistBio(artistName) }.getOrNull()
                bio = wiki?.extract
                if (avatar == song.thumbnailUrl && !wiki?.thumbnail?.source.isNullOrBlank()) {
                    avatar = wiki?.thumbnail?.source
                }
            }
            val story = runCatching {
                Wikipedia.fetchSongStory(song.title, artistName, null)
            }.getOrNull()
            val genius = runCatching {
                jukebox.music.data.Genius.fetchSongAbout(song.title, artistName)
            }.getOrNull()
            DnaState(
                loading = false,
                artistAvatarUrl = avatar,
                artistBio = bio,
                artistListenersOrSubs = listeners,
                credits = credits,
                songStory = story?.extract,
                songStoryTitle = story?.title,
                geniusText = genius?.text,
                geniusUrl = genius?.url
            )
        }
    }

    val credits = state.credits
    val allPerformers = (listOf(artistPrimary) + credits.performers)
        .filter { it.isNotBlank() }.distinct()
    val allWriters = credits.songwriters.ifEmpty { listOf(artistPrimary).filter { it.isNotBlank() } }

    ChunkyWindow(title = "Song DNA", onDismissRequest = onDismiss, scrollContent = true) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = song.thumbnailUrl.takeIf { it.isNotBlank() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(3.dp, BorderBlack, RoundedCornerShape(14.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val sub = listOfNotNull(
                        artistPrimary.takeIf { it.isNotBlank() },
                        credits.releaseDate
                    ).joinToString(" • ")
                    if (sub.isNotBlank()) {
                        Text(
                            sub,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                }
            }

            if (state.loading) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Loading artist insights...",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
            } else {
                // Artist card.
                if (!state.artistAvatarUrl.isNullOrBlank() || artistPrimary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    DnaSectionLabel("ARTIST")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.tertiary)
                                .border(3.dp, BorderBlack, RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                artistPrimary.firstOrNull()?.uppercase() ?: "?",
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onTertiary
                            )
                            AsyncImage(
                                model = state.artistAvatarUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                artistPrimary.ifBlank { "Artist" },
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!state.artistListenersOrSubs.isNullOrBlank()) {
                                Text(
                                    state.artistListenersOrSubs.orEmpty(),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                                )
                            }
                        }
                    }
                    var expandedBio by remember(song.videoId) { mutableStateOf(false) }
                    val bioText = state.artistBio
                    if (!bioText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            bioText,
                            fontSize = 13.sp,
                            maxLines = if (expandedBio) Int.MAX_VALUE else 4,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (bioText.length > 200) {
                            Text(
                                if (expandedBio) "Show less" else "Read more",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.clickable { expandedBio = !expandedBio }
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Biography is not available for this artist yet.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                }

                // Credits card.
                val hasCredits = allPerformers.isNotEmpty() || allWriters.isNotEmpty() ||
                    credits.producers.isNotEmpty() || !credits.recordLabel.isNullOrBlank()
                if (hasCredits) {
                    Spacer(modifier = Modifier.height(18.dp))
                    DnaSectionLabel("CREDITS")
                    if (allPerformers.isNotEmpty()) {
                        DnaCreditRow("Performers", allPerformers.joinToString(", "))
                    }
                    if (allWriters.isNotEmpty()) {
                        DnaCreditRow("Written By", allWriters.joinToString(", "))
                    }
                    if (credits.producers.isNotEmpty()) {
                        DnaCreditRow("Produced By", credits.producers.joinToString(", "))
                    }
                    if (!credits.recordLabel.isNullOrBlank()) {
                        DnaCreditRow("Record Label", credits.recordLabel.orEmpty())
                    }
                }

                // Song story.
                if (!state.songStory.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    DnaSectionLabel((state.songStoryTitle ?: "About the Song").uppercase())
                    Text(
                        state.songStory.orEmpty(),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Genius annotations (best-effort; hidden when Genius has no match).
                if (!state.geniusText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    DnaSectionLabel("GENIUS")
                    Text(
                        state.geniusText.orEmpty(),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!state.geniusUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "genius.com",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                runCatching {
                                    dnaContext.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(state.geniusUrl))
                                    )
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    "Close", fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun DnaSectionLabel(label: String) {
    Text(
        label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Black,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun DnaCreditRow(role: String, names: String) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            role,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )
        Text(
            names,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

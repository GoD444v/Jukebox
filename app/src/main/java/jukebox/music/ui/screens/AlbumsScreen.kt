package jukebox.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.MintTeal
import jukebox.music.ui.theme.JukeboxTheme
import jukebox.music.ui.theme.TextGrey

// ponytail: static stubs; real library data replaces this list later
private data class StubAlbum(val title: String, val tracks: Int)

private val stubAlbums = listOf(
    StubAlbum("After Hours", 14),
    StubAlbum("Starboy", 18),
    StubAlbum("Dawn FM", 16),
    StubAlbum("Beauty Behind Madness", 14),
    StubAlbum("Kiss Land", 10),
    StubAlbum("Hurry Up Tomorrow", 22)
)

@Composable
fun AlbumsScreen() {
    val glassOn = glassEnabled()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Box {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 5.dp, y = 5.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text("VINYL & CASSETTE RELEASES", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.primary))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(50.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    "VINYL & CASSETTE RELEASES",
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    // Under Nothing, primary == onSurface; flip ink to onPrimary.
                    color = if (PlayerAppearancePrefs.nothingStyle) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text("ALBUMS", fontWeight = FontWeight.Black, fontSize = 32.sp, color = MaterialTheme.colorScheme.onSurface)

        Spacer(modifier = Modifier.height(8.dp))

        Box {
            if (!glassOn) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .background(MaterialTheme.colorScheme.outline)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text("123 ALBUMS", color = BorderBlack, fontSize = 12.sp)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(50.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(MaterialTheme.colorScheme.tertiary))
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(50.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text("123 ALBUMS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = MaterialTheme.colorScheme.onTertiary)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 8.dp + jukebox.music.ui.components.LocalBarsBottomPadding.current),
            modifier = Modifier.fillMaxSize()
        ) {
            items(stubAlbums) { album ->
                AlbumCard(title = album.title, tracks = album.tracks)
            }
        }
    }
}

@Composable
private fun AlbumCard(title: String, tracks: Int) {
    val glassOn = glassEnabled()
    Box {
        if (!glassOn) {
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = 4.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.outline)
                    .padding(bottom = 0.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(title, fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("$tracks tracks", fontSize = 12.sp, color = TextGrey())
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(20.dp)) else Modifier.background(MaterialTheme.colorScheme.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(20.dp))
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MintTeal)
                    .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    title.firstOrNull()?.uppercase() ?: "?",
                    fontWeight = FontWeight.Black,
                    fontSize = 40.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
            Text("$tracks tracks", fontSize = 12.sp, color = TextGrey())
        }
    }
}

@Preview(showBackground = true, name = "Albums Light")
@Composable
private fun AlbumsPreviewLight() {
    JukeboxTheme(darkTheme = false) {
        AlbumsScreen()
    }
}

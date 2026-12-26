package jukebox.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import jukebox.music.data.ChangelogSection
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.data.UpdateResult
import jukebox.music.data.WhatsNewInfo
import jukebox.music.ui.theme.BorderBlack

/**
 * The rich update window. Unlike the old one-line prompt, this is the full
 * update screen: version, release date, size, beta flag, release notes and
 * the website hand-off.
 */
@Composable
fun UpdateDialog(
    checking: Boolean,
    result: UpdateResult?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenWebsite: () -> Unit
) {
    DialogShell(
        title = "System update",
        onDismiss = onDismiss,
        body = {
            when {
                checking -> Text(
                    "Checking for updates…",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                result is UpdateResult.UpToDate -> {
                    Text(
                        "You're on the latest version",
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Version ${result.currentVersion}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                result is UpdateResult.UpdateAvailable -> UpdateAvailableBody(result)
                result is UpdateResult.Error -> Text(
                    result.message,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        actions = {
            if (!checking) {
                when (result) {
                    is UpdateResult.UpdateAvailable -> {
                        DialogButton(
                            label = "UPDATE",
                            primary = true,
                            modifier = Modifier.weight(1f)
                        ) { onOpenWebsite() }
                        DialogButton(
                            label = "LATER",
                            primary = false,
                            modifier = Modifier.weight(1f)
                        ) { onDismiss() }
                    }
                    is UpdateResult.Error -> {
                        DialogButton(
                            label = "RETRY",
                            primary = true,
                            modifier = Modifier.weight(1f)
                        ) { onRetry() }
                        DialogButton(
                            label = "CLOSE",
                            primary = false,
                            modifier = Modifier.weight(1f)
                        ) { onDismiss() }
                    }
                    else -> DialogButton(
                        label = "CLOSE",
                        primary = true,
                        modifier = Modifier.weight(1f)
                    ) { onDismiss() }
                }
            }
        }
    )
}

/** Shown once after the installed version changes. */
@Composable
fun WhatsNewDialog(info: WhatsNewInfo, onDismiss: () -> Unit) {
    DialogShell(
        title = "What's new",
        onDismiss = onDismiss,
        body = {
            Text(
                "Jukebox ${info.version}",
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            info.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                ReleaseImage(url)
                Spacer(Modifier.height(10.dp))
            }
            ChangelogBody(info.changelog, info.description)
        },
        actions = {
            DialogButton(
                label = "GOT IT",
                primary = true,
                modifier = Modifier.weight(1f)
            ) { onDismiss() }
        }
    )
}

/** Shared release-note renderer for the dialog and the Settings card. */
@Composable
fun ChangelogBody(
    sections: List<ChangelogSection>,
    description: String? = null
) {
    // On dark glass the theme's onSurface/primary wash out over the artwork
    // backdrop (titles and bullets vanished); use white tones there.
    val darkMenu = LocalDarkGlassMenu.current
    val titleColor = if (darkMenu) Color.White else MaterialTheme.colorScheme.primary
    val bodyColor = if (darkMenu) Color.White else MaterialTheme.colorScheme.onSurface
    val descColor = if (darkMenu) Color.White.copy(alpha = 0.82f)
        else MaterialTheme.colorScheme.onSurfaceVariant

    description?.takeIf { it.isNotBlank() }?.let {
        Text(
            it.replace("`", ""),
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = descColor
        )
        Spacer(Modifier.height(10.dp))
    }

    sections.forEach { section ->
        if (section.title.isNotBlank()) {
            Text(
                section.title.replace("`", ""),
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = titleColor
            )
            Spacer(Modifier.height(5.dp))
        }
        section.items.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "•",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = titleColor
                )
                Text(
                    item.replace("`", ""),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = bodyColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Optional changelog illustration, clipped into the card language. */
@Composable
private fun ReleaseImage(url: String) {
    val shape = RoundedCornerShape(10.dp)
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(shape)
            .border(3.dp, BorderBlack, shape)
    )
}

@Composable
private fun UpdateAvailableBody(update: UpdateResult.UpdateAvailable) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "New update available",
            fontWeight = FontWeight.Black,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.error
        )
        if (update.isBeta) {
            Text(
                "BETA",
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
                    .border(2.dp, BorderBlack, RoundedCornerShape(999.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                fontWeight = FontWeight.Black,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onTertiary
            )
        }
    }

    Text(
        listOfNotNull(
            update.latestVersion.takeIf { it.isNotBlank() },
            update.releaseDate.takeIf { it.isNotBlank() },
            update.fileSize.takeIf { it.isNotBlank() }
        ).joinToString(" · "),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface
    )

    update.description?.takeIf { it.isNotBlank() }?.let {
        Spacer(Modifier.height(10.dp))
        Text(
            it,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    update.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
        Spacer(Modifier.height(10.dp))
        ReleaseImage(url)
    }

    if (update.changelog.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        ChangelogBody(update.changelog)
    }

    Spacer(Modifier.height(12.dp))
    Text(
        "You'll finish on the official Jukebox site. The ads there fund development; the app stays ad-free.",
        fontSize = 11.sp,
        lineHeight = 16.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun DialogShell(
    title: String,
    onDismiss: () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    val chunkyShape = RoundedCornerShape(16.dp)
    val menuTypography = MaterialTheme.typography
    // Same screen-aware cap as ChunkyWindow, so the actions never fall off a
    // short screen. The body scrolls instead.
    val maxBodyHeight = (LocalConfiguration.current.screenHeightDp.dp - 240.dp)
        .coerceIn(160.dp, 420.dp)
    // Follows Liquid Glass like ChunkyWindow: on = Laya glass, off = chunky.
    val glassOn = jukebox.music.data.PlayerAppearancePrefs.liquidMenusEffective &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        LocalDialogBackdrop.current != null

    @Composable
    fun ColumnScope.ShellBody() {
        Text(
            title,
            fontWeight = FontWeight.Black,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxBodyHeight)
                .verticalScroll(rememberScrollState())
        ) {
            body()
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            actions()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
            ) {
                if (glassOn) {
                    // Laya glass (see ChunkyWindow): cached sibling layer
                    // behind the scrolling body, so scrolling never re-blurs.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(shape)
                            .graphicsLayer()
                            .liquidGlassSurface(
                                shape,
                                surfaceTint = glassMenuTint(),
                                backdropOverride = LocalDialogBackdrop.current
                            )
                            .border(GlassEdgeWidth, GlassEdgeColor, shape)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        ShellBody()
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(x = 5.dp, y = 5.dp)
                            .clip(chunkyShape)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(chunkyShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(3.dp, BorderBlack, chunkyShape)
                            .padding(20.dp)
                    ) {
                        ShellBody()
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val darkMenu = LocalDarkGlassMenu.current
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(
                if (darkMenu) androidx.compose.ui.graphics.Color.White.copy(alpha = if (primary) 0.28f else 0.12f)
                else if (primary) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.surface
            )
            .border(
                if (darkMenu) 1.dp else 3.dp,
                if (darkMenu) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.38f) else BorderBlack,
                shape
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            color = if (darkMenu) androidx.compose.ui.graphics.Color.White
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

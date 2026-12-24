package jukebox.music.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import jukebox.music.JukeboxLinks
import jukebox.music.data.ReleaseInfo
import jukebox.music.data.UpdateChecker
import jukebox.music.data.UpdatePrefs
import jukebox.music.data.UpdateResult
import jukebox.music.ui.components.ChangelogBody
import jukebox.music.ui.components.UpdateDialog
import jukebox.music.ui.components.GlassEdgeColor
import jukebox.music.ui.components.GlassEdgeWidth
import jukebox.music.ui.components.glassEnabled
import jukebox.music.ui.components.glassIndicatorTint
import jukebox.music.ui.components.glassOnColor
import jukebox.music.ui.components.lightweightGlassSurface
import jukebox.music.ui.theme.BorderBlack
import jukebox.music.ui.theme.VoxPalette
import jukebox.music.updater.autoClearOldApks
import jukebox.music.updater.clearDownloadedApks
import jukebox.music.updater.getDownloadedApkCount

/**
 * The "App updates" settings section.
 *
 * Echo's model, in Jukebox clothes: the status row and the update window both
 * lead to the official site, which runs the 30-second ad gate before handing
 * the APK over to GitHub. The section also carries the stable/beta channel
 * switches, the notification switch, installer cleanup and a What's New card.
 */
@Composable
fun UpdateSettingsSection(
    pal: VoxPalette
) {
    val glassOn = glassEnabled()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val autoCheck by UpdatePrefs.autoCheck.collectAsState()
    val notifications by UpdatePrefs.notifications.collectAsState()
    val betaUpdates by UpdatePrefs.betaUpdates.collectAsState()
    val available by UpdatePrefs.updateAvailable.collectAsState()
    val availableVersion by UpdatePrefs.availableVersion.collectAsState()
    val lastChecked by UpdatePrefs.lastChecked.collectAsState()
    var apkCount by remember { mutableStateOf(0) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateResult?>(null) }
    var checking by remember { mutableStateOf(false) }
    var latestRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var loadingNotes by remember { mutableStateOf(true) }

    // No BuildConfig in this module — read the installed version instead.
    val currentVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }

    val runCheck: () -> Unit = {
        scope.launch {
            if (checking) return@launch
            checking = true
            updateResult = null
            val result = UpdateChecker.check(
                context,
                includeBeta = UpdatePrefs.shouldCheckBeta(context)
            )
            updateResult = result
            when (result) {
                is UpdateResult.UpdateAvailable ->
                    UpdatePrefs.setAvailable(true, result.latestVersion)
                is UpdateResult.UpToDate -> UpdatePrefs.setAvailable(false)
                is UpdateResult.Error -> Unit
            }
            UpdatePrefs.setLastChecked("Just now")
            checking = false
        }
    }

    LaunchedEffect(Unit) {
        // Idempotent: safe even once MainActivity starts calling init too.
        UpdatePrefs.init(context)
        autoClearOldApks(context)
        apkCount = getDownloadedApkCount(context)
    }

    // Keep the What's New card honest when the channel switch flips.
    LaunchedEffect(betaUpdates) {
        loadingNotes = true
        latestRelease = UpdateChecker.fetchLatestRelease(betaUpdates)
        loadingNotes = false
    }

    // Opening the update window runs a fresh check.
    LaunchedEffect(showUpdateDialog) {
        if (showUpdateDialog) runCheck()
    }

    // Section label — identical look to SettingsScreen's private header,
    // inlined so this file stands alone.
    Text(
        "APP UPDATES",
        fontWeight = FontWeight.Black,
        fontSize = 12.sp,
        color = pal.yellow,
        modifier = Modifier.padding(start = 4.dp)
    )

    Spacer(modifier = Modifier.height(10.dp))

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
                .then(if (glassOn) Modifier.lightweightGlassSurface(cardShape) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, cardShape)
        ) {
            // Status row — installed version, or the last check's red flag.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)
                    .clickable { showUpdateDialog = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = null,
                    tint = pal.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        "System update",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    if (available) {
                        Text(
                            if (availableVersion.isNotBlank()) "New update available: $availableVersion"
                            else "New update available",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            "Version $currentVersion",
                            fontSize = 11.sp,
                            color = pal.onSurface
                        )
                    }
                }
            }

            Text(
                "Updates open the official Jukebox site. The ads there fund development; the app stays ad-free.",
                fontSize = 11.sp,
                color = pal.onSurface,
                modifier = Modifier.padding(start = 44.dp, end = 12.dp, bottom = 10.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (glassOn) Modifier.lightweightGlassSurface(RoundedCornerShape(12.dp), surfaceTint = glassIndicatorTint()) else Modifier.background(pal.yellow))
                        .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, RoundedCornerShape(12.dp))
                        .clickable { showUpdateDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (available) "VIEW UPDATE" else "CHECK FOR UPDATES",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = if (glassOn) glassOnColor() else pal.onSurface
                    )
                }
            }

            if (lastChecked.isNotBlank()) {
                Text(
                    "Last checked: $lastChecked",
                    fontSize = 11.sp,
                    color = pal.onSurface,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )

            UpdateToggleRow(
                pal = pal,
                title = "Auto-check for updates",
                subtitle = "Check when the app starts",
                checked = autoCheck,
                onCheckedChange = { enabled ->
                    scope.launch { UpdatePrefs.setAutoCheck(enabled) }
                }
            )
            UpdateToggleRow(
                pal = pal,
                title = "Update notifications",
                subtitle = "Notify when an update is ready",
                checked = notifications,
                onCheckedChange = { enabled ->
                    scope.launch { UpdatePrefs.setNotifications(enabled) }
                }
            )
            UpdateToggleRow(
                pal = pal,
                title = "Beta updates",
                subtitle = "Include pre-release builds",
                checked = betaUpdates,
                onCheckedChange = { enabled ->
                    scope.launch { UpdatePrefs.setBetaUpdates(enabled) }
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (glassOn) GlassEdgeWidth else 3.dp)
                    .background(if (glassOn) GlassEdgeColor else BorderBlack)
            )

            // Downloaded installers, with clearing. The public funnel no longer
            // creates these; this keeps old direct downloads manageable.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Downloaded installers",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = pal.onSurface
                    )
                    Text(
                        if (apkCount == 0) "No installers kept"
                        else "$apkCount installer${if (apkCount == 1) "" else "s"} kept",
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Text(
                    "CLEAR",
                    modifier = Modifier
                        .clickable {
                            scope.launch(Dispatchers.IO) {
                                clearDownloadedApks(context)
                                apkCount = getDownloadedApkCount(context)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = pal.pink
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        "WHAT'S NEW",
        fontWeight = FontWeight.Black,
        fontSize = 12.sp,
        color = pal.yellow,
        modifier = Modifier.padding(start = 4.dp)
    )
    Spacer(modifier = Modifier.height(10.dp))

    val release = latestRelease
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
                .then(if (glassOn) Modifier.lightweightGlassSurface(cardShape) else Modifier.background(pal.surface))
                .border(if (glassOn) GlassEdgeWidth else 3.dp, if (glassOn) GlassEdgeColor else BorderBlack, cardShape)
                .padding(14.dp)
        ) {
            if (loadingNotes) {
                Text(
                    "Loading release notes…",
                    fontSize = 12.sp,
                    color = pal.onSurface
                )
            } else if (release == null) {
                Text(
                    "Release notes will appear here after the next GitHub release.",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = pal.onSurface
                )
            } else {
                Text(
                    "Jukebox ${release.version}",
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = pal.onSurface
                )
                if (release.releaseDate.isNotBlank()) {
                    Text(
                        release.releaseDate,
                        fontSize = 11.sp,
                        color = pal.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (release.description.isNullOrBlank() && release.changelog.isEmpty()) {
                    Text(
                        "No release notes for this build yet.",
                        fontSize = 12.sp,
                        color = pal.onSurface
                    )
                } else {
                    ChangelogBody(release.changelog, release.description)
                }
            }
        }
    }

    if (showUpdateDialog) {
        UpdateDialog(
            checking = checking,
            result = updateResult,
            onDismiss = { showUpdateDialog = false },
            onRetry = runCheck,
            onOpenWebsite = {
                val version = (updateResult as? UpdateResult.UpdateAvailable)?.latestVersion
                showUpdateDialog = false
                if (!JukeboxLinks.openWebsite(context, version)) {
                    Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun UpdateToggleRow(
    pal: VoxPalette,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = pal.onSurface
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = pal.onSurface
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = pal.yellow,
                checkedTrackColor = pal.yellow.copy(alpha = 0.5f),
                uncheckedThumbColor = pal.onSurface,
                uncheckedTrackColor = pal.onSurface.copy(alpha = 0.3f)
            )
        )
    }
}

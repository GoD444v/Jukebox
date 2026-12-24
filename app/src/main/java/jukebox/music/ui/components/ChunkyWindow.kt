package jukebox.music.ui.components

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import jukebox.music.data.PlayerAppearancePrefs
import jukebox.music.ui.theme.BorderBlack

/**
 * Immersive "real full screen": status bar AND nav bar hidden. Everything is
 * restored on dispose, so leaving the screen (back gesture, sheet close, config
 * change) always brings the bars back.
 *
 * Works both on the Activity window and inside a Compose [Dialog] — the dialog
 * case is what full-screen lyrics uses, and a Dialog owns its own window, so
 * hiding bars on the Activity alone would leave the dialog's bars visible.
 *
 * `lockPortrait` is OFF by default and must stay off for any caller inside a
 * Dialog. Writing `requestedOrientation` from a Dialog mutates the *Activity*,
 * and if the device is actually in landscape that change RECREATES the
 * Activity: every `remember` in MainActivity resets (current tab back to home,
 * sheet closed) and the dialog is destroyed while it is open. The user is
 * silently returned to a different screen, and the next back press finds no
 * handler and exits to the launcher. Only lock portrait from a caller that owns
 * the whole Activity and can afford the recreation.
 */
@Composable
fun ImmersiveMode(enabled: Boolean, lockPortrait: Boolean = false) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    DisposableEffect(enabled, lockPortrait, view, activity) {
        if (!enabled) return@DisposableEffect onDispose { }
        // DialogWindowProvider only exists inside a Dialog; otherwise use the Activity.
        val window = (view.parent as? DialogWindowProvider)?.window ?: activity?.window
            ?: return@DisposableEffect onDispose { }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val wasPortrait = activity?.requestedOrientation

        // Swipe from the edge brings the bars back temporarily instead of
        // stranding the user with no way out.
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (lockPortrait) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            if (lockPortrait) {
                activity?.requestedOrientation =
                    wasPortrait ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Small modal window. It follows the Liquid Glass style: ON gives the dark
 * glass panel (screen behind strongly blurred + dark tint, thin light rim,
 * white text — the Echo overflow-menu look); OFF gives the chunky opaque
 * panel (theme surface, 3dp ink border, offset shadow, dark text).
 *
 * `scrollContent` is OFF by default and that default matters. Wrapping the
 * content in a scroll container makes the main axis unbounded, and a direct
 * `Modifier.weight(1f)` child of the content scope then measures to zero
 * height — it vanishes with no error. Only the caller knows whether its
 * content is flat children or can be taller than the screen, so the ones that
 * need it ask for it: the title stays pinned and the content scrolls under it.
 */
@Composable
fun ChunkyWindow(
    title: String,
    onDismissRequest: () -> Unit,
    onBack: (() -> Unit)? = null,
    scrollContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    val chunkyShape = RoundedCornerShape(20.dp)
    // Headroom for the status bar and the nav bar, measured off the real
    // screen so the window never lands under the system bars.
    val maxContentHeight = LocalConfiguration.current.screenHeightDp.dp - 128.dp
    val menuTypography = MaterialTheme.typography
    // App-wide Liquid Glass: with the master switch on, windows/menus get
    // Laya's glass surface (theme-adaptive tint, hairline) over the dialog
    // backdrop sibling layer; off, the chunky opaque panel below.
    val glassOn = PlayerAppearancePrefs.liquidMenusEffective &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        LocalDialogBackdrop.current != null

    @Composable
    fun ColumnScope.WindowBody() {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Back arrow in the window's top-left, matching the player.
            if (onBack != null) {
                if (glassOn) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            .border(GlassEdgeWidth, GlassEdgeColor, RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Box {
                        Box(
                            modifier = Modifier
                                .offset(x = 3.dp, y = 3.dp)
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.outline)
                        )
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(2.5.dp, BorderBlack, RoundedCornerShape(12.dp))
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                title,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (scrollContent) {
            // content = content, not content(): the lambda is
            // ColumnScope-scoped and Column provides that scope, so the
            // groups inside keep working unchanged.
            Column(
                modifier = Modifier
                    .heightIn(max = maxContentHeight)
                    .verticalScroll(rememberScrollState()),
                content = content
            )
        } else {
            content()
        }
    }

    Dialog(onDismissRequest = onDismissRequest) {
        if (glassOn) {
            // Laya glass window: static sibling backdrop layer behind the
            // scrolling content, cached in its own graphicsLayer so the blur
            // renders once instead of on every scroll frame.
            Box(modifier = Modifier.fillMaxWidth()) {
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
                        .padding(16.dp)
                ) {
                    WindowBody()
                }
            }
        } else {
            // Chunky opaque panel (Liquid Glass off): theme surface, ink
            // border and offset shadow, exactly as before the glass menus.
            Box {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 6.dp, y = 6.dp)
                        .clip(chunkyShape)
                        .background(MaterialTheme.colorScheme.outline)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(chunkyShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(3.dp, BorderBlack, chunkyShape)
                        .padding(16.dp)
                ) {
                    WindowBody()
                }
            }
        }
    }
}

/** Full-width extruded action inside a [ChunkyWindow] or a settings card. */
@Composable
fun ChunkyAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.tertiary,
    icon: ImageVector? = null,
    height: Dp = 48.dp
) {
    val shape = RoundedCornerShape(14.dp)
    // Inside a dark-glass menu: translucent light fill, white ink, thin rim,
    // no extruded shadow — the passed [color] only paints buttons outside menus.
    val darkMenu = LocalDarkGlassMenu.current
    val glassOn = glassEnabled()
    val ink = if (glassOn) glassOnColor() else if (darkMenu) Color.White else MaterialTheme.colorScheme.onSurface
    Box(modifier = modifier) {
        if (!glassOn && !darkMenu) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(shape)
                .then(
                    if (glassOn) Modifier.lightweightGlassSurface(shape, surfaceTint = glassIndicatorTint())
                    else Modifier.background(if (darkMenu) Color.White.copy(alpha = 0.16f) else color)
                )
                .border(
                    if (glassOn) GlassEdgeWidth else if (darkMenu) 1.dp else 3.dp,
                    if (glassOn) GlassEdgeColor else if (darkMenu) Color.White.copy(alpha = 0.38f) else BorderBlack,
                    shape
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                label,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp,
                color = ink
            )
        }
    }
}

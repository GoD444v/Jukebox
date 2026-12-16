package jukebox.music

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Public links used by the update funnel.
 *
 * The app deliberately hands users to the website instead of downloading the
 * APK itself. The site is the ad-supported front door; GitHub Releases stays
 * the source of truth for the file. The URL lives in `strings.xml` so a custom
 * domain can be adopted without touching Kotlin.
 */
object JukeboxLinks {
    /**
     * The update page. [version] pins the download to a specific release tag,
     * so a beta user does not land on the site and receive the stable APK.
     */
    fun website(context: Context, version: String? = null): String {
        val base = context.getString(R.string.website_url)
        val tag = version?.trim().orEmpty()
        if (tag.isEmpty()) return base
        val separator = if (base.contains('?')) '&' else '?'
        return base + separator + "tag=" + Uri.encode(tag)
    }

    /** Opens the update page, which starts the site's 30-second download gate. */
    fun openWebsite(context: Context, version: String? = null): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(website(context, version)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess
}

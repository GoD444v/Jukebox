package jukebox.music.player

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import jukebox.music.R
import jukebox.music.data.download.JukeboxDownloads

/**
 * Foreground service that keeps downloads alive and shows their progress.
 *
 * Media3 builds the progress notification via [DownloadNotificationHelper]; this
 * subclass adds only what the base class lacks: a "remove all" action, and
 * terminal notifications when a download completes or fails, so a download
 * that finishes off-screen is visible instead of silently vanishing.
 *
 * The scheduler is [PlatformScheduler] (JobScheduler), not WorkManager — the
 * reference implementation makes the same choice, and Media3 already persists its
 * own index and requirements, so a second scheduler would be a parallel source
 * of truth.
 */
// DownloadService / DownloadManager / DownloadNotificationHelper are all
// @UnstableApi; declared in Java so kotlinc only warns, but the IDE flags it.
@UnstableApi
class JukeboxDownloadService : DownloadService(
    NOTIFICATION_ID,
    FOREGROUND_UPDATE_INTERVAL_MS,
    CHANNEL_ID,
    // Must be a real string: DownloadService.onCreate hands this to
    // NotificationUtil.createNotificationChannel, which calls getString() on it. Media3's
    // own placeholder here is 0, and getString(0) throws Resources.NotFoundException,
    // killing the service the moment a download starts. The description is never
    // dereferenced, so 0 is correct there.
    R.string.jukebox_download_channel_name,
    /* channelDescriptionResourceId= */ 0
) {

    private val notificationHelper: DownloadNotificationHelper by lazy {
        DownloadNotificationHelper(this, CHANNEL_ID)
    }

    override fun getDownloadManager(): DownloadManager {
        JukeboxDownloads.init(applicationContext)
        return JukeboxDownloads.manager
    }

    override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int
    ): Notification {
        val label = if (downloads.size == 1) {
            // Goes through titleOf, not request.data directly: since Task 4 that field
            // holds a SongCodec-encoded "title␟artist␟artwork" string, so reading it raw
            // would put the whole triple into the notification.
            JukeboxDownloads.titleOf(downloads[0])
        } else {
            resources.getQuantityString(R.plurals.jukebox_download_count, downloads.size, downloads.size)
        }
        return Notification.Builder.recoverBuilder(
            this,
            notificationHelper.buildProgressNotification(
                this,
                NOTIFICATION_ICON,
                /* contentIntent= */ null,
                label,
                downloads,
                notMetRequirements
            )
        ).addAction(
            Notification.Action.Builder(
                Icon.createWithResource(this, android.R.drawable.ic_menu_delete),
                getString(R.string.jukebox_cancel_downloads),
                PendingIntent.getService(
                    this,
                    0,
                    Intent(this, JukeboxDownloadService::class.java).setAction(ACTION_REMOVE_ALL),
                    PendingIntent.FLAG_IMMUTABLE
                )
            ).build()
        ).build()
    }

    /**
     * Terminal notifications: the foreground progress notification disappears
     * when the last download finishes, so without these a completed (or
     * failed) download that nobody watched would leave no trace.
     */
    private val terminalListener = object : DownloadManager.Listener {
        override fun onDownloadChanged(
            downloadManager: DownloadManager,
            download: Download,
            finalException: Exception?
        ) {
            val label = JukeboxDownloads.titleOf(download)
            when (download.state) {
                Download.STATE_COMPLETED -> {
                    val n = notificationHelper.buildDownloadCompletedNotification(
                        this@JukeboxDownloadService,
                        NOTIFICATION_ICON,
                        /* contentIntent= */ null,
                        label
                    )
                    NotificationUtil.setNotification(
                        this@JukeboxDownloadService,
                        COMPLETED_ID_BASE + (download.request.id.hashCode() and 0xFF),
                        n
                    )
                }
                Download.STATE_FAILED -> {
                    val n = notificationHelper.buildDownloadFailedNotification(
                        this@JukeboxDownloadService,
                        NOTIFICATION_ICON,
                        /* contentIntent= */ null,
                        label
                    )
                    NotificationUtil.setNotification(
                        this@JukeboxDownloadService,
                        FAILURE_ID_BASE + (download.request.id.hashCode() and 0xFF),
                        n
                    )
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        JukeboxDownloads.init(applicationContext)
        JukeboxDownloads.manager.addListener(terminalListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_REMOVE_ALL) {
            JukeboxDownloads.manager.currentDownloads.forEach {
                JukeboxDownloads.manager.removeDownload(it.request.id)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        JukeboxDownloads.manager.removeListener(terminalListener)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "jukebox_downloads"
        const val NOTIFICATION_ID = 1001
        const val JOB_ID = 1001
        const val ACTION_REMOVE_ALL = "jukebox.music.action.REMOVE_ALL_DOWNLOADS"
        private const val FOREGROUND_UPDATE_INTERVAL_MS = 1000L
        private const val FAILURE_ID_BASE = 2000
        private const val COMPLETED_ID_BASE = 3000
        private const val NOTIFICATION_ICON = android.R.drawable.stat_sys_download
    }
}

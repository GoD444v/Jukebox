package jukebox.music

import android.app.Application
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import jukebox.music.data.AppSettings
import jukebox.music.data.BlockedSongs
import jukebox.music.data.BlockedArtists
import jukebox.music.data.SubscribedArtists
import jukebox.music.data.ExtensionSources
import jukebox.music.data.HiddenLocalSongs
import jukebox.music.data.LikeStore
import jukebox.music.data.PlaylistDetailCache
import jukebox.music.data.auth.AccountLibrary
import jukebox.music.data.auth.YtCookieStore
import jukebox.music.player.JukeboxEqualizer
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.ui.components.LocalAlbumArtFetcher
import java.io.File
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@UnstableApi
class JukeboxApplication : Application(), SingletonImageLoader.Factory {

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val STREAM_CACHE_DIR = "media_cache"
        private const val DOWNLOAD_CACHE_DIR = "download_cache"
        private const val STREAM_CACHE_SIZE_BYTES = 500L * 1024 * 1024

        @Volatile
        private var cacheInstance: SimpleCache? = null

        @Volatile
        private var downloadCacheInstance: SimpleCache? = null

        @Volatile
        private var cacheDataSourceFactoryInstance: CacheDataSource.Factory? = null

        @Volatile
        private var appInstance: JukeboxApplication? = null

        /**
         * ONE database provider shared by both caches and by Media3's own
         * DownloadIndex. Media3's documented pattern — SimpleCache and
         * DownloadManager must share it, or the download index lands in a
         * second, clashing database.
         */
        @Volatile
        private var databaseProviderInstance: StandaloneDatabaseProvider? = null

        private fun databaseProvider(app: Application): StandaloneDatabaseProvider =
            databaseProviderInstance ?: synchronized(this) {
                databaseProviderInstance
                    ?: StandaloneDatabaseProvider(app).also { databaseProviderInstance = it }
            }

        /**
         * The shared provider. Media3's DownloadIndex MUST be built on the same
         * provider as the SimpleCache instances — a second StandaloneDatabaseProvider
         * opens the same default-named SQLite file and the two fight over it.
         */
        fun getDatabaseProvider(): StandaloneDatabaseProvider =
            databaseProvider(appInstance ?: throw IllegalStateException("JukeboxApplication not initialized"))

        fun getCache(): SimpleCache {
            return cacheInstance ?: synchronized(this) {
                cacheInstance ?: createCache().also { cacheInstance = it }
            }
        }

        /**
         * The offline store. Deliberately a SEPARATE cache from [getCache] and
         * deliberately NO eviction: a song the user asked to keep must not be
         * dropped because they streamed enough other music to trip the LRU. The
         * split is what makes that possible — the streaming cache can stay a
         * cheap 500MB LRU while downloads are kept until the user removes them.
         */
        fun getDownloadCache(): SimpleCache {
            return downloadCacheInstance ?: synchronized(this) {
                downloadCacheInstance ?: createDownloadCache().also { downloadCacheInstance = it }
            }
        }

        fun getCacheDataSourceFactory(): CacheDataSource.Factory {
            return cacheDataSourceFactoryInstance ?: synchronized(this) {
                cacheDataSourceFactoryInstance ?: createCacheDataSourceFactory()
                    .also { cacheDataSourceFactoryInstance = it }
            }
        }

        private fun createCache(): SimpleCache {
            val app = appInstance ?: throw IllegalStateException("JukeboxApplication not initialized")
            val cacheDir = File(app.cacheDir, STREAM_CACHE_DIR)
            // Laya's song-cache limit: the ceiling is a setting now. The
            // evictor is built once with the cache, so a changed limit
            // applies on the next app start (the Settings row says so).
            val limitMb = jukebox.music.data.AppSettings.songCacheLimitMb.value.coerceIn(50, 8192)
            val evictor = LeastRecentlyUsedCacheEvictor(limitMb * 1024L * 1024L)
            return SimpleCache(cacheDir, evictor, databaseProvider(app))
        }

        private fun createDownloadCache(): SimpleCache {
            val app = appInstance ?: throw IllegalStateException("JukeboxApplication not initialized")
            val cacheDir = File(app.cacheDir, DOWNLOAD_CACHE_DIR)
            return SimpleCache(cacheDir, NoOpCacheEvictor(), databaseProvider(app))
        }

        private fun createCacheDataSourceFactory(): CacheDataSource.Factory {
            val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            return CacheDataSource.Factory()
                .setCache(getCache())
                .setUpstreamDataSourceFactory(httpDataSourceFactory)
                .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE)
        }

        fun getCacheDirectory(): File {
            val app = appInstance ?: throw IllegalStateException("JukeboxApplication not initialized")
            return File(app.cacheDir, STREAM_CACHE_DIR)
        }

        fun getDownloadCacheDirectory(): File {
            val app = appInstance ?: throw IllegalStateException("JukeboxApplication not initialized")
            return File(app.cacheDir, DOWNLOAD_CACHE_DIR)
        }

        /**
         * Clears the STREAMING cache only. Downloads live in their own cache and
         * are not touched — the Settings button is labelled "Clear cache", and
         * silently deleting the songs someone explicitly saved offline would be
         * the worst possible reading of that label.
         */
        fun clearCache() {
            cacheInstance?.release()
            cacheInstance = null
            cacheDataSourceFactoryInstance = null
            appInstance?.let { File(it.cacheDir, STREAM_CACHE_DIR).deleteRecursively() }
        }

        /** Removes every downloaded song. Separate from [clearCache] on purpose. */
        fun clearDownloads() {
            downloadCacheInstance?.release()
            downloadCacheInstance = null
            appInstance?.let { File(it.cacheDir, DOWNLOAD_CACHE_DIR).deleteRecursively() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Before everything: a crash during startup init must also funnel into
        // the shareable crash screen instead of vanishing into logcat.
        CrashHandler.install(this)
        appInstance = this
        // First: every other component below reads a setting (download ceiling,
        // playback automation, sync switch), and they read them synchronously.
        AppSettings.init(this)
        jukebox.music.data.KatePlayerPrefs.init(this)
        // Initialize downloads at app startup so the download button in the player
        // sheet works even if the user never opened the Downloads tab
        JukeboxDownloads.init(this)
        // Before any composable reads BlockedSongs.filter — the block list must be
        // loaded from DataStore before the first Search/Home render, not after.
        BlockedSongs.init(this)
        BlockedArtists.init(this)
        SubscribedArtists.init(this)
        ExtensionSources.init(this)
        // Same rule for the Local tab's exclusion list: it filters the scan result
        // on first composition, so it has to be on hand before that.
        HiddenLocalSongs.init(this)
        // The session cookie and the local like mirror must exist before the
        // search repository is constructed anywhere — including entry points
        // that never open MainActivity (playback service, download worker).
        // Otherwise the tube is built cookie-less and every like sync 401s
        // until a restart.
        YtCookieStore.init(this)
        jukebox.music.data.SearchRepository.initPlayerConfig(this)
        jukebox.music.data.PlaybackDiagnostics.init(this)
        // Echo's startup warm-up: resolve the YouTube hosts off the main
        // thread and build the shared session client/extractor now, so the
        // first Home browse and first tap do not pay DNS/client cold costs.
        startupScope.launch {
            listOf("music.youtube.com", "youtubei.googleapis.com", "googlevideo.com")
                .forEach { host -> runCatching { InetAddress.getByName(host) } }
        }
        jukebox.music.data.SearchRepository.prewarm()
        LikeStore.init(this)
        // Before PlaylistsScreen reads it: restores the last known YouTube playlist
        // list from disk so the account section renders with no connection instead
        // of sitting on "Loading your playlists…" forever.
        AccountLibrary.init(this)
        // Same offline story one level down: the last fetched tracklist of each
        // YouTube playlist/album, so its detail page lists songs with no connection.
        PlaylistDetailCache.init(this)
        // Before PlaybackService can attach the Equalizer: the saved on/off, preset
        // and band levels must be read before the audio session id arrives.
        JukeboxEqualizer.init(this)
    }

    /**
     * Coil reads local album art through MediaStore. The stock content fetcher
     * only opens images, so albumart and audio track URIs resolved to nothing and
     * every local row fell back to its title letter even when the file carried a
     * cover. Registering our own fetcher fixes the list, mini player, full player
     * and palette extraction in one place.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(LocalAlbumArtFetcher.Factory())
            }
            .build()
    }
}

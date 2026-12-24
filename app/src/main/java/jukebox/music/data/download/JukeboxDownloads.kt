package jukebox.music.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import jukebox.music.JukeboxApplication
import jukebox.music.data.AppSettings
import jukebox.music.data.LyricsRepository
import jukebox.music.data.SearchRepository
import jukebox.music.data.StreamQuality
import jukebox.music.data.db.JukeboxDatabase
import jukebox.music.data.models.SearchResult
import jukebox.music.player.JukeboxDownloadService
import jukebox.music.player.chunked
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Offline downloads, built on Media3's own [DownloadManager] rather than a
 * hand-rolled OkHttp loop. That choice buys retry, network requirements, the
 * foreground notification and restarts for free.
 *
 * The data-source chain is the load-bearing part, and it mirrors playback's:
 *
 *   download  :  [ playerCache (read-only) -> network ]  -> writes into downloadCache
 *   playback  :  [ downloadCache (read-only) -> [ playerCache -> network ] ]
 *
 * Because the download reads the player cache first, downloading a song you
 * already streamed reuses the bytes already on disk instead of fetching them
 * again. Because playback reads the download cache first, a saved song plays
 * from disk with no localUri check and no "is it downloaded?" branch.
 *
 * A download's cache key is the bare videoId, set by [enqueue] via
 * setCustomCacheKey. Do not assume it is a resolved stream URL: Media3 takes the
 * DataSpec key from setCustomCacheKey, not from the request id, and that
 * distinction was the cause of a bug where every download failed on DNS.
 */
@UnstableApi
object JukeboxDownloads {

    private const val MAX_PARALLEL_DOWNLOADS = 4

    /**
     * 1MB per range request. googlevideo serves a continuous response at playback
     * pace (~15kB/s) but a bounded range at line rate, which is the difference
     * between a download that finishes in seconds and one that crawls — and then
     * sits at 99% while the last throttled bytes trickle in.
     */
    private const val CHUNK_SIZE_BYTES = 1024L * 1024L

    /** Placeholder URI: the resolver swaps in the real, short-lived stream URL. */
    private const val IDLE_URI_PREFIX = "https://jukebox.local/"

    private val searchRepository = SearchRepository()

    /** Completes when the in-memory map first reflects the download index
     *  (see [rehydrateDownloads]). Search/library callers await this instead
     *  of reading a still-empty map in the first seconds after launch. */
    private val rehydrated = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Outlives any single call: the settings collectors run for the process lifetime. */
    private val settingsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** videoId -> live [Download]. Seeded from Media3's index so it survives restarts. */
    private val _downloads = MutableStateFlow<Map<String, Download>>(emptyMap())
    val downloads: Flow<Map<String, Download>> = _downloads

    /**
     * Whether [videoId] has a completed download whose bytes are on disk.
     *
     * This is the gate that lets playback start with no network at all. The player
     * resolves a stream URL before every play, so with the radio off that lookup fails
     * and the song never starts — even though the bytes are sitting in the download
     * cache. Checking this first is what turns "downloaded" into "plays offline".
     *
     * Reads the in-memory map, which [rehydrateDownloads] repopulates from the index on
     * startup, so it is accurate across a process restart without touching SQLite here.
     */
    fun isDownloaded(videoId: String): Boolean =
        _downloads.value[videoId]?.state == Download.STATE_COMPLETED

    /**
     * Media3's state for [videoId], or null when no request for it exists.
     *
     * Exposed so a batch job (a whole playlist being saved as files) can tell "still
     * running" from "failed" without subscribing to [downloads] for each song — polling
     * one int is all it needs, and a failed download must not burn the timeout.
     */
    fun stateOf(videoId: String): Int? = _downloads.value[videoId]?.state

    /**
     * A URI that is never dereferenced, for a song whose bytes are already on disk.
     *
     * The download cache is keyed on `cacheKey` (the video id), not on the URI, so a
     * placeholder URI is served entirely from disk by [buildMediaItem]'s
     * `setCustomCacheKey` and the network is never touched. Same trick [enqueue] uses at
     * download time, where the placeholder is swapped for a real URL by
     * [resolveStreamUri] — except offline there is nothing to swap it for, and nothing
     * needs to be.
     */
    fun offlinePlaceholderUri(videoId: String): String = IDLE_URI_PREFIX + videoId

    private var appContext: Context? = null

    private var downloadManager: DownloadManager? = null

    /**
     * Keeps the built-in Downloaded playlist in step with the index. Set by [init]
     * before the DownloadManager exists, because the manager's listener is what feeds it.
     */
    private var playlistSync: DownloadedPlaylistSync? = null

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The shared instance. [init] must have run; every caller does so first. */
    val manager: DownloadManager
        get() = checkNotNull(downloadManager) { "JukeboxDownloads.init(context) was never called" }

    private val rehydrateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        if (downloadManager != null) return
        synchronized(this) {
            if (downloadManager != null) return
            appContext = context.applicationContext
            DownloadPrefs.init(context)
            playlistSync = DownloadedPlaylistSync(
                JukeboxDatabase.getDatabase(context).playlistDao()
            )
            downloadManager = build(context.applicationContext)
            // Rehydrate on a background thread to avoid blocking the main thread
            rehydrateScope.launch {
                rehydrateDownloads()
            }
            // Observe network state to reactively update download requirements
            observeNetworkState()
        }
    }

    /**
     * Repairs the Downloaded playlist after a process kill. Listener events are
     * delivered in-process only, so a download that completed while the app was dead
     * never reached the playlist and nothing else would ever correct it.
     *
     * Called when the playlists screen opens rather than from [init]: init must stay
     * free of database writes, and repairing a list nobody is looking at is work
     * thrown away. No-ops until [init] has run.
     *
     * The IO dispatcher is not optional. getDownloads() is a blocking SQLite read, and
     * callers reach this from viewModelScope, which is Dispatchers.Main.
     */
    suspend fun reconcileDownloadedPlaylist() = withContext(Dispatchers.IO) {
        val sync = playlistSync ?: return@withContext
        val dm = downloadManager ?: return@withContext
        val indexed = dm.downloadIndex.getDownloads().use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val d = cursor.download
                    if (d.state != Download.STATE_COMPLETED) continue
                    songOf(d)?.let { add(DownloadedSong.from(it)) }
                }
            }
        }
        sync.reconcile(indexed)
    }

    private fun build(app: Context): DownloadManager {
        // Sync writes to Room, not to Media3, so it cannot be reached from this object's
        // own listener without a DAO. Supplied by init() before build() runs.
        val sync = checkNotNull(playlistSync) { "JukeboxDownloads.playlistSync was never set" }
        // Range reads, not one open-ended GET: googlevideo throttles the latter to
        // roughly playback speed, which is why a download used to crawl and then
        // stall a byte short of the end. Same chunk size playback uses.
        val httpFactory = DefaultHttpDataSource.Factory().chunked(CHUNK_SIZE_BYTES)
        val network = evictingStreams(httpFactory)

        // Read-only view of the STREAM cache: a song already streamed while being
        // downloaded is served from what is on disk. setCacheWriteDataSinkFactory(null)
        // is what makes it read-only — without it this would write into the
        // streaming cache and fight its LRU evictor.
        val playerCacheReader = CacheDataSource.Factory()
            .setCache(JukeboxApplication.getCache())
            .setUpstreamDataSourceFactory(network)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val resolver = ResolvingDataSource.Factory(
            playerCacheReader,
            ResolvingDataSource.Resolver { dataSpec -> resolveStreamUri(dataSpec) }
        )

        val dm = DownloadManager(
            app,
            JukeboxApplication.getDatabaseProvider(),
            JukeboxApplication.getDownloadCache(),
            resolver,
            Executors.newFixedThreadPool(MAX_PARALLEL_DOWNLOADS)
        )
        dm.maxParallelDownloads = MAX_PARALLEL_DOWNLOADS
        // Settings can change the ceiling live; the pool above stays fixed so a
        // lowered limit never leaves idle threads unused.
        settingsScope.launch {
            AppSettings.downloadLimit.state.collect { dm.maxParallelDownloads = it.coerceIn(1, MAX_PARALLEL_DOWNLOADS) }
        }
        dm.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?
            ) {
                _downloads.value = _downloads.value.toMutableMap()
                    .apply { put(download.request.id, download) }
                // Completions are the only progress event Media3 emits (updateProgress
                // writes the index without notifying), and the one the Downloaded
                // playlist cares about.
                if (download.state == Download.STATE_COMPLETED) {
                    val song = songOf(download)
                    if (song != null) {
                        syncScope.launch { sync.onCompleted(song) }
                        // Lyrics ride along with the download (Echo stores a lyrics
                        // row beside the song the same way): fetch now, while the
                        // network that just delivered the audio is still there, and
                        // persist to the lyrics disk cache. Opening the song offline
                        // later then finds its lyrics on disk instead of asking for
                        // a connection. Best-effort — a lyrics miss must never fail
                        // or delay the download itself.
                        appContext?.let { ctx ->
                            syncScope.launch {
                                runCatching {
                                    LyricsRepository(
                                        cacheDirProvider = {
                                            java.io.File(ctx.cacheDir, "lyrics")
                                        }
                                    ).getSyncedLyrics(
                                        song.title, song.artist, 0L, song.videoId
                                    )
                                }
                            }
                        }
                    }
                }
            }

            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                _downloads.value = _downloads.value.toMutableMap()
                    .apply { remove(download.request.id) }
                syncScope.launch { sync.onRemoved(download.request.id) }
            }
        })

        return dm
    }

    /**
     * Rehydrate from Media3's persisted index. Without this the queue is
     * empty after an app restart even though the songs are still on disk.
     * Runs on [Dispatchers.IO] to avoid blocking the main thread.
     */
    private fun rehydrateDownloads() {
        try {
            val dm = downloadManager ?: return
            dm.downloadIndex.getDownloads().use { cursor ->
                val seeded = mutableMapOf<String, Download>()
                while (cursor.moveToNext()) {
                    seeded[cursor.download.request.id] = cursor.download
                }
                _downloads.value = seeded
            }
        } finally {
            if (!rehydrated.isCompleted) rehydrated.complete(Unit)
        }
    }

    /** Suspends until [rehydrateDownloads] has seeded the in-memory map
     *  (running it inline on IO if the launch-time pass hasn't happened). */
    suspend fun awaitRehydrated() {
        if (!rehydrated.isCompleted) {
            withContext(Dispatchers.IO) { rehydrateDownloads() }
        }
        rehydrated.await()
    }

    /**
     * The DataSpec carries the videoId as its custom cache key (set by
     * enqueue via setCustomCacheKey), so swap in a currently-valid stream URL. Blocking
     * is fine here: this runs on DownloadManager's own fixed thread pool, never
     * the main thread.
     *
     * Resolution failure must THROW, never fall back to the placeholder URL:
     * a thrown IOException fails the attempt so Media3 retries with backoff
     * (and recovers on its own when the network returns), while returning
     * https://jukebox.local/ guarantees a bogus UnknownHostException that
     * masks the real reason.
     */
    @Throws(IOException::class)
    private fun resolveStreamUri(dataSpec: DataSpec): DataSpec {
        // Must fail loudly. Returning the DataSpec untouched looks harmless but hands
        // the placeholder URI straight to the network, which surfaces as an
        // UnknownHostException that says nothing about the real cause.
        val videoId = dataSpec.key ?: throw IOException("Download request has no custom cache key")
        val url = runBlocking(Dispatchers.IO) {
            searchRepository.getAudioStreamUrl(videoId, StreamQuality.forDownload())
        } ?: throw IOException("Could not resolve stream URL for $videoId")
        // The client that minted the URL also minted the headers it expects.
        // googlevideo compares them against the `c=` baked into the URL and 403s
        // a mismatch — which surfaces as a dead download, not as a network error.
        val headers = SearchRepository.headersForUri(url)
        return dataSpec.buildUpon()
            .setUri(Uri.parse(url))
            .setHttpRequestHeaders(headers)
            .build()
    }

    /**
     * Drops a resolved URL when the bytes it promised fail to arrive.
     *
     * Media3 retries a failed download several times; without this every retry
     * reused the same refused or truncated URL from the repository's cache until
     * its TTL expired, so the download always ended in STATE_FAILED. Dropping it
     * makes the retry mint a fresh URL instead.
     */
    private fun evictingStreams(upstream: DataSource.Factory): DataSource.Factory =
        object : DataSource.Factory {
            override fun createDataSource(): DataSource =
                EvictingDataSource(upstream.createDataSource())
        }

    private class EvictingDataSource(private val delegate: DataSource) : DataSource {
        private var videoId: String? = null

        override fun addTransferListener(transferListener: TransferListener) =
            delegate.addTransferListener(transferListener)

        override fun open(dataSpec: DataSpec): Long {
            videoId = dataSpec.key
            return failing { delegate.open(dataSpec) }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            failing { delegate.read(buffer, offset, length) }

        private inline fun <T> failing(block: () -> T): T =
            try {
                block()
            } catch (e: IOException) {
                videoId?.let { id ->
                    if (id.isNotBlank()) SearchRepository.invalidateStream(id)
                }
                throw e
            }

        override fun getUri(): Uri? = delegate.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            delegate.responseHeaders

        override fun close() = delegate.close()
    }

    /**
     * Takes the whole [SearchResult], not a bare id and title: the Downloaded playlist
     * writes its rows from the download index, and the index only ever stores what is
     * handed to it here. Passing id+title meant artist and artwork were discarded at
     * enqueue time and could never be recovered.
     */
    fun enqueue(song: SearchResult) {
        val request = DownloadRequest.Builder(song.videoId, Uri.parse(IDLE_URI_PREFIX + song.videoId))
            // Without this the DataSpec reaching the resolver has a null key, the
            // placeholder URI survives resolution, and the download fails on DNS.
            // Media3 takes the key from here, NOT from the request id.
            .setCustomCacheKey(song.videoId)
            .setData(SongCodec.encode(song).toByteArray())
            .build()
        // Echo's pattern: sendAddDownload STARTS the foreground service, and the
        // service is the ONLY thing that shows the progress notification. Passing
        // foreground=false was the bug behind "no notification appears": Media3
        // reads that flag to decide whether to ever post, so the service ran
        // headless and a download was invisible until it showed up in the list.
        DownloadService.sendAddDownload(
            checkNotNull(appContext) { "JukeboxDownloads.init(context) was never called" },
            JukeboxDownloadService::class.java,
            request,
            /* foreground= */ true
        )
    }

    fun observe(songId: String): Flow<Download?> = downloads.map { it[songId] }

    /**
     * Queues every song in [songs] that is not already on disk. Returns how many were
     * actually queued, so the caller can tell the user "nothing new" instead of claiming a
     * download that never started.
     *
     * Two filters, and the first one matters more than it looks: a playlist routinely
     * repeats a song, and [enqueue] is not idempotent, so a list with the same track three
     * times would fire three competing downloads for one file. [isDownloaded] is the second
     * — re-downloading a finished song restarts it from zero and burns the user's data.
     *
     * Deliberately not parallel and not batched: [enqueue] already hands each request to
     * Media3's own scheduler, which is what paces them.
     */
    fun enqueueAll(songs: List<SearchResult>): Int {
        val pending = pendingDownloads(songs, ::isDownloaded)
        pending.forEach { enqueue(it) }
        return pending.size
    }

    /**
     * Media3 1.6.1 has NO per-download pause: `DownloadManager` exposes only
     * pauseDownloads()/resumeDownloads() across the whole queue. Pausing that way
     * keeps every partial file and resumes exactly where it stopped, which is the
     * behaviour a user means by "pause". Removing a song is the destructive
     * option and is exposed separately as [remove].
     */
    fun pauseAll() = manager.pauseDownloads()

    fun resumeAll() = manager.resumeDownloads()

    val allPaused: Boolean get() = manager.downloadsPaused

    /** Deletes the song and its partial/complete cache data. */
    fun remove(songId: String) = manager.removeDownload(songId)

    fun setWifiOnly(wifiOnly: Boolean) {
        manager.requirements =
            if (wifiOnly) Requirements(Requirements.NETWORK_UNMETERED)
            else Requirements(Requirements.NETWORK)
    }

    /** Bytes held by finished downloads, for the Settings screen. */
    fun downloadedBytes(): Long =
        _downloads.value.values
            .filter { it.state == Download.STATE_COMPLETED }
            .sumOf { it.contentLength.coerceAtLeast(0L) }

    /** Songs fully on disk, for the auto-download ceiling. */
    fun downloadedCount(): Int =
        _downloads.value.values.count { it.state == Download.STATE_COMPLETED }

    /**
     * Downloads [song] because a setting asked for it, not because the user
     * tapped Download.
     *
     * The ceiling matters: "auto-download liked songs" with no cap can fill the
     * device silently. Past [AppSettings.autoDownloadLimit] the request is
     * dropped rather than queued, so the list does not grow unattended.
     */
    fun autoDownload(song: SearchResult) {
        if (song.videoId.isBlank() || song.videoId.startsWith("local:")) return
        if (isDownloaded(song.videoId)) return
        if (_downloads.value.size >= AppSettings.autoDownloadLimit.value) return
        enqueue(song)
    }

    /** The whole playing song for a finished download, or null if not recoverable. */
    fun songOf(download: Download): SearchResult? {
        val decoded = SongCodec.decode(String(download.request.data))
        if (decoded.title.isBlank()) return null
        return SearchResult(
            videoId = download.request.id,
            title = decoded.title,
            artist = decoded.artist,
            thumbnailUrl = decoded.thumbnailUrl
        )
    }

    /** Display title stashed on the request at enqueue time. */
    fun titleOf(download: Download): String =
        SongCodec.decode(String(download.request.data)).title.ifBlank { download.request.id }

    /**
     * Observe network state and reactively update [DownloadManager.requirements].
     * When WiFi-only is enabled and the network changes, re-apply the requirements
     * so Media3's DownloadManager picks up the new network state immediately.
     */
    fun observeNetworkState() {
        val app = appContext ?: return
        val observer = NetworkConnectivityObserver(app)
        rehydrateScope.launch {
            observer.isWifiAvailable.collect { isWifi ->
                val dm = downloadManager ?: return@collect
                val wifiOnly = DownloadPrefs.wifiOnly.value
                dm.requirements = if (wifiOnly) {
                    Requirements(Requirements.NETWORK_UNMETERED)
                } else {
                    Requirements(Requirements.NETWORK)
                }
            }
        }
    }
}

/**
 * Observes network connectivity using [ConnectivityManager.NetworkCallback].
 * Emits `true` when a WiFi network with internet capability is available.
 */
class NetworkConnectivityObserver(private val context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    val isWifiAvailable: Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isWifi())
            }

            override fun onLost(network: Network) {
                trySend(isWifi())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                caps: NetworkCapabilities
            ) {
                trySend(isWifi())
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(request, callback)
        trySend(isWifi())
        try {
            awaitCancellation()
        } finally {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }

    private fun isWifi(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/**
 * DataStore-backed preferences for download settings.
 */
object DownloadPrefs {
    private var appContext: Context? = null
    private val WIFI_ONLY = booleanPreferencesKey("wifi_only")

    private val _wifiOnly = MutableStateFlow(false)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly

    fun init(context: Context) {
        appContext = context.applicationContext
        // Load the persisted value into the StateFlow
        CoroutineScope(Dispatchers.IO).launch {
            context.applicationContext.dataStore.data.collect { prefs ->
                _wifiOnly.value = prefs[WIFI_ONLY] ?: false
            }
        }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        checkNotNull(appContext).dataStore.edit { it[WIFI_ONLY] = enabled }
    }
}

/**
 * The songs a bulk download still needs, in order: duplicates collapsed, and anything
 * [isDone] already holds dropped.
 *
 * Top-level and Android-free so DownloadAllTest can cover it on the JVM — [JukeboxDownloads]
 * itself cannot be constructed there. The dedupe is the half worth testing: [enqueue] is not
 * idempotent, so a list that repeats a track would otherwise start several competing
 * downloads for one file, and whichever finished last is the copy left on disk.
 */
internal fun pendingDownloads(
    songs: List<SearchResult>,
    isDone: (String) -> Boolean
): List<SearchResult> {
    val seen = HashSet<String>(songs.size)
    return songs.filter { seen.add(it.videoId) && !isDone(it.videoId) }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "download_prefs")

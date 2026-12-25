package jukebox.music.data.auth

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import jukebox.music.data.PlaylistDetailCache
import jukebox.music.data.SearchRepository
import jukebox.music.data.YtPlaylistRow

/** Echo's sync cooldown: a full library re-read at most every 30 minutes
 *  unless forced (pull-to-refresh, Sync now, toggle flip). */
const val SYNC_COOLDOWN_MS = 30 * 60_000L

/** Whether a (non-forced) sync is due. Pure — the test covers the edges. */
internal fun syncDue(lastSyncAt: Long, now: Long, force: Boolean): Boolean =
    force || lastSyncAt <= 0L || now - lastSyncAt >= SYNC_COOLDOWN_MS

enum class AccountSyncStatus { IDLE, SYNCING, DONE, FAILED }

data class AccountSyncState(
    val status: AccountSyncStatus = AccountSyncStatus.IDLE,
    val lastSyncAt: Long = 0L,
    val error: String? = null
)

/**
 * The account's YouTube playlists, liked albums and artist subscriptions,
 * loaded once and held in memory.
 *
 * The browse costs 1-2s, and doing it when the Playlists tab composes put that
 * wait in front of the user every time the tab opened. Kicked off at app start
 * instead, so the tab reads a value that is usually already there. null = not
 * loaded yet, which is distinct from an empty account.
 *
 * The last successful lists are also written to [PREFS], because memory alone made the
 * tab depend on the network in a way the rest of the tab does not: every local playlist
 * is a database row, but the account section rendered "Loading your playlists…" forever
 * with no connection, which read as "my playlists are gone". Disk restores the section
 * offline, and a refresh still replaces it when a request succeeds.
 *
 * Sync status mirrors Echo's SyncUtils surface at the size this app needs:
 * one status for the whole library read, a persisted last-sync time with a
 * 30-minute cooldown, and a manual force-sync (Settings → Sync now,
 * pull-to-refresh) as the retry. Per-category status/retry queues are
 * deliberately not ported — three reads do not need a queue.
 */
object AccountLibrary {
    private const val PREFS = "account_library"
    private const val KEY_PLAYLISTS = "playlists"
    private const val KEY_ALBUMS = "liked_albums"
    private const val KEY_SUBS = "subscriptions"
    private const val KEY_LAST_SYNC = "last_sync_at"

    private val _playlists = MutableStateFlow<List<YtPlaylistRow>?>(null)
    val playlists: StateFlow<List<YtPlaylistRow>?> = _playlists.asStateFlow()

    private val _likedAlbums = MutableStateFlow<List<YtPlaylistRow>?>(null)
    val likedAlbums: StateFlow<List<YtPlaylistRow>?> = _likedAlbums.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<YtPlaylistRow>?>(null)
    val subscriptions: StateFlow<List<YtPlaylistRow>?> = _subscriptions.asStateFlow()

    private val _syncState = MutableStateFlow(AccountSyncState())
    val syncState: StateFlow<AccountSyncState> = _syncState.asStateFlow()

    /**
     * True when the last load finished without producing a list (offline, no
     * cache). The tab reads this to say "offline" instead of sitting on
     * "Loading your playlists…" forever — the exact state that made an offline
     * cold start look like the playlists were gone.
     */
    private val _loadFailed = MutableStateFlow(false)
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    private var loading = false
    private var prefetching = false

    /** True while the published list came from disk and has not been refreshed yet. */
    private var fromCache = false

    private var prefs: SharedPreferences? = null

    /** Called once from Application.onCreate, before any tab reads [playlists]. */
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        val restored = runCatching { read(store.getString(KEY_PLAYLISTS, null)) }.getOrNull()
        if (!restored.isNullOrEmpty()) {
            _playlists.value = restored
            fromCache = true
        }
        _likedAlbums.value = runCatching { read(store.getString(KEY_ALBUMS, null)) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
        _subscriptions.value = runCatching { read(store.getString(KEY_SUBS, null)) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
        val lastSync = store.getLong(KEY_LAST_SYNC, 0L)
        if (lastSync > 0) {
            _syncState.value = AccountSyncState(AccountSyncStatus.DONE, lastSyncAt = lastSync)
        }
        // Kick the refresh NOW, at app start — not when the Playlists tab first
        // composes. Waiting for the tab meant an offline cold start that went
        // straight to the tab found no cache snapshot (nothing had loaded this
        // process, and a previous session's snapshot only exists if a tab visit
        // completed one) and sat on "Loading…" with every playlist missing.
        // Loading at startup means any online moment repopulates the cache, and
        // the detail prefetch below fills tracklists beside it. A sync inside
        // the cooldown window is skipped by load() itself (restored lists stay).
        load()
    }

    /**
     * No-op while a load is already in flight, or while the last successful
     * sync is inside the cooldown window.
     *
     * A restored-from-disk list does not block the first request of the process
     * once the cooldown has expired: it is a snapshot from whenever the app
     * last had a connection, so the tab shows it at once and still replaces it
     * with the account's current state as soon as it can.
     */
    @Volatile private var generation = 0
    private var loadJob: kotlinx.coroutines.Job? = null

    fun load(force: Boolean = false) {
        if (loading && !force) return
        val now = System.currentTimeMillis()
        if (!force && _playlists.value != null &&
            !syncDue(_syncState.value.lastSyncAt, now, force = false)
        ) return
        loading = true
        _loadFailed.value = false
        val gen = ++generation
        loadJob?.cancel()
        _syncState.value = _syncState.value.copy(status = AccountSyncStatus.SYNCING, error = null)
        loadJob = CoroutineScope(Dispatchers.IO).launch {
            val repo = SearchRepository()
            val failed = mutableListOf<String>()
            var playlistsOk = false

            runCatching { repo.accountPlaylists() }
                .onSuccess { rows ->
                    // A clear() (sync off) during flight wins over this result.
                    if (gen == generation) {
                        if (rows.isEmpty() && !_playlists.value.isNullOrEmpty()) {
                            // Transient empty page: keep the known list (and
                            // its disk cache) instead of blanking the tab for
                            // the whole cooldown window.
                            failed += "playlists"
                        } else if (rows.isNotEmpty() || YtCookieStore.hasSapisid()) {
                            _playlists.value = rows
                            fromCache = false
                            playlistsOk = true
                            // commit(), not apply(): this snapshot is the offline
                            // fallback, and apply()'s async flush is exactly what a
                            // force-stop after browsing would lose.
                            prefs?.edit()?.putString(KEY_PLAYLISTS, write(rows))?.commit()
                            prefetchDetails(rows)
                        }
                    }
                }
                .onFailure {
                    if (_playlists.value == null) _loadFailed.value = true
                }
            if (gen != generation) { loading = false; return@launch }
            if (!playlistsOk && _playlists.value == null) failed += "playlists"

            // Liked albums + subscriptions: independent reads, one failure
            // must not blank the others (Echo reports them per-category;
            // here they surface as one named error string).
            val albumsDeferred = async { runCatching { repo.likedAlbums() } }
            val subsDeferred = async { runCatching { repo.subscriptions() } }
            val (albumsResult, subsResult) = awaitAll(albumsDeferred, subsDeferred)
            if (gen != generation) { loading = false; return@launch }

            albumsResult.onSuccess { rows ->
                if (rows.isNotEmpty() || YtCookieStore.hasSapisid()) {
                    _likedAlbums.value = rows
                    prefs?.edit()?.putString(KEY_ALBUMS, write(rows))?.commit()
                }
            }.onFailure { failed += "liked albums" }
            subsResult.onSuccess { rows ->
                if (rows.isNotEmpty() || YtCookieStore.hasSapisid()) {
                    _subscriptions.value = rows
                    prefs?.edit()?.putString(KEY_SUBS, write(rows))?.commit()
                }
            }.onFailure { failed += "subscriptions" }

            loading = false
            if (gen != generation) return@launch
            val syncedAt = System.currentTimeMillis()
            if (playlistsOk) {
                prefs?.edit()?.putLong(KEY_LAST_SYNC, syncedAt)?.commit()
            }
            _syncState.value = AccountSyncState(
                status = if (failed.isEmpty()) AccountSyncStatus.DONE else AccountSyncStatus.FAILED,
                lastSyncAt = if (playlistsOk) syncedAt else _syncState.value.lastSyncAt,
                error = failed.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ", prefix = "Couldn't sync: ")
            )
        }
    }

    /** Records a background write failure (e.g. a like that never reached
     *  YouTube) so Settings can show it instead of failing silently. */
    fun noteSyncError(message: String) {
        _syncState.value = _syncState.value.copy(error = message)
    }

    /** Local mirror update after a successful album like/unlike write. */
    fun setLikedAlbum(row: YtPlaylistRow, liked: Boolean) {
        val current = _likedAlbums.value.orEmpty()
        val updated = if (liked) {
            listOf(row) + current.filterNot { it.browseId == row.browseId }
        } else {
            current.filterNot { it.browseId == row.browseId || it.title.equals(row.title, ignoreCase = true) }
        }
        _likedAlbums.value = updated
        prefs?.edit()?.putString(KEY_ALBUMS, write(updated))?.commit()
    }

    /** Local mirror update after a successful subscribe/unsubscribe write. */
    fun setSubscriptionRow(row: YtPlaylistRow, subscribed: Boolean) {
        val current = _subscriptions.value.orEmpty()
        val updated = if (subscribed) {
            listOf(row) + current.filterNot { it.browseId == row.browseId }
        } else {
            current.filterNot { it.browseId == row.browseId }
        }
        _subscriptions.value = updated
        prefs?.edit()?.putString(KEY_SUBS, write(updated))?.commit()
    }

    /**
     * Fills the detail snapshot for every playlist that doesn't have one yet,
     * sequentially in the background (getDetail writes the cache itself).
     * Echo keeps playlist songs in its database from the moment the account
     * library loads, which is why its playlists open with songs offline even
     * the first cold start after sign-in; fetching details lazily on open
     * leaves a first offline open empty. Missing-only, so repeat loads cost
     * nothing beyond the list itself.
     */
    private fun prefetchDetails(rows: List<YtPlaylistRow>) {
        if (prefetching || rows.isEmpty()) return
        prefetching = true
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val repo = SearchRepository()
                rows.forEach { row ->
                    if (PlaylistDetailCache.get(row.browseId) == null) {
                        runCatching { repo.getDetail(row.browseId) }
                    }
                }
            }
            prefetching = false
        }
    }

    /**
     * Forgets the cached lists. Called when "Sync with YouTube" is turned off so
     * a later re-enable re-reads the library instead of showing a snapshot that
     * may belong to a previous session.
     */
    fun clear() {
        generation++
        loadJob?.cancel()
        loading = false
        _playlists.value = null
        _likedAlbums.value = null
        _subscriptions.value = null
        _syncState.value = AccountSyncState()
        _loadFailed.value = false
        fromCache = false
        prefs?.edit()
            ?.remove(KEY_PLAYLISTS)
            ?.remove(KEY_ALBUMS)
            ?.remove(KEY_SUBS)
            ?.remove(KEY_LAST_SYNC)
            ?.commit()
    }

    // One row per line, fields joined by the unit separator: the same shape
    // SongCodec uses, for the same reason — a handful of strings with no
    // dependency worth pulling in. A newline cannot occur in a playlist title.
    private const val SEP = "\u001F"

    private fun write(rows: List<YtPlaylistRow>): String = rows.joinToString("\n") { row ->
        listOf(row.browseId, row.title, row.subtitle, row.thumbnailUrl).joinToString(SEP)
    }

    private fun read(raw: String?): List<YtPlaylistRow> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split(SEP)
            if (parts.size < 4 || parts[0].isBlank()) return@mapNotNull null
            YtPlaylistRow(
                browseId = parts[0],
                title = parts[1],
                subtitle = parts[2],
                thumbnailUrl = parts[3]
            )
        }.toList()
    }
}

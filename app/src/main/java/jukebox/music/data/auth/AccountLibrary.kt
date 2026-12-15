package jukebox.music.data.auth

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import jukebox.music.data.PlaylistDetailCache
import jukebox.music.data.SearchRepository
import jukebox.music.data.YtPlaylistRow

/**
 * The account's YouTube playlists, loaded once and held in memory.
 *
 * The browse costs 1-2s, and doing it when the Playlists tab composes put that
 * wait in front of the user every time the tab opened. Kicked off at app start
 * instead, so the tab reads a value that is usually already there. null = not
 * loaded yet, which is distinct from an empty account.
 *
 * The last successful list is also written to [PREFS], because memory alone made the
 * tab depend on the network in a way the rest of the tab does not: every local playlist
 * is a database row, but the account section rendered "Loading your playlists…" forever
 * with no connection, which read as "my playlists are gone". Disk restores the section
 * offline, and a refresh still replaces it when a request succeeds.
 */
object AccountLibrary {
    private const val PREFS = "account_library"
    private const val KEY_PLAYLISTS = "playlists"

    private val _playlists = MutableStateFlow<List<YtPlaylistRow>?>(null)
    val playlists: StateFlow<List<YtPlaylistRow>?> = _playlists.asStateFlow()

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
        // Kick the refresh NOW, at app start — not when the Playlists tab first
        // composes. Waiting for the tab meant an offline cold start that went
        // straight to the tab found no cache snapshot (nothing had loaded this
        // process, and a previous session's snapshot only exists if a tab visit
        // completed one) and sat on "Loading…" with every playlist missing.
        // Loading at startup means any online moment repopulates the cache, and
        // the detail prefetch below fills tracklists beside it.
        load()
    }

    /**
     * No-op while a load is already in flight, or while a FRESH result is held.
     *
     * A restored-from-disk list does not block the first request of the process: it is
     * a snapshot from whenever the app last had a connection, so the tab shows it at
     * once and still replaces it with the account's current state as soon as it can.
     */
    fun load(force: Boolean = false) {
        if (loading && !force) return
        if (_playlists.value != null && !fromCache && !force) return
        loading = true
        _loadFailed.value = false
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { SearchRepository().accountPlaylists() }
                .onSuccess { rows ->
                    // An empty answer is only believable when signed in: signed out the
                    // browse fails and returns empty, and writing that would erase the
                    // cache for the next offline start.
                    if (rows.isNotEmpty() || YtCookieStore.hasSapisid()) {
                        _playlists.value = rows
                        fromCache = false
                        // commit(), not apply(): this snapshot is the offline
                        // fallback, and apply()'s async flush is exactly what a
                        // force-stop after browsing would lose.
                        prefs?.edit()?.putString(KEY_PLAYLISTS, write(rows))?.commit()
                        prefetchDetails(rows)
                    }
                }
                .onFailure {
                    if (_playlists.value == null) _loadFailed.value = true
                }
            loading = false
        }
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
     * Forgets the cached list. Called when "Sync with YouTube" is turned off so
     * a later re-enable re-reads the library instead of showing a snapshot that
     * may belong to a previous session.
     */
    fun clear() {
        _playlists.value = null
        _loadFailed.value = false
        fromCache = false
        loading = false
        prefs?.edit()?.remove(KEY_PLAYLISTS)?.commit()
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

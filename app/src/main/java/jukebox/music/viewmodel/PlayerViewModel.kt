package jukebox.music.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import jukebox.music.data.AppSettings
import jukebox.music.data.AudioSourceOption
import jukebox.music.data.PlaybackEngineOption
import jukebox.music.data.ExtraAudioSources
import jukebox.music.data.ExtraStreamResult
import jukebox.music.data.ExtensionSources
import kotlinx.coroutines.flow.first
import jukebox.music.data.LikeStore
import jukebox.music.data.LyricsRepository
import jukebox.music.data.PodcastProgress
import jukebox.music.data.SearchRepository
import jukebox.music.data.StreamQuality
import jukebox.music.data.SponsorBlockRepository
import jukebox.music.data.SponsorSegment
import jukebox.music.data.auth.AccountLibrary
import jukebox.music.data.auth.YtCookieStore
import jukebox.music.data.download.JukeboxDownloads
import jukebox.music.data.db.JukeboxDatabase
import jukebox.music.data.toSearchResult
import jukebox.music.data.db.entities.LocalSong
import jukebox.music.data.db.entities.PlayHistoryEntity
import jukebox.music.data.lyrics.AiLyricsTranslator
import jukebox.music.data.lyrics.artistForLyricsSearch
import jukebox.music.data.lyrics.Romanizer
import jukebox.music.data.models.LyricsResponse
import jukebox.music.data.models.LyricsStyleStore
import jukebox.music.data.models.SearchResult
import jukebox.music.player.NextAction
import jukebox.music.player.PlaybackModes
import jukebox.music.player.PlaybackService
import jukebox.music.player.PlayerManager
import jukebox.music.data.listen.ListenClient
import jukebox.music.data.listen.SyncManager
import jukebox.music.data.listen.PlaybackActionPayload
import jukebox.music.data.listen.PlaybackActions
import jukebox.music.data.listen.TrackInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// Where the song that is still playing in PlaybackService gets remembered, so a
// relaunch can paint it again. Fields are newline separated and URL-encoded.
private const val NOW_PLAYING_KEY = "now_playing"
// Full queue persistence (Echo's saveQueueToDisk concept): all songs + currentIndex
// + positionMs, so Next/Previous work immediately after relaunch.
private const val QUEUE_KEY = "queue_state"
// Duration is saved beside the queue so a restored song shows a real total
// before the player has a MediaItem again. Separate key: appending it to the
// queue format would make old saved queues decode it as a song line.
private const val QUEUE_DURATION_KEY = "queue_duration_ms"
// A resumed player can be killed at any moment (an in-place app update does it
// without calling onCleared), so the queue + live position are checkpointed
// while playback runs instead of only on teardown.
private const val PERSIST_EVERY_MS = 4000L
// Autoplay: at the end of the queue, wrap to the top instead of stopping. ON by default —
// stopping dead after one album is the surprising outcome, not the expected one.
private const val AUTOPLAY_KEY = "autoplay_on"
// Pause history: when on, playback starts are simply not written to the History screen.
private const val PAUSE_HISTORY_KEY = "pause_history"
// Crossfade: fade the last seconds of a track down and the next track back up. Off by
// default — it changes how every single track ends, so it stays opt-in.
private const val CROSSFADE_KEY = "crossfade_on"
// Shuffle/repeat are only written when "Remember shuffle and repeat" is on, and
// the reader is gated on the same switch.
private const val SHUFFLE_KEY = "shuffle_on"
private const val REPEAT_KEY = "repeat_mode"
// The fade window. 3s matches the common player default: long enough to hear, short
// enough that skipping away from a track never spends much of its life at low volume.
private const val CROSSFADE_MS = 3000
// Saved beside the queue it describes: a queue the user built by hand must stay a
// hand-built queue across a restart, or the first tap on an album would wipe it.
private const val HAND_BUILT_KEY = "queue_hand_built"
// Remaining songs in a radio queue that triggers a top-up fetch. Big enough that the fetch
// finishes well before the user gets there, small enough that one round of ~15 new songs
// carries the queue most of the way to the next.
private const val TOPUP_AT = 5
// Marks a queue entry as a file on this device rather than a YouTube video.
private const val LOCAL_PREFIX = "local:"

class PlayerViewModel : ViewModel() {
    var isPlaying by mutableStateOf(false)
        private set
    // ponytail: plain Strings, upgrade to Song data class when real queue lands
    var currentSongTitle by mutableStateOf("Select a song to play")
        private set
    var currentArtist by mutableStateOf("")
        private set
    var currentVideoId by mutableStateOf("")
        private set
    var isLoading by mutableStateOf(false)
        private set
    /**
     * The player has the song and is buffering it — audio has NOT started.
     *
     * Separate from [isLoading] because that one only covers "we finished asking
     * for a stream URL". Between that and the first buffered frame the old UI
     * showed the title, a still slider and a `0:00 / 0:00` pair, which reads as
     * a dead app rather than a song about to play.
     */
    var isBuffering by mutableStateOf(false)
        private set
    var upNext by mutableStateOf<List<SearchResult>>(emptyList())
        private set
    var queueList by mutableStateOf<List<SearchResult>>(emptyList())
        private set
    // The index of the playing song inside `queue`. Public state, not a getter, so the
    // queue screen can highlight by POSITION: comparing videoId lights up every copy of a
    // duplicated song, which radio and repeat-heavy playlists both produce.
    var currentQueueIndex by mutableStateOf(-1)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    // Position and duration saved on restore. The pair is shown until the player
    // has a live MediaItem again, and savedPositionMs is the seek target when the
    // user presses Play after an update killed the playback service.
    private var savedPositionMs = 0L
    private var savedDurationMs = 0L
    // Timestamp (elapsedRealtime) of the last checkpoint, so the 500ms ticker can
    // save every few seconds without hammering SharedPreferences.
    private var lastPersistAt = 0L
    // Frame-rate position for the LYRICS PANEL ONLY. The slider above is happy at
    // 2Hz, but every word/character highlight style interpolates against this, and
    // at 2Hz Apple V2's per-character fill and Glow's pulse visibly stutter. Kept as
    // a separate counter so a 30fps tick never recomposes the whole player screen
    // (the Slider, the title, the whole column) thirty times a second.
    var lyricsPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
        private set
    var shuffleOn by mutableStateOf(false)
        private set
    /**
     * Where the current queue came from: `"playlist:7"`, `"local"`, `"browse:<id>"`,
     * or null for anything that is not a set (a search tap, Home, a radio).
     *
     * Shuffle and repeat describe the queue that is playing, not the app. This is what
     * lets a playlist screen show ITS OWN mode rather than whatever the last thing you
     * played left behind, and [enterScope] is what clears the old one when you start
     * playing somewhere else. Deliberately NOT persisted: a mode that outlives the queue
     * it describes is the leak this replaced — it used to come back after a restart and
     * quietly shuffle every list in the app.
     */
    var queueScope by mutableStateOf<String?>(null)
        private set
    var isLoadingRadio by mutableStateOf(false)
        private set
    var autoplayOn by mutableStateOf(true)
        private set
    var pauseHistory by mutableStateOf(false)
        private set
    var crossfadeOn by mutableStateOf(false)
        private set
    /** Provider forced from the player's lyrics picker (Laya-style), scoped to one video. */
    var lyricsProviderOverride by mutableStateOf<String?>(null)
        private set
    private var lyricsOverrideVideoId: String? = null

    // Feed cards put view counts where the artist belongs ("189M plays"),
    // which poisons every artist-filtered lyrics search. Resolve a usable
    // artist once per song: the watch page's author when it reads like a
    // name ("The Stranglers - Topic"), else the catalogue's own artist for
    // the title (LRCLIB) — a channel handle like "stranglersofficial" is
    // what no lyrics catalogue filed the recording under.
    private val junkArtistRegex = Regex("""(?i).*\b(plays|views|listeners|streams)\b.*""")
    private val resolvedArtists = mutableMapOf<String, String>()

    /** True when [artist] can't be the name a catalogue filed the song under. */
    private fun implausibleArtist(artist: String): Boolean {
        val a = artist.trim()
        if (a.isBlank() || a.equals("Unknown artist", ignoreCase = true)) return true
        if (junkArtistRegex.containsMatchIn(a)) return true
        // One glued lowercase token ("stranglersofficial"): a channel
        // handle, not a credited name. Single-token stage names that are
        // Capitalized ("Adele") pass; so do handles we had to fall back to.
        return a.none { it.isWhitespace() } && a == a.lowercase() &&
            a.endsWith("official")
    }

    private suspend fun lyricsArtistFor(item: SearchResult, knownDurationMs: Long = 0L): String {
        val artist = item.artist.trim()
        if (!implausibleArtist(artist)) return artist
        if (item.videoId.length == 11) {
            resolvedArtists[item.videoId]?.let { return it }
        }
        var out: String? = null
        if (item.videoId.length == 11) {
            val watched = runCatching { SearchRepository().resolveArtist(item.videoId) }
                .getOrNull()?.artistForLyricsSearch()
            if (watched != null && !implausibleArtist(watched)) out = watched
            if (out == null) {
                val dur = knownDurationMs.takeIf { it > 0 } ?: durationMs
                out = runCatching { lyricsRepository.canonicalArtist(item.title, dur) }
                    .getOrNull()?.takeIf { !implausibleArtist(it) }
            }
            // Last resort: the handle with its glued "official" suffix off.
            if (out == null && watched != null) {
                val w = watched.trim()
                out = (if (w.endsWith("official", ignoreCase = true)) w.dropLast(8) else w)
                    .trim().ifBlank { null }
            }
        }
        val result = out ?: artist
        if (item.videoId.length == 11) resolvedArtists[item.videoId] = result
        return result
    }

    // Per-provider picker states (Laya): recorded by the automatic lyrics
    // race itself via repository callbacks, so opening the picker shows
    // what is already known instead of re-probing every provider.
    var lyricsProviderStates by mutableStateOf<Map<String, jukebox.music.data.lyrics.LyricsProviderState>>(emptyMap())
        private set
    private var lyricsStatesVideoId: String? = null

    private fun resetLyricsProviderStates(videoId: String) {
        lyricsStatesVideoId = videoId
        lyricsProviderStates = emptyMap()
    }

    private fun onProviderStarted(videoId: String, providerId: String) {
        if (lyricsStatesVideoId != videoId) return
        lyricsProviderStates = lyricsProviderStates +
            (providerId to jukebox.music.data.lyrics.LyricsProviderState.FETCHING)
    }

    private fun onProviderResult(videoId: String, providerId: String, found: Boolean) {
        if (lyricsStatesVideoId != videoId) return
        lyricsProviderStates = lyricsProviderStates + (providerId to if (found) {
            jukebox.music.data.lyrics.LyricsProviderState.FOUND
        } else {
            jukebox.music.data.lyrics.LyricsProviderState.NOT_FOUND
        })
    }
    /** Human-readable source of the current stream (for Settings/player info). */
    var audioSourceLabel by mutableStateOf("")
        private set
    // Sleep timer: wall-clock deadline checked on the 500ms ticker, plus the
    // Laya "stop after this track" mode (pauses at the current track's end).
    var sleepTimerActive by mutableStateOf(false)
        private set
    var sleepAfterTrack by mutableStateOf(false)
        private set
    /** Stats-for-nerds label for the playing track (codec/depth/rate), "" when idle. */
    var liveAudioLabel by mutableStateOf("")
        private set
    var sleepTimerRemainingMs by mutableLongStateOf(0L)
        private set
    private var sleepTimerEndsAtMs = 0L
    /**
     * True once the user has edited the queue themselves ("Play next" / "Add to queue").
     *
     * While set, tapping a song inside an album or playlist plays only that song and
     * leaves the queue alone: an auto-loaded album would silently discard songs the user
     * picked on purpose. Cleared by emptying the queue, or by any fresh play* that
     * replaces the queue outright.
     */
    private var queueIsHandBuilt = false
    /**
     * True while the queue is a radio, so it may keep topping itself up.
     *
     * An album or playlist the user opened deliberately ends on its own; a radio built
     * from similar songs never does. Turned off the moment a top-up adds nothing new,
     * which is what stops the fetch-forever loop.
     */
    private var radioGrows = false

    // Batch 6b: synced lyrics for the current song. Null = none yet / none found.
    private val _lyrics = MutableStateFlow<LyricsResponse?>(null)
    val lyrics: StateFlow<LyricsResponse?> = _lyrics.asStateFlow()
    // Index into lyrics.lines whose timeMs is the closest at-or-before positionMs. -1 = none.
    private val _lyricIndex = MutableStateFlow(-1)
    val lyricIndex: StateFlow<Int> = _lyricIndex.asStateFlow()
    // Separate from lyrics==null: null means BOTH loading and not-found, which
    // stuck the UI on "Finding lyrics…" forever whenever a song had no match.
    private val _isLoadingLyrics = MutableStateFlow(false)
    val isLoadingLyrics: StateFlow<Boolean> = _isLoadingLyrics.asStateFlow()

    /** AI translation progress for the current song's lyrics (Echo-style). */
    sealed interface TranslationUiState {
        data object Idle : TranslationUiState
        data object Translating : TranslationUiState
        data object Done : TranslationUiState
        data class Error(val message: String) : TranslationUiState
    }

    private val _translationStatus =
        MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val translationStatus: StateFlow<TranslationUiState> = _translationStatus.asStateFlow()
    private var translationJob: Job? = null

    private val playerManager = PlayerManager()
    private val searchRepository = SearchRepository()
    // Provider, not a File: appContext is handed over after construction.
    private val lyricsRepository = LyricsRepository(
        cacheDirProvider = { appContext?.let { java.io.File(it.cacheDir, "lyrics") } },
        customLyricsProvider = { vid, dur ->
            appContext?.let { jukebox.music.data.CustomLyricsStore.parse(it, vid, dur) }
        }
    )
    private var syncManager: SyncManager? = null
    private var lyricsJob: Job? = null
    /**
     * Incremented on every track change, captured by the fetch that starts for it.
     *
     * The guard used to compare `lyricsJob` with `coroutineContext[Job]`, which is a
     * trap: `viewModelScope` runs on `Dispatchers.Main.immediate`, so when the answer
     * is already in [LyricsRepository]'s cache the fetch finishes INLINE, before
     * `lyricsJob = launch { … }` has assigned the new job. The comparison was then
     * false, `_isLoadingLyrics` was never cleared, and a song whose lyrics were
     * already in hand sat on "Finding lyrics…" forever — the reported m4a bug. A
     * counter has no such ordering problem.
     */
    private var lyricsGeneration = 0
    private var sponsorSegments: List<SponsorSegment> = emptyList()
    private var sponsorJob: Job? = null
    private var lastSponsorSkipAt = 0L
    private var lastPodcastSaveAt = 0L
    private val queue = mutableListOf<SearchResult>()
    private var queueIndex = -1
    // Where Next came from, newest last. Shuffle jumps randomly with no path back,
    // so Previous pops this instead of walking the unshuffled list backwards.
    // Fresh queue = no past: every play* entry below clears it.
    // ponytail: unbounded deque; a session holds hundreds of entries max, a cap when it matters.
    private val history = ArrayDeque<Int>()
    /**
     * Publishes the queue and the playing index together.
     *
     * `queueList` and `currentQueueIndex` are two independent mutableStateOf fields. Written
     * separately, Compose can recompose between them and paint one frame where the list is
     * new but the highlight is stale. Both writes land in the same frame, so Compose
     * coalesces them. Every queue mutation calls this; nothing assigns `queueList` directly.
     */
    private fun publishQueue() {
        queueList = queue.toList()
        currentQueueIndex = queueIndex
    }
    private var ticker: Job? = null
    // The stream-URL resolution. Tracked like lyricsJob so a superseded fetch cannot land
    // late and start audio for a song the user has since skipped or deleted.
    private var streamJob: Job? = null
    private var radioJob: Job? = null
    private var topUpJob: Job? = null
    private var lyricsTicker: Job? = null
    // Crossfade ramp state. The target is remembered so a ramp still heading the
    // right way is not restarted every tick; a flipped target (a seek back out of
    // the fade window) cancels and ramps the other direction.
    private var fadeJob: Job? = null
    private var fadeTarget = 1f

    /**
     * Whether the device currently has no usable connection.
     *
     * Only used to word the lyrics empty state honestly: every lyrics provider is a
     * network API, so offline a fetch fails and "no lyrics found" would be a claim the
     * app cannot actually support. Kept coarse on purpose — this is a message, not a
     * connectivity check that gates behaviour.
     */
    val isOffline: Boolean
        get() = runCatching {
            val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return@runCatching false
            val active = cm.activeNetwork ?: return@runCatching true
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching true
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    private var appContext: Context? = null

    // Echo's resolve-on-error state: the last song handed to the player, and
    // how many times it has already been re-resolved after a failure.
    private var lastPlayedItem: SearchResult? = null
    private var streamRetryCount = 0
    private var retryJob: kotlinx.coroutines.Job? = null
    // The stall clock. Separate from streamRetryCount on purpose — see its own doc.
    private val stallWatchdog = StallWatchdog()
    /**
     * Whether the user wants this song playing.
     *
     * ExoPlayer stays in STATE_BUFFERING when it is paused mid-buffer, so the watchdog
     * cannot tell "waiting to start" from "the user paused it". Without this, pausing a
     * buffering song counted as a stall and its retry called playFromUrl -> play(),
     // un-pausing a song the user had just stopped.
     */
    private var playRequested = true

    fun attach(context: Context) {
        appContext = context
        PodcastProgress.init(context)
        // Autoplay and the hand-built flag are restored first. Shuffle and repeat are NOT
        // read from prefs: they belong to the queue that was playing, and queueScope is
        // null on a fresh ViewModel, so the modes start off rather than belonging to a
        // list nobody is playing any more.
        context.getSharedPreferences("jukebox", Context.MODE_PRIVATE).let { prefs ->
            autoplayOn = prefs.getBoolean(AUTOPLAY_KEY, true)
            pauseHistory = prefs.getBoolean(PAUSE_HISTORY_KEY, false)
            crossfadeOn = prefs.getBoolean(CROSSFADE_KEY, false)
            queueIsHandBuilt = prefs.getBoolean(HAND_BUILT_KEY, false)
            // Shuffle and repeat start off normally because a fresh ViewModel owns
            // no queue. "Remember shuffle and repeat" opts into carrying the last
            // modes across a cold start; without it the old rule stands.
            if (AppSettings.rememberShuffleRepeat.value) {
                shuffleOn = prefs.getBoolean(SHUFFLE_KEY, false)
                repeatMode = prefs.getInt(REPEAT_KEY, Player.REPEAT_MODE_OFF)
            }
        }
        playerManager.setRepeatMode(repeatMode)
        playerManager.setShuffleModeEnabled(shuffleOn)
        // Back on Home finishes the activity, but PlaybackService keeps the music
        // going — so the next launch starts with a brand-new ViewModel. Put the song
        // that is still playing back onto the UI before anything else reads it.
        restoreNowPlaying()
        // ponytail: controller events drive the glow; no polling loop for state
        playerManager.onIsPlayingChanged = { playing -> isPlaying = playing }
        // The player's own buffering state, which is NOT the same thing as finishing
        // the URL resolve. Nothing read it before, so the gap between "we have a URL"
        // and "audio is coming" rendered as a still slider and a 0:00 / 0:00 pair.
        playerManager.onPlaybackStateChanged = { state ->
            isBuffering = state == Player.STATE_BUFFERING
        }
        // Notification transport: the session timeline holds one item, so the
        // custom prev/next buttons route here instead of ExoPlayer seeks.
        PlaybackService.prevHandler = { previous() }
        PlaybackService.nextHandler = { next() }
        // A 403 mid-fetch excludes that URL's client, but ExoPlayer would keep
        // retrying the dead URL until its buffered audio runs out (~1 minute of
        // song later). Switch to a fresh URL as soon as the refusal is attributed:
        // the old URL keeps playing its buffer while the resolve runs.
        PlaybackService.streamRefusedHandler = { videoId ->
            val item = lastPlayedItem
            if (item != null && item.videoId == videoId) {
                retryPlayback(fromRefusal = true)
            }
        }
        // Song played to the end: advance exactly like a Next tap.
        playerManager.onTrackEnded = { handleAutoAdvance() }
        // A stream that died mid-song: drop the stale URL and try once more
        // with a fresh one, Echo's expired-url handling.
        playerManager.onPlaybackError = { error ->
            // Echo's isExpiredUrlError: a 403 names the URL that was refused, so
            // its client is excluded and the cipher config refreshed before the
            // re-resolve (ChunkedDataSource.report also reports it at fetch time).
            var cause: Throwable? = error.cause
            while (cause != null) {
                if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                    SearchRepository.onStreamRefused(cause.dataSpec.uri.toString(), cause.dataSpec.key)
                    break
                }
                cause = cause.cause
            }
            // A refusal already started a re-resolve; the dead URL's delayed
            // ExoPlayer error surfacing now must not restart it and spend
            // another attempt on the same failure.
            if (retryJob?.isActive != true) retryPlayback()
        }
        playerManager.initializePlayer(context)
        applyPlaybackEffects()
        // ponytail: one 500ms ticker for the slider; nothing finer until lyrics need it
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                // After an update (or any process death) the playback service is
                // gone, so the controller reports 0:00 for a song the queue still
                // remembers. Keep showing the saved checkpoint until the user
                // presses Play and a real MediaItem exists again.
                val hasItem = playerManager.currentMediaItem() != null
                positionMs = if (hasItem) playerManager.positionMs() else savedPositionMs.coerceAtLeast(0L)
                durationMs = if (hasItem) {
                    playerManager.durationMs().takeIf { it > 0L } ?: savedDurationMs
                } else {
                    savedDurationMs
                }
                if (hasItem) savedPositionMs = positionMs
                if (durationMs > 0L) savedDurationMs = durationMs
                // A stream that stalls emits no PlaybackException, so onPlaybackError
                // never fires and retryPlayback() never runs — the song sat at 0:00
                // forever. The watchdog turns that silence into an action, and owns
                // its own retry budget so a stall on a downloaded song (which
                // retryPlayback refuses to touch) still stops after three.
                when (stallWatchdog.onTick(System.currentTimeMillis(), isBuffering && playRequested)) {
                    StallAction.Retry -> retryPlayback()
                    StallAction.GiveUp -> giveUpOnTrack()
                    StallAction.None -> Unit
                }
                updateLyricIndex()
                skipSponsorIfNeeded()
                persistPodcastProgress()
                tickCrossfade()
                if (sleepTimerActive) {
                    val remaining = sleepTimerEndsAtMs - System.currentTimeMillis()
                    if (remaining <= 0L) {
                        sleepTimerActive = false
                        sleepTimerRemainingMs = 0L
                        sleepTimerEndsAtMs = 0L
                        if (isPlaying) togglePlay()
                    } else {
                        sleepTimerRemainingMs = remaining
                    }
                } else if (sleepAfterTrack && durationMs > 0L && positionMs >= durationMs - 500L) {
                    sleepAfterTrack = false
                    if (isPlaying) togglePlay()
                }
                liveAudioLabel = playerManager.currentAudioFormatLabel()
                persistPlaybackState()
                delay(500)
            }
        }
        // ~30fps, read only by LyricsScreen for word fill. The active LINE
        // also advances here now, not on the 500ms ticker above: index changes
        // lagged the vocal by up to half a second in the Jukebox page, which
        // read as the highlight trailing the audio (Modern's plain line switch
        // masked it). One reverse scan per tick is trivial.
        lyricsTicker?.cancel()
        lyricsTicker = viewModelScope.launch {
            while (true) {
                // Lyrics offset (Settings → Lyrics style): positive moves lyrics
                // earlier, compensating providers whose timestamps sit behind
                // the audio. Applied here so line index AND word fill agree.
                val offsetMs = AppSettings.effectiveLyricsOffsetMs(currentVideoId).toLong()
                lyricsPositionMs = (playerManager.positionMs() + offsetMs).coerceAtLeast(0L)
                updateLyricIndex(lyricsPositionMs)
                delay(32)
            }
        }
    }

    // Read the saved queue back (Echo's restoreQueue concept). Restores all songs,
    // the current index, and the playback position — so Next/Previous work and the
    // song resumes from where it left off. Falls back to the old single-song key.
    private fun restoreNowPlaying() {
        // "Restore last queue on app start" is the switch for this whole path: with
        // it off a relaunch starts on an empty player, not on whatever was playing.
        if (!AppSettings.persistentQueue.value) return
        val prefs = appContext?.getSharedPreferences("jukebox", Context.MODE_PRIVATE) ?: return

        // Try the full queue first
        val queueRaw = prefs.getString(QUEUE_KEY, null)
        if (queueRaw != null) {
            val state = PlaybackModes.decodeQueue(queueRaw)
            if (state != null) {
                queue.clear()
                state.songs.forEach { s ->
                    val thumb = if (
                        s.videoId.startsWith(LOCAL_PREFIX) &&
                        (s.thumbnailUrl.isBlank() || s.thumbnailUrl.endsWith("/albumart/0"))
                    ) {
                        s.videoId.removePrefix(LOCAL_PREFIX)
                    } else {
                        s.thumbnailUrl
                    }
                    queue.add(SearchResult(s.videoId, s.title, s.artist, thumb))
                }
                queueIndex = state.currentIndex
                publishQueue()
                val current = queue[queueIndex]
                currentVideoId = current.videoId
                currentSongTitle = current.title
                currentArtist = current.artist
                savedPositionMs = state.positionMs
                savedDurationMs = prefs.getLong(QUEUE_DURATION_KEY, 0L)
                positionMs = savedPositionMs
                durationMs = savedDurationMs
                isPlaying = false
                return
            }
        }

        // Fall back to the old single-song key
        val raw = prefs.getString(NOW_PLAYING_KEY, null) ?: return
        val f = raw.split('\n').map { Uri.decode(it) }
        if (f.size < 4) return
        val item = SearchResult(videoId = f[0], title = f[1], artist = f[2], thumbnailUrl = f[3])
        queue.clear()
        queue.add(item)
        queueIndex = 0
        publishQueue()
        currentVideoId = item.videoId
        currentSongTitle = item.title
        currentArtist = item.artist
        savedPositionMs = 0L
        savedDurationMs = 0L
        positionMs = 0L
        durationMs = 0L
        isPlaying = false
    }

    // Save the full queue + currentIndex + live position (Echo's saveQueueToDisk).
    // Runs on every ticker checkpoint, seek, pause, track change and teardown, so an
    // in-place update that kills the process still restores the right song and spot.
    private fun saveQueue() {
        val prefs = appContext?.getSharedPreferences("jukebox", Context.MODE_PRIVATE) ?: return
        // With "Restore last queue" off there is nothing to come back to, and a
        // stale snapshot would still be there years later when the switch is
        // turned back on. So the switch also governs the write.
        if (!AppSettings.persistentQueue.value || queue.isEmpty()) {
            // An emptied queue must not resurrect a deleted song on the next launch.
            prefs.edit()
                .remove(QUEUE_KEY)
                .remove(QUEUE_DURATION_KEY)
                .remove(NOW_PLAYING_KEY)
                .putBoolean(HAND_BUILT_KEY, false)
                .apply()
            return
        }
        val songs = queue.map {
            PlaybackModes.SongInfo(it.videoId, it.title, it.artist, it.thumbnailUrl)
        }
        val encoded = PlaybackModes.encodeQueue(songs, queueIndex, positionMs)
        prefs.edit()
            .putString(QUEUE_KEY, encoded)
            .putLong(QUEUE_DURATION_KEY, durationMs)
            .putBoolean(HAND_BUILT_KEY, queueIsHandBuilt)
            .apply()
    }

    /**
     * Checkpoints the queue + position at most every [PERSIST_EVERY_MS] from the
     * ticker. Meaningful events (pause, seek, track change, teardown) pass
     * [force] so the saved state never lags behind what the user just did.
     */
    private fun persistPlaybackState(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPersistAt < PERSIST_EVERY_MS) return
        lastPersistAt = now
        saveQueue()
    }

    // Remember whatever starts playing, so a relaunch can show it again.
    private fun saveNowPlaying(item: SearchResult) {
        val prefs = appContext
            ?.getSharedPreferences("jukebox", Context.MODE_PRIVATE) ?: return
        prefs.edit()
            .putString(
                NOW_PLAYING_KEY,
                listOf(item.videoId, item.title, item.artist, item.thumbnailUrl)
                    .joinToString("\n") { Uri.encode(it) }
            )
            .apply()
    }

    /**
     * Adopts [scope] as the source of the queue about to be built, clearing shuffle and
     * repeat if it is a different source than the one already playing.
     *
     * Called by every entry point that replaces the queue. [PlaybackModes.onEnterScope]
     * owns the rule; this only applies it to the live player. Re-entering the same scope
     * is a no-op, so tapping a second song inside the playlist you are already playing
     * from keeps the modes you just set there.
     */
    private fun enterScope(scope: String?) {
        val (shuffle, repeat) = PlaybackModes.onEnterScope(
            currentScope = queueScope,
            newScope = scope,
            shuffle = shuffleOn,
            repeat = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> PlaybackModes.REPEAT_ONE
                Player.REPEAT_MODE_ALL -> PlaybackModes.REPEAT_ALL
                else -> PlaybackModes.REPEAT_OFF
            }
        )
        queueScope = scope
        // Persistent shuffle exists to stop a new source from resetting the mode;
        // it overrides the per-scope rule rather than fighting it.
        val targetShuffle = if (AppSettings.persistentShuffle.value) shuffleOn else shuffle
        if (targetShuffle != shuffleOn) {
            shuffleOn = targetShuffle
            playerManager.setShuffleModeEnabled(targetShuffle)
        }
        val mapped = when (repeat) {
            PlaybackModes.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            PlaybackModes.REPEAT_ALL -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        if (mapped != repeatMode) {
            repeatMode = mapped
            playerManager.setRepeatMode(mapped)
        }
        persistMode()
    }

    /** Shuffle as [scope] should show it: on only while that source owns the queue. */
    fun shuffleFor(scope: String?): Boolean = shuffleOn && queueScope == scope

    /** Repeat as [scope] should show it, for the same reason as [shuffleFor]. */
    fun repeatFor(scope: String?): Int = if (queueScope == scope) repeatMode else Player.REPEAT_MODE_OFF

    /**
     * The shuffle-ON branch both playlist screens share, or the OFF branch when the tap was
     * a second one. Returns whether the caller should now start playing.
     *
     * Split out because "turn shuffle on" is identical for a streamed list and a local one,
     * and duplicating it would be how the two screens' shuffle buttons drift apart.
     */
    private fun beginShuffle(scope: String?): Boolean {
        if (shuffleFor(scope)) {
            toggleShuffle()
            return false
        }
        enterScope(scope)
        shuffleOn = true
        playerManager.setShuffleModeEnabled(true)
        return true
    }

    /** [shufflePlayAll] for songs on the device. */
    fun shufflePlayLocalSongs(songs: List<LocalSong>, scope: String?) {
        if (beginShuffle(scope)) playLocalSongs(songs.shuffled(), 0, scope)
    }

    /**
     * Playlist Shuffle: starts this list at a random song with shuffle on.
     *
     * Tapping while this scope already has shuffle on turns it OFF and leaves playback
     * running — Shuffle is a button that starts music, not a mute, so it must never stop
     * what is playing. [items] is shuffled on the way in purely so the FIRST song is
     * random; ExoPlayer randomises every later song via [shuffleOn].
     */
    fun shufflePlayAll(items: List<SearchResult>, scope: String?) {
        if (beginShuffle(scope)) playAll(items.shuffled(), scope)
    }

    /**
     * Plays one song, replacing whatever was queued.
     *
     * The entry point for tapping a song with no meaningful neighbours — a search result,
     * a single track. The previous call site used [playYouTubeSong], which takes loose
     * strings; taking the whole [SearchResult] keeps the artwork and matches every other
     * entry point.
     */
    fun play(item: SearchResult) {
        enterScope(null)
        queue.clear()
        history.clear()
        queue.add(item)
        queueIndex = 0
        queueIsHandBuilt = false
        publishQueue()
        resolveAndPlay(item)
        // A song tapped on its own has no neighbours, so fetch them now instead of waiting
        // for it to end: Up Next is already populated while the first song plays.
        startRadio()
    }

    fun playYouTubeSong(
        videoId: String,
        title: String,
        artist: String,
        artUrl: String = "",
        isPodcastEpisode: Boolean = false
    ) {
        play(SearchResult(videoId, title, artist, artUrl, isPodcastEpisode = isPodcastEpisode))
    }

    /** "Play All" on an album/playlist page: the whole list becomes the queue, first track plays. */
    fun playAll(items: List<SearchResult>, scope: String? = null) {
        if (items.isEmpty()) return
        enterScope(scope)
        // "Shuffle album/playlist first": starting a list is the moment the user
        // means shuffle, so it turns on here instead of waiting for a second tap.
        if (AppSettings.shuffleFirst.value && !shuffleOn && items.size > 1) {
            shuffleOn = true
            playerManager.setShuffleModeEnabled(true)
        }
        queue.clear()
        history.clear()
        queue.addAll(items)
        queueIndex = 0
        queueIsHandBuilt = false
        radioGrows = false
        publishQueue()
        resolveAndPlay(queue[0])
    }

    /**
     * Plays [item] and queues similar songs behind it.
     *
     * The entry point for tapping a song outside a playlist — search results, home rows,
     * an album or artist track list. Playing exactly one song and stopping there is the
     * wrong outcome from a list: the user has signalled they want to keep listening.
     *
     * Falls back to playing the song alone if the related fetch fails, so a radio with no
     * related tracks is still audible rather than silent.
     */
    fun startRadioFrom(item: SearchResult) {
        enterScope(null)
        queue.clear()
        history.clear()
        queue.add(item)
        queueIndex = 0
        publishQueue()
        // startRadio() reads currentSong(), which is the queue head — so the item must be
        // in place first. Calling it before this seeded the radio off the *previous* song.
        startRadio()
        resolveAndPlay(item)
    }

    /**
     * Plays [item] now, with [rest] queued behind it in the order given.
     *
     * The tapped song goes at the HEAD, not the tail. Appending it and calling
     * [playAll] played `queue[0]` — the first song — so tapping the second song in a
     * playlist played the first one. "Keep the rest queued behind it" means behind the
     * tapped song, not behind the list.
     *
     * This is also the auto-load point for album and playlist screens: one call, so the
     * lockout below covers every screen that queues a whole set behind the tapped song.
     */
    fun playFromHere(item: SearchResult, rest: List<SearchResult>, scope: String? = null) {
        enterScope(scope)
        // A queue the user assembled is theirs. Reloading the album discards songs they
        // chose on purpose, and falling back to play() would too — it clears the queue.
        // So the tapped song goes in right after the current one and plays: the hand-built
        // queue keeps every song, and Previous still walks back through it.
        if (queueIsHandBuilt && queue.isNotEmpty()) {
            val at = (queueIndex + 1).coerceIn(0, queue.size)
            queue.add(at, item)
            history.addLast(queueIndex)
            queueIndex = at
            publishQueue()
            resolveAndPlay(item)
            return
        }
        queue.clear()
        history.clear()
        queue.add(item)
        // Filter rather than bail out. Returning early when the tapped song is also in
        // [rest] left the queue empty, so tapping a row emptied the player instead.
        queue.addAll(rest.filter { it.videoId != item.videoId })
        queueIndex = 0
        radioGrows = false
        publishQueue()
        resolveAndPlay(item)
    }

    /** The queue as the UI sees it, so a menu can show what is coming. */
fun currentQueue(): List<SearchResult> = queue.toList()

/**
 * Queues [item] to play immediately after the current song.
 *
 * Distinct from adding to the end: "Play next" inserts after the playing track, which is
 * what someone means when they reach for it from a song they just found.
 */
fun playNext(item: SearchResult) {
    // Queue edits are the only place a duplicate can enter (radio top-ups already
    // merge by id), so the guard lives here as well as in addToQueue.
    if (AppSettings.preventDuplicates.value && queue.any { it.videoId == item.videoId }) return
    if (queue.isEmpty()) {
        play(item)
    } else {
        val at = (queueIndex + 1).coerceIn(0, queue.size)
        queue.add(at, item)
        publishQueue()
        persistPlaybackState(force = true)
    }
    // After play(), never before: play() clears the lockout because a plain tap replaces
    // the queue, but choosing a song by hand is the one case that must SET it.
    queueIsHandBuilt = true
}

/**
     * [items] play next as a block, in the order given.
     *
     * ONE insert of the whole block, not a call per song: [playNext] puts each song at the
     * same slot (just after the current one), so inserting them one by one would leave the
     * LAST song of the playlist playing first. Inserting the block in order avoids having to
     * reverse it and sidesteps that whole question.
     */
    fun playNext(items: List<SearchResult>) {
        if (items.isEmpty()) return
        // Filter before choosing the branch: a block whose every song is already
        // queued must not turn into a call to play() that replaces the queue.
        val accepted = if (AppSettings.preventDuplicates.value) {
            items.filterNot { candidate -> queue.any { it.videoId == candidate.videoId } }
                .distinctBy { it.videoId }
        } else {
            items
        }
        if (accepted.isEmpty()) return
        if (queue.isEmpty()) {
            // Nothing playing: the first song becomes the current one and the rest go
            // behind it. play() clears the hand-built lockout, so the flag is set after.
            play(accepted.first())
            addToQueue(accepted.drop(1))
            return
        }
        val at = (queueIndex + 1).coerceIn(0, queue.size)
        queue.addAll(at, accepted)
        publishQueue()
        persistPlaybackState(force = true)
        queueIsHandBuilt = true
    }

    /** [items] appended to the end of the queue, in order. */
    fun addToQueue(items: List<SearchResult>) {
        if (items.isEmpty()) return
        items.forEach { addToQueue(it) }
    }

    /** Queues [item] at the end of the list. */
fun addToQueue(item: SearchResult) {
    if (AppSettings.preventDuplicates.value && queue.any { it.videoId == item.videoId }) return
    if (queue.isEmpty()) {
        play(item)
    } else {
        queue.add(item)
        publishQueue()
        persistPlaybackState(force = true)
    }
    queueIsHandBuilt = true
}

    /**
     * Plays the queue entry at [index] without disturbing anything else in the queue.
     *
     * Replaces the inline queue list in FullSheetPlayer, which called playYouTubeSong ->
     * play() -> queue.clear(); history.clear(). Tapping a queue row deleted the entire
     * queue. Tapping the row that is already playing toggles play/pause instead of
     * restarting the song from zero.
     */
    fun playAtQueueIndex(index: Int) {
        val item = queue.getOrNull(index) ?: return
        if (index == queueIndex) {
            togglePlay()
            return
        }
        history.addLast(queueIndex)
        queueIndex = index
        publishQueue()
        resolveAndPlay(item)
    }

    /**
     * Removes the queue entry at [index].
     *
     * Repair happens in the same operation as the deletion, because `history` holds
     * INDICES: leaving it stale would make previous() land on the wrong song with no
     * visible cause. Removing the song that is playing advances into the vacated slot;
     * removing any other song does not restart playback. Emptying the queue stops playback
     * and clears the header fields, which is what makes MainActivity hide the MiniPlayer.
     */
    fun removeFromQueue(index: Int) {
        if (index !in queue.indices) return
        val wasCurrent = index == queueIndex
        // Both helpers take the PRE-removal size and derive the post-removal size
        // themselves. Captured before removeAt, because reading queue.size afterwards
        // passed the already-shortened size: removing the playing song of a 4-song queue
        // then computed sizeAfter=2 and rewound to index 1, replaying the previous track
        // and skipping the song that had taken its slot.
        val sizeBefore = queue.size
        val repaired = PlaybackModes.repairHistory(
            history = history.toList(),
            queueSizeAfterRemoval = sizeBefore - 1,
            removedIndex = index
        )
        queue.removeAt(index)
        history.clear()
        history.addAll(repaired)
        queueIndex = PlaybackModes.newIndexAfterRemoval(sizeBefore, queueIndex, index)
        publishQueue()
        if (queue.isNotEmpty()) persistPlaybackState(force = true)
        when {
            queue.isEmpty() -> {
                playerManager.stopPlayback()
                queueIsHandBuilt = false
                radioGrows = false
                // An in-flight URL resolution for the song just deleted would otherwise
                // land after stopPlayback and start audio with no mini player showing.
                streamJob?.cancel()
                currentVideoId = ""
                currentSongTitle = "Select a song to play"
                currentArtist = ""
                isPlaying = false
                isLoading = false
                savedPositionMs = 0L
                savedDurationMs = 0L
                durationMs = 0L
                _lyrics.value = null
                _lyricIndex.value = -1
                lyricsJob?.cancel()
                // The queue is gone, so nothing is current: retire the fetch instead of
                // letting its finally clear a flag that now belongs to no song.
                lyricsGeneration++
                _isLoadingLyrics.value = false
                // Removes queue_state too — otherwise the deleted last song came
                // back the next time the app opened.
                persistPlaybackState(force = true)
            }
            wasCurrent -> queue.getOrNull(queueIndex)?.let { resolveAndPlay(it) }
        }
    }

    fun playQueueItem(item: SearchResult) {
        queue.add(item)
        history.clear()
        queueIndex = queue.lastIndex
        publishQueue()
        resolveAndPlay(item)
    }

    fun next() = advance(manual = true)

    private fun advance(manual: Boolean) {
        when (val action = decideNext(manual)) {
            is NextAction.PlayQueue -> {
                history.addLast(queueIndex)
                queueIndex = action.index
                // The queue list itself is unchanged here — only which entry is current.
                // Without this the queue sheet's highlight stays frozen on the old row
                // forever, because currentQueueIndex is written only by publishQueue().
                publishQueue()
                resolveAndPlay(queue[queueIndex])
            }
            is NextAction.PlayUpNext -> {
                val current = queue.getOrNull(queueIndex)?.videoId
                val item = upNext.getOrNull(action.index)?.takeIf { it.videoId != current }
                    ?: upNext.firstOrNull { it.videoId != current }
                    ?: return
                history.addLast(queueIndex)
                queue.add(item)
                queueIndex = queue.lastIndex
                publishQueue()
                resolveAndPlay(item)
            }
            NextAction.ReplayCurrent -> queue.getOrNull(queueIndex)?.let { resolveAndPlay(it) }
            NextAction.Stop -> if (autoplayOn) startRadio(advanceAfter = true)
        }
        // Keep the radio stocked rather than waiting for it to run dry: the tail is
        // replaced before the user ever hears the end of it.
        // "Auto load more songs" is the switch for queue growth; with it off the
        // radio still delivers the next track on demand, it just stops stocking.
        if (AppSettings.autoLoadMore.value && radioGrows && queue.size - queueIndex <= TOPUP_AT) topUpRadio()
    }

    private fun topUpRadio() {
        val seed = queue.getOrNull(queueIndex) ?: return
        if (topUpJob?.isActive == true) return
        topUpJob = viewModelScope.launch {
            var more = try {
                searchRepository.getRelatedSongs(seed.videoId)
            } catch (_: Exception) {
                emptyList()
            }
            if (AppSettings.echoBrain.value) {
                // Echo Brain (local equivalent of Echo's neuroengine): also
                // seed from the most-played recent track so the radio stock
                // follows listening momentum, not just the current seed.
                val brainExtra = try {
                    val dao = appContext?.let { JukeboxDatabase.getDatabase(it).playHistoryDao() }
                    val top = dao?.observeAll()?.first()?.firstOrNull {
                        it.videoId != seed.videoId && queue.none { q -> q.videoId == it.videoId }
                    }
                    top?.let { searchRepository.getRelatedSongs(it.videoId).take(5) }.orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
                if (brainExtra.isNotEmpty()) more = more + brainExtra
            }
            if (more.isEmpty()) {
                radioGrows = false
                return@launch
            }
            // Queue was replaced (play-all, dismiss, another track) while the
            // fetch was in flight: merging into it would corrupt the new queue.
            if (queue.getOrNull(queueIndex)?.videoId != seed.videoId) return@launch
            val merged = PlaybackModes.appendRadio(
                queue = queue.map { it.videoId },
                more = more.map { it.videoId }
            )
            if (merged == null) {
                // Same tracks as the last fetch. Retrying would fetch forever and grow
                // nothing, so stop treating this queue as an endless radio.
                radioGrows = false
                return@launch
            }
            val byId = queue.associateBy { it.videoId } + more.associateBy { it.videoId }
            queue.clear()
            merged.forEach { id -> byId[id]?.let(queue::add) }
            publishQueue()
        }
    }

    // Song ended on its own: automatic advance (Repeat-One replays).
    private fun handleAutoAdvance() = advance(manual = false)

    private fun decideNext(manual: Boolean): NextAction = PlaybackModes.next(
        manual = manual,
        queueSize = queue.size,
        queueIndex = queueIndex,
        upNextSize = upNext.size,
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> PlaybackModes.REPEAT_ONE
            Player.REPEAT_MODE_ALL -> PlaybackModes.REPEAT_ALL
            else -> PlaybackModes.REPEAT_OFF
        },
        shuffleOn = shuffleOn,
        autoplayOn = autoplayOn
    )

    fun previous() {
        val back = history.removeLastOrNull()
        if (back != null && back != queueIndex) {
            queueIndex = back
            publishQueue()
            queue.getOrNull(queueIndex)?.let { resolveAndPlay(it) }
        } else if (queueIndex > 0) {
            queueIndex--
            publishQueue()
            resolveAndPlay(queue[queueIndex])
        }
    }

    fun seekTo(ms: Long) {
        playerManager.seekTo(ms)
        positionMs = ms
        updateLyricIndex()
        persistPlaybackState(force = true)
        broadcastIfHost(PlaybackActions.SEEK, ms)
    }

    /** Mini-player swipe-down dismiss (Kate): stop and clear the current song. */
    fun dismissMiniPlayer() {
        if (currentVideoId.isBlank() && queue.isEmpty()) return
        topUpJob?.cancel()
        queue.clear()
        queueIndex = -1
        history.clear()
        upNext = emptyList()
        queueIsHandBuilt = false
        radioGrows = false
        publishQueue()
        playerManager.stopPlayback()
        streamJob?.cancel()
        lyricsJob?.cancel()
        lyricsGeneration++
        currentVideoId = ""
        currentSongTitle = "Select a song to play"
        currentArtist = ""
        isPlaying = false
        isLoading = false
        positionMs = 0L
        durationMs = 0L
        savedPositionMs = 0L
        savedDurationMs = 0L
        _lyrics.value = null
        _lyricIndex.value = -1
        persistPlaybackState(force = true)
    }

    /** Relative seek for the 10-second transport buttons. */
    fun seekBy(deltaMs: Long) {
        val target = (positionMs + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
        seekTo(target)
    }

    /**
     * Off → all → one → off.
     *
     * [scope] is the screen asking. A non-null scope CLAIMS ownership first, without
     * clearing anything, so that playlist's button lights up and matches the live mode:
     * pressing Repeat on a playlist you are not currently playing must not silently throw
     * away the shuffle you set on the one that is. The default null is the player sheet,
     * which acts on whatever is playing and therefore leaves ownership alone.
     */
    fun toggleRepeat(scope: String? = null) {
        if (scope != null) queueScope = scope
        val next = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        repeatMode = next
        playerManager.setRepeatMode(next)
        persistMode()
    }

    fun toggleShuffle() {
        shuffleOn = !shuffleOn
        playerManager.setShuffleModeEnabled(shuffleOn)
        persistMode()
    }

    /**
     * Writes shuffle/repeat when "Remember shuffle and repeat" is on, and clears
     * the stored pair when it is off so a later re-enable cannot resurrect a
     * mode from a session the user has already left.
     */
    private fun persistMode() {
        val prefs = appContext?.getSharedPreferences("jukebox", Context.MODE_PRIVATE) ?: return
        if (AppSettings.rememberShuffleRepeat.value) {
            prefs.edit()
                .putBoolean(SHUFFLE_KEY, shuffleOn)
                .putInt(REPEAT_KEY, repeatMode)
                .apply()
        } else {
            prefs.edit().remove(SHUFFLE_KEY).remove(REPEAT_KEY).apply()
        }
    }

    fun toggleAutoplay() {
        autoplayOn = !autoplayOn
        appContext?.getSharedPreferences("jukebox", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(AUTOPLAY_KEY, autoplayOn)?.apply()
    }

    fun togglePauseHistory() {
        pauseHistory = !pauseHistory
        appContext?.getSharedPreferences("jukebox", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(PAUSE_HISTORY_KEY, pauseHistory)?.apply()
    }

    fun toggleCrossfade() {
        crossfadeOn = !crossfadeOn
        appContext?.getSharedPreferences("jukebox", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(CROSSFADE_KEY, crossfadeOn)?.apply()
        // Switching it off mid-ramp must not leave the player stuck below full volume.
        if (!crossfadeOn) {
            fadeJob?.cancel()
            fadeJob = null
            fadeTarget = 1f
            playerManager.setVolume(1f)
        }
    }

    fun startSleepTimer(minutes: Int) {
        val ms = minutes.coerceAtLeast(1) * 60_000L
        sleepTimerEndsAtMs = System.currentTimeMillis() + ms
        sleepTimerRemainingMs = ms
        sleepTimerActive = true
        sleepAfterTrack = false
    }

    /** Laya mode: pause when the current track ends instead of at a deadline. */
    fun startSleepAfterTrack() {
        sleepTimerActive = false
        sleepTimerRemainingMs = 0L
        sleepTimerEndsAtMs = 0L
        sleepAfterTrack = true
    }

    fun cancelSleepTimer() {
        sleepTimerActive = false
        sleepTimerRemainingMs = 0L
        sleepTimerEndsAtMs = 0L
        sleepAfterTrack = false
    }

    /**
     * Simple crossfade, two ticker rules and nothing else.
     *
     * Near the end of a playing track, ramp the volume down over what is left of it.
     * On a playing track that is NOT near its end while the volume is still low — a
     * new song after the fade-out, a seek back out of the window, a resume — ramp
     * back up. Every path (natural end, manual Next during a fade, pause/resume,
     * seek) lands on one of the two rules, so there is no per-event hook to miss.
     * Fade-out-then-fade-in on one player, not a true overlap — the agreed scope.
     */
    private fun tickCrossfade() {
        // Basic automix (no ML model): the fade window scales with the track
        // and the performance tier instead of the fixed crossfade slider.
        val automix = AppSettings.automixOn.value
        if (!crossfadeOn && !automix) {
            if (playerManager.volume() != 1f) playerManager.setVolume(1f)
            return
        }
        val fadeMs = if (automix) {
            val base = (durationMs * 0.08).toLong().coerceIn(2_000L, 12_000L)
            val multiplier = when (AppSettings.automixPerformance.value) {
                0 -> 0.7f
                2 -> 1.3f
                else -> 1f
            }
            (base * multiplier).toLong().coerceIn(1_000L, 15_000L)
        } else {
            AppSettings.crossfadeSeconds.value.coerceIn(1, 15) * 1000L
        }
        val remaining = durationMs - positionMs
        val nearEnd = durationMs > 0 && positionMs in 1..durationMs && remaining in 0..fadeMs
        when {
            nearEnd && isPlaying ->
                fadeVolumeTo(0f, remaining.coerceIn(150L, fadeMs))
            !nearEnd && isPlaying && playerManager.volume() < 1f ->
                fadeVolumeTo(1f, fadeMs)
            // Paused or idle: hold the current volume; the next tick re-picks a rule.
            else -> Unit
        }
    }

    /** Ramp the player volume to `target` over `durationMs` in 50ms steps. */
    private fun fadeVolumeTo(target: Float, durationMs: Long) {
        if (fadeJob?.isActive == true && fadeTarget == target) return
        fadeJob?.cancel()
        fadeTarget = target
        val start = playerManager.volume()
        if (start == target) return
        val steps = (durationMs / 50).coerceAtLeast(1L)
        fadeJob = viewModelScope.launch {
            for (i in 1..steps) {
                playerManager.setVolume(start + (target - start) * i / steps)
                delay(durationMs / steps)
            }
        }
    }

    /**
     * The playing song with all its metadata. The separate `currentSongTitle` /
     * `currentArtist` / `currentVideoId` fields have no thumbnail, so anything that
     * needs artwork — saving for offline, sharing — has to come from the queue entry
     * rather than be reassembled from scalars.
     */
    fun currentSong(): SearchResult? = queue.getOrNull(queueIndex)

    // Echo's Start Radio: fresh related songs replace everything after the
    // current one. Empty or failed fetch leaves the queue untouched.
    fun startRadio(advanceAfter: Boolean = false) {
        // Explicit rather than leaning on the getOrNull below: an emptied queue leaves
        // queueIndex at -1, and mergeRadio would compute subList(0, 0) — safe, meaningless.
        if (queueIndex < 0) return
        val current = queue.getOrNull(queueIndex) ?: return
        isLoadingRadio = true
        // Only one radio fetch at a time. Two overlapping ones merge against whatever queue
        // exists when they LAND, not when they started.
        radioJob?.cancel()
        radioJob = viewModelScope.launch {
            val radio = try {
                searchRepository.getRelatedSongs(current.videoId)
            } catch (_: Exception) {
                emptyList()
            }
            isLoadingRadio = false
            if (radio.isEmpty()) return@launch
            // playAll / playFromHere / next can replace the queue while this fetch is in
            // flight, and merging then would staple radio songs onto an unrelated album.
            if (queue.getOrNull(queueIndex)?.videoId != current.videoId) return@launch
            val merged = PlaybackModes.mergeRadio(
                queue = queue.map { it.videoId },
                queueIndex = queueIndex,
                radio = radio.map { it.videoId }
            )
            val byId = (queue + radio).associateBy { it.videoId }
            queue.clear()
            merged.forEach { id -> byId[id]?.let(queue::add) }
            publishQueue()
            upNext = emptyList()
            radioGrows = true
            // mergeRadio leaves queueIndex on the current song, so the fetch alone would
            // refill the queue in silence. advanceAfter is the autoplay path: step into the
            // first radio song. Safe to recurse — the queue now holds 2+ songs, so next()
            // takes the wrap branch instead of coming back here.
            if (advanceAfter && queue.size > queueIndex + 1) next()
        }
    }

    /**
     * Plays [songs] from the device, starting at [startIndex].
     *
     * The whole list becomes the queue so next/previous and Up Next behave exactly as they
     * do for a playlist. Radio is switched off for these: a related-songs lookup needs a
     * real videoId, and asking for one with "local:/storage/..." just wastes a round trip.
     */
    fun playLocalSongs(songs: List<LocalSong>, startIndex: Int = 0, scope: String? = null) {
        if (songs.isEmpty()) return
        enterScope(scope)
        queue.clear()
        history.clear()
        queue.addAll(songs.map { song -> localSongItem(song) })
        queueIndex = startIndex.coerceIn(0, queue.lastIndex)
        queueIsHandBuilt = false
        radioGrows = false
        publishQueue()
        resolveAndPlay(queue[queueIndex])
    }

    /**
     * A device file as a queue item.
     *
     * Public because the Local rows can also queue a single track ("Play next",
     * "Add to queue"), and the `local:` prefix is what tells playback to open the
     * content URI instead of asking YouTube for a stream. Duplicating that prefix
     * at a call site would be a silent break the day it changes.
     */
    fun localSongItem(song: LocalSong): SearchResult = song.toSearchResult()

    /** The song playing right now, when it came from the device rather than the network. */
    fun isPlayingLocal(): Boolean =
        queue.getOrNull(queueIndex)?.videoId?.startsWith(LOCAL_PREFIX) == true

    private fun resolveAndPlay(item: SearchResult, positionMs: Long = 0L) {
        val resumePos = if (item.isPodcastEpisode) PodcastProgress.get(item.videoId) else positionMs
        currentVideoId = item.videoId
        // A fresh user-initiated play gets a fresh error-retry budget.
        lastPlayedItem = item
        streamRetryCount = 0
        playRequested = true
        saveNowPlaying(item)
        // The seek target belongs to the new item, not the previous song's live
        // position. Clearing it also stops a stale duration following the track.
        this.positionMs = resumePos
        savedPositionMs = resumePos
        durationMs = 0L
        savedDurationMs = 0L
        currentSongTitle = "Loading..."
        currentArtist = item.artist
        isLoading = true
        isPlaying = false
        audioSourceLabel = ""
        sponsorSegments = emptyList()
        sponsorJob?.cancel()
        // New song → drop old lyrics immediately, then fetch in the background.
        // Every entry point (play, playAll, next, previous, queue tap) routes here.
        _lyrics.value = null
        _lyricIndex.value = -1
        resetLyricsProviderStates(item.videoId)
        _translationStatus.value = TranslationUiState.Idle
        translationJob?.cancel()
        lyricsJob?.cancel()
        // Bumped BEFORE the job starts: see the field's note on why the job itself is
        // not a usable identity for "am I still the current fetch".
        val lyricsFor = ++lyricsGeneration
        _isLoadingLyrics.value = true
        // Any track change announces itself to the room — next/previous/pick all
        // funnel through here, and nothing else announces CHANGE_TRACK. Callers
        // set queueIndex before this runs, so currentSong() IS the new track.
        broadcastIfHost(PlaybackActions.CHANGE_TRACK, positionMs)
        // Track changes are rare and matter most: checkpoint the new index and
        // seek target right away instead of waiting for the next ticker save.
        persistPlaybackState(force = true)
        lyricsJob = viewModelScope.launch {
            try {
                // Echo passes the track's real duration to its lyrics providers,
                // and they duration-match candidates (LRCLIB ±10s window, Kugou,
                // Unison…): a music-video cut's timestamps sit seconds off the
                // album cut's audio. Fetching as "unknown" (0) picked wrong-cut
                // lyrics whose words visibly lag/lead the vocal. The controller
                // duration is only real once the new item prepares, so wait for
                // it (bounded; the stream resolves in parallel in streamJob).
                // Data Saver (Echo): lyrics fetching is off while it is on.
                // Cache first, before any waiting: a song fetched (or downloaded)
                // before shows its lyrics the moment the panel opens instead of
                // after the duration-aware network fetch below.
                var fetched: LyricsResponse? = if (AppSettings.dataSaver.value) null else try {
                    lyricsRepository.cachedLyrics(item.title, item.artist, item.videoId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (fetched == null && !AppSettings.dataSaver.value) {
                    var fetchDurationMs = 0L
                    // Wait for THIS track's item (cache key == videoId), not
                    // the still-loaded previous track's duration.
                    var waitedMs = 0L
                    // 5s: the duration only shapes provider candidate matching;
                    // past prepare-on-a-working-network it has already arrived,
                    // and waiting longer just extended the first-tap spinner.
                    while (waitedMs < 5_000L && lyricsFor == lyricsGeneration) {
                        if (playerManager.currentCacheKey() == item.videoId) {
                            val d = playerManager.durationMs()
                            if (d > 0L) { fetchDurationMs = d; break }
                        }
                        delay(100)
                        waitedMs += 100
                    }
                    // Superseded by a skip while waiting: this fetch belongs to
                    // a song that is no longer playing.
                    if (lyricsFor != lyricsGeneration) return@launch
                    fetched = try {
                        lyricsRepository.getSyncedLyrics(
                            item.title,
                            lyricsArtistFor(item, fetchDurationMs),
                            fetchDurationMs,
                            videoId = item.videoId,
                            forceProviderId = lyricsProviderOverride
                                ?.takeIf { lyricsOverrideVideoId == item.videoId },
                            onProviderStarted = { onProviderStarted(item.videoId, it) },
                            onProviderResult = { id, found ->
                                onProviderResult(item.videoId, id, found)
                            }
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                // The reading is filled in BEFORE anything is published: it is pure
                // string work with no model to download, so unlike the English below
                // it is ready the moment the lyrics are, and there is no reason to
                // push a second copy of the list just to add it.
                val reading = if (fetched != null && appContext != null) {
                    Romanizer.fill(appContext!!, fetched)
                } else {
                    fetched
                }
                if (lyricsFor != lyricsGeneration) return@launch
                _lyrics.value = reading
                // Remember it. Every provider here is a network API, so without this a
                // downloaded song showed "No lyrics found" offline even after it had been
                // fetched successfully moments earlier — the fetch result was thrown away.
                if (reading != null) lyricsRepository.remember(item.title, item.artist, reading, item.videoId)
                updateLyricIndex()
                // Preload the next queue entry's lyrics so the panel already has
                // them when the track changes. The repository memoises results,
                // so this warms the cache instead of fetching twice.
                if (AppSettings.preloadLyrics.value && !AppSettings.dataSaver.value) preloadNextLyrics(item)
                // AI translation (Echo-style): cached results apply instantly;
                // with auto-translate on, the rest fills in when the provider
                // answers. Runs after publishing so lines always show first.
                if (reading != null && reading.isSynced) {
                    applyAiTranslation(lyricsFor, forceNetwork = false)
                }
            } finally {
                // A stale fetch landing after a skip must not clear the new one.
                if (lyricsFor == lyricsGeneration) _isLoadingLyrics.value = false
            }
        }
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            // A local song has no YouTube videoId, so it is queued under "local:<path>"
            // and recognised here. Its bytes are already on disk, so resolving a stream
            // URL first would only add a way to fail. Living inside resolveAndPlay means
            // next(), previous(), the history stack and queue taps all work on local
            // songs with no special cases anywhere else.
            if (item.videoId.startsWith(LOCAL_PREFIX)) {
                isLoading = false
                currentSongTitle = item.title
                playerManager.playFromUrl(
                    url = item.videoId.removePrefix(LOCAL_PREFIX),
                    videoId = item.videoId,
                    title = item.title,
                    artist = item.artist,
                    artUrl = item.thumbnailUrl,
                    positionMs = resumePos
                )
                recordPlay(item)
                return@launch
            }
            // A downloaded song does not need a stream URL to start: its bytes are already
            // in the download cache under the bare videoId, which is the custom cache key
            // the player now uses. Resolving a URL first would put a hard network
            // dependency in front of every play, so a downloaded song failed with the
            // radio off even though it was on disk.
            val offlineReady = JukeboxDownloads.isDownloaded(item.videoId)
            val url = if (offlineReady) {
                JukeboxDownloads.offlinePlaceholderUri(item.videoId)
            } else {
                resolveStreamUrl(item)
            }
            isLoading = false
            if (url != null) {
                currentSongTitle = item.title
                playerManager.playFromUrl(
                    url = url,
                    videoId = item.videoId,
                    title = item.title,
                    artist = item.artist,
                    artUrl = item.thumbnailUrl,
                    positionMs = resumePos
                )
                recordPlay(item)
                isPlaying = true
                loadSponsorSegments(item)
                preloadNextStreams(item)
            } else {
                giveUpOnTrack()
            }
            viewModelScope.launch {
                val related = try {
                    searchRepository.getRelatedSongs(item.videoId)
                } catch (_: Exception) {
                    emptyList()
                }
                // A slow fetch for a previous song must not overwrite the
                // current song's up-next when it lands late.
                if (currentVideoId == item.videoId) upNext = related
            }
        }
    }

    /**
     * Resolves a playable URL for [item]. Optional free catalogues are tried
     * first according to the Audio source preference; any miss falls back to the
     * normal YouTube Music extractor. Data saver disables the higher-bitrate
     * catalogue lookups so it keeps its promise of using less data.
     */
    private suspend fun resolveStreamUrl(item: SearchResult, allowExtra: Boolean = true): String? {
        // Playback engine pins or defers to the audio-source preference.
        val option = when (AppSettings.playbackEngine.value) {
            PlaybackEngineOption.YOUTUBE -> AudioSourceOption.YOUTUBE
            PlaybackEngineOption.CATALOGUES ->
                AppSettings.audioSource.value.takeIf { it != AudioSourceOption.YOUTUBE }
                    ?: AudioSourceOption.AUTO
            PlaybackEngineOption.AUTO -> AppSettings.audioSource.value
        }
        val jioEnabled = AppSettings.jioSaavnEnabled.value
        val monoEnabled = AppSettings.monochromeEnabled.value
        // Echo-style per-catalogue switches: both off = YouTube only; a pinned
        // choice whose switch is off demotes to the other catalogue, then YouTube.
        val extraOption = when {
            option == AudioSourceOption.YOUTUBE -> AudioSourceOption.YOUTUBE
            !jioEnabled && !monoEnabled -> AudioSourceOption.YOUTUBE
            option == AudioSourceOption.MONOCHROME && !monoEnabled ->
                if (jioEnabled) AudioSourceOption.JIOSAAVN else AudioSourceOption.YOUTUBE
            option == AudioSourceOption.JIOSAAVN && !jioEnabled ->
                if (monoEnabled) AudioSourceOption.MONOCHROME else AudioSourceOption.YOUTUBE
            else -> option
        }
        val extraAllowed = allowExtra && !AppSettings.dataSaver.value &&
            !item.isPodcastEpisode && extraOption != AudioSourceOption.YOUTUBE

        suspend fun resolveYouTube(): String? {
            audioSourceLabel = "YouTube Music"
            return try {
                searchRepository.getAudioStreamUrl(
                    item.videoId,
                    appContext?.let { StreamQuality.forStreaming(it) }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

        // User extension servers first when "Prefer extension audio" is on
        // (Echo's extension priority); data saver still wins over everything.
        if (!AppSettings.dataSaver.value && ExtensionSources.preferExtensions && ExtensionSources.hasEnabled()) {
            val ext = try {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    ExtensionSources.resolve(item.title, item.artist)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (ext != null) {
                audioSourceLabel = "${ext.sourceName} · ${ext.qualityLabel}"
                return ext.url
            }
        }

        if (!extraAllowed) return resolveYouTube()

        // Race the catalogue against YouTube: whichever answers first starts
        // playback. Sequential catalogue-first cost up to ~6s of dead time
        // on slow networks before YouTube even began.
        val racedWinner = kotlinx.coroutines.coroutineScope {
            val extraDeferred = async {
                try {
                    kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                        ExtraAudioSources.resolve(
                            title = item.title,
                            artist = item.artist,
                            durationMs = 0L,
                            option = extraOption,
                            allowJioSaavn = jioEnabled,
                            allowMonochrome = monoEnabled
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            val youtubeDeferred = async { resolveYouTube() }
            var extraWinner: ExtraStreamResult? = null
            // select() only once: a completed Deferred stays "ready" forever, so
            // re-registering its clause in a loop lets it win every later select
            // instantly (with null) and starves the other side. Await the loser
            // directly when the first finisher produced nothing.
            val first = kotlinx.coroutines.selects.select<Pair<String?, Boolean>> {
                youtubeDeferred.onAwait { it to false }
                extraDeferred.onAwait { result ->
                    if (result != null) extraWinner = result
                    result?.url to true
                }
            }
            // A real winner starts playback now. Cancel the slower side instead
            // of leaving coroutineScope to wait for its 6s budget/blocking HTTP:
            // that wait was the multi-second tap-to-audio stall on every track.
            if (first.first != null) {
                if (first.second) youtubeDeferred.cancel() else extraDeferred.cancel()
            }
            val winner: String?
            val winningExtra: ExtraStreamResult?
            if (first.first != null) {
                winner = first.first
                winningExtra = if (first.second) extraWinner else null
            } else if (first.second) {
                winner = youtubeDeferred.await()
                winningExtra = extraWinner
            } else {
                val extra = extraDeferred.await()
                winner = extra?.url
                winningExtra = extra
            }
            if (winningExtra != null) {
                audioSourceLabel = "${winningExtra.sourceName} · ${winningExtra.qualityLabel}"
            }
            winner
        }
        if (racedWinner != null) return racedWinner
        // Last resort: user extension servers before giving up on the track.
        if (!AppSettings.dataSaver.value && ExtensionSources.hasEnabled()) {
            val ext = try {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    ExtensionSources.resolve(item.title, item.artist)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (ext != null) {
                audioSourceLabel = "${ext.sourceName} · ${ext.qualityLabel}"
                return ext.url
            }
        }
        return null
    }

    /** Saves an episode's playhead a couple of times a second while it plays. */
    private fun persistPodcastProgress() {
        val item = currentSong() ?: return
        if (!item.isPodcastEpisode || !isPlaying) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastPodcastSaveAt < 2000L) return
        lastPodcastSaveAt = now
        val nearEnd = durationMs > 0L && positionMs >= durationMs - 2000L
        PodcastProgress.save(item.videoId, if (nearEnd) 0L else positionMs)
    }

    private fun loadSponsorSegments(item: SearchResult) {
        sponsorSegments = emptyList()
        lastSponsorSkipAt = 0L
        if (!AppSettings.sponsorBlock.value) return
        if (item.videoId.isBlank() || item.videoId.startsWith(LOCAL_PREFIX) || item.isPodcastEpisode) return
        sponsorJob?.cancel()
        sponsorJob = viewModelScope.launch {
            val list = SponsorBlockRepository.segments(item.videoId)
            if (currentVideoId == item.videoId) sponsorSegments = list
        }
    }

    /** Jump over the SponsorBlock segment the playhead is currently inside. */
    private fun skipSponsorIfNeeded() {
        if (!AppSettings.sponsorBlock.value || sponsorSegments.isEmpty()) return
        if (!isPlaying || currentVideoId.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSponsorSkipAt < 1200L) return
        val pos = positionMs
        val hit = sponsorSegments.firstOrNull { pos >= it.startMs && pos < it.endMs } ?: return
        lastSponsorSkipAt = now
        val target = (hit.endMs + 80L).coerceAtLeast(0L)
        playerManager.seekTo(target)
        positionMs = target
        updateLyricIndex()
    }

    /** Push current DSP / speed / skip-silence settings to the playback service. */
    fun applyPlaybackEffects() {
        playerManager.applyAudioSettings(
            skipSilence = AppSettings.skipSilence.value,
            loudness = AppSettings.loudnessNormalization.value,
            speedPct = AppSettings.playbackSpeedPct.value,
            pitchSemitones = AppSettings.pitchSemitones.value
        )
    }

    /**
     * A song that cannot be repaired: skip it when "Auto-skip on error" is on,
     * otherwise say so in the header instead of leaving a silent 0:00.
     *
     * The queue-size check keeps a one-song queue from calling next() into an
     * empty list, which would clear the header and hide the failure entirely.
     */
    private var consecutiveGiveUps = 0

    private fun giveUpOnTrack() {
        jukebox.music.data.PlaybackDiagnostics.log(
            "give up video=$currentVideoId title=$currentSongTitle"
        )
        consecutiveGiveUps++
        // A queue that keeps failing (offline, dead resolver) must settle
        // instead of wrap-skipping forever under autoplay.
        val exhausted = queue.size > 1 && consecutiveGiveUps > queue.size
        if (AppSettings.autoSkipOnError.value && queue.size > 1 && !exhausted) {
            next()
        } else {
            isPlaying = false
            playRequested = false
            currentSongTitle = "Couldn't load audio"
        }
    }

    /**
     * Echo's resolve-on-error. The stream URL died — expired, refused, or
     * dropped mid-song — so the cached URL is stale: drop it, resolve a fresh
     * one, and resume where playback stopped. Three tries per song, and then
     * it fails honestly instead of looping; the counter resets only when a new
     * song is requested, never on a brief "playing" blip, so a song that dies
     * two seconds in cannot retry forever. Local and downloaded songs are bytes
     * on disk — a failure there is not a URL problem, so they are left alone.
     *
     * `internal`, not private: Home and Search both put a Retry control on screen and
     * call this directly.
     */
    internal fun retryPlayback(fromRefusal: Boolean = false) {
        val item = lastPlayedItem ?: return
        if (item.videoId.startsWith(LOCAL_PREFIX) || JukeboxDownloads.isDownloaded(item.videoId)) return
        if (streamRetryCount >= 3) {
            streamRetryCount = 0
            giveUpOnTrack()
            return
        }
        streamRetryCount++
        Log.w("JukeboxPlayer", "retry stream video=${item.videoId} attempt=$streamRetryCount")
        // Where it died, so the retry resumes instead of restarting.
        val resumeFrom = playerManager.positionMs()
        SearchRepository.invalidateStream(item.videoId)
        retryJob?.cancel()
        retryJob = viewModelScope.launch {
            // Echo's retry backoff: 3s doubling per attempt, capped at 30s —
            // recovering from a throttle window needs air, not a hammer.
            delay(minOf(3000L * (1L shl (streamRetryCount - 1).coerceIn(0, 4)), 30_000L))
            val url = resolveStreamUrl(item, allowExtra = false)
            // The user skipped to another song while this resolve was in flight —
            // the fresh URL belongs to a song that is no longer current.
            if (currentVideoId != item.videoId) return@launch
            if (url == null) {
                Log.w("JukeboxPlayer", "retry stream failed video=${item.videoId}")
                jukebox.music.data.PlaybackDiagnostics.log(
                    "retry failed video=${item.videoId} attempt=$streamRetryCount"
                )
                currentSongTitle = "Couldn't load audio"
                streamRetryCount = 0
                return@launch
            }
            Log.d("JukeboxPlayer", "retry stream ready video=${item.videoId} attempt=$streamRetryCount")
            currentSongTitle = item.title
            // A refusal retry starts while the old URL is still playing its buffer:
            // resume where playback is now, not where it was seconds ago.
            val resumePosition = if (fromRefusal) playerManager.positionMs() else resumeFrom
            playerManager.playFromUrl(
                url = url,
                videoId = item.videoId,
                title = item.title,
                artist = item.artist,
                artUrl = item.thumbnailUrl,
                positionMs = resumePosition
            )
        }
    }

    /**
     * One row per play for the History screen. Called only where playback
     * actually starts (both playFromUrl call sites in resolveAndPlay), so a
     * song whose URL failed to resolve never lands in history. A retry of the
     * same song deliberately does not record again — it is one play.
     *
     * The row snapshots title/artist/artwork rather than looking them up
     * later: history must render offline and survive the video disappearing
     * upstream. A DB failure must never break playback, hence runCatching.
     */
    private fun recordPlay(item: SearchResult) {
        consecutiveGiveUps = 0
        if (pauseHistory) return
        if (item.videoId.isBlank()) return
        val dao = appContext?.let { JukeboxDatabase.getDatabase(it).playHistoryDao() } ?: return
        viewModelScope.launch {
            runCatching {
                dao.insert(
                    PlayHistoryEntity(
                        videoId = item.videoId,
                        title = item.title,
                        artist = item.artist,
                        thumbnailUrl = item.thumbnailUrl.takeIf { it.isNotBlank() },
                        durationMs = playerManager.durationMs(),
                        albumBrowseId = item.albumBrowseId
                    )
                )
                // "Frequently played" is three plays of the same song, counted
                // from the rows the History screen already reads.
                if (AppSettings.autoDownloadFrequent.value && dao.countFor(item.videoId) >= 3) {
                    JukeboxDownloads.autoDownload(item)
                }
            }
        }
    }

    /**
     * Warms the lyrics cache for whatever plays after [current].
     *
     * Looks at the queue first and falls back to the radio's up-next list, which
     * is where the next track usually comes from once a queue runs out.
     */
    /**
     * Laya-style provider switch from the player: force one provider for the
     * current song only and refetch in place. Playback is untouched — this
     * re-runs only the lyrics fetch, with the now-known duration.
     */
    fun applyLyricsProviderOverride(providerId: String) {
        val item = currentSong() ?: return
        // Commit the override only once this provider actually returns lyrics:
        // a "Tap to fetch" row that misses must not leave a dead override (or
        // close the picker on a failure). FOUND rows are served from the race
        // hit, so the switch is still instant.
        refetchLyrics(item, providerId)
    }

    /** Reset button: drop the forced provider (and its cached result) and refetch normally. */
    fun clearLyricsProviderOverride() {
        val item = currentSong() ?: return
        lyricsProviderOverride = null
        lyricsOverrideVideoId = null
        lyricsRepository.forget(item.title, item.artist, item.videoId)
        refetchLyrics(item, null)
    }

    /** After Edit-lyrics Save: the repository now serves the custom text first. */
    fun refreshLyricsAfterCustomEdit() {
        val item = currentSong() ?: return
        refetchLyrics(item, null)
    }

    /** Edit-lyrics Reset: drop the custom text (and the cached custom result), refetch normally. */
    fun clearCustomLyricsForCurrent() {
        val ctx = appContext ?: return
        val item = currentSong() ?: return
        jukebox.music.data.CustomLyricsStore.remove(ctx, item.videoId)
        lyricsProviderOverride = null
        lyricsOverrideVideoId = null
        lyricsRepository.forget(item.title, item.artist, item.videoId)
        refetchLyrics(item, null)
    }

    private fun refetchLyrics(item: SearchResult, forceProviderId: String?) {
        if (lyricsStatesVideoId != item.videoId) resetLyricsProviderStates(item.videoId)
        val lyricsFor = ++lyricsGeneration
        lyricsJob?.cancel()
        _isLoadingLyrics.value = true
        lyricsJob = viewModelScope.launch {
            val fetched = try {
                lyricsRepository.getSyncedLyrics(
                    item.title,
                    lyricsArtistFor(item),
                    durationMs,
                    videoId = item.videoId,
                    forceProviderId = forceProviderId,
                    onProviderStarted = { onProviderStarted(item.videoId, it) },
                    onProviderResult = { id, found -> onProviderResult(item.videoId, id, found) }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (lyricsFor != lyricsGeneration) return@launch
            _isLoadingLyrics.value = false
            // Forced provider has nothing for this song: keep the lyrics on
            // screen and say so, instead of blanking to "No lyrics found".
            if (fetched == null && forceProviderId != null) {
                val label = jukebox.music.data.lyrics.LyricsProviderRegistry.all
                    .firstOrNull { it.id == forceProviderId }?.label ?: forceProviderId
                appContext?.let {
                    android.widget.Toast.makeText(it, "No lyrics from $label for this song", android.widget.Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            val reading = if (fetched != null && appContext != null) {
                Romanizer.fill(appContext!!, fetched)
            } else {
                fetched
            }
            _lyrics.value = reading
            if (reading != null) {
                lyricsRepository.remember(item.title, item.artist, reading, item.videoId)
                if (forceProviderId != null) {
                    lyricsProviderOverride = forceProviderId
                    lyricsOverrideVideoId = item.videoId
                    appContext?.let {
                        android.widget.Toast.makeText(it, "Lyrics by ${reading.provider}", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            updateLyricIndex()
        }
    }

    private fun preloadNextLyrics(current: SearchResult) {
        val upcoming = queue.getOrNull(queueIndex + 1)
            ?: upNext.firstOrNull { it.videoId != current.videoId }
            ?: return
        if (upcoming.videoId == current.videoId || upcoming.videoId.startsWith(LOCAL_PREFIX)) return
        if (upcoming.title.isBlank()) return
        viewModelScope.launch {
            runCatching {
                lyricsRepository.getSyncedLyrics(
                    upcoming.title,
                    upcoming.artist,
                    0L,
                    videoId = upcoming.videoId
                )
            }
        }
    }

    /**
     * Echo's Preload Next Song: resolve the next [AppSettings.preloadLimit]
     * queue entries' stream URLs ahead of time (the repository memoises them),
     * so Next starts instantly. Off while Data Saver is on; the current
     * track's source label is restored after warming the next ones.
     */
    private fun preloadNextStreams(current: SearchResult) {
        if (!AppSettings.preloadNextSong.value || AppSettings.dataSaver.value) return
        val limit = AppSettings.preloadLimit.value.coerceIn(1, 10)
        val upcoming = queue.drop(queueIndex + 1).take(limit)
            .filter { it.videoId.isNotBlank() && !it.videoId.startsWith(LOCAL_PREFIX) }
        if (upcoming.isEmpty()) return
        viewModelScope.launch {
            val savedLabel = audioSourceLabel
            for (next in upcoming) {
                if (currentVideoId != current.videoId) break
                runCatching { resolveStreamUrl(next) }
                audioSourceLabel = savedLabel
            }
        }
    }

    /**
     * positionMs → lyricIndex: the last line whose start time has passed.
     * Lines are sorted by timeMs, so this is one reverse scan. Runs on the
     * 32ms lyrics ticker (plus seek + fetch) so line switches land on the
     * vocal instead of up to 500ms after it.
     */    private fun updateLyricIndex(atMs: Long? = null) {
        val lines = _lyrics.value?.lines
        if (lines.isNullOrEmpty()) {
            if (_lyricIndex.value != -1) _lyricIndex.value = -1
            return
        }
        val pos = (atMs ?: (positionMs + AppSettings.effectiveLyricsOffsetMs(currentVideoId))).coerceAtLeast(0L)
        var idx = lines.size - 1
        while (idx >= 0 && lines[idx].timeMs > pos) idx--
        if (idx != _lyricIndex.value) _lyricIndex.value = idx
    }

    /** Manual AI-translate trigger from the lyrics screen (Echo's menu action). */
    fun translateCurrentLyrics() {
        applyAiTranslation(lyricsGeneration, forceNetwork = true)
    }

    /**
     * Applies cached translations immediately; hits the network only when
     * forced (manual tap) or auto-translate is on. Generation-guarded so a
     * slow answer for the previous song never lands on the current one.
     */
    private fun applyAiTranslation(generation: Int, forceNetwork: Boolean) {
        val ctx = appContext ?: return
        val current = _lyrics.value ?: return
        if (!current.isSynced) return
        val item = queue.getOrNull(queueIndex) ?: return
        val config = AiLyricsTranslator.config(ctx)
        val cacheKey = translationCacheKey(item)
        val dir = java.io.File(ctx.cacheDir, "translations")
        val cached = AiLyricsTranslator.loadCache(dir, cacheKey, config)
        if (cached != null) {
            applyTranslationTexts(cached)
            return
        }
        if (!forceNetwork && !LyricsStyleStore.getAiAuto(ctx)) return
        if (!AiLyricsTranslator.isConfigured(config)) {
            if (forceNetwork) {
                _translationStatus.value = TranslationUiState.Error(
                    "Add an API key in Settings → Lyrics for AI translation"
                )
            }
            return
        }
        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            _translationStatus.value = TranslationUiState.Translating
            val result = AiLyricsTranslator.translateTexts(
                current.lines.map { it.text }, config, dir, cacheKey
            )
            if (generation != lyricsGeneration) return@launch
            result.onSuccess { texts ->
                applyTranslationTexts(texts)
                _translationStatus.value = TranslationUiState.Done
            }.onFailure { e ->
                if (e is CancellationException) throw e
                _translationStatus.value =
                    TranslationUiState.Error(e.message ?: "Translation failed")
            }
        }
    }

    private fun applyTranslationTexts(texts: List<String>) {
        val now = _lyrics.value ?: return
        _lyrics.value = now.copy(
            lines = now.lines.mapIndexed { i, line ->
                texts.getOrNull(i)?.let { line.copy(translation = it) } ?: line
            }
        )
    }

    private fun translationCacheKey(item: SearchResult): String {
        val base = if (item.videoId.length == 11 && !item.videoId.startsWith("local:")) item.videoId
            else "${item.title}|${item.artist}".lowercase()
        // Content hash: a different lyrics source for the same song must not
        // reuse another source's per-index translations.
        val contentHash = _lyrics.value?.lines?.hashCode() ?: 0
        return "$base#$contentHash"
    }

    fun togglePlay() {
        if (isPlaying) {
            playerManager.pauseAudio()
            isPlaying = false
            playRequested = false
            persistPlaybackState(force = true)
            broadcastIfHost(PlaybackActions.PAUSE, positionMs)
        } else {
            playRequested = true
            // Reopened after Android killed the service: there is nothing left to
            // resume, so replay the restored song instead of tapping a dead button.
            // An ENDED item is retained by the controller, so bare play() would
            // be a silent no-op: seek back to 0 first. ERROR needs a re-resolve.
            when (playerManager.playbackState()) {
                Player.STATE_ENDED -> {
                    playerManager.seekTo(0L)
                    positionMs = 0L
                    playerManager.resumeAudio()
                    broadcastIfHost(PlaybackActions.PLAY, positionMs)
                }
                Player.STATE_IDLE -> {
                    if (playerManager.currentMediaItem() == null) {
                        queue.getOrNull(queueIndex)?.let { resolveAndPlay(it, savedPositionMs) }
                    } else {
                        playerManager.resumeAudio()
                        broadcastIfHost(PlaybackActions.PLAY, positionMs)
                    }
                }
                else -> {
                    playerManager.resumeAudio()
                    broadcastIfHost(PlaybackActions.PLAY, positionMs)
                }
            }
        }
    }

    /**
     * Like/unlike the playing song. The heart flips immediately in
     * [LikeStore]; signed in, it also syncs to YouTube Music. Signed out it
     * stays a local-only mark. Local files never leave the device.
     */
    fun toggleLike() {
        val id = currentVideoId
        if (id.isBlank()) return
        setLikedState(id, !LikeStore.isLiked(id))
    }

    /** Like/unlike any song (e.g. from a row menu), not just the playing one. */
    fun toggleLikeFor(song: SearchResult) {
        if (song.videoId.isBlank()) return
        setLikedState(song.videoId, !LikeStore.isLiked(song.videoId), song)
    }

    private fun setLikedState(id: String, nowLiked: Boolean, song: SearchResult? = null) {
        LikeStore.setLiked(id, nowLiked)
        if (nowLiked) {
            // Keep the metadata so the Liked-songs page can render this song
            // even when YouTube never confirms the sync.
            (song?.takeIf { it.videoId == id } ?: currentSong()?.takeIf { it.videoId == id })
                ?.let { LikeStore.remember(it) }
        }
        if (nowLiked && LikeStore.isDisliked(id)) {
            LikeStore.setDisliked(id, false)
        }
        // Auto-download liked songs: the heart is the user's signal to keep it.
        if (nowLiked && AppSettings.autoDownloadLiked.value) {
            (song?.takeIf { it.videoId == id } ?: currentSong()?.takeIf { it.videoId == id })
                ?.let { JukeboxDownloads.autoDownload(it) }
        }
        // Fire-and-forget like Echo (SyncUtils channel): the local mark is
        // the truth for the heart; a failed sync never rolls it back, and
        // the tombstone in LikeStore keeps the Liked page merge honest.
        if (YtCookieStore.hasSapisid() && !id.startsWith("local:")) {
            viewModelScope.launch {
                if (!searchRepository.setVideoLike(id, nowLiked) &&
                    AppSettings.youtubeSync.value
                ) {
                    AccountLibrary.noteSyncError("A like couldn't reach YouTube — the heart is saved on this device")
                }
            }
        }
    }

    /**
     * Dislike the playing song (Echo behavior): marks it disliked, clears any
     * like, syncs when signed in, and skips to the next track. Disliking
     * again removes the mark without skipping.
     */
    fun toggleDislike() {
        val id = currentVideoId
        if (id.isBlank()) return
        setDislikedState(id, !LikeStore.isDisliked(id), skipIfCurrent = true)
    }

    /** Dislike/undislike any song (e.g. from a row menu). */
    fun toggleDislikeFor(videoId: String) {
        if (videoId.isBlank()) return
        setDislikedState(videoId, !LikeStore.isDisliked(videoId), skipIfCurrent = videoId == currentVideoId)
    }

    private fun setDislikedState(id: String, nowDisliked: Boolean, skipIfCurrent: Boolean) {
        LikeStore.setDisliked(id, nowDisliked)
        if (YtCookieStore.hasSapisid() && !id.startsWith("local:")) {
            viewModelScope.launch {
                if (!searchRepository.setVideoDislike(id, nowDisliked) &&
                    AppSettings.youtubeSync.value
                ) {
                    AccountLibrary.noteSyncError("A dislike couldn't reach YouTube — saved on this device")
                }
            }
        }
        if (nowDisliked) {
            if (LikeStore.isLiked(id)) LikeStore.setLiked(id, false)
            if (skipIfCurrent) next()
        }
    }

    /** Wire the sync manager so this ViewModel can broadcast/apply Listen Together actions. */
    fun setSyncManager(manager: SyncManager) {
        syncManager = manager
        // Guest side: apply remote host actions to the local player. The socket
        // delivers on a background thread, but every branch here touches the
        // Media3 controller and Compose state — both need the main thread.
        manager.onApplyPlaybackAction = { action ->
            viewModelScope.launch { applyRemoteAction(action) }
        }
    }

    /** Host: push the room's current track/queue/position to a newly joined guest. */
    fun broadcastCurrentTrackToRoom() {
        val manager = syncManager ?: return
        if (manager.role != jukebox.music.data.listen.RoomRole.HOST) return
        broadcastIfHost(PlaybackActions.CHANGE_TRACK, positionMs)
    }

    private fun broadcastIfHost(action: String, positionMs: Long) {        val manager = syncManager ?: return
        if (manager.role != jukebox.music.data.listen.RoomRole.HOST) return
        val track = currentSong()
        manager.hostPlaybackChanged(
            action = action,
            positionMs = positionMs,
            trackInfo = track?.let {
                TrackInfo(id = it.videoId, title = it.title, artist = it.artist, thumbnailUrl = it.thumbnailUrl)
            },
            queue = queueList.map {
                TrackInfo(id = it.videoId, title = it.title, artist = it.artist, thumbnailUrl = it.thumbnailUrl)
            }
        )
    }

    private fun applyRemoteAction(action: PlaybackActionPayload) {
        val remotePosition = action.positionMs ?: 0L
        when (action.action) {
            PlaybackActions.PLAY -> {
                if (!isPlaying) playerManager.resumeAudio()
                isPlaying = true
                if (syncManager?.needsDriftCorrection(positionMs) == true) {
                    playerManager.seekTo(remotePosition)
                    positionMs = remotePosition
                }
            }
            PlaybackActions.PAUSE -> {
                playerManager.pauseAudio()
                isPlaying = false
                if (syncManager?.needsDriftCorrection(positionMs) == true) {
                    playerManager.seekTo(remotePosition)
                    positionMs = remotePosition
                }
            }
            PlaybackActions.SEEK -> {
                if (syncManager?.needsDriftCorrection(positionMs) == true) {
                    playerManager.seekTo(remotePosition)
                    positionMs = remotePosition
                }
            }
            PlaybackActions.CHANGE_TRACK -> {
                action.trackInfo?.let { track ->
                    val item = SearchResult(track.id, track.title, track.artist, track.thumbnailUrl.orEmpty())
                    queue.clear()
                    history.clear()
                    queue.add(item)
                    queueIndex = 0
                    publishQueue()
                    resolveAndPlay(item, remotePosition)
                }
            }
        }
    }

    fun release() {
        // Save before tearing the controller down: its position is the freshest
        // source an in-place update or a Home press will ever get.
        saveQueue()
        ticker?.cancel()
        lyricsTicker?.cancel()
        playerManager.releasePlayer()
    }

    override fun onCleared() {
        // The service outlives this ViewModel (Back keeps music playing);
        // drop the static transport handlers so notification Next/Prev
        // cannot invoke a dead VM (they re-register on next attach).
        PlaybackService.prevHandler = null
        PlaybackService.nextHandler = null
        PlaybackService.streamRefusedHandler = null
        saveQueue()
        ticker?.cancel()
        lyricsTicker?.cancel()
        playerManager.releasePlayer()
        super.onCleared()
    }
}

/** What the watchdog wants the player to do about a song that will not start. */
internal enum class StallAction { None, Retry, GiveUp }

/**
 * Notices a song that is buffering far longer than any network hiccup explains.
 *
 * ExoPlayer stays in STATE_BUFFERING indefinitely when the server accepts the
 * connection and then sends nothing: it emits no error, so onPlaybackError never
 * fires, and the screen sits at 0:00 / 0:00 forever with nothing to tap. This is
 * the clock that turns "still waiting" into an action.
 *
 * Its own retry budget, deliberately separate from retryPlayback()'s. That counter
 * is reset by retryPlayback() whenever a fresh URL resolves successfully — and a
 * stalled stream resolves a URL fine every time, so sharing the counter means the
 * budget is restored mid-stall and this would re-resolve forever, every 10s, for
 * as long as the user left the app open.
 *
 * Pure: no clock, no Android, no player. The caller supplies nowMs, which is what
 * makes the whole state machine testable.
 */
internal class StallWatchdog(
    private val stallMs: Long = STALL_MS,
    private val maxRetries: Int = MAX_RETRIES
) {
    private companion object {
        /** Longer than a re-buffer on a bad network; shorter than a user giving up. */
        const val STALL_MS = 10_000L
        const val MAX_RETRIES = 3
    }

    private var stalledSinceMs = -1L
    private var retries = 0

    fun onTick(nowMs: Long, buffering: Boolean): StallAction = when {
        // Playing, idle or ended: the clock is meaningless, so forget everything.
        // This is what keeps a working song's earlier stall from costing retries.
        !buffering -> {
            stalledSinceMs = -1L
            retries = 0
            StallAction.None
        }
        stalledSinceMs < 0L -> {
            stalledSinceMs = nowMs
            StallAction.None
        }
        nowMs - stalledSinceMs < stallMs -> StallAction.None
        // Budget spent. Deliberately does NOT reset `retries`, so this stays GiveUp
        // on every later tick instead of oscillating back into Retry forever.
        retries >= maxRetries -> StallAction.GiveUp
        else -> {
            retries++
            // Restart the clock so the next retry gets a full window to succeed in.
            stalledSinceMs = nowMs
            StallAction.Retry
        }
    }
}

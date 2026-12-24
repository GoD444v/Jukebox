package jukebox.music.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

class PlayerManager {

    private var controller: MediaController? = null
    private var pendingItem: MediaItem? = null

    // ponytail: one callback, no Flow/StateFlow until the UI needs more than playing/not
    var onIsPlayingChanged: ((Boolean) -> Unit)? = null
    // Fired when the current song plays to the end, so the ViewModel can
    // advance per the shuffle / loop / sequential mode.
    var onTrackEnded: (() -> Unit)? = null
    // Echo's resolve-on-error input: a stream that dies (expired URL, 403,
    // mid-song) lands here so the ViewModel can re-resolve and resume. The
    // service itself never retries — same as before, it only reports.
    var onPlaybackError: ((PlaybackException) -> Unit)? = null
    // The player's OWN state, which is not the same thing as "we finished asking
    // for a URL". Resolving a URL says nothing about whether audio is coming:
    // the player then buffers, and nothing reported that. So the UI showed the
    // song with a dead 0:00 / 0:00 and no spinner.
    var onPlaybackStateChanged: ((Int) -> Unit)? = null

    // Repeat/shuffle set before the controller connects are remembered here
    // and applied on connect — toggles must survive a cold start.
    private var pendingRepeat: Int? = null
    private var pendingShuffle: Boolean? = null
    private var pendingParams: PlaybackParameters? = null
    private var pendingSkipSilence: Boolean? = null
    private var pendingLoudness: Boolean? = null
    // Seek position for a pending item — survives the async controller connect.
    private var pendingPosition: Long = 0L

    private var connectFuture: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null
    private var connecting = false
    private var released = false

    fun initializePlayer(context: Context) {
        if (controller != null || connecting) return
        connecting = true
        released = false
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        connectFuture = future
        future.addListener({
            connecting = false
            try {
                val ctrl = future.get()
                // Released while connecting: don't leak a second live controller.
                if (released) {
                    ctrl.release()
                    return@addListener
                }
                ctrl.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        onIsPlayingChanged?.invoke(isPlaying)
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        Log.d("JukeboxPlayer", "state=$state playing=${ctrl.isPlaying}")
                        onPlaybackStateChanged?.invoke(state)
                        if (state == Player.STATE_ENDED) onTrackEnded?.invoke()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e("JukeboxPlayer", "error: ${error.errorCodeName} ${error.message} cause=${error.cause}")
                        onPlaybackError?.invoke(error)
                    }
                })
                controller = ctrl
                pendingRepeat?.let { ctrl.repeatMode = it }
                pendingShuffle?.let { ctrl.shuffleModeEnabled = it }
                pendingParams?.let { ctrl.playbackParameters = it }
                pendingSkipSilence?.let { PlaybackService.skipSilenceHandler?.invoke(it) }
                pendingLoudness?.let { PlaybackService.loudnessHandler?.invoke(it) }
                pendingItem?.let { item ->
                    pendingItem = null
                    ctrl.setMediaItem(item)
                    if (pendingPosition > 0) ctrl.seekTo(pendingPosition)
                    ctrl.prepare()
                    ctrl.play()
                }
            } catch (_: Exception) {
                Log.e("JukeboxPlayer", "controller connect failed")
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    /**
     * Builds the MediaItem for one song.
     *
     * [cacheKey] is the load-bearing argument. Media3 derives a MediaItem's DataSpec key
     * from its URI when `setCustomCacheKey` is absent — so without this the player would
     * look the song up in the download cache under the resolved stream URL, while
     * [JukeboxDownloads.enqueue] wrote it under the bare video id. Two different strings,
     * so the download-cache read always missed and a downloaded song needed the network
     * to play. Both sides must key on the same string.
     */
    internal fun buildMediaItem(
        uri: String,
        cacheKey: String,
        title: String? = null,
        artist: String? = null,
        artUrl: String? = null
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title ?: "Unknown title")
            .setArtist(artist)
            .setArtworkUri(artUrl?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setUri(uri)
            .setCustomCacheKey(cacheKey)
            .setMediaMetadata(metadata)
            .build()
    }

    // ponytail: metadata rides on the item so the session notification shows the song, not the app name
    fun playFromUrl(
        url: String,
        videoId: String,
        title: String? = null,
        artist: String? = null,
        artUrl: String? = null,
        positionMs: Long = 0L
    ) {
        val item = buildMediaItem(url, videoId, title, artist, artUrl)
        val ctrl = controller
        if (ctrl == null) {
            pendingItem = item
            pendingPosition = positionMs
            return
        }
        ctrl.setMediaItem(item)
        if (positionMs > 0) ctrl.seekTo(positionMs)
        ctrl.prepare()
        ctrl.play()
    }

    fun resumeAudio() {
        controller?.play()
    }

    fun pauseAudio() {
        // Explicit user pause cancels any remembered Bluetooth auto-resume.
        PlaybackService.resumeAfterBluetooth = false
        controller?.pause()
    }

    fun positionMs(): Long = controller?.currentPosition ?: 0L

    // The song the service is holding, or null when the session has nothing loaded.
    // Used to tell "still playing" apart from "the service was killed since".
    fun currentMediaItem(): MediaItem? = controller?.currentMediaItem

    fun durationMs(): Long = controller?.duration?.takeIf { it > 0 } ?: 0L

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
    }

    fun setRepeatMode(@Player.RepeatMode mode: Int) {
        pendingRepeat = mode
        controller?.repeatMode = mode
    }

    fun setShuffleModeEnabled(enabled: Boolean) {
        pendingShuffle = enabled
        controller?.shuffleModeEnabled = enabled
    }

    /**
     * Applies DSP switches and speed/pitch. Speed and pitch ride on Media3's
     * PlaybackParameters; skip-silence and loudness normalisation are owned by
     * the service and reached through its runtime handlers.
     */
    fun applyAudioSettings(
        skipSilence: Boolean,
        loudness: Boolean,
        speedPct: Int,
        pitchSemitones: Int
    ) {
        val speed = (speedPct.coerceIn(50, 200)) / 100f
        val pitch = Math.pow(2.0, pitchSemitones.coerceIn(-12, 12) / 12.0).toFloat()
        val params = PlaybackParameters(speed, pitch)
        pendingParams = params
        pendingSkipSilence = skipSilence
        pendingLoudness = loudness
        controller?.playbackParameters = params
        PlaybackService.skipSilenceHandler?.invoke(skipSilence)
        PlaybackService.loudnessHandler?.invoke(loudness)
    }

    /**
     * Volume for the crossfade ramp. A missing controller reports full volume so
     * the ramp logic can never mistake "not connected yet" for "muted".
     */
    fun volume(): Float = controller?.volume ?: 1f

    fun setVolume(volume: Float) {
        controller?.volume = volume
    }

    /**
     * Drops the current item so nothing resumes after the queue empties.
     *
     * `pauseAudio()` alone leaves the MediaItem in the session, and PlayerViewModel's
     * togglePlay() treats a non-null currentMediaItem() as resumable — so emptying the
     * queue and pressing Play would resume a song the user had just deleted.
     */
    fun stopPlayback() {
        PlaybackService.resumeAfterBluetooth = false
        controller?.stop()
        controller?.clearMediaItems()
        pendingItem = null
    }

    fun releasePlayer() {
        released = true
        connecting = false
        connectFuture?.cancel(true)
        connectFuture = null
        controller?.release()
        controller = null
        pendingItem = null
    }

    /** Custom cache key of the loaded item (== videoId), or null when idle. */
    fun currentCacheKey(): String? =
        controller?.currentMediaItem?.localConfiguration?.customCacheKey

    fun playbackState(): Int = controller?.playbackState ?: androidx.media3.common.Player.STATE_IDLE

    /**
     * Stats-for-nerds label for the track actually playing ("FLAC • 24-bit /
     * 48 kHz • 1.41 Mbps"), read from the controller's current audio track
     * format. Empty when nothing is loaded or no format is known yet.
     */
    fun currentAudioFormatLabel(): String {
        val ctrl = controller ?: return ""
        for (trackGroup in ctrl.currentTracks.groups) {
            val group = trackGroup.mediaTrackGroup
            if (group.type != androidx.media3.common.C.TRACK_TYPE_AUDIO || group.length == 0) continue
            val f = group.getFormat(0)
            val codecToken = f.codecs?.substringBefore(",")?.trim()?.lowercase().orEmpty()
            val codec = when {
                codecToken.contains("flac") -> "FLAC"
                codecToken.contains("opus") -> "Opus"
                codecToken.contains("mp4a") || codecToken.contains("aac") -> "AAC"
                codecToken.contains("vorbis") -> "Vorbis"
                codecToken.contains("alac") -> "ALAC"
                codecToken.contains("mp3") -> "MP3"
                f.sampleMimeType?.contains("flac") == true -> "FLAC"
                f.sampleMimeType?.contains("opus") == true -> "Opus"
                f.sampleMimeType?.contains("aac") == true -> "AAC"
                f.sampleMimeType?.contains("vorbis") == true -> "Vorbis"
                f.sampleMimeType?.contains("mp4a") == true -> "AAC"
                f.sampleMimeType?.contains("mpeg") == true -> "MP3"
                codecToken.isNotBlank() -> codecToken.uppercase()
                else -> f.sampleMimeType?.substringAfterLast("/")?.uppercase().orEmpty()
            }
            if (codec.isBlank()) return ""
            val bitDepth = when (f.pcmEncoding) {
                2 -> "16-bit"
                5 -> "24-bit"
                3 -> "32-bit"
                4 -> "Float"
                else -> ""
            }
            val rate = if (f.sampleRate > 0) {
                val khz = f.sampleRate / 1000.0
                val text = if (khz == khz.toLong().toDouble()) khz.toLong().toString() else "%.1f".format(khz)
                "$text kHz"
            } else ""
            val bitrate = when {
                f.bitrate <= 0 -> ""
                f.bitrate >= 1_000_000 -> "%.2f Mbps".format(f.bitrate / 1_000_000.0)
                else -> "${f.bitrate / 1000} kbps"
            }
            // Best-effort Atmos tag: multichannel renditions are the spatial
            // ones the extractor exposes; tagged only when the toggle is on.
            val atmosTag = if (jukebox.music.data.AppSettings.dolbyAtmos.value && f.channelCount > 2) {
                " • Atmos"
            } else {
                ""
            }
            val head = (if (bitDepth.isNotBlank() && rate.isNotBlank()) "$codec • $bitDepth / $rate"
            else listOf(codec, rate).filter { it.isNotBlank() }.joinToString(" • ")) + atmosTag
            return listOf(head, bitrate).filter { it.isNotBlank() }.joinToString(" • ")
        }
        return ""
    }

    /** Clears the service's remembered Bluetooth-resume flag (explicit user pause/stop). */
    fun clearBluetoothResume() {
        PlaybackService.resumeAfterBluetooth = false
    }
}

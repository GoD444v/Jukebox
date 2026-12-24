package jukebox.music.data

import android.content.Context
import android.net.ConnectivityManager
import com.metrolist.innertubex.extraction.AudioQuality

/**
 * Turns the two quality preferences into the one choice the extractor wants.
 *
 * Data saver outranks the per-network ceilings: it is the "I am on a hotspot /
 * roaming" switch, and a setting that only applied when you had not also picked
 * High would be a weak guarantee.
 */
object StreamQuality {

    /** True on mobile data, and also when the active network cannot be classified. */
    fun isMetered(context: Context): Boolean {
        val cm = context.applicationContext
            .getSystemService(ConnectivityManager::class.java) ?: return true
        return cm.isActiveNetworkMetered
    }

    fun forStreaming(context: Context): AudioQuality {
        if (AppSettings.dataSaver.value) return AudioQuality.LOW
        // YouTube Premium audio: a signed-in Premium account serves 256 kbps
        // AAC renditions, but only when the extractor is asked for HIGH —
        // on a free account HIGH just gets the best free rendition, so the
        // preference is safe to honour unconditionally (best effort).
        if (AppSettings.ytPremiumAudio.value) return AudioQuality.HIGH
        val option =
            if (isMetered(context)) AppSettings.audioQualityCellular.value
            else AppSettings.audioQualityWifi.value
        return map(option)
    }

    fun forDownload(): AudioQuality = map(AppSettings.downloadQuality.value)

    private fun map(option: AudioQualityOption): AudioQuality = when (option) {
        AudioQualityOption.AUTO -> AudioQuality.AUTO
        AudioQualityOption.HIGH -> AudioQuality.HIGH
        // Lossless is a catalogue preference, not an extractor rendition: it
        // asks for the highest rendition and lets the source order (lossless
        // catalogues first when the engine allows) do the rest.
        AudioQualityOption.LOSSLESS -> AudioQuality.HIGH
        AudioQualityOption.LOW -> AudioQuality.LOW
    }

    // The resolved URL embeds the chosen stream, so a quality change must drop the
    // memoised URLs or the player keeps using the old rendition for hours.
    fun setWifi(option: AudioQualityOption) {
        AppSettings.audioQualityWifi.set(option)
        SearchRepository.invalidateAllStreams()
    }

    fun setCellular(option: AudioQualityOption) {
        AppSettings.audioQualityCellular.set(option)
        SearchRepository.invalidateAllStreams()
    }

    fun setDownload(option: AudioQualityOption) {
        AppSettings.downloadQuality.set(option)
        SearchRepository.invalidateAllStreams()
    }

    fun setDataSaver(enabled: Boolean) {
        AppSettings.dataSaver.set(enabled)
        SearchRepository.invalidateAllStreams()
    }
}

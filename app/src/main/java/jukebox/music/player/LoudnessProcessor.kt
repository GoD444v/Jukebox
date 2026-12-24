package jukebox.music.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Lightweight loudness normalisation inside the Media3 audio pipeline.
 *
 * Tracks from different catalogues are mastered far apart; this estimates a
 * block's RMS and steers a smoothed gain toward a fixed target, with a peak
 * guard so boosted quiet tracks cannot clip. It is intentionally cheap and
 * stateless across seeks (the gain smooths back in over a few buffers).
 */
class LoudnessProcessor : BaseAudioProcessor() {
    @Volatile
    var enabled: Boolean = false

    private var sampleRate = 0
    private var channelCount = 0
    private var pcmEncoding = C.ENCODING_PCM_16BIT
    private var passthrough = false
    private var smoothedGain = 1f

    private companion object {
        const val TARGET_RMS = 0.12f
        const val MAX_BOOST = 3.0f
        const val MIN_GAIN = 0.5f
        const val PEAK_CEILING = 0.98f
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        pcmEncoding = inputAudioFormat.encoding
        passthrough = sampleRate <= 0 || channelCount <= 0 ||
            (pcmEncoding != C.ENCODING_PCM_16BIT && pcmEncoding != C.ENCODING_PCM_FLOAT)
        smoothedGain = 1f
        return inputAudioFormat
    }

    override fun isActive(): Boolean = sampleRate > 0 && !passthrough

    override fun onFlush() {
        smoothedGain = 1f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        val out = replaceOutputBuffer(size)
        out.order(ByteOrder.nativeOrder())
        if (out !== inputBuffer) out.put(inputBuffer)
        out.flip()
        if (!enabled || passthrough || size <= 0) return

        val bytesPerSample = if (pcmEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameBytes = bytesPerSample * channelCount
        val frames = size / frameBytes
        if (frames <= 0) return

        var sumSq = 0.0
        var peak = 0f
        var count = 0
        for (i in 0 until frames) {
            for (ch in 0 until channelCount) {
                val off = i * frameBytes + ch * bytesPerSample
                val s = if (pcmEncoding == C.ENCODING_PCM_FLOAT) out.getFloat(off)
                else out.getShort(off) / 32768f
                sumSq += s * s
                val a = if (s < 0f) -s else s
                if (a > peak) peak = a
                count++
            }
        }
        val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
        var desired = if (rms < 0.0005f) 1f else (TARGET_RMS / rms).coerceIn(MIN_GAIN, MAX_BOOST)
        if (peak > 0.0001f) {
            val maxForPeak = PEAK_CEILING / peak
            if (desired > maxForPeak) desired = maxForPeak.coerceAtLeast(0.25f)
        }
        smoothedGain += (desired - smoothedGain) * 0.25f
        val gain = smoothedGain
        for (i in 0 until frames) {
            for (ch in 0 until channelCount) {
                val off = i * frameBytes + ch * bytesPerSample
                if (pcmEncoding == C.ENCODING_PCM_FLOAT) {
                    val s = out.getFloat(off) * gain
                    out.putFloat(off, s.coerceIn(-1f, 1f))
                } else {
                    val s = (out.getShort(off) / 32768f) * gain
                    val scaled = (s * 32767f).toInt().coerceIn(-32768, 32767)
                    out.putShort(off, scaled.toShort())
                }
            }
        }
    }
}

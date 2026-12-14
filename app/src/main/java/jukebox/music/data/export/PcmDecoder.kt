package jukebox.music.data.export

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer

/**
 * Decodes an audio file to raw PCM for the MP3 encoder.
 *
 * The exported source is the Media3 download cache blob (AAC in m4a, sometimes
 * Opus in WebM), which is not playable by a file reader on its own. MediaExtractor
 * and MediaCodec do know it, and every Android device has those, so the
 * pipeline is decode-to-PCM -> LAME. No ffmpeg and no native build step.
 *
 * Samples arrive as ints in LAME's 32-bit range: 16-bit PCM is shifted into the
 * top half (`short.toInt() shl 16`), float PCM is scaled to Int.MAX_VALUE.
 * LAME's own Java wrapper left-justifies exactly the same way; passing the bare
 * short values produces a file that plays at roughly -90 dB.
 */
internal object PcmDecoder {

    private const val TIMEOUT_US = 10_000L
    private const val CHUNK_FRAMES = 4096

    /**
     * [onFormat] is called once, before the first PCM chunk, with the decoder's
     * real channel count and sample rate. [onPcm] receives non-interleaved
     * left/right arrays and the number of frames in them.
     */
    fun decode(
        file: File,
        onFormat: (channels: Int, sampleRate: Int) -> Unit,
        onPcm: (left: IntArray, right: IntArray, samples: Int) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index)
                    .getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: error("The download has no audio track")
            extractor.selectTrack(track)

            val inputFormat = extractor.getTrackFormat(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: error("The download has no MIME type")

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var pcmFloat = false
            var announced = false

            fun announce() {
                if (announced) return
                require(channels == 1 || channels == 2) {
                    "Cannot encode $channels channels"
                }
                onFormat(channels, sampleRate)
                announced = true
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)
                            ?: error("Decoder gave no input buffer")
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(
                                index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val output = codec.outputFormat
                        if (output.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (output.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (output.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmFloat = output.getInteger(MediaFormat.KEY_PCM_ENCODING) ==
                                AudioFormat.ENCODING_PCM_FLOAT
                        }
                        announce()
                    }

                    else -> if (index >= 0) {
                        announce()
                        if (info.size > 0) {
                            val buffer = codec.getOutputBuffer(index)
                                ?: error("Decoder gave no output buffer")
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            emit(buffer, channels, pcmFloat, onPcm)
                        }
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            check(announced) { "The decoder produced no audio" }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun emit(
        buffer: ByteBuffer,
        channels: Int,
        float: Boolean,
        onPcm: (IntArray, IntArray, Int) -> Unit
    ) {
        val bytesPerSample = if (float) 4 else 2
        val frames = buffer.remaining() / bytesPerSample / channels
        var done = 0
        while (done < frames) {
            val count = minOf(CHUNK_FRAMES, frames - done)
            val left = IntArray(count)
            val right = IntArray(count)
            if (channels == 1) {
                for (i in 0 until count) {
                    val value = sample(buffer, float)
                    left[i] = value
                    right[i] = value
                }
            } else {
                for (i in 0 until count) {
                    left[i] = sample(buffer, float)
                    right[i] = sample(buffer, float)
                }
            }
            onPcm(left, right, count)
            done += count
        }
    }

    private fun sample(buffer: ByteBuffer, float: Boolean): Int =
        if (float) {
            (buffer.float.coerceIn(-1f, 1f) * Int.MAX_VALUE.toFloat()).toInt()
        } else {
            // Left-justified, as LAME's int API expects.
            buffer.short.toInt() shl 16
        }
}

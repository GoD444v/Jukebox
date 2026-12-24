package jukebox.music.data.export

import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * MP3 encoder built on jump3r, the pure-Java port of LAME.
 *
 * Android's MediaCodec ships MP3 *decoders* only, so exporting an actual .mp3
 * needs an encoder compiled into the app. jump3r has no Android entry point:
 * its `LameEncoder` helper is written against `javax.sound.sampled`, which
 * Android does not have. This class therefore wires LAME's modules the same way
 * that helper does — the module graph is LAME's, not ours — and exposes the two
 * calls an export needs: [encode] and [finish].
 *
 * Input is interleaved split into left/right, in LAME's 32-bit sample range:
 * 16-bit PCM is left-justified (`short shl 16`), exactly how LAME's own wrapper
 * scales it. Feedback at 0 dBFS would clip, which is the caller's problem.
 */
internal class Mp3Encoder(
    channels: Int,
    sampleRate: Int,
    bitrateKbps: Int = DEFAULT_BITRATE_KBPS
) : AutoCloseable {

    private val lame = Lame()
    private val bs = BitStream()
    private val presets = Presets()
    private val quantizePvt = QuantizePVT()
    private val quantize = Quantize()
    private val vbrTag = VBRTag()
    private val version = Version()
    private val id3 = ID3Tag()
    private val reservoir = Reservoir()
    private val takehiro = Takehiro()
    private val mpg = MPGLib()
    private val intf = Interface()
    private val common = Common()
    private val flags: LameGlobalFlags
    private var pcm = ByteArray(0)
    private var closed = false

    init {
        require(channels == 1 || channels == 2) { "Only mono and stereo can be encoded" }
        require(sampleRate in SUPPORTED_RATES) { "LAME cannot encode $sampleRate Hz" }

        val gain = GainAnalysis()
        // Module graph, copied from jump3r's own LameEncoder.nInitParams. Order
        // matters: each module reads the ones already handed to it.
        lame.setModules(gain, bs, presets, quantizePvt, quantize, vbrTag, version, id3, mpg)
        bs.setModules(gain, mpg, version, vbrTag)
        id3.setModules(bs, version)
        presets.setModules(lame)
        quantize.setModules(bs, reservoir, quantizePvt, takehiro)
        quantizePvt.setModules(takehiro, reservoir, lame.enc.psy)
        reservoir.setModules(bs)
        takehiro.setModules(quantizePvt)
        vbrTag.setModules(lame, bs, version)
        mpg.setModules(intf, common)
        intf.setModules(vbrTag, common)

        flags = lame.lame_init()
        flags.num_channels = channels
        flags.in_samplerate = sampleRate
        flags.mode = if (channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        flags.brate = bitrateKbps
        flags.quality = 2
        // Tags are written by writeId3v23 below, not by the encoder, so the
        // frame stream can start with our ID3v2.3 header.
        flags.write_id3tag_automatic = false
        check(lame.lame_init_params(flags) >= 0) { "LAME rejected the encoder parameters" }
    }

    /** Encodes [samples] frames and returns the MP3 bytes produced so far. */
    fun encode(left: IntArray, right: IntArray, samples: Int): ByteArray {
        check(!closed) { "Encoder already closed" }
        val needed = samples * 5 / 4 + 7200
        if (pcm.size < needed) pcm = ByteArray(needed)
        val written = lame.lame_encode_buffer_int(flags, left, right, samples, pcm, 0, pcm.size)
        check(written >= 0) { "LAME encode failed ($written)" }
        return pcm.copyOf(written)
    }

    /** Flushes the encoder's delay line; call once after the last [encode]. */
    fun finish(): ByteArray {
        check(!closed) { "Encoder already closed" }
        if (pcm.isEmpty()) pcm = ByteArray(7200)
        val written = lame.lame_encode_flush(flags, pcm, 0, pcm.size)
        check(written >= 0) { "LAME flush failed ($written)" }
        return pcm.copyOf(written)
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { lame.lame_close(flags) }
    }

    companion object {
        /** LAME's own sweet spot for transparent-enough music at a fixed size. */
        const val DEFAULT_BITRATE_KBPS = 192

        private val SUPPORTED_RATES = setOf(
            8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000
        )

        /**
         * Writes an ID3v2.3 tag with title, artist and optional cover art, before
         * the frames.
         *
         * v2.3 and UTF-16 are the combination old car head units actually
         * understand; v2.4 is still patchy outside modern software. Text frames
         * are TIT2 (title) and TPE1 (artist); the cover is an APIC frame with
         * picture type 3 ("front cover"), which is the one every player draws.
         */
        fun writeId3v23(
            out: OutputStream,
            title: String,
            artist: String,
            cover: CoverArt.Image? = null,
            lyrics: String = "",
            album: String = ""
        ) {
            val body = ByteArrayOutputStream()
            textFrame(body, "TIT2", title)
            textFrame(body, "TPE1", artist)
            textFrame(body, "TALB", album)
            cover?.let { apicFrame(body, it) }
            if (lyrics.isNotBlank()) usltFrame(body, lyrics)
            if (body.size() == 0) return

            val frames = body.toByteArray()
            val header = ByteArray(10)
            header[0] = 'I'.code.toByte()
            header[1] = 'D'.code.toByte()
            header[2] = '3'.code.toByte()
            header[3] = 3
            header[4] = 0
            header[5] = 0
            var size = frames.size
            for (i in 9 downTo 6) {
                header[i] = (size and 0x7F).toByte()
                size = size shr 7
            }
            out.write(header)
            out.write(frames)
        }

        private fun textFrame(out: ByteArrayOutputStream, id: String, value: String) {
            if (value.isBlank()) return
            // Kotlin's UTF_16 emits a BOM and big-endian code units, which is
            // exactly encoding byte 1 of ID3v2.3.
            val text = value.toByteArray(Charsets.UTF_16)
            val frameSize = text.size + 1
            out.write(id.toByteArray(Charsets.ISO_8859_1))
            out.write((frameSize shr 24) and 0xFF)
            out.write((frameSize shr 16) and 0xFF)
            out.write((frameSize shr 8) and 0xFF)
            out.write(frameSize and 0xFF)
            out.write(0) // flags
            out.write(0)
            out.write(1) // UTF-16 with BOM
            out.write(text)
        }

        /**
         * APIC frame: encoding, MIME, picture type, description, bytes.
         *
         * ISO-8859-1 (encoding 0) rather than UTF-16: the only text in the frame
         * is the ASCII MIME type and an empty description, and every ID3 reader
         * accepts it regardless of how well it handles UTF-16.
         */
        private fun apicFrame(out: ByteArrayOutputStream, cover: CoverArt.Image) {
            val mime = (if (cover.png) "image/png" else "image/jpeg")
                .toByteArray(Charsets.ISO_8859_1)
            // encoding(1) + mime+0 + picture type(1) + description+0 + bytes
            val frameSize = 1 + mime.size + 1 + 1 + 1 + cover.bytes.size
            out.write("APIC".toByteArray(Charsets.ISO_8859_1))
            out.write((frameSize shr 24) and 0xFF)
            out.write((frameSize shr 16) and 0xFF)
            out.write((frameSize shr 8) and 0xFF)
            out.write(frameSize and 0xFF)
            out.write(0) // flags
            out.write(0)
            out.write(0) // ISO-8859-1
            out.write(mime)
            out.write(0) // MIME terminator
            out.write(3) // front cover
            out.write(0) // empty description
            out.write(cover.bytes)
        }

        /**
         * USLT (unsynchronised lyrics): encoding 1 (UTF-16 with BOM, the same
         * convention as [textFrame]), language "eng", an empty description,
         * then the lyric text (LRC-timestamped when the source was synced, so
         * players that parse LRC show it timed; plain otherwise).
         */
        private fun usltFrame(out: ByteArrayOutputStream, lyrics: String) {
            val text = lyrics.toByteArray(Charsets.UTF_16) // BOM + BE units
            // encoding(1) + "eng"(3) + empty description: BOM(2) + terminator(2)
            val frameSize = 1 + 3 + 2 + 2 + text.size
            out.write("USLT".toByteArray(Charsets.ISO_8859_1))
            out.write((frameSize shr 24) and 0xFF)
            out.write((frameSize shr 16) and 0xFF)
            out.write((frameSize shr 8) and 0xFF)
            out.write(frameSize and 0xFF)
            out.write(0)
            out.write(0)
            out.write(1) // UTF-16 with BOM
            out.write("eng".toByteArray(Charsets.ISO_8859_1))
            out.write(0xFE)
            out.write(0xFF) // BOM-only empty description...
            out.write(0)
            out.write(0) // ...then its terminator
            out.write(text)
        }
    }
}

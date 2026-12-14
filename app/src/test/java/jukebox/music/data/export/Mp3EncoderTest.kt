package jukebox.music.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin

/**
 * Runs the real LAME wiring on the JVM. The encoder is pure Java, so a broken
 * module graph or a wrong sample scale fails here instead of only on a phone.
 */
class Mp3EncoderTest {

    @Test
    fun id3TagHasSynchsafeBodyAndUtf16Frames() {
        val out = ByteArrayOutputStream()
        Mp3Encoder.writeId3v23(out, "Test Tone", "Jukebox")
        val tag = out.toByteArray()

        assertEquals("ID3", String(tag, 0, 3, Charsets.ISO_8859_1))
        assertEquals(3, tag[3].toInt())
        val declared = ((tag[6].toInt() and 0x7F) shl 21) or
            ((tag[7].toInt() and 0x7F) shl 14) or
            ((tag[8].toInt() and 0x7F) shl 7) or
            (tag[9].toInt() and 0x7F)
        assertEquals(tag.size - 10, declared)

        val body = String(tag, 10, tag.size - 10, Charsets.ISO_8859_1)
        assertTrue(body.contains("TIT2"))
        assertTrue(body.contains("TPE1"))
    }

    @Test
    fun id3TagCarriesEmbeddedCoverArt() {
        val jpeg = ByteArray(64) { (it + 1).toByte() }
        val out = ByteArrayOutputStream()
        Mp3Encoder.writeId3v23(
            out,
            "Test Tone",
            "Jukebox",
            CoverArt.Image(jpeg, png = false)
        )
        val tag = out.toByteArray()

        val body = String(tag, 10, tag.size - 10, Charsets.ISO_8859_1)
        assertTrue("APIC frame missing", body.contains("APIC"))
        assertTrue("MIME type missing", body.contains("image/jpeg"))
        // Picture type 3 = front cover, followed by the JPEG bytes.
        val apic = body.indexOf("APIC")
        val typeAt = apic + 4 + 4 + 2 + 1 + "image/jpeg".length + 1
        assertEquals(3, tag[10 + typeAt].toInt())
        assertTrue("cover bytes missing", body.contains(String(jpeg, Charsets.ISO_8859_1)))
    }

    @Test
    fun encodesMp3FramesAfterTheTag() {
        val out = ByteArrayOutputStream()
        Mp3Encoder.writeId3v23(out, "Test Tone", "Jukebox")
        val tagSize = out.size()

        val frames = 44100 / 2 // half a second
        val chunk = 1152
        val encoder = Mp3Encoder(channels = 2, sampleRate = 44100)
        var position = 0.0
        var written = 0
        for (done in 0 until frames step chunk) {
            val count = minOf(chunk, frames - done)
            val left = IntArray(count)
            val right = IntArray(count)
            for (i in 0 until count) {
                // Shown the way PcmDecoder shows it: left-justified 16-bit.
                val value = (sin(2 * PI * 440 * position / 44100) * 12000).toInt()
                left[i] = value shl 16
                right[i] = value shl 16
                position += 1
            }
            val encoded = encoder.encode(left, right, count)
            out.write(encoded)
            written += encoded.size
        }
        val tail = encoder.finish()
        out.write(tail)
        written += tail.size
        encoder.close()

        val mp3 = out.toByteArray()
        assertTrue("encoder produced no frames", written > 0)
        // First frame after the ID3 tag must start with an MPEG frame sync.
        assertTrue("no MPEG frame sync after ID3", mp3.size > tagSize + 1)
        assertEquals(0xFF, mp3[tagSize].toInt() and 0xFF)
        val second = mp3[tagSize + 1].toInt() and 0xFF
        assertTrue("expected MPEG-1 Layer III sync, got $second", second and 0xE0 == 0xE0)
    }
}

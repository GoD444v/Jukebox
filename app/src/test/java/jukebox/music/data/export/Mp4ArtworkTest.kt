package jukebox.music.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Pins the m4a artwork patch.
 *
 * The dangerous half is not the cover art: it is that adding bytes to `moov`
 * moves `mdat`, so every `stco` chunk offset must move with it. Getting that
 * wrong produces a file that opens fine, shows the right cover, and plays from
 * the wrong byte — silence or noise. A JVM test can prove both directions
 * because the patch is pure byte arithmetic.
 */
class Mp4ArtworkTest {

    private val jpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10
    )

    private fun atom(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(int(payload.size + 8))
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(payload)
        return out.toByteArray()
    }

    private fun int(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte()
    )

    private fun stco(offset: Int): ByteArray {
        val payload = ByteArrayOutputStream()
        payload.write(ByteArray(4)) // version + flags
        payload.write(int(1)) // one entry
        payload.write(int(offset))
        return atom("stco", payload.toByteArray())
    }

    /** ftyp + moov(trak...stco) + mdat, with `stco` pointing at mdat's payload. */
    private fun mp4(moovFirst: Boolean, stcoOffset: (Int) -> Int): ByteArray {
        val ftyp = atom("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + ByteArray(8))
        val mdat = atom("mdat", ByteArray(64) { it.toByte() })

        fun moovAt(mdatPayloadOffset: Int): ByteArray {
            val stbl = atom("stbl", stco(stcoOffset(mdatPayloadOffset)))
            val minf = atom("minf", stbl)
            val mdia = atom("mdia", minf)
            val trak = atom("trak", mdia)
            return atom("moov", trak)
        }

        // The offset does not change the size, so one pass yields the layout.
        val sizeProbe = moovAt(0).size
        val mdatPayloadIfMoovFirst = ftyp.size + sizeProbe + 8
        val moov = if (moovFirst) {
            moovAt(stcoOffset(mdatPayloadIfMoovFirst))
        } else {
            // moov after mdat: payload starts right after ftyp + mdat header.
            moovAt(stcoOffset(ftyp.size + 8))
        }
        return if (moovFirst) ftyp + moov + mdat else ftyp + mdat + moov
    }

    private fun topBoxes(data: ByteArray): List<Triple<String, Int, Int>> {
        val out = ArrayList<Triple<String, Int, Int>>()
        var p = 0
        while (p + 8 <= data.size) {
            val size = ((data[p].toInt() and 0xFF) shl 24) or
                ((data[p + 1].toInt() and 0xFF) shl 16) or
                ((data[p + 2].toInt() and 0xFF) shl 8) or
                (data[p + 3].toInt() and 0xFF)
            if (size < 8 || p + size > data.size) break
            out += Triple(String(data, p + 4, 4, Charsets.ISO_8859_1), p, size)
            p += size
        }
        return out
    }

    /** Finds `needle` as an ISO box type and returns its payload bounds. */
    private fun findBox(data: ByteArray, needle: String, from: Int, to: Int): IntRange? {
        var p = from
        while (p + 8 <= to) {
            val size = ((data[p].toInt() and 0xFF) shl 24) or
                ((data[p + 1].toInt() and 0xFF) shl 16) or
                ((data[p + 2].toInt() and 0xFF) shl 8) or
                (data[p + 3].toInt() and 0xFF)
            if (size < 8 || p + size > to) return null
            val type = String(data, p + 4, 4, Charsets.ISO_8859_1)
            if (type == needle) return (p + 8) until (p + size)
            if (type in CONTAINERS) {
                val childStart = if (type == "meta") p + 12 else p + 8
                findBox(data, needle, childStart, p + size)?.let { return it }
            }
            p += size
        }
        return null
    }

    private val CONTAINERS = setOf("moov", "trak", "mdia", "minf", "stbl", "udta", "meta", "ilst")

    private fun readInt(data: ByteArray, at: Int): Int =
        ((data[at].toInt() and 0xFF) shl 24) or
            ((data[at + 1].toInt() and 0xFF) shl 16) or
            ((data[at + 2].toInt() and 0xFF) shl 8) or
            (data[at + 3].toInt() and 0xFF)

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (start in 0..haystack.size - needle.size) {
            for (i in needle.indices) {
                if (haystack[start + i] != needle[i]) continue@outer
            }
            return start
        }
        return -1
    }

    @Test
    fun `cover art is embedded and chunk offsets follow moov growth`() {
        var original = 0
        val source = mp4(moovFirst = true) { original = it; it }
        val patched = Mp4Artwork.patch(source, CoverArt.Image(jpeg, png = false), "Title", "Artist")
        assertNotNull("patch should succeed on a well-formed mp4", patched)
        patched!!

        // ftyp, then the enlarged moov, then mdat.
        val moov = topBoxes(patched).first { it.first == "moov" }
        val mdat = topBoxes(patched).first { it.first == "mdat" }
        val newMdatPayload = mdat.second + 8
        assertTrue("moov must have grown", patched.size > source.size)

        // stco entry moved by exactly the number of bytes moov grew.
        val moovPayload = (moov.second + 8) until (moov.second + moov.third)
        val stco = findBox(patched, "stco", moovPayload.first, moovPayload.last + 1)
        assertNotNull(stco)
        val stored = readInt(patched, stco!!.first + 8)
        assertEquals(newMdatPayload, stored)
        assertTrue("offset must grow with moov", stored > original)

        // The ilst carries both the tags and the front-cover image.
        val udta = findBox(patched, "udta", moovPayload.first, moovPayload.last + 1)
        assertNotNull("udta must be appended to moov", udta)
        assertTrue("cover bytes must be inside the new udta", indexOf(patched, jpeg) >= 0)
    }

    @Test
    fun `moov after mdat keeps offsets untouched`() {
        var original = 0
        val source = mp4(moovFirst = false) { original = it; it }
        val patched = Mp4Artwork.patch(source, CoverArt.Image(jpeg, png = true), "Title", "Artist")
        assertNotNull(patched)
        patched!!

        val moov = topBoxes(patched).first { it.first == "moov" }
        val moovPayload = (moov.second + 8) until (moov.second + moov.third)
        val stco = findBox(patched, "stco", moovPayload.first, moovPayload.last + 1)
        assertNotNull(stco)
        assertEquals(original, readInt(patched, stco!!.first + 8))
    }

    @Test
    fun `a file without moov is refused rather than half-patched`() {
        val ftyp = atom("ftyp", "M4A ".toByteArray(Charsets.ISO_8859_1) + ByteArray(8))
        assertNull(Mp4Artwork.patch(ftyp, CoverArt.Image(jpeg, png = false), "T", "A"))
    }
}

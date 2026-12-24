package jukebox.music.data.export

import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Adds iTunes-style metadata (cover art, title, artist) to a finished `.m4a`.
 *
 * Media3's [androidx.media3.transformer.InAppMp4Muxer] writes `mdta` keys, which
 * VLC and Apple's apps read but most Android galleries and car units do not. Cover
 * art has no `mdta` form at all: it lives in `moov/udta/meta/ilst/covr`, the table
 * iTunes and Android's own MediaScanner look for. So the export is muxed first and
 * this patch is applied to the result.
 *
 * Two details make that safe:
 *  - `moov` is rebuilt with a new `udta` (any old one is dropped), and if it sits
 *    before `mdat` every `stco`/`co64` chunk offset is shifted by the exact number
 *    of bytes the box grew. Without that shift the file plays silence from the
 *    wrong offset — the classic "corrupted after tagging" m4a.
 *  - If anything at all is unexpected (no moov, a 64-bit box too large, an offset
 *    past the file) [patch] returns null and the export keeps its untagged bytes.
 *    Losing art is recoverable; truncating a song is not.
 *
 * Pure byte manipulation with no Android imports, so [Mp4ArtworkTest] pins the
 * box walk and the offset shift on the JVM.
 */
internal object Mp4Artwork {

    fun embed(
        file: File,
        cover: CoverArt.Image,
        title: String,
        artist: String,
        lyrics: String = "",
        album: String = ""
    ): Boolean =
        runCatching {
            val patched = patch(file.readBytes(), cover, title, artist, lyrics, album) ?: return false
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(patched)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)

    fun patch(
        source: ByteArray,
        cover: CoverArt.Image,
        title: String,
        artist: String,
        lyrics: String = "",
        album: String = ""
    ): ByteArray? {
        val top = boxes(source, 0, source.size)
        val moov = top.firstOrNull { it.type == "moov" } ?: return null
        val mdat = top.firstOrNull { it.type == "mdat" }
        if (moov.end > source.size) return null
        // Fragmented MP4 addresses media through moof/sidx offsets that are
        // relative to their own position. Moving them would desynchronise the
        // file, and no exporter we ship produces one, so leave it untouched.
        if (top.any { it.type == "moof" }) return null

        val children = boxes(source, moov.payloadStart, moov.end)
        if (children.any { it.type == "mvex" }) return null
        val payload = ByteArrayOutputStream(moov.payloadStart + 8)
        children.filter { it.type != "udta" }.forEach {
            payload.write(source, it.start, it.length)
        }
        payload.write(udta(cover, title, artist, lyrics, album))
        val content = payload.toByteArray()

        val newMoovSize = 8L + content.size
        if (newMoovSize > Int.MAX_VALUE) return null

        // Chunk offsets are absolute file offsets. Inserting bytes into moov moves
        // every byte after it, so when mdat follows moov those offsets must move by
        // the same amount or the decoder reads from the wrong place.
        if (mdat != null && mdat.start >= moov.end) {
            val delta = newMoovSize - moov.size
            if (delta != 0L) shiftChunkOffsets(content, delta)
        }

        val out = ByteArray(source.size - moov.size + newMoovSize.toInt())
        System.arraycopy(source, 0, out, 0, moov.start)
        writeBoxHeader(out, moov.start, newMoovSize, "moov")
        System.arraycopy(content, 0, out, moov.start + 8, content.size)
        System.arraycopy(
            source, moov.end,
            out, moov.start + 8 + content.size,
            source.size - moov.end
        )
        return out
    }

    private class Box(val type: String, val start: Int, val size: Int, val header: Int) {
        val payloadStart: Int get() = start + header
        val end: Int get() = start + size
        val length: Int get() = size
    }

    /** Iterates [from, to) as ISO base-media boxes, stopping at the first malformed one. */
    private fun boxes(data: ByteArray, from: Int, to: Int): List<Box> {
        val result = ArrayList<Box>()
        var pos = from
        while (pos + 8 <= to) {
            val size32 = readInt(data, pos).toLong() and 0xFFFFFFFFL
            // Type bytes are ASCII in every box this touches.
            val type = String(data, pos + 4, 4, Charsets.ISO_8859_1)
            var size = size32
            var header = 8
            if (size32 == 1L) {
                if (pos + 16 > to) break
                size = readLong(data, pos + 8)
                header = 16
            } else if (size32 == 0L) {
                size = (to - pos).toLong()
            }
            if (size < header || size > Int.MAX_VALUE || pos + size > to) break
            result += Box(type, pos, size.toInt(), header)
            pos += size.toInt()
        }
        return result
    }

    private fun shiftChunkOffsets(payload: ByteArray, delta: Long) {
        walk(payload, 0, payload.size, delta)
    }

    private fun walk(payload: ByteArray, from: Int, to: Int, delta: Long) {
        boxes(payload, from, to).forEach { box ->
            when (box.type) {
                "stco" -> {
                    val countAt = box.payloadStart + 4
                    if (countAt + 4 <= box.end) {
                        val count = readInt(payload, countAt)
                        var entry = countAt + 4
                        var i = 0
                        while (i < count && entry + 4 <= box.end) {
                            val old = readInt(payload, entry).toLong() and 0xFFFFFFFFL
                            writeInt(payload, entry, (old + delta).toInt())
                            entry += 4
                            i++
                        }
                    }
                }
                "co64" -> {
                    val countAt = box.payloadStart + 4
                    if (countAt + 4 <= box.end) {
                        val count = readInt(payload, countAt)
                        var entry = countAt + 4
                        var i = 0
                        while (i < count && entry + 8 <= box.end) {
                            val old = readLong(payload, entry)
                            writeLong(payload, entry, old + delta)
                            entry += 8
                            i++
                        }
                    }
                }
                // Containers that can hold a sample table. `meta` is a full box, so
                // its children start four bytes later.
                in CONTAINERS -> {
                    val childStart =
                        if (box.type == "meta") box.payloadStart + 4 else box.payloadStart
                    if (childStart < box.end) walk(payload, childStart, box.end, delta)
                }
            }
        }
    }

    private fun udta(
        cover: CoverArt.Image,
        title: String,
        artist: String,
        lyrics: String = "",
        album: String = ""
    ): ByteArray {
        val ilst = ByteArrayOutputStream()
        if (title.isNotBlank()) ilst.write(atom("©nam", dataAtom(1, title.toByteArray(Charsets.UTF_8))))
        if (artist.isNotBlank()) ilst.write(atom("©ART", dataAtom(1, artist.toByteArray(Charsets.UTF_8))))
        if (album.isNotBlank()) ilst.write(atom("©alb", dataAtom(1, album.toByteArray(Charsets.UTF_8))))
        if (lyrics.isNotBlank()) ilst.write(atom("©lyr", dataAtom(1, lyrics.toByteArray(Charsets.UTF_8))))
        ilst.write(atom("covr", dataAtom(if (cover.png) 14 else 13, cover.bytes)))

        // handler_type 'mdir', manufacturer 'appl': what iTunes writes and what
        // parsers require before they will read ilst.
        val hdlrPayload = ByteArrayOutputStream()
        hdlrPayload.write(ByteArray(4)) // version + flags
        hdlrPayload.write(ByteArray(4)) // pre_defined
        hdlrPayload.write("mdir".toByteArray(Charsets.ISO_8859_1))
        hdlrPayload.write("appl".toByteArray(Charsets.ISO_8859_1))
        hdlrPayload.write(ByteArray(9)) // reserved
        hdlrPayload.write(0) // empty name
        val meta = ByteArrayOutputStream()
        meta.write(ByteArray(4)) // meta is a full box
        meta.write(atom("hdlr", hdlrPayload.toByteArray()))
        meta.write(atom("ilst", ilst.toByteArray()))
        return atom("udta", atom("meta", meta.toByteArray()))
    }

    /** One `data` atom: 4-byte type indicator + 4-byte locale + payload. */
    private fun dataAtom(typeIndicator: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 8)
        writeInt(out, typeIndicator)
        writeInt(out, 0)
        out.write(payload)
        return atom("data", out.toByteArray())
    }

    private fun atom(type: String, payload: ByteArray): ByteArray {
        val out = ByteArray(8 + payload.size)
        writeBoxHeader(out, 0, out.size.toLong(), type)
        System.arraycopy(payload, 0, out, 8, payload.size)
        return out
    }

    private fun writeBoxHeader(out: ByteArray, at: Int, size: Long, type: String) {
        writeInt(out, at, size.toInt())
        val bytes = type.toByteArray(Charsets.ISO_8859_1)
        System.arraycopy(bytes, 0, out, at + 4, 4)
    }

    private fun readInt(data: ByteArray, at: Int): Int =
        ((data[at].toInt() and 0xFF) shl 24) or
            ((data[at + 1].toInt() and 0xFF) shl 16) or
            ((data[at + 2].toInt() and 0xFF) shl 8) or
            (data[at + 3].toInt() and 0xFF)

    private fun readLong(data: ByteArray, at: Int): Long =
        (readInt(data, at).toLong() shl 32) or (readInt(data, at + 4).toLong() and 0xFFFFFFFFL)

    private fun writeInt(out: ByteArray, at: Int, value: Int) {
        out[at] = (value ushr 24).toByte()
        out[at + 1] = (value ushr 16).toByte()
        out[at + 2] = (value ushr 8).toByte()
        out[at + 3] = value.toByte()
    }

    private fun writeLong(out: ByteArray, at: Int, value: Long) {
        writeInt(out, at, (value ushr 32).toInt())
        writeInt(out, at + 4, value.toInt())
    }

    private fun writeInt(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private val CONTAINERS = setOf(
        "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex", "udta", "meta", "ilst"
    )
}

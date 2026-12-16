package jukebox.music.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Reads an http stream as a sequence of bounded range requests instead of one
 * open-ended GET.
 *
 * googlevideo paces a continuous response down to roughly playback speed — ask
 * for a whole track in one request and it arrives at about 15kB/s, barely ahead
 * of the rate it is being consumed. Ask for the same bytes as bounded ranges
 * and each one is served at line rate. That is the difference between a
 * download that finishes in seconds and one that sits at 99% for minutes.
 *
 * Deliberately a DataSource and not a MediaSource: it sits UNDER DefaultDataSource,
 * so it only ever sees what that routes to http/https. A local `content://` song
 * passes straight through untouched.
 *
 * When the URL carries googlevideo's own `clen` parameter (the total length),
 * the stream is bounded exactly: the last chunk asks only for what is left and a
 * range that ends early is retried, then reported as truncation instead of
 * being mistaken for the end of the song. That mistake used to save a cut-off
 * download as complete.
 */
internal class ChunkedDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long
) : DataSource {

    private var spec: DataSpec? = null
    private var bytesReadTotal = 0L
    private var bytesRemaining = C.LENGTH_UNSET.toLong()
    private var chunkRemaining = 0L
    private var open = false

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        bytesReadTotal = 0
        chunkRemaining = 0
        bytesRemaining = ChunkWindow.remaining(
            requestedLength = dataSpec.length,
            declaredTotal = declaredTotal(dataSpec.uri),
            position = dataSpec.position
        )
        open = true
        if (bytesRemaining != 0L) openChunk()
        return bytesRemaining
    }

    /**
     * googlevideo's total byte count, or [ChunkWindow.LENGTH_UNSET] when the URL is
     * not one of its progressive streams. Reading a query parameter costs nothing
     * and is the only way to know where the last chunk ends.
     */
    private fun declaredTotal(uri: Uri): Long =
        uri.getQueryParameter("clen")?.toLongOrNull() ?: ChunkWindow.LENGTH_UNSET

    private fun openChunk() {
        val current = spec ?: throw IOException("open() was never called")
        val length = ChunkWindow.length(chunkSize, bytesRemaining)
        if (length <= 0L) {
            chunkRemaining = 0
            return
        }
        upstream.open(
            current.buildUpon()
                .setPosition(ChunkWindow.position(current.position, bytesReadTotal))
                .setLength(length)
                .build()
        )
        chunkRemaining = length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!open) throw IllegalStateException("read() before open()")
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        if (chunkRemaining == 0L) {
            upstream.close()
            openChunk()
        }

        var read = readOnce(buffer, offset, length)
        if (read != C.RESULT_END_OF_INPUT) {
            consume(read)
            return read
        }

        // A range that ends early is re-opened for the part that did not arrive.
        // Three empty ranges in a row is a truncated stream, not the end of the
        // track: reporting END_OF_INPUT there would let a cut-off download be
        // saved as complete, and made playback silently skip to the next song
        // after the first range.
        repeat(MAX_EMPTY_RANGES) {
            upstream.close()
            chunkRemaining = 0
            openChunk()
            read = readOnce(buffer, offset, length)
            if (read != C.RESULT_END_OF_INPUT) {
                consume(read)
                return read
            }
        }
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            throw StreamTruncatedException(
                "Stream ended early: $bytesRemaining bytes missing after $MAX_EMPTY_RANGES empty ranges"
            )
        }
        return C.RESULT_END_OF_INPUT
    }

    private fun consume(read: Int) {
        bytesReadTotal += read
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
        chunkRemaining -= read
    }

    private fun readOnce(buffer: ByteArray, offset: Int, length: Int): Int =
        try {
            upstream.read(buffer, offset, length)
        } catch (_: IOException) {
            // A connection reset mid-chunk is transient; losing the rest of the song
            // over it is exactly what this class exists to prevent. Re-open the same
            // window once and let a second failure surface to the player as an error.
            upstream.close()
            chunkRemaining = 0
            openChunk()
            upstream.read(buffer, offset, length)
        }

    /** The stream kept returning empty ranges while bytes were still owed. */
    class StreamTruncatedException(message: String) : IOException(message)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        open = false
        bytesRemaining = 0
        chunkRemaining = 0
        upstream.close()
    }

    private companion object {
        /** Enough to ride out a truncated range, not enough to hang on a dead one. */
        const val MAX_EMPTY_RANGES = 3
    }
}

/**
 * Where a chunk starts and how much it may cover.
 *
 * Split out of [ChunkedDataSource] because the arithmetic is the part that is
 * wrong in ways nothing else catches: an offset that is one byte short skips a
 * byte (an audible click mid-song) and one that is too large truncates the track.
 * It is a pure object so a plain JVM unit test can pin it — building a real
 * `DataSpec` needs `android.net.Uri`, which no unit test can construct.
 */
internal object ChunkWindow {

    /** Media3's own "no length known" marker, restated so this file has no Media3 import. */
    const val LENGTH_UNSET = -1L

    /**
     * Bytes the next chunk may cover. Never more than [chunkSize], and never more
     * than the caller still wants — a 0 means the requested range is satisfied and
     * reading must stop rather than open one more request.
     */
    fun length(chunkSize: Long, bytesRemaining: Long): Long =
        if (bytesRemaining == LENGTH_UNSET) chunkSize else minOf(chunkSize, bytesRemaining)

    /** Absolute offset of the next chunk: the caller's start plus everything served. */
    fun position(specPosition: Long, bytesReadTotal: Long): Long = specPosition + bytesReadTotal

    /**
     * How many bytes this stream still owes.
     *
     * A caller-supplied length wins: Media3 already knows the range it wants.
     * Otherwise googlevideo's `clen` gives the whole track's size, and the
     * downloader/media player is told exactly what to expect instead of guessing
     * from Content-Length on a ranged response.
     */
    fun remaining(requestedLength: Long, declaredTotal: Long, position: Long): Long = when {
        requestedLength != LENGTH_UNSET -> requestedLength
        declaredTotal >= 0L -> (declaredTotal - position).coerceAtLeast(0L)
        else -> LENGTH_UNSET
    }
}

/** Wraps [this] so every request it serves is a bounded range read. */
internal fun DataSource.Factory.chunked(chunkSize: Long): DataSource.Factory {
    // Captured in a local FIRST, and that is the entire point of the line. Writing
    // `ChunkedDataSource(createDataSource(), chunkSize)` inside the object looks
    // right and is not: an unqualified call there resolves to the object's OWN
    // createDataSource, not to this extension receiver, so it recursed forever and
    // every song play died with a StackOverflowError.
    val upstream = this
    return object : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedDataSource(upstream.createDataSource(), chunkSize)
    }
}

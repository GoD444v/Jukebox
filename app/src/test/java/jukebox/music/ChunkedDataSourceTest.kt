package jukebox.music

import android.net.Uri
import androidx.media3.datasource.DataSource
import jukebox.music.player.ChunkedDataSource
import jukebox.music.player.chunked
import jukebox.music.player.rangeBytesForStream
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The chunked data source is the layer that turns one throttled open-ended GET into
 * bounded ranges. Its range sizing has to match the client named in the URL: some
 * clients are refused when asked for 1 MiB ranges and must get 512 KiB instead.
 */
class ChunkedDataSourceTest {

    @Test
    fun `non-googlevideo hosts are never range-limited`() {
        assertEquals(Long.MAX_VALUE, rangeBytesForStream("example.com", "WEB_REMIX"))
        assertEquals(Long.MAX_VALUE, rangeBytesForStream(null, "WEB_REMIX"))
    }

    @Test
    fun `narrow-range clients get 512 KiB chunks`() {
        assertEquals(512L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", "ANDROID_VR"))
        assertEquals(512L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", "TVHTML5_SIMPLY"))
        assertEquals(512L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", "tvhtml5_simply_po"))
    }

    @Test
    fun `other googlevideo clients get 1 MiB chunks`() {
        assertEquals(1024L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", "WEB_REMIX"))
        assertEquals(1024L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", "WEB_CREATOR"))
        assertEquals(1024L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", "TVHTML5"))
        assertEquals(1024L * 1024, rangeBytesForStream("rr1---sn.googlevideo.com", null))
    }

    /**
     * Regression: the factory helper once wrote
     *
     *     override fun createDataSource() = ChunkedDataSource(createDataSource(), chunkSize)
     *
     * and the unqualified call resolved to the anonymous object's OWN method, not to
     * the extension receiver — so creating a data source recursed forever and the app
     * died with a StackOverflowError the first time any song played.
     */
    @Test
    fun `the chunked factory wraps the upstream instead of calling itself`() {
        var upstreamCalls = 0
        val upstream = object : DataSource.Factory {
            override fun createDataSource(): DataSource {
                upstreamCalls++
                return UnusedDataSource
            }
        }
        val created = upstream.chunked(1024L).createDataSource()
        assertEquals(ChunkedDataSource::class.java, created::class.java)
        assertEquals(1, upstreamCalls)
    }

    /** Never opened; the factory test only cares how many times it is handed out. */
    private object UnusedDataSource : DataSource {
        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) = Unit
        override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long = 0
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = -1
        override fun getUri(): Uri? = null
        override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()
        override fun close() = Unit
    }
}

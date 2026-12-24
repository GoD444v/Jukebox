package jukebox.music

import jukebox.music.data.SponsorBlockRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockParseTest {
    @Test
    fun parsesSortedKnownCategoriesInMillis() {
        val body = """
            [
              {"category":"outro","segment":[90.5,100.0],"UUID":"b"},
              {"category":"sponsor","segment":[10,25],"UUID":"a"},
              {"category":"poi_highlight","segment":[1,2],"UUID":"ignored"}
            ]
        """.trimIndent()
        val segs = SponsorBlockRepository.parse(body)
        assertEquals(2, segs.size)
        assertEquals("sponsor", segs[0].category)
        assertEquals(10_000L, segs[0].startMs)
        assertEquals(25_000L, segs[0].endMs)
        assertEquals("outro", segs[1].category)
        assertEquals(90_500L, segs[1].startMs)
    }

    @Test
    fun ignoresMalformedAndEmptyBodies() {
        assertTrue(SponsorBlockRepository.parse("not json").isEmpty())
        assertTrue(SponsorBlockRepository.parse("{}").isEmpty())
        assertTrue(
            SponsorBlockRepository.parse(
                """[{"category":"sponsor","segment":[5,5]},{"category":"sponsor"}]"""
            ).isEmpty()
        )
    }
}

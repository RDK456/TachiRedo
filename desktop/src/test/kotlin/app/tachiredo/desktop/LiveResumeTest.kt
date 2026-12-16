package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveResumeTest {
    private val entry = Entry("S", "/m", "T", null, "").copy(lastChapter = "/c/1", page = 30)

    @Test
    fun offersOnlyAPageThisReaderHasNotShown() {
        assertEquals(30, otherDevicePage(entry, "/c/1", setOf(13), 40))
        assertNull(otherDevicePage(entry, "/c/1", setOf(13, 30), 40))
        assertNull(otherDevicePage(entry, "/c/2", setOf(13), 40))
        assertNull(otherDevicePage(entry, "/c/1", setOf(13), 20))
    }

    @Test
    fun linksSurviveOddTitles() {
        val link = ReadLink("Re:Zero & friends + 50% \u9b3c", 12.5f, 7)
        assertEquals(link, ReadLink.parse(link.text()))
        assertNull(ReadLink.parse("https://example.com"))
        assertNull(ReadLink.parse("tachiredo://read?t=&n=1"))
        assertNull(ReadLink.parse("tachiredo://read?t=x&n=abc"))
    }
}

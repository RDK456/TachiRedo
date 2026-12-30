package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class PageKeyTest {
    private val entry = Entry("GDSCANS", "/manga/monster/", "A title long enough ".repeat(20))

    @Test
    fun turningChaptersKeepsOneReader() {
        assertEquals(pageKey(Page.Reader(entry, emptyList(), 0)), pageKey(Page.Reader(entry, emptyList(), 1)))
    }

    @Test
    fun theSamePageWithNewProgressKeepsItsKey() {
        assertEquals(pageKey(Page.Details(entry)), pageKey(Page.Details(entry.copy(lastReadAt = 5))))
    }
}

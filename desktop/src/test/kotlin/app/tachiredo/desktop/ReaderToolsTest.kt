package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReaderToolsTest {
    private val day = 86_400_000L

    @Test
    fun nextReleaseFollowsTheUsualGap() {
        assertEquals(128 * day, nextRelease(listOf(100, 107, 114, 121).map { it * day }))
        assertNull(nextRelease(listOf(100 * day)))
    }

    @Test
    fun chapterTextIsSplitIntoParagraphs() {
        val html = "<p>One</p><p>Two<br>Three</p>"
        val data = "data:text/html;base64," + java.util.Base64.getEncoder().encodeToString(html.toByteArray())
        assertEquals(listOf("One", "Two", "Three"), paragraphs(data))
    }
}

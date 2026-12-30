package app.tachiredo.desktop

import org.koitharu.kotatsu.parsers.model.MangaChapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HealthTest {
    @Test
    fun scoreLooksAtTheLastTries() {
        assertNull(SourceHealth.percent("11"))
        assertEquals(75, SourceHealth.percent("1110"))
        assertEquals(20, SourceHealth.add("1".repeat(30), false).length)
    }

    @Test
    fun gaps() {
        assertEquals(listOf(3, 6), missingNumbers(listOf(1f, 2f, 4f, 4.5f, 5f, 7f)))
        assertEquals(emptyList(), missingNumbers(listOf(1f, 20240101f)))
    }

    @Test
    fun groupsFillEachOthersGaps() {
        fun chapter(number: Float, branch: String) =
            MangaChapter((number * 10).toLong() + branch.length, null, number, 0, "/$branch/$number", null, 0, branch, Sources.all.first())
        val a = listOf(chapter(1f, "Alpha"), chapter(2f, "Alpha"))
        val b = listOf(chapter(2f, "Beta team"), chapter(3f, "Beta team"))
        val mixed = mixGroups(a, listOf("Alpha" to a, "Beta team" to b))
        assertEquals(listOf("/Alpha/1.0", "/Alpha/2.0", "/Beta team/3.0"), mixed.map { it.url })
    }

    @Test
    fun readingEndsAtTheNewestChapter() {
        assertEquals(listOf(89.0, 90.0, 91.0), endAtLatest(listOf(89.0, 91.0, 90.0)) { it })
        assertEquals(listOf(90.0, 1.0, 2.0), endAtLatest(listOf(90.0, 1.0, 2.0)) { it })
    }
}

package app.tachiredo

import app.tachiredo.bookmark.PageBookmark
import app.tachiredo.bookmark.PageBookmarks
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PageBookmarksTest {

    private fun mark(page: Int, at: Long) = PageBookmark(1, "/m", "/c", page, "T", "Ch", at)

    @Test
    fun `merging keeps one entry per page, newest first`() {
        val merged = PageBookmarks.merge(listOf(mark(1, 10)), listOf(mark(1, 30), mark(2, 20)))

        merged.map { it.page to it.createdAt } shouldBe listOf(2 to 20L, 1 to 10L)
    }
}

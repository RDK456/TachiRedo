package app.tachiredo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class DiscoverTest {
    private fun series(id: Long, popularity: Int, status: String, tags: List<Int> = emptyList(), rating: String = "safe") =
        Series(id, "T$id", status = status, contentRating = rating, tagIds = tags, stats = Stats(popularity = popularity))

    @Test
    fun `a feed filters, sorts and leaves out 18+`() {
        val all = listOf(series(1, 5, "ongoing", listOf(7)), series(2, 9, "ongoing", listOf(7)), series(3, 99, "completed"), series(4, 50, "ongoing", listOf(7), "erotica"))
        val feed = Feed(sort = Sort.POPULAR, tags = listOf(7), status = "ongoing")
        assertEquals(listOf(2L, 1L), CatalogQuery.apply(all, feed, emptyMap()).map { it.id })
    }
}

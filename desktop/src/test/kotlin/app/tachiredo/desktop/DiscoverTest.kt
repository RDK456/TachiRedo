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

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @Test
    fun `the small copy of the catalogue gives back what the screens use`() {
        val full = Series(
            7, "T", nativeTitle = null, year = 2024, status = "completed", authors = listOf("A", "B"), tagIds = listOf(3, 300),
            links = SeriesLinks(listOf("https://x"), null), stats = Stats(5, null, 80),
            analytics = Analytics(1.5, 99.0, null), latestRank = 0, published = Published("2024-01-01", null),
        )
        val data = DiscoverData(listOf(full, series(8, 1, "ongoing")), mapOf(3 to "Action"), mapOf(7L to 0.25), DiscoverUpdates(listOf(DiscoverChange(7, "d"))), "2027-01-02")
        val back = kotlinx.serialization.protobuf.ProtoBuf.let {
            it.decodeFromByteArray(DiscoverData.serializer(), it.encodeToByteArray(DiscoverData.serializer(), data))
        }
        assertEquals(data.series, back.series)
        assertEquals(listOf(data.tags, data.growth, data.updates, data.date), listOf(back.tags, back.growth, back.updates, back.date))
    }
}

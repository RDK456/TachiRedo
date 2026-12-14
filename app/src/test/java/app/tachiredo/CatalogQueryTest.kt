package app.tachiredo

import app.tachiredo.discover.Analytics
import app.tachiredo.discover.Band
import app.tachiredo.discover.CatalogQuery
import app.tachiredo.discover.Feed
import app.tachiredo.discover.Observation
import app.tachiredo.discover.Series
import app.tachiredo.discover.Sort
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class CatalogQueryTest {

    private fun series(id: Long, percentile: Double, rank: Double, rating: String = "safe") = Series(
        id = id,
        title = "Title $id",
        contentRating = rating,
        analytics = Analytics(popularityPercentile = percentile, fanFavouriteDiscoveryPercentile = rank),
    )

    private val all = listOf(series(1, 99.2, 10.0), series(2, 75.0, 90.0), series(3, 75.0, 50.0, "erotica"))

    @Test
    fun `adult titles stay out, bands filter and fan rank sorts`() {
        CatalogQuery.apply(all, Feed(), emptyMap()).map { it.id } shouldBe listOf(2L, 1L)
        CatalogQuery.apply(all, Feed(band = Band.TOP), emptyMap()).map { it.id } shouldBe listOf(1L)
        CatalogQuery.apply(all, Feed(sort = Sort.RISING), mapOf(1L to 5.0)).map { it.id } shouldBe listOf(1L, 2L)
    }

    @Test
    fun `growth compares first and last observation`() {
        CatalogQuery.growth(listOf(Observation("2026-01-08", 150), Observation("2026-01-01", 100))) shouldBe 50.0
        CatalogQuery.growth(listOf(Observation("2026-01-01", 100))) shouldBe null
    }
}

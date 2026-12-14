package app.tachiredo.discover

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One series of the Aeon catalogue, reduced to what the screens show. */
@Serializable
data class Series(
    val id: Long,
    @SerialName("display_title") val title: String = "",
    @SerialName("native_title") val nativeTitle: String? = null,
    @SerialName("romanized_title") val romanizedTitle: String? = null,
    val description: String? = null,
    val cover: String? = null,
    val year: Int? = null,
    val status: String? = null,
    @SerialName("content_rating") val contentRating: String? = null,
    @SerialName("total_chapters") val totalChapters: String? = null,
    val authors: List<String>? = null,
    val artists: List<String>? = null,
    @SerialName("tag_ids") val tagIds: List<Int> = emptyList(),
    val links: Links? = null,
    val stats: Stats = Stats(),
    val analytics: Analytics = Analytics(),
    @SerialName("mangabaka_latest_rank") val latestRank: Int? = null,
    val published: Published? = null,
)

@Serializable
data class Links(
    @SerialName("read_en_all") val readEnglish: List<String>? = null,
    @SerialName("official_en") val officialEnglish: String? = null,
) {
    fun english(): List<String> = (listOfNotNull(officialEnglish) + readEnglish.orEmpty()).distinct()
}

@Serializable
data class Stats(val popularity: Int? = null, val favourites: Int? = null, val meanScore: Int? = null)

@Serializable
data class Analytics(
    val fanFavouriteRaw: Double? = null,
    val popularityPercentile: Double? = null,
    val fanFavouriteDiscoveryPercentile: Double? = null,
)

@Serializable
data class Published(
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
)

@Serializable
data class Tag(val id: Int, val name: String = "")

/** A weekly observation: date and popularity. */
@Serializable
data class Observation(val d: String, val p: Int? = null)

/** Displayed popularity percentile ranges, as Aeon labels them. */
enum class Band(val label: String, val range: IntRange) {
    ALL("All", 0..100),
    TOP("Top 1%", 99..100),
    MAINSTREAM("Mainstream", 90..98),
    UPCOMING("Upcoming", 80..89),
    UNDERGROUND("Underground", 70..79),
    DEEP_CUT("Deep cut", 0..69),
}

enum class Sort(val label: String) {
    FAN_RANK("Fan rank"),
    RISING("Rising"),
    POPULAR("Popular"),
    LATEST("Latest added"),
    NEWEST("New releases"),
    CHAPTERS("Chapters"),
}

/** A feed: what to show and in which order. Saved ones are the user's custom feeds. */
@Serializable
data class Feed(
    val name: String = "",
    val band: Band = Band.ALL,
    val sort: Sort = Sort.FAN_RANK,
    val query: String = "",
    val tag: Int? = null,
    val status: String? = null,
    val officialOnly: Boolean = false,
)

object CatalogQuery {

    // Aeon's defaults: safe and suggestive only, a few sensitive tags left out
    private val SHOWN_RATINGS = setOf("safe", "suggestive")
    private val HIDDEN_TAGS = setOf(4, 180, 41, 10)

    fun allowed(series: Series) = series.contentRating in SHOWN_RATINGS && series.tagIds.none { it in HIDDEN_TAGS }

    /** Popularity growth in percent across the observed history, null with fewer than two points. */
    fun growth(history: List<Observation>): Double? {
        val points = history.mapNotNull { it.p?.let { p -> it.d to p } }.sortedBy { it.first }
        if (points.size < 2 || points.first().second <= 0) return null
        return (points.last().second - points.first().second) * 100.0 / points.first().second
    }

    fun apply(all: List<Series>, feed: Feed, growth: Map<Long, Double>): List<Series> {
        val query = feed.query.trim()
        val matches = all.filter { series ->
            allowed(series) &&
                (
                    feed.band == Band.ALL ||
                        series.analytics.popularityPercentile?.let { Math.round(it).toInt() in feed.band.range } == true
                    ) &&
                (
                    query.isEmpty() ||
                        listOfNotNull(series.title, series.nativeTitle, series.romanizedTitle)
                            .any { it.contains(query, ignoreCase = true) }
                    ) &&
                (feed.tag == null || feed.tag in series.tagIds) &&
                (feed.status == null || series.status == feed.status) &&
                (!feed.officialOnly || series.links?.english().orEmpty().isNotEmpty())
        }
        val key: (Series) -> Double? = when (feed.sort) {
            Sort.FAN_RANK -> { s -> s.analytics.fanFavouriteDiscoveryPercentile }
            Sort.RISING -> { s -> growth[s.id] }
            Sort.POPULAR -> { s -> s.stats.popularity?.toDouble() }
            Sort.LATEST -> { s -> s.latestRank?.let { -it.toDouble() } }
            Sort.NEWEST -> { s -> s.published?.startDate?.replace("-", "")?.toDoubleOrNull() }
            Sort.CHAPTERS -> { s -> s.totalChapters?.toDoubleOrNull() }
        }
        return matches.sortedByDescending { key(it) ?: -Double.MAX_VALUE }
    }
}

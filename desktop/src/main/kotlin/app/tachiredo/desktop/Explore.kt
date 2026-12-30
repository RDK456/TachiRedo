package app.tachiredo.desktop

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Star
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.model.SortOrder

private fun key(text: String) = text.trim().lowercase()

/** Each genre's share of the library, the most common first. */
fun taste(library: List<Set<String>>, limit: Int = 8): Map<String, Double> {
    if (library.isEmpty()) return emptyMap()
    return library.flatMap { genres -> genres.map(::key).distinct() }
        .groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }.take(limit)
        .associate { it.key to it.value.toDouble() / library.size }
}

internal val COMMON_GENRES = listOf(
    "action", "adventure", "comedy", "drama", "fantasy", "historical", "horror", "isekai", "martial arts", "mystery",
    "psychological", "romance", "school life", "sci-fi", "slice of life", "sports", "supernatural", "thriller", "tragedy",
)

private val ADULT_GENRES = setOf("hentai", "adult", "18+", "pornhwa", "erotica", "smut")

/** Whether a title from [source] with [genres] is to be left out because 18+ is not shown. */
fun hiddenAsAdult(source: String, genres: Collection<String>, show: Boolean = Options["show_adult", "off"] == "on"): Boolean =
    !show && (
        Sources.named(source)?.contentType == ContentType.HENTAI ||
            Suwayomi.source(source)?.nsfw == true ||
            genres.any { it.trim().lowercase() in ADULT_GENRES }
        )

/** Each source's best match in turn, without what is owned, and never more than [perSource] from one. */
fun rank(found: List<Pair<Entry, Set<String>>>, taste: Map<String, Double>, owned: Set<String>, perSource: Int = 12): List<Entry> {
    val ownedKeys = owned.mapTo(HashSet(), ::key)
    val bySource = found
        .filter { key(it.first.title) !in ownedKeys && !hiddenAsAdult(it.first.source, it.second) }
        .distinctBy { key(it.first.title) }
        .sortedByDescending { (_, genres) -> genres.map(::key).distinct().sumOf { taste[it] ?: 0.0 } }
        .groupBy { it.first.source }.values.map { it.take(perSource) }
    // Taking turns mixes manga, manhwa and whatever else each source carries
    return (0 until perSource).flatMap { turn -> bySource.mapNotNull { it.getOrNull(turn) } }.take(60).map { it.first }
}

/** Titles to read next: the sources the library comes from are asked for its favourite genres. */
suspend fun suggestions(library: List<Entry>, excluded: Set<String>): List<Entry> = coroutineScope {
    val taste = taste(library.map { it.genres })
    val sources = library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }
        .mapNotNull { Sources.named(it.key) }
        // Then the big ones, so there is a mix even for a small library or phone-only sources
        .let { own ->
            val stocked = Doctor.WELL_STOCKED.mapNotNull { name -> Sources.all.firstOrNull { it.title.equals(name, true) } }
            (own.take(3) + listOfNotNull(Sources.named("MANGADEX")) + stocked).distinctBy { it.name }.take(6)
        }
    val found = sources.map { source ->
        async {
            runCatching {
                withTimeoutOrNull(30_000) {
                    val parser = Sources.parser(source)
                    val tags = parser.getFilterOptions().availableTags
                    val wanted = taste.keys.mapNotNull { g -> tags.firstOrNull { it.title.equals(g, ignoreCase = true) } }
                    val order = SortOrder.POPULARITY.takeIf { it in parser.availableSortOrders } ?: parser.availableSortOrders.first()
                    val filters = wanted.take(if (parser.filterCapabilities.isMultipleTagsSupported) 3 else 1)
                        .map { MangaListFilter(tags = setOf(it)) }.ifEmpty { listOf(MangaListFilter.EMPTY) }
                    filters.flatMap { parser.getList(0, order, it) }.distinctBy { it.url }
                        .map { it.toEntry() to it.tags.map { t -> t.title }.toSet() }
                }.orEmpty()
            }.getOrDefault(emptyList())
        }
    }.awaitAll().flatten()
    rank(found, taste, library.mapTo(HashSet()) { it.title }, perSource = (60 / sources.size).coerceAtLeast(12))
        .filterNot { e -> found.first { it.first.key == e.key }.second.any { key(it) in excluded } }
}

/** What Home shows: remembered while the library stays the same, so a visit costs no new requests. */
object Picks {
    private var libraryKey: Int? = null
    private var pool: List<Entry> = emptyList()
    private var popular: List<Entry> = emptyList()

    suspend fun recommended(library: List<Entry>): List<Entry> {
        val k = (library.map { it.key } to Options["show_adult", "off"]).hashCode()
        if (k != libraryKey) {
            pool = suggestions(library, emptySet())
            popular = emptyList()
            libraryKey = k
        }
        return pool
    }

    /** What is popular on the library's main source (or MangaDex), minus what is owned. */
    suspend fun trending(library: List<Entry>): List<Entry> {
        if (popular.isNotEmpty()) return popular.filterNot { hiddenAsAdult(it.source, it.genres) }
        val source = library.groupingBy { it.source }.eachCount().maxByOrNull { it.value }?.key?.let(Sources::named)
            ?: Sources.named("MANGADEX") ?: return emptyList()
        val owned = library.mapTo(HashSet()) { key(it.title) }
        popular = runCatching {
            withTimeoutOrNull(30_000) {
                val parser = Sources.parser(source)
                val order = SortOrder.POPULARITY.takeIf { it in parser.availableSortOrders } ?: parser.availableSortOrders.first()
                parser.getList(0, order, MangaListFilter.EMPTY).filterNot { hiddenAsAdult(source.name, it.tags.map { t -> t.title }) }.map { it.toEntry() }.filter { key(it.title) !in owned }.take(20)
            }.orEmpty()
        }.getOrDefault(emptyList())
        return popular
    }
}

/** One row on the Explore page; it loads by itself, so a slow source holds up only its own row. */
class ExploreShelf(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val load: suspend () -> List<Entry>)

/** The sources a library's taste is asked of: its own, then MangaDex, then the server's English ones. */
private fun exploreSources(library: List<Entry>) =
    (library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { Sources.named(it.key) } + listOfNotNull(Sources.named("MANGADEX")))
        .distinctBy { it.name }.take(4)

/** Asks [sources] for [tags] in the first of [orders] each has, from page [page] (page 0 when that page is empty). */
private suspend fun ask(sources: List<ParserMangaSource>, tags: Set<String>, orders: List<SortOrder>, page: Int, fromYear: Int?, state: MangaState?) = coroutineScope {
    sources.map { source ->
        async {
            runCatching {
                withTimeoutOrNull(30_000) {
                    val parser = Sources.parser(source)
                    val order = orders.firstOrNull { it in parser.availableSortOrders } ?: parser.availableSortOrders.first()
                    val known = parser.getFilterOptions().availableTags
                    val wanted = tags.mapNotNull { g -> known.firstOrNull { it.title.equals(g, ignoreCase = true) } }
                    if (tags.isNotEmpty() && wanted.isEmpty()) return@withTimeoutOrNull emptyList()
                    val can = parser.filterCapabilities
                    // A source that cannot be asked for a year is left out, or its titles of any year would fill the rows
                    if (fromYear != null && !can.isYearRangeSupported && !can.isYearSupported) return@withTimeoutOrNull emptyList()
                    if (state != null && state !in parser.getFilterOptions().availableStates) return@withTimeoutOrNull emptyList()
                    val filter = MangaListFilter(
                        tags = wanted.take(if (can.isMultipleTagsSupported) 3 else 1).toSet(),
                        states = setOfNotNull(state),
                        yearFrom = if (fromYear != null && can.isYearRangeSupported) fromYear else 0,
                        yearTo = if (fromYear != null && can.isYearRangeSupported) java.time.Year.now().value else 0,
                    )
                    // shortcut: a source that takes one year at a time is asked for the newest three of the range
                    val filters = if (fromYear == null || can.isYearRangeSupported) listOf(filter) else
                        (java.time.Year.now().value downTo fromYear).take(3).map { filter.copy(year = it) }
                    val list = filters.flatMap { f -> (if (page > 0) parser.getList(page * 20, order, f) else emptyList()).ifEmpty { parser.getList(0, order, f) } }.distinctBy { it.url }
                    list.map { it.toEntry() to it.tags.map { t -> t.title }.toSet() }
                }.orEmpty()
            }.getOrDefault(emptyList())
        }
    }.awaitAll().flatten()
}

/**
 * The rows of Explore. [seed] changes on every refresh, and picks the genres, the title "because you read" and the page, so
 * each visit shows other titles. Genres in [excluded] are left out everywhere.
 */
fun exploreShelves(library: List<Entry>, seed: Int, excluded: Set<String>, fromYear: Int? = null, state: MangaState? = null): List<ExploreShelf> {
    val random = kotlin.random.Random(seed)
    val taste = taste(library.map { it.genres }, 12)
    val owned = library.mapTo(HashSet()) { it.title }
    val sources = exploreSources(library)
    val genres = taste.keys.toList().shuffled(random)
    val seen = library.filter { it.lastReadAt > 0 && it.genres.isNotEmpty() }.ifEmpty { library.filter { it.genres.isNotEmpty() } }
    val anchor = seen.randomOrNull(random)

    fun shelf(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tags: Set<String>, orders: List<SortOrder>, page: Int = random.nextInt(3), shuffle: Boolean = true) =
        ExploreShelf(title, icon) {
            val found = ask(sources, tags, orders, page, fromYear, state).filterNot { (_, g) -> g.any { key(it) in excluded } }
            val ranked = rank(found, taste, owned, perSource = (24 / sources.size.coerceAtLeast(1)).coerceAtLeast(8)).take(24)
            if (shuffle) ranked.shuffled(random) else ranked
        }

    val icons = androidx.compose.material.icons.Icons.Rounded
    return listOfNotNull(
        shelf("Recommended for you", icons.AutoAwesome, genres.take(3).toSet(), listOf(SortOrder.POPULARITY, SortOrder.RATING)),
        anchor?.let { shelf("Because you read ${it.title}", icons.AutoAwesome, it.genres.map(::key).take(2).toSet(), listOf(SortOrder.POPULARITY, SortOrder.RATING)) },
        shelf("New releases", icons.NewReleases, emptySet(), listOf(SortOrder.NEWEST, SortOrder.UPDATED), page = 0, shuffle = false),
        shelf("Trending now", icons.LocalFireDepartment, emptySet(), listOf(SortOrder.POPULARITY)),
        shelf("Top rated", icons.Star, emptySet(), listOf(SortOrder.RATING)),
    ) + genres.drop(3).take(3).map { g -> shelf("More ${g.replaceFirstChar { it.uppercase() }}", icons.Explore, setOf(g), listOf(SortOrder.POPULARITY, SortOrder.NEWEST)) }
}

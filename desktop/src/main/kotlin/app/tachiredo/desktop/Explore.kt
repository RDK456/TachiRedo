package app.tachiredo.desktop

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.koitharu.kotatsu.parsers.model.MangaListFilter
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

/** Best matches first, without what is owned, and one source never fills more than [perSource] places. */
fun rank(found: List<Pair<Entry, Set<String>>>, taste: Map<String, Double>, owned: Set<String>, perSource: Int = 12): List<Entry> {
    val ownedKeys = owned.mapTo(HashSet(), ::key)
    val taken = HashMap<String, Int>()
    return found
        .filter { key(it.first.title) !in ownedKeys }
        .distinctBy { key(it.first.title) }
        .sortedByDescending { (_, genres) -> genres.map(::key).distinct().sumOf { taste[it] ?: 0.0 } }
        .filter { (taken.merge(it.first.source, 1, Int::plus) ?: 1) <= perSource }
        .take(60)
        .map { it.first }
}

/** Titles to read next: the sources the library comes from are asked for its favourite genres. */
suspend fun suggestions(library: List<Entry>, excluded: Set<String>): List<Entry> = coroutineScope {
    if (library.isEmpty()) return@coroutineScope emptyList()
    val taste = taste(library.map { it.genres })
    val sources = library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }
        .mapNotNull { Sources.named(it.key) }
        // Titles from phone-only sources have no source here: MangaDex and the well-stocked ones are asked instead
        .let { own -> (own + listOfNotNull(Sources.named("MANGADEX"))).distinctBy { it.name } }.take(4)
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
        val k = library.map { it.key }.hashCode()
        if (k != libraryKey) {
            pool = suggestions(library, emptySet())
            popular = emptyList()
            libraryKey = k
        }
        return pool
    }

    /** What is popular on the library's main source (or MangaDex), minus what is owned. */
    suspend fun trending(library: List<Entry>): List<Entry> {
        if (popular.isNotEmpty()) return popular
        val source = library.groupingBy { it.source }.eachCount().maxByOrNull { it.value }?.key?.let(Sources::named)
            ?: Sources.named("MANGADEX") ?: return emptyList()
        val owned = library.mapTo(HashSet()) { key(it.title) }
        popular = runCatching {
            withTimeoutOrNull(30_000) {
                val parser = Sources.parser(source)
                val order = SortOrder.POPULARITY.takeIf { it in parser.availableSortOrders } ?: parser.availableSortOrders.first()
                parser.getList(0, order, MangaListFilter.EMPTY).map { it.toEntry() }.filter { key(it.title) !in owned }.take(20)
            }.orEmpty()
        }.getOrDefault(emptyList())
        return popular
    }
}

package app.tachiredo.explore

import app.tachiredo.search.SourceRank
import app.tachiredo.source.KotatsuSource
import app.tachiredo.source.hiddenAsAdult
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import mihon.domain.manga.model.toDomainManga
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.cancellation.CancellationException

/** Titles to read next: the sources already in use are asked for the library's favourite genres. */
object Suggestions {

    private const val SOURCES = 6
    private const val TIMEOUT_MS = 30_000L

    /** Empty when the library is empty. Nothing but the genre requests leaves the device. */
    suspend fun load(): List<Manga> = coroutineScope {
        val library = Injekt.get<GetFavorites>().await()
        val taste = TasteRanking.taste(library.map { it.genre.orEmpty() })
        if (library.isEmpty()) return@coroutineScope emptyList()

        val candidates = sources(library).map { source ->
            async {
                val found = try {
                    withTimeoutOrNull(TIMEOUT_MS) {
                        if (source is KotatsuSource) {
                            source.suggest(taste.keys.toList())
                        } else {
                            source.getPopularManga(1).mangas
                        }
                    }.orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // One broken source must not take the others' suggestions with it
                    emptyList<SManga>()
                }
                found.map { Candidate(it, source.id, it.title, it.genre?.split(", ").orEmpty()) to source.id }
            }
        }.awaitAll().flatten()

        val sourceOf = candidates.associate { it.first.item to it.second }
        val best = TasteRanking.rank(candidates.map { it.first }, taste, library.mapTo(HashSet()) { it.title })
        val excluded = Injekt.get<SourcePreferences>().suggestionExcluded.get()
            .split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        Injekt.get<NetworkToLocalManga>()(best.map { it.toDomainManga(sourceOf.getValue(it)) })
            .filterNot { manga -> manga.favorite || manga.hiddenAsAdult() || manga.genre.orEmpty().any { it.trim().lowercase() in excluded } }
    }

    /** The sources the library comes from, then the pinned ones, then the most reliable. */
    private fun sources(library: List<Manga>): List<CatalogueSource> {
        val manager = Injekt.get<SourceManager>()
        val preferences = Injekt.get<SourcePreferences>()
        val disabled = preferences.disabledSources.get()
        val ranks = SourceRank.load()
        val used = library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val pinned = preferences.pinnedSources.get().mapNotNull { it.toLongOrNull() }
        val reliable = ranks.keys.sortedByDescending { SourceRank.score(ranks[it]) }
        return (used + pinned + reliable)
            .distinct()
            .filter { it.toString() !in disabled }
            .mapNotNull { manager.get(it) as? CatalogueSource }
            .take(SOURCES)
    }
}

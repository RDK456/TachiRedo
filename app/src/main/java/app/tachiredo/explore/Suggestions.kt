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
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.interactor.GetManga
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

    private const val KEEP_MS = 12 * 60 * 60 * 1000L

    /** What this run of the app has already shown, so scrolling Home never asks the sources again. */
    @Volatile
    private var shown: List<Manga>? = null

    private val kept by lazy {
        Injekt.get<PreferenceStore>().getString(Preference.appStateKey("tachiredo_for_you"), "")
    }

    /** The last answer while it is under half a day old: instant, and no requests. */
    suspend fun recent(): List<Manga> {
        shown?.let { return it }
        val (at, ids) = kept.get().split('|').let { (it[0].toLongOrNull() ?: 0L) to it.getOrElse(1) { "" } }
        val saved = if (System.currentTimeMillis() - at > KEEP_MS) {
            emptyList()
        } else {
            val get = Injekt.get<GetManga>()
            ids.split(',').mapNotNull { id -> id.toLongOrNull()?.let { get.await(it) } }
                .filterNot { it.favorite || it.hiddenAsAdult() }
        }
        return saved.ifEmpty { load() }.also { shown = it }
    }

    /** Asks the sources now. Nothing but the genre requests leaves the device. */
    suspend fun load(): List<Manga> = coroutineScope {
        val library = Injekt.get<GetFavorites>().await()
        val taste = TasteRanking.taste(library.map { it.genre.orEmpty() })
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
            .also { found ->
                if (found.isNotEmpty()) {
                    kept.set("${System.currentTimeMillis()}|${found.joinToString(",") { it.id.toString() }}")
                    shown = found
                }
            }
    }

    /** The sources the library comes from, then pinned, then most reliable, then the big English ones. */
    private fun sources(library: List<Manga>): List<CatalogueSource> {
        val manager = Injekt.get<SourceManager>()
        val preferences = Injekt.get<SourcePreferences>()
        val disabled = preferences.disabledSources.get()
        val ranks = SourceRank.load()
        val used = library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val pinned = preferences.pinnedSources.get().mapNotNull { it.toLongOrNull() }
        val reliable = ranks.keys.sortedByDescending { SourceRank.score(ranks[it]) }
        // With an empty library and nothing pinned there is still something to show
        val stocked = manager.getVisibleOnlineSources()
            .filter { it.lang == "en" && it.name in SourceRank.WELL_STOCKED }
            .map { it.id }
        return (used + pinned + reliable + stocked)
            .distinct()
            .filter { it.toString() !in disabled }
            .mapNotNull { manager.get(it) as? CatalogueSource }
            .take(SOURCES)
    }
}

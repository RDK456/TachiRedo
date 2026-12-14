package app.tachiredo.doctor

import android.app.Application
import app.tachiredo.search.SourceRank
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import mihon.domain.manga.model.toDomainManga
import mihon.domain.migration.usecases.MigrateMangaUseCase
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.LocalSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.cancellation.CancellationException

enum class Health { FINE, NO_SOURCE, NOT_LOADING, NO_COVER }

class Checked(val manga: Manga, val health: Health)

/** Finds library entries that no longer work, and puts them right. */
class LibraryDoctor {

    private val context = Injekt.get<Application>()
    private val sources = Injekt.get<SourceManager>()
    private val preferences = Injekt.get<SourcePreferences>()
    private val getFavorites = Injekt.get<GetFavorites>()
    private val getManga = Injekt.get<GetManga>()
    private val getChapters = Injekt.get<GetChaptersByMangaId>()
    private val update = Injekt.get<UpdateMangaFromRemote>()
    private val updateManga = Injekt.get<UpdateManga>()
    private val toLocal = Injekt.get<NetworkToLocalManga>()
    private val migrate = Injekt.get<MigrateMangaUseCase>()
    private val coverCache = Injekt.get<CoverCache>()

    /** Local files and merged entries have no site of their own to fail. */
    suspend fun library(): List<Manga> = getFavorites.await()
        .filter { it.source != LocalSource.ID && it.source != exh.source.MERGED_SOURCE_ID }

    /**
     * Asks every entry's source for it again, which also repairs cover addresses that have moved. One entry at a
     * time per source, so that no site is flooded.
     */
    suspend fun scan(library: List<Manga>, onChecked: (Checked) -> Unit) = coroutineScope {
        val sites = Semaphore(PARALLEL_SOURCES)
        library.groupBy { it.source }.values.map { entries ->
            async { sites.withPermit { entries.forEach { onChecked(check(it)) } } }
        }.awaitAll()
        Unit
    }

    private suspend fun check(manga: Manga): Checked {
        if (sources.get(manga.source) == null) return Checked(manga, Health.NO_SOURCE)
        val loaded = guarded {
            update(manga, fetchDetails = true, fetchChapters = true, manualFetch = true).getOrThrow()
        } != null
        val fresh = getManga.await(manga.id) ?: manga
        return when {
            !loaded || getChapters.await(manga.id).isEmpty() -> Checked(fresh, Health.NOT_LOADING)
            !coverLoads(fresh) -> Checked(fresh, Health.NO_COVER)
            else -> Checked(fresh, Health.FINE)
        }
    }

    private suspend fun coverLoads(manga: Manga): Boolean = guarded {
        val request = ImageRequest.Builder(context).data(manga).memoryCachePolicy(CachePolicy.DISABLED).build()
        context.imageLoader.execute(request) is SuccessResult
    } == true

    /**
     * Where to look: the sources the user chose for migration, else pinned ones, those the working entries come
     * from and the most reliable. Never one that just failed for most of its entries.
     */
    fun searchSources(checked: List<Checked>): List<CatalogueSource> {
        val dead = checked.groupBy { it.manga.source }
            .filterValues { all -> all.count { it.health == Health.NOT_LOADING } * 2 > all.size }
            .keys
        val disabled = preferences.disabledSources.get()
        val languages = preferences.enabledLanguages.get() + "all"
        val chosen = preferences.migrationSources.get()
        val ids = chosen.ifEmpty {
            val pinned = preferences.pinnedSources.get().mapNotNull { it.toLongOrNull() }
            val used = checked.filter { it.health == Health.FINE }.groupingBy { it.manga.source }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key }
            val ranks = SourceRank.load()
            val reliable = ranks.keys.sortedByDescending { SourceRank.score(ranks[it]) }
            pinned + used + reliable + SourceRank.WELL_STOCKED.mapNotNull { name ->
                sources.getVisibleOnlineSources().firstOrNull { it.name == name && it.lang in languages }?.id
            }
        }
        return ids.distinct()
            .filter { it !in dead && it.toString() !in disabled }
            .mapNotNull { sources.get(it) as? CatalogueSource }
            .take(SEARCHED)
    }

    /**
     * Moves [manga] to the source that has the same title and gets furthest, if that is at least as far as now.
     * Chapters read, categories and the rest go along, as in any migration.
     */
    suspend fun replace(manga: Manga, targets: List<CatalogueSource>): String? {
        val current = reach(manga.id)
        val found = search(manga, targets) { source, result ->
            val local = toLocal(result.toDomainManga(source.id))
            update(local, fetchChapters = true).getOrThrow()
            (local to source.name) to reach(local.id)
        }
        val (target, sourceName) = Replacement.best(found, current) ?: return null
        return guarded {
            migrate(manga, target, replace = true)
            sourceName
        }
    }

    /** For an entry that reads fine but has no picture: takes the cover the same title has elsewhere. */
    suspend fun borrowCover(manga: Manga, targets: List<CatalogueSource>): String? {
        for (source in targets.filterIsInstance<HttpSource>().filter { it.id != manga.source }) {
            val done = guarded {
                val match = source.getSearchManga(1, manga.ogTitle, source.getFilterList()).mangas
                    .firstOrNull { Replacement.sameTitle(it.title, manga.ogTitle) }
                val url = match?.thumbnail_url ?: return@guarded null
                source.client.newCall(GET(url, source.headers)).awaitSuccess().use { response ->
                    coverCache.setCustomCoverToCache(manga, response.body.byteStream())
                }
                updateManga.awaitUpdateCoverLastModified(manga.id)
                source.name
            }
            if (done != null) return done
        }
        return null
    }

    private suspend fun <T> search(
        manga: Manga,
        targets: List<CatalogueSource>,
        load: suspend (CatalogueSource, eu.kanade.tachiyomi.source.model.SManga) -> Pair<T, Reach>,
    ): List<Pair<T, Reach>> = coroutineScope {
        val at = Semaphore(PARALLEL_SOURCES)
        targets.filter { it.id != manga.source }.map { source ->
            async {
                at.withPermit {
                    guarded {
                        source.getSearchManga(1, manga.ogTitle, source.getFilterList()).mangas
                            .firstOrNull { Replacement.sameTitle(it.title, manga.ogTitle) }
                            ?.let { load(source, it) }
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun reach(mangaId: Long): Reach {
        val chapters = getChapters.await(mangaId)
        return Reach(chapters.size, chapters.maxOfOrNull { it.chapterNumber })
    }

    /** One broken or slow site must not stop the rest. */
    private suspend fun <T> guarded(block: suspend () -> T): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        null
    }

    private companion object {
        const val PARALLEL_SOURCES = 4
        const val SEARCHED = 10
        const val TIMEOUT_MS = 30_000L
    }
}

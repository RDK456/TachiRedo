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

/** A fix waiting for approval: where from, how many chapters it has there (null for a cover), and doing it. */
class Proposal(val source: String, val chapters: Int?, val apply: suspend () -> Boolean)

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
    private val getTracks = Injekt.get<tachiyomi.domain.track.interactor.GetTracks>()

    /** Local files and merged entries have no site of their own to fail. */
    suspend fun library(): List<Manga> = getFavorites.await()
        .filter { it.source != LocalSource.ID && it.source != exh.source.MERGED_SOURCE_ID }

    /**
     * Asks sources for entries again, which also repairs cover addresses that have moved. One entry at a time per
     * source, so that no site is flooded. A quick scan stops asking a source once it has answered, and takes its
     * other entries as working when they have chapters and a cover here.
     */
    suspend fun scan(
        library: List<Manga>,
        full: Boolean,
        onStart: (Manga) -> Unit,
        onChecked: (Checked) -> Unit,
    ) = coroutineScope {
        val sites = Semaphore(PARALLEL_SOURCES)
        library.groupBy { it.source }.values.map { entries ->
            async {
                sites.withPermit {
                    var answers = false
                    entries.forEach { manga ->
                        onStart(manga)
                        val checked = if (answers && looksFine(manga)) Checked(manga, Health.FINE) else check(manga)
                        if (!full && checked.health == Health.FINE) answers = true
                        onChecked(checked)
                    }
                }
            }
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

    private suspend fun looksFine(manga: Manga) = getChapters.await(manga.id).isNotEmpty() && coverLoads(manga)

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

    /** Every name the entry goes by: its own, the ones its source listed, and the titles the tracking sites have for it. */
    private suspend fun namesOf(manga: Manga): List<String> {
        val tracked = runCatching { getTracks.await(manga.id).map { it.title } }.getOrDefault(emptyList())
        val own = Replacement.names(manga.ogTitle, manga.memo)
        return (own + tracked).distinctBy(Replacement::key).filter { Replacement.key(it).isNotEmpty() }
    }

    /** What could be done about a broken entry, for the user to approve. */
    suspend fun propose(entry: Checked, targets: List<CatalogueSource>): Proposal? =
        if (entry.health == Health.NO_COVER) {
            // The title's own page usually still shows its cover: that is tried first, other sources after
            val own = sources.get(entry.manga.source) as? HttpSource
            if (own != null) {
                Proposal(own.name, null) {
                    guarded { CoverFixer.fromPage(entry.manga) } == true || cover(entry.manga, targets)?.apply() == true
                }
            } else {
                cover(entry.manga, targets)
            }
        } else {
            // No source with every chapter: the picture may still be had from one that has the title
            move(entry.manga, targets, entry.health == Health.NOT_LOADING) ?: if (coverLoads(entry.manga)) null else cover(entry.manga, targets)
        }

    /**
     * Adds a title known only by name, from the source that has the most of it. Null when no source has a title of
     * exactly that name with chapters.
     */
    suspend fun add(title: String, targets: List<CatalogueSource>): Manga? {
        val found = search(listOf(title), listOf(title), targets) { source, result ->
            val local = toLocal(result.toDomainManga(source.id))
            update(local, fetchDetails = true, fetchChapters = true).getOrThrow()
            local to reach(local.id)
        }
        val manga = Replacement.best(found, Reach.of(emptyList())) ?: return null
        return manga.takeIf { updateManga.awaitUpdateFavorite(it.id, true) }
    }

    /**
     * A move to the source that has the same title and every chapter there is now. Chapters read, categories and
     * the rest go along, as in any migration.
     */
    private suspend fun move(manga: Manga, targets: List<CatalogueSource>, orNextBest: Boolean = false): Proposal? {
        val names = namesOf(manga)
        val found = search(Replacement.queries(names), names, targets.filter { it.id != manga.source }) { source, result ->
            val local = toLocal(result.toDomainManga(source.id))
            update(local, fetchChapters = true).getOrThrow()
            val reach = reach(local.id)
            Triple(local, source.name, reach.chapters) to reach
        }
        val now = reach(manga.id)
        // A source that no longer loads the title is left for the next best one, even with fewer chapters
        val (target, sourceName, chapters) = Replacement.best(found, now) ?: (if (orNextBest) Replacement.nextBest(found, now) else null) ?: return null
        return Proposal(sourceName, chapters) { guarded { migrate(manga, target, replace = true) } != null }
    }

    /** For an entry that reads fine but has no picture: the cover the same title has elsewhere. */
    suspend fun cover(manga: Manga, targets: List<CatalogueSource>): Proposal? {
        val names = namesOf(manga)
        for (source in targets.filterIsInstance<HttpSource>().filter { it.id != manga.source }) {
            val url = guarded { matching(source, Replacement.queries(names), names)?.thumbnail_url } ?: continue
            return Proposal(source.name, null) {
                guarded {
                    source.client.newCall(GET(url, source.headers)).awaitSuccess().use { response ->
                        coverCache.setCustomCoverToCache(manga, response.body.byteStream())
                    }
                    updateManga.awaitUpdateCoverLastModified(manga.id)
                } != null
            }
        }
        // No source has it: the web is asked
        val web = guarded { WebCover.find(names) } ?: return null
        return Proposal("the web", null) {
            guarded {
                Injekt.get<eu.kanade.tachiyomi.network.NetworkHelper>().client.newCall(GET(web)).awaitSuccess().use { response ->
                    coverCache.setCustomCoverToCache(manga, response.body.byteStream())
                }
                updateManga.awaitUpdateCoverLastModified(manga.id)
            } != null
        }
    }

    /**
     * The result that shares a name with [names]. Sites often name a title differently from the library, so when no
     * result matches by name, the first three results of the first two queries are opened and their other names checked.
     */
    private suspend fun matching(
        source: CatalogueSource,
        queries: List<String>,
        names: List<String>,
    ): eu.kanade.tachiyomi.source.model.SManga? {
        for ((n, query) in queries.withIndex()) {
            val results = source.getSearchManga(1, query, source.getFilterList()).mangas
            results.firstOrNull { Replacement.shareName(names, Replacement.names(it.title, it.memo)) }?.let { return it }
            if (n < 2) {
                for (candidate in results.take(3)) {
                    val details = runCatching { source.getMangaUpdate(candidate, emptyList(), fetchDetails = true, fetchChapters = false).manga }.getOrNull() ?: continue
                    if (Replacement.shareName(names, Replacement.names(candidate.title, details.memo))) {
                        return candidate.also { it.thumbnail_url = it.thumbnail_url ?: details.thumbnail_url }
                    }
                }
            }
        }
        return null
    }

    /** Asks each source under each of [queries] until a title that shares a name with [names] turns up. */
    private suspend fun <T> search(
        queries: List<String>,
        names: List<String>,
        targets: List<CatalogueSource>,
        load: suspend (CatalogueSource, eu.kanade.tachiyomi.source.model.SManga) -> Pair<T, Reach>,
    ): List<Pair<T, Reach>> = coroutineScope {
        val at = Semaphore(PARALLEL_SOURCES)
        targets.map { source ->
            async {
                at.withPermit {
                    guarded { matching(source, queries, names)?.let { load(source, it) } }
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun reach(mangaId: Long) = Reach.of(getChapters.await(mangaId).map { it.chapterNumber })

    /** One broken or slow site must not stop the rest. */
    private suspend fun <T> guarded(block: suspend () -> T): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        null
    }

    private companion object {
        const val PARALLEL_SOURCES = 3
        const val SEARCHED = 10
        const val TIMEOUT_MS = 30_000L
    }
}

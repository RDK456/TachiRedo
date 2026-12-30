package app.tachiredo.doctor

import android.app.Application
import app.tachiredo.reader.PageHash
import app.tachiredo.search.SourceRank
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.extension.ExtensionManager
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
class Proposal(val source: String, val chapters: Int?, val sure: Boolean = true, val apply: suspend () -> Boolean)

/** Finds library entries that no longer work, and puts them right. */
class LibraryDoctor {

    /** Told the name of each source as it is asked. */
    var onSearching: (String) -> Unit = {}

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

    private var dropped = emptySet<Long>()

    /** A dropped extension can still list chapters whose pages no longer open. */
    private suspend fun opens(manga: Manga): Boolean {
        val source = sources.get(manga.source) as? HttpSource ?: return true
        val chapter = getChapters.await(manga.id).firstOrNull() ?: return false
        return guarded { source.getPageList(chapter.toSChapter()).isNotEmpty() } == true
    }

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
        dropped = Injekt.get<ExtensionManager>().installedExtensionsFlow.value.droppedSources()
        library.groupBy { it.source }.values.map { entries ->
            async {
                sites.withPermit {
                    var answers = false
                    entries.forEach { manga ->
                        onStart(manga)
                        val checked = if (answers && manga.source !in dropped && looksFine(manga)) Checked(manga, Health.FINE) else check(manga)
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
            manga.source in dropped && !opens(fresh) -> Checked(fresh, Health.NOT_LOADING)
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
     * from and the most reliable, then other enabled ones, [MOST] in all. One that just failed for most of its entries comes
     * last. They are asked [SEARCHED] at a time, until one has the title.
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
        val others = sources.getVisibleOnlineSources().filter { it.lang in languages }.map { it.id }
        return (ids + others).distinct()
            .filter { it.toString() !in disabled }
            .sortedBy { it in dead }
            .mapNotNull { sources.get(it) as? CatalogueSource }
            // Hundreds of sites are built in: a title none of these has is left to the user
            .take(maxOf(chosen.size, MOST))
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
            // A source that is gone or broken: the next best one will do. Then, for the user to judge, a near name
            targets.chunked(SEARCHED).firstNotNullOfOrNull { move(entry.manga, it, orNextBest = true) }
                ?: move(entry.manga, targets.take(SEARCHED), orNextBest = true, loose = true)
                ?: if (coverLoads(entry.manga)) null else cover(entry.manga, targets)
        }

    /**
     * Adds a title known only by name, from the source that has the most of it. Null when no source has a title of
     * exactly that name with chapters.
     */
    suspend fun add(title: String, targets: List<CatalogueSource>): Manga? {
        val found = search(listOf(title), listOf(title), targets.take(SEARCHED)) { source, result ->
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
    private suspend fun move(
        manga: Manga,
        targets: List<CatalogueSource>,
        orNextBest: Boolean = false,
        loose: Boolean = false,
    ): Proposal? {
        val names = namesOf(manga)
        val found = search(Replacement.queries(names), names, targets.filter { it.id != manga.source }, loose) { source, result ->
            val local = toLocal(result.toDomainManga(source.id))
            update(local, fetchChapters = true).getOrThrow()
            val reach = reach(local.id)
            Triple(local, source.name, reach.chapters) to reach
        }
        val now = reach(manga.id)
        // A source that no longer loads the title is left for the next best one, even with fewer chapters
        val (target, sourceName, chapters) = Replacement.best(found, now) ?: (if (orNextBest) Replacement.nextBest(found, now) else null) ?: return null
        return Proposal(if (loose) "$sourceName as \"${target.title}\"" else sourceName, chapters, sure = !loose) {
            guarded {
                val readNumbers = getChapters.await(manga.id).filter { it.read }.map { it.chapterNumber }
                val offset = guarded { numberingOffset(manga, target) } ?: 0
                migrate(manga, target, replace = true)
                val moved = getManga.await(target.id)?.favorite == true
                if (moved && offset != 0) shiftReads(target.id, readNumbers, offset)
                moved
            } == true
        }
    }

    /** A page from the middle of a chapter, as a fingerprint of how it looks. */
    private suspend fun fingerprint(manga: Manga, chapter: tachiyomi.domain.chapter.model.Chapter): Long? = guarded {
        val source = sources.get(manga.source) as? eu.kanade.tachiyomi.source.online.HttpSource ?: return@guarded null
        val pages = source.getPageList(chapter.toSChapter())
        val page = pages.getOrNull(pages.size / 2) ?: return@guarded null
        if (page.imageUrl.isNullOrEmpty()) page.imageUrl = source.getImageUrl(page)
        source.getImage(page).use { PageHash.ofBytes(it.body.bytes()) }
    }

    /**
     * How far the new source counts from the old one: 1 when its chapter 11 is our chapter 10. Decided by looking at
     * one chapter that was read and its neighbours there; 0 when the pictures do not say.
     */
    private suspend fun numberingOffset(manga: Manga, target: Manga): Int {
        val mine = getChapters.await(manga.id)
        val theirs = getChapters.await(target.id)
        val anchor = mine.filter { it.read && it.chapterNumber >= 1 }.sortedBy { it.chapterNumber }
            .let { it.getOrNull(it.size / 2) } ?: return 0
        val ours = fingerprint(manga, anchor) ?: return 0
        val found = mutableMapOf<Int, Long>()
        for (offset in listOf(0, 1, -1, 2, -2)) {
            val candidate = theirs.firstOrNull { it.chapterNumber.toInt() == anchor.chapterNumber.toInt() + offset } ?: continue
            val hash = fingerprint(target, candidate) ?: continue
            found[offset] = hash
            if (PageHash.distance(ours, hash) <= 4) break
        }
        val (offset, hash) = found.minByOrNull { (o, h) -> PageHash.distance(ours, h) * 16 + kotlin.math.abs(o) } ?: return 0
        return if (PageHash.distance(ours, hash) <= 10) offset else 0
    }

    /** The read marks follow the pictures: what was read as chapter n is chapter n + [offset] on the new source. */
    private suspend fun shiftReads(mangaId: Long, readNumbers: List<Double>, offset: Int) {
        val shifted = readNumbers.map { it.toInt() + offset }.toSet()
        Injekt.get<tachiyomi.domain.chapter.interactor.UpdateChapter>().awaitAll(
            getChapters.await(mangaId).map {
                tachiyomi.domain.chapter.model.ChapterUpdate(id = it.id, read = it.chapterNumber.toInt() in shifted)
            },
        )
    }

    /** For an entry that reads fine but has no picture: the cover the same title has elsewhere. */
    suspend fun cover(manga: Manga, targets: List<CatalogueSource>): Proposal? {
        val names = namesOf(manga)
        for (source in targets.take(SEARCHED).filterIsInstance<HttpSource>().filter { it.id != manga.source }) {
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
        loose: Boolean = false,
    ): eu.kanade.tachiyomi.source.model.SManga? {
        for ((n, query) in queries.withIndex()) {
            val results = source.getSearchManga(1, query, source.getFilterList()).mangas
            results.firstOrNull { Replacement.shareName(names, Replacement.names(it.title, it.memo)) }?.let { return it }
            if (loose) {
                results.firstOrNull { Replacement.looksLike(names, Replacement.names(it.title, it.memo)) }?.let { return it }
            } else if (n < 2) {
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
        loose: Boolean = false,
        load: suspend (CatalogueSource, eu.kanade.tachiyomi.source.model.SManga) -> Pair<T, Reach>,
    ): List<Pair<T, Reach>> = coroutineScope {
        val at = Semaphore(PARALLEL_SOURCES)
        targets.map { source ->
            async {
                at.withPermit {
                    onSearching(source.name)
                    guarded { matching(source, queries, names, loose)?.let { load(source, it) } }
                }
            }
        }.awaitAll().filterNotNull()
    }

    /**
     * The same chapter elsewhere, for comparing: other groups' releases on the title's own source, then the same
     * title on other sources. [onFound] is called as each one turns up.
     */
    suspend fun sameChapter(
        manga: Manga,
        chapterUrl: String,
        number: Double,
        onFound: (String, eu.kanade.tachiyomi.source.online.HttpSource, eu.kanade.tachiyomi.source.model.SChapter) -> Unit,
    ) = coroutineScope {
        val names = namesOf(manga)
        val own = listOfNotNull(sources.get(manga.source) as? CatalogueSource)
        val at = Semaphore(PARALLEL_SOURCES)
        (own + searchSources(emptyList()).take(SEARCHED)).distinctBy { it.id }.map { source ->
            async {
                at.withPermit {
                    guarded {
                        val http = source as? eu.kanade.tachiyomi.source.online.HttpSource ?: return@guarded
                        val found = if (source.id == manga.source) manga.toSManga() else matching(source, names.take(3), names) ?: return@guarded
                        source.getMangaUpdate(found, emptyList(), fetchDetails = false, fetchChapters = true).chapters
                            .filter { it.url != chapterUrl }
                            .filter {
                                tachiyomi.domain.chapter.service.ChapterRecognition
                                    .parseChapterNumber(found.title, it.name, it.chapter_number.toDouble()) == number
                            }
                            .take(3)
                            .forEach { onFound(listOfNotNull(source.name, it.scanlator?.ifBlank { null }).joinToString(" · "), http, it) }
                    }
                }
            }
        }.awaitAll()
        Unit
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
        const val MOST = 30
        const val TIMEOUT_MS = 30_000L
    }
}

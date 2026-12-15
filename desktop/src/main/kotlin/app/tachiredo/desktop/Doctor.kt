package app.tachiredo.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import kotlin.coroutines.cancellation.CancellationException

/** What a title has: how many chapters, which whole chapter numbers, and the highest number. */
data class Reach(val chapters: Int, val numbers: Set<Int>, val latest: Double?) {
    companion object {
        /** A negative number means unknown. */
        fun of(all: List<Double>): Reach {
            val known = all.filter { it >= 0 }
            return Reach(all.size, known.mapTo(HashSet()) { it.toInt() }, known.maxOrNull())
        }
    }
}

object Replacement {
    /** Spaces, punctuation and case differ between sites; letters and digits do not. */
    fun key(title: String) = title.filter(Char::isLetterOrDigit).lowercase()

    fun sameTitle(a: String, b: String) = key(a).let { it.isNotEmpty() && it == key(b) }

    /** Whether [candidate] misses nothing that [current] has. Nothing with no chapters is good enough. */
    fun reaches(candidate: Reach, current: Reach): Boolean {
        if (candidate.chapters == 0) return false
        if (current.numbers.isEmpty() || candidate.numbers.isEmpty()) return candidate.chapters >= current.chapters
        return candidate.numbers.containsAll(current.numbers) && candidate.latest!! >= current.latest!!
    }

    /** The complete candidate with the most chapters, the earlier one winning a tie; null if none is complete. */
    fun <T> best(candidates: List<Pair<T, Reach>>, current: Reach): T? = candidates
        .filter { reaches(it.second, current) }
        .maxWithOrNull(
            compareBy<Pair<T, Reach>> { it.second.numbers.size }
                .thenBy { it.second.latest ?: 0.0 }
                .thenBy { it.second.chapters }
                .thenByDescending { candidates.indexOf(it) },
        )?.first
}

enum class Health { FINE, NO_SOURCE, NOT_LOADING, NO_COVER }

class Checked(val entry: Entry, val health: Health)

/** A fix waiting for approval: where it comes from, how many chapters it has there (null for a cover), and doing it. */
class Proposal(val source: String, val chapters: Int?, val apply: (Store) -> Unit)

/** Finds library titles that no longer work, and offers to put them right. */
object Doctor {
    private const val TIMEOUT_MS = 30_000L
    private val WELL_STOCKED = listOf("Weeb Central", "ComicK", "MangaBuddy", "MangaKatana")

    private suspend fun <T> guarded(block: suspend () -> T): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        null
    }

    private suspend fun coverLoads(entry: Entry): Boolean = guarded {
        val url = entry.cover ?: return@guarded false
        val request = Request.Builder().url(url).header(SOURCE_HEADER, entry.source).build()
        withContext(Dispatchers.IO) { Sources.httpClient.newCall(request).execute().use { it.isSuccessful } }
    } == true

    private suspend fun check(entry: Entry): Checked {
        if (Sources.named(entry.source) == null) return Checked(entry, Health.NO_SOURCE)
        val manga = guarded { details(entry) }
        return when {
            manga == null || manga.chapters.isNullOrEmpty() -> Checked(entry, Health.NOT_LOADING)
            !coverLoads(entry.copy(cover = manga.coverUrl ?: entry.cover)) -> Checked(entry, Health.NO_COVER)
            else -> Checked(entry, Health.FINE)
        }
    }

    /**
     * Asks each source about its titles, one at a time per source so that no site is flooded. A quick scan stops
     * asking a source once it has answered and takes its other titles as working.
     */
    suspend fun scan(library: List<Entry>, full: Boolean, onChecked: (Checked) -> Unit) = coroutineScope {
        val sites = Semaphore(8)
        library.groupBy { it.source }.values.map { entries ->
            async {
                sites.withPermit {
                    var answers = false
                    entries.forEach { entry ->
                        val checked = if (answers) Checked(entry, Health.FINE) else check(entry)
                        if (!full && checked.health == Health.FINE) answers = true
                        onChecked(checked)
                    }
                }
            }
        }.awaitAll()
        Unit
    }

    /** Where to look: the sources whose titles work, then the well-stocked ones; never one that failed for most. */
    fun targets(checked: List<Checked>): List<String> {
        val dead = checked.groupBy { it.entry.source }
            .filterValues { all -> all.count { it.health == Health.NOT_LOADING } * 2 > all.size }.keys
        val used = checked.filter { it.health == Health.FINE }.groupingBy { it.entry.source }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
        val stocked = listOf("MANGADEX") + WELL_STOCKED.mapNotNull { w -> Sources.all.firstOrNull { it.title.equals(w, true) }?.name }
        return (used + stocked).distinct().filter { it !in dead && Sources.named(it) != null }.take(10)
    }

    private fun reach(manga: org.koitharu.kotatsu.parsers.model.Manga) =
        Reach.of(manga.chapters.orEmpty().map { it.number.toDouble().let { n -> if (n.isNaN()) -1.0 else n } })

    private suspend fun search(title: String, from: List<String>) = coroutineScope {
        val gate = Semaphore(8)
        from.map { name ->
            async {
                gate.withPermit {
                    guarded {
                        val source = Sources.named(name)!!
                        val parser = Sources.parser(source)
                        val order = parser.availableSortOrders.first()
                        val hit = parser.getList(0, order, MangaListFilter(query = title)).firstOrNull { Replacement.sameTitle(it.title, title) }
                        hit?.let { parser.getDetails(it) }
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    /** A move to the source that has the same title and every chapter there is now; null when none does. */
    suspend fun propose(checked: Checked, targets: List<String>): Proposal? {
        val entry = checked.entry
        if (checked.health == Health.NO_COVER) {
            val url = search(entry.title, targets.filter { it != entry.source }).firstNotNullOfOrNull { it.coverUrl } ?: return null
            return Proposal("another source", null) { store -> store.put(store.get(entry).copy(cover = url)) }
        }
        val current = guarded { details(entry) }?.let(::reach) ?: Reach.of(emptyList())
        val found = search(entry.title, targets.filter { it != entry.source }).map { it to reach(it) }
        val target = Replacement.best(found, current) ?: return null
        return Proposal(target.source.name, reach(target).chapters) { store -> move(store, entry, target) }
    }

    /** The new title takes over what the old one had: chapters read (matched by whole number), categories, trackers. */
    private fun move(store: Store, entry: Entry, target: org.koitharu.kotatsu.parsers.model.Manga) {
        val old = store.get(entry)
        val oldChapters = runCatching { kotlinx.coroutines.runBlocking { details(old) } }.getOrNull()?.chapters.orEmpty()
        val readNumbers = oldChapters.filter { it.url in old.read }.map { it.number.toInt() }.toSet()
        val read = target.chapters.orEmpty().filter { it.number.toInt() in readNumbers }.map { it.url }.toSet()
        val fresh = target.toEntry().copy(
            saved = true, read = read, lastChapter = null, lastReadAt = old.lastReadAt,
            categories = old.categories, tracks = old.tracks, genres = old.genres, tracked = old.tracked,
        )
        // The old one stays, marked, so that the phone's file does not bring it back
        store.replace(store.entries.filter { it.key != old.key && it.key != fresh.key } + old.copy(saved = false, moved = true) + fresh)
    }
}

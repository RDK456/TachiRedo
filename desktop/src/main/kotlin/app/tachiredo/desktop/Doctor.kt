package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
    /** The names a title goes by: its own first, then the alternatives its source listed. */
    fun names(title: String, alternatives: Collection<String>): List<String> {
        val own = listOf(title) + alternatives
        return (own + own.flatMap(::variants)).distinctBy(::key).filter { key(it).isNotEmpty() }
    }

    /** Other spellings of a name: without a bracketed year or tag, "(2022)", and without a leading "The". */
    private fun variants(name: String): List<String> {
        val untagged = name.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").trim()
        val bare = untagged.replace(Regex("^(the|a|an)\\s+", RegexOption.IGNORE_CASE), "").trim()
        return listOfNotNull(untagged.takeIf { it != name }, bare.takeIf { it != name })
    }


    /** Whether two lists of names share one. An alternative name needs five letters or digits: "Wolf" names many series. */
    fun shareName(a: List<String>, b: List<String>): Boolean {
        fun keys(all: List<String>) = all.mapIndexedNotNull { i, n -> key(n).takeIf { i == 0 || it.length >= 5 } }.toSet()
        return keys(a).any { it in keys(b) }
    }

    /** What to ask a site: every name, and the first three words of the long ones (sites cut or reword titles). */
    fun queries(names: List<String>): List<String> = names.flatMap { n ->
        val words = n.trim().split(Regex("\\s+"))
        listOfNotNull(n, words.take(3).joinToString(" ").takeIf { words.size > 3 })
    }.distinctBy(::key).take(6)

    /** Nearly the same name, at most one letter in seven apart. Only offered for the user to tick. */
    fun looksLike(names: List<String>, other: List<String>): Boolean = names.any { n ->
        val a = key(n)
        a.length >= 8 && other.any { o -> key(o).let { b -> b.length >= 8 && distance(a, b) * 100 <= maxOf(a.length, b.length) * 15 } }
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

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

    /**
     * For a title whose own source no longer loads, when no source has every chapter: the one sharing the most whole
     * chapter numbers with it, then the highest, then the most chapters. Something unrelated by numbers is not taken.
     */
    fun <T> nextBest(candidates: List<Pair<T, Reach>>, current: Reach): T? = candidates
        .filter { it.second.chapters > 0 }
        .filter { current.numbers.isEmpty() || it.second.numbers.isEmpty() || it.second.numbers.any { n -> n in current.numbers } }
        .maxWithOrNull(
            compareBy<Pair<T, Reach>> { it.second.numbers.count { n -> n in current.numbers } }
                .thenBy { it.second.latest ?: 0.0 }
                .thenBy { it.second.chapters }
                .thenByDescending { candidates.indexOf(it) },
        )?.first
}

/** The last place for a picture: a public manga database (AniList), asked under every name the title goes by. */
object WebCover {
    private const val QUERY = "query(\$s:String){Page(perPage:6){media(search:\$s,type:MANGA){title{romaji english native} synonyms coverImage{extraLarge large}}}}"

/** A picture for the title known by [names]. */
    suspend fun find(names: List<String>): String? {
        val cover = match(names)?.second?.get("coverImage") as? kotlinx.serialization.json.JsonObject ?: return null
        return (cover["extraLarge"] ?: cover["large"])?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
    }

    /** The other names (romaji, native, synonyms) the database has for the title known by [names]. */
    /** Other names of the title. Kept in a file once found, so search and tracking ask the web once per title. */
    suspend fun aliases(names: List<String>): List<String> {
        val key = names.firstOrNull()?.let(Replacement::key)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        known[key]?.let { return it }
        val found = match(names)?.first.orEmpty()
        if (found.isNotEmpty()) synchronized(known) {
            known[key] = found
            runCatching { file.parentFile.mkdirs(); file.writeText(kotlinx.serialization.json.Json.encodeToString(serializer, known.toMap())) }
        }
        return found
    }

    private val file get() = java.io.File(Store.dataDir(), "aliases.json")
    private val serializer = kotlinx.serialization.builtins.MapSerializer(kotlinx.serialization.serializer<String>(), kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()))
    private val known by lazy {
        java.util.concurrent.ConcurrentHashMap(runCatching { kotlinx.serialization.json.Json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyMap()))
    }

    private suspend fun match(names: List<String>): Pair<List<String>, kotlinx.serialization.json.JsonObject>? = withContext(Dispatchers.IO) {
        for (query in Replacement.queries(names).take(3)) {
            val body = kotlinx.serialization.json.buildJsonObject {
                put("query", kotlinx.serialization.json.JsonPrimitive(QUERY))
                put("variables", kotlinx.serialization.json.buildJsonObject { put("s", kotlinx.serialization.json.JsonPrimitive(query)) })
            }.toString().let { okhttp3.RequestBody.create("application/json".toMediaType(), it) }
            val text = runCatching {
                Sources.httpClient.newCall(Request.Builder().url("https://graphql.anilist.co").post(body).build()).execute().use { if (it.isSuccessful) it.body.string() else null }
            }.getOrNull() ?: continue
            val media = runCatching {
                kotlinx.serialization.json.Json.parseToJsonElement(text).jsonObject["data"]?.jsonObject?.get("Page")?.jsonObject?.get("media")?.jsonArray
            }.getOrNull().orEmpty()
            for (m in media) {
                val o = m.jsonObject
                val titles = o["title"]?.jsonObject?.values?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }.orEmpty() +
                    o["synonyms"]?.jsonArray?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }.orEmpty()
                if (!Replacement.shareName(names, titles)) continue
                return@withContext titles to o
            }
        }
        null
    }
}

enum class Health { FINE, NO_SOURCE, NOT_LOADING, NO_COVER }

/** [names] are what the title is called on its own source, found while checking it. */
class Checked(val entry: Entry, val health: Health, val names: List<String> = Replacement.names(entry.title, entry.tracks.map { it.title }))

/** A fix waiting for approval: where it comes from, how many chapters it has there (null for a cover), and doing it. */
class Proposal(val source: String, val chapters: Int?, val sure: Boolean = true, val apply: (Store) -> Unit)

/** Finds library titles that no longer work, and offers to put them right. */
object Doctor {
    private var serverUp = false
    private var deadServer = emptySet<String>()

    /** The titles the next scan is limited to, set by a message that names them. */
    var only: Set<String>? = null

    private const val TIMEOUT_MS = 30_000L

    /** The source asked last, shown while fixes are looked for. */
    var searching by androidx.compose.runtime.mutableStateOf("")
    internal val WELL_STOCKED = listOf("Weeb Central", "ComicK", "MangaBuddy", "MangaKatana")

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

    suspend fun checkOne(entry: Entry) = check(entry)

    /** Where to look for one title: the sources the library uses, then the well-stocked ones. */
    fun targetsFor(library: List<Entry>): List<String> {
        val used = library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val stocked = listOf("MANGADEX") + WELL_STOCKED.mapNotNull { w -> Sources.all.firstOrNull { it.title.equals(w, true) }?.name }
        return (used + stocked).distinct().filter { Sources.named(it) != null }.take(10) + serverTargets()
    }

    private suspend fun check(entry: Entry): Checked {
        if (Suwayomi.isServerSource(entry.source)) {
            // Without its engine nothing can be said about an extension title
            if (!serverUp) return Checked(entry, Health.FINE)
            if (entry.source in deadServer) return Checked(entry, Health.NOT_LOADING, Replacement.names(entry.title, entry.tracks.map { it.title }))
        } else if (Sources.named(entry.source) == null) {
            return Checked(entry, Health.NO_SOURCE)
        }
        var manga = guarded { details(entry) }
        if (manga == null && Heal.tryHeal(entry.source) != null) manga = guarded { details(entry) }
        val names = Replacement.names(entry.title, manga?.altTitles.orEmpty() + entry.tracks.map { it.title })
        return when {
            manga == null || manga.chapters.isNullOrEmpty() -> Checked(entry, Health.NOT_LOADING, names)
            !coverLoads(entry.copy(cover = manga.coverUrl ?: entry.cover)) -> Checked(entry, Health.NO_COVER, names)
            else -> Checked(entry, Health.FINE, names)
        }
    }

    /**
     * Asks each source about its titles, one at a time per source so that no site is flooded. A quick scan stops
     * asking a source once it has answered and takes its other titles as working.
     */
    suspend fun scan(library: List<Entry>, full: Boolean, onChecked: (Checked) -> Unit) = coroutineScope {
        val sites = Semaphore(3)
        serverUp = library.any { Suwayomi.isServerSource(it.source) } && guarded { Suwayomi.loadSources() } != null
        deadServer = if (serverUp) guarded { Suwayomi.deadSources(library) }.orEmpty() else emptySet()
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
    /** The server's English sources, when one is connected: Mihon extensions the PC itself cannot run. */
    private fun serverTargets() = Suwayomi.sources.filter { it.lang == "en" && !it.nsfw }.take(8).map { SERVER_SOURCE + it.id }

    /** Titles the user wants left out of scans. */
    fun skipped(): Set<String> = Options["scan_skip", ""].split('\n').filter { it.isNotEmpty() }.toSet()

    fun skip(key: String, on: Boolean) = Options.set("scan_skip", (if (on) skipped() + key else skipped() - key).joinToString("\n"))

    fun targets(checked: List<Checked>): List<String> {
        val dead = checked.groupBy { it.entry.source }
            .filterValues { all -> all.count { it.health == Health.NOT_LOADING } * 2 > all.size }.keys
        val used = checked.filter { it.health == Health.FINE }.groupingBy { it.entry.source }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
        val stocked = listOf("MANGADEX") + WELL_STOCKED.mapNotNull { w -> Sources.all.firstOrNull { it.title.equals(w, true) }?.name }
        // A source that failed for most of its titles is asked last, not left out
        return (used + stocked).distinct().filter { Sources.named(it) != null }.sortedBy { it in dead }.take(12) + serverTargets()
    }

    private fun reach(manga: org.koitharu.kotatsu.parsers.model.Manga) =
        Reach.of(manga.chapters.orEmpty().map { it.number.toDouble().let { n -> if (n.isNaN()) -1.0 else n } })

    /** The same, for an extension source on the server: its titles keep the extension's own address. */
    private suspend fun serverSearch(names: List<String>, source: String): org.koitharu.kotatsu.parsers.model.Manga? {
        for (query in Replacement.queries(names)) {
            val hit = Suwayomi.list(source, latest = false, query = query)
                .firstOrNull { Replacement.shareName(names, Replacement.names(it.title, it.altTitles)) } ?: continue
            return Suwayomi.details(Entry(source, hit.url, hit.title))
        }
        return null
    }

    /** Each source is asked under each name until a title that shares a name turns up. */
    private suspend fun search(names: List<String>, from: List<String>, loose: Boolean = false) = coroutineScope {
        val gate = Semaphore(3)
        from.map { name ->
            async {
                gate.withPermit {
                    if (Suwayomi.isServerSource(name)) return@withPermit guarded { serverSearch(names, name) }
                    guarded {
                        val source = Sources.named(name)!!
                        searching = source.title
                        val parser = Sources.parser(source)
                        val order = parser.availableSortOrders.first()
                        var verified: org.koitharu.kotatsu.parsers.model.Manga? = null
                        for ((n, query) in Replacement.queries(names).withIndex()) {
                            val results = parser.getList(0, order, MangaListFilter(query = query))
                            val byName = results.firstOrNull { Replacement.shareName(names, Replacement.names(it.title, it.altTitles)) }
                            if (byName != null) { verified = parser.getDetails(byName); break }
                            if (loose) {
                                val near = results.firstOrNull { Replacement.looksLike(names, Replacement.names(it.title, it.altTitles)) }
                                if (near != null) { verified = parser.getDetails(near); break }
                                continue
                            }
                            // Sites name a title differently: the first two results are opened and their other names checked
                            if (n < 2) {
                                verified = results.take(3).firstNotNullOfOrNull { c ->
                                    runCatching { parser.getDetails(c) }.getOrNull()
                                        ?.takeIf { Replacement.shareName(names, Replacement.names(it.title, it.altTitles)) }
                                }
                                if (verified != null) break
                            }
                        }
                        verified
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    /** A move to the source that has the same title and every chapter there is now; null when none does. */
    suspend fun propose(checked: Checked, targets: List<String>): Proposal? {
        val entry = checked.entry
        if (checked.health == Health.NO_COVER) {
            val found = search(checked.names, targets.filter { it != entry.source }).firstOrNull { it.coverUrl != null }
            if (found != null) return Proposal(found.source.name, null) { store ->
                store.put(store.get(entry).copy(cover = found.coverUrl))
                Log.add("Cover fixed", entry.title, "taken from ${found.source.name}")
            }
            val web = WebCover.find(checked.names) ?: return null
            return Proposal("the web", null) { store ->
                store.put(store.get(entry).copy(cover = web))
                Log.add("Cover fixed", entry.title, "found on the web")
            }
        }
        val current = guarded { details(entry) }?.let(::reach) ?: Reach.of(emptyList())
        val found = search(checked.names, targets.filter { it != entry.source }).map { it to reach(it) }
        // A source that is gone or broken is left for the next best one, even with fewer chapters
        var sure = true
        fun nearest(near: List<Pair<org.koitharu.kotatsu.parsers.model.Manga, Reach>>) =
            (Replacement.best(near, current) ?: Replacement.nextBest(near, current))?.also { sure = false }
        val target = Replacement.best(found, current) ?: Replacement.nextBest(found, current)
            ?: nearest(search(checked.names, targets.filter { it != entry.source }, loose = true).map { it to reach(it) })
            ?: run {
            // No source with every chapter: the picture may still be had from one that has the title
            if (entry.cover != null && coverLoads(entry)) return null
            val picture = search(checked.names, targets.filter { it != entry.source }).firstOrNull { it.coverUrl != null }
            if (picture != null) return Proposal(picture.source.name, null) { store ->
                store.put(store.get(entry).copy(cover = picture.coverUrl))
                Log.add("Cover fixed", entry.title, "taken from ${picture.source.name}")
            }
            val web = WebCover.find(checked.names) ?: return null
            return Proposal("the web", null) { store ->
                store.put(store.get(entry).copy(cover = web))
                Log.add("Cover fixed", entry.title, "found on the web")
            }
        }
        val from = if (sure) target.source.name else "${target.source.name} as \"${target.title}\""
        return Proposal(from, reach(target).chapters, sure) { store ->
            move(store, entry, target)
            Log.add("Moved", entry.title, "to ${target.source.name} as \"${target.title}\", ${reach(target).chapters} chapters")
        }
    }

    /** Every source in [targets] that has this title, with its chapter count, for the user to pick one to move to. */
    suspend fun alternatives(entry: Entry, targets: List<String>): List<Pair<org.koitharu.kotatsu.parsers.model.Manga, Int>> =
        search(Replacement.names(entry.title, entry.tracks.map { it.title }), targets.filter { it != entry.source })
            .map { it to reach(it).chapters }

    /** The manual move: same as the automatic one, to the title the user chose. */
    fun migrate(store: Store, entry: Entry, target: org.koitharu.kotatsu.parsers.model.Manga) {
        move(store, entry, target)
        Log.add("Moved", entry.title, "to ${target.source.name} as \"${target.title}\", chosen by hand")
    }

    /** The new title takes over what the old one had: chapters read (matched by whole number), categories, trackers. */
    private fun move(store: Store, entry: Entry, target: org.koitharu.kotatsu.parsers.model.Manga) {
        val old = store.get(entry)
        val oldChapters = runCatching { kotlinx.coroutines.runBlocking { details(old) } }.getOrNull()?.chapters.orEmpty()
        // The other source may count chapters differently: one read chapter is compared by its pictures
        val offset = kotlinx.coroutines.runBlocking { numberingOffset(oldChapters, target.chapters.orEmpty(), old.read) }
        if (offset != 0) Log.add("Numbering", entry.title, "${target.source.name} counts $offset off; read marks were shifted to match")
        val readNumbers = oldChapters.filter { it.url in old.read }.map { it.number.toInt() + offset }.toSet()
        val read = target.chapters.orEmpty().filter { it.number.toInt() in readNumbers }.map { it.url }.toSet()
        val fresh = target.toEntry().copy(
            saved = true, read = read, lastChapter = null, lastReadAt = old.lastReadAt,
            categories = old.categories, tracks = old.tracks, genres = old.genres, tracked = old.tracked,
        )
        // The old one stays, marked, so that the phone's file does not bring it back
        store.replace(store.entries.filter { it.key != old.key && it.key != fresh.key } + old.copy(saved = false, moved = true) + fresh)
    }

    private val mended = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** A cover that would not load on screen is looked for at once. */
    suspend fun mendCover(store: Store, entry: Entry) {
        if (mended.merge(entry.key, 1, Int::plus)!! > 2) return
        val old = store.get(entry)
        val fresh = guarded { details(old) }
        val cover = if (fresh != null) {
            repairCover(old, fresh, targetsFor(store.entries)).cover
        } else {
            guarded { WebCover.find(Replacement.names(old.title, emptySet())) }
        }
        if (cover != null && cover != old.cover) withContext(Dispatchers.Main) { store.put(store.get(entry).copy(cover = cover)) }
    }

    /**
     * Run while the library is checked for updates: a cover address that has moved is taken from the fresh details, and
     * a cover that still fails is looked for on other sources under any of the title's names. Returns the entry as it
     * should now be kept.
     */
    suspend fun repairCover(entry: Entry, fresh: org.koitharu.kotatsu.parsers.model.Manga, targets: List<String>): Entry {
        if (entry.cover != null && coverLoads(entry)) return entry
        try {
            fresh.coverUrl?.takeIf { it != entry.cover }?.let { url ->
                if (coverLoads(entry.copy(cover = url))) {
                    Log.add("Cover fixed", entry.title, "the source's cover address had changed")
                    return entry.copy(cover = url)
                }
            }
            val names = Replacement.names(entry.title, fresh.altTitles)
            val other = search(names, targets.filter { it != entry.source }).firstOrNull { it.coverUrl != null }
            if (other != null) {
                Log.add("Cover fixed", entry.title, "taken from ${other.source.name}")
                return entry.copy(cover = other.coverUrl)
            }
            WebCover.find(names)?.let { url ->
                Log.add("Cover fixed", entry.title, "found on the web")
                return entry.copy(cover = url)
            }
            Log.add("Cover not fixed", entry.title, "no cover on its source, on others or on the web")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.add("Cover not fixed", entry.title, e.message.orEmpty())
        }
        return entry
    }
}

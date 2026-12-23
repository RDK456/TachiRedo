package app.tachiredo.doctor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One library title as the duplicate check sees it. */
class Candidate(
    val id: Long,
    val title: String,
    val names: List<String>,
    val sourceOk: Boolean,
    val chapters: Int,
    val read: Int,
    val categories: Set<Long>,
)

/** Titles that are the same series: [keep] has a working source and the most chapters, [drop] are the others. */
class DuplicateGroup(val keep: Candidate, val drop: List<Candidate>)

object Duplicates {
    /** Every name an entry goes by, own, alternative and tracker titles, counts: one shared name makes two titles one series. */
    fun groups(all: List<Candidate>): List<DuplicateGroup> {
        val parent = IntArray(all.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        val byName = HashMap<String, Int>()
        all.forEachIndexed { i, c ->
            // Short alternative names are too likely to clash by chance: only the main title may be short
            c.names.mapIndexedNotNull { n, name ->
                Replacement.key(name).takeIf { it.isNotEmpty() && (n == 0 || it.length >= 5) }
            }.toSet().forEach { key ->
                val seen = byName.putIfAbsent(key, i)
                if (seen != null) parent[find(i)] = find(seen)
            }
        }
        return all.indices.groupBy(::find).values.filter { it.size > 1 }.map { members ->
            val ranked = members.map { all[it] }.sortedWith(
                compareByDescending<Candidate> { it.sourceOk }.thenByDescending { it.chapters > 0 }
                    .thenByDescending { it.chapters }.thenByDescending { it.read }
                    .thenByDescending { it.categories.size },
            )
            DuplicateGroup(ranked.first(), ranked.drop(1))
        }.sortedBy { it.keep.title.lowercase() }
    }

    suspend fun load(onCount: (Int) -> Unit = {}): List<DuplicateGroup> {
        val sources = Injekt.get<SourceManager>()
        val tracks = Injekt.get<GetTracks>()
        val library = Injekt.get<GetLibraryManga>().await().filter { it.manga.favorite }
        onCount(library.size)
        return groups(
            library.map { entry ->
                val manga = entry.manga
                val tracked = runCatching { tracks.await(manga.id).map { it.title } }.getOrDefault(emptyList())
                Candidate(
                    manga.id,
                    manga.title,
                    (Replacement.names(manga.ogTitle, manga.memo) + tracked).distinctBy(Replacement::key),
                    sources.get(manga.source) != null,
                    entry.totalChapters.toInt(),
                    entry.readCount.toInt(),
                    entry.categories.toSet(),
                )
            },
        )
    }

    /** Chapters read on a copy that goes are marked read, by number, on the one that stays. */
    private suspend fun keepReads(keep: Long, gone: List<Long>) {
        val chapters = Injekt.get<GetChaptersByMangaId>()
        val read = gone.flatMap { chapters.await(it) }.filter { it.read && it.isRecognizedNumber }
            .mapTo(HashSet()) { it.chapterNumber }
        Injekt.get<UpdateChapter>().awaitAll(
            chapters.await(keep).filter { !it.read && it.chapterNumber in read }
                .map { ChapterUpdate(id = it.id, read = true) },
        )
    }

    /** Takes the extra titles out of the library (downloads stay); the one kept gets their categories. */
    suspend fun apply(groups: List<DuplicateGroup>, dropped: Set<Long>): Int {
        val update = Injekt.get<UpdateManga>()
        val setCategories = Injekt.get<SetMangaCategories>()
        var removed = 0
        groups.forEach { group ->
            val extra = group.drop.filter { it.id in dropped }
            if (extra.isEmpty()) return@forEach
            val merged = group.keep.categories + extra.flatMap { it.categories }
            if (merged != group.keep.categories) setCategories.await(group.keep.id, merged.toList())
            keepReads(group.keep.id, extra.map { it.id })
            extra.forEach { if (update.awaitUpdateFavorite(it.id, false)) removed++ }
        }
        return removed
    }
}

/** The same series twice in the library: the copy with a working source and the most chapters stays. */
class DuplicatesScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        var excluded by remember { mutableStateOf(emptySet<Long>()) }
        var message by remember { mutableStateOf<String?>(null) }
        var version by remember { mutableStateOf(0) }
        var total by remember { mutableStateOf(0) }
        val groups by produceState<List<DuplicateGroup>?>(null, version) {
            value = withIOContext { Duplicates.load { total = it } }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(title = "Duplicate titles", navigateUp = navigator::pop, scrollBehavior = scrollBehavior)
            },
        ) { padding ->
            LazyColumn(contentPadding = padding) {
                val found = groups
                if (found == null) {
                    item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                    return@LazyColumn
                }
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "The same series twice, found by its own name, its other names and the names on tracking " +
                                "sites, in every category. The copy with a working source and the most chapters stays; " +
                                "it gains the categories of the others. Downloads are not deleted.",
                        )
                        if (found.isEmpty()) {
                            Text(message ?: "No duplicates among $total titles.", Modifier.padding(top = 8.dp))
                        } else {
                            val chosen = found.flatMap { g -> g.drop.map { it.id } }.filter { it !in excluded }
                            Button(
                                enabled = chosen.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        val n = withIOContext { Duplicates.apply(found, chosen.toSet()) }
                                        message = "$n duplicate titles removed from the library."
                                        version++
                                    }
                                },
                                modifier = Modifier.padding(top = 8.dp),
                            ) { Text("Remove ${chosen.size} duplicates") }
                        }
                    }
                }
                items(found, key = { it.keep.id }) { group ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(
                            "Keep: ${group.keep.title} (${describe(group.keep)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        group.drop.forEach { d ->
                            val toggle = { excluded = if (d.id in excluded) excluded - d.id else excluded + d.id }
                            Row(
                                Modifier.fillMaxWidth().clickable(onClick = toggle),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Remove: ${d.title} (${describe(d)})", Modifier.weight(1f))
                                Checkbox(d.id !in excluded, { toggle() })
                            }
                        }
                    }
                }
            }
        }
    }

    private fun describe(c: Candidate) = (if (c.sourceOk) "source works" else "no source") +
        ", ${c.chapters} chapters, ${c.read} read"
}

package app.tachiredo.desktop

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** One library title as the duplicate check sees it. */
internal class Candidate(
    val key: String,
    val names: List<String>,
    val sourceOk: Boolean,
    val chapters: Int,
    val read: Int,
    val categories: Set<String>,
)

/** Titles that are the same series: [keep] is the one with a working source and the most chapters, [drop] the others. */
internal class DuplicateGroup(val keep: Candidate, val drop: List<Candidate>)

internal object Duplicates {
    /** Every name an entry goes by, own and alternative and tracker titles, counts: one shared name makes two titles one series. */
    fun groups(all: List<Candidate>): List<DuplicateGroup> {
        val parent = IntArray(all.size) { it }
        fun find(i: Int): Int { var x = i; while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x] }; return x }
        val byName = HashMap<String, Int>()
        all.forEachIndexed { i, c ->
            // Short alternative names are too likely to clash by chance: only the main title may be short
            c.names.mapIndexedNotNull { n, name -> Replacement.key(name).takeIf { it.isNotEmpty() && (n == 0 || it.length >= 5) } }.toSet().forEach { key ->
                val seen = byName.putIfAbsent(key, i)
                if (seen != null) parent[find(i)] = find(seen)
            }
        }
        return all.indices.groupBy(::find).values.filter { it.size > 1 }.map { members ->
            val ranked = members.map { all[it] }.sortedWith(
                compareByDescending<Candidate> { it.sourceOk }.thenByDescending { it.chapters > 0 }.thenByDescending { it.chapters }
                    .thenByDescending { it.read }.thenByDescending { it.categories.size },
            )
            DuplicateGroup(ranked.first(), ranked.drop(1))
        }.sortedBy { it.keep.names.firstOrNull()?.lowercase() }
    }

    fun candidates(entries: List<Entry>): List<Candidate> = entries.filter { it.saved }.map {
        Candidate(
            it.key,
            Replacement.names(it.title, it.tracks.map { t -> t.title }),
            !it.source.startsWith(PHONE_ONLY) && (Sources.named(it.source) != null || Suwayomi.isServerSource(it.source)),
            it.info?.chapters ?: 0,
            it.read.size,
            it.categories,
        )
    }

    /** Chapters read on a copy that goes are marked read, by number, on the one that stays. */
    suspend fun keepReads(store: Store, groups: List<DuplicateGroup>, dropped: Set<String>) {
        groups.forEach { group ->
            val byKey = store.entries.associateBy { it.key }
            val gone = group.drop.filter { it.key in dropped }.mapNotNull { byKey[it.key] }.filter { it.read.isNotEmpty() }
            val keep = byKey[group.keep.key] ?: return@forEach
            val numbers = HashSet<Float>()
            gone.forEach { old ->
                runCatching { details(old).chapters.orEmpty() }.getOrDefault(emptyList())
                    .filter { it.url in old.read && it.number > 0 }.forEach { numbers.add(it.number.toFloat()) }
            }
            if (numbers.isEmpty()) return@forEach
            val read = runCatching { details(keep).chapters.orEmpty() }.getOrDefault(emptyList())
                .filter { it.number.toFloat() in numbers }.map { it.url }
            val now = store.get(keep)
            store.put(now.copy(read = now.read + read))
        }
    }

    /** Takes the extra titles out of the library; the one kept gets their categories. Returns how many were removed. */
    fun apply(store: Store, groups: List<DuplicateGroup>, dropped: Set<String>): Int {
        val gone = groups.flatMap { g -> g.drop.filter { it.key in dropped } }
        val extra = groups.associate { g -> g.keep.key to g.drop.filter { it.key in dropped }.flatMap { it.categories }.toSet() }
        store.replace(
            store.entries.map {
                when {
                    gone.any { d -> d.key == it.key } -> it.copy(saved = false, removed = true)
                    extra[it.key].orEmpty().isNotEmpty() -> it.copy(categories = it.categories + extra.getValue(it.key))
                    else -> it
                }
            },
        )
        Log.add("Duplicates", "${gone.size} duplicate titles removed from the library", store.entries.filter { e -> gone.any { it.key == e.key } }.joinToString { it.title })
        return gone.size
    }
}

@Composable
internal fun DuplicatesPage(store: Store) {
    val groups = remember { Duplicates.groups(Duplicates.candidates(store.entries)) }
    val titles = remember { store.entries.associate { it.key to it } }
    val off = remember { mutableStateListOf<String>() }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val dropKeys = groups.flatMap { g -> g.drop.map { it.key } }.filter { it !in off }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Duplicate titles")
                Text("The same series twice, found by its own name, its other names and the names on tracking sites, in every category. The copy with a working source and the most chapters is kept; its categories gain those of the others.", style = MaterialTheme.typography.bodySmall)
                if (groups.isEmpty()) Text("No duplicates among ${store.entries.count { it.saved }} titles.")
                else Button(enabled = dropKeys.isNotEmpty() && message == null, onClick = {
                    val chosen = dropKeys.toSet()
                    message = "Removing..."
                    scope.launch {
                        withContext(Dispatchers.IO) { Duplicates.keepReads(store, groups, chosen) }
                        val n = Duplicates.apply(store, groups, chosen)
                        message = "$n duplicate titles removed from the library. Sync with phone sends this there."
                    }
                }) { Text("Remove ${dropKeys.size} duplicates") }
                message?.let { Text(it) }
            }
        }
        if (message == null) items(groups, key = { it.keep.key }) { g ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Keep: ${titles[g.keep.key]?.title}  (${describe(g.keep)})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                g.drop.forEach { d ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(d.key !in off, { if (it) off.remove(d.key) else off.add(d.key) })
                        Text("Remove: ${titles[d.key]?.title}  (${describe(d)})")
                    }
                }
            }
        }
    }
}

private fun describe(c: Candidate) = (if (c.sourceOk) "source works" else "no source") + ", ${c.chapters} chapters, ${c.read} read" +
    if (c.categories.isNotEmpty()) ", ${c.categories.joinToString()}" else ""

package app.tachiredo.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter

/** How often each source has answered lately. */
internal object SourceHealth {
    private const val WINDOW = 20

    /** [history] is one letter per try, newest last: 1 answered, 0 did not. */
    fun add(history: String, ok: Boolean) = (history + if (ok) "1" else "0").takeLast(WINDOW)

    fun percent(history: String): Int? = if (history.length < 3) null else history.count { it == '1' } * 100 / history.length

    @Synchronized
    fun record(source: String, ok: Boolean) = Options.set("health:$source", add(Options["health:$source", ""], ok))

    fun of(source: String): Int? = percent(Options["health:$source", ""])

    fun label(source: String): String = of(source)?.let { " · works $it%" }.orEmpty()
}

/** Shown when a title will not load: other sources that have it are looked for at once, and one press moves the title. */
@Composable
internal fun SourceDown(store: Store, entry: Entry, moved: () -> Unit) {
    if (!entry.saved) return
    val found by produceState<List<Pair<Manga, Int>>?>(null, entry.key) {
        value = withContext(Dispatchers.IO) { runCatching { Doctor.alternatives(entry, Doctor.targetsFor(store.entries)) }.getOrDefault(emptyList()) }
    }
    val list = found
    val automatic = list?.let { autoSwitchTarget(it, store.get(entry).read.size, Options["auto_switch", "off"] == "on") }
    androidx.compose.runtime.LaunchedEffect(automatic) {
        if (automatic != null) {
            withContext(Dispatchers.IO) { Doctor.migrate(store, entry, automatic) }
            moved()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            list == null -> Text("Looking for this title on other sources…", style = MaterialTheme.typography.bodySmall)
            list.isEmpty() -> Text("No other source has this title right now.", style = MaterialTheme.typography.bodySmall)
            else -> {
                Text("It is also here:")
                val scope = rememberCoroutineScope()
                var moving by remember { mutableStateOf(false) }
                list.take(5).forEach { (manga, count) ->
                    OutlinedButton(enabled = !moving, onClick = {
                        moving = true
                        scope.launch {
                            withContext(Dispatchers.IO) { Doctor.migrate(store, entry, manga) }
                            moved()
                        }
                    }) { Text("Move to ${manga.source.name} · $count chapters") }
                }
            }
        }
    }
}

/** The source to move to without asking: only when that is switched on, and only one with at least the chapters already read. */
internal fun <T> autoSwitchTarget(found: List<Pair<T, Int>>, read: Int, on: Boolean): T? =
    if (!on) null else found.filter { it.second > 0 && it.second >= read }.maxByOrNull { it.second }?.first

/** Whole chapter numbers that are absent between the first and the last. */
internal fun missingNumbers(numbers: List<Float>): List<Int> {
    val have = numbers.filter { it >= 1f }.map { it.toInt() }.toSet()
    if (have.size < 2) return emptyList()
    val span = have.min()..have.max()
    // Numbering by date or volume leaves huge holes that are not missing chapters
    if (span.last - span.first > have.size * 3) return emptyList()
    return span.filter { it !in have }
}

/** [list] without a second copy of any numbered chapter. */
internal fun withoutDuplicates(list: List<MangaChapter>): List<MangaChapter> {
    val seen = mutableSetOf<Float>()
    return list.filter { it.number <= 0f || seen.add(it.number) }
}

@Composable
internal fun FillGaps(store: Store, entry: Entry, chapters: List<MangaChapter>, add: (List<MangaChapter>) -> Unit) {
    val missing = remember(chapters) { missingNumbers(chapters.map { it.number }) }
    if (missing.isEmpty()) return
    val scope = rememberCoroutineScope()
    var message by remember(entry.key) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Missing here: " + missing.take(12).joinToString() + if (missing.size > 12) " and ${missing.size - 12} more" else "",
            color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = {
            message = "Looking on other sources…"
            scope.launch {
                val found = withContext(Dispatchers.IO) {
                    val wanted = missing.toMutableSet()
                    val extra = mutableListOf<MangaChapter>()
                    val others = runCatching { Doctor.alternatives(entry, Doctor.targetsFor(store.entries)) }.getOrDefault(emptyList())
                    for ((manga, _) in others.take(5)) {
                        if (wanted.isEmpty()) break
                        val theirs = runCatching { inReadingOrder(details(manga.toEntry()).chapters.orEmpty()).firstOrNull()?.second }.getOrNull().orEmpty()
                        theirs.filter { it.number.toInt() in wanted }.distinctBy { it.number.toInt() }.forEach {
                            wanted -= it.number.toInt()
                            extra += it
                        }
                    }
                    extra
                }
                add(found)
                message = if (found.isEmpty()) "No other source has them." else null
            }
        }) { Text("Fill from other sources") }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

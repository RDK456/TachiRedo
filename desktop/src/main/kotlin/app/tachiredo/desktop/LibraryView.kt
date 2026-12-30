package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.random.Random

/** A filter the way the phone has it: off, only these, or not these. */
enum class Tri { OFF, ON, NOT; fun next() = entries[(ordinal + 1) % entries.size] }

enum class LibSort(val label: String) {
    ALPHABETICAL("Alphabetically"), TOTAL("Total chapters"), LAST_READ("Last read"), LAST_UPDATE("Last update check"), UNREAD("Unread count"),
    LATEST("Latest chapter"), FETCHED("Chapter fetch date"), ADDED("Date added"), SCORE("Tracker score"),
    READ_COUNT("Chapters read"), SOURCE("Source"), RANDOM("Random"),
}

enum class LibDisplay(val label: String) {
    COMPACT("Compact grid"), COMFORTABLE("Comfortable grid"), COVER("Cover only grid"), LIST("List"),
}

/** How the library is filtered, sorted and shown; kept between runs, in the same three groups as the phone's sheet. */
object LibraryView {
    private val file get() = File(Store.dataDir(), "library-view.txt")
    private val saved = runCatching { file.readLines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap() }.getOrDefault(emptyMap())

    private fun <E : Enum<E>> pick(all: Array<E>, key: String, default: E) = all.firstOrNull { it.name == saved[key] } ?: default

    var sort by mutableStateOf(pick(LibSort.entries.toTypedArray(), "sort", LibSort.ALPHABETICAL)); private set
    var ascending by mutableStateOf(saved["ascending"] != "false"); private set
    var started by mutableStateOf(pick(Tri.entries.toTypedArray(), "started", Tri.OFF)); private set
    var bookmarked by mutableStateOf(pick(Tri.entries.toTypedArray(), "bookmarked", Tri.OFF)); private set
    var tracked by mutableStateOf(pick(Tri.entries.toTypedArray(), "tracked", Tri.OFF)); private set
    var display by mutableStateOf(pick(LibDisplay.entries.toTypedArray(), "display", LibDisplay.COMPACT)); private set
    var size by mutableStateOf(saved["size"]?.toFloatOrNull() ?: 160f); private set
    var badge by mutableStateOf(saved["badge"] != "false"); private set
    var tabCounts by mutableStateOf(saved["tabCounts"] != "false"); private set

    /** The filters kept in [Options]: downloaded, unread, completed, lewd, and one per category ("cat:name") and tracker ("trk:name"). */
    fun tri(key: String) = Tri.entries.firstOrNull { it.name == Options["lib:$key", "OFF"] } ?: Tri.OFF
    fun setTri(key: String, value: Tri) = Options.set("lib:$key", value.name)

    val filtering get() = started != Tri.OFF || bookmarked != Tri.OFF || tracked != Tri.OFF || Options.keysWith("lib:").any { Options[it, "OFF"] != "OFF" }

    fun reset() {
        set(started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF)
        Options.keysWith("lib:").forEach { Options.set(it, "OFF") }
    }

    private val lewdTags = setOf("hentai", "adult", "smut", "mature", "18+", "nsfw", "erotica", "pornographic")

    private fun passes(e: Entry): Boolean {
        fun ok(key: String, has: () -> Boolean) = tri(key).let { it == Tri.OFF || it.keeps(has()) }
        val included = Options.keysWith("lib:cat:").filter { Options[it, "OFF"] == "ON" }.map { it.removePrefix("lib:cat:") }
        val excluded = Options.keysWith("lib:cat:").filter { Options[it, "OFF"] == "NOT" }.map { it.removePrefix("lib:cat:") }
        return (included.isEmpty() || included.any { it in e.categories }) && excluded.none { it in e.categories } &&
            ok("downloaded") { Downloads.any(e) } &&
            ok("unread") { e.info?.let { it.chapters > e.read.size } ?: e.read.isEmpty() } &&
            ok("completed") { e.info?.completed == true } &&
            ok("lewd") { e.genres.any { it.lowercase() in lewdTags } } &&
            Options.keysWith("lib:trk:").all { k -> ok(k.removePrefix("lib:")) { e.tracks.any { it.tracker == k.removePrefix("lib:trk:") } } }
    }

    fun set(
        sort: LibSort = this.sort, ascending: Boolean = this.ascending, started: Tri = this.started, bookmarked: Tri = this.bookmarked,
        tracked: Tri = this.tracked, display: LibDisplay = this.display, size: Float = this.size, badge: Boolean = this.badge, tabCounts: Boolean = this.tabCounts,
    ) {
        this.sort = sort; this.ascending = ascending; this.started = started; this.bookmarked = bookmarked; this.tracked = tracked
        this.display = display; this.size = size; this.badge = badge; this.tabCounts = tabCounts
        runCatching {
            file.parentFile.mkdirs()
            file.writeText("sort=${sort.name}\nascending=$ascending\nstarted=${started.name}\nbookmarked=${bookmarked.name}\ntracked=${tracked.name}\ndisplay=${display.name}\nsize=$size\nbadge=$badge\ntabCounts=$tabCounts")
        }
    }

    private fun Tri.keeps(has: Boolean) = when (this) { Tri.OFF -> true; Tri.ON -> has; Tri.NOT -> !has }

    /** "Action/Isekai" counts as "Action" too. */
    fun inCategory(of: Set<String>, category: String) = of.any { it == category || it.startsWith("$category/") }

    /** [all] narrowed by the search, the category tab and the filters, in the chosen order. */
    fun apply(
        all: List<Entry>, query: String = "", category: String? = null, seed: Int = 0,
        sort: LibSort = this.sort, ascending: Boolean = this.ascending, started: Tri = this.started, bookmarked: Tri = this.bookmarked, tracked: Tri = this.tracked,
    ): List<Entry> {
        val kept = all.filter {
            it.title.contains(query, ignoreCase = true) && (category == null || inCategory(it.categories, category)) &&
                started.keeps(it.lastReadAt > 0) && bookmarked.keeps(it.bookmarks.isNotEmpty() || it.info?.bookmarked == true) && tracked.keeps(it.tracks.isNotEmpty()) && passes(it)
        }
        val ordered = when (sort) {
            LibSort.ALPHABETICAL -> kept.sortedBy { it.title.lowercase() }
            LibSort.LAST_READ -> kept.sortedBy { it.lastReadAt }
            LibSort.READ_COUNT -> kept.sortedBy { it.read.size }
            LibSort.TOTAL -> kept.sortedBy { it.info?.chapters ?: 0 }
            LibSort.UNREAD -> kept.sortedBy { e -> e.info?.let { (it.chapters - e.read.size).coerceAtLeast(0) } ?: 0 }
            LibSort.LAST_UPDATE -> kept.sortedBy { it.info?.updated ?: 0 }
            LibSort.LATEST -> kept.sortedBy { it.info?.latest ?: 0 }
            LibSort.FETCHED -> kept.sortedBy { it.info?.fetched ?: 0 }
            LibSort.ADDED -> kept.sortedBy { it.info?.added ?: 0 }
            LibSort.SCORE -> kept.sortedBy { e -> e.tracks.map { it.score }.filter { it > 0 }.average().takeUnless { it.isNaN() } ?: 0.0 }
            LibSort.SOURCE -> kept.sortedBy { it.source.lowercase() }
            LibSort.RANDOM -> return kept.shuffled(Random(seed))
        }
        return if (ascending) ordered else ordered.reversed()
    }
}

/** The phone's filter, sort and display sheet, as one dialog with the same three tabs. */
@Composable
internal fun LibraryOptionsDialog(onClose: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val store = LocalStore.current
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Label("Done") } },
        title = {
            TabRow(selectedTabIndex = tab, divider = {}) {
                listOf("Filter", "Sort", "Display").forEachIndexed { i, name -> Tab(tab == i, { tab = i }, text = { Text(name) }) }
            }
        },
        text = {
            Column(Modifier.width(420.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (tab) {
                    0 -> {
                        @Composable
                        fun row(label: String, key: String) = TriRow(label, LibraryView.tri(key)) { LibraryView.setTri(key, it) }
                        row("Downloaded", "downloaded")
                        row("Unread", "unread")
                        TriRow("Started", LibraryView.started) { LibraryView.set(started = it) }
                        TriRow("Bookmarked", LibraryView.bookmarked) { LibraryView.set(bookmarked = it) }
                        row("Completed", "completed")
                        row("Lewd", "lewd")
                        TriRow("Tracked", LibraryView.tracked) { LibraryView.set(tracked = it) }
                        val saved = store?.entries.orEmpty().filter { it.saved }
                        saved.flatMap { e -> e.tracks.map { it.tracker } }.distinct().sorted().forEach { row(it, "trk:$it") }
                        val categories = saved.flatMap { it.categories }.distinct().sorted()
                        if (categories.isNotEmpty()) {
                            Text("Categories", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                            categories.forEach { row(it, "cat:$it") }
                        }
                        TextButton(onClick = { LibraryView.reset() }) { Label("Reset filters") }
                    }
                    1 -> LibSort.entries.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { LibraryView.set(sort = s, ascending = if (LibraryView.sort == s) !LibraryView.ascending else true) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (LibraryView.sort == s) Icon(if (LibraryView.ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, tint = MaterialTheme.colorScheme.primary)
                            else Icon(Icons.Rounded.ArrowUpward, null, tint = androidx.compose.ui.graphics.Color.Transparent)
                            Text(s.label)
                        }
                    }
                    else -> {
                        Text("Display mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LibDisplay.entries.forEach { d -> FilterChip(LibraryView.display == d, { LibraryView.set(display = d) }, { Text(d.label) }) }
                        }
                        Text("Cover size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                        Slider(LibraryView.size, { LibraryView.set(size = it) }, valueRange = 110f..260f)
                        Text("Badges", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        CheckRow("Unread chapters", LibraryView.badge) { LibraryView.set(badge = it) }
                        CheckRow("Number of items in category tabs", LibraryView.tabCounts) { LibraryView.set(tabCounts = it) }
                    }
                }
            }
        },
    )
}

@Composable
private fun TriRow(label: String, state: Tri, onChange: (Tri) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(state.next()) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TriStateCheckbox(
            when (state) { Tri.OFF -> ToggleableState.Off; Tri.ON -> ToggleableState.On; Tri.NOT -> ToggleableState.Indeterminate },
            { onChange(state.next()) },
        )
        Text(if (state == Tri.NOT) "Not $label" else label)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked, onChange)
        Text(label)
    }
}

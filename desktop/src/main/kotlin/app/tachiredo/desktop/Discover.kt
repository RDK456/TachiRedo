@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.tachiredo.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

private fun clipboard() = java.awt.Toolkit.getDefaultToolkit().systemClipboard

@Composable
internal fun DiscoverPage(open: (Entry) -> Unit) {
    var data by remember { mutableStateOf<DiscoverData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        try {
            data = DiscoverRepository.load(refresh = attempt > 0)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        }
    }
    val loaded = data
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            if (error == null) {
                CircularProgressIndicator()
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(error.orEmpty())
                    Button(onClick = { attempt++ }) { Text("Try again") }
                }
            }
        }
        return
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var band by rememberSaveable { mutableStateOf(Band.ALL) }
    var sort by rememberSaveable { mutableStateOf(Sort.FAN_RANK) }
    var query by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var fromYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var official by rememberSaveable { mutableStateOf(false) }
    var segment by rememberSaveable { mutableStateOf<Segment?>(null) }
    var shown by rememberSaveable { mutableStateOf<Long?>(null) }
    val apply: (Feed) -> Unit = {
        band = it.band
        sort = it.sort
        query = it.query
        tags = it.allTags()
        fromYear = it.fromYear
        status = it.status
        official = it.officialOnly
        tab = 0
        shown = null
    }
    LaunchedEffect(DiscoverNav.feed, DiscoverNav.series) {
        DiscoverNav.feed?.let { apply(it); DiscoverNav.feed = null }
        DiscoverNav.series?.let { shown = it; DiscoverNav.series = null }
    }
    val library = DiscoverStore.library
    val show: (Long) -> Unit = { shown = it }
    // Outside the branches, so that coming back from a series finds the grid where it was
    val exploreGrid = rememberLazyGridState()

    val series = shown?.let { loaded.byId[it] }
    if (series != null) {
        SeriesPage(loaded, series, { shown = null }, show, open)
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrimaryTabRow(selectedTabIndex = tab, modifier = Modifier.weight(1f)) {
                listOf("Explore", "Updates", "Saved").forEachIndexed { index, label ->
                    Tab(selected = tab == index, onClick = { tab = index }) { Text(label, Modifier.padding(12.dp)) }
                }
            }
            Tip("Look for a newer catalogue") {
                IconButton(onClick = { attempt++ }) { Icon(Icons.Rounded.Refresh, "Refresh") }
            }
        }
        when (tab) {
            0 -> {
                val feed = Feed(band = band, sort = sort, query = query, tags = tags, fromYear = fromYear, status = status, officialOnly = official)
                val found = remember(loaded, feed, library.hidden) {
                    CatalogQuery.apply(loaded.series, feed, loaded.growth, library.hidden.toSet())
                }
                SeriesGrid(found, show, exploreGrid) {
                    OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FilterRow(loaded, feed, { band = it }, { sort = it }, { tags = it }, { fromYear = it }, { status = it }, { official = it })
                    if (query.isNotEmpty() || tags.isNotEmpty() || fromYear != null || status != null || official || band != Band.ALL) {
                        TextButton({ query = ""; tags = emptyList(); fromYear = null; status = null; official = false; band = Band.ALL }) { Text("Clear filters") }
                    }
                    SaveFeedRow(feed, "${found.size} · ${loaded.date}")
                }
            }
            1 -> ChangesList(loaded, show)
            else -> {
                val saved = library.saved.filter { segment == null || library.segments[it] == segment }.mapNotNull(loaded.byId::get)
                SeriesGrid(saved, show) {
                    ChipRow(listOf(null) + Segment.entries, segment, { it?.label ?: "All" }) { segment = it }
                    FeedList(apply)
                    if (saved.isEmpty()) Text("Nothing saved here yet. Open a title and press Save.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun Poster(series: Series, onClick: () -> Unit) {
    PlainCover(Entry(source = "", url = "", title = series.title, cover = series.cover), onClick)
}

@Composable
private fun SeriesGrid(
    series: List<Series>,
    onOpen: (Long) -> Unit,
    state: LazyGridState = rememberLazyGridState(),
    header: @Composable () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        state = state,
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { header() }
        }
        items(series, key = { it.id }) { Poster(it) { onOpen(it.id) } }
    }
}

@Composable
private fun <T> ChipRow(entries: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }
}

@Composable
private fun FilterRow(
    data: DiscoverData,
    feed: Feed,
    onBand: (Band) -> Unit,
    onSort: (Sort) -> Unit,
    onTags: (List<Int>) -> Unit,
    onFromYear: (Int?) -> Unit,
    onStatus: (String?) -> Unit,
    onOfficial: (Boolean) -> Unit,
) {
    var tagDialog by remember { mutableStateOf(false) }
    val statuses = remember(data) { data.series.mapNotNull { it.status }.distinct().sorted() }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Dropdown(Band.entries, feed.band, { if (it == Band.ALL) "Popularity: all" else it.label }, feed.band != Band.ALL, onBand)
        Dropdown(Sort.entries, feed.sort, { "Sort: " + it.label }, true, onSort)
        FilterChip(feed.officialOnly, { onOfficial(!feed.officialOnly) }, { Text("Official EN") })
        // A chosen tag is removed by clicking it
        feed.allTags().forEach { id -> FilterChip(true, { onTags(feed.allTags() - id) }, { Text(data.tags[id].orEmpty() + "  ×") }) }
        FilterChip(false, { tagDialog = true }, { Text("Tag  ▾") })
        Box {
            var menu by remember { mutableStateOf(false) }
            val year = data.date.take(4).toIntOrNull() ?: 0
            FilterChip(feed.fromYear != null, { menu = true }, { Text(feed.fromYear?.let { "$it+" } ?: "Year  ▾") })
            DropdownMenu(menu, { menu = false }) {
                listOf(null, year, year - 1, year - 3, year - 5, year - 10).forEach {
                    DropdownMenuItem({ Text(it?.let { from -> "$from+" } ?: "Any") }, { onFromYear(it); menu = false })
                }
            }
        }
        Box {
            var menu by remember { mutableStateOf(false) }
            FilterChip(feed.status != null, { menu = true }, { Text(feed.status ?: "Status  ▾") })
            DropdownMenu(menu, { menu = false }) {
                (listOf(null) + statuses).forEach {
                    DropdownMenuItem({ Text(it ?: "Any") }, { onStatus(it); menu = false })
                }
            }
        }
    }
    if (tagDialog) {
        var search by remember { mutableStateOf("") }
        val matches = remember(search) { data.tags.entries.filter { it.value.contains(search, true) }.sortedBy { it.value }.take(60) }
        AlertDialog(
            onDismissRequest = { tagDialog = false },
            title = { Text("Tag") },
            text = {
                Column {
                    OutlinedTextField(search, { search = it }, singleLine = true, placeholder = { Text("Search tags") })
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(matches) { tag ->
                            Text(
                                tag.value,
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        onTags((feed.allTags() + tag.key).distinct())
                                        tagDialog = false
                                    }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton({ tagDialog = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun <T> Dropdown(entries: List<T>, selected: T, label: (T) -> String, active: Boolean, onSelect: (T) -> Unit) {
    Box {
        var menu by remember { mutableStateOf(false) }
        FilterChip(active, { menu = true }, { Text(label(selected) + "  ▾") })
        DropdownMenu(menu, { menu = false }) {
            entries.forEach { DropdownMenuItem({ Text(label(it)) }, { onSelect(it); menu = false }) }
        }
    }
}

@Composable
private fun SaveFeedRow(feed: Feed, summary: String) {
    var naming by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(summary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        TextButton({ naming = true }) { Text("Save feed") }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Save feed") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("Name") }) },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val named = feed.copy(name = name.trim())
                        DiscoverStore.set(DiscoverStore.library.let { it.copy(feeds = it.feeds.filterNot { f -> f.name == named.name } + named) })
                        naming = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton({ naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FeedList(onOpen: (Feed) -> Unit) {
    var importing by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    DiscoverStore.library.feeds.forEach { feed ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(feed.name, Modifier.weight(1f).clickable { onOpen(feed) }.padding(vertical = 12.dp))
            IconButton({ DiscoverStore.set(DiscoverStore.library.let { it.copy(feeds = it.feeds - feed) }) }) {
                Icon(Icons.Rounded.Delete, "Delete")
            }
        }
    }
    Row {
        TextButton({
            clipboard().setContents(java.awt.datatransfer.StringSelection(Json.encodeToString(DiscoverStore.library)), null)
            copied = true
        }) { Text(if (copied) "Copied" else "Export") }
        TextButton({ importing = true }) { Text("Import") }
    }
    if (importing) {
        var text by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text("Import") },
            text = {
                Column {
                    OutlinedTextField(text, { text = it; failed = false }, maxLines = 6, placeholder = { Text("Paste an export from the phone or this PC") })
                    if (failed) Text("That is not a Discover export.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton({ if (DiscoverStore.import(text)) importing = false else failed = true }) { Text("Import") } },
            dismissButton = { TextButton({ importing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChangesList(data: DiscoverData, onOpen: (Long) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(0) }
    val changes = remember(data, kind) {
        listOf(data.updates.statuses, data.updates.popularity, data.updates.chapters)[kind]
            .mapNotNull { change -> data.byId[change.id]?.takeIf(CatalogQuery::allowed)?.let { it to change } }
    }
    Column(Modifier.padding(top = 10.dp)) {
        ChipRow(listOf(0, 1, 2), kind, { listOf("Status", "Milestones", "Chapters")[it] }) { kind = it }
        LazyColumn {
            items(changes) { (series, change) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(series.id) }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(56.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp))) {
                        Picture(series.cover, "", Modifier.fillMaxSize())
                    }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(series.title, style = MaterialTheme.typography.bodyLarge)
                        Text("${change.from} → ${change.to} · ${change.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesPage(data: DiscoverData, series: Series, back: () -> Unit, show: (Long) -> Unit, open: (Entry) -> Unit) {
    val library = DiscoverStore.library
    val saved = series.id in library.saved
    val hidden = series.id in library.hidden
    var searching by remember(series.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(Modifier.width(240.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(18.dp))) {
                Picture(series.cover, "", Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(series.title, style = MaterialTheme.typography.headlineMedium)
                val facts = listOfNotNull(
                    series.authors?.joinToString()?.ifEmpty { null },
                    series.year?.toString(),
                    series.status,
                    series.totalChapters?.let { "$it chapters" },
                    series.stats.meanScore?.let { "Score $it" },
                )
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ searching = !searching }) { Text("Find on my sources") }
                    OutlinedButton({ DiscoverStore.set(library.copy(saved = if (saved) library.saved - series.id else listOf(series.id) + library.saved)) }) {
                        Text(if (saved) "Saved" else "Save")
                    }
                    OutlinedButton({ DiscoverStore.set(library.copy(hidden = if (hidden) library.hidden - series.id else library.hidden + series.id)) }) {
                        Text(if (hidden) "Hidden. Show again" else "Not interested")
                    }
                }
                if (saved) {
                    ChipRow(listOf(null) + Segment.entries, library.segments[series.id], { it?.label ?: "No list" }) {
                        DiscoverStore.set(library.copy(segments = if (it == null) library.segments - series.id else library.segments + (series.id to it)))
                    }
                }
                if (searching) GlobalSearch(open, english = true, adult = false, start = series.title)
                series.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                val names = series.tagIds.mapNotNull(data.tags::get)
                if (names.isNotEmpty()) Text(names.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                series.links?.english().orEmpty().filter { it.startsWith("https://") }.take(6).forEach { link ->
                    TextButton({ runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(link)) } }) {
                        Text("Official: " + link.removePrefix("https://").substringBefore('/'))
                    }
                }
            }
        }
        val similar = remember(series.id) { CatalogQuery.similar(data.series, series) }
        if (similar.isNotEmpty()) {
            Shelf(Icons.Rounded.AutoAwesome, "Similar") {
                items(similar.size) { index -> Box(Modifier.width(150.dp)) { Poster(similar[index]) { show(similar[index].id) } } }
            }
        }
    }
}

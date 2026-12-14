package app.tachiredo.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.coroutines.cancellation.CancellationException

/** Loads the catalogue, showing a spinner meanwhile and a retry when it fails. */
@Composable
fun CatalogContent(refresh: Int, modifier: Modifier = Modifier, content: @Composable (Catalog) -> Unit) {
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<Catalog?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh, attempt) {
        error = null
        try {
            catalog = DiscoverRepository.load(context, refresh = refresh > 0 || attempt > 0)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        }
    }
    val loaded = catalog
    if (loaded != null) {
        content(loaded)
        return
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (error == null) {
            CircularProgressIndicator()
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error.orEmpty(), modifier = Modifier.padding(16.dp))
                Button(onClick = { attempt++ }) { Text(stringResource(MR.strings.action_retry)) }
            }
        }
    }
}

class DiscoverScreen(private val band: Band = Band.ALL, private val sort: Sort = Sort.FAN_RANK) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var shownBand by rememberSaveable { mutableStateOf(band) }
        var shownSort by rememberSaveable { mutableStateOf(sort) }
        var query by rememberSaveable { mutableStateOf("") }
        var tags by rememberSaveable { mutableStateOf(emptyList<Int>()) }
        var fromYear by rememberSaveable { mutableStateOf<Int?>(null) }
        var segment by rememberSaveable { mutableStateOf<Segment?>(null) }
        var status by rememberSaveable { mutableStateOf<String?>(null) }
        var officialOnly by rememberSaveable { mutableStateOf(false) }
        var columns by rememberSaveable { mutableIntStateOf(3) }
        var refresh by rememberSaveable { mutableIntStateOf(0) }
        var library by remember { mutableStateOf(DiscoverStore.get()) }
        LaunchedEffect(navigator.lastItem) { library = DiscoverStore.get() }

        val feed = Feed(
            band = shownBand,
            sort = shownSort,
            query = query,
            tags = tags,
            fromYear = fromYear,
            status = status,
            officialOnly = officialOnly,
        )

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_discover),
                    navigateUp = navigator::pop,
                    actions = {
                        IconButton(onClick = { columns = if (columns == 3) 2 else 3 }) {
                            Icon(Icons.Outlined.GridView, stringResource(KMR.strings.tachiredo_grid_size))
                        }
                        IconButton(onClick = { refresh++ }) {
                            Icon(Icons.Outlined.Refresh, stringResource(MR.strings.action_retry))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            CatalogContent(refresh, Modifier.padding(padding)) { catalog ->
                val open: (Long) -> Unit = { navigator.push(SeriesScreen(it)) }
                Column(modifier = Modifier.padding(padding)) {
                    PrimaryTabRow(selectedTabIndex = tab) {
                        listOf(
                            KMR.strings.tachiredo_explore,
                            KMR.strings.tachiredo_changes,
                            KMR.strings.tachiredo_saved,
                        ).forEachIndexed { index, label ->
                            Tab(selected = tab == index, onClick = { tab = index }) {
                                Text(stringResource(label), modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                    when (tab) {
                        0 -> {
                            val series = remember(catalog, feed, library.hidden) {
                                CatalogQuery.apply(catalog.series, feed, catalog.growth, library.hidden.toSet())
                            }
                            SeriesGrid(series, columns, open) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    label = { Text(stringResource(MR.strings.action_search)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                ChipRow(Band.entries, shownBand, { it.label }) { shownBand = it }
                                ChipRow(Sort.entries, shownSort, { it.label }) { shownSort = it }
                                FilterRow(
                                    catalog = catalog,
                                    feed = feed,
                                    onTags = { tags = it },
                                    onFromYear = { fromYear = it },
                                    onStatus = { status = it },
                                    onOfficialOnly = { officialOnly = it },
                                )
                                SaveFeedRow(feed, "${series.size} · ${catalog.date}") { library = DiscoverStore.get() }
                            }
                        }
                        1 -> ChangesList(catalog, open)
                        else -> {
                            val saved = library.saved
                                .filter { segment == null || library.segments[it] == segment }
                                .mapNotNull(catalog.byId::get)
                            SeriesGrid(saved, columns, open) {
                                ChipRow(listOf(null) + Segment.entries, segment, { it?.label ?: "All" }) { segment = it }
                                FeedList(
                                    library = library,
                                    onOpen = {
                                        shownBand = it.band
                                        shownSort = it.sort
                                        query = it.query
                                        tags = it.allTags()
                                        fromYear = it.fromYear
                                        status = it.status
                                        officialOnly = it.officialOnly
                                        tab = 0
                                    },
                                    onChanged = { library = DiscoverStore.get() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesGrid(
    series: List<Series>,
    columns: Int,
    onOpen: (Long) -> Unit,
    header: @Composable () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column { header() }
        }
        items(series, key = { it.id }) {
            PosterCard(it.cover, it.title) { onOpen(it.id) }
        }
    }
}

@Composable
private fun <T> ChipRow(entries: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entries.forEach {
            FilterChip(selected = it == selected, onClick = { onSelect(it) }, label = { Text(label(it)) })
        }
    }
}

@Composable
private fun FilterRow(
    catalog: Catalog,
    feed: Feed,
    onTags: (List<Int>) -> Unit,
    onFromYear: (Int?) -> Unit,
    onStatus: (String?) -> Unit,
    onOfficialOnly: (Boolean) -> Unit,
) {
    var tagDialog by remember { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }
    val statuses = remember(catalog) { catalog.series.mapNotNull { it.status }.distinct().sorted() }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = feed.officialOnly,
            onClick = { onOfficialOnly(!feed.officialOnly) },
            label = { Text(stringResource(KMR.strings.tachiredo_official_english)) },
        )
        // A chosen tag is removed by tapping it; another can always be added
        feed.allTags().forEach { id ->
            FilterChip(
                selected = true,
                onClick = { onTags(feed.allTags() - id) },
                label = { Text(catalog.tags[id].orEmpty()) },
            )
        }
        FilterChip(
            selected = false,
            onClick = { tagDialog = true },
            label = { Text(stringResource(KMR.strings.tachiredo_tag)) },
        )
        Box {
            var yearMenu by remember { mutableStateOf(false) }
            val year = catalog.date.take(4).toIntOrNull() ?: 0
            FilterChip(
                selected = feed.fromYear != null,
                onClick = { yearMenu = true },
                label = { Text(feed.fromYear?.let { "$it+" } ?: stringResource(KMR.strings.tachiredo_year)) },
            )
            DropdownMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                listOf(null, year, year - 1, year - 3, year - 5, year - 10).forEach {
                    DropdownMenuItem(
                        text = { Text(it?.let { from -> "$from+" } ?: stringResource(KMR.strings.tachiredo_any)) },
                        onClick = {
                            onFromYear(it)
                            yearMenu = false
                        },
                    )
                }
            }
        }
        Box {
            FilterChip(
                selected = feed.status != null,
                onClick = { statusMenu = true },
                label = { Text(feed.status ?: stringResource(KMR.strings.tachiredo_status)) },
            )
            DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                (listOf(null) + statuses).forEach {
                    DropdownMenuItem(
                        text = { Text(it ?: stringResource(KMR.strings.tachiredo_any)) },
                        onClick = {
                            onStatus(it)
                            statusMenu = false
                        },
                    )
                }
            }
        }
    }
    if (tagDialog) {
        var search by remember { mutableStateOf("") }
        val matches = remember(search) {
            catalog.tags.entries.filter { it.value.contains(search, true) }.sortedBy { it.value }.take(40)
        }
        AlertDialog(
            onDismissRequest = { tagDialog = false },
            title = { Text(stringResource(KMR.strings.tachiredo_tag)) },
            text = {
                Column {
                    OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true)
                    LazyColumn {
                        items(matches.size) { index ->
                            Text(
                                text = matches[index].value,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onTags((feed.allTags() + matches[index].key).distinct())
                                        tagDialog = false
                                    }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { tagDialog = false }) { Text(stringResource(MR.strings.action_close)) }
            },
        )
    }
}

@Composable
private fun SaveFeedRow(feed: Feed, summary: String, onSaved: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(summary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        TextButton(onClick = { naming = true }) { Text(stringResource(KMR.strings.tachiredo_save_feed)) }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(KMR.strings.tachiredo_save_feed)) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        DiscoverStore.saveFeed(feed.copy(name = name.trim()))
                        onSaved()
                        naming = false
                    },
                ) { Text(stringResource(MR.strings.action_save)) }
            },
        )
    }
}

@Composable
private fun FeedList(library: DiscoverLibrary, onOpen: (Feed) -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    var importing by remember { mutableStateOf(false) }
    Column {
        library.feeds.forEach { feed ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = feed.name,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpen(feed) }
                        .padding(vertical = 12.dp),
                )
                IconButton(
                    onClick = {
                        DiscoverStore.deleteFeed(feed.name)
                        onChanged()
                    },
                ) {
                    Icon(Icons.Outlined.Delete, stringResource(MR.strings.action_delete))
                }
            }
        }
        Row {
            TextButton(onClick = { context.copyToClipboard("Discover feeds", DiscoverStore.export()) }) {
                Text(stringResource(KMR.strings.tachiredo_export))
            }
            TextButton(onClick = { importing = true }) { Text(stringResource(KMR.strings.tachiredo_import)) }
        }
    }
    if (importing) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text(stringResource(KMR.strings.tachiredo_import)) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, maxLines = 6) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (DiscoverStore.import(text)) {
                            onChanged()
                            importing = false
                        } else {
                            context.toast(KMR.strings.tachiredo_import_failed)
                        }
                    },
                ) { Text(stringResource(KMR.strings.tachiredo_import)) }
            },
        )
    }
}

@Composable
private fun ChangesList(catalog: Catalog, onOpen: (Long) -> Unit) {
    var kind by rememberSaveable { mutableIntStateOf(0) }
    val kinds = listOf(
        KMR.strings.tachiredo_status,
        KMR.strings.tachiredo_milestones,
        KMR.strings.tachiredo_chapters,
    )
    val changes = remember(catalog, kind) {
        listOf(catalog.updates.statuses, catalog.updates.popularity, catalog.updates.chapters)[kind]
            .mapNotNull { change -> catalog.byId[change.id]?.takeIf(CatalogQuery::allowed)?.let { it to change } }
    }
    Column {
        Row(modifier = Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEachIndexed { index, label ->
                FilterChip(selected = kind == index, onClick = { kind = index }, label = { Text(stringResource(label)) })
            }
        }
        LazyColumn {
            items(changes.size) { index ->
                val (series, change) = changes[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(series.id) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosterCard(series.cover, "", Modifier.width(56.dp)) { onOpen(series.id) }
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(series.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${change.from} → ${change.to} · ${change.date}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

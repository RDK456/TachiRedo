package app.tachiredo.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tachiredo.discover.Band
import app.tachiredo.discover.Catalog
import app.tachiredo.discover.CatalogContent
import app.tachiredo.discover.CatalogQuery
import app.tachiredo.discover.DiscoverRepository
import app.tachiredo.discover.DiscoverScreen
import app.tachiredo.discover.Feed
import app.tachiredo.discover.PosterCard
import app.tachiredo.discover.Series
import app.tachiredo.discover.SeriesScreen
import app.tachiredo.discover.Sort
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.flow.map
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.collectAsState as collectFlow

/** The first tab: what to carry on with, then what to discover, laid out like Aeon's home. */
data object HomeTab : Tab {
    @Suppress("unused")
    private fun readResolve(): Any = HomeTab

    override val options: TabOptions
        @Composable
        get() {
            return TabOptions(
                index = 0u,
                title = stringResource(KMR.strings.tachiredo_home),
                icon = rememberVectorPainter(Icons.Outlined.Home),
            )
        }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val tabNavigator = LocalTabNavigator.current
        val history by remember {
            Injekt.get<GetHistory>()
                .subscribe("", unfinishedManga = null, unfinishedChapter = null, nonLibraryEntries = null)
                .map { it.take(12) }
        }.collectFlow(emptyList())
        var officialOnly by rememberSaveable { mutableStateOf(false) }
        // The catalogue is a download of some 15 MB: only fetched once the user asks for it
        var wanted by remember { mutableStateOf(DiscoverRepository.isDownloaded(context)) }

        Scaffold { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 12.dp,
                    bottom = padding.calculateBottomPadding() + 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item {
                    SearchBar(
                        officialOnly = officialOnly,
                        onOfficialOnly = { officialOnly = it },
                        onSearch = { navigator.push(DiscoverScreen()) },
                    )
                }
                if (history.isNotEmpty()) {
                    item {
                        ContinueReading(
                            history = history,
                            onContinue = {
                                context.startActivity(ReaderActivity.newIntent(context, it.mangaId, it.chapterId))
                            },
                            onOpen = { navigator.push(MangaScreen(it.mangaId)) },
                            onHistory = { tabNavigator.current = HistoryTab },
                        )
                    }
                } else {
                    item {
                        IconButton(onClick = { tabNavigator.current = HistoryTab }) {
                            Icon(Icons.Outlined.History, stringResource(KMR.strings.tachiredo_history))
                        }
                    }
                }
                item {
                    if (wanted) {
                        CatalogContent(0, Modifier.height(240.dp)) { catalog -> Discover(catalog, officialOnly) }
                    } else {
                        Panel {
                            Text(
                                stringResource(KMR.strings.tachiredo_discover),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(stringResource(KMR.strings.tachiredo_discover_download))
                            Button(onClick = { wanted = true }) {
                                Text(stringResource(KMR.strings.tachiredo_download_catalogue))
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Discover(catalog: Catalog, officialOnly: Boolean) {
        val navigator = LocalNavigator.currentOrThrow
        val open: (Series) -> Unit = { navigator.push(SeriesScreen(it.id)) }
        val base = Feed(officialOnly = officialOnly)

        val picks = remember(catalog, officialOnly) {
            val year = catalog.date.take(4).toIntOrNull()
            CatalogQuery.apply(catalog.series, base, catalog.growth).filter { it.year == year }.take(12)
        }
        val completed = remember(catalog, officialOnly) {
            CatalogQuery.apply(catalog.series, base.copy(status = "completed"), catalog.growth)
                .sortedByDescending { it.published?.endDate.orEmpty() }
                .take(20)
        }

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SectionTitle(stringResource(KMR.strings.tachiredo_top_picks)) { navigator.push(DiscoverScreen()) }
            Showcase(picks, open)

            SectionTitle(stringResource(KMR.strings.tachiredo_rising)) {
                navigator.push(DiscoverScreen(sort = Sort.RISING))
            }
            BandPanel(catalog, base, open) { navigator.push(DiscoverScreen(band = it, sort = Sort.RISING)) }

            SectionTitle(stringResource(KMR.strings.tachiredo_completed)) { navigator.push(DiscoverScreen()) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(completed, key = { it.id }) {
                    PosterCard(it.cover, it.title, Modifier.width(120.dp)) { open(it) }
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun SearchBar(officialOnly: Boolean, onOfficialOnly: (Boolean) -> Unit, onSearch: () -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clickable(onClick = onSearch),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null)
                Text(
                    stringResource(KMR.strings.tachiredo_search_discover),
                    modifier = Modifier.padding(start = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(stringResource(KMR.strings.tachiredo_official_english), style = MaterialTheme.typography.labelSmall)
        Switch(checked = officialOnly, onCheckedChange = onOfficialOnly)
    }
}

@Composable
private fun SectionTitle(title: String, onShowAll: () -> Unit) {
    Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onShowAll) { Text(stringResource(KMR.strings.tachiredo_show_all)) }
    }
}

/** A wide card in the middle, its neighbours peeking in from the sides. */
@Composable
private fun Showcase(series: List<Series>, onOpen: (Series) -> Unit) {
    if (series.isEmpty()) return
    val pager = rememberPagerState(initialPage = minOf(1, series.lastIndex)) { series.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pager, contentPadding = PaddingValues(horizontal = 76.dp), pageSpacing = 8.dp) { page ->
            PosterCard(
                series[page].cover,
                "",
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val away = kotlin.math.abs(pager.currentPage - page + pager.currentPageOffsetFraction)
                        val scale = 1f - 0.1f * away.coerceAtMost(1f)
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - 0.4f * away.coerceAtMost(1f)
                    },
            ) { onOpen(series[page]) }
        }
        Text(
            series[pager.currentPage.coerceIn(series.indices)].title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
    }
}

/** One large cover beside the popularity bands; picking a band changes the cover. */
@Composable
private fun BandPanel(
    catalog: Catalog,
    base: Feed,
    onOpen: (Series) -> Unit,
    onShowBand: (Band) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(Band.TOP) }
    val leaders = remember(catalog, base) {
        Band.entries.filter { it != Band.ALL }.associateWith {
            CatalogQuery.apply(catalog.series, base.copy(band = it, sort = Sort.RISING), catalog.growth).firstOrNull()
        }
    }
    LaunchedEffect(leaders) {
        if (leaders[selected] == null) selected = leaders.entries.firstOrNull { it.value != null }?.key ?: selected
    }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leaders[selected]?.let { series ->
                PosterCard(series.cover, series.title, Modifier.weight(1.3f)) { onOpen(series) }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                leaders.keys.forEach { band ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selected = band },
                        shape = RoundedCornerShape(14.dp),
                        color = if (band == selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                band.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 10.dp),
                            )
                            IconButton(onClick = { onShowBand(band) }) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, band.label)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueReading(
    history: List<HistoryWithRelations>,
    onContinue: (HistoryWithRelations) -> Unit,
    onOpen: (HistoryWithRelations) -> Unit,
    onHistory: () -> Unit,
) {
    Column {
        SectionTitle(stringResource(KMR.strings.tachiredo_continue), onHistory)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(history, key = { it.id }) { item ->
                Column(modifier = Modifier.width(128.dp)) {
                    PosterCard(item.coverData, item.ogTitle) { onContinue(item) }
                    TextButton(onClick = { onOpen(item) }) { Text(stringResource(KMR.strings.tachiredo_details)) }
                }
            }
        }
    }
}

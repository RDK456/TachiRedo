package app.tachiredo.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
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
import app.tachiredo.discover.DiscoverStore
import app.tachiredo.discover.Feed
import app.tachiredo.discover.PosterCard
import app.tachiredo.discover.Series
import app.tachiredo.discover.SeriesScreen
import app.tachiredo.discover.Sort
import app.tachiredo.explore.ExploreScreen
import app.tachiredo.ui.animationsOn
import app.tachiredo.ui.riseIn
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.i18n.MR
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
        // "Clear" empties the Continue reading list on this screen only; History keeps everything
        val clearedAt = remember { Injekt.get<tachiyomi.core.common.preference.PreferenceStore>().getLong("tachiredo_home_cleared_at", 0L) }
        val cleared by clearedAt.collectAsState()
        val history by remember(cleared) {
            with(app.tachiredo.extras.Vault) {
                Injekt.get<GetHistory>()
                    .subscribe("", unfinishedManga = null, unfinishedChapter = null, nonLibraryEntries = null)
                    .withoutVault { it.mangaId }
            }
                .map { list -> list.filter { (it.readAt?.time ?: 0L) > cleared }.take(12) }
        }.collectFlow(emptyList())
        var officialOnly by rememberSaveable { mutableStateOf(false) }
        // The catalogue is a download of some 15 MB: only fetched once the user asks for it
        var wanted by remember { mutableStateOf(DiscoverRepository.isDownloaded(context)) }

        var sections by remember { mutableStateOf(HomeSections.load()) }
        var customising by remember { mutableStateOf(false) }
        var layout by remember { mutableStateOf(HomeLayout.load()) }
        val hidden = remember(navigator.lastItem) { DiscoverStore.get().hidden.toSet() }
        if (customising) {
            SectionsDialog(
                sections,
                layout,
                onLayout = {
                    layout = it
                    HomeLayout.preference().set(it.name)
                },
                onChange = { sections = it.also(HomeSections::save) },
            ) { customising = false }
        }

        val theme by remember { Injekt.get<eu.kanade.domain.ui.UiPreferences>().appTheme }.collectAsState()
        val blocked = updatesBlocked()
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
                    Box(Modifier.riseIn(0)) {
                        SearchBar(
                            officialOnly = officialOnly,
                            onOfficialOnly = { officialOnly = it },
                            onSearch = { navigator.push(DiscoverScreen()) },
                        )
                    }
                }
                item {
                    Row(
                        modifier = Modifier
                            .riseIn(1)
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(greeting()),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        AssistChip(
                            onClick = { navigator.push(ExploreScreen()) },
                            label = { Text(stringResource(KMR.strings.tachiredo_explore_title)) },
                            leadingIcon = { Icon(Icons.Outlined.Explore, null) },
                        )
                        IconButton(onClick = { customising = true }) {
                            Icon(Icons.Outlined.Tune, stringResource(KMR.strings.tachiredo_customise))
                        }
                    }
                }
                if (blocked) {
                    item { BackgroundWarning() }
                }
                if (theme == eu.kanade.domain.ui.model.AppTheme.PAPER) {
                    item {
                        Box(Modifier.riseIn(2)) {
                            PaperHero(
                                history = history,
                                onContinue = {
                                    context.startActivity(ReaderActivity.newIntent(context, it.mangaId, it.chapterId))
                                },
                                onLibrary = { tabNavigator.current = eu.kanade.tachiyomi.ui.library.LibraryTab },
                                onHistory = { tabNavigator.current = HistoryTab },
                            )
                        }
                    }
                }
                if (history.isNotEmpty() && sections.any { it.first == HomeSection.CONTINUE && it.second }) {
                    item {
                        Box(Modifier.riseIn(2)) {
                            ContinueReading(
                                history = history,
                                onContinue = {
                                    context.startActivity(ReaderActivity.newIntent(context, it.mangaId, it.chapterId))
                                },
                                onOpen = { navigator.push(MangaScreen(it.mangaId)) },
                                onHistory = { tabNavigator.current = HistoryTab },
                                onClear = { clearedAt.set(System.currentTimeMillis()) },
                            )
                        }
                    }
                } else {
                    item {
                        IconButton(onClick = { tabNavigator.current = HistoryTab }) {
                            Icon(Icons.Outlined.History, stringResource(KMR.strings.tachiredo_history))
                        }
                    }
                }
                // Without the catalogue there is no list of sections to take its place in
                if (!wanted && sections.any { it.first == HomeSection.FOR_YOU && it.second }) {
                    item { ForYou() }
                    item { ChartRows() }
                }
                item {
                    Box(Modifier.riseIn(3)) {
                        if (wanted) {
                            CatalogContent(0, Modifier.height(240.dp)) { catalog -> Discover(catalog, officialOnly, sections, hidden, layout) }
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
    }

    @Composable
    private fun Discover(
        catalog: Catalog,
        officialOnly: Boolean,
        sections: List<Pair<HomeSection, Boolean>>,
        hidden: Set<Long>,
        layout: HomeLayout,
    ) {
        val navigator = LocalNavigator.currentOrThrow
        val open: (Series) -> Unit = { navigator.push(SeriesScreen(it.id)) }
        val base = Feed(officialOnly = officialOnly)

        val seed = HomeShuffle.seed
        val picks by sorted(emptyList(), catalog, officialOnly, hidden, seed) {
            val year = catalog.date.take(4).toIntOrNull()
            CatalogQuery.apply(catalog.series, base, catalog.growth, hidden).filter { it.year == year }.let { HomeShuffle.draw(it, 12) }
        }
        val completed by sorted(emptyList(), catalog, officialOnly, hidden, seed) {
            CatalogQuery.apply(catalog.series, base.copy(status = "completed"), catalog.growth, hidden)
                .sortedByDescending { it.published?.endDate.orEmpty() }
                .let { HomeShuffle.draw(it, 20) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            sections.filter { it.second }.forEach { (section, _) ->
                when (section) {
                    HomeSection.CONTINUE -> Unit
                    HomeSection.FOR_YOU -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        ForYou()
                        ChartRows()
                    }
                    HomeSection.TOP_PICKS -> {
                        SectionTitle(stringResource(section.title)) { navigator.push(DiscoverScreen()) }
                        if (layout == HomeLayout.SHOWCASE) Showcase(picks, open) else SeriesLayout(picks, layout, open)
                    }
                    HomeSection.RISING -> {
                        SectionTitle(stringResource(section.title)) {
                            navigator.push(DiscoverScreen(sort = Sort.RISING))
                        }
                        BandPanel(catalog, base, open) {
                            navigator.push(DiscoverScreen(band = it, sort = Sort.RISING))
                        }
                    }
                    HomeSection.COMPLETED -> {
                        SectionTitle(stringResource(section.title)) { navigator.push(DiscoverScreen()) }
                        if (layout == HomeLayout.SHOWCASE) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(completed, key = { it.id }) {
                                    PosterCard(it.cover, it.title, Modifier.width(120.dp), shared = "completed") { open(it) }
                                }
                            }
                        } else {
                            SeriesLayout(completed, layout, open)
                        }
                    }
                }
            }
        }
    }
}

/** Some 20,000 series are filtered and sorted for each of these, which must not hold up the screen. */
@Composable
private fun <T> sorted(initial: T, vararg keys: Any?, block: () -> T) =
    produceState(initial, *keys) { value = withContext(Dispatchers.Default) { block() } }

private fun greeting() = when (java.time.LocalTime.now().hour) {
    in 5..11 -> KMR.strings.tachiredo_morning
    in 12..17 -> KMR.strings.tachiredo_afternoon
    else -> KMR.strings.tachiredo_evening
}

/** Which parts of Home are shown, and in what order. Continue reading always stays on top. */
@Composable
private fun SectionsDialog(
    sections: List<Pair<HomeSection, Boolean>>,
    layout: HomeLayout,
    onLayout: (HomeLayout) -> Unit,
    onChange: (List<Pair<HomeSection, Boolean>>) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.tachiredo_customise)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                HomeLayout.entries.forEach {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onLayout(it) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = it == layout, onClick = { onLayout(it) })
                        Text(stringResource(it.title))
                    }
                }
                HorizontalDivider()
                sections.forEachIndexed { index, (section, shown) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = shown,
                            onCheckedChange = { on ->
                                onChange(sections.toMutableList().also { it[index] = section to on })
                            },
                        )
                        Text(stringResource(section.title), modifier = Modifier.weight(1f))
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                onChange(
                                    sections.toMutableList().also {
                                        it.add(index - 1, it.removeAt(index))
                                    },
                                )
                            },
                        ) { Icon(Icons.Outlined.ArrowUpward, stringResource(KMR.strings.tachiredo_move_up)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_close)) } },
    )
}

/** The same titles as rows with their story, as a grid of covers, or as short rows. */
@Composable
private fun SeriesLayout(series: List<Series>, layout: HomeLayout, onOpen: (Series) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (layout == HomeLayout.GRID) {
            series.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { PosterCard(it.cover, it.title, Modifier.weight(1f), shared = "grid") { onOpen(it) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            return@Column
        }
        val detailed = layout == HomeLayout.DETAIL
        series.forEach {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(it) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PosterCard(it.cover, "", Modifier.width(if (detailed) 96.dp else 44.dp), shared = "row") { onOpen(it) }
                Column(Modifier.weight(1f)) {
                    Text(it.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text(
                        listOfNotNull(it.year?.toString(), it.status?.replaceFirstChar(Char::uppercase))
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (detailed) {
                        Text(
                            it.description.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
private fun SectionTitle(title: String, onClear: (() -> Unit)? = null, onShowAll: () -> Unit) {
    Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .padding(end = 10.dp)
                .size(width = 4.dp, height = 22.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary),
                    ),
                ),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (onClear != null) TextButton(onClick = onClear) { Text(stringResource(KMR.strings.tachiredo_clear)) }
        TextButton(onClick = onShowAll) { Text(stringResource(KMR.strings.tachiredo_show_all)) }
    }
}

/** A wide card in the middle, its neighbours peeking in, over a glow of its own colours. Turns by itself. */
@Composable
private fun Showcase(series: List<Series>, onOpen: (Series) -> Unit) {
    if (series.isEmpty()) return
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = minOf(1, series.lastIndex)) { series.size }
    val touched by pager.interactionSource.collectIsDraggedAsState()
    // Restarts after a swipe, so it never pulls the card from under the finger
    LaunchedEffect(touched, series.size) {
        val saving = context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
        if (touched || series.size < 2 || saving || app.tachiredo.LowMemory.on || !context.animationsOn()) return@LaunchedEffect
        while (true) {
            delay(5_000)
            pager.animateScrollToPage(
                (pager.currentPage + 1) % series.size,
                animationSpec = tween(450),
            )
        }
    }
    val current = series[pager.currentPage.coerceIn(series.indices)]
    val background = MaterialTheme.colorScheme.background
    Box {
        // The blurred glow is the dearest thing on this screen
        if (!app.tachiredo.LowMemory.on) {
            Crossfade(current.cover, animationSpec = tween(700), modifier = Modifier.matchParentSize(), label = "glow") {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(it).size(128).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.45f,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(48.dp),
                )
            }
        }
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(background, Color.Transparent, background))),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 12.dp),
        ) {
            HorizontalPager(state = pager, contentPadding = PaddingValues(horizontal = 76.dp), pageSpacing = 8.dp) { page ->
                PosterCard(
                    series[page].cover,
                    "",
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val offset = pager.currentPage - page + pager.currentPageOffsetFraction
                            val away = kotlin.math.abs(offset).coerceAtMost(1f)
                            val scale = 1f - 0.14f * away
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.4f * away
                            rotationY = 22f * offset.coerceIn(-1f, 1f)
                            cameraDistance = 12f * density
                        },
                    shared = if (page == pager.currentPage) "showcase" else null,
                ) { onOpen(series[page]) }
            }
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    (slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it / 2 } + fadeIn()) togetherWith
                        (slideOutVertically { -it / 2 } + fadeOut())
                },
                contentKey = { it.id },
                label = "title",
            ) { shown ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp),
                ) {
                    Text(
                        shown.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(shown.year?.toString(), shown.status?.replaceFirstChar(Char::uppercase))
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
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
    val seed = HomeShuffle.seed
    val leaders by sorted(emptyMap(), catalog, base, seed) {
        Band.entries.filter { it != Band.ALL }.associateWith {
            val rising = CatalogQuery.apply(catalog.series, base.copy(band = it, sort = Sort.RISING), catalog.growth)
            HomeShuffle.draw(rising, 1, from = 8).firstOrNull()
        }
    }
    LaunchedEffect(leaders) {
        if (leaders[selected] == null) selected = leaders.entries.firstOrNull { it.value != null }?.key ?: selected
    }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leaders[selected]?.let { series ->
                PosterCard(series.cover, series.title, Modifier.weight(1.3f), shared = "band") { onOpen(series) }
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
    onClear: () -> Unit,
) {
    Column {
        SectionTitle(stringResource(KMR.strings.tachiredo_continue), onClear = onClear, onShowAll = onHistory)
        Stage(history, onContinue, onOpen)
    }
}

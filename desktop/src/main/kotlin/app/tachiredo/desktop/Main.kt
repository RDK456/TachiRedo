@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.tachiredo.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

sealed interface Page {
    data object Home : Page
    data object Browse : Page
    data class Details(val entry: Entry) : Page
    data class Reader(val entry: Entry, val chapters: List<MangaChapter>, val index: Int) : Page
}

internal val colors = darkColorScheme(
    primary = Color(0xFFE5C07B),
    onPrimary = Color(0xFF2B1F00),
    tertiary = Color(0xFF9DB4FF),
    background = Color(0xFF0E0D12),
    surface = Color(0xFF0E0D12),
)

fun main(args: Array<String>) {
    // A look at one source without a window: --check MANGADEX
    if (args.firstOrNull() == "--check") return check(args.getOrElse(1) { "MANGADEX" })
    application {
        val store = remember { Store() }
        val stack = remember { mutableStateListOf<Page>(Page.Home) }
        fun back() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex)
        }
        Window(
            onCloseRequest = ::exitApplication,
            title = "TachiRedo",
            state = rememberWindowState(size = DpSize(1280.dp, 840.dp)),
            onKeyEvent = {
                (it.key == Key.Escape && it.type == KeyEventType.KeyUp).also { escape -> if (escape) back() }
            },
        ) {
            SingletonImageLoader.setSafe { context ->
                ImageLoader.Builder(context)
                    .components { add(OkHttpNetworkFetcherFactory(callFactory = { Sources.httpClient })) }
                    .build()
            }
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) { App(store, stack, ::back) }
            }
        }
    }
}

private fun check(name: String) = runBlocking {
    val source = Sources.named(name) ?: return@runBlocking println("No source named $name")
    val parser = Sources.parser(source)
    val found = parser.getList(0, parser.availableSortOrders.first(), MangaListFilter.EMPTY)
    println("${source.title}: ${found.size} titles")
    val manga = parser.getDetails(found.first())
    val chapters = manga.chapters.orEmpty()
    println("${manga.title}: ${chapters.size} chapters")
    val pages = parser.getPages(chapters.first())
    println("first chapter: ${pages.size} pages")
    val request = okhttp3.Request.Builder()
        .url(parser.getPageUrl(pages.first()))
        .header(SOURCE_HEADER, source.name)
        .build()
    Sources.httpClient.newCall(request).execute().use { println("first page: ${it.code}, ${it.body.bytes().size} bytes") }
}

@Composable
internal fun App(store: Store, stack: MutableList<Page>, back: () -> Unit) {
    val saved = rememberSaveableStateHolder()
    val page = stack.last()
    Row(Modifier.fillMaxSize()) {
        if (page !is Page.Reader) {
            NavigationRail {
                NavigationRailItem(
                    selected = page == Page.Home,
                    onClick = {
                        stack.clear()
                        stack.add(Page.Home)
                    },
                    icon = { Icon(Icons.Filled.Home, null) },
                    label = { Text("Home") },
                )
                NavigationRailItem(
                    selected = page == Page.Browse,
                    onClick = {
                        stack.clear()
                        stack.add(Page.Browse)
                    },
                    icon = { Icon(Icons.Filled.Search, null) },
                    label = { Text("Browse") },
                )
            }
        }
        SharedTransitionLayout(Modifier.weight(1f).fillMaxHeight()) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (fadeIn(tween(250)) + slideInHorizontally(spring(Spring.DampingRatioLowBouncy)) { it / 12 }) togetherWith
                        fadeOut(tween(150))
                },
                label = "page",
            ) { shown ->
                val open: (Entry) -> Unit = { stack.add(Page.Details(it)) }
                saved.SaveableStateProvider(shown.toString().take(200)) {
                    when (shown) {
                        Page.Home -> HomePage(store, this@AnimatedContent, open)
                        Page.Browse -> BrowsePage(this@AnimatedContent, open)
                        is Page.Details -> DetailsPage(store, shown.entry, this@AnimatedContent, back) { chapters, index ->
                            stack.add(Page.Reader(shown.entry, chapters, index))
                        }
                        is Page.Reader -> ReaderPage(store, shown, back) { stack[stack.lastIndex] = shown.copy(index = it) }
                    }
                }
            }
        }
    }
}

/** A cover that lifts under the mouse, and glides into the details page. */
@Composable
private fun SharedTransitionScope.Cover(
    entry: Entry,
    visibility: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    index: Int = 0,
    title: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        if (hovered && onClick != null) 1.06f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
    )
    val risen = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index % 12) * 40L)
        risen.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
    }
    Box(
        modifier
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                alpha = risen.value.coerceIn(0f, 1f)
                translationY = (1f - risen.value) * 60f
                scaleX = scale
                scaleY = scale
            }
            .sharedElement(rememberSharedContentState(entry.key), visibility)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .hoverable(interaction)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
    ) {
        Picture(entry.cover, entry.source, Modifier.fillMaxSize())
        if (title) {
            Text(
                entry.title,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
                    .padding(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun Picture(url: String?, source: String, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val context = LocalPlatformContext.current
    AsyncImage(
        model = remember(url, source) {
            ImageRequest.Builder(context)
                .data(url)
                .httpHeaders(NetworkHeaders.Builder().set(SOURCE_HEADER, source).build())
                .build()
        },
        contentDescription = null,
        contentScale = scale,
        modifier = modifier,
    )
}

/** Runs a source request off the window's thread; the error is shown with a way to try again. */
@Composable
private fun <T> Load(vararg keys: Any?, block: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by remember { mutableStateOf(0) }
    val result by produceState<Result<T>?>(null, *keys, attempt) {
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
    }
    Crossfade(result, label = "load") { now ->
        when {
            now == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            now.isSuccess -> content(now.getOrThrow())
            else -> Column(
                Modifier.fillMaxSize(),
                Arrangement.Center,
                Alignment.CenterHorizontally,
            ) {
                Text(now.exceptionOrNull()?.message ?: "Could not load", Modifier.widthIn(max = 500.dp))
                Button(onClick = { attempt++ }) { Text("Try again") }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
}

@Composable
private fun SharedTransitionScope.HomePage(store: Store, visibility: AnimatedVisibilityScope, open: (Entry) -> Unit) {
    var message by remember { mutableStateOf<String?>(null) }
    val reading = store.entries.filter { it.lastReadAt > 0 }.sortedByDescending { it.lastReadAt }.take(12)
    val library = store.entries.filter { it.saved }.sortedBy { it.title.lowercase() }
    val featured = (reading + library).distinctBy { it.key }.take(8)
    var turn by remember { mutableStateOf(0) }
    LaunchedEffect(featured.size) {
        while (featured.size > 1) {
            delay(6_000)
            turn++
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(28.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (featured.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Hero(featured[turn % featured.size], open)
            }
        }
        if (reading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Heading("Continue reading") }
            items(reading.take(6), key = { "read" + it.key }) {
                // The same title may sit in the library below: only one of the two can glide
                if (it.saved) PlainCover(it) { open(it) } else Cover(it, visibility) { open(it) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading("Library")
                Box(Modifier.weight(1f))
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(onClick = { message = pickAndImport(store) ?: message }) { Text("Import from phone") }
            }
        }
        if (library.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Save titles from Browse, or import your phone's sync file (Google Drive for Windows shows it).")
            }
        }
        itemsIndexed(library, key = { _, it -> it.key }) { index, it ->
            Cover(it, visibility, index = index) { open(it) }
        }
    }
}

@Composable
private fun PlainCover(entry: Entry, onClick: () -> Unit) {
    Box(Modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)) {
        Picture(entry.cover, entry.source, Modifier.fillMaxSize())
        Text(
            entry.title,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.7f))
                .padding(8.dp),
        )
    }
}

/** One title over a glow of its own colours, changing by itself. */
@Composable
private fun Hero(entry: Entry, open: (Entry) -> Unit) {
    Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(28.dp)).clickable { open(entry) }) {
        Crossfade(entry, animationSpec = tween(900), label = "hero") { shown ->
            Box(Modifier.fillMaxSize()) {
                Picture(shown.cover, shown.source, Modifier.fillMaxSize().blur(50.dp).graphicsLayer { alpha = 0.55f })
                Row(Modifier.fillMaxSize().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp))) {
                        Picture(shown.cover, shown.source, Modifier.fillMaxSize())
                    }
                    Column(Modifier.padding(start = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            shown.title,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                        )
                        Text(Sources.named(shown.source)?.title.orEmpty(), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun pickAndImport(store: Store): String? {
    val dialog = FileDialog(null as Frame?, "Pick the sync or backup file", FileDialog.LOAD)
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return runCatching {
        val byId = Sources.all.associateBy { sourceId(it.name) }
        val before = store.entries.count { it.saved }
        val (all, skipped) = importBackup(File(dialog.directory, name).readBytes(), store.entries) { byId[it]?.name }
        store.replace(all)
        "Added ${all.count { it.saved } - before} titles" +
            if (skipped > 0) ", skipped $skipped from sources this app lacks" else ""
    }.getOrElse { "Could not read that file" }
}

@Composable
private fun SharedTransitionScope.BrowsePage(visibility: AnimatedVisibilityScope, open: (Entry) -> Unit) {
    var sourceName by rememberSaved("")
    var text by rememberSaved("")
    var query by rememberSaved("")
    val source = Sources.named(sourceName)
    if (source == null) {
        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var english by remember { mutableStateOf(true) }
            var adult by remember { mutableStateOf(false) }
            Heading("Sources")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, placeholder = { Text("Find a source") }, singleLine = true)
                FilterChip(english, { english = !english }, { Text("English only") })
                FilterChip(adult, { adult = !adult }, { Text("Show 18+") })
            }
            val shown = Sources.all.filter {
                (!english || it.locale == "en") &&
                    (adult || it.contentType != ContentType.HENTAI) &&
                    it.title.contains(text, ignoreCase = true)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(shown, key = { it.name }) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            sourceName = it.name
                            text = ""
                            query = ""
                        },
                    ) { Text(it.title, Modifier.padding(14.dp)) }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { sourceName = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Sources") }
            Heading(source.title)
            Box(Modifier.weight(1f))
            OutlinedTextField(text, { text = it }, placeholder = { Text("Search") }, singleLine = true)
            Button(onClick = { query = text.trim() }) { Text("Search") }
        }
        Load(source.name, query, block = {
            val parser = Sources.parser(source)
            val orders = parser.availableSortOrders
            val wanted = if (query.isEmpty()) SortOrder.POPULARITY else SortOrder.RELEVANCE
            val filter = if (query.isEmpty()) MangaListFilter.EMPTY else MangaListFilter(query = query)
            parser.getList(0, wanted.takeIf { it in orders } ?: orders.first(), filter)
        }) { found: List<Manga> ->
            if (found.isEmpty()) Text("Nothing found", Modifier.padding(16.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(found.distinctBy { it.url }, key = { _, it -> it.url }) { index, manga ->
                    val entry = manga.toEntry()
                    Cover(entry, visibility, index = index) { open(entry) }
                }
            }
        }
    }
}

/** State that is still there on coming back to the page. */
@Composable
private fun rememberSaved(initial: String) =
    androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }

private suspend fun details(entry: Entry): Manga {
    val source = Sources.named(entry.source) ?: error("This source is not available")
    val parser = Sources.parser(source)
    return parser.getDetails(
        Manga(
            id = entry.url.hashCode().toLong(),
            title = entry.title,
            altTitles = emptySet(),
            url = entry.url,
            publicUrl = entry.publicUrl.ifEmpty {
                if (entry.url.startsWith("http")) entry.url else "https://${parser.domain}/${entry.url.trimStart('/')}"
            },
            rating = -1f,
            contentRating = null,
            coverUrl = entry.cover,
            tags = emptySet(),
            state = null,
            authors = emptySet(),
            source = source,
        ),
    )
}

@Composable
private fun SharedTransitionScope.DetailsPage(
    store: Store,
    entry: Entry,
    visibility: AnimatedVisibilityScope,
    back: () -> Unit,
    read: (List<MangaChapter>, Int) -> Unit,
) {
    val current = store.get(entry)
    Box(Modifier.fillMaxSize()) {
        Picture(current.cover, current.source, Modifier.fillMaxWidth().height(360.dp).blur(60.dp).graphicsLayer { alpha = 0.35f })
        // Fades the glow out, so it has no lower edge
        Box(
            Modifier
                .fillMaxWidth()
                .height(361.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
        )
        Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Cover(current, visibility, title = false)
                Button(
                    onClick = { store.put(current.copy(saved = !current.saved)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (current.saved) "In library" else "Add to library") }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Load(entry.key, block = { details(entry) }) { manga: Manga ->
                    // One language or group at a time, the one with the most chapters first
                    val branches = remember(manga) { inReadingOrder(manga.chapters.orEmpty()) }
                    var branch by remember(manga) { mutableStateOf(0) }
                    val chapters = branches.getOrNull(branch)?.second.orEmpty()
                    val next = chapters.indexOfFirst { it.url !in current.read }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(manga.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                Text(manga.authors.joinToString(), color = MaterialTheme.colorScheme.primary)
                                Text(
                                    manga.description.orEmpty().replace(Regex("<[^>]+>"), " ").trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 6,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (next >= 0) {
                                    Button(onClick = { read(chapters, next) }) {
                                        Text(if (current.read.isEmpty()) "Start reading" else "Continue")
                                    }
                                }
                                if (branches.size > 1) {
                                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(branches) { index, it ->
                                            FilterChip(index == branch, { branch = index }, { Text(it.first ?: "Default") })
                                        }
                                    }
                                }
                                Heading("${chapters.size} chapters")
                            }
                        }
                        itemsIndexed(chapters.asReversed(), key = { _, it -> it.url }) { reversed, chapter ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                onClick = { read(chapters, chapters.lastIndex - reversed) },
                            ) {
                                Text(
                                    chapter.name(),
                                    Modifier.padding(12.dp),
                                    color = if (chapter.url in current.read) Color.Gray else Color.Unspecified,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun MangaChapter.name() = title?.takeIf { it.isNotBlank() } ?: "Chapter " + numberString().orEmpty()

/** Pages one under the other, which suits webtoons and reads fine for the rest. */
@Composable
private fun ReaderPage(store: Store, page: Page.Reader, back: () -> Unit, goTo: (Int) -> Unit) {
    val chapter = page.chapters[page.index]
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("${page.entry.title} · ${chapter.name()}", Modifier.weight(1f), maxLines = 1)
            OutlinedButton(onClick = { goTo(page.index - 1) }, enabled = page.index > 0) { Text("Previous") }
            OutlinedButton(onClick = { goTo(page.index + 1) }, enabled = page.index < page.chapters.lastIndex) { Text("Next") }
        }
        Load(chapter.url, block = {
            Sources.parser(Sources.named(page.entry.source)!!).getPages(chapter)
        }) { pages ->
            LaunchedEffect(chapter.url) {
                val current = store.get(page.entry)
                store.put(current.copy(lastChapter = chapter.url, lastReadAt = System.currentTimeMillis()))
            }
            val list = rememberLazyListState()
            // Read once the end has been scrolled to
            val atEnd = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == pages.size
            LaunchedEffect(atEnd) {
                if (atEnd && pages.isNotEmpty()) {
                    delay(1_000)
                    val current = store.get(page.entry)
                    store.put(current.copy(read = current.read + chapter.url))
                }
            }
            LazyColumn(Modifier.fillMaxSize(), state = list, horizontalAlignment = Alignment.CenterHorizontally) {
                items(pages) { mangaPage ->
                    val source = Sources.named(page.entry.source)!!
                    val url by produceState<String?>(null, mangaPage) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { Sources.parser(source).getPageUrl(mangaPage) }.getOrNull()
                        }
                    }
                    Picture(
                        url,
                        source.name,
                        Modifier.widthIn(max = 800.dp).fillMaxWidth().heightIn(min = 300.dp),
                        ContentScale.FillWidth,
                    )
                }
                item {
                    Button(
                        onClick = { goTo(page.index + 1) },
                        enabled = page.index < page.chapters.lastIndex,
                        modifier = Modifier.padding(24.dp),
                    ) { Text("Next chapter") }
                }
            }
        }
    }
}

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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.awt.Frame
import java.io.File

sealed interface Page {
    data object Home : Page
    data object Browse : Page
    data object Library : Page
    data object Updates : Page
    data object History : Page
    data object Explore : Page
    data object Settings : Page
    data object Doctor : Page
    data object Log : Page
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
    // How much of the newest release this folder would need: --delta FOLDER
    if (args.firstOrNull() == "--delta") return runBlocking {
        Updater.chooseBeta(true)
        Updater.check()
        println(Updater.status)
        val release = Updater.available ?: Release("v0.0.1-beta.6", "https://github.com/RDK456/TachiRedo/releases/download/v0.0.1-beta.6/TachiRedo-v0.0.1-beta.6-windows.zip", 0)
        val size = Sources.httpClient.newCall(okhttp3.Request.Builder().url(release.zipUrl).head().build()).execute().use { it.header("Content-Length")?.toLong() ?: 0 }
        val zip = WebBytes(release.zipUrl, size)
        val (changed, removed) = ZipDelta.plan(ZipDelta.entries(zip), File(args[1]))
        println("zip $size bytes; changed ${changed.map { it.name }}; removed $removed; fetched ${zip.taken} bytes for the table")
        changed.firstOrNull()?.let { ZipDelta.extract(zip, it, File(System.getProperty("java.io.tmpdir"), "delta-test/${it.name.substringAfterLast('/')}")); println("fetched ${zip.taken} bytes in all") }
    }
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
    val entry = manga.toEntry()
    Downloads.save(entry, chapters.first())
    println("saved: ${Downloads.files(entry, chapters.first())?.size} pictures")
    val picks = suggestions(listOf(entry.copy(saved = true, genres = setOf("Action", "Romance"))), emptySet())
    println("explore: ${picks.size} titles, e.g. ${picks.take(3).map { it.title }}")
    val bogus = entry.copy(url = "00000000-0000-0000-0000-000000000000", saved = true)
    val results = mutableListOf<Checked>()
    Doctor.scan(listOf(entry.copy(saved = true), bogus), full = true) { results.add(it) }
    println("scan: ${results.map { it.entry.url.take(6) to it.health }}")
    val broken = results.first { it.health != Health.FINE }
    val fix = Doctor.propose(broken, Doctor.targets(results))
    println("fix: ${fix?.source} ${fix?.chapters}")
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
                    selected = page == Page.Explore,
                    onClick = {
                        stack.clear()
                        stack.add(Page.Explore)
                    },
                    icon = { Icon(Icons.Filled.Star, null) },
                    label = { Text("Explore") },
                )
                NavigationRailItem(
                    selected = page == Page.Library,
                    onClick = {
                        stack.clear()
                        stack.add(Page.Library)
                    },
                    icon = { Icon(Icons.Filled.Favorite, null) },
                    label = { Text("Library") },
                )
                NavigationRailItem(
                    selected = page == Page.Updates,
                    onClick = {
                        stack.clear()
                        stack.add(Page.Updates)
                    },
                    icon = { Icon(Icons.Filled.Notifications, null) },
                    label = { Text("Updates") },
                )
                NavigationRailItem(
                    selected = page == Page.History,
                    onClick = {
                        stack.clear()
                        stack.add(Page.History)
                    },
                    icon = { Icon(Icons.Filled.DateRange, null) },
                    label = { Text("History") },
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
                Box(Modifier.weight(1f))
                NavigationRailItem(
                    selected = page == Page.Settings,
                    onClick = {
                        stack.clear()
                        stack.add(Page.Settings)
                    },
                    icon = { Icon(Icons.Filled.Settings, null) },
                    label = { Text("Settings") },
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
                        Page.Library -> LibraryPage(store, this@AnimatedContent, stack, open)
                        Page.Updates -> UpdatesPage(store, open)
                        Page.History -> HistoryPage(store, open)
                        Page.Explore -> ExplorePage(store, this@AnimatedContent, open)
                        Page.Settings -> SettingsPage(store)
                        Page.Doctor -> DoctorPage(store, stack)
                        Page.Log -> LogPage()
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
    val syncScope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (Updater.available == null && Updater.status.isEmpty()) Updater.check() }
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
        Updater.available?.let { r ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Update ${r.tag} is ready: Settings, Updates.", color = MaterialTheme.colorScheme.primary)
            }
        }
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
                OutlinedButton(onClick = { message = syncWithPhone(store, false) ?: message }) { Text("Sync with phone") }
                if (Telegram.signedIn) {
                    OutlinedButton(enabled = !syncing, onClick = { syncScope.launch { syncing = true; message = withContext(Dispatchers.IO) { syncWithTelegram(store) }; syncing = false } }) { Text("Sync with Telegram") }
                }
                if (store.syncFile != null) {
                    TextButton(onClick = { message = syncWithPhone(store, true) ?: message }) { Text("Change file") }
                }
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

/** Reads the phone's sync file into the library, then writes what was done here back into it. */
private fun syncWithPhone(store: Store, choose: Boolean): String? {
    var file = store.syncFile.takeUnless { choose }
    if (file == null) {
        val dialog = FileDialog(null as Frame?, "Pick the phone's sync file", FileDialog.LOAD)
        dialog.isVisible = true
        file = File(dialog.directory ?: return null, dialog.file ?: return null)
    }
    return runCatching {
        val bytes = file.readBytes()
        // A copy of the file as it was stays beside it, in case the write goes wrong
        file.copyTo(File(file.path + ".bak"), overwrite = true)
        val result = applySync(store, bytes) { out ->
            val tmp = File(file.path + ".tmp")
            tmp.writeBytes(out)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        store.syncFile = file
        result
    }.getOrElse { "Could not sync with that file" }
}

/** Sync through the phone's Telegram bot chat: read the pinned file, merge, and send it back if it changed. */
private fun syncWithTelegram(store: Store): String = runCatching {
    val bytes = Telegram.pull() ?: return@runCatching "Nothing pinned yet: sync once from the phone first."
    applySync(store, bytes) { Telegram.push(it) }
}.getOrElse { "Telegram sync failed: ${it.message}" }

/** Takes the phone's data in, and passes [save] the new file when this app changed anything in it. */
private fun applySync(store: Store, bytes: ByteArray, save: (ByteArray) -> Unit): String {
    val byId = Sources.all.associateBy { sourceId(it.name) }
    val before = store.entries.count { it.saved }
    val (all, skipped) = importBackup(bytes, store.entries) { byId[it]?.name }
    store.replace(all)
    val (out, changed) = writeBack(bytes, all, { name -> Sources.named(name)?.let { sourceId(it.name) } }, System.currentTimeMillis() / 1000)
    if (changed > 0) save(out)
    return "Synced: ${all.count { it.saved } - before} new here, $changed updated on the phone" +
        if (skipped > 0) ", skipped $skipped from sources this app lacks" else ""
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

internal suspend fun details(entry: Entry): Manga {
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
                EntryDoctor(store, current)
                allTrackers.filter { it.signedIn }.forEach { tracker ->
                    var searching by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { searching = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (tracker.name in current.tracked) "Tracked on ${tracker.name}" else "Track on ${tracker.name}")
                    }
                    if (searching) {
                        TrackDialog(tracker, current, { searching = false }) {
                            store.put(current.copy(tracked = current.tracked + (tracker.name to it)))
                            Log.add("Tracked", current.title, "linked on ${tracker.name}")
                        }
                    }
                }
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
                                current.tracks.forEach {
                                    Text(
                                        "${it.tracker}: ${it.status} · chapter ${it.progress.toInt()}" +
                                            (if (it.total > 0) " of ${it.total}" else "") +
                                            (if (it.score > 0) " · score ${it.score}" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (current.categories.isNotEmpty()) {
                                    Text(current.categories.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                                }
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
                                val scope = rememberCoroutineScope()
                                OutlinedButton(onClick = {
                                    scope.launch { chapters.filter { it.url !in current.read }.forEach { runCatching { Downloads.save(current, it) } } }
                                }) { Text("Download unread") }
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
                            val scope = rememberCoroutineScope()
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                onClick = { read(chapters, chapters.lastIndex - reversed) },
                            ) {
                                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        chapter.name(),
                                        Modifier.weight(1f).padding(vertical = 12.dp),
                                        color = if (chapter.url in current.read) Color.Gray else Color.Unspecified,
                                    )
                                    val progress = Downloads.busy[chapter.url]
                                    when {
                                        progress != null -> Text(progress, style = MaterialTheme.typography.bodySmall)
                                        Downloads.has(current, chapter) -> Text("Saved", style = MaterialTheme.typography.bodySmall)
                                        else -> TextButton(onClick = { scope.launch { runCatching { Downloads.save(current, chapter) } } }) { Text("Save") }
                                    }
                                }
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
            val saved = Downloads.files(page.entry, chapter)
            saved to if (saved != null) emptyList() else Sources.parser(Sources.named(page.entry.source)!!).getPages(chapter)
        }) { (saved, pages) ->
            val count = saved?.size ?: pages.size
            LaunchedEffect(chapter.url) {
                val current = store.get(page.entry)
                store.put(current.copy(lastChapter = chapter.url, lastReadAt = System.currentTimeMillis()))
            }
            val list = rememberLazyListState()
            // Read once the end has been scrolled to
            val atEnd = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index == count
            LaunchedEffect(atEnd) {
                if (atEnd && count > 0) {
                    delay(1_000)
                    val current = store.get(page.entry)
                    store.put(current.copy(read = current.read + chapter.url))
                    if (chapter.number >= 1f) {
                        allTrackers.filter { it.signedIn }.forEach { t ->
                            current.tracked[t.name]?.let { id ->
                                val result = runCatching { t.save(id, chapter.number.toInt()) }
                                Log.add(
                                    if (result.isSuccess) "Tracked" else "Tracking failed", current.title,
                                    "${t.name}: chapter ${chapter.number.toInt()}" + (result.exceptionOrNull()?.message?.let { " ($it)" } ?: ""),
                                )
                            }
                        }
                    }
                }
            }
            LazyColumn(Modifier.fillMaxSize(), state = list, horizontalAlignment = Alignment.CenterHorizontally) {
                items(count) { n ->
                    val source = Sources.named(page.entry.source)!!
                    val mangaPage = pages.getOrNull(n)
                    val url by produceState(saved?.get(n), mangaPage) {
                        if (mangaPage != null) {
                            value = withContext(Dispatchers.IO) {
                                runCatching { Sources.parser(source).getPageUrl(mangaPage) }.getOrNull()
                            }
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

@Composable
private fun SharedTransitionScope.LibraryPage(store: Store, visibility: AnimatedVisibilityScope, stack: MutableList<Page>, open: (Entry) -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    val names = store.entries.filter { it.saved }.flatMap { it.categories }.distinct().sorted()
    val library = store.entries.filter {
        it.saved && it.title.contains(query, ignoreCase = true) && (category == null || category in it.categories)
    }.sortedBy { it.title.lowercase() }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Heading("Library")
            Text("${library.size} titles", style = MaterialTheme.typography.bodyMedium)
            Box(Modifier.weight(1f))
            OutlinedButton(onClick = { stack.add(Page.Doctor) }) { Text("Scan and fix") }
            OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Search library") })
        }
        if (names.isNotEmpty()) {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(category == null, { category = null }, { Text("All") }) }
                items(names) { FilterChip(category == it, { category = if (category == it) null else it }, { Text(it) }) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(library, key = { _, it -> it.key }) { index, it -> Cover(it, visibility, index = index) { open(it) } }
        }
    }
}

@Composable
private fun HistoryPage(store: Store, open: (Entry) -> Unit) {
    val read = store.entries.filter { it.lastReadAt > 0 }.sortedByDescending { it.lastReadAt }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Heading("History") }
        if (read.isEmpty()) item { Text("Nothing read here yet.") }
        items(read, key = { it.key }) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { open(it) }.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Picture(it.cover, it.source, Modifier.width(56.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text(it.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        listOfNotNull(it.lastChapter, ago(it.lastReadAt)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

private fun ago(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 60 -> "$minutes min ago"
        minutes < 60 * 24 -> "${minutes / 60} h ago"
        else -> "${minutes / (60 * 24)} d ago"
    }
}

/** Library titles with chapters not read yet, found by asking each source. */
@Composable
private fun UpdatesPage(store: Store, open: (Entry) -> Unit) {
    val library = store.entries.filter { it.saved }
    // Sources the library uses, then the well-stocked one, are asked for a cover that is missing
    val repairTargets = remember(library.size) {
        (library.groupingBy { it.source }.eachCount().entries.sortedByDescending { it.value }.map { it.key } + "MANGADEX")
            .distinct().filter { Sources.named(it) != null }.take(8)
    }
    var attempt by remember { mutableStateOf(0) }
    val found by produceState<List<Triple<Entry, Int, String>>?>(null, attempt) {
        value = null
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        value = withContext(Dispatchers.IO) {
            library.map { entry ->
                async {
                    gate.withPermit {
                        runCatching {
                            val manga = details(entry)
                            val chapters = inReadingOrder(manga.chapters.orEmpty()).firstOrNull()?.second.orEmpty()
                            val kept = Doctor.repairCover(store.get(entry), manga, repairTargets)
                            if (kept.cover != store.get(entry).cover) store.put(kept)
                            val unread = chapters.filter { it.url !in entry.read }
                            unread.takeIf { it.isNotEmpty() }?.let { Triple(entry, it.size, it.last().name()) }
                        }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull().sortedByDescending { it.second }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Heading("Updates")
                Box(Modifier.weight(1f))
                OutlinedButton(onClick = { attempt++ }) { Text("Check again") }
            }
        }
        if (found == null) item { CircularProgressIndicator() }
        if (found?.isEmpty() == true) item { Text("Nothing new to read.") }
        items(found.orEmpty(), key = { it.first.key }) { (entry, count, newest) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { open(entry) }.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Picture(entry.cover, entry.source, Modifier.width(56.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("$count unread · newest $newest", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun TrackDialog(tracker: Tracker, entry: Entry, close: () -> Unit, bind: (Long) -> Unit) {
    var text by remember { mutableStateOf(entry.title) }
    var hits by remember { mutableStateOf<Result<List<Hit>>?>(null) }
    var go by remember { mutableStateOf(0) }
    LaunchedEffect(go) { hits = runCatching { tracker.search(text) } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(onClick = close) { Text("Close") } },
        title = { Text("Track on ${tracker.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { go++ }) { Text("Search") }
                }
                val result = hits
                when {
                    result == null -> CircularProgressIndicator()
                    result.isFailure -> Text(result.exceptionOrNull()?.message ?: "Could not search")
                    else -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(result.getOrThrow(), key = { it.id }) {
                            Text(
                                it.title + (it.chapters?.let { n -> " · $n chapters" } ?: ""),
                                Modifier.fillMaxWidth().clickable { bind(it.id); close() }.padding(10.dp),
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SettingsPage(store: Store) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Heading("Settings") }
        item { TelegramCard() }
        item { UpdateCard() }
        items(allTrackers, key = { it.name }) { TrackerCard(it) }
        item {
            Text("Other trackers (ComicK, MangaBaka, Hardcover and more) are tracked on the phone; their status shows on each title here.", style = MaterialTheme.typography.bodySmall)
            Text("Phone sync file: ${store.syncFile?.path ?: "not chosen yet (Home, Sync with phone)"}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TrackerCard(tracker: Tracker) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val user by produceState<String?>(null, tracker.signedIn) {
        value = if (!tracker.signedIn) null else runCatching { tracker.user() }.getOrElse { it.message }
    }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tracker.name, style = MaterialTheme.typography.titleLarge)
            if (tracker.signedIn) {
                Text("Signed in: ${user ?: "checking"}")
                OutlinedButton(onClick = { tracker.signOut() }) { Text("Sign out") }
                Text("Open a title, press Track on ${tracker.name}, and what you read here is sent to your list.", style = MaterialTheme.typography.bodySmall)
            } else if (tracker.usesPassword) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(a, { a = it }, singleLine = true, placeholder = { Text("User name or email") })
                    OutlinedTextField(
                        b, { b = it }, singleLine = true, placeholder = { Text("Password") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    )
                    Button(onClick = {
                        scope.launch { message = runCatching { tracker.signIn(a, b) }.exceptionOrNull()?.message; b = "" }
                    }) { Text("Sign in") }
                }
            } else {
                Text("1. Open the sign-in page and allow access. 2. The browser then shows an error page: copy its whole address and paste it below.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(tracker.authUrl()!!)) } }) { Text("Open ${tracker.name} sign-in") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(a, { a = it }, singleLine = true, placeholder = { Text("Pasted address") }, modifier = Modifier.width(520.dp))
                    Button(onClick = {
                        scope.launch { message = runCatching { tracker.signIn(a) }.exceptionOrNull()?.message; a = "" }
                    }) { Text("Sign in") }
                }
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SharedTransitionScope.ExplorePage(store: Store, visibility: AnimatedVisibilityScope, open: (Entry) -> Unit) {
    val hide = rememberSaved("")
    var again by remember { mutableStateOf(0) }
    val library = store.entries.filter { it.saved }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Heading("Explore")
            Text("Picked from the genres in your library", style = MaterialTheme.typography.bodyMedium)
            Box(Modifier.weight(1f))
            OutlinedTextField(hide.value, { hide.value = it }, singleLine = true, placeholder = { Text("Hide genres: a, b") })
            OutlinedButton(onClick = { again++ }) { Text("Refresh") }
        }
        if (library.isEmpty()) Text("Sync your library from the phone first (Home, Sync with phone).")
        Load(library.size, again, block = {
            suggestions(library, hide.value.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet())
        }) { found: List<Entry> ->
            if (found.isEmpty()) Text("Nothing found.")
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(found, key = { _, it -> it.key }) { index, it -> Cover(it, visibility, index = index) { open(it) } }
            }
        }
    }
}

@Composable
private fun DoctorPage(store: Store, stack: MutableList<Page>) {
    val scope = rememberCoroutineScope()
    val library = store.entries.filter { it.saved }
    var full by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    val checked = remember { mutableStateListOf<Checked>() }
    var finding by remember { mutableStateOf(false) }
    val proposals = remember { mutableStateMapOf<String, Proposal?>() }
    val chosen = remember { mutableStateListOf<String>() }
    var message by remember { mutableStateOf<String?>(null) }
    val broken = checked.filter { it.health != Health.FINE }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Scan and fix")
                    Box(Modifier.weight(1f))
                    OutlinedButton(onClick = { stack.add(Page.Log) }) { Text("Log of fixes and tracking") }
                }
                Text("Finds titles whose source no longer works or whose cover is gone, and offers a source with the same title and as many chapters or more. Nothing changes until you approve it.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(!full, { full = false }, { Text("Quick") })
                    FilterChip(full, { full = true }, { Text("Full") })
                    Button(enabled = !scanning && library.isNotEmpty(), onClick = {
                        checked.clear(); proposals.clear(); chosen.clear(); message = null
                        scanning = true
                        scope.launch {
                            Doctor.scan(library, full) { checked.add(it) }
                            Log.add("Scan", "${checked.size} titles checked", "${checked.count { it.health != Health.FINE }} need attention")
                            scanning = false
                        }
                    }) { Text("Scan ${library.size} titles") }
                    if (scanning || checked.isNotEmpty()) Text("${checked.size} of ${library.size} checked, ${broken.size} need attention")
                }
                if (!scanning && broken.isNotEmpty()) {
                    Button(enabled = !finding, onClick = {
                        finding = true
                        scope.launch {
                            val targets = Doctor.targets(checked)
                            val gate = kotlinx.coroutines.sync.Semaphore(3)
                            broken.map { c ->
                                launch {
                                    gate.withPermit {
                                        val p = Doctor.propose(c, targets)
                                        proposals[c.entry.key] = p
                                        if (p != null) chosen.add(c.entry.key)
                                    }
                                }
                            }.forEach { it.join() }
                            finding = false
                        }
                    }) { Text(if (finding) "Looking…" else "Find fixes") }
                }
                if (chosen.isNotEmpty()) {
                    Button(onClick = {
                        val picked = chosen.toList()
                        picked.forEach { key -> proposals[key]?.apply(store) }
                        message = "Fixed ${picked.size}. Sync with phone on Home sends the moves there."
                        chosen.clear()
                        proposals.keys.removeAll(picked.toSet())
                        checked.removeAll { it.entry.key in picked }
                    }) { Text("Apply ${chosen.size} fixes") }
                }
                message?.let { Text(it) }
            }
        }
        items(broken, key = { it.entry.key }) { c ->
            val p = proposals[c.entry.key]
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (c.entry.key in proposals && p != null) {
                    androidx.compose.material3.Checkbox(c.entry.key in chosen, { on -> if (on) chosen.add(c.entry.key) else chosen.remove(c.entry.key) })
                }
                Picture(c.entry.cover, c.entry.source, Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)))
                Column(Modifier.weight(1f)) {
                    Text(c.entry.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        when (c.health) {
                            Health.NO_SOURCE -> "Source not on this PC"
                            Health.NOT_LOADING -> "Does not load"
                            Health.NO_COVER -> "Cover does not load"
                            Health.FINE -> ""
                        } + when {
                            c.entry.key !in proposals -> ""
                            p == null -> " · nothing found"
                            p.chapters != null -> " · move to ${p.source} (${p.chapters} chapters)"
                            else -> " · cover from ${p.source}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateCard(exit: () -> Unit = { kotlin.system.exitProcess(0) }) {
    val scope = rememberCoroutineScope()
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Updates", style = MaterialTheme.typography.titleLarge)
            Text("Version $VERSION", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(Updater.beta, { Updater.chooseBeta(true) }, { Text("Beta") })
                FilterChip(!Updater.beta, { Updater.chooseBeta(false) }, { Text("Stable") })
                OutlinedButton(enabled = !Updater.busy, onClick = { scope.launch { Updater.check() } }) { Text("Check for updates") }
                Updater.available?.let { r ->
                    Button(enabled = !Updater.busy, onClick = { scope.launch { Updater.install(r, exit) } }) { Text("Update to ${r.tag}") }
                }
            }
            if (Updater.status.isNotEmpty()) Text(Updater.status, style = MaterialTheme.typography.bodySmall)
            Text("Only the files that changed are downloaded.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LogPage() {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading("Log of fixes and tracking")
                Box(Modifier.weight(1f))
                if (Log.entries.isNotEmpty()) OutlinedButton(onClick = { Log.clear() }) { Text("Clear") }
            }
        }
        if (Log.entries.isEmpty()) item { Text("Nothing yet. Fixed covers, moves to other sources and tracking are listed here.") }
        items(Log.entries.toList(), key = { "${it.at}${it.kind}${it.title}" }) {
            Column {
                Text(it.title, maxLines = 1)
                Text(listOf(it.kind, it.detail).filter(String::isNotEmpty).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                Text(ago(it.at), style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            }
        }
    }
}

/** Scan and fix for this one title: checks it, looks for a better source, and applies it when approved. */
@Composable
private fun EntryDoctor(store: Store, entry: Entry) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var proposal by remember { mutableStateOf<Proposal?>(null) }
    OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
        busy = true
        proposal = null
        text = "Checking"
        scope.launch {
            val checked = Doctor.checkOne(entry)
            if (checked.health == Health.FINE) {
                text = "Works: the source answers and the cover loads."
            } else {
                text = "Looking for a fix"
                val found = Doctor.propose(checked, Doctor.targetsFor(store.entries.filter { it.saved }))
                proposal = found
                text = when {
                    found == null -> "Needs attention, but no other source has it with the same chapters."
                    found.chapters == null -> "Cover is missing. Another source has it (${found.source})."
                    else -> "Another source has every chapter: ${found.source}, ${found.chapters} chapters."
                }
                Log.add("Scan", entry.title, text ?: "")
            }
            busy = false
        }
    }) { Text("Scan and fix this title") }
    text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    proposal?.let { p ->
        Button(modifier = Modifier.fillMaxWidth(), onClick = { p.apply(store); proposal = null; text = "Fixed." }) { Text("Apply") }
    }
}

@Composable
private fun TelegramCard() {
    var token by remember { mutableStateOf(Telegram.token) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading("Sync through Telegram")
        Text(
            "Make a bot with @BotFather, paste its token here, and send /start to it. Use the same token on the phone.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(token, { token = it; Telegram.token = it }, label = { Text("Bot token") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}
